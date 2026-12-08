package InvestTrack.favorites;

import android.content.Context;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import InvestTrack.data.Asset;
import InvestTrack.data.InvestTrackRepository;
import InvestTrack.utils.AppPreferences;

/** Consulta los activos favoritos del usuario y comprueba si la sesión es de invitado. */
public class FavoritesModel implements FavoritesContract.Model {

    private final Context context;
    private final InvestTrackRepository repository;

    public FavoritesModel(Context context) {
        this.context = context.getApplicationContext();
        repository = InvestTrackRepository.getInstance(context);
    }

    @Override
    public boolean isGuestMode() {
        return AppPreferences.isGuestMode(context);
    }

    @Override
    public List<Asset> getFavoriteAssets() {
        Set<String> marketIds = new HashSet<>();
        for (Asset stock : repository.getMarketStocks()) marketIds.add(stock.getId());
        List<Asset> favorites = new ArrayList<>();
        for (Asset asset : repository.getFavoriteAssets(AppPreferences.getActiveUserId(context))) {
            if (marketIds.contains(asset.getId())) favorites.add(asset);
        }
        return favorites;
    }
}
