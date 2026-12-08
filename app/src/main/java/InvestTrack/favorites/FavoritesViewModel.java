package InvestTrack.favorites;

import java.util.ArrayList;
import java.util.List;

/** Transporta los datos y el estado de la lista de favoritos. */
public class FavoritesViewModel {
    public final List<FavoriteAssetViewModel> assets = new ArrayList<>();
    public boolean empty;
}
