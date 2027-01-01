package dev.proofledger.app.controller;

import dev.proofledger.app.dto.CreateTransferRequest;
import dev.proofledger.app.dto.TransferResponse;
import dev.proofledger.app.dto.TransferSummaryResponse;
import dev.proofledger.app.service.LedgerService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/transfers")
public class TransferController {
    private final LedgerService service;

    public TransferController(LedgerService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<TransferResponse> create(
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody CreateTransferRequest request) {
        TransferResponse response = service.createTransfer(idempotencyKey, request);
        HttpStatus status = response.replayed() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(response);
    }

    @GetMapping
    public List<TransferSummaryResponse> list() {
        return service.listTransfers();
    }

    @GetMapping("/{id}")
    public TransferResponse get(@PathVariable("id") long id) {
        return service.getTransfer(id);
    }
}
