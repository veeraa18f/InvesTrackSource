package InvestTrack.data;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/** Representa una compra o venta simulada con su precio, cantidad, fecha y nota. */
@Entity(tableName = "simulated_trades", foreignKeys = {
        @ForeignKey(entity = UserEntity.class, parentColumns = "id", childColumns = "user_id",
                onDelete = ForeignKey.CASCADE),
        @ForeignKey(entity = AssetEntity.class, parentColumns = "id", childColumns = "asset_id")
}, indices = {@Index("user_id"), @Index("asset_id"), @Index(value = "request_id", unique = true)})
public class SimulatedTrade {
    @PrimaryKey(autoGenerate = true)
    public final long sequence;

    @NonNull
    @ColumnInfo(name = "request_id")
    public final String requestId;

    @NonNull
    @ColumnInfo(name = "user_id")
    public final String userId;

    @NonNull
    @ColumnInfo(name = "asset_id")
    public final String assetId;

    public final boolean buy;

    @ColumnInfo(name = "quantity_micros")
    public final long quantityMicros;

    @NonNull
    public final String price;

    @NonNull
    @ColumnInfo(name = "trading_day")
    public final String quoteTimestamp;

    @ColumnInfo(name = "amount_cents")
    public final long amountCents;

    @ColumnInfo(name = "cost_cents")
    public final long costCents;

    @ColumnInfo(name = "created_at")
    public final long createdAt;

    @NonNull
    public final String note;

    public SimulatedTrade(long sequence, @NonNull String requestId, @NonNull String userId,
                          @NonNull String assetId, boolean buy, long quantityMicros,
                          @NonNull String price, @NonNull String quoteTimestamp, long amountCents,
                          long costCents, long createdAt, @NonNull String note) {
        this.sequence = sequence;
        this.requestId = requestId;
        this.userId = userId;
        this.assetId = assetId;
        this.buy = buy;
        this.quantityMicros = quantityMicros;
        this.price = price;
        this.quoteTimestamp = quoteTimestamp;
        this.amountCents = amountCents;
        this.costCents = costCents;
        this.createdAt = createdAt;
        this.note = note;
    }
}
