package org.financiar.rates;

import java.util.Map;

/**
 * Simulează o sursă externă de cursuri (Adaptee în Adapter): lucrează doar cu text,
 * în formatul "MONEDĂ/RON" -> curs, și nu cunoaște tipurile aplicației.
 */
public final class FixedRateFeed {
    private static final Map<String, String> QUOTES = Map.of(
            "RON/RON", "1.0000",
            "EUR/RON", "5.3000",
            "USD/RON", "4.6000");

    /** Returnează cursul ca text sau null dacă perechea nu există. */
    public String quote(String pair) {
        return QUOTES.get(pair);
    }
}
