import SwiftData
import SwiftUI

private enum AppTab: Hashable {
    case portfolio, market, favorites, map, profile
}

@main
@MainActor
struct InvestTrackApp: App {
    @StateObject private var session = LocalSession()
    @StateObject private var market = MarketUpdates()
    @AppStorage("appearance") private var theme = "system"
    @AppStorage("appLanguage") private var language = "es"
    @State private var tab = AppTab.portfolio

    // Crea las cinco pestañas tras el acceso e inyecta la sesión, la configuración y el estado de mercado.
    var body: some Scene {
        WindowGroup {
            Group {
                if session.signedIn {
                    TabView(selection: $tab) {
                        NavigationStack { PortfolioView(openMarket: { tab = .market }) }
                            .environment(\.quotesVisible, tab == .portfolio)
                            .tabItem { Label("Cartera", systemImage: "wallet.bifold") }
                            .tag(AppTab.portfolio)
                        NavigationStack { MarketView() }
                            .environment(\.quotesVisible, tab == .market)
                            .tabItem { Label("Mercado", systemImage: "chart.line.uptrend.xyaxis") }
                            .tag(AppTab.market)
                        NavigationStack { FavoritesView() }
                            .environment(\.quotesVisible, tab == .favorites)
                            .tabItem { Label("Favoritos", systemImage: "star") }
                            .tag(AppTab.favorites)
                        NavigationStack { NearbyView() }
                            .tabItem { Label("Mapa", systemImage: "map") }
                            .tag(AppTab.map)
                        NavigationStack { ProfileView() }
                            .tabItem { Label("Perfil", systemImage: "person.crop.circle") }
                            .tag(AppTab.profile)
                    }
                    .id(session.owner)
                } else {
                    AccessView()
                }
            }
            .environmentObject(session)
            .environmentObject(market)
            .environment(\.locale, Locale(identifier: language))
            .preferredColorScheme(theme == "dark" ? .dark : theme == "light" ? .light : nil)
            .modifier(BrandTint())
            .onChange(of: session.signedIn) { _, _ in tab = .portfolio }
        }
        // SwiftData abre el almacén local para operaciones, favoritos y cotizaciones.
        .modelContainer(for: [CachedQuote.self, FavoriteStock.self, LocalTrade.self])
    }
}

// Paleta de Android con contraste adaptado a los controles nativos de iOS.
private struct BrandTint: ViewModifier {
    @Environment(\.colorScheme) private var scheme
    func body(content: Content) -> some View {
        content.tint(scheme == .dark ? Color(rgb: 0x51D77D) : Color(rgb: 0x18854D))
    }
}

private struct BrandSurface: ViewModifier {
    @Environment(\.colorScheme) private var scheme
    func body(content: Content) -> some View {
        content.scrollContentBackground(.hidden)
            .background((scheme == .dark ? Color(rgb: 0x101715) : Color(rgb: 0xF4F3F1)).ignoresSafeArea())
    }
}

private extension Color {
    init(rgb: UInt32) {
        self.init(red: Double(rgb >> 16) / 255, green: Double((rgb >> 8) & 255) / 255,
                  blue: Double(rgb & 255) / 255)
    }
}

extension View {
    func investTrackStyle() -> some View { modifier(BrandSurface()) }
}

func money(_ cents: Int64) -> String {
    money(Decimal(cents))
}

func money(_ cents: Decimal) -> String {
    (cents / 100).formatted(.currency(code: "USD"))
}

func quantity(_ shares: Int64) -> String {
    (Decimal(shares) / Decimal(TradeRules.sharesPerUnit))
        .formatted(.number.precision(.fractionLength(0...6)))
}

// Cruza el catálogo con las últimas cotizaciones guardadas para mostrar el listado de Mercado.
struct MarketView: View {
    @Query private var prices: [CachedQuote]
    @State private var directory = StockCatalog.starters
    @State private var search = ""
    @State private var showKey = false
    @State private var showingDetail = false
    @EnvironmentObject private var market: MarketUpdates

    var body: some View {
        let cached = Dictionary(uniqueKeysWithValues: prices.map { ($0.symbol, $0) })
        let results = StockCatalog.filter(directory, by: search)
        List {
            NavigationLink("Ejercicio sin Internet") {
                MarketDetail(stock: PracticeMarket.stock)
                    .onAppear { showingDetail = true }
                    .onDisappear { showingDetail = false }
            }
            .accessibilityIdentifier("practice-open")
            OfflineRow()
            if MarketKey.read() == nil { Text("Demo de Apple. Añade tu clave en Datos.").font(.footnote) }
            if results.isEmpty { Text("No hay acciones que coincidan.").foregroundStyle(.secondary) }
            ForEach(results) { stock in
                NavigationLink {
                    MarketDetail(stock: stock)
                        .onAppear { showingDetail = true }
                        .onDisappear { showingDetail = false }
                } label: {
                    StockRow(stock: stock, price: cached[stock.id]?.price)
                }
            }
        }
        .investTrackStyle()
        .navigationTitle("Mercado")
        .searchable(text: $search, placement: .navigationBarDrawer(displayMode: .always),
                    prompt: "Nombre o símbolo")
        .toolbar { Button("Datos") { showKey = true } }
        .sheet(isPresented: $showKey) { KeyForm() }
        .task {
            directory = await Task.detached(priority: .utility) { StockCatalog.load() }.value
        }
        .modifier(LiveQuotes(symbols: showingDetail ? [] : Array(results.prefix(search.isEmpty ? 3 : 1).map(\.id))))
    }
}

// La ficha muestra precio y hora, permite marcar favoritos y abre el formulario de compra o venta.
struct MarketDetail: View {
    let stock: Stock
    @Environment(\.modelContext) private var context
    @Environment(\.scenePhase) private var scene
    @Environment(\.quotesVisible) private var quotesVisible
    @EnvironmentObject private var session: LocalSession
    @EnvironmentObject private var market: MarketUpdates
    @Query private var prices: [CachedQuote]
    @Query private var favorites: [FavoriteStock]
    @Query private var trades: [LocalTrade]
    @State private var loading = false
    @State private var status: LocalizedStringKey = "Consulta una cotización."
    @State private var ticket: TradeTicket?
    @State private var failureInPractice = false

    private var isPractice: Bool { stock.id == PracticeMarket.stock.id }
    private var quote: CachedQuote? { prices.first { $0.symbol == stock.id } }
    // Dos perfiles pueden guardar el mismo símbolo como favorito de forma independiente.
    private var favorite: FavoriteStock? { favorites.first { $0.symbol == stock.id && $0.owner == session.owner } }

    var body: some View {
        let ledger = Ledger(trades: trades.filter { $0.owner == session.owner })
        Form {
            Section("Cotización") {
                if !isPractice { OfflineRow() }
                StockRow(stock: stock, price: nil)
                if let quote, let price = quote.price {
                    Text(price.formatted(.currency(code: "USD"))).font(.title2)
                    LabeledContent("Hora de la cotización", value: quote.date.formatted(date: .abbreviated, time: .shortened))
                } else {
                    Text("Sin cotización").foregroundStyle(.secondary)
                }
                if isPractice {
                    Text("Precio ficticio del ejercicio · USD.")
                    if PracticeMarket.canAdvance(quote) {
                        Button("Simular subida a 220 USD") { preparePractice(nextStage: true) }
                            .accessibilityIdentifier("practice-advance")
                    }
                    if failureInPractice {
                        Text("No se pudo guardar el cambio.").foregroundStyle(.red)
                        if quote == nil {
                            Button("Cargar precio del ejercicio") { preparePractice(nextStage: false) }
                        }
                    }
                } else {
                    if loading { ProgressView("Consultando precios…") }
                    else if market.online { Text(status) }
                    Button("Reintentar cotizaciones") { Task { await refresh(force: true) } }
                        .disabled(loading || !market.online)
                }
            }
            Section("Operación simulada") {
                LabeledContent("Saldo ficticio disponible", value: money(ledger.cash))
                LabeledContent("Acciones en cartera", value: quantity(ledger.holdings[stock.id]?.shares ?? 0))
                Button("Comprar") { openTicket(buy: true) }.disabled(quote == nil)
                Button("Vender") { openTicket(buy: false) }
                    .disabled(quote == nil || (ledger.holdings[stock.id]?.shares ?? 0) <= 0)
            }
            if session.owner != nil {
                Button(favorite == nil ? "Añadir a favoritos" : "Quitar de favoritos", action: toggleFavorite)
            } else {
                Text("Inicia sesión para guardar favoritos.").foregroundStyle(.secondary)
            }
        }
        .investTrackStyle()
        .navigationTitle(stock.name)
        .task(id: stock.id) {
            if isPractice { preparePractice(nextStage: false) }
        }
        .task(id: MarketTask(online: market.online, active: scene == .active && quotesVisible,
                             version: market.keyVersion, symbols: [stock.id])) {
            guard !isPractice, market.online, scene == .active, quotesVisible else { return }
            while !Task.isCancelled {
                await refresh()
                do { try await Task.sleep(for: .seconds(60)) }
                catch { return }
            }
        }
        .sheet(item: $ticket) { TradeForm(stock: stock, ticket: $0) }
    }

    @MainActor private func preparePractice(nextStage: Bool) {
        do {
            try market.preparePractice(context: context, nextStage: nextStage)
            failureInPractice = false
        } catch {
            failureInPractice = true
        }
    }

    @MainActor private func refresh(force: Bool = false) async {
        guard !loading else { return }
        loading = true
        defer { loading = false }
        do {
            try await market.refresh(stock.id, context: context, force: force)
            status = MarketKey.read() == nil ? "Demo de Apple. Añade tu clave en Datos." : "Cotización recibida de Twelve Data."
        } catch is CancellationError {
            return
        } catch let error as QuoteError {
            status = error.message
        } catch {
            if !Task.isCancelled { status = QuoteError.unavailable.message }
        }
    }

    // La orden conserva el precio y la hora que se mostraban al abrir el formulario.
    private func openTicket(buy: Bool) {
        guard let quote else { return }
        ticket = TradeTicket(buy: buy, quote: quote.snapshot)
    }

    private func toggleFavorite() {
        if let favorite {
            context.delete(favorite)
        } else {
            context.insert(FavoriteStock(stock: stock, owner: session.owner))
        }
        do { try context.save() }
        catch { context.rollback(); status = "No se pudo guardar el cambio." }
    }
}

struct TradeTicket: Identifiable {
    let id = UUID()
    let buy: Bool
    let quote: QuoteSnapshot
}

// La vista previa aplica las mismas reglas de saldo y cantidad que se usan para guardar la operación.
struct TradeForm: View {
    let stock: Stock
    let ticket: TradeTicket
    @Environment(\.modelContext) private var context
    @Environment(\.dismiss) private var dismiss
    @EnvironmentObject private var session: LocalSession
    @Query private var trades: [LocalTrade]
    @State private var shares = ""
    @State private var note = ""
    @State private var failure = false

    init(stock: Stock, ticket: TradeTicket) {
        self.stock = stock
        self.ticket = ticket
    }

    private var preview: Result<TradePreview, Error> {
        Result {
            guard let count = TradeRules.parseShares(shares) else { throw TradeError.quantity }
            guard let price = ticket.quote.price else { throw TradeError.amount }
            let state = Ledger(trades: trades.filter { $0.owner == session.owner })
            return try TradeRules.preview(cash: state.cash, holding: state.holdings[stock.id] ?? Holding(),
                                          buy: ticket.buy, shares: count, price: price)
        }
    }

    var body: some View {
        NavigationStack {
            Form {
                Text(stock.name)
                if let price = ticket.quote.price {
                    LabeledContent("Precio por acción", value: price.formatted(.currency(code: "USD")))
                }
                Text(ticket.quote.date.formatted(date: .abbreviated, time: .shortened))
                TextField("Número de acciones", text: $shares).keyboardType(.decimalPad)
                    .accessibilityIdentifier("trade-quantity")
                if case let .success(value) = preview {
                    LabeledContent("Importe", value: money(value.amount))
                    LabeledContent("Saldo resultante", value: money(value.balance))
                } else if case let .failure(error) = preview, !shares.isEmpty {
                    Text(validation(error)).foregroundStyle(.red)
                }
                TextField("Nota opcional", text: $note, axis: .vertical)
                if failure { Text("No se pudo guardar el cambio.").foregroundStyle(.red) }
                Button("Confirmar operación", action: save).disabled((try? preview.get()) == nil)
                    .accessibilityIdentifier("trade-confirm")
            }
            .navigationTitle(ticket.buy ? "Comprar" : "Vender")
            .investTrackStyle()
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Cancelar") { dismiss() } } }
        }
    }

    // Cada formulario tiene un UUID para evitar duplicados. Si falla el guardado, se revierte el cambio.
    private func save() {
        guard let amount = TradeRules.parseShares(shares), let value = try? preview.get() else { return }
        if !trades.contains(where: { $0.requestID == ticket.id }) {
            context.insert(LocalTrade(requestID: ticket.id, stock: stock, buy: ticket.buy, shares: amount,
                                      quote: ticket.quote, preview: value,
                                      note: note.trimmingCharacters(in: .whitespacesAndNewlines), owner: session.owner))
        }
        do { try context.save(); dismiss() }
        catch { context.rollback(); failure = true }
    }

    private func validation(_ error: Error) -> LocalizedStringKey {
        switch error as? TradeError {
        case .quantity: return "Escribe una cantidad positiva de hasta seis decimales."
        case .cash: return "El saldo ficticio es insuficiente."
        case .holdings: return "La cantidad supera las acciones disponibles."
        default: return "El importe no se puede registrar."
        }
    }
}

// Reconstruye la cartera de la sesión a partir del historial y valora las posiciones con los precios guardados.
struct PortfolioView: View {
    let openMarket: () -> Void
    @Query(sort: \LocalTrade.created, order: .reverse) private var allTrades: [LocalTrade]
    @Query private var prices: [CachedQuote]
    @EnvironmentObject private var session: LocalSession
    @Environment(\.locale) private var locale
    @State private var editing: LocalTrade?
    @State private var showingDetail = false

    var body: some View {
        let trades = allTrades.filter { $0.owner == session.owner }
        let ledger = Ledger(trades: trades)
        let priceBySymbol = Dictionary(uniqueKeysWithValues: prices.map { ($0.symbol, $0) })
        let values = ledger.holdings.reduce(into: [String: Int64]()) { result, entry in
            if let price = priceBySymbol[entry.key]?.price {
                result[entry.key] = TradeRules.cents(price: price, shares: entry.value.shares)
            }
        }
        let complete = values.count == ledger.holdings.count
        let value = values.values.reduce(Decimal.zero) { $0 + Decimal($1) }
        let costs = ledger.holdings.values.reduce(Decimal.zero) { $0 + Decimal($1.cost) }
        let unavailable = String(localized: "Sin cotización", locale: locale)
        List {
            Section("Resumen") {
                OfflineRow()
                LabeledContent("Saldo ficticio disponible", value: money(ledger.cash))
                LabeledContent("Valor de las posiciones", value: complete ? money(value) : unavailable)
                LabeledContent("Cartera total", value: complete ? money(Decimal(ledger.cash) + value) : unavailable)
                LabeledContent("Resultado realizado", value: money(ledger.realized))
                LabeledContent("Resultado no realizado", value: complete ? money(value - costs) : unavailable)
            }
            Section("Posiciones") {
                if ledger.holdings.isEmpty {
                    Text("Todavía no tienes acciones.")
                    Button("Ir al mercado", action: openMarket)
                }
                ForEach(ledger.holdings.keys.sorted(), id: \.self) { id in
                    if let holding = ledger.holdings[id], let stock = ledger.stocks[id] {
                        NavigationLink {
                            MarketDetail(stock: stock)
                                .onAppear { showingDetail = true }
                                .onDisappear { showingDetail = false }
                        } label: {
                            VStack(alignment: .leading) {
                                Text(stock.name)
                                LabeledContent("Cantidad", value: quantity(holding.shares))
                                LabeledContent("Coste medio", value: holding.averagePrice.formatted(.currency(code: "USD")))
                                LabeledContent("Valor", value: values[id].map { money($0) } ?? unavailable)
                            }
                        }
                    }
                }
            }
            Section("Historial") {
                if trades.isEmpty { Text("Aquí aparecerán tus compras y ventas.") }
                ForEach(trades) { trade in
                    VStack(alignment: .leading) {
                        Text(trade.buy ? "Compra" : "Venta").font(.headline)
                        Text(trade.symbol + " · " + money(trade.amount))
                        LabeledContent("Cantidad", value: quantity(trade.shares))
                        LabeledContent("Precio por acción", value: trade.price + " USD")
                        LabeledContent("Fecha de la operación", value: trade.created.formatted())
                        if !trade.buy { LabeledContent("Resultado realizado", value: money(trade.amount - trade.cost)) }
                        if !trade.note.isEmpty { Text(trade.note) }
                        Button(trade.note.isEmpty ? "Añadir nota" : "Editar nota") { editing = trade }
                    }
                }
            }
        }
        .navigationTitle("Cartera")
        .investTrackStyle()
        .modifier(LiveQuotes(symbols: showingDetail ? [] : ledger.holdings.keys.sorted()))
        .sheet(item: $editing) { trade in NoteForm(trade: trade, text: trade.note) }
    }
}

// Edita la nota de una operación ya existente en el historial.
struct NoteForm: View {
    let trade: LocalTrade
    @State var text: String
    @State private var failure = false
    @Environment(\.modelContext) private var context
    @Environment(\.dismiss) private var dismiss

    init(trade: LocalTrade, text: String) {
        self.trade = trade
        _text = State(initialValue: text)
    }

    var body: some View {
        NavigationStack {
            Form {
                TextField("Nota opcional", text: $text, axis: .vertical)
                if failure { Text("No se pudo guardar el cambio.").foregroundStyle(.red) }
                Button("Guardar") {
                    trade.note = text.trimmingCharacters(in: .whitespacesAndNewlines)
                    do { try context.save(); dismiss() }
                    catch { context.rollback(); failure = true }
                }
            }
            .navigationTitle("Editar nota")
            .investTrackStyle()
        }
    }
}

// Solo muestra favoritos de la cuenta activa. El invitado recibe un aviso para iniciar sesión.
struct FavoritesView: View {
    @Query(sort: \FavoriteStock.symbol) private var allFavorites: [FavoriteStock]
    @Query private var prices: [CachedQuote]
    @EnvironmentObject private var session: LocalSession
    @State private var showingDetail = false
    var body: some View {
        let favorites = allFavorites.filter { $0.owner == session.owner && session.owner != nil }
        let cached = Dictionary(uniqueKeysWithValues: prices.map { ($0.symbol, $0) })
        List {
            OfflineRow()
            if session.owner == nil { Text("Inicia sesión para guardar favoritos.") }
            else if favorites.isEmpty { Text("Todavía no tienes favoritos.") }
            ForEach(favorites) { favorite in
                NavigationLink {
                    MarketDetail(stock: favorite.stock)
                        .onAppear { showingDetail = true }
                        .onDisappear { showingDetail = false }
                } label: {
                    StockRow(stock: favorite.stock, price: cached[favorite.symbol]?.price)
                }
            }
        }
        .navigationTitle("Favoritos")
        .investTrackStyle()
        .modifier(LiveQuotes(symbols: showingDetail ? [] : favorites.map(\.symbol)))
    }
}

private struct StockRow: View {
    let stock: Stock
    let price: Decimal?
    @Environment(\.locale) private var locale

    var body: some View {
        HStack(spacing: 12) {
            if let logo = StockCatalog.logos[stock.id] {
                Image(logo).resizable().scaledToFit().frame(width: 32, height: 32).accessibilityHidden(true)
            } else {
                Image(systemName: "chart.line.uptrend.xyaxis").frame(width: 32).foregroundStyle(.tint)
                    .accessibilityHidden(true)
            }
            VStack(alignment: .leading, spacing: 4) {
                Text(stock.name).font(.headline)
                Text(stock.id).font(.caption).foregroundStyle(.secondary)
            }
            Spacer()
            if let price { Text(price, format: .currency(code: "USD").locale(locale)) }
        }
    }
}

// Gestiona la clave de Twelve Data mediante el llavero y solicita actualizar las cotizaciones.
struct KeyForm: View {
    var showCancel = true
    @Environment(\.dismiss) private var dismiss
    @EnvironmentObject private var market: MarketUpdates
    @State private var key = ""
    @State private var failure = false
    init(showCancel: Bool = true) { self.showCancel = showCancel }
    var body: some View {
        if showCancel {
            NavigationStack {
                form.toolbar { ToolbarItem(placement: .cancellationAction) { Button("Cancelar") { dismiss() } } }
            }
        } else {
            form
        }
    }

    private var form: some View {
        Form {
            Text("La demo muestra Apple. Puedes añadir una clave gratuita para consultar más acciones.")
            if MarketKey.read() != nil { Label("Clave configurada", systemImage: "checkmark.shield") }
            SecureField("Clave API de Twelve Data", text: $key).textInputAutocapitalization(.never).autocorrectionDisabled()
            if failure { Text("No se pudo guardar el cambio.").foregroundStyle(.red) }
            Button("Guardar") {
                let value = key.trimmingCharacters(in: .whitespacesAndNewlines)
                guard value.range(of: #"^[A-Za-z0-9_-]+$"#, options: .regularExpression) != nil,
                      MarketKey.save(value) else { failure = true; return }
                market.keyChanged()
                dismiss()
            }.disabled(key.isEmpty)
            Button("Quitar clave", role: .destructive) {
                guard MarketKey.clear() else { failure = true; return }
                market.keyChanged()
                dismiss()
            }
        }
        .navigationTitle("Datos")
        .investTrackStyle()
    }
}
