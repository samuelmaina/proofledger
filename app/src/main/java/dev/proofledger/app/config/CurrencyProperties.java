package dev.proofledger.app.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "proofledger")
public class CurrencyProperties {
    private String defaultCurrency = "KES";
    private List<String> enabledCurrencies = List.of("KES", "USD");

    public String getDefaultCurrency() {
        return defaultCurrency;
    }

    public void setDefaultCurrency(String defaultCurrency) {
        this.defaultCurrency = defaultCurrency;
    }

    public List<String> getEnabledCurrencies() {
        return enabledCurrencies;
    }

    public void setEnabledCurrencies(List<String> enabledCurrencies) {
        this.enabledCurrencies = enabledCurrencies;
    }
}
