package InvestTrack.simulation;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.concurrent.TimeUnit;

import InvestTrack.data.MarketQuote;
import okhttp3.Call;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/** Consulta y traduce las cotizaciones de Twelve Data al formato que usa la cartera. */
final class TwelveDataClient {
    enum Failure { NETWORK, AUTH, RATE_LIMIT, TLS, STORAGE }

    static final class Result {
        final MarketQuote quote;
        final Failure failure;

        private Result(MarketQuote quote, Failure failure) {
            this.quote = quote;
            this.failure = failure;
        }

        static Result failure(Failure failure) {
            return new Result(null, failure);
        }
    }

    private final OkHttpClient client;
    private final HttpUrl endpoint;

    TwelveDataClient() {
        this(new OkHttpClient.Builder()
                        .connectTimeout(7, TimeUnit.SECONDS)
                        .callTimeout(12, TimeUnit.SECONDS)
                        .retryOnConnectionFailure(false)
                        .followRedirects(false)
                        .build(),
                HttpUrl.get("https://api.twelvedata.com/quote"));
    }

    TwelveDataClient(OkHttpClient client, HttpUrl endpoint) {
        this.client = client;
        this.endpoint = endpoint;
    }

    // Petición HTTPS. Se consulta un símbolo y se envía la clave en una cabecera.
    Call request(String apiKey, String symbol) {
        return client.newCall(new Request.Builder()
                .url(endpoint.newBuilder()
                        .addQueryParameter("symbol", symbol)
                        .addQueryParameter("interval", "1min")
                        .addQueryParameter("country", "United States")
                        .build())
                .header("Authorization", "apikey " + apiKey)
                .header("Accept", "application/json")
                .build());
    }

    // Respuesta del proveedor. Distingue la cuota, la clave y la ausencia de precio.
    Result read(Response response, String symbol, String assetId) {
        if (!response.isSuccessful()) {
            return readError(response.code());
        }
        if (response.body() == null) {
            return Result.failure(Failure.NETWORK);
        }
        try {
            JSONObject data = new JSONObject(response.body().string());
            if ("error".equals(data.optString("status"))) {
                return readError(data.optInt("code"));
            }
            if (!symbol.equals(data.optString("symbol")) || !"USD".equals(data.optString("currency"))) {
                return new Result(null, null);
            }
            return new Result(parseQuote(data, assetId), null);
        } catch (IOException | JSONException exception) {
            return Result.failure(Failure.NETWORK);
        }
    }

    private Result readError(int code) {
        switch (code) {
            case 401:
                return Result.failure(Failure.AUTH);
            case 429:
                return Result.failure(Failure.RATE_LIMIT);
            case 400:
            case 403:
            case 404:
                return new Result(null, null);
            default:
                return Result.failure(Failure.NETWORK);
        }
    }

    // Conversión de datos. Usa el cierre y la hora del último intervalo de un minuto.
    private MarketQuote parseQuote(JSONObject data, String assetId) throws JSONException {
        BigDecimal price;
        try {
            price = new BigDecimal(data.getString("close"));
        } catch (NumberFormatException exception) {
            return null;
        }
        long seconds = data.getLong("timestamp");
        if (price.signum() <= 0 || price.precision() > 16 || Math.abs((long) price.scale()) > 8
                || seconds <= 0 || seconds >= 10_000_000_000L) {
            return null;
        }
        return new MarketQuote(assetId, price.toPlainString(), Instant.ofEpochSecond(seconds).toString());
    }
}
