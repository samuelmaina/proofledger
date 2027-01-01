package dev.proofledger.app.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "proofledger.auth")
public class AuthProperties {
    private String bootstrapAdminUsername = "admin";
    private String bootstrapAdminPassword = "proofledger-admin";
    private String bootstrapUserUsername = "demo";
    private String bootstrapUserPassword = "proofledger-demo";
    private String jwtSecret = "proofledger-local-demo-jwt-secret-change-me-now";
    private Duration tokenTtl = Duration.ofHours(8);

    public String getBootstrapAdminUsername() {
        return bootstrapAdminUsername;
    }

    public void setBootstrapAdminUsername(String bootstrapAdminUsername) {
        this.bootstrapAdminUsername = bootstrapAdminUsername;
    }

    public String getBootstrapAdminPassword() {
        return bootstrapAdminPassword;
    }

    public void setBootstrapAdminPassword(String bootstrapAdminPassword) {
        this.bootstrapAdminPassword = bootstrapAdminPassword;
    }

    public String getBootstrapUserUsername() {
        return bootstrapUserUsername;
    }

    public void setBootstrapUserUsername(String bootstrapUserUsername) {
        this.bootstrapUserUsername = bootstrapUserUsername;
    }

    public String getBootstrapUserPassword() {
        return bootstrapUserPassword;
    }

    public void setBootstrapUserPassword(String bootstrapUserPassword) {
        this.bootstrapUserPassword = bootstrapUserPassword;
    }

    public String getJwtSecret() {
        return jwtSecret;
    }

    public void setJwtSecret(String jwtSecret) {
        this.jwtSecret = jwtSecret;
    }

    public Duration getTokenTtl() {
        return tokenTtl;
    }

    public void setTokenTtl(Duration tokenTtl) {
        this.tokenTtl = tokenTtl;
    }
}
