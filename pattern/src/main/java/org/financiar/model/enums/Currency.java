package org.financiar.model.enums;

import java.util.Optional;

public enum Currency {
    RON,
    EUR,
    USD;

    public static Optional<Currency> parse(String code) {
        if (code == null) {
            return Optional.empty();
        }
        for (Currency currency : values()) {
            if (currency.name().equals(code)) {
                return Optional.of(currency);
            }
        }
        return Optional.empty();
    }
}
