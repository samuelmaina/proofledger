package dev.proofledger.app.service;

import dev.proofledger.app.auth.AuthTokens;
import dev.proofledger.app.auth.AuthUser;
import dev.proofledger.app.auth.JwtService;
import dev.proofledger.app.config.AuthProperties;
import dev.proofledger.app.dto.CreateUserRequest;
import dev.proofledger.app.dto.LoginRequest;
import dev.proofledger.app.dto.LoginResponse;
import dev.proofledger.app.dto.UserResponse;
import dev.proofledger.app.exception.AuthValidationException;
import dev.proofledger.app.exception.InvalidCredentialsException;
import dev.proofledger.app.exception.UserConflictException;
import dev.proofledger.app.repository.SessionRepository;
import dev.proofledger.app.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

@Service
public class AuthService {
    private static final Pattern USERNAME = Pattern.compile("[a-z0-9._-]{3,40}");
    private static final Pattern PASSWORD = Pattern.compile(".{12,128}", Pattern.DOTALL);

    private final AuthProperties properties;
    private final UserRepository userRepository;
    private final SessionRepository sessionRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final String dummyHash;

    public AuthService(AuthProperties properties, UserRepository userRepository,
                       SessionRepository sessionRepository, PasswordEncoder passwordEncoder,
                       JwtService jwtService) {
        this.properties = properties;
        this.userRepository = userRepository;
        this.sessionRepository = sessionRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.dummyHash = passwordEncoder.encode("proofledger-dummy-password");
    }

    @Transactional
    public LoginResponse login(LoginRequest request) {
        String username = request.username().trim();
        Optional<AuthUser> found = userRepository.findByUsername(username);
        String hash = userRepository.findPasswordHash(username).orElse(dummyHash);
        boolean matches = passwordEncoder.matches(request.password(), hash);
        if (!matches || found.isEmpty() || !found.get().enabled()) {
            throw new InvalidCredentialsException();
        }
        AuthUser user = found.get();
        Instant now = Instant.now();
        sessionRepository.deleteExpired(now);
        Instant expiresAt = now.plus(properties.getTokenTtl());
        String jti = AuthTokens.newJti();
        String token = jwtService.issue(user, now, expiresAt, jti);
        sessionRepository.insert(jti, user.id(), now, expiresAt);
        return new LoginResponse(token, "Bearer", expiresAt, UserResponse.from(user));
    }

    public Optional<AuthUser> authenticateToken(String token) {
        Optional<JwtService.ParsedToken> parsed = jwtService.parse(token);
        if (parsed.isEmpty()) {
            return Optional.empty();
        }
        JwtService.ParsedToken claims = parsed.get();
        return sessionRepository.findUserByJti(claims.jti(), Instant.now())
                .filter(user -> user.id() == claims.userId() && user.enabled());
    }

    @Transactional
    public void logout(String token) {
        jwtService.parse(token).ifPresent(parsed -> sessionRepository.deleteByJti(parsed.jti()));
    }

    public List<UserResponse> listUsers() {
        return userRepository.findAll().stream().map(UserResponse::from).toList();
    }

    @Transactional
    public UserResponse createUser(CreateUserRequest request) {
        validateUsername(request.username());
        validatePassword(request.password());
        validateRole(request.role());
        if (userRepository.findByUsername(request.username()).isPresent()) {
            throw new UserConflictException();
        }
        try {
            AuthUser created = userRepository.insert(request.username(),
                    passwordEncoder.encode(request.password()), request.role(), Instant.now());
            return UserResponse.from(created);
        } catch (DataIntegrityViolationException ex) {
            throw new UserConflictException();
        }
    }

    @Transactional
    public void ensureBootstrapUser(String username, String password, String role) {
        validateUsername(username);
        validatePassword(password);
        validateRole(role);
        if (userRepository.findByUsername(username).isPresent()) {
            return;
        }
        try {
            userRepository.insert(username, passwordEncoder.encode(password), role, Instant.now());
        } catch (DataIntegrityViolationException ex) {
            if (userRepository.findByUsername(username).isEmpty()) {
                throw ex;
            }
        }
    }

    private static void validateUsername(String username) {
        if (username == null || !USERNAME.matcher(username).matches()) {
            throw new AuthValidationException("username must be 3 to 40 lowercase letters, digits, '.', '_', or '-'");
        }
    }

    private static void validatePassword(String password) {
        if (password == null || !PASSWORD.matcher(password).matches()) {
            throw new AuthValidationException("password must be 12 to 128 characters");
        }
    }

    private static void validateRole(String role) {
        if (!"ADMIN".equals(role) && !"USER".equals(role)) {
            throw new AuthValidationException("role must be ADMIN or USER");
        }
    }
}
