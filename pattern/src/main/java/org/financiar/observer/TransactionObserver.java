package org.financiar.observer;

/** Observer: este anunțat după fiecare tranzacție finalizată, respinsă sau anulată. */
public interface TransactionObserver {

    void onTransaction(TransactionEvent event);
}
