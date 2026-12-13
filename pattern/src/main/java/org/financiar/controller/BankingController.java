package org.financiar.controller;

import org.financiar.PatternsTransactionService;
import org.financiar.model.HistoryEntry;
import org.financiar.model.OpenAccountRequest;
import org.financiar.model.TransactionRequest;
import org.financiar.model.enums.TransactionType;
import org.financiar.view.ConsoleView;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Controller: transformă opțiunile utilizatorului în apeluri către serviciu și trimite rezultatul la view. */
public final class BankingController {
    private final PatternsTransactionService service;
    private final ConsoleView view;

    public BankingController(PatternsTransactionService service, ConsoleView view) {
        this.service = Objects.requireNonNull(service, "service");
        this.view = Objects.requireNonNull(view, "view");
    }

    public void run() {
        boolean running = true;
        while (running) {
            view.showMenu();
            switch (view.readLine("Choose an option: ")) {
                case "1" -> createAccount();
                case "2" -> process(TransactionType.DEPOSIT);
                case "3" -> process(TransactionType.WITHDRAWAL);
                case "4" -> process(TransactionType.TRANSFER);
                case "5" -> process(TransactionType.EXCHANGE);
                case "6" -> inquire();
                case "7" -> showHistory();
                case "8" -> cancel();
                case "0" -> running = false;
                default -> view.show("Unknown menu option.");
            }
        }
        view.show("Goodbye.");
    }

    private void createAccount() {
        String id = view.readLine("Account ID: ");
        String owner = view.readLine("Owner: ");
        String type = view.readLine("Account type (CURRENT, SAVINGS, BUSINESS): ");
        String currency = view.readLine("Currency (RON, EUR, USD): ");
        BigDecimal balance = view.readAmount("Opening balance: ");

        try {
            view.show("Created: " + service.openAccount(
                    new OpenAccountRequest(id, type, currency, balance, owner)));
        } catch (IllegalArgumentException ex) {
            view.show("Could not create account: " + ex.getMessage());
        }
    }

    private void process(TransactionType type) {
        String from = type == TransactionType.DEPOSIT ? null : view.readLine("Source account ID: ");
        String to = type == TransactionType.WITHDRAWAL ? null : view.readLine("Destination account ID: ");
        String currency = view.readLine("Currency (RON, EUR, USD): ");
        BigDecimal amount = view.readAmount("Amount: ");

        view.show(service.process(new TransactionRequest(
                UUID.randomUUID().toString(), type.name(), from, to, amount, currency)));
    }

    private void inquire() {
        String id = view.readLine("Account ID: ");
        service.getAccount(id).ifPresentOrElse(view::show, () -> view.show("Account not found."));
    }

    private void showHistory() {
        String id = view.readLine("Account ID: ");
        List<HistoryEntry> history = service.getHistory(id);
        if (history.isEmpty()) {
            view.show("No transaction history.");
            return;
        }
        history.forEach(view::show);
    }

    private void cancel() {
        String requestId = view.readLine("Transaction request ID: ");
        String reason = view.readLine("Cancellation reason: ");
        try {
            view.show(service.cancel(requestId, reason));
        } catch (IllegalArgumentException ex) {
            view.show("Could not cancel transaction: " + ex.getMessage());
        }
    }
}
