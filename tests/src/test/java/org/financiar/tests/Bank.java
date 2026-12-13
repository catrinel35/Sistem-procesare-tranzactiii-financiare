package org.financiar.tests;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Common view of both projects, so that the same tests can run against each of them. */
interface Bank {

    AccountInfo open(String id, String type, String currency, String balance);

    Result process(String requestId, String type, String from, String to, String amount, String currency);

    Result cancel(String requestId, String reason);

    Optional<AccountInfo> account(String id);

    List<Entry> history(String accountId);

    record AccountInfo(String id, String type, String currency, BigDecimal balance) {
    }

    record Result(String requestId, String status, BigDecimal amount, BigDecimal fee, String reason, Instant time) {
    }

    record Entry(Instant time, String requestId, String accountId, String event, String detail) {
    }
}
