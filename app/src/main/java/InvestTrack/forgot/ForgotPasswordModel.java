package InvestTrack.forgot;

import android.content.Context;

import InvestTrack.data.InvestTrackRepository;

/** Consulta las cuentas locales y delega el cambio de contraseña en el repositorio. */
public class ForgotPasswordModel implements ForgotPasswordContract.Model {

    private final Context context;

    public ForgotPasswordModel(Context context) {
        this.context = context.getApplicationContext();
    }

    @Override
    public boolean resetPassword(String email, String code, String password) {
        return InvestTrackRepository.getInstance(context).resetPassword(email, code, password);
    }
}
