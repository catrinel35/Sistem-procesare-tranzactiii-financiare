package org.financiar.rates;

import org.financiar.model.Money;
import org.financiar.model.enums.Currency;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Interfața de care are nevoie aplicația (Target în Adapter). */
public interface ExchangeRateProvider {

    /** Câți RON valorează o unitate din moneda dată. */
    BigDecimal rateToRon(Currency currency);

    /** Conversie prin RON, rotunjită la 2 zecimale (HALF_UP). */
    default Money convert(Money amount, Currency target) {
        if (amount.currency() == target) {
            return amount;
        }
        BigDecimal converted = amount.amount().multiply(rateToRon(amount.currency()))
                .divide(rateToRon(target), 2, RoundingMode.HALF_UP);
        return new Money(converted, target);
    }
}
