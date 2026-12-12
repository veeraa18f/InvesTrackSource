package InvestTrack.register;

import java.lang.ref.WeakReference;

/** Define las operaciones de la vista, el presentador y el modelo al registrar un usuario. */
public interface RegisterContract {

    interface View {
        void injectPresenter(Presenter presenter);

        void onRefreshViewWithUpdatedData(RegisterViewModel viewModel);

        void showError(String message);

        void showRecoveryCode(String code);

        void navigateToPreviousScreen();
    }

    interface Presenter {
        void injectView(WeakReference<View> view);

        void injectModel(Model model);

        void onCreateCalled();

        void onRegisterClicked(String name, String email, String password);

        void onBackButtonPressed();

        void onDestroyCalled();
    }

    interface Model {
        String registerUser(String name, String email, String password);
    }
}
