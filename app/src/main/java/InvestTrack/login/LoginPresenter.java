package InvestTrack.login;

import android.content.Context;

import java.lang.ref.WeakReference;
import java.util.Locale;

import InvestTrack.data.UserEntity;
import InvestTrack.utils.AccountWork;
import InvestTrack.utils.InputValidator;
import com.tuempresa.investtrack.R;

/** Valida las credenciales locales y coordina el inicio de sesión o el acceso como invitado. */
public class LoginPresenter implements LoginContract.Presenter {

    private final Context context;
    private WeakReference<LoginContract.View> view;
    private LoginContract.Model model;
    private boolean working;

    public LoginPresenter(Context context) {
        this.context = context;
    }

    @Override
    public void injectView(WeakReference<LoginContract.View> view) {
        this.view = view;
    }

    @Override
    public void injectModel(LoginContract.Model model) {
        this.model = model;
    }

    @Override
    public void onCreateCalled() {
        currentView().onRefreshViewWithUpdatedData(new LoginViewModel());
    }

    @Override
    public void onLoginClicked(String email, String password) {
        if (working) return;
        String normalizedEmail = InputValidator.normalize(email);
        String normalizedPassword = InputValidator.normalize(password);

        if (!InputValidator.isValidEmail(normalizedEmail) || normalizedPassword.length() < 6) {
            currentView().showError(getString(
                    R.string.login_error_invalid_credentials,
                    "Enter a valid email and a password with at least 6 characters."
            ));
            return;
        }

        working = true;
        AccountWork.submit(() -> model.authenticateUser(normalizedEmail, normalizedPassword), user -> {
            working = false;
            LoginContract.View target = view.get();
            if (target == null) return;
            if (user == null) {
                target.showError(getString(
                        R.string.login_error_invalid_credentials,
                        "Enter a valid email and a password with at least 6 characters."
                ));
                return;
            }
            model.setLoggedIn(user.id);
            target.navigateToHomeScreen();
        }, () -> {
            working = false;
            LoginContract.View target = view.get();
            if (target != null) {
                target.showError(getString(R.string.account_work_error, "Could not access the local account."));
            }
        });
    }

    @Override
    public void onRegisterClicked() {
        if (!working) currentView().navigateToRegisterScreen();
    }

    @Override
    public void onForgotPasswordClicked() {
        if (!working) currentView().navigateToForgotPasswordScreen();
    }

    @Override
    public void onGuestModeClicked() {
        if (working) return;
        model.enableGuestMode();
        currentView().navigateToHomeScreen();
    }

    @Override
    public void onDestroyCalled() {
        if (view != null) {
            view.clear();
        }
    }

    private String getString(int stringRes, String fallback, Object... args) {
        if (context == null) {
            return args.length == 0 ? fallback : String.format(Locale.US, fallback, args);
        }
        return context.getString(stringRes, args);
    }

    private LoginContract.View currentView() {
        LoginContract.View currentView = view == null ? null : view.get();
        if (currentView == null) {
            throw new IllegalStateException("Login view is not attached.");
        }
        return currentView;
    }
}
