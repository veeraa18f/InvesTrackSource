import Foundation
import Network
import Security
import SwiftData
import SwiftUI

struct Stock: Identifiable, Hashable {
    let id: String
    let name: String
}

struct Quote: Decodable, Equatable {
    let symbol: String
    let currency: String
    let close: String
    let timestamp: Int64

    var price: Decimal? { Decimal(string: close, locale: Locale(identifier: "en_US_POSIX")) }
    var date: Date { Date(timeIntervalSince1970: TimeInterval(timestamp)) }
}

// Los precios del ejercicio están aislados por símbolo y nunca se solicitan al proveedor.
enum PracticeMarket {
    static let stock = Stock(id: "PEM-LAB", name: "PEM Lab")
    private static let openingTime: Int64 = 1_768_230_000

    static func quote(nextStage: Bool) -> Quote {
        Quote(symbol: stock.id, currency: "USD", close: nextStage ? "220.00" : "200.00",
              timestamp: openingTime + (nextStage ? 60 : 0))
    }

    static func canAdvance(_ current: CachedQuote?) -> Bool {
        current?.date == quote(nextStage: false).date
    }
}

struct QuoteSnapshot {
    let close: String
    let date: Date
    var price: Decimal? { Decimal(string: close, locale: Locale(identifier: "en_US_POSIX")) }
}

// Conserva en SwiftData el último precio válido y la hora de cada símbolo. Se comparte entre sesiones.
@Model
final class CachedQuote {
    @Attribute(.unique) var symbol: String
    var close: String
    var date: Date

    init(quote: Quote) {
        symbol = quote.symbol
        close = quote.close
        date = quote.date
    }

    var price: Decimal? { Decimal(string: close, locale: Locale(identifier: "en_US_POSIX")) }
    var snapshot: QuoteSnapshot { QuoteSnapshot(close: close, date: date) }
}

// Guarda un favorito asociado al identificador de su cuenta.
@Model
final class FavoriteStock {
    var symbol: String
    var name: String
    var owner: String?

    init(stock: Stock, owner: String?) {
        symbol = stock.id
        name = stock.name
        self.owner = owner
    }

    var stock: Stock { Stock(id: symbol, name: name) }
}

// Registra una operación simulada con el precio aplicado, los importes, la nota y su propietario.
@Model
final class LocalTrade {
    @Attribute(.unique) var requestID: UUID
    var symbol: String
    var name: String
    var buy: Bool
    var shares: Int64
    var price: String
    var quoteDate: Date
    var amount: Int64
    var cost: Int64
    var created: Date
    var note: String
    var owner: String?

    init(requestID: UUID, stock: Stock, buy: Bool, shares: Int64, quote: QuoteSnapshot,
         preview: TradePreview, note: String, owner: String?) {
        self.requestID = requestID
        symbol = stock.id
        name = stock.name
        self.buy = buy
        self.shares = shares
        price = quote.close
        quoteDate = quote.date
        amount = preview.amount
        cost = preview.cost
        created = .now
        self.note = note
        self.owner = owner
    }
}

// Recalcula saldo, posiciones y resultado realizado en orden cronológico desde el saldo inicial.
struct Ledger {
    var cash = TradeRules.initialCash
    var realized: Int64 = 0
    var holdings: [String: Holding] = [:]
    var stocks: [String: Stock] = [:]

    init(trades: [LocalTrade]) {
        for trade in trades.sorted(by: { $0.created < $1.created }) {
            var holding = holdings[trade.symbol, default: Holding()]
            stocks[trade.symbol] = Stock(id: trade.symbol, name: trade.name)
            if trade.buy {
                cash -= trade.amount
                holding.shares += trade.shares
                holding.cost += trade.cost
            } else {
                cash += trade.amount
                holding.shares -= trade.shares
                holding.cost -= trade.cost
                // Solo la parte vendida contribuye aquí al resultado realizado.
                realized += trade.amount - trade.cost
            }
            holdings[trade.symbol] = holding.shares == 0 ? nil : holding
        }
    }
}

// Combina los símbolos destacados y los listados empaquetados con la aplicación.
enum StockCatalog {
    static let logos = [
        "AAPL": "apple", "AMZN": "amazon", "COST": "costco", "DIS": "disney",
        "GOOGL": "google", "GOOG": "google", "HD": "home_depot", "JNJ": "johnson_johnson",
        "JPM": "jpmorgan", "MA": "mastercard", "META": "meta", "MSFT": "microsoft",
        "NFLX": "netflix", "NVDA": "nvidia", "ORCL": "oracle", "PG": "procter_gamble",
        "TSLA": "tesla", "UNH": "unitedhealth", "V": "visa", "WMT": "walmart", "XOM": "exxon"
    ].mapValues { "Stock_" + $0 }

    static let starters = [
        Stock(id: "AAPL", name: "Apple"), Stock(id: "MSFT", name: "Microsoft"),
        Stock(id: "ASTS", name: "AST SpaceMobile"), Stock(id: "SOFI", name: "SoFi Technologies"),
        Stock(id: "NVDA", name: "Nvidia"), Stock(id: "RIVN", name: "Rivian")
    ]

    // Interpreta el mismo directorio inicial de Nasdaq Trader que Android.
    static func load() -> [Stock] {
        var entries = Dictionary(uniqueKeysWithValues: starters.map { ($0.id, $0) })
        for (resource, other) in [("nasdaqlisted", false), ("otherlisted", true)] {
            guard let url = Bundle.main.url(forResource: resource, withExtension: "txt"),
                  let data = try? String(contentsOf: url, encoding: .utf8) else { continue }
            for line in data.split(whereSeparator: { $0.isNewline }).dropFirst() {
                let columns = line.split(separator: "|", omittingEmptySubsequences: false)
                let flag = other ? 6 : 3
                let symbol = other ? 7 : 0
                guard columns.count > max(flag, symbol), columns[flag] == "N" else { continue }
                let ticker = String(columns[symbol])
                let name = String(columns[1]).trimmingCharacters(in: .whitespaces)
                guard ticker.range(of: #"^[A-Z0-9][A-Z0-9.\-]{0,15}$"#,
                                   options: .regularExpression) != nil, !name.isEmpty else { continue }
                if entries[ticker] == nil { entries[ticker] = Stock(id: ticker, name: name) }
            }
        }
        return entries.values.sorted { $0.id < $1.id }
    }

    static func filter(_ entries: [Stock], by value: String) -> [Stock] {
        let query = value.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !query.isEmpty else { return starters }
        let ticker = query.uppercased()
        let words = words(in: query)
        func rank(_ stock: Stock) -> Int? {
            if stock.id == ticker { return 0 }
            if stock.id.hasPrefix(ticker) { return 1 }
            if stock.name.localizedStandardContains(query) || stock.id.contains(ticker) { return 2 }
            let name = Self.words(in: stock.name)
            if !words.isEmpty && words.allSatisfy({ part in name.contains { $0.hasPrefix(part) } }) { return 3 }
            if ticker.count >= 3, ticker.count <= 5, near(ticker, stock.id) { return 4 }
            if words.count >= 2, words.allSatisfy({ part in name.contains {
                $0.hasPrefix(part) || (part.count >= 4 && near(part, $0))
            } }) { return 5 }
            return nil
        }
        let matches: [(stock: Stock, rank: Int)] = entries.compactMap { stock in
            rank(stock).map { (stock, $0) }
        }
        let sorted = matches.sorted {
            $0.rank == $1.rank ? $0.stock.id < $1.stock.id : $0.rank < $1.rank
        }
        return sorted.prefix(24).map(\.stock)
    }

    private static func words(in text: String) -> [String] {
        text.folding(options: [.diacriticInsensitive, .caseInsensitive], locale: .current)
            .split(whereSeparator: { !$0.isLetter && !$0.isNumber }).map(String.init)
    }

    // Acepta una letra sobrante, ausente, cambiada o dos letras contiguas invertidas.
    private static func near(_ a: String, _ b: String) -> Bool {
        let left = Array(a), right = Array(b)
        guard abs(left.count - right.count) <= 1 else { return false }
        if left.count == right.count {
            let differences = left.indices.filter { left[$0] != right[$0] }
            if differences.count <= 1 { return true }
            guard differences.count == 2, differences[0] + 1 == differences[1] else { return false }
            return left[differences[0]] == right[differences[1]] && left[differences[1]] == right[differences[0]]
        }
        let shorter = left.count < right.count ? left : right
        let longer = left.count < right.count ? right : left
        let first = shorter.indices.first { shorter[$0] != longer[$0] } ?? shorter.count
        return shorter.dropFirst(first).elementsEqual(longer.dropFirst(first + 1))
    }
}

enum QuoteError: Error {
    case needsKey, limit, invalidKey, noPrice, offline, unavailable

    var message: LocalizedStringKey {
        switch self {
        case .needsKey: "Añade tu clave gratuita de Twelve Data en Mercado."
        case .invalidKey: "Twelve Data rechazó la clave."
        case .limit: "Se alcanzó un límite de consultas. Espera y reintenta."
        case .noPrice: "El proveedor no devolvió un precio para esta acción."
        case .offline: "Sin conexión. Se conservan las últimas cotizaciones guardadas."
        case .unavailable: "Error de conexión. Se conserva el precio guardado."
        }
    }
}

// Consulta Twelve Data por HTTPS, valida la respuesta y controla el ritmo de peticiones.
actor QuoteService {
    static let shared = QuoteService()
    private var nextRequest = Date.distantPast
    private let defaults = UserDefaults.standard
    private let session = URLSession(configuration: .ephemeral, delegate: NoRedirect(), delegateQueue: nil)

    func fetch(_ symbol: String, key: String?) async throws -> Quote {
        guard key != nil || symbol == "AAPL" else { throw QuoteError.needsKey }
        while nextRequest > .now {
            try await Task.sleep(for: .seconds(max(0, nextRequest.timeIntervalSinceNow)))
        }
        try Task.checkCancellation()
        if key != nil { try countCredit() }
        nextRequest = .now.addingTimeInterval(8)
        var url = URLComponents(string: "https://api.twelvedata.com/quote")!
        url.queryItems = [URLQueryItem(name: "symbol", value: symbol),
                          URLQueryItem(name: "interval", value: "1min"),
                          URLQueryItem(name: "country", value: "United States")]
        var request = URLRequest(url: url.url!, timeoutInterval: 12)
        // La clave viaja en la cabecera de la petición. La sesión efímera evita una caché HTTP persistente.
        request.setValue("apikey " + (key ?? "demo"), forHTTPHeaderField: "Authorization")
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        let (data, response) = try await session.data(for: request)
        guard let http = response as? HTTPURLResponse else { throw QuoteError.unavailable }
        let code = (try? JSONDecoder().decode(APIError.self, from: data).code) ?? http.statusCode
        switch code {
        case 401: throw QuoteError.invalidKey
        case 429:
            nextRequest = max(nextRequest, .now.addingTimeInterval(60))
            throw QuoteError.limit
        case 400, 403, 404: throw QuoteError.noPrice
        default: break
        }
        guard (200...299).contains(http.statusCode) else { throw QuoteError.unavailable }
        return try Self.decode(data, symbol: symbol)
    }

    static func decode(_ data: Data, symbol: String) throws -> Quote {
        guard let quote = try? JSONDecoder().decode(Quote.self, from: data),
              quote.symbol == symbol, quote.currency == "USD", (1..<10_000_000_000).contains(quote.timestamp),
              quote.close.range(of: #"^[0-9]{1,16}(?:\.[0-9]{1,8})?$"#, options: .regularExpression) != nil,
              quote.close.filter(\.isNumber).count <= 16,
              let price = quote.price, price > 0 else { throw QuoteError.noPrice }
        return quote
    }

    private func countCredit() throws {
        let day = Int(Date.now.timeIntervalSince1970 / 86_400)
        let count = defaults.integer(forKey: "marketDay") == day ? defaults.integer(forKey: "marketCount") : 0
        guard count < 800 else { throw QuoteError.limit }
        defaults.set(day, forKey: "marketDay")
        defaults.set(count + 1, forKey: "marketCount")
    }

    private struct APIError: Decodable { let code: Int }
}

private final class NoRedirect: NSObject, URLSessionTaskDelegate {
    func urlSession(_ session: URLSession, task: URLSessionTask,
                    willPerformHTTPRedirection response: HTTPURLResponse,
                    newRequest request: URLRequest, completionHandler: @escaping (URLRequest?) -> Void) {
        completionHandler(nil)
    }
}

// La clave se guarda como elemento del llavero, accesible desde la configuración de Mercado.
enum MarketKey {
    private static let service = "InvestTrack.TwelveData"

    static func read() -> String? {
        Keychain.read(service: service, account: "apiKey").flatMap { String(data: $0, encoding: .utf8) }
    }

    static func save(_ value: String) -> Bool {
        Keychain.save(Data(value.utf8), service: service, account: "apiKey")
    }

    static func clear() -> Bool { Keychain.clear(service: service, account: "apiKey") }
}

// Centraliza la lectura, escritura y borrado de los elementos del llavero que usa la app.
enum Keychain {
    private static func query(_ service: String, _ account: String) -> [String: Any] {
        [kSecClass as String: kSecClassGenericPassword,
         kSecAttrService as String: service, kSecAttrAccount as String: account]
    }

    static func read(service: String, account: String) -> Data? {
        var request = query(service, account)
        request[kSecReturnData as String] = true
        request[kSecMatchLimit as String] = kSecMatchLimitOne
        var result: CFTypeRef?
        guard SecItemCopyMatching(request as CFDictionary, &result) == errSecSuccess else { return nil }
        return result as? Data
    }

    static func save(_ value: Data, service: String, account: String) -> Bool {
        let query = query(service, account)
        let changes: [String: Any] = [kSecValueData as String: value]
        let status = SecItemUpdate(query as CFDictionary, changes as CFDictionary)
        if status == errSecSuccess { return true }
        guard status == errSecItemNotFound else { return false }
        var insert = query.merging(changes) { _, value in value }
        insert[kSecAttrAccessible as String] = kSecAttrAccessibleWhenUnlockedThisDeviceOnly
        return SecItemAdd(insert as CFDictionary, nil) == errSecSuccess
    }

    static func clear(service: String, account: String) -> Bool {
        let status = SecItemDelete(query(service, account) as CFDictionary)
        return status == errSecSuccess || status == errSecItemNotFound
    }
}

// Actualiza solo la pantalla activa y conserva las últimas cotizaciones válidas en SwiftData.
@MainActor
final class MarketUpdates: ObservableObject {
    @Published private(set) var online = false
    @Published private(set) var keyVersion = 0
    private let monitor = NWPathMonitor()
    private var lastSuccess: [String: Date] = [:]
    private var pending: Set<String> = []

    init() {
        monitor.pathUpdateHandler = { [weak self] path in
            let reachable = path.status == .satisfied
            Task { @MainActor in self?.online = reachable }
        }
        monitor.start(queue: DispatchQueue(label: "InvestTrack.Connection"))
    }

    deinit { monitor.cancel() }

    func keyChanged() {
        lastSuccess.removeAll()
        keyVersion += 1
    }

    func refresh(_ symbol: String, context: ModelContext, force: Bool = false) async throws {
        // PEM Lab obtiene sus precios localmente y queda fuera de las peticiones a Twelve Data.
        guard symbol != PracticeMarket.stock.id else { return }
        guard online else { throw QuoteError.offline }
        let key = MarketKey.read()
        guard key != nil || symbol == "AAPL" else { throw QuoteError.needsKey }
        let version = keyVersion
        if !force, let last = lastSuccess[symbol], Date.now.timeIntervalSince(last) < 55 { return }
        guard pending.insert(symbol).inserted else { return }
        defer { pending.remove(symbol) }
        let received = try await QuoteService.shared.fetch(symbol, key: key)
        try Task.checkCancellation()
        // Una respuesta pendiente de la clave anterior se descarta si se cambió la configuración.
        guard keyVersion == version else { throw CancellationError() }
        try store(received, context: context)
        lastSuccess[symbol] = .now
    }

    func preparePractice(context: ModelContext, nextStage: Bool = false) throws {
        try store(PracticeMarket.quote(nextStage: nextStage), context: context)
    }

    private func store(_ received: Quote, context: ModelContext) throws {
        let symbol = received.symbol
        let descriptor = FetchDescriptor<CachedQuote>(predicate: #Predicate { $0.symbol == symbol })
        // Solo una cotización con una fecha igual o posterior sustituye el valor conservado.
        if let current = try context.fetch(descriptor).first {
            if received.date >= current.date {
                current.close = received.close
                current.date = received.date
            }
        } else {
            context.insert(CachedQuote(quote: received))
        }
        do { try context.save() }
        catch { context.rollback(); throw error }
    }
}

// Solicita actualizaciones en primer plano mientras la pestaña correspondiente está visible.
struct LiveQuotes: ViewModifier {
    let symbols: [String]
    @Environment(\.scenePhase) private var scene
    @Environment(\.modelContext) private var context
    @Environment(\.quotesVisible) private var quotesVisible
    @EnvironmentObject private var market: MarketUpdates

    func body(content: Content) -> some View {
        content.task(id: MarketTask(online: market.online, active: scene == .active && quotesVisible,
                                    version: market.keyVersion, symbols: symbols)) {
            guard market.online, scene == .active, quotesVisible, !symbols.isEmpty else { return }
            do {
                try await Task.sleep(for: .milliseconds(500))
                while !Task.isCancelled {
                    for symbol in symbols where symbol != PracticeMarket.stock.id {
                        try Task.checkCancellation()
                        do { try await market.refresh(symbol, context: context) }
                        catch QuoteError.invalidKey { return }
                        catch QuoteError.limit { break }
                        catch is CancellationError { return }
                        catch { continue }
                    }
                    try await Task.sleep(for: .seconds(60))
                }
            } catch { return }
        }
    }
}

private enum QuoteVisibility: EnvironmentKey {
    static let defaultValue = false
}

extension EnvironmentValues {
    var quotesVisible: Bool {
        get { self[QuoteVisibility.self] }
        set { self[QuoteVisibility.self] = newValue }
    }
}

struct MarketTask: Equatable {
    let online: Bool
    let active: Bool
    let version: Int
    let symbols: [String]
}

struct OfflineRow: View {
    @EnvironmentObject private var market: MarketUpdates

    var body: some View {
        if !market.online {
            Label("Sin conexión. Se conservan las últimas cotizaciones guardadas.", systemImage: "wifi.slash")
                .font(.footnote).foregroundStyle(.secondary)
        }
    }
}
