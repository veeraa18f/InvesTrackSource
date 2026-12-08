package InvestTrack.favorites;

import java.lang.ref.WeakReference;
import java.util.List;

import InvestTrack.data.Asset;

/** Define la comunicación entre la vista, el presentador y el modelo de favoritos. */
public interface FavoritesContract {

    interface View {
        void injectPresenter(Presenter presenter);

        void onRefreshViewWithUpdatedData(FavoritesViewModel viewModel);

        void navigateToPreviousScreen();

        void showError(String message);
    }

    interface Presenter {
        void injectView(WeakReference<View> view);

        void injectModel(Model model);

        void onCreateCalled();

        void onResumeCalled();

        void onDestroyCalled();
    }

    interface Model {
        boolean isGuestMode();

        List<Asset> getFavoriteAssets();
    }
}
