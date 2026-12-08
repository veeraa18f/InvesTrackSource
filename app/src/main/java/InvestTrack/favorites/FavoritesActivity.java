package InvestTrack.favorites;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.tuempresa.investtrack.R;

import java.lang.ref.WeakReference;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import InvestTrack.data.Asset;
import InvestTrack.data.InvestTrackRepository;
import InvestTrack.data.MarketQuote;
import InvestTrack.simulation.LiveMarket;
import InvestTrack.simulation.MarketAssetActivity;
import InvestTrack.utils.AppPreferences;
import InvestTrack.utils.BottomNavHelper;

/** Muestra las acciones favoritas y actualiza el precio de los elementos de la lista. */
public class FavoritesActivity extends AppCompatActivity implements FavoritesContract.View {

    private final Map<String, TextView> priceLabels = new HashMap<>();
    private final LiveMarket.Listener listener = this::onMarketChanged;
    private LiveMarket feed;
    private LayoutInflater inflater;
    private LinearLayout favoriteContainer;
    private TextView emptyText;
    private FavoritesContract.Presenter presenter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_favorites);

        inflater = LayoutInflater.from(this);
        favoriteContainer = findViewById(R.id.container_favorites_assets);
        emptyText = findViewById(R.id.tv_favorites_empty);

        FavoritesContract.Presenter favoritesPresenter = new FavoritesPresenter(this);
        favoritesPresenter.injectView(new WeakReference<>(this));
        favoritesPresenter.injectModel(new FavoritesModel(this));
        injectPresenter(favoritesPresenter);

        BottomNavigationView bottomNavigationView = findViewById(R.id.bottom_nav_favorites);
        BottomNavHelper.setup(this, bottomNavigationView, R.id.menu_favorites);

        presenter.onCreateCalled();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (!AppPreferences.isGuestMode(this)) {
            feed = LiveMarket.get(this);
            feed.addListener(listener, Collections.emptyList());
        }
    }

    @Override
    protected void onStop() {
        if (feed != null) {
            feed.removeListener(listener);
        }
        super.onStop();
    }

    private void onMarketChanged(Map<String, MarketQuote> quotes, int status) {
        NumberFormat formatter = NumberFormat.getNumberInstance(getResources().getConfiguration().getLocales().get(0));
        formatter.setMinimumFractionDigits(2);
        formatter.setMaximumFractionDigits(4);
        for (Map.Entry<String, TextView> row : priceLabels.entrySet()) {
            MarketQuote quote = quotes.get(row.getKey());
            if (quote != null) {
                row.getValue().setText(getString(R.string.simulation_usd, formatter.format(quote.amount())));
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        presenter.onResumeCalled();
    }

    @Override
    protected void onDestroy() {
        presenter.onDestroyCalled();
        super.onDestroy();
    }

    @Override
    public void injectPresenter(FavoritesContract.Presenter presenter) {
        this.presenter = presenter;
    }

    @Override
    public void onRefreshViewWithUpdatedData(FavoritesViewModel viewModel) {
        favoriteContainer.removeAllViews();
        priceLabels.clear();

        for (int index = 0; index < viewModel.assets.size(); index++) {
            FavoriteAssetViewModel asset = viewModel.assets.get(index);
            View card = inflater.inflate(R.layout.item_favorite, favoriteContainer, false);
            bindFavorite(card, asset);
            priceLabels.put(asset.assetId, card.findViewById(R.id.tv_favorite_price));
            card.setOnClickListener(view -> startActivity(MarketAssetActivity.intent(this, asset.assetId)));

            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            params.topMargin = getResources().getDimensionPixelSize(
                    index == 0 ? R.dimen.spacing_xxl : R.dimen.spacing_md
            );
            favoriteContainer.addView(card, params);
        }

        emptyText.setVisibility(viewModel.empty ? View.VISIBLE : View.GONE);
        if (feed != null) {
            List<Asset> selected = new ArrayList<>();
            for (Asset stock : InvestTrackRepository.getInstance(this).getMarketStocks()) {
                if (priceLabels.containsKey(stock.getId())) {
                    selected.add(stock);
                }
            }
            feed.updateStocks(listener, selected);
        }
    }

    @Override
    public void navigateToPreviousScreen() {
        finish();
    }

    @Override
    public void showError(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private void bindFavorite(View card, FavoriteAssetViewModel asset) {
        ((ImageView) card.findViewById(R.id.iv_favorite_logo))
                .setImageResource(resolveDrawable(asset.logoDrawableName));
        ((TextView) card.findViewById(R.id.tv_favorite_name)).setText(asset.name);
        ((TextView) card.findViewById(R.id.tv_favorite_ticker)).setText(asset.ticker);
        card.findViewById(R.id.tv_favorite_quantity).setVisibility(View.GONE);
        ((TextView) card.findViewById(R.id.tv_favorite_price)).setText(asset.priceText);
    }

    private int resolveDrawable(String drawableName) {
        int drawableId = getResources().getIdentifier(drawableName, "drawable", getPackageName());
        return drawableId == 0 ? R.drawable.logo_microsoft : drawableId;
    }
}
