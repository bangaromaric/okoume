package ga.banga.okoume.core.cost;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

/**
 * A monetary amount in a given currency.
 *
 * @param amount   the value, scaled to the currency's precision
 * @param currency the currency
 */
public record Money(BigDecimal amount, Currency currency) {

    public static Money fromUsd(double usd, Currency currency) {
        BigDecimal converted = BigDecimal.valueOf(usd * currency.perUsd())
                .setScale(currency.scale(), RoundingMode.HALF_UP);
        return new Money(converted, currency);
    }

    /** e.g. {@code "$5.38"} or {@code "3 228 FCFA"}. */
    public String format() {
        return switch (currency) {
            case USD -> currency.symbol() + amount.toPlainString();
            case XAF -> String.format(Locale.FRANCE, "%,.0f", amount) + " " + currency.symbol();
        };
    }

    @Override
    public String toString() {
        return format();
    }
}
