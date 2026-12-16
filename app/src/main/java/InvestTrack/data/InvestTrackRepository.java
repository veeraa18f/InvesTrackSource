package InvestTrack.data;

import android.content.Context;

import InvestTrack.data.AssetDao;
import InvestTrack.data.AssetEntity;
import InvestTrack.data.FavoriteDao;
import InvestTrack.data.FavoriteEntity;
import InvestTrack.data.InvestTrackRoomDatabase;
import InvestTrack.data.UserAssetDao;
import InvestTrack.data.UserAssetEntity;
import InvestTrack.data.UserDao;
import InvestTrack.data.UserEntity;
import InvestTrack.data.Asset;
import InvestTrack.data.InvestmentJsonLoader;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Centraliza el acceso de la app a cuentas, activos, favoritos, cotizaciones y operaciones simuladas. */
public class InvestTrackRepository {

    public static final String GUEST_USER_ID = "guest-user";
    public static final String DEMO_USER_ID = "demo-user";

    private static InvestTrackRepository instance;

    private final InvestTrackRoomDatabase database;
    private final AssetDao assetDao;
    private final UserDao userDao;
    private final UserAssetDao userAssetDao;
    private final FavoriteDao favoriteDao;
    private final SimulationDao simulationDao;
    private final InvestmentJsonLoader jsonLoader;
    private final ExecutorService databaseExecutor = Executors.newSingleThreadExecutor();

    private InvestTrackRepository(Context context) {
        Context appContext = context.getApplicationContext();
        database = InvestTrackRoomDatabase.getInstance(appContext);
        assetDao = database.assetDao();
        userDao = database.userDao();
        userAssetDao = database.userAssetDao();
        favoriteDao = database.favoriteDao();
        simulationDao = database.simulationDao();
        jsonLoader = new InvestmentJsonLoader(appContext);
        ensureDefaultUsers();
        seedCatalog();
    }

    public static synchronized InvestTrackRepository getInstance(Context context) {
        if (instance == null) {
            instance = new InvestTrackRepository(context);
        }
        return instance;
    }

    public static synchronized void resetInstanceForTests(Context context) {
        if (instance != null) {
            instance.databaseExecutor.shutdownNow();
            instance = null;
        }
        InvestTrackRoomDatabase.resetInstanceForTests(context);
    }

    // Inversiones manuales. Estas operaciones consultan y modifican posiciones vinculadas a la cuenta.
    public List<Asset> getAllAssets() {
        return getAllAssets(GUEST_USER_ID);
    }

    public List<Asset> getAllAssets(String userId) {
        String resolvedUserId = resolveUserId(userId);
        return execute(() -> mapAssets(userAssetDao.getPortfolioAssets(resolvedUserId)));
    }

    public Asset getAssetById(String assetId) {
        return getAssetById(GUEST_USER_ID, assetId);
    }

    public Asset getAssetById(String userId, String assetId) {
        String resolvedUserId = resolveUserId(userId);
        return execute(() -> mapAsset(userAssetDao.getPortfolioAssetById(resolvedUserId, assetId)));
    }

    public List<Asset> getAvailableCatalogAssets(String userId) {
        String resolvedUserId = resolveUserId(userId);
        if (GUEST_USER_ID.equals(resolvedUserId)) {
            return new ArrayList<>();
        }

        return execute(() -> {
            List<Asset> availableAssets = new ArrayList<>();
            for (AssetEntity asset : assetDao.getCatalogAssets()) {
                if (simulationDao.getQuote(asset.id) != null
                        && userAssetDao.containsAsset(resolvedUserId, asset.id) == 0) {
                    availableAssets.add(mapAsset(asset));
                }
            }
            return availableAssets;
        });
    }

    public boolean addAsset(
            String userId,
            String name,
            String ticker,
            String type,
            double currentPrice,
            double quantity,
            double averagePrice
    ) {
        if (!hasText(name)
                || !hasText(ticker)
                || !isSupportedAssetType(type)
                || currentPrice < 0
                || quantity < 0
                || averagePrice < 0) {
            return false;
        }

        String resolvedUserId = resolveUserId(userId);
        if (GUEST_USER_ID.equals(resolvedUserId)) {
            return false;
        }

        String normalizedTicker = ticker.trim().toUpperCase(Locale.US);
        String normalizedType = normalizeAssetType(type);
        String id = buildAssetId(normalizedTicker);
        String logoDrawableName = getDefaultLogoDrawableName(normalizedTicker, normalizedType);

        try {
            return execute(() -> {
                AssetEntity existingAsset = assetDao.getAssetByTicker(normalizedTicker, normalizedType);
                if (existingAsset != null) {
                    if (userAssetDao.containsAsset(resolvedUserId, existingAsset.id) > 0) {
                        return false;
                    }

                    userAssetDao.insertUserAsset(new UserAssetEntity(
                            resolvedUserId,
                            existingAsset.id,
                            currentPrice,
                            quantity,
                            averagePrice,
                            userAssetDao.getMaxDisplayOrder(resolvedUserId) + 1
                    ));
                    return true;
                }

                if (assetDao.getAssetById(id) != null) {
                    return false;
                }

                AssetEntity asset = new AssetEntity(
                        id,
                        name.trim(),
                        normalizedTicker,
                        normalizedType,
                        currentPrice,
                        quantity,
                        averagePrice,
                        logoDrawableName,
                        false,
                        assetDao.getMaxDisplayOrder() + 1
                );
                assetDao.insertAsset(asset);
                userAssetDao.insertUserAsset(new UserAssetEntity(
                        resolvedUserId,
                        id,
                        currentPrice,
                        quantity,
                        averagePrice,
                        userAssetDao.getMaxDisplayOrder(resolvedUserId) + 1
                ));
                return true;
            });
        } catch (IllegalStateException exception) {
            return false;
        }
    }

    public boolean addCatalogAsset(String userId, String assetId, double quantity) {
        if (!hasText(assetId) || quantity <= 0) {
            return false;
        }

        String resolvedUserId = resolveUserId(userId);
        if (GUEST_USER_ID.equals(resolvedUserId)) {
            return false;
        }

        return execute(() -> database.runInTransaction(() -> {
            AssetEntity asset = assetDao.getAssetById(assetId);
            MarketQuote quote = simulationDao.getQuote(assetId);
            if (asset == null || quote == null || userAssetDao.containsAsset(resolvedUserId, asset.id) > 0) {
                return false;
            }

            userAssetDao.insertUserAsset(new UserAssetEntity(
                    resolvedUserId,
                    asset.id,
                    quote.amount().doubleValue(),
                    quantity,
                    quote.amount().doubleValue(),
                    userAssetDao.getMaxDisplayOrder(resolvedUserId) + 1
            ));
            return true;
        }));
    }

    public boolean updateAssetPosition(String assetId, double currentPrice, double quantity) {
        return updateAssetPosition(GUEST_USER_ID, assetId, currentPrice, quantity);
    }

    public boolean updateAssetPosition(String userId, String assetId, double currentPrice, double quantity) {
        if (!hasText(assetId) || currentPrice < 0 || quantity < 0) {
            return false;
        }
        String resolvedUserId = resolveUserId(userId);
        if (GUEST_USER_ID.equals(resolvedUserId)) {
            return false;
        }
        return execute(() -> userAssetDao.updatePosition(
                resolvedUserId,
                assetId,
                currentPrice,
                quantity
        ) > 0);
    }

    public boolean removeAsset(String userId, String assetId) {
        if (!hasText(assetId)) {
            return false;
        }

        String resolvedUserId = resolveUserId(userId);
        if (GUEST_USER_ID.equals(resolvedUserId)) {
            return false;
        }

        return execute(() -> {
            final int[] deletedRows = new int[1];
            database.runInTransaction(() -> {
                if (!isMarketStock(assetDao.getAssetById(assetId))) {
                    favoriteDao.deleteFavorite(resolvedUserId, assetId);
                }
                deletedRows[0] = userAssetDao.deleteUserAsset(resolvedUserId, assetId);
            });
            return deletedRows[0] > 0;
        });
    }

    // Cuentas locales. Agrupa el acceso, el registro y las actualizaciones de perfil.
    public UserEntity authenticateUser(String email, String password) {
        if (!hasText(email) || !hasText(password)) {
            return null;
        }
        return execute(() -> {
            UserEntity user = userDao.getUserByEmail(normalizeEmail(email));
            return user != null && LocalCredentials.passwordMatches(password, user.password) ? user : null;
        });
    }

    public UserEntity createUser(String name, String email, String password) {
        return createUser(name, email, password, null);
    }

    public String registerUser(String name, String email, String password) {
        String code = LocalCredentials.newRecoveryCode();
        return createUser(name, email, password, code) == null ? null : code;
    }

    private UserEntity createUser(String name, String email, String password, String recoveryCode) {
        if (!hasText(name) || !hasText(email) || !hasText(password)) {
            return null;
        }

        String normalizedEmail = normalizeEmail(email);
        String normalizedName = name.trim();
        try {
            UserEntity user = execute(() -> {
                if (userDao.getUserByEmail(normalizedEmail) != null) {
                    return null;
                }

                String id = UUID.randomUUID().toString();
                UserEntity createdUser = new UserEntity(
                        id,
                        normalizedEmail,
                        LocalCredentials.passwordHash(password),
                        recoveryCode == null ? null : LocalCredentials.recoveryHash(id, recoveryCode),
                        normalizedName,
                        "+34 600 000 000",
                        1
                );
                userDao.insertUser(createdUser);
                return createdUser;
            });
            return user;
        } catch (IllegalStateException exception) {
            return null;
        }
    }

    public UserEntity getUserById(String userId) {
        if (!hasText(userId)) {
            return null;
        }
        return execute(() -> userDao.getUserById(userId));
    }

    public boolean userExistsByEmail(String email) {
        if (!hasText(email)) {
            return false;
        }
        String normalizedEmail = normalizeEmail(email);
        return execute(() -> userDao.getUserByEmail(normalizedEmail) != null);
    }

    public boolean resetPassword(String email, String recoveryCode, String newPassword) {
        if (!hasText(email) || !hasText(recoveryCode) || !hasText(newPassword)) {
            return false;
        }
        return execute(() -> {
            UserEntity user = userDao.getUserByEmail(normalizeEmail(email));
            return user != null && LocalCredentials.recoveryMatches(user.id, recoveryCode, user.recoveryHash)
                    && userDao.updatePassword(user.id, LocalCredentials.passwordHash(newPassword)) > 0;
        });
    }

    public String renewRecoveryCode(String userId) {
        if (!hasText(userId) || GUEST_USER_ID.equals(userId)) {
            return null;
        }
        return execute(() -> {
            String code = LocalCredentials.newRecoveryCode();
            return userDao.updateRecoveryHash(userId, LocalCredentials.recoveryHash(userId, code)) > 0
                    ? code : null;
        });
    }

    public boolean updateUserProfile(String userId, String name, String phone, String email) {
        if (!hasText(userId) || !hasText(name) || !hasText(phone) || !hasText(email)) {
            return false;
        }

        try {
            return execute(() -> userDao.updateProfile(
                    userId,
                    name.trim(),
                    phone.trim(),
                    normalizeEmail(email)
            ) > 0);
        } catch (IllegalStateException exception) {
            return false;
        }
    }

    public boolean updateUserProfilePhoto(String userId, int profilePhotoIndex) {
        if (!hasText(userId)) {
            return false;
        }
        return execute(() -> userDao.updateProfilePhoto(userId, profilePhotoIndex) > 0);
    }

    // Favoritos. Conserva la selección de activos correspondiente a cada usuario.
    public boolean isFavorite(String userId, String assetId) {
        if (!hasText(assetId)) {
            return false;
        }
        String resolvedUserId = resolveUserId(userId);
        return execute(() -> favoriteDao.isFavorite(resolvedUserId, assetId) > 0);
    }

    public boolean toggleFavorite(String userId, String assetId) {
        if (!hasText(assetId)) {
            return false;
        }

        String resolvedUserId = resolveUserId(userId);
        return execute(() -> {
            if (userAssetDao.containsAsset(resolvedUserId, assetId) == 0
                    && !isMarketStock(assetDao.getAssetById(assetId))) {
                return false;
            }

            // Un favorito guarda la relación entre el perfil y el activo, incluso si no hay una posición abierta.
            if (favoriteDao.isFavorite(resolvedUserId, assetId) > 0) {
                favoriteDao.deleteFavorite(resolvedUserId, assetId);
                return false;
            }

            favoriteDao.insertFavorite(new FavoriteEntity(resolvedUserId, assetId));
            return true;
        });
    }

    public List<Asset> getFavoriteAssets(String userId) {
        String resolvedUserId = resolveUserId(userId);
        return execute(() -> mapAssets(favoriteDao.getFavoriteAssets(resolvedUserId)));
    }

    // Catálogo del mercado. Registra los símbolos encontrados para que se puedan abrir sus fichas.
    public List<Asset> getMarketStocks() {
        return execute(() -> mapAssets(assetDao.getMarketStocks()));
    }

    public Asset registerMarketStock(String ticker, String name) {
        String symbol = ticker.toUpperCase(Locale.ROOT);
        if (!symbol.matches("[A-Z0-9][A-Z0-9.\\-]{0,15}") || !hasText(name)) {
            return null;
        }
        return execute(() -> database.runInTransaction(() -> {
            AssetEntity existing = assetDao.getAssetByTicker(symbol, "Stock");
            if (existing != null) {
                if (!isMarketStock(existing)) {
                    assetDao.enableMarketStock(existing.id, name);
                }
                return mapAsset(assetDao.getAssetById(existing.id));
            }
            String id = "market-" + symbol.toLowerCase(Locale.ROOT);
            assetDao.insertAssetIfAbsent(new AssetEntity(id, name, symbol, "Stock",
                    0, 0, 0, getDefaultLogoDrawableName(symbol, "Stock"), true, assetDao.getMaxDisplayOrder() + 1));
            return mapAsset(assetDao.getAssetByTicker(symbol, "Stock"));
        }));
    }

    public Asset getMarketStock(String assetId) {
        return execute(() -> {
            AssetEntity asset = assetDao.getAssetById(assetId);
            return isMarketStock(asset) ? mapAsset(asset) : null;
        });
    }

    // Caché de mercado. Recupera las cotizaciones guardadas y conserva la más reciente de cada acción.
    public Map<String, MarketQuote> getMarketQuotes() {
        return execute(() -> {
            Map<String, MarketQuote> quotes = new HashMap<>();
            for (MarketQuote quote : simulationDao.getQuotes()) {
                quotes.put(quote.assetId, quote);
            }
            return quotes;
        });
    }

    public MarketQuote getMarketQuote(Asset asset) {
        return execute(() -> simulationDao.getQuote(asset.getId()));
    }

    public Map<String, MarketQuote> saveMarketQuotes(Collection<MarketQuote> quotes) {
        return execute(() -> database.runInTransaction(() -> {
            Map<String, MarketQuote> updated = new HashMap<>();
            for (MarketQuote quote : quotes) {
                if (quote.isNewerThan(simulationDao.getQuote(quote.assetId))) {
                    simulationDao.saveQuote(quote);
                    updated.put(quote.assetId, quote);
                }
            }
            return updated;
        }));
    }

    // El historial de cada perfil permite reconstruir el saldo y las posiciones al reabrir la app.
    public SimulatedPortfolio getSimulatedPortfolio(String userId) {
        return execute(() -> new SimulatedPortfolio(simulationDao.getTrades(userId)));
    }

    public void updateTradeNote(String userId, long sequence, String note) {
        // El DAO usa perfil y secuencia para que la edición afecte solo a la operación de ese usuario.
        executeVoid(() -> simulationDao.updateNote(userId, sequence, note.trim()));
    }

    public TradePreview previewTrade(String userId, MarketQuote quote, boolean buy, long quantityMicros) {
        return new TradePreview(getSimulatedPortfolio(userId), quote, buy, quantityMicros);
    }

    public boolean confirmTrade(String userId, String requestId, TradePreview preview, String note) {
        return execute(() -> database.runInTransaction(() -> {
            // Confirmar de nuevo la misma solicitud devuelve éxito sin duplicar la operación.
            if (simulationDao.hasTrade(userId, requestId) > 0) {
                return true;
            }
            if (userDao.getUserById(userId) == null || !isMarketStock(assetDao.getAssetById(preview.quote.assetId))) {
                return false;
            }
            // Revalida el saldo y la posición actuales con la cotización fijada al abrir el formulario.
            TradePreview current = new TradePreview(new SimulatedPortfolio(simulationDao.getTrades(userId)),
                    preview.quote, preview.buy, preview.quantityMicros);
            if (current.error != TradeError.NONE || preview.error != TradeError.NONE
                    || current.resultingBalanceCents != preview.resultingBalanceCents
                    || current.costCents != preview.costCents) {
                return false;
            }
            simulationDao.insertTrade(new SimulatedTrade(0, requestId, userId, current.quote.assetId,
                    current.buy, current.quantityMicros, current.quote.price, current.quote.timestamp,
                    current.amountCents, current.costCents, System.currentTimeMillis(), note.trim()));
            return true;
        }));
    }

    public enum TradeError { NONE, QUANTITY, AMOUNT, CASH, HOLDINGS }

    public static final class TradePreview {
        public final MarketQuote quote;
        public final boolean buy;
        public final long quantityMicros;
        public final long amountCents;
        public final long resultingBalanceCents;
        public final TradeError error;
        private final long costCents;

        private TradePreview(SimulatedPortfolio portfolio, MarketQuote quote, boolean buy, long quantityMicros) {
            this.quote = quote;
            this.buy = buy;
            this.quantityMicros = quantityMicros;
            long amount = 0;
            long cost = 0;
            long balance = portfolio.balanceCents;
            TradeError validation = TradeError.NONE;
            SimulatedPortfolio.Position position = portfolio.position(quote.assetId);
            try {
                if (quantityMicros <= 0) {
                    validation = TradeError.QUANTITY;
                } else if (!buy && quantityMicros > position.quantityMicros) {
                    validation = TradeError.HOLDINGS;
                } else {
                    amount = SimulatedPortfolio.amountCents(quote.amount(), quantityMicros);
                    if (amount <= 0) {
                        validation = TradeError.AMOUNT;
                    } else if (buy && amount > balance) {
                        validation = TradeError.CASH;
                    } else if (buy) {
                        Math.addExact(position.quantityMicros, quantityMicros);
                        Math.addExact(position.costCents, amount);
                        balance -= amount;
                        cost = amount;
                    } else {
                        cost = position.costOfSale(quantityMicros);
                        balance = Math.addExact(balance, amount);
                        Math.addExact(portfolio.realizedCents, amount - cost);
                    }
                }
            } catch (ArithmeticException exception) {
                validation = TradeError.AMOUNT;
            }
            amountCents = amount;
            costCents = cost;
            resultingBalanceCents = balance;
            error = validation;
        }
    }

    private static boolean isMarketStock(AssetEntity asset) {
        return asset != null && "Stock".equals(asset.type)
                && (asset.isCatalogAsset || "market-ibm".equals(asset.id));
    }

    // Datos iniciales. Prepara los perfiles y el catálogo que se usan en una instalación nueva.
    private void ensureDefaultUsers() {
        executeVoid(() -> userDao.insertUsers(
                new UserEntity(
                        GUEST_USER_ID,
                        "guest@investtrack.app",
                        "!",
                        null,
                        "Guest investor",
                        "+34 600 000 000",
                        1
                ),
                new UserEntity(
                        DEMO_USER_ID,
                        "demo@investtrack.app",
                        LocalCredentials.DEMO_PASSWORD_HASH,
                        null,
                        "Demo investor",
                        "+34 600 000 000",
                        1
                )
        ));
    }

    private void seedCatalog() {
        executeVoid(() -> database.runInTransaction(() -> {
            if (assetDao.countCatalogAssets() == 0) {
                List<Asset> assets = jsonLoader.loadAssets();
                for (int index = 0; index < assets.size(); index++) {
                    assetDao.insertAssetIfAbsent(mapAssetEntity(assets.get(index), index));
                }
            }
            if (assetDao.getAssetByTicker("IBM", "Stock") == null) {
                assetDao.insertAssetIfAbsent(new AssetEntity("market-ibm", "IBM", "IBM", "Stock",
                        0, 0, 0, "ic_chart_line", false, assetDao.getMaxDisplayOrder() + 1));
            }
        }));
    }

    private String resolveUserId(String userId) {
        if (!hasText(userId)) {
            return GUEST_USER_ID;
        }
        UserEntity user = getUserById(userId);
        return user == null ? GUEST_USER_ID : user.id;
    }

    private AssetEntity mapAssetEntity(Asset asset, int displayOrder) {
        return new AssetEntity(
                asset.getId(),
                asset.getName(),
                asset.getTicker(),
                asset.getType(),
                asset.getCurrentPrice(),
                asset.getQuantity(),
                asset.getAveragePrice(),
                asset.getLogoDrawableName(),
                true,
                displayOrder
        );
    }

    private List<Asset> mapAssets(List<AssetEntity> entities) {
        List<Asset> assets = new ArrayList<>();
        for (AssetEntity entity : entities) {
            assets.add(mapAsset(entity));
        }
        return assets;
    }

    private Asset mapAsset(AssetEntity entity) {
        if (entity == null) {
            return null;
        }
        return new Asset(
                entity.id,
                entity.name,
                entity.ticker,
                entity.type,
                entity.currentPrice,
                entity.quantity,
                entity.averagePrice,
                entity.logoDrawableName
        );
    }

    private String buildAssetId(String ticker) {
        return ticker.toLowerCase(Locale.US).replaceAll("[^a-z0-9]+", "_");
    }

    private boolean isSupportedAssetType(String type) {
        return "stock".equalsIgnoreCase(type) || "crypto".equalsIgnoreCase(type);
    }

    private String normalizeAssetType(String type) {
        return "crypto".equalsIgnoreCase(type) ? "Crypto" : "Stock";
    }

    private String getDefaultLogoDrawableName(String ticker, String type) {
        switch (ticker) {
            case "AAPL":
                return "logo_apple";
            case "MSFT":
                return "logo_microsoft";
            case "GOOG":
            case "GOOGL":
                return "logo_google";
            case "AMZN":
                return "logo_amazon";
            case "NVDA":
                return "logo_nvidia";
            case "META":
                return "logo_meta";
            case "TSLA":
                return "logo_tesla";
            case "JPM":
                return "logo_jpmorgan";
            case "V":
                return "logo_visa";
            case "WMT":
                return "logo_walmart";
            case "XOM":
                return "logo_exxon";
            case "UNH":
                return "logo_unitedhealth";
            case "JNJ":
                return "logo_johnson_johnson";
            case "PG":
                return "logo_procter_gamble";
            case "MA":
                return "logo_mastercard";
            case "HD":
                return "logo_home_depot";
            case "COST":
                return "logo_costco";
            case "NFLX":
                return "logo_netflix";
            case "ORCL":
                return "logo_oracle";
            case "DIS":
                return "logo_disney";
            case "BTC":
                return "logo_bitcoin";
            case "ETH":
                return "logo_ethereum";
            case "SOL":
                return "logo_solana";
            default:
                break;
        }
        return "Crypto".equals(type) ? "logo_bitcoin" : "ic_chart_line";
    }

    private String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.US);
    }

    private boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }

    // Acceso a Room. Envía las operaciones a un solo hilo para ordenar las lecturas y escrituras.
    private <T> T execute(Callable<T> callable) {
        try {
            return databaseExecutor.submit(callable).get();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Database operation interrupted.", exception);
        } catch (ExecutionException exception) {
            throw new IllegalStateException("Database operation failed.", exception.getCause());
        }
    }

    private void executeVoid(Runnable runnable) {
        execute(() -> {
            runnable.run();
            return null;
        });
    }
}
