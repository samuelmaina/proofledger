package dev.proofledger.app.config;

import dev.proofledger.domain.LedgerLimits;

import org.springframework.stereotype.Component;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Component
public class CurrencyCatalog {
    public static final int DECIMALS = 2;
    public static final long MAX_BALANCE = LedgerLimits.MAX_BALANCE;
    public static final long MAX_AMOUNT = LedgerLimits.MAX_AMOUNT;

    private final String defaultCurrency;
    private final Set<String> enabledCurrencies;

    public CurrencyCatalog(CurrencyProperties properties) {
        String defaultCurrency = normalize(properties.getDefaultCurrency());
        List<String> enabled = properties.getEnabledCurrencies().stream().map(this::normalize).toList();
        if (!enabled.contains(defaultCurrency)) {
            throw new IllegalArgumentException("default currency must be enabled: " + defaultCurrency);
        }
        Set<String> unique = new LinkedHashSet<>(enabled);
        for (String code : unique) {
            if (!code.matches("[A-Z]{3}")) {
                throw new IllegalArgumentException("invalid currency code: " + code);
            }
        }
        this.defaultCurrency = defaultCurrency;
        this.enabledCurrencies = Set.copyOf(unique);
    }

    public String defaultCurrency() {
        return defaultCurrency;
    }

    public List<String> currencies() {
        return enabledCurrencies.stream().sorted().toList();
    }

    public boolean isEnabled(String code) {
        return code != null && enabledCurrencies.contains(normalize(code));
    }

    public String requireEnabled(String code) {
        String normalized = normalize(code);
        if (!isEnabled(normalized)) {
            throw new IllegalArgumentException("unknown or disabled currency: " + code);
        }
        return normalized;
    }

    public int decimals() {
        return DECIMALS;
    }

    private String normalize(String code) {
        return code == null ? "" : code.trim().toUpperCase();
    }
}
