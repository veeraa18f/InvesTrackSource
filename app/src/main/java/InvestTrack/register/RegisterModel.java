package InvestTrack.register;

import android.content.Context;

import InvestTrack.data.InvestTrackRepository;

/** Consulta y crea cuentas locales mediante el repositorio. */
public class RegisterModel implements RegisterContract.Model {

    private final Context context;

    public RegisterModel(Context context) {
        this.context = context.getApplicationContext();
    }

    @Override
    public String registerUser(String name, String email, String password) {
        return InvestTrackRepository.getInstance(context).registerUser(name, email, password);
    }
}
