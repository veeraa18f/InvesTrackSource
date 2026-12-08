package InvestTrack.data;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

/** Define las consultas de Room sobre el catálogo de activos y los símbolos de bolsa. */
@Dao
public interface AssetDao {

    @Query("SELECT * FROM assets ORDER BY display_order ASC")
    List<AssetEntity> getAllAssets();

    @Query("SELECT * FROM assets WHERE is_catalog_asset = 1 ORDER BY display_order ASC")
    List<AssetEntity> getCatalogAssets();

    @Query("SELECT * FROM assets WHERE type = 'Stock' AND (is_catalog_asset = 1 OR id = 'market-ibm') ORDER BY display_order")
    List<AssetEntity> getMarketStocks();

    @Query("SELECT * FROM assets WHERE id = :assetId LIMIT 1")
    AssetEntity getAssetById(String assetId);

    @Query("SELECT * FROM assets WHERE ticker = :ticker AND type = :type LIMIT 1")
    AssetEntity getAssetByTicker(String ticker, String type);

    @Query("UPDATE assets SET is_catalog_asset = 1, name = :name WHERE id = :id")
    void enableMarketStock(String id, String name);

    @Query("SELECT COUNT(*) FROM assets WHERE is_catalog_asset = 1")
    int countCatalogAssets();

    @Query("SELECT COALESCE(MAX(display_order), -1) FROM assets")
    int getMaxDisplayOrder();

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    long insertAssetIfAbsent(AssetEntity asset);

    @Insert(onConflict = OnConflictStrategy.ABORT)
    void insertAsset(AssetEntity asset);

    @Query("UPDATE assets SET current_price = :currentPrice, quantity = :quantity WHERE id = :assetId")
    int updatePosition(String assetId, double currentPrice, double quantity);
}
