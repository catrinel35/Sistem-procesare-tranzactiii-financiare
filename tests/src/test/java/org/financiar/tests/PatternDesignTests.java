package org.financiar.tests;

import org.financiar.PatternsTransactionService;
import org.financiar.check.CheckContext;
import org.financiar.check.TransactionCheck;
import org.financiar.handler.TransactionHandlerFactory;
import org.financiar.model.OpenAccountRequest;
import org.financiar.model.TransactionRequest;
import org.financiar.model.enums.Currency;
import org.financiar.model.enums.RejectionReason;
import org.financiar.model.enums.Status;
import org.financiar.model.enums.TransactionType;
import org.financiar.observer.ConsoleAuditObserver;
import org.financiar.observer.TransactionEvent;
import org.financiar.rates.ExchangeRateProvider;
import org.financiar.rates.FixedRateFeed;
import org.financiar.rates.FixedRateFeedAdapter;
import org.financiar.repository.InMemoryAccountRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** Extension points that only exist in the pattern project. */
class PatternDesignTests {
    private static final ExchangeRateProvider FIXED = new FixedRateFeedAdapter(new FixedRateFeed());

    @ParameterizedTest
    @EnumSource(TransactionType.class)
    void factoryCreatesTheMatchingHandler(TransactionType type) {
        assertThat(new TransactionHandlerFactory(FIXED).create(type).type()).isEqualTo(type);
    }

    @ParameterizedTest
    @CsvSource({"RON, 1", "EUR, 5.3", "USD, 4.6"})
    void adapterTranslatesTheFeed(Currency currency, String rate) {
        assertThat(FIXED.rateToRon(currency)).isEqualByComparingTo(rate);
    }

    @Test
    void exchangeUsesTheInjectedRates() {
        var service = service(currency -> currency == Currency.RON ? BigDecimal.ONE : BigDecimal.TWO);

        service.process(exchange());

        assertThat(service.getAccount("B").orElseThrow().balance()).isEqualByComparingTo("200");
    }

    /** The failing observer makes the service log "Observer failed"; that output is expected. */
    @Test
    void observersSeeEveryEventEvenWhenAnotherObserverFails() {
        var service = service(FIXED);
        List<TransactionEvent> events = new ArrayList<>();
        service.addObserver(event -> {
            throw new IllegalStateException("expected in this test");
        });
        service.addObserver(events::add);

        assertThat(service.process(exchange()).status()).isEqualTo("COMPLETED");
        service.process(exchange());
        service.cancel("x", "mistake");

        assertThat(events).extracting(TransactionEvent::status)
                .containsExactly(Status.COMPLETED, Status.CANCELLED);
        assertThat(service.getHistory("B")).hasSize(2);
    }

    @Test
    void chainStopsAtTheFirstRejection() {
        List<String> visited = new ArrayList<>();
        TransactionCheck chain = TransactionCheck.chain(
                check("first", null, visited),
                check("second", RejectionReason.FRAUD_SUSPECTED, visited),
                check("third", RejectionReason.INSUFFICIENT_FUNDS, visited));

        assertThat(chain.check(null)).contains(RejectionReason.FRAUD_SUSPECTED);
        assertThat(visited).containsExactly("first", "second");
    }

    @Test
    void serviceUsesTheInjectedChecks() {
        var service = new PatternsTransactionService(Clock.systemUTC(), new InMemoryAccountRepository(), FIXED,
                check("block all", RejectionReason.FRAUD_SUSPECTED, new ArrayList<>()));
        openAccounts(service);

        assertThat(service.process(exchange()).reason()).isEqualTo("FRAUD_SUSPECTED");
        assertThat(service.process(new TransactionRequest(
                "d", "DEPOSIT", null, "A", BigDecimal.ONE, "EUR")).status()).isEqualTo("COMPLETED");
    }

    @Test
    void consoleAuditPrintsOneLinePerEvent() {
        var service = service(FIXED);
        var output = new ByteArrayOutputStream();
        service.addObserver(new ConsoleAuditObserver(new PrintStream(output, true)));

        service.process(exchange());
        service.cancel("x", "mistake");

        assertThat(output.toString().lines()).hasSize(2)
                .satisfiesExactly(
                        line -> assertThat(line).startsWith("[AUDIT] ")
                                .endsWith("COMPLETED request=x from=A to=B detail=-"),
                        line -> assertThat(line).endsWith("CANCELLED request=x from=A to=B detail=mistake"));
    }

    private static TransactionCheck check(String name, RejectionReason result, List<String> visited) {
        return new TransactionCheck() {
            @Override
            protected Optional<RejectionReason> evaluate(CheckContext context) {
                visited.add(name);
                return Optional.ofNullable(result);
            }
        };
    }

    private static TransactionRequest exchange() {
        return new TransactionRequest("x", "EXCHANGE", "A", "B", new BigDecimal("100"), "EUR");
    }

    private static PatternsTransactionService service(ExchangeRateProvider rates) {
        var service = new PatternsTransactionService(Clock.systemUTC(), new InMemoryAccountRepository(), rates);
        openAccounts(service);
        return service;
    }

    private static void openAccounts(PatternsTransactionService service) {
        service.openAccount(new OpenAccountRequest("A", "CURRENT", "EUR", new BigDecimal("1000"), "owner"));
        service.openAccount(new OpenAccountRequest("B", "CURRENT", "RON", BigDecimal.ZERO, "owner"));
    }
}
