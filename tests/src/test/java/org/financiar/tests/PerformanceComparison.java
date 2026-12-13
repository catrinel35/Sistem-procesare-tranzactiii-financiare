package org.financiar.tests;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;

import static org.assertj.core.api.Assertions.assertThat;

/** Measures both projects; the name does not end in "Tests", so a plain mvn test skips it. */
class PerformanceComparison {
    private static final int ROUNDS = 7;
    private static final int OPERATIONS = 200;
    private static final int HISTORY_SIZE = 10;

    @ParameterizedTest
    @ValueSource(ints = {100, 1_000, 10_000, 50_000})
    void withdrawalTimeAsTheBankGrows(int existingTransactions) {
        compare("withdrawal", existingTransactions, create -> measureWithdrawal(create, existingTransactions));
    }

    @ParameterizedTest
    @ValueSource(ints = {100, 1_000, 10_000, 50_000})
    void historyTimeAsTheBankGrows(int existingTransactions) {
        compare("history", existingTransactions, create -> measureHistory(create, existingTransactions));
    }

    private static void compare(String operation, int existing, ToDoubleFunction<Function<Clock, Bank>> measure) {
        double pattern = medianMicros(PatternBank::new, measure);
        double antipattern = medianMicros(AntipatternBank::new, measure);

        System.out.printf("%s, %,d existing transactions: pattern %.1f us, antipattern %.1f us%n",
                operation, existing, pattern, antipattern);
    }

    private static double medianMicros(Function<Clock, Bank> create,
                                       ToDoubleFunction<Function<Clock, Bank>> measure) {
        measure.applyAsDouble(create); // warm-up, not counted
        double[] times = new double[ROUNDS];
        for (int i = 0; i < ROUNDS; i++) {
            times[i] = measure.applyAsDouble(create);
        }
        Arrays.sort(times);
        return times[ROUNDS / 2];
    }

    private static double measureWithdrawal(Function<Clock, Bank> create, int existing) {
        var clock = new MutableClock(Instant.parse("2026-01-15T10:00:00Z"));
        Bank bank = bankWithTransactions(create, clock, existing);

        long nanos = 0;
        for (int i = 0; i < OPERATIONS; i++) {
            clock.advance(Duration.ofMinutes(20)); // stays below the fraud limit
            long start = System.nanoTime();
            var result = bank.process("new" + i, "WITHDRAWAL", "A", null, "100", "RON");
            nanos += System.nanoTime() - start;
            assertThat(result.status()).isEqualTo("COMPLETED");
        }
        return nanos / 1_000.0 / OPERATIONS;
    }

    private static double measureHistory(Function<Clock, Bank> create, int existing) {
        Bank bank = bankWithTransactions(create, Clock.systemUTC(), existing);
        for (int i = 0; i < HISTORY_SIZE; i++) {
            bank.process("a" + i, "DEPOSIT", null, "A", "1", "RON");
        }

        long nanos = 0;
        for (int i = 0; i < OPERATIONS; i++) {
            long start = System.nanoTime();
            var history = bank.history("A");
            nanos += System.nanoTime() - start;
            assertThat(history).hasSize(HISTORY_SIZE);
        }
        return nanos / 1_000.0 / OPERATIONS;
    }

    /** The existing transactions all belong to account B; the measured operations use account A. */
    private static Bank bankWithTransactions(Function<Clock, Bank> create, Clock clock, int existing) {
        Bank bank = create.apply(clock);
        bank.open("A", "CURRENT", "RON", "1000000");
        bank.open("B", "CURRENT", "RON", "0");
        for (int i = 0; i < existing; i++) {
            bank.process("old" + i, "DEPOSIT", null, "B", "1", "RON");
        }
        return bank;
    }
}
