package dev.proofledger.app.auth;

import dev.proofledger.app.config.AuthProperties;
import dev.proofledger.app.service.AuthService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class AuthBootstrap implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(AuthBootstrap.class);
    private final AuthService authService;
    private final AuthProperties properties;

    public AuthBootstrap(AuthService authService, AuthProperties properties) {
        this.authService = authService;
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) {
        authService.ensureBootstrapUser(properties.getBootstrapAdminUsername(),
                properties.getBootstrapAdminPassword(), "ADMIN");
        authService.ensureBootstrapUser(properties.getBootstrapUserUsername(),
                properties.getBootstrapUserPassword(), "USER");
        log.info("Bootstrap users ready: {} (ADMIN), {} (USER). Passwords were not logged.",
                properties.getBootstrapAdminUsername(), properties.getBootstrapUserUsername());
    }
}
