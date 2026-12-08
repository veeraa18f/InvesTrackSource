package InvestTrack.simulation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import okhttp3.OkHttpClient;
import okhttp3.Response;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

/** Reproduce las respuestas HTTP de Twelve Data para comprobar la app sin credenciales reales. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class TwelveDataClientTest {
    @Test
    public void requestsAnActionWithTheKeyInAHeaderAndReadsItsPriceAndTime() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            server.enqueue(new MockResponse().setBody(
                    "{\"symbol\":\"ASTS\",\"currency\":\"USD\",\"close\":\"65.25\",\"timestamp\":1796155200}"));
            TwelveDataClient client = new TwelveDataClient(new OkHttpClient(), server.url("/quote"));
            TwelveDataClient.Result result = read(client);

            assertNull(result.failure);
            assertEquals("market-asts", result.quote.assetId);
            assertEquals("65.25", result.quote.price);
            assertEquals("2026-12-01T20:00:00Z", result.quote.timestamp);
            RecordedRequest request = server.takeRequest();
            assertEquals("ASTS", request.getRequestUrl().queryParameter("symbol"));
            assertEquals("1min", request.getRequestUrl().queryParameter("interval"));
            assertEquals("United States", request.getRequestUrl().queryParameter("country"));
            assertNull(request.getRequestUrl().queryParameter("apikey"));
            assertEquals("apikey test-key", request.getHeader("Authorization"));
        }
    }

    @Test
    public void distinguishesMissingPricesAuthenticationAndRateLimits() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            TwelveDataClient client = new TwelveDataClient(new OkHttpClient(), server.url("/quote"));
            server.enqueue(new MockResponse().setBody(
                    "{\"symbol\":\"ASTS\",\"currency\":\"CAD\",\"close\":\"10\",\"timestamp\":1796155200}"));
            server.enqueue(new MockResponse().setResponseCode(401));
            server.enqueue(new MockResponse().setBody("{\"status\":\"error\",\"code\":401}"));
            server.enqueue(new MockResponse().setBody("{\"status\":\"error\",\"code\":404}"));
            server.enqueue(new MockResponse().setResponseCode(429));

            TwelveDataClient.Result empty = read(client);
            assertNull(empty.quote);
            assertNull(empty.failure);
            assertEquals(TwelveDataClient.Failure.AUTH, read(client).failure);
            assertEquals(TwelveDataClient.Failure.AUTH, read(client).failure);
            TwelveDataClient.Result unavailable = read(client);
            assertNull(unavailable.quote);
            assertNull(unavailable.failure);
            assertEquals(TwelveDataClient.Failure.RATE_LIMIT, read(client).failure);
        }
    }

    private TwelveDataClient.Result read(TwelveDataClient client) throws Exception {
        try (Response response = client.request("test-key", "ASTS").execute()) {
            return client.read(response, "ASTS", "market-asts");
        }
    }
}
