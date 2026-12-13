package org.financiar;

import org.financiar.model.HistoryEntry;
import org.financiar.observer.TransactionEvent;
import org.financiar.observer.TransactionObserver;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Observer care păstrează istoricul fiecărui cont. */
public class HistoryLog implements TransactionObserver {
    private final Map<String, List<HistoryEntry>> byAccount = new HashMap<>();

    @Override
    public void onTransaction(TransactionEvent event) {
        if (event.fromId() != null) {
            record(event.fromId(), event);
        }
        if (event.toId() != null && !event.toId().equals(event.fromId())) {
            record(event.toId(), event);
        }
    }

    private void record(String accountId, TransactionEvent event) {
        byAccount.computeIfAbsent(accountId, id -> new ArrayList<>()).add(new HistoryEntry(
                event.timestamp(), event.requestId(), accountId, event.status().name(), event.detail()));
    }

    public List<HistoryEntry> forAccount(String accountId) {
        return new ArrayList<>(byAccount.getOrDefault(accountId, List.of()));
    }
}
