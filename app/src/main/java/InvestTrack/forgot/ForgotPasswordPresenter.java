package InvestTrack.forgot;

import android.content.Context;

import java.lang.ref.WeakReference;
import java.util.Locale;

import InvestTrack.utils.AccountWork;
import InvestTrack.utils.InputValidator;
import com.tuempresa.investtrack.R;

/** Gestiona los datos introducidos en la recuperación de contraseña y comunica los errores. */
public class ForgotPasswordPresenter implements ForgotPasswordContract.Presenter {

    private final Context context;
    private WeakReference<ForgotPasswordContract.View> view;
    private ForgotPasswordContract.Model model;
    private boolean working;

    public ForgotPasswordPresenter(Context context) {
        this.context = context;
    }

    @Override
    public void injectView(WeakReference<ForgotPasswordContract.View> view) {
        this.view = view;
    }

    @Override
    public void injectModel(ForgotPasswordContract.Model model) {
        this.model = model;
    }

    @Override
    public void onCreateCalled() {
        currentView().onRefreshViewWithUpdatedData(new ForgotPasswordViewModel());
    }

    @Override
    public void onResetPasswordClicked(String email, String code, String password, String confirmPassword) {
        if (working) return;
        String normalizedEmail = InputValidator.normalize(email);
        String normalizedPassword = InputValidator.normalize(password);
        String normalizedConfirmPassword = InputValidator.normalize(confirmPassword);

        if (!InputValidator.isValidEmail(normalizedEmail)) {
            currentView().showError(getString(
                    R.string.profile_error_invalid_email,
                    "Enter a valid email address."
            ));
            return;
        }

        if (normalizedPassword.length() < 6) {
            currentView().showError(getString(
                    R.string.forgot_error_short_password,
                    "Password must have at least 6 characters."
            ));
            return;
        }

        if (!normalizedPassword.equals(normalizedConfirmPassword)) {
            currentView().showError(getString(
                    R.string.forgot_error_password_mismatch,
                    "Passwords do not match."
            ));
            return;
        }

        working = true;
        AccountWork.submit(() -> model.resetPassword(normalizedEmail, code, normalizedPassword), updated -> {
            working = false;
            ForgotPasswordContract.View target = view.get();
            if (target == null) return;
            if (!updated) {
                target.showError(getString(R.string.recovery_code_invalid, "Check the email and recovery code."));
                return;
            }
            target.showSuccess(getString(R.string.forgot_success, "Password updated. You can log in now."));
            target.navigateToPreviousScreen();
        }, () -> {
            working = false;
            ForgotPasswordContract.View target = view.get();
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

    private ForgotPasswordContract.View currentView() {
        ForgotPasswordContract.View currentView = view == null ? null : view.get();
        if (currentView == null) {
            throw new IllegalStateException("Forgot password view is not attached.");
        }
        return currentView;
    }
}
