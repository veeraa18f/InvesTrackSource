import MapKit
import SwiftData
import XCTest
@testable import InvestTrack

final class InvestTrackTests: XCTestCase {
    func testPurchaseCannotExceedFictitiousCash() {
        XCTAssertThrowsError(try TradeRules.preview(cash: 100_000, holding: Holding(), buy: true,
                                                   shares: 11_000_000, price: 100)) { error in
            XCTAssertEqual(error as? TradeError, .cash)
        }
    }

    func testSaleCannotExceedOwnedShares() {
        XCTAssertThrowsError(try TradeRules.preview(cash: 100_000,
                                                   holding: Holding(shares: 500_000, cost: 5_000), buy: false,
                                                   shares: 600_000, price: 110)) { error in
            XCTAssertEqual(error as? TradeError, .holdings)
        }
    }

    func testFractionalTradeDisplaysRoundedAmountAndRemainingBalance() throws {
        let shares = try XCTUnwrap(TradeRules.parseShares("0,25"))
        let result = try TradeRules.preview(cash: 100_000, holding: Holding(), buy: true, shares: shares,
                                            price: Decimal(string: "346.32")!)
        XCTAssertEqual(result.amount, 8_658)
        XCTAssertEqual(result.balance, 91_342)
    }

    @MainActor
    func testPracticeUsesLocalPricesAndPreservesTheNewStage() throws {
        let config = ModelConfiguration(isStoredInMemoryOnly: true)
        let container = try ModelContainer(for: CachedQuote.self, configurations: config)
        let context = ModelContext(container)
        let market = MarketUpdates()

        try market.preparePractice(context: context)
        let initial = try XCTUnwrap(context.fetch(FetchDescriptor<CachedQuote>()).first)
        XCTAssertEqual(initial.symbol, "PEM-LAB")
        XCTAssertEqual(initial.price, Decimal(200))
        XCTAssertTrue(PracticeMarket.canAdvance(initial))

        let buy = try TradeRules.preview(cash: TradeRules.initialCash, holding: Holding(),
                                        buy: true, shares: 250_000, price: try XCTUnwrap(initial.price))
        XCTAssertEqual(buy.balance, 95_000)

        try market.preparePractice(context: context, nextStage: true)
        try market.preparePractice(context: context)
        let stored = try XCTUnwrap(ModelContext(container).fetch(FetchDescriptor<CachedQuote>()).first)
        let newPrice = try XCTUnwrap(stored.price)
        XCTAssertEqual(newPrice, Decimal(220))
        XCTAssertFalse(PracticeMarket.canAdvance(stored))

        let holding = Holding(shares: 250_000, cost: buy.cost)
        let sell = try TradeRules.preview(cash: buy.balance, holding: holding,
                                         buy: false, shares: 100_000, price: newPrice)
        XCTAssertEqual(sell.balance, 97_200)
        XCTAssertEqual(sell.amount - sell.cost, 200)
        XCTAssertEqual(try XCTUnwrap(TradeRules.cents(price: newPrice, shares: 150_000))
                         - (holding.cost - sell.cost), 300)
    }

    func testSaleThatRoundsToZeroIsRejected() {
        XCTAssertThrowsError(try TradeRules.preview(cash: 95_000,
                                                   holding: Holding(shares: 250_000, cost: 5_000), buy: false,
                                                   shares: 1, price: 220)) { error in
            XCTAssertEqual(error as? TradeError, .amount)
        }
    }

    func testCatalogPrioritizesExactSymbol() {
        let results = StockCatalog.filter([Stock(id: "SOFIX", name: "Example"),
                                           Stock(id: "SOFI", name: "SoFi")], by: "sofi")
        XCTAssertEqual(results.first?.id, "SOFI")
    }

    func testCatalogFindsTickersWithAdjacentLettersSwapped() {
        let results = StockCatalog.filter(StockCatalog.starters, by: "ASST")
        XCTAssertEqual(results.first?.id, "ASTS")
    }

    func testQuoteRejectsUnexpectedTickerOrCurrency() throws {
        let data = Data(#"{"symbol":"AAPL","currency":"USD","close":"349.45999","timestamp":1796677140}"#.utf8)
        let quote = try QuoteService.decode(data, symbol: "AAPL")
        XCTAssertEqual(quote.price, Decimal(string: "349.45999"))
        XCTAssertThrowsError(try QuoteService.decode(data, symbol: "NVDA"))
        let euros = Data(#"{"symbol":"AAPL","currency":"EUR","close":"349.45999","timestamp":1796677140}"#.utf8)
        XCTAssertThrowsError(try QuoteService.decode(euros, symbol: "AAPL"))
    }

    func testOverpassParsesATMAndExchangeAndRecognizesBitcoinATM() throws {
        let data = Data("""
        {"elements":[
          {"type":"node","id":11,"lat":28.12,"lon":-15.44,"tags":{"amenity":"atm","operator":"Cajero"}},
          {"type":"way","id":12,"center":{"lat":28.13,"lon":-15.45},"tags":{"amenity":"bureau_de_change"}},
          {"type":"node","id":13,"lat":28.14,"lon":-15.43,"tags":{"amenity":"atm","currency:BTC":"yes"}},
          {"type":"node","id":14,"lat":102,"lon":0,"tags":{"amenity":"atm"}}
        ]}
        """.utf8)
        let results = try NearbyPlaces.parse(data)
        XCTAssertEqual(results.map(\.kind), [.atm, .exchange, .crypto])
        XCTAssertEqual(results.first?.name, "Cajero")
        XCTAssertEqual(results.filter { PlaceFilter.crypto.matches($0.kind) }.map(\.id), ["node/13"])
    }

    func testMapBoundsSplitAtDateLineAndRejectDistantZoom() throws {
        let center = CLLocationCoordinate2D(latitude: 28, longitude: 179.99)
        let close = MKCoordinateRegion(center: center, span: MKCoordinateSpan(latitudeDelta: 0.1, longitudeDelta: 0.1))
        let far = MKCoordinateRegion(center: center, span: MKCoordinateSpan(latitudeDelta: 4, longitudeDelta: 4))
        XCTAssertEqual(try XCTUnwrap(MapBounds(region: close)).boxes.count, 2)
        XCTAssertNil(MapBounds(region: far))
    }
}
