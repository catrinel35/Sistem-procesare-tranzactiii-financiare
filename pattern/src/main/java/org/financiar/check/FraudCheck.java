package org.financiar.check;

import org.financiar.model.enums.RejectionReason;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

public final class FraudCheck extends TransactionCheck {
    private static final Duration WINDOW = Duration.ofHours(1);
    private static final int MAX_RECENT = 5;

    @Override
    protected Optional<RejectionReason> evaluate(CheckContext context) {
        Instant cutoff = context.now().minus(WINDOW);
        long recent = context.from().outgoing().stream()
                .filter(record -> record.isCompleted() && record.time().isAfter(cutoff))
                .count();
        return recent >= MAX_RECENT ? Optional.of(RejectionReason.FRAUD_SUSPECTED) : Optional.empty();
    }
}
