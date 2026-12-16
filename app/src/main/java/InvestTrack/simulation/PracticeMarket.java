package InvestTrack.simulation;

import java.util.Collections;

import InvestTrack.data.Asset;
import InvestTrack.data.InvestTrackRepository;
import InvestTrack.data.MarketQuote;

/** Cotizaciones de un caso académico. Su símbolo queda reservado para las dos etapas locales. */
public final class PracticeMarket {
    public static final String SYMBOL = "PEM-LAB";
    public static final String NAME = "PEM Lab";
    private static final String OPENING = "2026-01-12T15:00:00Z";
    private static final String FOLLOW_UP = "2026-01-12T15:01:00Z";

    private PracticeMarket() {}

    public static MarketQuote quote(InvestTrackRepository repository, Asset stock, boolean nextStage) {
        if (!SYMBOL.equals(stock.getTicker())) {
            throw new IllegalArgumentException("Expected the practice symbol");
        }
        MarketQuote fixture = nextStage
                ? new MarketQuote(stock.getId(), "220.00", FOLLOW_UP)
                : new MarketQuote(stock.getId(), "200.00", OPENING);
        // Se reutiliza la caché. Su control de fechas evita volver a 200 USD después de pasar a 220 USD.
        repository.saveMarketQuotes(Collections.singletonList(fixture));
        return repository.getMarketQuote(stock);
    }

    static boolean canAdvance(MarketQuote quote) {
        return quote != null && OPENING.equals(quote.timestamp);
    }
}
