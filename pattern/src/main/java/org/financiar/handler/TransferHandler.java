package org.financiar.handler;

import org.financiar.model.Account;
import org.financiar.model.Money;
import org.financiar.model.enums.RejectionReason;
import org.financiar.model.enums.TransactionType;

import java.math.BigDecimal;
import java.util.Optional;

public final class TransferHandler extends TwoAccountHandler {
    private static final BigDecimal CURRENT_RATE = new BigDecimal("0.005");
    private static final BigDecimal BUSINESS_RATE = new BigDecimal("0.002");

    @Override
    public TransactionType type() {
        return TransactionType.TRANSFER;
    }

    @Override
    protected Optional<RejectionReason> validateCurrencies(String currency, Account from, Account to) {
        boolean matches = from.currency().name().equals(currency) && to.currency().name().equals(currency);
        return matches ? Optional.empty() : Optional.of(RejectionReason.CURRENCY_MISMATCH);
    }

    @Override
    public Money fee(Account from, Money amount) {
        return switch (from.type()) {
            case CURRENT -> percentWithMinimum(amount, CURRENT_RATE);
            case BUSINESS -> percentWithMinimum(amount, BUSINESS_RATE);
            case SAVINGS -> Money.zero(amount.currency());
        };
    }

    @Override
    protected Money amountReceived(Money amount, Account to) {
        return amount;
    }
}
