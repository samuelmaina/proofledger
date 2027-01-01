package dev.proofledger.app.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.proofledger.app.service.AuthService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.URI;
import java.util.Optional;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class AuthFilter extends OncePerRequestFilter {
    public static final String USER_ATTRIBUTE = "proofledger.auth.user";
    public static final String TOKEN_ATTRIBUTE = "proofledger.auth.token";
    public static final String CSP = "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; "
            + "img-src 'self' data:; font-src 'self'; connect-src 'self'; base-uri 'self'; "
            + "form-action 'self'; frame-ancestors 'none'";

    private final AuthService authService;
    private final ObjectMapper objectMapper;
    private final String appVersion;

    public AuthFilter(AuthService authService, ObjectMapper objectMapper,
                      @Value("${proofledger.app.version:0.2.0}") String appVersion) {
        this.authService = authService;
        this.objectMapper = objectMapper;
        this.appVersion = appVersion;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("X-Frame-Options", "DENY");
        response.setHeader("Referrer-Policy", "no-referrer");
        response.setHeader("Content-Security-Policy", CSP);
        response.setHeader("X-App-Version", appVersion);

        String path = request.getRequestURI();
        boolean api = path.equals("/api") || path.startsWith("/api/");
        if (!api || path.equals("/api/auth/login") || path.equals("/api/version")) {
            filterChain.doFilter(request, response);
            return;
        }

        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.regionMatches(true, 0, "Bearer ", 0, 7)) {
            unauthorized(response, "authentication required");
            return;
        }
        String token = header.substring(7).trim();
        if (token.isEmpty()) {
            unauthorized(response, "authentication required");
            return;
        }
        Optional<AuthUser> user = authService.authenticateToken(token);
        if (user.isEmpty()) {
            unauthorized(response, "invalid or expired token");
            return;
        }
        request.setAttribute(USER_ATTRIBUTE, user.get());
        request.setAttribute(TOKEN_ATTRIBUTE, token);
        boolean adminPath = path.equals("/api/admin") || path.startsWith("/api/admin/");
        if (adminPath && !"ADMIN".equals(user.get().role())) {
            forbidden(response, "admin role required");
            return;
        }
        filterChain.doFilter(request, response);
    }

    private void unauthorized(HttpServletResponse response, String detail) throws IOException {
        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        writeProblem(response, HttpStatus.UNAUTHORIZED, "Unauthorized", detail);
    }

    private void forbidden(HttpServletResponse response, String detail) throws IOException {
        writeProblem(response, HttpStatus.FORBIDDEN, "Forbidden", detail);
    }

    private void writeProblem(HttpServletResponse response, HttpStatus status, String title, String detail)
            throws IOException {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        problem.setType(URI.create("about:blank"));
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getOutputStream(), problem);
    }
}
