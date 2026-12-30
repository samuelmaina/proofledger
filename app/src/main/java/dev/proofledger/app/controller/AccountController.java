package dev.proofledger.app.controller;

import dev.proofledger.app.dto.AccountResponse;
import dev.proofledger.app.dto.CreateAccountRequest;
import dev.proofledger.app.service.LedgerService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Optional;

@RestController
@RequestMapping("/api/accounts")
public class AccountController {
    private final LedgerService service;

    public AccountController(LedgerService service) {
        this.service = service;
    }

    @PostMapping
    public AccountResponse create(@Valid @RequestBody CreateAccountRequest request) {
        return service.createAccount(request);
    }

    @GetMapping
    public List<AccountResponse> list(@RequestParam(required = false) String currency) {
        return service.listAccounts(Optional.ofNullable(currency));
    }

    @GetMapping("/{id}")
    public AccountResponse get(@PathVariable long id) {
        return service.getAccount(id);
    }
}
