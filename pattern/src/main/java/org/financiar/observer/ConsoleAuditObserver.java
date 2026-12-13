package org.financiar.observer;

import java.io.PrintStream;
import java.util.Objects;

/** Observer care scrie câte o linie de audit pentru fiecare eveniment. */
public final class ConsoleAuditObserver implements TransactionObserver {
    private final PrintStream out;

    public ConsoleAuditObserver(PrintStream out) {
        this.out = Objects.requireNonNull(out, "out");
    }

    @Override
    public void onTransaction(TransactionEvent event) {
        out.printf("[AUDIT] %s %s request=%s from=%s to=%s detail=%s%n",
                event.timestamp(), event.status(), event.requestId(),
                orDash(event.fromId()), orDash(event.toId()), orDash(event.detail()));
    }

    private static String orDash(String value) {
        return value == null ? "-" : value;
    }
}
