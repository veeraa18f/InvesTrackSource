package InvestTrack.home;

import java.util.ArrayList;
import java.util.List;

/** Lleva a la vista principal los datos y el estado de la cartera manual. */
public class HomeViewModel {

    public String totalBalanceText;
    public String totalChangeText;
    public String searchQuery;
    public String selectedFilter;
    public boolean canRemoveInvestment;
    public List<HomeAssetViewModel> assets = new ArrayList<>();
    public List<HomeAssetViewModel> favoriteAssets = new ArrayList<>();
}
