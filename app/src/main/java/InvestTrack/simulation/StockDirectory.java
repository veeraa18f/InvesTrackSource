package InvestTrack.simulation;

import android.content.Context;
import android.util.AtomicFile;
import android.util.Log;

import InvestTrack.utils.InternetAccess;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/** Carga el directorio de acciones estadounidenses y permite buscar por símbolo o nombre. */
final class StockDirectory {
    private static final String TAG = "StockDirectory";
    private static final String DIRECTORY_URL = "https://www.nasdaqtrader.com/dynamic/SymDir/";
    private static final long CACHE_MS = TimeUnit.HOURS.toMillis(12);
    private static final int MAX_BYTES = 3 * 1024 * 1024;
    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern SEPARATORS = Pattern.compile("[^a-z0-9]+");
    private static final Pattern SYMBOL = Pattern.compile("[A-Z0-9][A-Z0-9.\\-]{0,15}");
    private static final OkHttpClient client = new OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS).callTimeout(10, TimeUnit.SECONDS)
            .followRedirects(false).build();

    private StockDirectory() { }

    static List<Entry> examples() {
        List<Entry> entries = new ArrayList<>();
        entries.add(new Entry("ASTS", "AST SpaceMobile, Inc."));
        entries.add(new Entry("SOFI", "SoFi Technologies, Inc."));
        return entries;
    }

    // Origen de los símbolos. Intenta actualizar el directorio y recurre a la copia local si la descarga falla.
    static synchronized List<Entry> load(Context context) {
        Map<String, Entry> entries = new TreeMap<>();
        for (Entry example : examples()) {
            entries.put(example.symbol, example);
        }
        boolean online = InternetAccess.isOnline(context);
        loadFile(context, "nasdaqlisted.txt", false, entries, online);
        loadFile(context, "otherlisted.txt", true, entries, online);
        return new ArrayList<>(entries.values());
    }

    private static void loadFile(Context context, String filename, boolean other, Map<String, Entry> entries, boolean online) {
        File path = new File(context.getCacheDir(), filename);
        AtomicFile cache = new AtomicFile(path);
        if (online && (!path.isFile() || System.currentTimeMillis() - path.lastModified() >= CACHE_MS)) {
            try {
                byte[] data = download(filename);
                List<Entry> refreshed = parse(new String(data, StandardCharsets.UTF_8), other);
                if (!refreshed.isEmpty()) {
                    try {
                        save(cache, data);
                    } catch (IOException ignored) {
                        // This session can still use the downloaded directory.
                    }
                    merge(entries, refreshed);
                    return;
                }
            } catch (IOException exception) {
                Log.w(TAG, "Could not refresh " + filename, exception);
            }
        }
        try {
            List<Entry> cached = parse(new String(cache.readFully(), StandardCharsets.UTF_8), other);
            if (!cached.isEmpty()) {
                merge(entries, cached);
                return;
            }
        } catch (IOException ignored) {
            // Use the packaged Nasdaq Trader symbol snapshot if there is no previous download.
        }
        try (InputStream asset = context.getAssets().open("market/" + filename)) {
            merge(entries, parse(new InputStreamReader(asset, StandardCharsets.UTF_8), other));
        } catch (IOException exception) {
            Log.w(TAG, "Could not read the packaged " + filename, exception);
        }
    }

    private static byte[] download(String filename) throws IOException {
        Request request = new Request.Builder().url(DIRECTORY_URL + filename)
                .header("User-Agent", "InvestTrack-Android/1.0").build();
        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful() || response.body() == null) {
                throw new IOException("Stock directory returned HTTP " + response.code());
            }
            try (InputStream input = response.body().byteStream();
                 ByteArrayOutputStream data = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    if (data.size() + count > MAX_BYTES) {
                        throw new IOException("Unexpected stock directory size");
                    }
                    data.write(buffer, 0, count);
                }
                return data.toByteArray();
            }
        }
    }

    private static void save(AtomicFile cache, byte[] data) throws IOException {
        FileOutputStream output = cache.startWrite();
        try {
            output.write(data);
            cache.finishWrite(output);
        } catch (IOException exception) {
            cache.failWrite(output);
            throw exception;
        }
    }

    private static void merge(Map<String, Entry> target, List<Entry> entries) {
        for (Entry entry : entries) {
            target.put(entry.symbol, entry);
        }
    }

    // Lectura del fichero. Identifica las columnas de cada bolsa y descarta los símbolos de prueba.
    static List<Entry> parse(String text, boolean other) throws IOException {
        return parse(new StringReader(text), other);
    }

    private static List<Entry> parse(Reader source, boolean other) throws IOException {
        List<Entry> entries = new ArrayList<>();
        try (BufferedReader lines = new BufferedReader(source)) {
            String heading = lines.readLine();
            String expected = other ? "ACT Symbol|Security Name|" : "Symbol|Security Name|";
            if (heading == null || !heading.startsWith(expected)) {
                return entries;
            }
            String line;
            while ((line = lines.readLine()) != null) {
                String[] columns = line.split("\\|", -1);
                int testIssue = other ? 6 : 3;
                if (columns.length <= testIssue || !"N".equals(columns[testIssue])) {
                    continue;
                }
                String symbol = other && columns.length > 7 ? columns[7] : columns[0];
                if (SYMBOL.matcher(symbol).matches() && !columns[1].trim().isEmpty()) {
                    entries.add(new Entry(symbol, columns[1].trim()));
                }
            }
        }
        return entries;
    }

    // Búsqueda. Prioriza coincidencias exactas y admite pequeñas variaciones en nombres y símbolos.
    static List<Entry> search(List<Entry> directory, String query, int limit) {
        String symbol = query.trim().toUpperCase(Locale.ROOT);
        String words = normalize(query);
        if (words.isEmpty()) {
            return new ArrayList<>();
        }
        List<Match> matches = new ArrayList<>();
        String[] terms = phonetic(words).split(" ");
        for (Entry entry : directory) {
            int rank;
            if (entry.symbol.equals(symbol)) {
                rank = 0;
            } else if (entry.symbol.startsWith(symbol)) {
                rank = 1;
            } else if (entry.normalizedName.startsWith(words)) {
                rank = 2;
            } else if (entry.normalizedName.contains(words)) {
                rank = 3;
            } else if (symbol.length() >= 4 && withinOneEdit(symbol, entry.symbol)) {
                rank = 4;
            } else if (words.length() >= 4 && matchesWords(terms, entry.phoneticWords)) {
                rank = 5;
            } else {
                continue;
            }
            matches.add(new Match(entry, rank));
        }
        matches.sort(Comparator.comparingInt((Match match) -> match.rank)
                .thenComparingInt(match -> match.entry.symbol.length()).thenComparing(match -> match.entry.symbol));
        List<Entry> results = new ArrayList<>();
        for (int index = 0; index < matches.size() && index < limit; index++) {
            results.add(matches.get(index).entry);
        }
        return results;
    }

    private static boolean matchesWords(String[] terms, String[] name) {
        for (String term : terms) {
            boolean found = false;
            for (String word : name) {
                if (word.startsWith(term) || (term.length() >= 4 && withinOneEdit(term, word))) {
                    found = true;
                    break;
                }
            }
            if (!found) {
                return false;
            }
        }
        return true;
    }

    private static boolean withinOneEdit(String first, String second) {
        if (first.length() > second.length()) {
            return withinOneEdit(second, first);
        }
        if (second.length() - first.length() > 1) {
            return false;
        }
        int i = 0;
        int j = 0;
        boolean mismatch = false;
        while (i < first.length() && j < second.length()) {
            if (first.charAt(i) == second.charAt(j)) {
                i++;
            } else if (mismatch) {
                return false;
            } else {
                mismatch = true;
                if (first.length() == second.length()) {
                    i++;
                }
            }
            j++;
        }
        return true;
    }

    private static String normalize(String value) {
        String text = Normalizer.normalize(value, Normalizer.Form.NFD).toLowerCase(Locale.ROOT);
        return SEPARATORS.matcher(MARKS.matcher(text).replaceAll("")).replaceAll(" ").trim();
    }

    private static String phonetic(String name) {
        return name.replace("ph", "f");
    }

    static final class Entry {
        final String symbol;
        final String name;
        private final String normalizedName;
        private final String[] phoneticWords;

        Entry(String symbol, String name) {
            this.symbol = symbol;
            this.name = name;
            normalizedName = normalize(name);
            phoneticWords = phonetic(normalizedName).split(" ");
        }
    }

    private static final class Match {
        final Entry entry;
        final int rank;

        Match(Entry entry, int rank) {
            this.entry = entry;
            this.rank = rank;
        }
    }
}
