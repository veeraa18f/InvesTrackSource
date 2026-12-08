package InvestTrack.favorites;

import android.content.Context;

import java.lang.ref.WeakReference;
import java.text.NumberFormat;
import java.util.Locale;

import InvestTrack.data.Asset;
import com.tuempresa.investtrack.R;

/** Ordena la carga de favoritos y traduce los datos del modelo para la vista. */
public class FavoritesPresenter implements FavoritesContract.Presenter {

    private final Context context;
    private WeakReference<FavoritesContract.View> view;
    private FavoritesContract.Model model;

    public FavoritesPresenter(Context context) {
        this.context = context;
    }

    @Override
    public void injectView(WeakReference<FavoritesContract.View> view) {
        this.view = view;
    }

    @Override
    public void injectModel(FavoritesContract.Model model) {
        this.model = model;
    }

    @Override
    public void onCreateCalled() {
        if (model.isGuestMode()) {
            currentView().showError(getString(
                    R.string.favorites_guest_unavailable,
                    "Log in to use favorites."
            ));
            currentView().navigateToPreviousScreen();
            return;
        }

        refreshFavorites();
    }

    @Override
    public void onResumeCalled() {
        if (!model.isGuestMode()) {
            refreshFavorites();
        }
    }

    @Override
    public void onDestroyCalled() {
        if (view != null) {
            view.clear();
        }
    }

    private void refreshFavorites() {
        FavoritesViewModel viewModel = new FavoritesViewModel();
        for (Asset asset : model.getFavoriteAssets()) {
            viewModel.assets.add(buildAssetViewModel(asset));
        }
        viewModel.empty = viewModel.assets.isEmpty();
        currentView().onRefreshViewWithUpdatedData(viewModel);
    }

    private FavoriteAssetViewModel buildAssetViewModel(Asset asset) {
        FavoriteAssetViewModel viewModel = new FavoriteAssetViewModel();
        viewModel.assetId = asset.getId();
        viewModel.name = asset.getName();
        viewModel.ticker = asset.getTicker();
        viewModel.priceText = asset.getCurrentPrice() > 0
                ? formatCurrency(asset.getCurrentPrice())
                : getString(R.string.market_no_quote, "No quote available");
        viewModel.logoDrawableName = asset.getLogoDrawableName();
        return viewModel;
    }

    private String formatCurrency(double amount) {
        NumberFormat formatter = NumberFormat.getCurrencyInstance(Locale.US);
        if (Math.abs(amount - Math.rint(amount)) > 0.005) {
            formatter.setMinimumFractionDigits(2);
            formatter.setMaximumFractionDigits(2);
        } else {
            formatter.setMinimumFractionDigits(0);
            formatter.setMaximumFractionDigits(0);
        }
        return formatter.format(amount);
    }

    private String getString(int stringRes, String fallback, Object... args) {
        if (context == null) {
            return args.length == 0 ? fallback : String.format(Locale.US, fallback, args);
        }
        return context.getString(stringRes, args);
    }

    private FavoritesContract.View currentView() {
        FavoritesContract.View currentView = view == null ? null : view.get();
        if (currentView == null) {
            throw new IllegalStateException("Favorites view is not attached.");
        }
        return currentView;
    }
}
