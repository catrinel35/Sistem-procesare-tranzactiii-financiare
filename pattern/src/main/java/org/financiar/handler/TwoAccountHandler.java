package org.financiar.handler;

import org.financiar.model.Account;
import org.financiar.model.Money;
import org.financiar.model.TransactionRecord;
import org.financiar.model.TransactionRequest;
import org.financiar.model.enums.RejectionReason;

import java.math.BigDecimal;
import java.util.Optional;

/** Partea comună pentru TRANSFER și EXCHANGE, care mută bani între două conturi. */
abstract class TwoAccountHandler implements TransactionHandler {
    private static final BigDecimal MINIMUM_FEE = new BigDecimal("1.00");

    protected abstract Optional<RejectionReason> validateCurrencies(String currency, Account from, Account to);

    protected abstract Money amountReceived(Money amount, Account to);

    @Override
    public final boolean usesSource() {
        return true;
    }

    @Override
    public final boolean usesDestination() {
        return true;
    }

    @Override
    public final Optional<RejectionReason> validate(TransactionRequest request, Account from, Account to) {
        if (request.from() != null && request.from().equals(request.to())) {
            return Optional.of(RejectionReason.SAME_ACCOUNT);
        }
        if (from == null || to == null) {
            return Optional.of(RejectionReason.ACCOUNT_NOT_FOUND);
        }
        return validateCurrencies(request.currency(), from, to);
    }

    @Override
    public final Money execute(Account from, Account to, Money amount, Money fee) {
        Money received = amountReceived(amount, to);
        from.debit(amount.plus(fee));
        to.credit(received);
        return received;
    }

    @Override
    public final boolean undo(TransactionRecord record, Account from, Account to) {
        if (!to.canCover(record.received())) {
            return false;
        }
        to.debit(record.received());
        from.credit(record.amount().plus(record.fee()));
        return true;
    }

    protected static Money percentWithMinimum(Money amount, BigDecimal rate) {
        return new Money(amount.amount().multiply(rate).max(MINIMUM_FEE), amount.currency());
    }
}
