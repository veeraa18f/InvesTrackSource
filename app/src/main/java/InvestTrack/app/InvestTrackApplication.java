package InvestTrack.app;

import android.app.Application;

import InvestTrack.utils.LanguageHelper;
import InvestTrack.utils.ThemeHelper;

/** Inicializa la aplicación y aplica las preferencias que deben estar disponibles al arrancar. */
public class InvestTrackApplication extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        LanguageHelper.applySavedLanguage(this);
        ThemeHelper.applySavedTheme(this);
    }
}
