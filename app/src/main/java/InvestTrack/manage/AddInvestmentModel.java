package InvestTrack.manage;

import android.content.Context;

import InvestTrack.data.InvestTrackRepository;
import InvestTrack.utils.AppPreferences;

/** Consulta el catálogo y guarda nuevas inversiones manuales mediante el repositorio. */
public class AddInvestmentModel implements AddInvestmentContract.Model {

    private final Context context;
    private final InvestTrackRepository repository;

    public AddInvestmentModel(Context context) {
        this.context = context.getApplicationContext();
        repository = InvestTrackRepository.getInstance(context);
    }

    @Override
    public boolean isGuestMode() {
        return AppPreferences.isGuestMode(context);
    }

    @Override
    public boolean addAsset(
            String name,
            String ticker,
            String type,
            double currentPrice,
            double quantity,
            double averagePrice
    ) {
        return repository.addAsset(
                AppPreferences.getActiveUserId(context),
                name,
                ticker,
                type,
                currentPrice,
                quantity,
                averagePrice
        );
    }
}
