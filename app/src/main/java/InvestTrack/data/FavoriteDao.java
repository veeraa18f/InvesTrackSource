package InvestTrack.data;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

/** Define las consultas de Room para consultar y modificar los favoritos de una cuenta. */
@Dao
public interface FavoriteDao {

    @Query("SELECT COUNT(*) FROM favorites WHERE user_id = :userId AND asset_id = :assetId")
    int isFavorite(String userId, String assetId);

    @Query(
            "SELECT assets.id AS id, assets.name AS name, assets.ticker AS ticker, " +
                    "assets.type AS type, CASE WHEN (assets.is_catalog_asset = 1 OR assets.id = 'market-ibm') " +
                    "AND assets.type = 'Stock' THEN COALESCE(CAST(market_quotes.price AS REAL), 0) " +
                    "ELSE COALESCE(user_assets.current_price, 0) END AS current_price, " +
                    "COALESCE(user_assets.quantity, 0) AS quantity, COALESCE(user_assets.average_price, 0) AS average_price, " +
                    "assets.logo_drawable_name AS logo_drawable_name, " +
                    "assets.is_catalog_asset AS is_catalog_asset, " +
                    "COALESCE(user_assets.display_order, assets.display_order) AS display_order " +
                    "FROM assets " +
                    "INNER JOIN favorites ON assets.id = favorites.asset_id " +
                    "LEFT JOIN user_assets ON assets.id = user_assets.asset_id AND user_assets.user_id = :userId " +
                    "LEFT JOIN market_quotes ON assets.id = market_quotes.asset_id " +
                    "WHERE favorites.user_id = :userId AND (user_assets.user_id IS NOT NULL " +
                    "OR ((assets.is_catalog_asset = 1 OR assets.id = 'market-ibm') AND assets.type = 'Stock')) " +
                    "ORDER BY display_order ASC"
    )
    List<AssetEntity> getFavoriteAssets(String userId);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertFavorite(FavoriteEntity favorite);

    @Query("DELETE FROM favorites WHERE user_id = :userId AND asset_id = :assetId")
    int deleteFavorite(String userId, String assetId);

}
