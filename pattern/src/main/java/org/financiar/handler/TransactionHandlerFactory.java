package org.financiar.handler;

import org.financiar.model.enums.TransactionType;
import org.financiar.rates.ExchangeRateProvider;

import java.util.Objects;

/** Factory: singurul loc care leagă un tip de tranzacție de strategia lui. */
public final class TransactionHandlerFactory {
    private final ExchangeRateProvider rates;

    public TransactionHandlerFactory(ExchangeRateProvider rates) {
        this.rates = Objects.requireNonNull(rates, "rates");
    }

    public TransactionHandler create(TransactionType type) {
        return switch (type) {
            case DEPOSIT -> new DepositHandler();
            case WITHDRAWAL -> new WithdrawalHandler();
            case TRANSFER -> new TransferHandler();
            case EXCHANGE -> new ExchangeHandler(rates);
        };
    }
}
