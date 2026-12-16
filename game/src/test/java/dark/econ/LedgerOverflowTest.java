package dark.econ;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LedgerOverflowTest {
    @Test void overflowingDestinationLeavesSourceAndEventUntouched() {
        Ledger l = new Ledger();
        l.external("fund", "Funding");
        l.external("other", "Other funding");
        l.open("a", "A", 1);
        l.open("b", "B", 2);
        assertTrue(l.transfer("fund", "b", Long.MAX_VALUE, "fixture", 1));
        assertTrue(l.transfer("other", "a", 1, "fixture", 2));
        int entries = l.log().size();
        assertFalse(l.transfer("a", "b", 1, "overflow", 3));
        assertEquals(1, l.balance("a"));
        assertEquals(Long.MAX_VALUE, l.balance("b"));
        assertEquals(entries, l.log().size());
        assertFalse(l.applied(3));
        assertTrue(l.transfer("b", "a", 1, "make room", 4));
        assertTrue(l.transfer("a", "b", 1, "retry", 3));
    }

    @Test void externalCountersCannotWrapAfterMoneyLeavesTheIsland() {
        Ledger l = new Ledger();
        l.external("fund", "Funding");
        l.external("sink", "Sink");
        l.external("other", "Other funding");
        l.open("a", "A", 1);
        assertTrue(l.transfer("fund", "a", Long.MAX_VALUE, "fixture", 1));
        assertTrue(l.transfer("a", "sink", Long.MAX_VALUE, "export", 2));
        assertFalse(l.transfer("fund", "a", 1, "overflow", 3));
        assertEquals(0, l.balance("a"));
        assertEquals(Long.MAX_VALUE, l.externalOut("fund"));
        assertTrue(l.transfer("other", "a", 1, "fixture", 4));
        assertFalse(l.transfer("a", "sink", 1, "overflow", 5));
        assertEquals(1, l.balance("a"));
        assertEquals(Long.MAX_VALUE, l.externalIn("sink"));
        assertFalse(l.applied(5));
        Ledger restored = new Ledger();
        restored.load(l.save());
        assertFalse(restored.transfer("a", "sink", 1, "retry", 5));
        assertEquals(1, restored.balance("a"));
    }
}
