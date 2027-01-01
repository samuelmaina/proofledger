package dev.proofledger.app.controller;

import dev.proofledger.app.auth.AuthFilter;
import dev.proofledger.app.auth.AuthUser;
import dev.proofledger.app.dto.LoginRequest;
import dev.proofledger.app.dto.LoginResponse;
import dev.proofledger.app.dto.UserResponse;
import dev.proofledger.app.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AuthService service;

    public AuthController(AuthService service) {
        this.service = service;
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return service.login(request);
    }

    @GetMapping("/me")
    public UserResponse me(@RequestAttribute(AuthFilter.USER_ATTRIBUTE) AuthUser user) {
        return UserResponse.from(user);
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@RequestAttribute(AuthFilter.TOKEN_ATTRIBUTE) String token) {
        service.logout(token);
        return ResponseEntity.noContent().build();
    }
}
