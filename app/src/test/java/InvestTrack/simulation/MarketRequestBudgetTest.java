package InvestTrack.simulation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.time.Instant;

/** Comprueba que el límite diario se conserva al volver a abrir el mercado. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class MarketRequestBudgetTest {
    @Test
    public void dailyCreditsPersistAndResetAtMidnightUtc() {
        long lastMinute = Instant.parse("2026-12-04T23:59:00Z").toEpochMilli();
        MarketRequestBudget budget = new MarketRequestBudget(ApplicationProvider.getApplicationContext());
        for (int request = 0; request < 800; request++) {
            assertTrue(budget.tryUseCredit(lastMinute));
        }
        MarketRequestBudget reopened = new MarketRequestBudget(ApplicationProvider.getApplicationContext());
        assertFalse(reopened.tryUseCredit(lastMinute));
        assertEquals(60_000L, MarketRequestBudget.untilReset(lastMinute));
        assertTrue(reopened.tryUseCredit(lastMinute + 60_000L));
    }
}
