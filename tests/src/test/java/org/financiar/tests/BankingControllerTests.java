package org.financiar.tests;

import org.financiar.PatternsTransactionService;
import org.financiar.controller.BankingController;
import org.financiar.model.HistoryEntry;
import org.financiar.view.ConsoleView;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;

import static org.assertj.core.api.Assertions.assertThat;

/** Drives the pattern project's controller with scripted console input. */
class BankingControllerTests {
    private final PatternsTransactionService service = new PatternsTransactionService();

    @Test
    void menuOptionsReachTheService() {
        run("1", "A", "Ana", "CURRENT", "RON", "1000",
                "1", "B", "Bob", "CURRENT", "RON", "0",
                "1", "E", "Eva", "CURRENT", "EUR", "0",
                "2", "A", "RON", "500",
                "3", "A", "RON", "200",
                "4", "A", "B", "RON", "100",
                "5", "A", "E", "RON", "530");

        assertThat(service.getAccount("A").orElseThrow().balance()).isEqualByComparingTo("663.70");
        assertThat(service.getAccount("B").orElseThrow().balance()).isEqualByComparingTo("100");
        assertThat(service.getAccount("E").orElseThrow().balance()).isEqualByComparingTo("100");
    }

    @Test
    void cancelPassesTheRequestIdAndReason() {
        run("1", "A", "Ana", "CURRENT", "RON", "0", "2", "A", "RON", "50");
        String requestId = service.getHistory("A").getFirst().requestId();

        run("8", requestId, "mistake");

        assertThat(service.getAccount("A").orElseThrow().balance()).isEqualByComparingTo("0");
        assertThat(service.getHistory("A")).extracting(HistoryEntry::detail).containsExactly(null, "mistake");
    }

    @Test
    void inquiryAndHistoryAreDisplayed() {
        run("1", "A", "Ana", "CURRENT", "RON", "0");
        assertThat(run("7", "A")).contains("No transaction history.");
        run("2", "A", "RON", "50");

        assertThat(run("6", "A")).contains("balance=50.00");
        assertThat(run("7", "A")).contains("event=COMPLETED");
        assertThat(run("6", "missing")).contains("Account not found.");
    }

    @Test
    void invalidInputShowsAMessageAndTheMenuContinues() {
        assertThat(run("9")).contains("Unknown menu option.", "Goodbye.");
        assertThat(run("1", "A", "Ana", "CURRENT", "XXX", "0"))
                .contains("Could not create account: Unknown currency: XXX", "Goodbye.");
        assertThat(run("1", "A", "Ana", "CURRENT", "RON", "abc", "10"))
                .contains("Enter a valid decimal amount.", "Created: ");
        assertThat(run("8", "", "mistake"))
                .contains("Could not cancel transaction: request ID cannot be empty.", "Goodbye.");
    }

    /** Runs one console session, adding the exit option at the end, and returns what was printed. */
    private String run(String... lines) {
        var input = new ByteArrayInputStream((String.join("\n", lines) + "\n0\n").getBytes());
        var output = new ByteArrayOutputStream();
        new BankingController(service, new ConsoleView(input, new PrintStream(output, true))).run();
        return output.toString();
    }
}
