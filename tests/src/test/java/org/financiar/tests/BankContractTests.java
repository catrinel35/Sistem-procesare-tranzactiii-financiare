package org.financiar.tests;

import org.financiar.tests.Bank.Entry;
import org.financiar.tests.Bank.Result;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The rules in spec.md. Each project runs all of them through its own subclass. */
abstract class BankContractTests {
    private static final Instant START = Instant.parse("2026-01-15T10:00:00Z");

    private MutableClock clock;
    private Bank bank;

    protected abstract Bank createBank(Clock clock);

    @BeforeEach
    void setUp() {
        clock = new MutableClock(START);
        bank = createBank(clock);
        bank.open("RON1", "CURRENT", "RON", "20000");
        bank.open("RON2", "CURRENT", "RON", "0");
        bank.open("SAV", "SAVINGS", "RON", "20000");
        bank.open("BUS", "BUSINESS", "RON", "20000");
        bank.open("EUR", "CURRENT", "EUR", "1000");
        bank.open("USD", "CURRENT", "USD", "1000");
    }

    @Nested
    @DisplayName("Accounts")
    class Accounts {

        @Test
        void opensAccountAndNormalizesInput() {
            var created = bank.open(" NEW ", " savings ", " eur ", "10.005");

            assertThat(created.id()).isEqualTo("NEW");
            assertThat(created.type()).isEqualTo("SAVINGS");
            assertThat(created.currency()).isEqualTo("EUR");
            assertThat(created.balance()).isEqualByComparingTo("10.01");
            assertThat(bank.account("NEW")).contains(created);
        }

        @Test
        void unknownAccountIsEmpty() {
            assertThat(bank.account("NOPE")).isEmpty();
            assertThat(bank.account(null)).isEmpty();
        }

        @ParameterizedTest
        @CsvSource({
                "RON1, CURRENT, RON, 1,  Account ID already exists: RON1",
                "NEW,  CURRENT, XYZ, 1,  Unknown currency: XYZ",
                "NEW,  XYZ,     RON, 1,  Unknown account type: XYZ",
                "NEW,  CURRENT, RON, -1, Opening balance cannot be negative.",
                "' ',  CURRENT, RON, 1,  account ID cannot be empty.",
                "NEW,  CURRENT, '',  1,  currency cannot be empty.",
                "NEW,  ,        RON, 1,  account type cannot be empty."
        })
        void rejectsInvalidAccounts(String id, String type, String currency, String balance, String message) {
            assertThatThrownBy(() -> bank.open(id, type, currency, balance))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage(message);
        }
    }

    @Nested
    @DisplayName("Processing")
    class Processing {

        @Test
        void depositIsFree() {
            Result result = bank.process("r", "DEPOSIT", null, "RON2", "50", "RON");

            assertCompleted(result, "0");
            assertThat(result.requestId()).isEqualTo("r");
            assertThat(result.amount()).isEqualByComparingTo("50");
            assertThat(result.time()).isEqualTo(START);
            assertBalance("RON2", "50");
        }

        @Test
        void depositIgnoresTheSourceAccount() {
            assertCompleted(bank.process("r", "DEPOSIT", "RON2", "RON1", "50", "RON"), "0");

            assertBalance("RON1", "20050");
            assertThat(bank.history("RON2")).isEmpty();
        }

        @ParameterizedTest
        @CsvSource({"99.99, 2.00, 19898.01", "100, 0, 19900"})
        void withdrawalFee(String amount, String fee, String balance) {
            assertCompleted(bank.process("r", "WITHDRAWAL", "RON1", null, amount, "RON"), fee);
            assertBalance("RON1", balance);
        }

        @ParameterizedTest
        @CsvSource({
                "RON1, 1000,   5.00",
                "RON1, 100,    1.00",
                "RON1, 333.00, 1.67",
                "BUS,  1000,   2.00",
                "BUS,  100,    1.00",
                "SAV,  1000,   0"
        })
        void transferFee(String from, String amount, String fee) {
            assertCompleted(bank.process("r", "TRANSFER", from, "RON2", amount, "RON"), fee);

            assertBalance("RON2", amount);
            assertThat(balance(from)).isEqualByComparingTo(
                    new BigDecimal("20000").subtract(new BigDecimal(amount)).subtract(new BigDecimal(fee)));
        }

        @ParameterizedTest
        @CsvSource({
                "EUR,  RON2, EUR, 530.00",
                "USD,  RON2, USD, 460.00",
                "RON1, EUR,  RON, 18.87",
                "RON1, USD,  RON, 21.74",
                "EUR,  USD,  EUR, 115.22",
                "USD,  EUR,  USD, 86.79"
        })
        void exchangeBetweenEveryPairOfCurrencies(String from, String to, String currency, String received) {
            BigDecimal sourceBefore = balance(from);
            BigDecimal destinationBefore = balance(to);

            assertCompleted(bank.process("r", "EXCHANGE", from, to, "100", currency), "1.00");

            assertThat(balance(from)).isEqualByComparingTo(sourceBefore.subtract(new BigDecimal("101")));
            assertThat(balance(to)).isEqualByComparingTo(destinationBefore.add(new BigDecimal(received)));
        }

        @Test
        void exchangeFeeIsOnePercentAboveTheMinimum() {
            assertCompleted(bank.process("r", "EXCHANGE", "EUR", "RON2", "500", "EUR"), "5.00");
        }

        @Test
        void normalizesInputAndRoundsAmount() {
            Result result = bank.process(" r ", " deposit ", null, " RON2 ", "10.005", " ron ");

            assertCompleted(result, "0");
            assertThat(result.requestId()).isEqualTo("r");
            assertThat(result.amount()).isEqualByComparingTo("10.01");
            assertBalance("RON2", "10.01");
        }

        @Test
        void repeatedRequestReturnsTheSameReceiptWithoutNewEffects() {
            Result first = bank.process("r", "DEPOSIT", null, "RON2", "50", "RON");
            clock.advance(Duration.ofMinutes(5));

            assertThat(bank.process("r", "DEPOSIT", null, "RON2", "999", "RON")).isEqualTo(first);
            assertBalance("RON2", "50");
            assertThat(bank.history("RON2")).hasSize(1);
        }

        @Test
        void rejectionIsRememberedUnderItsRequestId() {
            Result first = bank.process("r", "WITHDRAWAL", "RON2", null, "100", "RON");
            bank.process("d", "DEPOSIT", null, "RON2", "500", "RON");

            assertRejected(first, "INSUFFICIENT_FUNDS");
            assertThat(bank.process("r", "WITHDRAWAL", "RON2", null, "100", "RON")).isEqualTo(first);
            assertBalance("RON2", "500");
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "  "})
        void blankRequestIdIsAnError(String id) {
            assertThatThrownBy(() -> bank.process(id, "DEPOSIT", null, "RON2", "1", "RON"))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("request ID cannot be empty.");
            assertThatThrownBy(() -> bank.cancel(id, "reason"))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("request ID cannot be empty.");
        }
    }

    @Nested
    @DisplayName("Rejections")
    class Rejections {

        /** Many rows also break a later rule, which checks the order of validation. */
        @ParameterizedTest
        @CsvSource({
                "FOO,        RON1, RON1, -1,    RON, UNKNOWN_TYPE",
                ",           RON1, RON2, 1,     RON, UNKNOWN_TYPE",
                "TRANSFER,   RON1, RON1, ,      RON, INVALID_AMOUNT",
                "TRANSFER,   RON1, RON1, 0,     RON, INVALID_AMOUNT",
                "TRANSFER,   RON1, RON1, -5,    RON, INVALID_AMOUNT",
                "DEPOSIT,    ,     RON1, 0.001, RON, INVALID_AMOUNT",
                "TRANSFER,   NOPE, NOPE, 1,     RON, SAME_ACCOUNT",
                "EXCHANGE,   RON1, RON1, 1,     EUR, SAME_ACCOUNT",
                "DEPOSIT,    ,     NOPE, 1,     RON, ACCOUNT_NOT_FOUND",
                "WITHDRAWAL, ,     ,     1,     RON, ACCOUNT_NOT_FOUND",
                "TRANSFER,   RON1, NOPE, 1,     EUR, ACCOUNT_NOT_FOUND",
                "DEPOSIT,    ,     RON1, 1,     EUR, CURRENCY_MISMATCH",
                "WITHDRAWAL, RON1, ,     99999, ,    CURRENCY_MISMATCH",
                "TRANSFER,   RON1, EUR,  99999, RON, CURRENCY_MISMATCH",
                "EXCHANGE,   RON1, RON2, 1,     EUR, CURRENCY_MISMATCH",
                "EXCHANGE,   RON1, RON2, 99999, RON, SAME_CURRENCY",
                "WITHDRAWAL, RON2, ,     10001, RON, DAILY_LIMIT_EXCEEDED",
                "WITHDRAWAL, RON2, ,     1,     RON, INSUFFICIENT_FUNDS"
        })
        void rejectsAtTheFirstFailedRule(
                String type, String from, String to, String amount, String currency, String reason) {
            assertRejected(bank.process("r", type, from, to, amount, currency), reason);

            assertBalance("RON1", "20000");
            assertBalance("RON2", "0");
            assertBalance("EUR", "1000");
        }

        @Test
        void balanceMustAlsoCoverTheFee() {
            bank.process("d", "DEPOSIT", null, "RON2", "100", "RON");

            assertRejected(bank.process("a", "TRANSFER", "RON2", "RON1", "99.01", "RON"), "INSUFFICIENT_FUNDS");
            assertCompleted(bank.process("b", "TRANSFER", "RON2", "RON1", "99.00", "RON"), "1.00");
            assertBalance("RON2", "0");
        }

        @ParameterizedTest
        @CsvSource({"RON1, 10000", "BUS, 10000", "SAV, 5000"})
        void dailyLimitDependsOnAccountTypeAndResetsTheNextUtcDay(String account, String limit) {
            assertCompleted(bank.process("a", "WITHDRAWAL", account, null, limit, "RON"), "0");
            assertRejected(bank.process("b", "WITHDRAWAL", account, null, "0.01", "RON"), "DAILY_LIMIT_EXCEEDED");

            clock.advance(Duration.ofHours(14));
            assertCompleted(bank.process("c", "WITHDRAWAL", account, null, "100", "RON"), "0");
        }

        @Test
        void sixthOutgoingTransactionInAnHourIsSuspicious() {
            withdraw(5);
            clock.advance(Duration.ofHours(1).minusSeconds(1));
            assertRejected(bank.process("late", "WITHDRAWAL", "RON1", null, "100", "RON"), "FRAUD_SUSPECTED");

            clock.advance(Duration.ofSeconds(1));
            assertCompleted(bank.process("later", "WITHDRAWAL", "RON1", null, "100", "RON"), "0");
        }

        @Test
        void depositsAndRejectionsDoNotCountAsFraud() {
            for (int i = 0; i < 6; i++) {
                bank.process("d" + i, "DEPOSIT", null, "RON1", "1", "RON");
                bank.process("x" + i, "WITHDRAWAL", "RON1", null, "99999", "RON");
            }
            assertCompleted(bank.process("w", "WITHDRAWAL", "RON1", null, "100", "RON"), "0");
        }
    }

    @Nested
    @DisplayName("Cancellation")
    class Cancellation {

        @ParameterizedTest
        @CsvSource({
                "DEPOSIT,    ,     RON1, 50,  RON",
                "WITHDRAWAL, RON1, ,     50,  RON",
                "TRANSFER,   RON1, RON2, 500, RON",
                "EXCHANGE,   EUR,  USD,  100, EUR"
        })
        void restoresEveryBalanceIncludingFees(
                String type, String from, String to, String amount, String currency) {
            Result original = bank.process("r", type, from, to, amount, currency);
            assertThat(original.status()).isEqualTo("COMPLETED");

            Result cancelled = bank.cancel("r", "mistake");

            assertThat(cancelled.status()).isEqualTo("CANCELLED");
            assertThat(cancelled.requestId()).isEqualTo("r");
            assertThat(cancelled.reason()).isNull();
            assertBalance("RON1", "20000");
            assertBalance("RON2", "0");
            assertBalance("EUR", "1000");
            assertBalance("USD", "1000");
            assertThat(bank.process("r", type, from, to, amount, currency)).isEqualTo(original);
        }

        @Test
        void unknownRejectedOrCancelledRequestsCannotBeCancelled() {
            bank.process("bad", "WITHDRAWAL", "RON2", null, "100", "RON");
            bank.process("ok", "DEPOSIT", null, "RON2", "100", "RON");
            bank.cancel("ok", "first");

            assertRejected(bank.cancel("nope", "x"), "UNKNOWN_REQUEST");
            assertRejected(bank.cancel("bad", "x"), "NOT_CANCELLABLE");
            assertRejected(bank.cancel("ok", "second"), "NOT_CANCELLABLE");
            assertBalance("RON2", "0");
        }

        @Test
        void isAllowedAtExactlyTwentyFourHours() {
            bank.process("r", "DEPOSIT", null, "RON2", "100", "RON");
            clock.advance(Duration.ofHours(24));
            assertThat(bank.cancel("r", "x").status()).isEqualTo("CANCELLED");
        }

        @Test
        void isRejectedAfterTwentyFourHours() {
            bank.process("r", "DEPOSIT", null, "RON2", "100", "RON");
            clock.advance(Duration.ofHours(24).plusMillis(1));
            assertRejected(bank.cancel("r", "x"), "CANCEL_WINDOW_EXPIRED");
            assertBalance("RON2", "100");
        }

        @ParameterizedTest
        @CsvSource({
                "DEPOSIT,  ,     RON, 200,  20000, 1000",
                "TRANSFER, RON1, RON, 200,  19799, 1000",
                "EXCHANGE, EUR,  EUR, 1060, 20000, 798"
        })
        void isRejectedWhenTheDestinationAlreadySpentTheMoney(
                String type, String from, String currency, String received, String ron1, String eur) {
            bank.process("r", type, from, "RON2", "200", currency);
            assertBalance("RON2", received);
            assertCompleted(bank.process("spend", "WITHDRAWAL", "RON2", null, received, "RON"), "0");

            assertRejected(bank.cancel("r", "x"), "NOT_CANCELLABLE");

            assertBalance("RON2", "0");
            assertBalance("RON1", ron1);
            assertBalance("EUR", eur);
        }

        @Test
        void cancelledTransactionsNoLongerCountForLimitOrFraud() {
            bank.process("big", "WITHDRAWAL", "RON1", null, "10000", "RON");
            bank.cancel("big", "x");
            withdraw(5);
            assertRejected(bank.process("a", "WITHDRAWAL", "RON1", null, "100", "RON"), "FRAUD_SUSPECTED");

            bank.cancel("w0", "x");
            assertCompleted(bank.process("b", "WITHDRAWAL", "RON1", null, "100", "RON"), "0");
        }
    }

    @Nested
    @DisplayName("History")
    class History {

        @Test
        void recordsEveryEventInOrderForBothAccounts() {
            bank.process("a", "TRANSFER", "RON1", "RON2", "100", "RON");
            bank.process("b", "TRANSFER", "RON2", "RON1", "5000", "RON");
            clock.advance(Duration.ofMinutes(1));
            bank.cancel("a", "mistake");

            for (String id : List.of("RON1", "RON2")) {
                assertThat(bank.history(id)).containsExactly(
                        new Entry(START, "a", id, "COMPLETED", null),
                        new Entry(START, "b", id, "REJECTED", "INSUFFICIENT_FUNDS"),
                        new Entry(START.plusSeconds(60), "a", id, "CANCELLED", "mistake"));
            }
        }

        @Test
        void exchangeAppearsInBothAccounts() {
            bank.process("x", "EXCHANGE", "EUR", "USD", "10", "EUR");
            assertThat(bank.history("EUR")).hasSize(1);
            assertThat(bank.history("USD")).hasSize(1);
        }

        @Test
        void withdrawalIgnoresTheDestinationAccount() {
            bank.process("w", "WITHDRAWAL", "RON1", "RON2", "100", "RON");
            assertThat(bank.history("RON1")).hasSize(1);
            assertThat(bank.history("RON2")).isEmpty();
        }

        @Test
        void rejectedCancellationIsNotRecorded() {
            bank.process("a", "DEPOSIT", null, "RON2", "100", "RON");
            clock.advance(Duration.ofHours(25));
            bank.cancel("a", "too late");
            assertThat(bank.history("RON2")).hasSize(1);
        }

        @Test
        void unknownAccountHasNoHistory() {
            bank.process("a", "DEPOSIT", null, "NOPE", "100", "RON");
            assertThat(bank.history("NOPE")).isEmpty();
            assertThat(bank.history(null)).isEmpty();
        }
    }

    @Nested
    @Tag("concurrency")
    @DisplayName("Concurrency")
    class Concurrency {

        @Test
        void noDepositOrHistoryEntryIsLost() throws Exception {
            List<Callable<Result>> tasks = new ArrayList<>();
            for (int i = 0; i < 5000; i++) {
                String id = "d" + i;
                tasks.add(() -> bank.process(id, "DEPOSIT", null, "RON2", "1", "RON"));
            }
            runAll(tasks);

            assertBalance("RON2", "5000");
            assertThat(bank.history("RON2")).hasSize(5000);
        }

        @Test
        void sameRequestSentManyTimesIsAppliedOnce() throws Exception {
            List<Callable<Result>> tasks = new ArrayList<>();
            for (int i = 0; i < 500; i++) {
                tasks.add(() -> bank.process("same", "DEPOSIT", null, "RON2", "1", "RON"));
            }
            runAll(tasks);

            assertBalance("RON2", "1");
        }

        @Test
        void freeTransfersKeepTheTotalConstant() throws Exception {
            int accounts = 200;
            for (int i = 0; i < accounts; i++) {
                bank.open("S" + i, "SAVINGS", "RON", "100");
            }
            List<Callable<Result>> tasks = new ArrayList<>();
            for (int i = 0; i < accounts; i++) {
                for (int step = 1; step <= 5; step++) {
                    String id = "t" + i + "-" + step;
                    String from = "S" + i;
                    String to = "S" + (i + step) % accounts;
                    tasks.add(() -> bank.process(id, "TRANSFER", from, to, "10", "RON"));
                }
            }
            assertThat(runAll(tasks)).allMatch(result -> result.status().equals("COMPLETED"));

            BigDecimal total = BigDecimal.ZERO;
            for (int i = 0; i < accounts; i++) {
                total = total.add(balance("S" + i));
            }
            assertThat(total).isEqualByComparingTo("20000");
        }

        private List<Result> runAll(List<Callable<Result>> tasks) throws Exception {
            ExecutorService pool = Executors.newFixedThreadPool(16);
            try {
                List<Result> results = new ArrayList<>();
                for (Future<Result> future : pool.invokeAll(tasks)) {
                    results.add(future.get());
                }
                return results;
            } finally {
                pool.shutdownNow();
            }
        }
    }

    private void withdraw(int times) {
        for (int i = 0; i < times; i++) {
            assertCompleted(bank.process("w" + i, "WITHDRAWAL", "RON1", null, "100", "RON"), "0");
        }
    }

    private BigDecimal balance(String id) {
        return bank.account(id).orElseThrow().balance();
    }

    private void assertBalance(String id, String expected) {
        assertThat(balance(id)).as("balance of %s", id).isEqualByComparingTo(expected);
    }

    private static void assertCompleted(Result result, String fee) {
        assertThat(result.reason()).isNull();
        assertThat(result.status()).isEqualTo("COMPLETED");
        assertThat(result.fee()).isEqualByComparingTo(fee);
    }

    private static void assertRejected(Result result, String reason) {
        assertThat(result.status()).isEqualTo("REJECTED");
        assertThat(result.reason()).isEqualTo(reason);
    }
}
