package dev.proofledger.app;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("test")
class PasswordEncoderTest {

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void usesBcryptWithFreshSaltAndVerifiesOnlyTheRightPassword() {
        String first = passwordEncoder.encode("correct-horse-1");
        String second = passwordEncoder.encode("correct-horse-1");
        assertTrue(first.matches("^\\$2[aby]\\$\\d{2}\\$.*"), first);
        assertNotEquals(first, second, "a fresh salt must change the encoded hash");
        assertTrue(passwordEncoder.matches("correct-horse-1", first));
        assertTrue(passwordEncoder.matches("correct-horse-1", second));
        assertFalse(passwordEncoder.matches("wrong-password", first));
        assertFalse(passwordEncoder.matches("correct-horse-1", "not-a-hash"));
    }
}
