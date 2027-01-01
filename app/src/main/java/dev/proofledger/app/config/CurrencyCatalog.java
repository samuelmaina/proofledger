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

    /**
     * Active ISO 4217 currency codes whose minor unit is exactly 2 decimal places.
     * Codes with 0, 3, or 4 decimals (for example JPY, KWD, CLF) are absent so
     * configuration validation rejects them.
     */
    private static final Set<String> TWO_DECIMAL_ISO_4217 = Set.of(
            "AED", "AFN", "ALL", "AMD", "ANG", "AOA", "ARS", "AUD", "AWG", "AZN",
            "BAM", "BBD", "BDT", "BGN", "BMD", "BND", "BOB", "BOV", "BRL", "BSD",
            "BTN", "BWP", "BYN", "BZD", "CAD", "CDF", "CHE", "CHF", "CHW", "CNY",
            "COP", "COU", "CRC", "CUP", "CVE", "CZK", "DKK", "DOP", "DZD", "EGP",
            "ERN", "ETB", "EUR", "FJD", "FKP", "GBP", "GEL", "GHS", "GIP", "GMD",
            "GTQ", "GYD", "HKD", "HNL", "HTG", "HUF", "IDR", "ILS", "INR", "IRR",
            "JMD", "JOD", "KES", "KGS", "KHR", "KPW", "KYD", "KZT", "LAK", "LBP",
            "LKR", "LRD", "LSL", "LYD", "MAD", "MDL", "MKD", "MMK", "MNT", "MOP",
            "MRU", "MUR", "MVR", "MWK", "MXN", "MXV", "MYR", "MZN", "NAD", "NGN",
            "NIO", "NOK", "NPR", "NZD", "PAB", "PEN", "PGK", "PHP", "PKR", "PLN",
            "QAR", "RON", "RSD", "RUB", "SAR", "SBD", "SCR", "SDG", "SEK", "SGD",
            "SHP", "SLE", "SOS", "SRD", "SSP", "STN", "SVC", "SYP", "SZL", "THB",
            "TJS", "TMT", "TOP", "TRY", "TTD", "TWD", "TZS", "UAH", "USD", "USN",
            "UYU", "UZS", "VED", "VES", "WST", "XCD", "XCG", "YER", "ZAR", "ZMW",
            "ZWG"
    );

    private final String defaultCurrency;
    private final Set<String> enabledCurrencies;

    public CurrencyCatalog(CurrencyProperties properties) {
        String defaultCurrency = normalize(properties.getDefaultCurrency());
        List<String> enabled = properties.getEnabledCurrencies().stream().map(this::normalize).toList();
        Set<String> unique = new LinkedHashSet<>(enabled);
        for (String code : unique) {
            if (!code.matches("[A-Z]{3}") || !TWO_DECIMAL_ISO_4217.contains(code)) {
                throw new IllegalArgumentException(
                        "invalid or non-2-decimal ISO 4217 currency in configuration: " + code);
            }
        }
        if (!unique.contains(defaultCurrency)) {
            throw new IllegalArgumentException("default currency must be enabled: " + defaultCurrency);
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
