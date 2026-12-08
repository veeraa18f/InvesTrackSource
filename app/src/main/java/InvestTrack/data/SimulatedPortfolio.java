package InvestTrack.data;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Calcula saldo, posiciones y resultados acumulados a partir de las operaciones simuladas. */
public final class SimulatedPortfolio {
    public static final long INITIAL_CASH = 100_000;
    public final long balanceCents;
    public final long realizedCents;
    public final Map<String, Position> positions;
    public final List<SimulatedTrade> trades;

    SimulatedPortfolio(List<SimulatedTrade> trades) {
        this.trades = trades;
        positions = new LinkedHashMap<>();
        long balance = INITIAL_CASH;
        long realized = 0;
        for (SimulatedTrade trade : trades) {
            Position position = position(trade.assetId);
            balance += trade.buy ? -trade.amountCents : trade.amountCents;
            if (trade.buy) {
                positions.put(trade.assetId, new Position(
                        position.quantityMicros + trade.quantityMicros, position.costCents + trade.costCents));
            } else {
                realized += trade.amountCents - trade.costCents;
                long remaining = position.quantityMicros - trade.quantityMicros;
                if (remaining == 0) {
                    positions.remove(trade.assetId);
                } else {
                    positions.put(trade.assetId, new Position(remaining, position.costCents - trade.costCents));
                }
            }
        }
        balanceCents = balance;
        realizedCents = realized;
    }

    // Consulta de posiciones. Localiza las acciones del usuario por su identificador de catálogo.
    public Position position(String assetId) {
        Position position = positions.get(assetId);
        return position == null ? new Position(0, 0) : position;
    }

    // Precisión de importes. Convierte millonésimas de acción y calcula los totales en céntimos.
    public static BigDecimal quantity(long micros) {
        return BigDecimal.valueOf(micros, 6);
    }

    public static long amountCents(BigDecimal price, long micros) {
        return price.multiply(quantity(micros)).movePointRight(2)
                .setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    public static final class Position {
        public final long quantityMicros;
        public final long costCents;

        Position(long quantityMicros, long costCents) {
            this.quantityMicros = quantityMicros;
            this.costCents = costCents;
        }

        public BigDecimal averagePrice() {
            return BigDecimal.valueOf(costCents, 2).divide(quantity(quantityMicros), 4, RoundingMode.HALF_UP);
        }

        long costOfSale(long micros) {
            return BigDecimal.valueOf(costCents).multiply(BigDecimal.valueOf(micros))
                    .divide(BigDecimal.valueOf(quantityMicros), 0, RoundingMode.HALF_UP).longValueExact();
        }
    }
}
