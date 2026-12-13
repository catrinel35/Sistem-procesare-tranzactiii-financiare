package org.financiar.handler;

import org.financiar.model.Account;
import org.financiar.model.Money;
import org.financiar.model.TransactionRecord;
import org.financiar.model.TransactionRequest;
import org.financiar.model.enums.RejectionReason;
import org.financiar.model.enums.TransactionType;

import java.util.Optional;

/** Strategy: regulile specifice unui singur tip de tranzacție. */
public interface TransactionHandler {

    TransactionType type();

    boolean usesSource();

    boolean usesDestination();

    /** Verifică doar conturile și monedele; primul motiv de respingere găsit. */
    Optional<RejectionReason> validate(TransactionRequest request, Account from, Account to);

    Money fee(Account from, Money amount);

    /** Modifică soldurile și returnează suma primită de destinație (sau suma extrasă). */
    Money execute(Account from, Account to, Money amount, Money fee);

    /** Reface soldurile; returnează false, fără modificări, dacă destinația nu mai are banii. */
    boolean undo(TransactionRecord record, Account from, Account to);
}
