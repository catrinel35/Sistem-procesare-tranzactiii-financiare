package org.financiar;

import org.financiar.controller.BankingController;
import org.financiar.observer.ConsoleAuditObserver;
import org.financiar.view.ConsoleView;

public class Main {
    public static void main(String[] args) {
        PatternsTransactionService service = new PatternsTransactionService();
        service.addObserver(new ConsoleAuditObserver(System.out));
        new BankingController(service, new ConsoleView(System.in, System.out)).run();
    }
}
