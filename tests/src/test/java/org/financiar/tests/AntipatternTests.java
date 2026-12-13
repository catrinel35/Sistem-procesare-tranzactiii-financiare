package org.financiar.tests;

import java.time.Clock;

class AntipatternTests extends BankContractTests {

    @Override
    protected Bank createBank(Clock clock) {
        return new AntipatternBank(clock);
    }
}
