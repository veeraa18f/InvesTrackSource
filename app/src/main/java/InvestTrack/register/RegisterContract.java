package InvestTrack.register;

import java.lang.ref.WeakReference;

import InvestTrack.data.UserEntity;

/** Define las operaciones de la vista, el presentador y el modelo al registrar un usuario. */
public interface RegisterContract {

    interface View {
        void injectPresenter(Presenter presenter);

        void onRefreshViewWithUpdatedData(RegisterViewModel viewModel);

        void showError(String message);

        void showSuccess(String message);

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
        UserEntity createUser(String name, String email, String password);
    }
}
