package InvestTrack.simulation;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import com.tuempresa.investtrack.R;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLPeerUnverifiedException;

import InvestTrack.data.Asset;
import InvestTrack.data.InvestTrackRepository;
import InvestTrack.data.MarketQuote;
import InvestTrack.utils.InternetAccess;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.Response;

/** Coordina los precios que muestran Mercado, Favoritos y la cartera simulada. */
public final class LiveMarket {
    private static final String TAG = "LiveMarket";

    public interface Listener {
        void onMarketChanged(Map<String, MarketQuote> quotes, int status);
    }

    private static final String DEMO_SYMBOL = "AAPL";
    private static final long REFRESH_MS = 60_000;
    private static final long DEMO_REFRESH_MS = 120_000;
    // Ocho segundos entre peticiones permiten como máximo ocho créditos por minuto.
    private static final long MIN_REQUEST_SPACING_MS = 8_000;
    private static LiveMarket instance;

    private final Context context;
    private final ConnectivityManager connectivity;
    private final InvestTrackRepository repository;
    private final MarketRequestBudget budget;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService storage = Executors.newSingleThreadExecutor();
    private final Map<String, MarketQuote> quotes = new HashMap<>();
    private final Map<Listener, Map<String, String>> listeners = new LinkedHashMap<>();
    private final TwelveDataClient client = new TwelveDataClient();

    private final Runnable refresh = this::refresh;
    private final ConnectivityManager.NetworkCallback networkCallback = new ConnectivityManager.NetworkCallback() {
        @Override public void onCapabilitiesChanged(Network network, NetworkCapabilities capabilities) {
            main.post(LiveMarket.this::updateConnection);
        }

        @Override public void onLost(Network network) {
            main.post(LiveMarket.this::updateConnection);
        }
    };
    private Map<String, String> symbols = Collections.emptyMap();
    private List<Map.Entry<String, String>> queue = Collections.emptyList();
    private Call activeRequest;
    private String apiKey;
    private boolean keyLoaded;
    private boolean readingKey;
    private int keyGeneration;
    private boolean blocked;
    private boolean online;
    private int offset;
    private long lastRequestAt = -MIN_REQUEST_SPACING_MS;
    private long cycleStartedAt;
    private long nextDemoRequestAt;
    private long nextRequestAt;
    private long retryAt;
    private int status = R.string.market_live_connecting;

    private LiveMarket(Context context) {
        this.context = context.getApplicationContext();
        connectivity = this.context.getSystemService(ConnectivityManager.class);
        repository = InvestTrackRepository.getInstance(this.context);
        budget = new MarketRequestBudget(this.context);
        storage.execute(() -> {
            Map<String, MarketQuote> cached = repository.getMarketQuotes();
            main.post(() -> {
                for (MarketQuote quote : cached.values()) {
                    useQuote(quote);
                }
                changeStatus(status);
            });
        });
    }

    public static LiveMarket get(Context context) {
        if (instance == null) {
            instance = new LiveMarket(context);
        }
        return instance;
    }

    // Pantallas activas. Se comparten los datos y se cancela la red al salir de la última.
    public void addListener(Listener listener, Collection<Asset> stocks) {
        if (listeners.isEmpty()) {
            online = InternetAccess.isOnline(context);
            if (connectivity != null) connectivity.registerDefaultNetworkCallback(networkCallback);
        }
        listeners.put(listener, asSymbols(stocks));
        listener.onMarketChanged(new HashMap<>(quotes), displayStatus());
        rebuildSymbols();
    }

    public void updateStocks(Listener listener, Collection<Asset> stocks) {
        if (listeners.containsKey(listener)) {
            listeners.put(listener, asSymbols(stocks));
            rebuildSymbols();
        }
    }

    public void removeListener(Listener listener) {
        if (listeners.remove(listener) == null) return;
        rebuildSymbols();
        if (listeners.isEmpty()) {
            if (connectivity != null) connectivity.unregisterNetworkCallback(networkCallback);
            cancelRefresh();
            forgetKey();
        }
    }

    void keyChanged() {
        cancelRefresh();
        forgetKey();
        blocked = false;
        retryAt = 0;
        offset = 0;
        nextRequestAt = lastRequestAt + MIN_REQUEST_SPACING_MS;
        schedule(0);
    }

    // Reintento manual de errores de conexión. Respeta la cuota y la separación de peticiones.
    static boolean canRetry(int state) {
        return state == R.string.market_live_reconnecting || state == R.string.market_live_tls_error
                || state == R.string.market_live_storage_error;
    }

    void retry() {
        if (!canRetry(status) || activeRequest != null || blocked) {
            return;
        }
        retryAt = 0;
        nextDemoRequestAt = 0;
        nextRequestAt = lastRequestAt + MIN_REQUEST_SPACING_MS;
        changeStatus(R.string.market_live_connecting);
        schedule(0);
    }

    private Map<String, String> asSymbols(Collection<Asset> stocks) {
        Map<String, String> result = new LinkedHashMap<>();
        for (Asset stock : stocks) {
            if ("Stock".equals(stock.getType()) && !PracticeMarket.SYMBOL.equals(stock.getTicker())) {
                result.put(stock.getTicker(), stock.getId());
            }
        }
        return result;
    }

    // Cola de trabajo. Cada símbolo aparece una sola vez aunque lo pidan varias pantallas.
    private void rebuildSymbols() {
        Map<String, String> requested = new LinkedHashMap<>();
        for (Map<String, String> visible : listeners.values()) {
            requested.putAll(visible);
        }
        if (!requested.equals(symbols)) {
            symbols = requested;
            queue = new ArrayList<>(requested.entrySet());
            offset = 0;
            nextRequestAt = lastRequestAt + MIN_REQUEST_SPACING_MS;
            cancelRefresh();
        }
        schedule(200);
    }

    private void schedule(long delay) {
        main.removeCallbacks(refresh);
        if (online && !listeners.isEmpty() && activeRequest == null && !blocked) {
            long remaining = Math.max(nextRequestAt, retryAt) - SystemClock.elapsedRealtime();
            main.postDelayed(refresh, Math.max(delay, remaining));
        }
    }

    // Actualización. Se recorre la cola sin bloquear la interfaz con llamadas de red.
    private void refresh() {
        if (!online || listeners.isEmpty() || blocked || activeRequest != null) {
            return;
        }
        if (!keyLoaded) {
            loadKey();
            return;
        }
        boolean demo = apiKey == null;
        if (demo && !symbols.containsKey(DEMO_SYMBOL)) {
            changeStatus(R.string.market_live_configure);
            return;
        }
        if (queue.isEmpty()) {
            changeStatus(R.string.market_live_idle);
            return;
        }

        long now = SystemClock.elapsedRealtime();
        String symbol = demo ? DEMO_SYMBOL : queue.get(offset).getKey();
        String assetId = symbols.get(symbol);
        if (demo && now < nextDemoRequestAt) {
            if (quotes.containsKey(assetId)) {
                changeStatus(R.string.market_live_demo);
            }
            nextRequestAt = nextDemoRequestAt;
            schedule(0);
            return;
        }
        long wallTime = System.currentTimeMillis();
        if (!demo && !budget.tryUseCredit(wallTime)) {
            retryAt = now + MarketRequestBudget.untilReset(wallTime);
            changeStatus(R.string.market_live_daily_limit);
            schedule(0);
            return;
        }
        lastRequestAt = now;
        if (demo) {
            nextDemoRequestAt = now + DEMO_REFRESH_MS;
        }
        if (offset == 0) {
            cycleStartedAt = lastRequestAt;
        }
        nextRequestAt = lastRequestAt + MIN_REQUEST_SPACING_MS;
        if (status != R.string.market_live_connected && status != R.string.market_live_demo) {
            changeStatus(R.string.market_live_connecting);
        }
        activeRequest = client.request(demo ? "demo" : apiKey, symbol);
        activeRequest.enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException exception) {
                if (!call.isCanceled()) {
                    Log.w(TAG, "Error al conectar con Twelve Data: " + exception.getClass().getSimpleName());
                }
                TwelveDataClient.Failure failure = exception instanceof SSLHandshakeException
                        || exception instanceof SSLPeerUnverifiedException
                        ? TwelveDataClient.Failure.TLS : TwelveDataClient.Failure.NETWORK;
                main.post(() -> handleResult(call, demo, TwelveDataClient.Result.failure(failure)));
            }

            @Override
            public void onResponse(Call call, Response response) {
                TwelveDataClient.Result result;
                try (Response received = response) {
                    result = client.read(received, symbol, assetId);
                }
                if (result.quote != null && !call.isCanceled()) {
                    try {
                        repository.saveMarketQuotes(Collections.singletonList(result.quote));
                    } catch (RuntimeException exception) {
                        main.post(() -> handleResult(call, demo,
                                TwelveDataClient.Result.failure(TwelveDataClient.Failure.STORAGE)));
                        return;
                    }
                }
                main.post(() -> handleResult(call, demo, result));
            }
        });
    }

    // Resultados y reintentos. Un fallo conserva los últimos precios válidos de Room.
    private void handleResult(Call call, boolean demo, TwelveDataClient.Result result) {
        boolean updated = useQuote(result.quote);
        if (activeRequest != call) {
            if (updated) {
                changeStatus(status);
            }
            return;
        }
        activeRequest = null;
        if (result.failure == null) {
            if (demo) {
                nextRequestAt = Math.max(nextRequestAt, nextDemoRequestAt);
                changeStatus(result.quote == null ? R.string.market_live_configure : R.string.market_live_demo);
            } else {
                offset++;
                if (offset >= queue.size()) {
                    offset = 0;
                    nextRequestAt = Math.max(nextRequestAt, cycleStartedAt + REFRESH_MS);
                }
                changeStatus(R.string.market_live_connected);
            }
        } else {
            switch (result.failure) {
                case AUTH:
                    if (demo) {
                        retryAt = nextDemoRequestAt;
                        changeStatus(R.string.market_live_configure);
                    } else {
                        block(R.string.market_live_auth_failed);
                    }
                    break;
                case RATE_LIMIT: backOff(R.string.market_live_rate_limit); break;
                case NETWORK: backOff(R.string.market_live_reconnecting); break;
                case TLS: backOff(R.string.market_live_tls_error); break;
                case STORAGE: backOff(R.string.market_live_storage_error); break;
            }
        }
        schedule(0);
    }

    private void backOff(int message) {
        retryAt = SystemClock.elapsedRealtime() + REFRESH_MS;
        changeStatus(message);
    }

    // Estar sin red pausa las consultas sin borrar la caché ni el límite del proveedor.
    private void updateConnection() {
        if (listeners.isEmpty()) return;
        boolean available = InternetAccess.isOnline(context);
        if (available == online) return;
        online = available;
        if (!online) {
            cancelRefresh();
        } else {
            if (canRetry(status)) retryAt = 0;
            nextDemoRequestAt = 0;
            nextRequestAt = lastRequestAt + MIN_REQUEST_SPACING_MS;
            schedule(0);
        }
        changeStatus(status);
    }

    void publishPracticeQuote(MarketQuote quote) {
        if (useQuote(quote)) {
            changeStatus(status);
        }
    }

    private boolean useQuote(MarketQuote quote) {
        if (quote == null || !quote.isNewerThan(quotes.get(quote.assetId))) {
            return false;
        }
        quotes.put(quote.assetId, quote);
        return true;
    }

    // Keystore se lee en segundo plano. La generación evita aplicar una clave anterior.
    private void loadKey() {
        if (readingKey) {
            return;
        }
        readingKey = true;
        int generation = keyGeneration;
        storage.execute(() -> {
            try {
                String loaded = TwelveDataKey.read(context);
                main.post(() -> {
                    if (generation == keyGeneration) {
                        apiKey = loaded;
                        keyLoaded = true;
                        readingKey = false;
                        schedule(0);
                    }
                });
            } catch (IOException | GeneralSecurityException exception) {
                main.post(() -> {
                    if (generation == keyGeneration) {
                        readingKey = false;
                        block(R.string.market_live_credentials_error);
                    }
                });
            }
        });
    }

    private void forgetKey() {
        keyGeneration++;
        apiKey = null;
        keyLoaded = false;
        readingKey = false;
    }

    private void block(int status) {
        blocked = true;
        changeStatus(status);
    }

    private void cancelRefresh() {
        main.removeCallbacks(refresh);
        if (activeRequest != null) {
            activeRequest.cancel();
            activeRequest = null;
        }
    }

    private void changeStatus(int status) {
        this.status = status;
        Map<String, MarketQuote> snapshot = Collections.unmodifiableMap(new HashMap<>(quotes));
        for (Listener listener : new ArrayList<>(listeners.keySet())) {
            listener.onMarketChanged(snapshot, displayStatus());
        }
    }

    private int displayStatus() {
        return online ? status : R.string.market_live_offline;
    }
}
