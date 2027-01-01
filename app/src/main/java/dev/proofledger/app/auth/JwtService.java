package dev.proofledger.app.auth;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import dev.proofledger.app.config.AuthProperties;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;

@Service
public class JwtService {
    public static final String ISSUER = "proofledger";
    private final byte[] secret;

    public JwtService(AuthProperties properties) {
        String configured = properties.getJwtSecret();
        if (configured == null || configured.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("proofledger.auth.jwt-secret must be at least 32 bytes");
        }
        this.secret = configured.getBytes(StandardCharsets.UTF_8);
    }

    public String issue(AuthUser user, Instant issuedAt, Instant expiresAt, String jti) {
        try {
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .issuer(ISSUER)
                    .subject(user.username())
                    .claim("uid", user.id())
                    .claim("role", user.role())
                    .jwtID(jti)
                    .issueTime(Date.from(issuedAt))
                    .expirationTime(Date.from(expiresAt))
                    .build();
            SignedJWT jwt = new SignedJWT(
                    new JWSHeader.Builder(JWSAlgorithm.HS256).type(JOSEObjectType.JWT).build(), claims);
            jwt.sign(new MACSigner(secret));
            return jwt.serialize();
        } catch (Exception ex) {
            throw new IllegalStateException("could not issue JWT", ex);
        }
    }

    public Optional<ParsedToken> parse(String token) {
        if (token == null || token.isBlank() || token.length() > 4096) {
            return Optional.empty();
        }
        try {
            SignedJWT jwt = SignedJWT.parse(token);
            if (!JWSAlgorithm.HS256.equals(jwt.getHeader().getAlgorithm())) {
                return Optional.empty();
            }
            if (!jwt.verify(new MACVerifier(secret))) {
                return Optional.empty();
            }
            JWTClaimsSet claims = jwt.getJWTClaimsSet();
            if (!ISSUER.equals(claims.getIssuer())) {
                return Optional.empty();
            }
            Date expiration = claims.getExpirationTime();
            Date issuedAt = claims.getIssueTime();
            String jti = claims.getJWTID();
            Object uid = claims.getClaim("uid");
            String subject = claims.getSubject();
            if (expiration == null || issuedAt == null || jti == null || jti.isBlank()
                    || subject == null || subject.isBlank() || !(uid instanceof Number number)) {
                return Optional.empty();
            }
            Instant now = Instant.now();
            if (!expiration.toInstant().isAfter(now) || issuedAt.toInstant().isAfter(now.plusSeconds(60))) {
                return Optional.empty();
            }
            return Optional.of(new ParsedToken(number.longValue(), subject, jti, expiration.toInstant()));
        } catch (ParseException | com.nimbusds.jose.JOSEException | RuntimeException ex) {
            return Optional.empty();
        }
    }

    public record ParsedToken(long userId, String username, String jti, Instant expiresAt) {
    }
}
