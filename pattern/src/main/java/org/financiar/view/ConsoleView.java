package org.financiar.view;

import java.io.InputStream;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.Scanner;

/** View: citește de la tastatură și afișează; nu cunoaște regulile băncii. */
public final class ConsoleView {
    private final Scanner input;
    private final PrintStream out;

    public ConsoleView(InputStream input, PrintStream out) {
        this.input = new Scanner(Objects.requireNonNull(input, "input"));
        this.out = Objects.requireNonNull(out, "out");
    }

    public void showMenu() {
        show("""
                \nBanking platform
                1. Create account
                2. Deposit
                3. Withdraw
                4. Transfer
                5. Currency exchange
                6. Account inquiry
                7. Transaction history
                8. Cancel transaction
                0. Exit""");
    }

    public void show(Object message) {
        out.println(message);
    }

    public String readLine(String prompt) {
        out.print(prompt);
        return input.nextLine().trim();
    }

    public BigDecimal readAmount(String prompt) {
        while (true) {
            String value = readLine(prompt);
            try {
                return new BigDecimal(value);
            } catch (NumberFormatException ex) {
                show("Enter a valid decimal amount.");
            }
        }
    }
}
