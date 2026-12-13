package org.financiar.handler;

import org.financiar.model.Account;
import org.financiar.model.Money;
import org.financiar.model.TransactionRecord;
import org.financiar.model.TransactionRequest;
import org.financiar.model.enums.RejectionReason;
import org.financiar.model.enums.TransactionType;

import java.math.BigDecimal;
import java.util.Optional;

public final class WithdrawalHandler implements TransactionHandler {
    private static final BigDecimal FREE_FROM = new BigDecimal("100.00");
    private static final BigDecimal SMALL_WITHDRAWAL_FEE = new BigDecimal("2.00");

    @Override
    public TransactionType type() {
        return TransactionType.WITHDRAWAL;
    }

    @Override
    public boolean usesSource() {
        return true;
    }

    @Override
    public boolean usesDestination() {
        return false;
    }

    @Override
    public Optional<RejectionReason> validate(TransactionRequest request, Account from, Account to) {
        if (from == null) {
            return Optional.of(RejectionReason.ACCOUNT_NOT_FOUND);
        }
        if (!from.currency().name().equals(request.currency())) {
            return Optional.of(RejectionReason.CURRENCY_MISMATCH);
        }
        return Optional.empty();
    }

    @Override
    public Money fee(Account from, Money amount) {
        return amount.amount().compareTo(FREE_FROM) < 0
                ? new Money(SMALL_WITHDRAWAL_FEE, amount.currency())
                : Money.zero(amount.currency());
    }

    @Override
    public Money execute(Account from, Account to, Money amount, Money fee) {
        from.debit(amount.plus(fee));
        return amount;
    }

    @Override
    public boolean undo(TransactionRecord record, Account from, Account to) {
        from.credit(record.amount().plus(record.fee()));
        return true;
    }
}
