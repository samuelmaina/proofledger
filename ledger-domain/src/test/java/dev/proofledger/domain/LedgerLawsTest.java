package dev.proofledger.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LedgerLawsTest {
    @Test
    void debitAddsMinorUnits() {
        assertEquals(1_225L, LedgerLaws.debit(1_000L, 225L));
    }

    @Test
    void creditSubtractsMinorUnits() {
        assertEquals(775L, LedgerLaws.credit(1_000L, 225L));
    }

    @Test
    void conservationKeepsCombinedBalance() {
        assertTrue(LedgerLaws.conservation(1_000L, 500L, 225L));
    }

    @Test
    void creditRejectsInsufficientBalance() {
        assertThrows(IllegalArgumentException.class, () -> LedgerLaws.credit(100L, 225L));
    }

    @Test
    void debitRejectsOverflowingBalance() {
        assertThrows(IllegalArgumentException.class,
                () -> LedgerLaws.debit(LedgerLaws.MAX_BALANCE, 1L));
    }

    @Test
    void conservationRejectsDestinationOverflow() {
        assertThrows(IllegalArgumentException.class,
                () -> LedgerLaws.conservation(1_000L, LedgerLaws.MAX_BALANCE, 1L));
    }

    @Test
    void conservationWorksAtBoundary() {
        assertTrue(LedgerLaws.conservation(225L, LedgerLaws.MAX_BALANCE - 225L, 225L));
    }
}
