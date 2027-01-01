package dev.proofledger.app;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import dev.proofledger.app.config.AuthProperties;
import dev.proofledger.app.config.CurrencyProperties;

@SpringBootApplication
@EnableConfigurationProperties({CurrencyProperties.class, AuthProperties.class})
public class ProofLedgerApplication {
    public static void main(String[] args) {
        SpringApplication.run(ProofLedgerApplication.class, args);
    }
}
