package dev.proofledger.app;

import com.jayway.jsonpath.JsonPath;
import dev.proofledger.app.auth.AuthTokens;
import dev.proofledger.app.auth.AuthUser;
import dev.proofledger.app.auth.JwtService;
import dev.proofledger.app.repository.SessionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private SessionRepository sessionRepository;

    // FR-17, FR-18
    @Test
    void unauthenticatedApiRequestsReturn401ProblemDetail() throws Exception {
        for (var request : List.of(
                get("/api/v1/accounts"),
                get("/api/v1/currencies"),
                get("/api/v1/transfers"),
                get("/api/v1/integrity"),
                post("/api/v1/accounts").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"NoAuth\",\"openingBalanceMinor\":1}"))) {
            mockMvc.perform(request)
                    .andExpect(status().isUnauthorized())
                    .andExpect(header().string("WWW-Authenticate", "Bearer"))
                    .andExpect(jsonPath("$.status").value(401))
                    .andExpect(jsonPath("$.title").value("Unauthorized"))
                    .andExpect(jsonPath("$.detail").isNotEmpty());
        }
        assertEquals(0, jdbc.sql("select count(*) from accounts where name = 'NoAuth'").query(Long.class).single());
    }

    @Test
    void rejectsMalformedAndUnknownBearerTokens() throws Exception {
        for (String header : List.of("Basic abc", "Bearer", "Bearer ", "Bearer not-a-real-token", "not-a-header")) {
            mockMvc.perform(get("/api/v1/accounts").header("Authorization", header))
                    .andExpect(status().isUnauthorized())
                    .andExpect(header().string("WWW-Authenticate", "Bearer"))
                    .andExpect(jsonPath("$.status").value(401));
        }
    }

    @Test
    void loginReturnsTokenAndUserWithoutPasswordDataAndMeWorks() throws Exception {
        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("admin", "proofledger-admin")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresAt").isNotEmpty())
                .andExpect(jsonPath("$.user.username").value("admin"))
                .andExpect(jsonPath("$.user.role").value("ADMIN"))
                .andExpect(jsonPath("$.user.enabled").value(true))
                .andExpect(jsonPath("$.user.password").doesNotExist())
                .andExpect(jsonPath("$.user.passwordHash").doesNotExist())
                .andReturn();
        String body = login.getResponse().getContentAsString();
        String token = JsonPath.read(body, "$.token");
        assertFalse(body.toLowerCase().contains("pbkdf2"), "login response must not include password hash");

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("admin"))
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.password").doesNotExist());

        mockMvc.perform(get("/api/v1/accounts").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void wrongPasswordAndUnknownUserReturnGeneric401() throws Exception {
        for (String[] pair : new String[][]{
                {"admin", "wrong-password-123"},
                {"no-such-user", "proofledger-admin"}}) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(loginBody(pair[0], pair[1])))
                    .andExpect(status().isUnauthorized())
                    .andExpect(header().string("WWW-Authenticate", "Bearer"))
                    .andExpect(jsonPath("$.status").value(401))
                    .andExpect(jsonPath("$.detail").value("invalid username or password"));
        }
        for (String body : List.of("{}", "{\"username\":\"admin\"}", "{\"username\":\"\",\"password\":\"x\"}",
                "{\"username\":\"admin\",\"password\":\"\"}")) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void logoutRevokesToken() throws Exception {
        String token = login("admin", "proofledger-admin");
        mockMvc.perform(post("/api/v1/auth/logout").header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void expiredTokenIsRejected() throws Exception {
        AuthUser admin = new AuthUser(
                jdbc.sql("select id from users where username = 'admin'").query(Long.class).single(),
                "admin", "ADMIN", true, Instant.now());
        Instant past = Instant.now().minus(2, ChronoUnit.HOURS);
        String jti = UUID.randomUUID().toString();
        String raw = jwtService.issue(admin, past, past.plus(1, ChronoUnit.HOURS), jti);
        sessionRepository.insert(jti, admin.id(), past, past.plus(1, ChronoUnit.HOURS));
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + raw))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tamperedJwtSignatureIsRejected() throws Exception {
        String token = login("admin", "proofledger-admin");
        String tampered = token.substring(0, token.length() - 2) + (token.endsWith("AA") ? "BB" : "AA");
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + tampered))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void loginTokenIsAStandardHs256Jwt() throws Exception {
        String token = login("admin", "proofledger-admin");
        String[] parts = token.split("\\.");
        assertEquals(3, parts.length, "JWT must have header, payload, and signature");
        String header = new String(java.util.Base64.getUrlDecoder().decode(parts[0]), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(header.contains("HS256"), header);
        assertTrue(header.contains("JWT"), header);
        String payload = new String(java.util.Base64.getUrlDecoder().decode(parts[1]), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(payload.contains("\"sub\":\"admin\""), payload);
        assertTrue(payload.contains("\"iss\":\"proofledger\""), payload);
        assertTrue(payload.contains("\"jti\""), payload);
    }

    @Test
    void regularUserCanUseLedgerButGets403OnAdminEndpoints() throws Exception {
        String token = login("demo", "proofledger-demo");
        mockMvc.perform(get("/api/v1/accounts").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/currencies").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/admin/users").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.title").value("Forbidden"));
        mockMvc.perform(post("/api/v1/admin/users")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createUserBody("blocked" + suffix(), "correct-horse-1", "USER")))
                .andExpect(status().isForbidden());
        assertEquals(0, jdbc.sql("select count(*) from users where username = ?")
                .params("blocked" + suffix()).query(Long.class).single());
    }

    @Test
    void adminCanListAndCreateUsersWithoutLeakingHashes() throws Exception {
        String token = login("admin", "proofledger-admin");
        String username = "alice" + suffix();
        MvcResult created = mockMvc.perform(post("/api/v1/admin/users")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createUserBody(username, "correct-horse-1", "USER")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value(username))
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andReturn();
        assertFalse(created.getResponse().getContentAsString().toLowerCase().contains("pbkdf2"));

        mockMvc.perform(get("/api/v1/admin/users").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.username == '" + username + "')].role").value("USER"))
                .andExpect(jsonPath("$[0].username").value("admin"))
                .andExpect(jsonPath("$[0].passwordHash").doesNotExist());

        // New user can log in and is not an admin.
        String userToken = login(username, "correct-horse-1");
        mockMvc.perform(get("/api/v1/accounts").header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/admin/users").header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden());

        // Duplicate username is a conflict.
        mockMvc.perform(post("/api/v1/admin/users")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createUserBody(username, "another-password-1", "USER")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        // Invalid username, password, and role are bad requests.
        for (String body : List.of(
                createUserBody("AB", "correct-horse-1", "USER"),
                createUserBody("UpperCase", "correct-horse-1", "USER"),
                createUserBody("validname", "short", "USER"),
                createUserBody("validname", "correct-horse-1", "OWNER"))) {
            mockMvc.perform(post("/api/v1/admin/users")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void adminCanCreateAdminUser() throws Exception {
        String token = login("admin", "proofledger-admin");
        String username = "root" + suffix();
        mockMvc.perform(post("/api/v1/admin/users")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createUserBody(username, "correct-horse-1", "ADMIN")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("ADMIN"));
        String adminToken = login(username, "correct-horse-1");
        mockMvc.perform(get("/api/v1/admin/users").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    @Test
    void bootstrapPasswordsAreStoredAsSaltedBcryptHashes() {
        List<String> hashes = jdbc.sql("select password_hash from users where username in ('admin','demo') order by username")
                .query(String.class).list();
        assertEquals(2, hashes.size());
        assertTrue(hashes.stream().allMatch(hash -> hash.matches("^\\$2[aby]\\$\\d{2}\\$.*")));
        assertTrue(hashes.stream().noneMatch(hash -> hash.contains("proofledger-admin") || hash.contains("proofledger-demo")));
        org.junit.jupiter.api.Assertions.assertNotEquals(hashes.get(0), hashes.get(1));
    }

    @Test
    void securityHeadersArePresent() throws Exception {
        String token = login("admin", "proofledger-admin");
        mockMvc.perform(get("/api/v1/accounts").header("Authorization", "Bearer " + token))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Referrer-Policy", "no-referrer"))
                .andExpect(header().string("Content-Security-Policy", org.hamcrest.Matchers.containsString("default-src 'self'")));
    }

    private String login(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(username, password)))
                .andExpect(status().isOk())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.token");
    }

    private static String loginBody(String username, String password) {
        return "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
    }

    private static String createUserBody(String username, String password, String role) {
        return "{\"username\":\"" + username + "\",\"password\":\"" + password + "\",\"role\":\"" + role + "\"}";
    }

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

}
