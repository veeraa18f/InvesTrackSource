package InvestTrack.map;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;
import androidx.core.location.LocationManagerCompat;
import androidx.core.os.CancellationSignal;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.ChipGroup;
import com.tuempresa.investtrack.R;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import InvestTrack.utils.BottomNavHelper;
import InvestTrack.utils.InternetAccess;

/** Coordina el mapa, el buscador de ciudades y los marcadores de cajeros y puntos de intercambio. */
public class MapActivity extends AppCompatActivity {
    private static final String ASSET_HOST = "appassets.androidplatform.net";
    private static final String ASSET_ROOT = "/assets/nearby/";
    private static final String MAP_URL = "https://" + ASSET_HOST + ASSET_ROOT + "index.html";

    private final ExecutorService network = Executors.newSingleThreadExecutor();
    private WebView map;
    private TextView status;
    private MaterialButton searchArea;
    private MaterialButton searchCity;
    private MaterialButton myLocation;
    private ChipGroup filters;
    private List<PlacesService.Place> places = Collections.emptyList();
    private boolean ready;
    private boolean searching;
    private boolean loaded;
    private final Handler main = new Handler(Looper.getMainLooper());
    private CancellationSignal locationRequest;
    private final Runnable locationTimeout = () -> completeLocation(null);
    private final ActivityResultLauncher<String[]> locationPermission = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(), permissions -> {
                if (hasLocationPermission()) {
                    locate();
                } else {
                    status.setText(R.string.map_location_denied);
                }
            });
    private double lastLat = 28.128;
    private double lastLon = -15.433;
    private int lastZoom = 14;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle(R.string.map_title);
        setContentView(R.layout.activity_map);
        BottomNavHelper.setup(this, findViewById(R.id.bottom_nav_main), R.id.menu_map);
        map = findViewById(R.id.map_content);
        status = findViewById(R.id.map_status);
        searchArea = findViewById(R.id.map_search_area);
        searchCity = findViewById(R.id.map_search_city);
        myLocation = findViewById(R.id.map_my_location);
        filters = findViewById(R.id.map_filters);
        if (savedInstanceState != null) {
            lastLat = savedInstanceState.getDouble("latitude", lastLat);
            lastLon = savedInstanceState.getDouble("longitude", lastLon);
            lastZoom = savedInstanceState.getInt("zoom", lastZoom);
            filters.check(savedInstanceState.getInt("filter", R.id.map_all));
        }
        filters.setOnCheckedStateChangeListener((group, selected) -> {
            if (loaded) {
                // Cambiar de filtro solo vuelve a dibujar los resultados de la última consulta.
                showResults();
            }
        });
        searchArea.setOnClickListener(view -> searchMap());
        searchCity.setOnClickListener(view -> askForCity());
        myLocation.setOnClickListener(view -> {
            if (hasLocationPermission()) {
                locate();
            } else {
                locationPermission.launch(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION});
            }
        });
        updateButtons();
        status.setText(R.string.map_loading);
        initializeMap();
    }

    // Mapa. Carga Leaflet en una vista web y limita la navegación a los recursos previstos.
    private void initializeMap() {
        map.getSettings().setJavaScriptEnabled(true);
        map.getSettings().setAllowFileAccess(false);
        map.getSettings().setAllowContentAccess(false);
        map.getSettings().setUserAgentString(map.getSettings().getUserAgentString() + " InvestTrack-Android/1.0");
        map.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                String path = uri.getPath();
                if (!ASSET_HOST.equals(uri.getHost()) || path == null || !path.startsWith(ASSET_ROOT)) {
                    return null;
                }
                String name = path.substring(ASSET_ROOT.length());
                String mime;
                switch (name) {
                    case "index.html": mime = "text/html"; break;
                    case "leaflet.js":
                    case "map.js": mime = "application/javascript"; break;
                    case "leaflet.css":
                    case "map.css": mime = "text/css"; break;
                    default: return new WebResourceResponse("text/plain", "UTF-8", null);
                }
                try {
                    return new WebResourceResponse(mime, "UTF-8", getAssets().open("nearby/" + name));
                } catch (IOException exception) {
                    return new WebResourceResponse("text/plain", "UTF-8", null);
                }
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri url = request.getUrl();
                if ("https".equals(url.getScheme()) && "www.openstreetmap.org".equals(url.getHost())) {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, url));
                    } catch (ActivityNotFoundException exception) {
                        Toast.makeText(MapActivity.this, R.string.map_browser_unavailable, Toast.LENGTH_SHORT).show();
                    }
                }
                return true;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                if (ready || !MAP_URL.equals(url) || isFinishing() || isDestroyed()) {
                    return;
                }
                view.evaluateJavascript("typeof visibleBounds === 'function'", result -> {
                    ready = "true".equals(result);
                    updateButtons();
                    if (ready) {
                        moveTo(lastLat, lastLon, lastZoom);
                    } else {
                        status.setText(R.string.map_error);
                    }
                });
            }
        });
        map.loadUrl(MAP_URL);
    }

    private void moveTo(double latitude, double longitude, int zoom) {
        map.evaluateJavascript("moveMap(" + latitude + "," + longitude + "," + zoom + ")", result -> searchMap());
    }

    // Búsqueda en el área visible. Obtiene los límites actuales del mapa y solicita los lugares de esa zona.
    private void searchMap() {
        if (!ready || searching || isFinishing() || isDestroyed()) {
            return;
        }
        if (!InternetAccess.isOnline(this)) {
            status.setText(R.string.map_offline);
            return;
        }
        searching = true;
        loaded = false;
        updateButtons();
        status.setText(R.string.map_loading);
        map.evaluateJavascript("viewState()", result -> {
            try {
                JSONArray state = new JSONArray(result);
                lastLat = state.getDouble(0);
                lastLon = state.getDouble(1);
                lastZoom = state.getInt(2);
            } catch (JSONException ignored) {
                // Leave the last valid map position available.
            }
        });
        map.evaluateJavascript("visibleBounds()", result -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            try {
                JSONArray bounds = new JSONArray(result);
                double south = bounds.getDouble(0);
                double west = bounds.getDouble(1);
                double north = bounds.getDouble(2);
                double east = bounds.getDouble(3);
                if (bounds.getInt(4) < 11 || north - south > 0.3 || east - west > 0.35
                        || north <= south || east <= west) {
                    endSearch(R.string.map_zoom_in);
                    return;
                }
                network.execute(() -> loadPlaces(south, west, north, east));
            } catch (JSONException exception) {
                endSearch(R.string.map_error);
            }
        });
    }

    private void loadPlaces(double south, double west, double north, double east) {
        try {
            List<PlacesService.Place> result = PlacesService.search(south, west, north, east);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                places = result;
                loaded = true;
                searching = false;
                updateButtons();
                showResults();
            });
        } catch (IOException | JSONException exception) {
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    endSearch(R.string.map_error);
                }
            });
        }
    }

    // Marcadores y resultados. Envía a Leaflet las ubicaciones y presenta el resumen de la búsqueda.
    private void showResults() {
        int selected = filters.getCheckedChipId();
        JSONArray markers = new JSONArray();
        for (PlacesService.Place place : places) {
            if ((selected == R.id.map_atms && place.exchange)
                    || (selected == R.id.map_crypto && !place.crypto)
                    || (selected == R.id.map_exchange && !place.exchange)) {
                continue;
            }
            String kind = place.exchange ? "exchange" : (place.crypto ? "crypto" : "atm");
            int category = place.exchange
                    ? (place.crypto ? R.string.map_crypto_exchange : R.string.map_exchange_place)
                    : (place.crypto ? R.string.map_crypto_place : R.string.map_atm_place);
            try {
                markers.put(new JSONObject().put("lat", place.lat).put("lon", place.lon)
                        .put("name", place.name.isEmpty() ? getString(category) : place.name)
                        .put("category", getString(category)).put("kind", kind)
                        .put("link", getString(R.string.map_open_osm)));
            } catch (JSONException ignored) {
                // Skip incomplete markers.
            }
        }
        map.evaluateJavascript("showPlaces(" + markers + ")", null);
        if (places.size() >= PlacesService.RESULT_LIMIT) {
            status.setText(R.string.map_truncated);
        } else if (markers.length() == 0) {
            status.setText(R.string.map_empty);
        } else {
            status.setText(getResources().getQuantityString(R.plurals.map_results, markers.length(), markers.length()));
        }
    }

    private void endSearch(int message) {
        searching = false;
        updateButtons();
        status.setText(message);
        map.evaluateJavascript("showPlaces([])", null);
    }

    private void updateButtons() {
        boolean available = ready && !searching && locationRequest == null;
        searchArea.setEnabled(available);
        searchCity.setEnabled(available);
        myLocation.setEnabled(available);
    }

    // Ubicación del dispositivo. Sitúa el mapa y deja la consulta de lugares bajo control del usuario.
    private boolean hasLocationPermission() {
        return hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                || hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION);
    }

    private boolean hasPermission(String permission) {
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED;
    }

    private void locate() {
        LocationManager manager = getSystemService(LocationManager.class);
        if (manager == null || !LocationManagerCompat.isLocationEnabled(manager)) {
            status.setText(R.string.map_location_unavailable);
            return;
        }
        String provider = hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                && manager.isProviderEnabled(LocationManager.GPS_PROVIDER)
                ? LocationManager.GPS_PROVIDER : LocationManager.NETWORK_PROVIDER;
        if (!manager.isProviderEnabled(provider)) {
            status.setText(R.string.map_location_unavailable);
            return;
        }
        CancellationSignal request = new CancellationSignal();
        locationRequest = request;
        updateButtons();
        status.setText(R.string.map_location_loading);
        main.postDelayed(locationTimeout, 12_000);
        try {
            LocationManagerCompat.getCurrentLocation(manager, provider, request,
                    ContextCompat.getMainExecutor(this), location -> {
                        if (locationRequest == request) {
                            completeLocation(location);
                        }
                    });
        } catch (IllegalArgumentException | SecurityException exception) {
            completeLocation(null);
        }
    }

    private void completeLocation(Location location) {
        if (locationRequest == null) {
            return;
        }
        cancelLocationRequest();
        updateButtons();
        if (location == null) {
            status.setText(R.string.map_location_unavailable);
            return;
        }
        lastLat = location.getLatitude();
        lastLon = location.getLongitude();
        lastZoom = 14;
        map.evaluateJavascript("showMyLocation(" + lastLat + "," + lastLon + ")", null);
        status.setText(R.string.map_location_ready);
    }

    private void cancelLocationRequest() {
        main.removeCallbacks(locationTimeout);
        if (locationRequest != null) {
            CancellationSignal request = locationRequest;
            locationRequest = null;
            request.cancel();
        }
    }

    // Búsqueda por ciudad. Convierte el nombre escrito en una posición del mapa.
    private void askForCity() {
        EditText input = new EditText(this);
        input.setHint(R.string.map_city_hint);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        new AlertDialog.Builder(this).setTitle(R.string.map_search_city)
                .setView(input)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.map_search, (dialog, which) -> {
                    String city = input.getText().toString().trim();
                    if (!city.isEmpty()) {
                        findCity(city);
                    }
                }).show();
    }

    private void findCity(String city) {
        if (!InternetAccess.isOnline(this)) {
            status.setText(R.string.map_offline);
            return;
        }
        if (!Geocoder.isPresent()) {
            Toast.makeText(this, R.string.map_city_failed, Toast.LENGTH_LONG).show();
            return;
        }
        searchCity.setEnabled(false);
        searchArea.setEnabled(false);
        status.setText(R.string.map_loading);
        Geocoder geocoder = new Geocoder(this);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            geocoder.getFromLocationName(city, 1, new Geocoder.GeocodeListener() {
                @Override
                public void onGeocode(List<Address> addresses) {
                    showCity(addresses);
                }

                @Override
                public void onError(String errorMessage) {
                    showCity(Collections.emptyList());
                }
            });
        } else {
            network.execute(() -> lookupCity(geocoder, city));
        }
    }

    @SuppressWarnings("deprecation")
    private void lookupCity(Geocoder geocoder, String city) {
        try {
            showCity(geocoder.getFromLocationName(city, 1));
        } catch (IOException | IllegalArgumentException exception) {
            showCity(Collections.emptyList());
        }
    }

    private void showCity(List<Address> addresses) {
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            updateButtons();
            Address address = addresses == null || addresses.isEmpty() ? null : addresses.get(0);
            if (address != null && address.hasLatitude() && address.hasLongitude()) {
                moveTo(address.getLatitude(), address.getLongitude(), 14);
            } else {
                status.setText(R.string.map_city_failed);
            }
        });
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        outState.putDouble("latitude", lastLat);
        outState.putDouble("longitude", lastLon);
        outState.putInt("zoom", lastZoom);
        outState.putInt("filter", filters.getCheckedChipId());
        super.onSaveInstanceState(outState);
    }

    @Override
    protected void onDestroy() {
        cancelLocationRequest();
        network.shutdown();
        ((android.view.ViewGroup) map.getParent()).removeView(map);
        map.destroy();
        super.onDestroy();
    }
}
