package org.financiar.observer;

import org.financiar.model.enums.Status;

import java.time.Instant;

/** Conturile neimplicate sau inexistente sunt null. */
public record TransactionEvent(
        Instant timestamp,
        String requestId,
        String fromId,
        String toId,
        Status status,
        String detail) {
}
