package dev.proofledger.app.dto;

import java.util.List;

public record CurrencyResponse(String defaultCurrency, List<CurrencyItem> currencies) {
    public record CurrencyItem(String code, int decimals) {
    }
}
