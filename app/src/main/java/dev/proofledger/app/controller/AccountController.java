package dev.proofledger.app.controller;

import dev.proofledger.app.dto.AccountResponse;
import dev.proofledger.app.dto.CreateAccountRequest;
import dev.proofledger.app.service.LedgerService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Optional;

@RestController
@RequestMapping("/api/v1/accounts")
public class AccountController {
    private final LedgerService service;

    public AccountController(LedgerService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<AccountResponse> create(@Valid @RequestBody CreateAccountRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createAccount(request));
    }

    @GetMapping
    public List<AccountResponse> list(@RequestParam(name = "currency", required = false) String currency) {
        return service.listAccounts(Optional.ofNullable(currency));
    }
}
