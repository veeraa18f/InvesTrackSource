import Foundation

// Agrupa la cantidad y el coste acumulado de una posición.
struct Holding {
    var shares: Int64 = 0
    var cost: Int64 = 0

    var averagePrice: Decimal {
        shares == 0 ? 0 : Decimal(cost) * 10_000 / Decimal(shares)
    }
}

enum TradeError: Error, Equatable {
    case quantity
    case cash
    case holdings
    case amount
}

// Contiene el importe, el coste imputado y el saldo resultante de la operación.
struct TradePreview {
    let amount: Int64
    let cost: Int64
    let balance: Int64
}

enum TradeRules {
    static let initialCash: Int64 = 100_000
    static let sharesPerUnit: Int64 = 1_000_000

    // Representa las acciones en millonésimas y el dinero en céntimos.
    static func parseShares(_ text: String) -> Int64? {
        let value = text.trimmingCharacters(in: .whitespacesAndNewlines)
            .replacingOccurrences(of: ",", with: ".")
        guard value.range(of: #"^(?:[0-9]+(?:\.[0-9]{0,6})?|\.[0-9]{1,6})$"#,
                          options: .regularExpression) != nil,
              let amount = Decimal(string: value, locale: Locale(identifier: "en_US_POSIX")),
              amount > 0 else { return nil }
        return wholeNumber(amount * Decimal(sharesPerUnit))
    }

    // Rechaza operaciones inválidas y reparte proporcionalmente el coste al vender parte de una posición.
    static func preview(cash: Int64, holding: Holding, buy: Bool, shares: Int64,
                        price: Decimal) throws -> TradePreview {
        guard shares > 0 else { throw TradeError.quantity }
        guard buy || holding.shares >= shares else { throw TradeError.holdings }
        guard let amount = cents(price: price, shares: shares), amount > 0 else { throw TradeError.amount }
        if buy {
            guard amount <= cash else { throw TradeError.cash }
            guard !holding.shares.addingReportingOverflow(shares).overflow,
                  !holding.cost.addingReportingOverflow(amount).overflow else { throw TradeError.amount }
            return TradePreview(amount: amount, cost: amount, balance: cash - amount)
        }
        let balance = cash.addingReportingOverflow(amount)
        guard !balance.overflow else { throw TradeError.amount }
        let cost = wholeNumber(Decimal(holding.cost) * Decimal(shares) / Decimal(holding.shares)) ?? 0
        return TradePreview(amount: amount, cost: cost, balance: balance.partialValue)
    }

    static func cents(price: Decimal, shares: Int64) -> Int64? {
        guard price > 0, shares > 0 else { return nil }
        return wholeNumber(price * Decimal(shares) * 100 / Decimal(sharesPerUnit))
    }

    // Redondea decimales a la unidad de almacenamiento y comprueba el rango de Int64.
    private static func wholeNumber(_ value: Decimal) -> Int64? {
        guard !value.isNaN, value >= 0, value <= Decimal(Int64.max) else { return nil }
        var source = value
        var rounded = Decimal()
        NSDecimalRound(&rounded, &source, 0, .plain)
        return NSDecimalNumber(decimal: rounded).int64Value
    }
}
