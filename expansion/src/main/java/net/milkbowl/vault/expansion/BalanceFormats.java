package net.milkbowl.vault.expansion;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.NumberFormat;
import net.milkbowl.vault.economy.Economy;

/** Preserve the server's formatting locale. No per-player balance or precision cache. */
final class BalanceFormats {
    private static final int DEFAULT = -2, COMPACT = -3, GROUPED = -4, FIXED = -5;
    static final int UNKNOWN = -1;
    // DecimalFormat cannot display more fractional digits of a double.
    private static final int MAX_DIGITS = 340;
    private static final String DECIMAL = "eco_balance_";
    private final String[] labels;
    private final ThreadLocal<NumberFormat> decimals = ThreadLocal.withInitial(() -> {
        NumberFormat format = NumberFormat.getIntegerInstance();
        format.setGroupingUsed(false);
        return format;
    });
    private final ThreadLocal<DecimalFormat> grouped = ThreadLocal.withInitial(() -> new DecimalFormat("#,###"));
    private final ThreadLocal<DecimalFormat> fixed = ThreadLocal.withInitial(() -> new DecimalFormat("#"));

    BalanceFormats(String[] labels) { this.labels = labels; }

    static int parse(String params) {
        switch (params) {
            case "eco_balance": return DEFAULT;
            case "eco_balance_formatted": return COMPACT;
            case "eco_balance_commas": return GROUPED;
            case "eco_balance_fixed": return FIXED;
            default:
                if (!params.startsWith(DECIMAL) || !params.endsWith("dp")) return UNKNOWN;
                return unsigned(params.substring(DECIMAL.length(), params.length() - 2), MAX_DIGITS);
        }
    }

    static int unsigned(String text, int limit) {
        if (text.isEmpty()) return UNKNOWN;
        int number = 0;
        for (int i = 0; i < text.length(); i++) {
            int d = text.charAt(i) - '0';
            if (d < 0 || d > 9 || number > (limit - d) / 10) return UNKNOWN;
            number = number * 10 + d;
        }
        return number;
    }

    String render(int style, double value, Economy economy) {
        if (!Double.isFinite(value)) return "";
        switch (style) {
            case FIXED: return fixed.get().format(value);
            case GROUPED: return grouped.get().format(value);
            case COMPACT: return compact(value);
            case DEFAULT: style = Math.min(MAX_DIGITS, Math.max(2, economy.fractionalDigits())); break;
            default: break;
        }
        NumberFormat format = decimals.get();
        format.setMaximumFractionDigits(style);
        return format.format(value);
    }

    private String compact(double value) {
        // Keep the original truncation rule, including the first decimal below ten units.
        if (Math.abs(value) < 1000) return Long.toString((long) value);
        BigDecimal amount = BigDecimal.valueOf(value);
        int units = Math.min(labels.length, (amount.precision() - amount.scale() - 1) / 3);
        BigDecimal scaled = amount.movePointLeft(units * 3);
        int decimals = scaled.abs().compareTo(BigDecimal.TEN) < 0 ? 1 : 0;
        return scaled.setScale(decimals, RoundingMode.DOWN).stripTrailingZeros().toPlainString() + labels[units - 1];
    }
}
