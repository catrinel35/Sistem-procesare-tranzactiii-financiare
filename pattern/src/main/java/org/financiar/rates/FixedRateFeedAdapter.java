package org.financiar.rates;

import org.financiar.model.enums.Currency;

import java.math.BigDecimal;
import java.util.Objects;

/** Adapter: traduce cotațiile text din FixedRateFeed în ExchangeRateProvider. */
public final class FixedRateFeedAdapter implements ExchangeRateProvider {
    private final FixedRateFeed feed;

    public FixedRateFeedAdapter(FixedRateFeed feed) {
        this.feed = Objects.requireNonNull(feed, "feed");
    }

    @Override
    public BigDecimal rateToRon(Currency currency) {
        String quote = feed.quote(currency.name() + "/RON");
        if (quote == null) {
            throw new IllegalStateException("No exchange rate for: " + currency);
        }
        return new BigDecimal(quote);
    }
}
