package org.financiar;

import org.financiar.check.CheckContext;
import org.financiar.check.TransactionCheck;
import org.financiar.handler.TransactionHandler;
import org.financiar.handler.TransactionHandlerFactory;
import org.financiar.model.*;
import org.financiar.model.enums.AccountType;
import org.financiar.model.enums.RejectionReason;
import org.financiar.model.enums.Status;
import org.financiar.model.enums.TransactionType;
import org.financiar.model.enums.Currency;
import org.financiar.observer.TransactionEvent;
import org.financiar.observer.TransactionObserver;
import org.financiar.rates.ExchangeRateProvider;
import org.financiar.rates.FixedRateFeed;
import org.financiar.rates.FixedRateFeedAdapter;
import org.financiar.repository.AccountRepository;
import org.financiar.repository.InMemoryAccountRepository;
import org.financiar.model.HistoryEntry;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

public class PatternsTransactionService {

    private static final System.Logger LOG = System.getLogger(PatternsTransactionService.class.getName());
    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private static final Duration CANCEL_WINDOW = Duration.ofHours(24);

    private final Clock clock;
    private final AccountRepository accounts;
    private final TransactionHandlerFactory handlers;
    private final TransactionCheck outgoingChecks;
    private final HistoryLog history = new HistoryLog();
    private final List<TransactionObserver> observers = new ArrayList<>();
    private final Map<String, Receipt> receipts = new HashMap<>();
    private final Map<String, TransactionRecord> transactions = new HashMap<>();

    public PatternsTransactionService() {
        this(Clock.systemUTC());
    }

    public PatternsTransactionService(Clock clock) {
        this(clock, new InMemoryAccountRepository());
    }

    public PatternsTransactionService(Clock clock, AccountRepository accounts) {
        this(clock, accounts, new FixedRateFeedAdapter(new FixedRateFeed()));
    }

    public PatternsTransactionService(Clock clock, AccountRepository accounts, ExchangeRateProvider rates) {
        this(clock, accounts, rates, TransactionCheck.standard());
    }

    public PatternsTransactionService(Clock clock, AccountRepository accounts, ExchangeRateProvider rates,
                                      TransactionCheck outgoingChecks) {
        this.clock = Objects.requireNonNull(clock, "clock");
        this.accounts = Objects.requireNonNull(accounts, "accounts");
        this.handlers = new TransactionHandlerFactory(rates);
        this.outgoingChecks = Objects.requireNonNull(outgoingChecks, "outgoingChecks");
        addObserver(history);
    }

    public final synchronized void addObserver(TransactionObserver observer) {
        observers.add(Objects.requireNonNull(observer, "observer"));
    }

    public synchronized AccountView openAccount(OpenAccountRequest request) {
        Objects.requireNonNull(request, "request");
        String accountId = requireText(request.accountId(), "account ID");
        String currencyCode = upper(requireText(request.currency(), "currency"));
        Currency currency = Currency.parse(currencyCode)
                .orElseThrow(() -> new IllegalArgumentException("Unknown currency: " + request.currency()));
        String typeCode = upper(requireText(request.type(), "account type"));
        AccountType type = AccountType.parse(typeCode)
                .orElseThrow(() -> new IllegalArgumentException("Unknown account type: " + request.type()));
        Money openingBalance = new Money(request.initialBalance(), currency);
        if (openingBalance.isLessThan(Money.zero(currency))) {
            throw new IllegalArgumentException("Opening balance cannot be negative.");
        }
        if (accounts.exists(accountId)) {
            throw new IllegalArgumentException("Account ID already exists: " + accountId);
        }
        Account account = new Account(accountId, type, currency, openingBalance);
        accounts.add(account);
        return view(account);
    }

    public synchronized Optional<AccountView> getAccount(String accountId) {
        return Optional.ofNullable(find(trimToNull(accountId))).map(PatternsTransactionService::view);
    }

    public synchronized List<HistoryEntry> getHistory(String accountId) {
        return history.forAccount(trimToNull(accountId));
    }

    // ------------------------------------------------------------------ procesare

    public synchronized Receipt process(TransactionRequest input) {
        Objects.requireNonNull(input, "request");
        TransactionRequest request = normalize(input);
        Receipt previous = receipts.get(request.requestId());
        if (previous != null) {
            return previous;
        }
        Account from = find(request.from());
        Account to = find(request.to());
        Instant now = clock.instant();

        Optional<TransactionType> parsed = TransactionType.parse(request.type());
        if (parsed.isEmpty()) {
            return reject(request, RejectionReason.UNKNOWN_TYPE, from, to, now);
        }
        TransactionType type = parsed.get();
        TransactionHandler handler = handlers.create(type);
        // Doar conturile implicate de tipul tranzacției apar în istoric.
        if (!handler.usesSource()) {
            from = null;
        }
        if (!handler.usesDestination()) {
            to = null;
        }
        BigDecimal rounded = request.amount() == null ? null : request.amount().setScale(2, RoundingMode.HALF_UP);
        if (rounded == null || rounded.signum() <= 0) {
            return reject(request, RejectionReason.INVALID_AMOUNT, from, to, now);
        }
        request = new TransactionRequest(request.requestId(), request.type(), request.from(), request.to(),
                rounded, request.currency());
        Optional<RejectionReason> invalid = handler.validate(request, from, to);
        if (invalid.isPresent()) {
            return reject(request, invalid.get(), from, to, now);
        }

        // validate() garantează că moneda cererii este moneda sumei.
        Money amount = new Money(request.amount(), Currency.valueOf(request.currency()));

        Money fee = handler.fee(from, amount);
        if (type.isOutgoing()) {
            Optional<RejectionReason> blocked = outgoingChecks.check(new CheckContext(from, amount, fee, now));
            if (blocked.isPresent()) {
                return reject(request, blocked.get(), from, to, now);
            }
        }

        Money received = handler.execute(from, to, amount, fee);
        TransactionRecord record = new TransactionRecord(request.requestId(), type,
                from == null ? null : from.id(), to == null ? null : to.id(), amount, fee, received, now);
        transactions.put(request.requestId(), record);
        if (type.isOutgoing()) {
            from.recordOutgoing(record);
        }
        Receipt receipt = new Receipt(request.requestId(), Status.COMPLETED.name(), request.amount(),
                fee.amount(), null, now);
        receipts.put(request.requestId(), receipt);
        notifyObservers(from, to, request.requestId(), Status.COMPLETED, null, now);
        return receipt;
    }

    public synchronized Receipt cancel(String requestIdInput, String reason) {
        String requestId = requireText(requestIdInput, "request ID");
        Instant now = clock.instant();
        TransactionRecord record = transactions.get(requestId);
        if (record == null) {
            Receipt rejected = receipts.get(requestId);
            if (rejected != null) {
                return new Receipt(requestId, Status.REJECTED.name(), rejected.amount(), rejected.fee(),
                        RejectionReason.NOT_CANCELLABLE.name(), now);
            }
            return new Receipt(requestId, Status.REJECTED.name(), ZERO, ZERO,
                    RejectionReason.UNKNOWN_REQUEST.name(), now);
        }
        if (!record.isCompleted()) {
            return rejectedCancel(record, RejectionReason.NOT_CANCELLABLE, now);
        }
        if (now.isAfter(record.time().plus(CANCEL_WINDOW))) {
            return rejectedCancel(record, RejectionReason.CANCEL_WINDOW_EXPIRED, now);
        }
        Account from = find(record.fromId());
        Account to = find(record.toId());
        if (!handlers.create(record.type()).undo(record, from, to)) {
            return rejectedCancel(record, RejectionReason.NOT_CANCELLABLE, now);
        }
        record.markCancelled();
        Receipt receipt = new Receipt(requestId, Status.CANCELLED.name(), record.amount().amount(),
                record.fee().amount(), null, now);
        notifyObservers(from, to, requestId, Status.CANCELLED, reason, now);
        return receipt;
    }

    private Receipt rejectedCancel(TransactionRecord record, RejectionReason reason, Instant now) {
        return new Receipt(record.requestId(), Status.REJECTED.name(), record.amount().amount(),
                record.fee().amount(), reason.name(), now);
    }

    private Receipt reject(TransactionRequest request, RejectionReason reason, Account from, Account to,
                           Instant now) {
        Receipt receipt = new Receipt(request.requestId(), Status.REJECTED.name(), request.amount(),
                ZERO, reason.name(), now);
        receipts.put(request.requestId(), receipt);
        notifyObservers(from, to, request.requestId(), Status.REJECTED, reason.name(), now);
        return receipt;
    }

    private void notifyObservers(Account from, Account to, String requestId, Status status, String detail,
                                 Instant now) {
        TransactionEvent event = new TransactionEvent(now, requestId,
                from == null ? null : from.id(), to == null ? null : to.id(), status, detail);
        for (TransactionObserver observer : List.copyOf(observers)) {
            try {
                observer.onTransaction(event);
            } catch (RuntimeException ex) {
                // Soldurile sunt deja modificate: un observator defect nu trebuie să strice tranzacția.
                LOG.log(System.Logger.Level.ERROR, "Observer failed for request " + requestId, ex);
            }
        }
    }

    private Account find(String accountId) {
        return accountId == null ? null : accounts.find(accountId).orElse(null);
    }

    private static TransactionRequest normalize(TransactionRequest input) {
        return new TransactionRequest(
                requireText(input.requestId(), "request ID"),
                upper(input.type()),
                trimToNull(input.from()),
                trimToNull(input.to()),
                input.amount(),
                upper(input.currency()));
    }

    private static String upper(String value) {
        return value == null ? null : value.trim().toUpperCase(Locale.ROOT);
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " cannot be empty.");
        }
        return value.trim();
    }

    private static AccountView view(Account account) {
        return new AccountView(account.id(), account.type().name(), account.currency().name(),
                account.balance().amount());
    }
}
