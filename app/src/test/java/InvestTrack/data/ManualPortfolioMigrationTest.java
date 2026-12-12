package InvestTrack.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.Cursor;

import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.sqlite.db.SupportSQLiteOpenHelper;
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory;
import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class ManualPortfolioMigrationTest {
    @Test
    public void removesManualHoldingsForEveryUserAndPreservesSimulatedHistory() {
        Context context = ApplicationProvider.getApplicationContext();
        SupportSQLiteOpenHelper.Configuration configuration = SupportSQLiteOpenHelper.Configuration.builder(context)
                .callback(new SupportSQLiteOpenHelper.Callback(4) {
                    @Override
                    public void onCreate(SupportSQLiteDatabase database) {
                        database.execSQL("CREATE TABLE assets (id TEXT PRIMARY KEY, is_catalog_asset INTEGER, "
                                + "current_price REAL, quantity REAL, average_price REAL)");
                        database.execSQL("CREATE TABLE user_assets (user_id TEXT, asset_id TEXT)");
                        database.execSQL("CREATE TABLE simulated_trades (asset_id TEXT REFERENCES assets(id), note TEXT)");
                        database.execSQL("CREATE TABLE market_quotes (asset_id TEXT PRIMARY KEY, price TEXT, trading_day TEXT)");
                    }

                    @Override
                    public void onUpgrade(SupportSQLiteDatabase database, int oldVersion, int newVersion) {
                        throw new AssertionError("This test invokes the migration directly");
                    }
                }).build();
        try (SupportSQLiteOpenHelper helper = new FrameworkSQLiteOpenHelperFactory().create(configuration)) {
            SupportSQLiteDatabase db = helper.getWritableDatabase();
            db.execSQL("INSERT INTO assets VALUES ('aapl', 1, 200, 8, 177), ('custom', 0, 7, 0, 0)");
            db.execSQL("INSERT INTO user_assets VALUES ('first', 'aapl'), ('second', 'custom')");
            db.execSQL("INSERT INTO simulated_trades VALUES ('aapl', 'Keep this note')");
            db.execSQL("INSERT INTO market_quotes VALUES ('aapl', '192.10', '2026-01-02')");

            InvestTrackRoomDatabase.MIGRATION_4_5.migrate(db);

            assertEquals(0, scalar(db, "SELECT COUNT(*) FROM user_assets"));
            assertEquals(0, scalar(db, "SELECT COUNT(*) FROM assets WHERE id='custom'"));
            assertEquals(1, scalar(db, "SELECT COUNT(*) FROM assets WHERE id='aapl' "
                    + "AND current_price=0 AND quantity=0 AND average_price=0"));
            assertEquals(1, scalar(db, "SELECT COUNT(*) FROM simulated_trades WHERE note='Keep this note'"));
            assertEquals(0, scalar(db, "SELECT COUNT(quote_time) FROM market_quotes"));

            db.execSQL("INSERT INTO market_quotes VALUES ('aapl', '193.10', '2026-01-05T15:00:00Z')");
            db.execSQL("INSERT INTO user_assets VALUES ('first', 'aapl')");
            InvestTrackRoomDatabase.MIGRATION_5_6.migrate(db);

            assertEquals(0, scalar(db, "SELECT COUNT(*) FROM market_quotes"));
            assertEquals(1, scalar(db, "SELECT COUNT(*) FROM user_assets"));
            assertEquals(1, scalar(db, "SELECT COUNT(*) FROM simulated_trades WHERE note='Keep this note'"));
        }
    }

    @Test
    public void hashesLegacyPasswordsAndKeepsExistingUserIdsAndHistory() {
        Context context = ApplicationProvider.getApplicationContext();
        SupportSQLiteOpenHelper.Configuration configuration = SupportSQLiteOpenHelper.Configuration.builder(context)
                .callback(new SupportSQLiteOpenHelper.Callback(9) {
                    @Override
                    public void onCreate(SupportSQLiteDatabase database) {
                        database.execSQL("CREATE TABLE users (id TEXT PRIMARY KEY, password TEXT NOT NULL)");
                        database.execSQL("CREATE TABLE simulated_trades (user_id TEXT REFERENCES users(id), note TEXT)");
                    }

                    @Override
                    public void onUpgrade(SupportSQLiteDatabase database, int oldVersion, int newVersion) {
                        throw new AssertionError("This test invokes the migration directly");
                    }
                }).build();
        try (SupportSQLiteOpenHelper helper = new FrameworkSQLiteOpenHelperFactory().create(configuration)) {
            SupportSQLiteDatabase db = helper.getWritableDatabase();
            db.execSQL("INSERT INTO users VALUES ('student', 'test fixture only')");
            db.execSQL("INSERT INTO simulated_trades VALUES ('student', 'Keep this decision')");
            db.beginTransaction();
            try {
                InvestTrackRoomDatabase.MIGRATION_9_10.migrate(db);
                db.setTransactionSuccessful();
            } finally {
                db.endTransaction();
            }
            try (Cursor account = db.query("SELECT password, recovery_hash FROM users WHERE id='student'")) {
                assertTrue(account.moveToFirst());
                String hash = account.getString(0);
                assertFalse(hash.equals("test fixture only"));
                assertTrue(LocalCredentials.passwordMatches("test fixture only", hash));
                assertFalse(LocalCredentials.passwordMatches("other password", hash));
                assertNull(account.getString(1));
            }
            assertEquals(1, scalar(db, "SELECT COUNT(*) FROM simulated_trades WHERE note='Keep this decision'"));
        }
    }

    private int scalar(SupportSQLiteDatabase database, String sql) {
        try (Cursor cursor = database.query(sql)) {
            assertTrue(cursor.moveToFirst());
            return cursor.getInt(0);
        }
    }
}
