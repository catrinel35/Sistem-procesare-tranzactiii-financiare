package org.financiar.check;

import org.financiar.model.enums.RejectionReason;

import java.util.Objects;
import java.util.Optional;

/** Chain of Responsibility: fiecare verificare respinge cererea sau o dă mai departe. */
public abstract class TransactionCheck {
    private TransactionCheck next;

    /** Leagă verificările în ordinea dată și returnează începutul lanțului. */
    public static TransactionCheck chain(TransactionCheck first, TransactionCheck... others) {
        TransactionCheck last = Objects.requireNonNull(first, "first");
        for (TransactionCheck check : others) {
            last.next = Objects.requireNonNull(check, "check");
            last = check;
        }
        return first;
    }

    /** Ordinea din specificație: limită zilnică, fraudă, sold insuficient. */
    public static TransactionCheck standard() {
        return chain(new DailyLimitCheck(), new FraudCheck(), new SufficientFundsCheck());
    }

    public final Optional<RejectionReason> check(CheckContext context) {
        Optional<RejectionReason> rejection = evaluate(context);
        if (rejection.isPresent() || next == null) {
            return rejection;
        }
        return next.check(context);
    }

    /** Motivul respingerii sau gol, dacă regula este respectată. */
    protected abstract Optional<RejectionReason> evaluate(CheckContext context);
}
