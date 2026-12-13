package org.financiar.tests;

import java.time.Clock;

class PatternTests extends BankContractTests {

    @Override
    protected Bank createBank(Clock clock) {
        return new PatternBank(clock);
    }
}
