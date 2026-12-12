package InvestTrack;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.math.BigDecimal;
import java.util.Collections;

import InvestTrack.data.Asset;
import InvestTrack.data.InvestTrackRepository;
import InvestTrack.data.InvestTrackRepository.TradeError;
import InvestTrack.data.InvestTrackRepository.TradePreview;
import InvestTrack.data.MarketQuote;
import InvestTrack.data.SimulatedPortfolio;
import InvestTrack.simulation.PracticeMarket;

@RunWith(RobolectricTestRunner.class)
@Config(application = InvestTrack.app.InvestTrackApplication.class, sdk = 34)
public class SimulationTests {
    private static final String DEMO = InvestTrackRepository.DEMO_USER_ID;
    private static final String GUEST = InvestTrackRepository.GUEST_USER_ID;
    private Context context;
    private InvestTrackRepository repository;

    @Before
    public void start() {
        context = ApplicationProvider.getApplicationContext();
        InvestTrackRepository.resetInstanceForTests(context);
        repository = InvestTrackRepository.getInstance(context);
    }

    @After
    public void reset() {
        InvestTrackRepository.resetInstanceForTests(context);
    }

    @Test
    public void rejectsOverspendingAndInvalidatesAStalePreview() {
        MarketQuote quote = new MarketQuote("aapl", "300", "");
        assertTrue(repository.getAllAssets(DEMO).isEmpty());
        assertTrue(repository.getAllAssets(GUEST).isEmpty());
        assertTrue(repository.getMarketQuotes().isEmpty());
        assertEquals(100_000, repository.getSimulatedPortfolio(DEMO).balanceCents);
        assertEquals(TradeError.QUANTITY, repository.previewTrade(DEMO, quote, true, -1).error);
        assertEquals(TradeError.CASH, repository.previewTrade(DEMO, quote, true, 4_000_000).error);
        TradePreview preview = repository.previewTrade(DEMO, quote, true, 3_000_000);
        assertEquals(90_000, preview.amountCents);
        assertEquals(10_000, preview.resultingBalanceCents);
        assertTrue(repository.confirmTrade(DEMO, "purchase", preview, "practice"));
        assertTrue(repository.confirmTrade(DEMO, "purchase", preview, "duplicate"));
        assertFalse(repository.confirmTrade(DEMO, "another-purchase", preview, ""));
        assertEquals(1, repository.getSimulatedPortfolio(DEMO).trades.size());
        assertEquals(TradeError.HOLDINGS, repository.previewTrade(DEMO, quote, false, 4_000_000).error);
        assertEquals(100_000, repository.getSimulatedPortfolio(GUEST).balanceCents);
    }

    @Test
    public void tracksAverageCostRealizedResultsAndNotesWithSales() {
        trade("buy-one", "100", true, 1_000_000);
        trade("buy-two", "200", true, 1_000_000);
        SimulatedPortfolio before = repository.getSimulatedPortfolio(DEMO);
        assertEquals(new BigDecimal("150.0000"), before.position("aapl").averagePrice());
        trade("partial-sale", "175", false, 500_000);
        SimulatedPortfolio after = repository.getSimulatedPortfolio(DEMO);
        assertEquals(78_750, after.balanceCents);
        assertEquals(1_250, after.realizedCents);
        assertEquals(1_500_000, after.position("aapl").quantityMicros);
        assertEquals(22_500, after.position("aapl").costCents);

        long sequence = after.trades.get(2).sequence;
        repository.updateTradeNote(GUEST, sequence, "wrong account");
        assertEquals("", repository.getSimulatedPortfolio(DEMO).trades.get(2).note);
        repository.updateTradeNote(DEMO, sequence, "  Revisar el resultado  ");
        assertEquals("Revisar el resultado", repository.getSimulatedPortfolio(DEMO).trades.get(2).note);

        trade("final-sale", "150", false, 1_500_000);
        SimulatedPortfolio closed = repository.getSimulatedPortfolio(DEMO);
        assertTrue(closed.positions.isEmpty());
        assertEquals(101_250, closed.balanceCents);
        assertEquals(1_250, closed.realizedCents);
    }

    @Test
    public void savesMarketFavoritesWithoutOwningSharesAndKeepsLatestQuote() {
        String userId = repository.createUser("Student", "student@example.test", "password").id;
        assertTrue(repository.getAllAssets(userId).isEmpty());
        assertTrue(repository.toggleFavorite(userId, "aapl"));
        repository.saveMarketQuotes(Collections.singletonList(new MarketQuote("aapl", "153.85", "2026-01-12T15:30:00")));
        repository.saveMarketQuotes(Collections.singletonList(new MarketQuote("aapl", "155.25", "2026-01-12")));
        repository.saveMarketQuotes(Collections.singletonList(new MarketQuote("aapl", "155.00", "2026-01-09")));
        assertEquals("155.25", repository.getMarketQuote(repository.getMarketStock("aapl")).price);
        assertEquals("aapl", repository.getFavoriteAssets(userId).get(0).getId());
        assertEquals(155.25, repository.getFavoriteAssets(userId).get(0).getCurrentPrice(), 0.00001);
    }

    @Test
    public void registersNewSymbolsForFavoritesAndPreservesAssetsOfAnotherType() {
        Asset asts = repository.registerMarketStock("ASTS", "AST SpaceMobile, Inc.");
        assertEquals("ASTS", asts.getTicker());
        assertEquals(asts.getId(), repository.registerMarketStock("asts", "AST SpaceMobile, Inc.").getId());
        assertTrue(repository.toggleFavorite(DEMO, asts.getId()));
        MarketQuote quote = new MarketQuote(asts.getId(), "65.25", "2026-12-01T20:00:00Z");
        assertTrue(repository.confirmTrade(DEMO, "new-listing", repository.previewTrade(DEMO, quote, true,
                1_000_000), ""));
        assertEquals(93_475, repository.getSimulatedPortfolio(DEMO).balanceCents);

        Asset bitcoinFund = repository.registerMarketStock("BTC", "Grayscale Bitcoin Mini Trust ETF");
        assertEquals("Stock", bitcoinFund.getType());
        assertTrue(repository.getMarketStocks().stream().anyMatch(asset -> asset.getId().equals(bitcoinFund.getId())));
        assertTrue(repository.addAsset(DEMO, "Bitcoin", "BTC", "Crypto", 10, 1, 10));
        assertEquals("Crypto", repository.getAllAssets(DEMO).get(0).getType());
    }

    @Test
    public void practiceUsesStableLocalPricesAndProducesTheExpectedPortfolio() {
        Asset stock = repository.registerMarketStock(PracticeMarket.SYMBOL, PracticeMarket.NAME);
        MarketQuote opening = PracticeMarket.quote(repository, stock, false);
        assertEquals("200.00", opening.price);
        TradePreview buy = repository.previewTrade(GUEST, opening, true, 250_000);
        assertEquals(95_000, buy.resultingBalanceCents);
        assertTrue(repository.confirmTrade(GUEST, "practice-buy", buy, "Initial decision"));

        MarketQuote updated = PracticeMarket.quote(repository, stock, true);
        assertEquals("220.00", updated.price);
        assertEquals("220.00", PracticeMarket.quote(repository, stock, false).price);
        assertEquals(TradeError.HOLDINGS, repository.previewTrade(GUEST, updated, false, 1_000_000).error);
        TradePreview sell = repository.previewTrade(GUEST, updated, false, 100_000);
        assertTrue(repository.confirmTrade(GUEST, "practice-sell", sell, ""));

        SimulatedPortfolio after = repository.getSimulatedPortfolio(GUEST);
        assertEquals(97_200, after.balanceCents);
        assertEquals(200, after.realizedCents);
        assertEquals(150_000, after.position(stock.getId()).quantityMicros);
        assertEquals(3_000, after.position(stock.getId()).costCents);
        assertEquals(TradeError.AMOUNT, repository.previewTrade(GUEST, updated, false, 1).error);
        assertEquals(2, after.trades.size());
        assertTrue(repository.getMarketQuote(repository.getMarketStock("aapl")) == null);
    }

    private void trade(String requestId, String price, boolean buy, long quantityMicros) {
        MarketQuote quote = new MarketQuote("aapl", price, "");
        TradePreview preview = repository.previewTrade(DEMO, quote, buy, quantityMicros);
        assertEquals(TradeError.NONE, preview.error);
        assertTrue(repository.confirmTrade(DEMO, requestId, preview, ""));
    }
}
