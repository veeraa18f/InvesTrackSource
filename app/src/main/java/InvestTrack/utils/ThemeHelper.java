package InvestTrack.utils;

import android.content.Context;

import androidx.appcompat.app.AppCompatDelegate;

import InvestTrack.utils.AppPreferences;

/** Aplica el tema guardado y traduce el modo claro, oscuro o del sistema a la configuración de Android. */
public final class ThemeHelper {

    private ThemeHelper() {
    }

    public static void applySavedTheme(Context context) {
        setDarkMode(AppPreferences.isDarkModeEnabled(context));
    }

    public static void setDarkMode(boolean enabled) {
        AppCompatDelegate.setDefaultNightMode(
                enabled
                        ? AppCompatDelegate.MODE_NIGHT_YES
                        : AppCompatDelegate.MODE_NIGHT_NO
        );
    }
}
