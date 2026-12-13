package org.financiar.handler;

import org.financiar.model.Account;
import org.financiar.model.Money;
import org.financiar.model.TransactionRecord;
import org.financiar.model.TransactionRequest;
import org.financiar.model.enums.RejectionReason;
import org.financiar.model.enums.TransactionType;

import java.util.Optional;

public final class DepositHandler implements TransactionHandler {

    @Override
    public TransactionType type() {
        return TransactionType.DEPOSIT;
    }

    @Override
    public boolean usesSource() {
        return false;
    }

    @Override
    public boolean usesDestination() {
        return true;
    }

    @Override
    public Optional<RejectionReason> validate(TransactionRequest request, Account from, Account to) {
        if (to == null) {
            return Optional.of(RejectionReason.ACCOUNT_NOT_FOUND);
        }
        if (!to.currency().name().equals(request.currency())) {
            return Optional.of(RejectionReason.CURRENCY_MISMATCH);
        }
        return Optional.empty();
    }

    @Override
    public Money fee(Account from, Money amount) {
        return Money.zero(amount.currency());
    }

    @Override
    public Money execute(Account from, Account to, Money amount, Money fee) {
        to.credit(amount);
        return amount;
    }

    @Override
    public boolean undo(TransactionRecord record, Account from, Account to) {
        if (!to.canCover(record.received())) {
            return false;
        }
        to.debit(record.received());
        return true;
    }
}
