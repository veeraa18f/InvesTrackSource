package InvestTrack.simulation;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.concurrent.TimeUnit;

/** Cuenta las solicitudes de la clave personal y reinicia el límite a medianoche UTC. */
final class MarketRequestBudget {
    private static final int DAILY_LIMIT = 800;
    private static final long DAY_MS = TimeUnit.DAYS.toMillis(1);
    private static final String DAY = "utc_day";
    private static final String REQUESTS = "requests";

    private final SharedPreferences preferences;

    MarketRequestBudget(Context context) {
        preferences = context.getSharedPreferences("twelve_data_budget", Context.MODE_PRIVATE);
    }

    boolean tryUseCredit(long wallTime) {
        long day = Math.floorDiv(wallTime, DAY_MS);
        int used = preferences.getLong(DAY, -1) == day ? preferences.getInt(REQUESTS, 0) : 0;
        if (used >= DAILY_LIMIT) {
            return false;
        }
        preferences.edit().putLong(DAY, day).putInt(REQUESTS, used + 1).apply();
        return true;
    }

    static long untilReset(long wallTime) {
        return DAY_MS - Math.floorMod(wallTime, DAY_MS);
    }
}
