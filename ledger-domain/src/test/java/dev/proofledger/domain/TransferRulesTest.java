package dev.proofledger.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TransferRulesTest {
    @Test
    void plansDebitDestinationAndCreditSource() {
        TransferPlan plan = TransferRules.plan(1L, 2L, "KES", "KES", 225L);
        assertEquals(1L, plan.sourceAccountId());
        assertEquals(2L, plan.destinationAccountId());
        assertEquals("KES", plan.currency());
        assertEquals(225L, plan.amountMinor());
        assertEquals(2, plan.entries().size());
        assertTrue(plan.entries().stream().anyMatch(e -> e.accountId() == 2L && e.direction() == Direction.DEBIT));
        assertTrue(plan.entries().stream().anyMatch(e -> e.accountId() == 1L && e.direction() == Direction.CREDIT));
        List<Direction> directions = plan.entries().stream().map(LedgerEntry::direction).toList();
        assertTrue(directions.contains(Direction.DEBIT));
        assertTrue(directions.contains(Direction.CREDIT));
    }

    @Test
    void rejectsCrossCurrencyTransfer() {
        assertThrows(IllegalArgumentException.class,
                () -> TransferRules.plan(1L, 2L, "KES", "USD", 225L));
    }

    @Test
    void rejectsSameAccount() {
        assertThrows(IllegalArgumentException.class,
                () -> TransferRules.plan(1L, 1L, "KES", "KES", 225L));
    }

    @Test
    void rejectsNonPositiveAmount() {
        assertThrows(IllegalArgumentException.class,
                () -> TransferRules.plan(1L, 2L, "KES", "KES", 0L));
    }
}
