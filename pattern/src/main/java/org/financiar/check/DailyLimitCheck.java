package org.financiar.check;

import org.financiar.model.enums.RejectionReason;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;

public final class DailyLimitCheck extends TransactionCheck {

    @Override
    protected Optional<RejectionReason> evaluate(CheckContext context) {
        LocalDate today = utcDay(context.now());
        BigDecimal used = context.from().outgoing().stream()
                .filter(record -> record.isCompleted() && utcDay(record.time()).equals(today))
                .map(record -> record.amount().amount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal total = used.add(context.amount().amount());
        return total.compareTo(context.from().type().dailyLimit()) > 0
                ? Optional.of(RejectionReason.DAILY_LIMIT_EXCEEDED)
                : Optional.empty();
    }

    private static LocalDate utcDay(Instant time) {
        return time.atOffset(ZoneOffset.UTC).toLocalDate();
    }
}
