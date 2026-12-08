package InvestTrack.data;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.PrimaryKey;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** Representa un precio de mercado guardado con su fecha para comparar actualizaciones. */
@Entity(tableName = "market_quotes", foreignKeys = @ForeignKey(entity = AssetEntity.class,
        parentColumns = "id", childColumns = "asset_id", onDelete = ForeignKey.CASCADE))
public class MarketQuote {
    @PrimaryKey
    @NonNull
    @ColumnInfo(name = "asset_id")
    public final String assetId;

    @NonNull
    public final String price;

    @NonNull
    @ColumnInfo(name = "quote_time")
    public final String timestamp;

    public MarketQuote(@NonNull String assetId, @NonNull String price, @NonNull String timestamp) {
        this.assetId = assetId;
        this.price = price;
        this.timestamp = timestamp;
    }

    public BigDecimal amount() {
        return new BigDecimal(price);
    }

    public boolean isNewerThan(MarketQuote previous) {
        if (previous == null) {
            return true;
        }
        if (isClosingPrice() || previous.isClosingPrice()) {
            int byDate = timestamp.substring(0, 10).compareTo(previous.timestamp.substring(0, 10));
            return byDate > 0 || (byDate == 0 && isClosingPrice() && !previous.isClosingPrice());
        }
        return LocalDateTime.parse(timestamp, DateTimeFormatter.ISO_DATE_TIME)
                .isAfter(LocalDateTime.parse(previous.timestamp, DateTimeFormatter.ISO_DATE_TIME));
    }

    private boolean isClosingPrice() {
        return timestamp.length() == 10;
    }
}
