package InvestTrack.login;

import android.content.Context;

import InvestTrack.data.InvestTrackRepository;
import InvestTrack.data.UserEntity;
import InvestTrack.utils.AppPreferences;

/** Consulta las credenciales en el repositorio y registra la sesión activa. */
public class LoginModel implements LoginContract.Model {

    private final Context context;
    private final InvestTrackRepository repository;

    public LoginModel(Context context) {
        this.context = context.getApplicationContext();
        repository = InvestTrackRepository.getInstance(context);
    }

    @Override
    public UserEntity authenticateUser(String email, String password) {
        return repository.authenticateUser(email, password);
    }

    @Override
    public void setLoggedIn(String userId) {
        AppPreferences.setLoggedIn(context, true, userId);
    }

    @Override
    public void enableGuestMode() {
        AppPreferences.enableGuestMode(context);
    }
}
