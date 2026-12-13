package org.financiar.handler;

import org.financiar.model.Account;
import org.financiar.model.Money;
import org.financiar.model.enums.RejectionReason;
import org.financiar.model.enums.TransactionType;
import org.financiar.rates.ExchangeRateProvider;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.Optional;

public final class ExchangeHandler extends TwoAccountHandler {
    private static final BigDecimal FEE_RATE = new BigDecimal("0.01");

    private final ExchangeRateProvider rates;

    public ExchangeHandler(ExchangeRateProvider rates) {
        this.rates = Objects.requireNonNull(rates, "rates");
    }

    @Override
    public TransactionType type() {
        return TransactionType.EXCHANGE;
    }

    @Override
    protected Optional<RejectionReason> validateCurrencies(String currency, Account from, Account to) {
        if (!from.currency().name().equals(currency)) {
            return Optional.of(RejectionReason.CURRENCY_MISMATCH);
        }
        if (from.currency() == to.currency()) {
            return Optional.of(RejectionReason.SAME_CURRENCY);
        }
        return Optional.empty();
    }

    @Override
    public Money fee(Account from, Money amount) {
        return percentWithMinimum(amount, FEE_RATE);
    }

    @Override
    protected Money amountReceived(Money amount, Account to) {
        return rates.convert(amount, to.currency());
    }
}
