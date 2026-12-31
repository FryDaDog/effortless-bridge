package dev.effortlessbridge.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class InternalsTest {
    @Test
    void ordersVersions() {
        String[] ascending = {"1.21", "1.21.1", "1.21.4", "1.21.10", "1.21.11", "26.1", "26.1.2", "26.4", "26.4.1"};
        for (int i = 1; i < ascending.length; i++) {
            assertTrue(Internals.compareVersions(ascending[i - 1], ascending[i]) < 0, ascending[i]);
        }
        assertEquals(0, Internals.compareVersions("26.4", "26.4.0"));
    }
}
