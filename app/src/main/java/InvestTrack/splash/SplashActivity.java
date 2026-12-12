package InvestTrack.splash;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import androidx.appcompat.app.AppCompatActivity;

import com.tuempresa.investtrack.R;

import InvestTrack.data.InvestTrackRepository;
import InvestTrack.login.LoginActivity;
import InvestTrack.utils.AccountWork;

/** Muestra la pantalla de arranque y deriva al flujo de bienvenida. */
public class SplashActivity extends AppCompatActivity {

    private static final long SPLASH_DELAY_MS = 2200;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable openLoginRunnable = this::openLogin;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);
        long earliestLogin = SystemClock.uptimeMillis() + SPLASH_DELAY_MS;
        Runnable ready = () -> {
            if (!isFinishing() && !isDestroyed()) {
                handler.postAtTime(openLoginRunnable, earliestLogin);
            }
        };
        AccountWork.submit(() -> InvestTrackRepository.getInstance(this), unused -> ready.run(), ready);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(openLoginRunnable);
        super.onDestroy();
    }

    private void openLogin() {
        startActivity(new Intent(this, LoginActivity.class));
        finish();
    }
}
