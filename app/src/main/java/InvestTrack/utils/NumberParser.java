package InvestTrack.utils;

/** Convierte las cantidades introducidas con separadores decimales locales al formato numérico de la app. */
public final class NumberParser {

    private NumberParser() {
    }

    public static double parsePositiveDouble(String rawValue) {
        if (rawValue == null) {
            return -1;
        }
        try {
            return Double.parseDouble(rawValue.trim().replace(',', '.'));
        } catch (NumberFormatException exception) {
            return -1;
        }
    }
}
