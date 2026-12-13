package org.financiar.check;

import org.financiar.model.Account;
import org.financiar.model.Money;

import java.time.Instant;

/** Datele unei ieșiri de bani, verificate înainte de executare. */
public record CheckContext(Account from, Money amount, Money fee, Instant now) {
}
