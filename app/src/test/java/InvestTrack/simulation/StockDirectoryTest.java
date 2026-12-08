package InvestTrack.simulation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class StockDirectoryTest {
    @Test
    public void searchesSymbolsNamesAndCommonTyposInNasdaqListings() throws Exception {
        String nasdaq = "Symbol|Security Name|Market Category|Test Issue|Financial Status|Round Lot Size|ETF|NextShares\n"
                + "ASTS|AST SpaceMobile, Inc. - Class A Common Stock|Q|N|N|100|N|N\n"
                + "SOFI|SoFi Technologies, Inc. - Common Stock|Q|N|N|100|N|N\n"
                + "TSLA|Tesla, Inc. - Common Stock|Q|N|N|100|N|N\n"
                + "ZTEST|Test Stock|Q|Y|N|100|N|N\n"
                + "File Creation Time: 1202202608:03|||||||";
        String other = "ACT Symbol|Security Name|Exchange|CQS Symbol|ETF|Round Lot Size|Test Issue|NASDAQ Symbol\n"
                + "BRK.B|Berkshire Hathaway Inc. Class B Common Stock|N|BRK.B|N|100|N|BRK.B\n";
        List<StockDirectory.Entry> entries = new ArrayList<>(StockDirectory.parse(nasdaq, false));
        entries.addAll(StockDirectory.parse(other, true));

        assertEquals(4, entries.size());
        assertEquals("ASTS", StockDirectory.search(entries, "ASTS", 4).get(0).symbol);
        assertEquals("ASTS", StockDirectory.search(entries, "astst", 4).get(0).symbol);
        assertEquals("SOFI", StockDirectory.search(entries, "SoFi Technologies", 4).get(0).symbol);
        assertEquals("SOFI", StockDirectory.search(entries, "Sophie tecnologies", 4).get(0).symbol);
        assertEquals("BRK.B", StockDirectory.search(entries, "Berkshire Hathaway", 4).get(0).symbol);
        assertTrue(StockDirectory.search(entries, "ZTEST", 4).isEmpty());
    }
}
