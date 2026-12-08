package InvestTrack.manage;

import java.lang.ref.WeakReference;

/** Define las operaciones entre la vista, el presentador y el modelo del alta de inversión. */
public interface AddInvestmentContract {

    interface View {
        void injectPresenter(Presenter presenter);

        void onRefreshViewWithUpdatedData(AddInvestmentViewModel viewModel);

        void showError(String message);

        void showSuccess(String message);

        void navigateToPreviousScreen();
    }

    interface Presenter {
        void injectView(WeakReference<View> view);

        void injectModel(Model model);

        void onCreateCalled();

        void onAddInvestmentClicked(
                String name,
                String ticker,
                String type,
                String currentPrice,
                String quantity,
                String averagePrice
        );

        void onCancelButtonPressed();

        void onDestroyCalled();
    }

    interface Model {
        boolean isGuestMode();

        boolean addAsset(
                String name,
                String ticker,
                String type,
                double currentPrice,
                double quantity,
                double averagePrice
        );
    }
}
