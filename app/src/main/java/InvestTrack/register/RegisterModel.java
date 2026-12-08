package InvestTrack.register;

import android.content.Context;

import InvestTrack.data.InvestTrackRepository;
import InvestTrack.data.UserEntity;

/** Consulta y crea cuentas locales mediante el repositorio. */
public class RegisterModel implements RegisterContract.Model {

    private final InvestTrackRepository repository;

    public RegisterModel(Context context) {
        repository = InvestTrackRepository.getInstance(context);
    }

    @Override
    public UserEntity createUser(String name, String email, String password) {
        return repository.createUser(name, email, password);
    }
}
