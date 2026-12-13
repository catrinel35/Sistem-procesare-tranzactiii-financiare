package org.financiar.check;

import org.financiar.model.enums.RejectionReason;

import java.util.Optional;

public final class SufficientFundsCheck extends TransactionCheck {

    @Override
    protected Optional<RejectionReason> evaluate(CheckContext context) {
        return context.from().canCover(context.amount().plus(context.fee()))
                ? Optional.empty()
                : Optional.of(RejectionReason.INSUFFICIENT_FUNDS);
    }
}
