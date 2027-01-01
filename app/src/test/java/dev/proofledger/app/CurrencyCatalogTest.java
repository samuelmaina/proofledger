package dev.proofledger.app;

import dev.proofledger.app.config.CurrencyCatalog;
import dev.proofledger.app.config.CurrencyProperties;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CurrencyCatalogTest {

    private static CurrencyProperties props(String defaultCurrency, List<String> enabled) {
        CurrencyProperties properties = new CurrencyProperties();
        properties.setDefaultCurrency(defaultCurrency);
        properties.setEnabledCurrencies(enabled);
        return properties;
    }

    @Test
    void defaultsAreKesDefaultAndKesUsdEnabled() {
        CurrencyCatalog catalog = new CurrencyCatalog(new CurrencyProperties());
        assertEquals("KES", catalog.defaultCurrency());
        assertEquals(List.of("KES", "USD"), catalog.currencies());
        assertEquals(2, catalog.decimals());
    }

    @Test
    void allowsOtherTwoDecimalIsoCurrencyFromConfiguration() {
        CurrencyCatalog catalog = new CurrencyCatalog(props("KES", List.of("KES", "USD", "EUR", "GBP")));
        assertEquals(List.of("EUR", "GBP", "KES", "USD"), catalog.currencies());
        assertTrue(catalog.isEnabled("EUR"));
        assertEquals("EUR", catalog.requireEnabled("eur"));
    }

    @Test
    void rejectsUnknownCodeAndNonTwoDecimalCurrencies() {
        for (String code : List.of("ZZZ", "US", "US1", "JPY", "KRW", "KWD", "BHD", "CLF")) {
            assertThrows(IllegalArgumentException.class,
                    () -> new CurrencyCatalog(props("KES", List.of("KES", code))),
                    "expected rejection for " + code);
        }
    }

    @Test
    void rejectsDefaultCurrencyThatIsNotEnabled() {
        assertThrows(IllegalArgumentException.class,
                () -> new CurrencyCatalog(props("USD", List.of("KES"))));
    }

    @Test
    void disabledOrUnknownCurrencyIsRejectedByRequireEnabled() {
        CurrencyCatalog catalog = new CurrencyCatalog(props("KES", List.of("KES", "USD")));
        assertThrows(IllegalArgumentException.class, () -> catalog.requireEnabled("EUR"));
        assertThrows(IllegalArgumentException.class, () -> catalog.requireEnabled(null));
        assertThrows(IllegalArgumentException.class, () -> catalog.requireEnabled(""));
    }

    @Test
    void startupFailsWithInvalidEnabledCurrencyConfiguration() {
        new ApplicationContextRunner()
                .withUserConfiguration(CatalogConfig.class)
                .withPropertyValues("proofledger.default-currency=KES", "proofledger.enabled-currencies=KES,JPY")
                .run(context -> assertTrue(context.getStartupFailure() != null));
    }

    @Test
    void startupAcceptsExtraTwoDecimalCurrencyConfiguration() {
        new ApplicationContextRunner()
                .withUserConfiguration(CatalogConfig.class)
                .withPropertyValues("proofledger.default-currency=KES", "proofledger.enabled-currencies=KES,USD,EUR")
                .run(context -> {
                    assertEquals(null, context.getStartupFailure());
                    CurrencyCatalog catalog = context.getBean(CurrencyCatalog.class);
                    assertEquals(List.of("EUR", "KES", "USD"), catalog.currencies());
                });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(CurrencyProperties.class)
    static class CatalogConfig {
        @Bean
        CurrencyCatalog currencyCatalog(CurrencyProperties properties) {
            return new CurrencyCatalog(properties);
        }
    }
}
