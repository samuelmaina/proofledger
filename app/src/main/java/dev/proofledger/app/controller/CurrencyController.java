package dev.proofledger.app.controller;

import dev.proofledger.app.config.CurrencyCatalog;
import dev.proofledger.app.dto.CurrencyResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/currencies")
public class CurrencyController {
    private final CurrencyCatalog catalog;

    public CurrencyController(CurrencyCatalog catalog) {
        this.catalog = catalog;
    }

    @GetMapping
    public CurrencyResponse currencies() {
        return new CurrencyResponse(catalog.defaultCurrency(),
                catalog.currencies().stream()
                        .map(code -> new CurrencyResponse.CurrencyItem(code, catalog.decimals()))
                        .toList());
    }
}
