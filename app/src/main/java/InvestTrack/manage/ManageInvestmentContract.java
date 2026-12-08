package InvestTrack.manage;

import java.lang.ref.WeakReference;

import InvestTrack.app.DetailToManageState;
import InvestTrack.data.Asset;

/** Define los métodos para mostrar y gestionar una inversión manual existente. */
public interface ManageInvestmentContract {

    interface View {
        void injectPresenter(Presenter presenter);

        void onRefreshViewWithUpdatedData(ManageInvestmentViewModel viewModel);

        void onRefreshPreviewWithUpdatedData(ManageInvestmentViewModel viewModel);

        void showError(String message);

        void showSuccess(String message);

        void navigateToPreviousScreen();
    }

    interface Presenter {
        void injectView(WeakReference<View> view);

        void injectModel(Model model);

        void onCreateCalled(DetailToManageState state);

        void onPositionChanged(String price, String quantity);

        void onUpdatePositionClicked(String price, String quantity);

        void onCancelButtonPressed();

        void onDestroyCalled();

        String getCurrentAssetId();
    }

    interface Model {
        boolean isGuestMode();

        Asset getAssetById(String assetId);

        boolean updateAssetPosition(String assetId, double currentPrice, double quantity);
    }
}
