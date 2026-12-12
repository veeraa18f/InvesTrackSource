package InvestTrack.register;

import android.content.Context;

import java.lang.ref.WeakReference;
import java.util.Locale;
import InvestTrack.utils.AccountWork;
import InvestTrack.utils.InputValidator;
import com.tuempresa.investtrack.R;

/** Valida el formulario de registro y coordina la creación de la cuenta. */
public class RegisterPresenter implements RegisterContract.Presenter {

    private final Context context;
    private WeakReference<RegisterContract.View> view;
    private RegisterContract.Model model;
    private boolean working;

    public RegisterPresenter(Context context) {
        this.context = context;
    }

    @Override
    public void injectView(WeakReference<RegisterContract.View> view) {
        this.view = view;
    }

    @Override
    public void injectModel(RegisterContract.Model model) {
        this.model = model;
    }

    @Override
    public void onCreateCalled() {
        currentView().onRefreshViewWithUpdatedData(new RegisterViewModel());
    }

    @Override
    public void onRegisterClicked(String name, String email, String password) {
        if (working) return;
        String normalizedName = InputValidator.normalize(name);
        String normalizedEmail = InputValidator.normalize(email);
        String normalizedPassword = InputValidator.normalize(password);

        if (normalizedName.isEmpty()) {
            currentView().showError(getString(
                    R.string.profile_error_invalid_username,
                    "Enter a username."
            ));
            return;
        }

        if (!InputValidator.isValidEmail(normalizedEmail)) {
            currentView().showError(getString(
                    R.string.profile_error_invalid_email,
                    "Enter a valid email address."
            ));
            return;
        }

        if (normalizedPassword.length() < 6) {
            currentView().showError(getString(
                    R.string.login_error_invalid_credentials,
                    "Enter a valid email and a password with at least 6 characters."
            ));
            return;
        }

        working = true;
        AccountWork.submit(() -> model.registerUser(normalizedName, normalizedEmail, normalizedPassword), code -> {
            working = false;
            RegisterContract.View target = view.get();
            if (target == null) return;
            if (code == null) {
                target.showError(getString(
                        R.string.register_error_duplicate_email,
                        "There is already an account with that email."
                ));
            } else {
                target.showRecoveryCode(code);
            }
        }, () -> {
            working = false;
            RegisterContract.View target = view.get();
            if (target != null) {
                target.showError(getString(R.string.account_work_error, "Could not access the local account."));
            }
        });
    }

    @Override
    public void onBackButtonPressed() {
        currentView().navigateToPreviousScreen();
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

    private RegisterContract.View currentView() {
        RegisterContract.View currentView = view == null ? null : view.get();
        if (currentView == null) {
            throw new IllegalStateException("Register view is not attached.");
        }
        return currentView;
    }
}
