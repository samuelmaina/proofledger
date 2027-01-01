package dev.proofledger.app.controller;

import dev.proofledger.app.dto.IntegrityResponse;
import dev.proofledger.app.service.LedgerService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/integrity")
public class IntegrityController {
    private final LedgerService service;

    public IntegrityController(LedgerService service) {
        this.service = service;
    }

    @GetMapping
    public IntegrityResponse check() {
        return service.integrity();
    }
}
