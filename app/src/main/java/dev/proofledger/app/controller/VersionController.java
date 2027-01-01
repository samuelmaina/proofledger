package dev.proofledger.app.controller;

import dev.proofledger.app.dto.VersionResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/version")
public class VersionController {

    private final String version;

    public VersionController(@Value("${proofledger.app.version:0.2.0}") String version) {
        this.version = version;
    }

    @GetMapping
    public VersionResponse version() {
        return new VersionResponse(version);
    }
}
