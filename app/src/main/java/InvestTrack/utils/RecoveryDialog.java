package InvestTrack.utils;

import android.content.Context;
import android.view.WindowManager;

import androidx.appcompat.app.AlertDialog;

import com.tuempresa.investtrack.R;

/** Muestra el código de la cuenta sin incluirlo en estados guardados ni capturas. */
public final class RecoveryDialog {
    private RecoveryDialog() {}

    public static void show(Context context, String code, Runnable onClose) {
        AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle(R.string.recovery_code_hint)
                .setMessage(context.getString(R.string.recovery_code_message, code))
                .setPositiveButton(android.R.string.ok, (ignored, which) -> onClose.run())
                .setCancelable(false)
                .create();
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        }
    }
}
