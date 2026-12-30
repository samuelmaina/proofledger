package dev.proofledger.app.controller;

import dev.proofledger.app.dto.CreateTransferRequest;
import dev.proofledger.app.dto.TransferResponse;
import dev.proofledger.app.dto.TransferSummaryResponse;
import dev.proofledger.app.service.LedgerService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/transfers")
public class TransferController {
    private final LedgerService service;

    public TransferController(LedgerService service) {
        this.service = service;
    }

    @PostMapping
    public TransferResponse create(@RequestHeader("Idempotency-Key") String idempotencyKey,
                                  @Valid @RequestBody CreateTransferRequest request) {
        return service.createTransfer(idempotencyKey, request);
    }

    @GetMapping
    public List<TransferSummaryResponse> list() {
        return service.listTransfers();
    }

    @GetMapping("/{id}")
    public TransferResponse get(@PathVariable long id) {
        return service.getTransfer(id);
    }
}
