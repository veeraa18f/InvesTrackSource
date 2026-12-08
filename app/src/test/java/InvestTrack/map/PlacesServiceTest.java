package InvestTrack.map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.IOException;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class PlacesServiceTest {
    @Test
    public void readsBankAtmsCryptoAtmsAndExchangeCenters() throws Exception {
        JSONObject data = new JSONObject("{\"elements\":["
                + "{\"lat\":28.12,\"lon\":-15.43,\"tags\":{\"atm\":\"yes\",\"operator\":\"Bank\"}},"
                + "{\"lat\":28.13,\"lon\":-15.43,\"tags\":{\"amenity\":\"atm\",\"currency:XBT\":\"yes\"}},"
                + "{\"center\":{\"lat\":28.14,\"lon\":-15.44},\"tags\":{\"amenity\":\"bureau_de_change\"}},"
                + "{\"tags\":{\"amenity\":\"atm\"}}]}");

        List<PlacesService.Place> places = PlacesService.parse(data);
        assertEquals(3, places.size());
        assertEquals("Bank", places.get(0).name);
        assertFalse(places.get(0).crypto);
        assertTrue(places.get(1).crypto);
        assertTrue(places.get(2).exchange);
        assertEquals(28.14, places.get(2).lat, 0.00001);
    }

    @Test(expected = IOException.class)
    public void reportsPartialServerFailureAsAnError() throws Exception {
        PlacesService.parse(new JSONObject("{\"elements\":[],\"remark\":\"runtime error\"}"));
    }
}
