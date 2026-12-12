package InvestTrack.data;

import android.content.Context;
import android.database.Cursor;

import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

/** Declara las tablas de Room y las actualizaciones de datos entre versiones. */
@Database(
        entities = {
                UserEntity.class,
                AssetEntity.class,
                UserAssetEntity.class,
                FavoriteEntity.class,
                MarketQuote.class,
                SimulatedTrade.class
        },
        version = 10,
        exportSchema = false
)
public abstract class InvestTrackRoomDatabase extends RoomDatabase {

    private static final String DATABASE_NAME = "investtrack_room.db";

    // Migraciones en orden. Cada bloque adapta las instalaciones de una versión anterior.
    private static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL(
                    "CREATE TABLE IF NOT EXISTS user_assets ("
                            + "user_id TEXT NOT NULL, "
                            + "asset_id TEXT NOT NULL, "
                            + "current_price REAL NOT NULL, "
                            + "quantity REAL NOT NULL, "
                            + "average_price REAL NOT NULL, "
                            + "display_order INTEGER NOT NULL, "
                            + "PRIMARY KEY(user_id, asset_id), "
                            + "FOREIGN KEY(user_id) REFERENCES users(id) ON DELETE CASCADE, "
                            + "FOREIGN KEY(asset_id) REFERENCES assets(id) ON DELETE CASCADE"
                            + ")"
            );
            database.execSQL("CREATE INDEX IF NOT EXISTS index_user_assets_user_id ON user_assets(user_id)");
            database.execSQL("CREATE INDEX IF NOT EXISTS index_user_assets_asset_id ON user_assets(asset_id)");
            database.execSQL(
                    "INSERT OR IGNORE INTO user_assets("
                            + "user_id, asset_id, current_price, quantity, average_price, display_order"
                            + ") "
                            + "SELECT users.id, assets.id, assets.current_price, "
                            + "assets.quantity, assets.average_price, assets.display_order "
                            + "FROM users CROSS JOIN assets"
            );
        }
    };

    private static final Migration MIGRATION_2_3 = new Migration(2, 3) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL(
                    "ALTER TABLE assets ADD COLUMN is_catalog_asset INTEGER NOT NULL DEFAULT 0"
            );
            database.execSQL(
                    "UPDATE assets SET is_catalog_asset = 1 " +
                            "WHERE id IN (" +
                            "SELECT asset_id FROM user_assets WHERE user_id = 'guest-user'" +
                            ")"
            );
        }
    };

    private static final Migration MIGRATION_3_4 = new Migration(3, 4) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("CREATE TABLE market_quotes (asset_id TEXT NOT NULL PRIMARY KEY, "
                    + "price TEXT NOT NULL, trading_day TEXT NOT NULL, "
                    + "FOREIGN KEY(asset_id) REFERENCES assets(id) ON UPDATE NO ACTION ON DELETE CASCADE)");
            database.execSQL("CREATE TABLE simulated_trades ("
                    + "sequence INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, request_id TEXT NOT NULL, "
                    + "user_id TEXT NOT NULL, asset_id TEXT NOT NULL, buy INTEGER NOT NULL, "
                    + "quantity_micros INTEGER NOT NULL, price TEXT NOT NULL, trading_day TEXT NOT NULL, "
                    + "amount_cents INTEGER NOT NULL, cost_cents INTEGER NOT NULL, created_at INTEGER NOT NULL, "
                    + "note TEXT NOT NULL, "
                    + "FOREIGN KEY(user_id) REFERENCES users(id) ON UPDATE NO ACTION ON DELETE CASCADE, "
                    + "FOREIGN KEY(asset_id) REFERENCES assets(id) ON UPDATE NO ACTION ON DELETE NO ACTION)");
            database.execSQL("CREATE INDEX index_simulated_trades_user_id ON simulated_trades(user_id)");
            database.execSQL("CREATE INDEX index_simulated_trades_asset_id ON simulated_trades(asset_id)");
            database.execSQL("CREATE UNIQUE INDEX index_simulated_trades_request_id ON simulated_trades(request_id)");
        }
    };

    static final Migration MIGRATION_4_5 = new Migration(4, 5) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("DELETE FROM user_assets");
            database.execSQL("DELETE FROM assets WHERE is_catalog_asset = 0 AND id <> 'market-ibm' "
                    + "AND NOT EXISTS (SELECT 1 FROM simulated_trades WHERE asset_id = assets.id)");
            database.execSQL("UPDATE assets SET current_price = 0, quantity = 0, average_price = 0 "
                    + "WHERE is_catalog_asset = 1 OR id = 'market-ibm'");
            database.execSQL("DROP TABLE market_quotes");
            database.execSQL("CREATE TABLE market_quotes (asset_id TEXT NOT NULL PRIMARY KEY, "
                    + "price TEXT NOT NULL, quote_time TEXT NOT NULL, "
                    + "FOREIGN KEY(asset_id) REFERENCES assets(id) ON UPDATE NO ACTION ON DELETE CASCADE)");
        }
    };

    static final Migration MIGRATION_5_6 = new Migration(5, 6) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("DELETE FROM market_quotes");
        }
    };

    static final Migration MIGRATION_6_7 = new Migration(6, 7) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("DROP INDEX index_assets_ticker");
            database.execSQL("CREATE UNIQUE INDEX index_assets_ticker_type ON assets(ticker, type)");
            database.execSQL("DELETE FROM market_quotes");
        }
    };

    // Cambio de proveedor. Se descartan los precios descargados para iniciar la caché de Finnhub.
    static final Migration MIGRATION_7_8 = new Migration(7, 8) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("DELETE FROM market_quotes");
        }
    };

    // Los precios de Twelve Data se guardan desde cero al cambiar de proveedor.
    static final Migration MIGRATION_8_9 = new Migration(8, 9) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("DELETE FROM market_quotes");
        }
    };

    static final Migration MIGRATION_9_10 = new Migration(9, 10) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            try (Cursor secureDelete = database.query("PRAGMA secure_delete = ON")) {
                secureDelete.moveToFirst();
            }
            database.execSQL("ALTER TABLE users ADD COLUMN recovery_hash TEXT");
            try (Cursor users = database.query("SELECT id, password FROM users")) {
                while (users.moveToNext()) {
                    String userId = users.getString(0);
                    String hash = InvestTrackRepository.GUEST_USER_ID.equals(userId)
                            ? "!" : LocalCredentials.passwordHash(users.getString(1));
                    database.execSQL("UPDATE users SET password = ? WHERE id = ?", new Object[]{hash, userId});
                }
            }
        }
    };

    // Apertura compartida. Todas las pantallas usan la misma base de datos.
    private static volatile InvestTrackRoomDatabase instance;

    public static InvestTrackRoomDatabase getInstance(Context context) {
        if (instance == null) {
            synchronized (InvestTrackRoomDatabase.class) {
                if (instance == null) {
                    instance = Room.databaseBuilder(
                            context.getApplicationContext(),
                            InvestTrackRoomDatabase.class,
                            DATABASE_NAME
                    ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4,
                            MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8,
                            MIGRATION_8_9, MIGRATION_9_10).build();
                }
            }
        }
        return instance;
    }

    public static synchronized void resetInstanceForTests(Context context) {
        if (instance != null) {
            instance.close();
            instance = null;
        }
        context.getApplicationContext().deleteDatabase(DATABASE_NAME);
    }

    public abstract AssetDao assetDao();

    public abstract UserDao userDao();

    public abstract UserAssetDao userAssetDao();

    public abstract FavoriteDao favoriteDao();
    public abstract SimulationDao simulationDao();
}
