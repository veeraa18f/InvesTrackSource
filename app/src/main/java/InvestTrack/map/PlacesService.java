package InvestTrack.map;

import android.net.Uri;
import android.os.SystemClock;
import android.util.Log;
import android.util.LruCache;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import InvestTrack.utils.PublicJson;

/** Consulta OpenStreetMap mediante Overpass y traduce los resultados a cajeros y puntos de intercambio. */
final class PlacesService {
    static final int RESULT_LIMIT = 300;
    private static final long CACHE_DURATION_MS = 5 * 60 * 1000;
    private static final LruCache<String, CachedPlaces> recent = new LruCache<>(12);
    private static final String OVERPASS_FRANCE = "https://overpass.openstreetmap.fr/api/interpreter";
    private static final String OVERPASS_PRIVATE_COFFEE = "https://overpass.private.coffee/api/interpreter";
    private static final String[] ENDPOINTS = {
            OVERPASS_FRANCE, OVERPASS_PRIVATE_COFFEE
    };
    private static final String[] CANARY_ISLANDS_ENDPOINTS = {
            "https://ovp.dresel.systems/api-af/interpreter",
            OVERPASS_FRANCE, OVERPASS_PRIVATE_COFFEE
    };

    // Consulta a Overpass. Reutiliza búsquedas recientes y prueba los servidores previstos para el mapa.
    static List<Place> search(double south, double west, double north, double east)
            throws JSONException, IOException {
        String bounds = String.format(Locale.ROOT, "(%.5f,%.5f,%.5f,%.5f)", south, west, north, east);
        CachedPlaces cached = recent.get(bounds);
        if (cached != null && SystemClock.elapsedRealtime() - cached.loadedAt < CACHE_DURATION_MS) {
            return cached.places;
        }
        String query = "[out:json][timeout:8];("
                + "nwr[amenity=atm]" + bounds + ";"
                + "nwr[atm=yes]" + bounds + ";"
                + "nwr[amenity=bureau_de_change]" + bounds + ";"
                + "nwr[amenity=vending_machine][vending~\"bitcoin|cryptocurrency\"]" + bounds + ";"
                + ");out center " + RESULT_LIMIT + ";";

        // El extracto africano incluye Canarias. Solo se usa si cubre toda la zona consultada.
        String[] endpoints = south >= 27 && north <= 30 && west >= -19 && east <= -12
                ? CANARY_ISLANDS_ENDPOINTS : ENDPOINTS;
        for (String endpoint : endpoints) {
            Uri url = Uri.parse(endpoint).buildUpon().appendQueryParameter("data", query).build();
            try {
                List<Place> places = Collections.unmodifiableList(parse(PublicJson.object(url.toString())));
                recent.put(bounds, new CachedPlaces(places));
                return places;
            } catch (IOException | JSONException exception) {
                Log.w("InvestTrackMap", "Unable to load places from " + url.getHost() + ": "
                        + exception.getClass().getSimpleName() + " (" + exception.getMessage() + ")");
                if (endpoint.equals(endpoints[endpoints.length - 1])) {
                    throw exception;
                }
            }
        }
        throw new IOException("No map endpoint");
    }

    // Lectura de resultados. Identifica el tipo de cada lugar y recoge sus coordenadas.
    static List<Place> parse(JSONObject response) throws JSONException, IOException {
        if (response.has("remark")) {
            throw new IOException("Overpass request incomplete");
        }
        JSONArray elements = response.getJSONArray("elements");
        List<Place> places = new ArrayList<>();
        for (int index = 0; index < elements.length(); index++) {
            JSONObject element = elements.optJSONObject(index);
            if (element == null || element.optJSONObject("tags") == null) {
                continue;
            }
            JSONObject tags = element.getJSONObject("tags");
            JSONObject center = element.optJSONObject("center");
            JSONObject coordinates = center == null ? element : center;
            double latitude = coordinates.optDouble("lat");
            double longitude = coordinates.optDouble("lon");
            if (!Double.isFinite(latitude) || !Double.isFinite(longitude)
                    || Math.abs(latitude) > 90 || Math.abs(longitude) > 180) {
                continue;
            }
            String vending = tags.optString("vending");
            boolean crypto = "yes".equals(tags.optString("currency:XBT"))
                    || "yes".equals(tags.optString("currency:BTC"))
                    || "yes".equals(tags.optString("payment:bitcoin"))
                    || "yes".equals(tags.optString("payment:cryptocurrencies"))
                    || vending.contains("bitcoin") || vending.contains("cryptocurrency");
            boolean exchange = "bureau_de_change".equals(tags.optString("amenity"));
            boolean atm = "atm".equals(tags.optString("amenity")) || "yes".equals(tags.optString("atm"));
            if (!exchange && !atm && !crypto) {
                continue;
            }
            String label = tags.optString("name", "").trim();
            if (label.isEmpty()) {
                label = tags.optString("operator", "").trim();
            }
            places.add(new Place(latitude, longitude, label, crypto, exchange));
        }
        return places;
    }

    private static final class CachedPlaces {
        final long loadedAt = SystemClock.elapsedRealtime();
        final List<Place> places;

        CachedPlaces(List<Place> places) {
            this.places = places;
        }
    }

    static final class Place {
        final double lat;
        final double lon;
        final String name;
        final boolean crypto;
        final boolean exchange;

        Place(double lat, double lon, String name, boolean crypto, boolean exchange) {
            this.lat = lat;
            this.lon = lon;
            this.name = name;
            this.crypto = crypto;
            this.exchange = exchange;
        }
    }
}
