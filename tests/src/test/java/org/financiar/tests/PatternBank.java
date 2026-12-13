package org.financiar.tests;

import org.financiar.PatternsTransactionService;
import org.financiar.model.AccountView;
import org.financiar.model.OpenAccountRequest;
import org.financiar.model.Receipt;
import org.financiar.model.TransactionRequest;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.Optional;

final class PatternBank implements Bank {
    private final PatternsTransactionService service;

    PatternBank(Clock clock) {
        service = new PatternsTransactionService(clock);
    }

    @Override
    public AccountInfo open(String id, String type, String currency, String balance) {
        return info(service.openAccount(
                new OpenAccountRequest(id, type, currency, new BigDecimal(balance), "owner")));
    }

    @Override
    public Result process(String requestId, String type, String from, String to, String amount, String currency) {
        return result(service.process(new TransactionRequest(requestId, type, from, to,
                amount == null ? null : new BigDecimal(amount), currency)));
    }

    @Override
    public Result cancel(String requestId, String reason) {
        return result(service.cancel(requestId, reason));
    }

    @Override
    public Optional<AccountInfo> account(String id) {
        return service.getAccount(id).map(PatternBank::info);
    }

    @Override
    public List<Entry> history(String accountId) {
        return service.getHistory(accountId).stream()
                .map(e -> new Entry(e.timestamp(), e.requestId(), e.accountId(), e.event(), e.detail()))
                .toList();
    }

    private static AccountInfo info(AccountView view) {
        return new AccountInfo(view.accountId(), view.type(), view.currency(), view.balance());
    }

    private static Result result(Receipt receipt) {
        return new Result(receipt.requestId(), receipt.status(), receipt.amount(), receipt.fee(),
                receipt.reason(), receipt.timestamp());
    }
}
