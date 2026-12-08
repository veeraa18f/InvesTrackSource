package InvestTrack.data;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

/** Consulta las cotizaciones guardadas y registra el historial de operaciones simuladas. */
@Dao
public interface SimulationDao {
    @Query("SELECT * FROM simulated_trades WHERE user_id = :userId ORDER BY sequence")
    List<SimulatedTrade> getTrades(String userId);

    @Query("SELECT COUNT(*) FROM simulated_trades WHERE user_id = :userId AND request_id = :requestId")
    int hasTrade(String userId, String requestId);

    @Insert
    void insertTrade(SimulatedTrade trade);

    @Query("UPDATE simulated_trades SET note = :note WHERE user_id = :userId AND sequence = :sequence")
    void updateNote(String userId, long sequence, String note);

    @Query("SELECT * FROM market_quotes")
    List<MarketQuote> getQuotes();

    @Query("SELECT * FROM market_quotes WHERE asset_id = :assetId")
    MarketQuote getQuote(String assetId);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void saveQuote(MarketQuote quote);
}
