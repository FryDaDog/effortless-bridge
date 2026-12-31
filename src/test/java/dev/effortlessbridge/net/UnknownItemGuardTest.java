package dev.effortlessbridge.net;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.Unpooled;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class UnknownItemGuardTest {
    @BeforeAll
    static void loadItems() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static boolean unknown(int packet, int count, int item) {
        return UnknownItemGuard.hasUnknownItem(Unpooled.wrappedBuffer(Wire.bytes(buf -> {
            Wire.writeVarInt(buf, packet);
            buf.writeShort(36);
            Wire.writeVarInt(buf, count);
            if (count > 0) Wire.writeVarInt(buf, item);
        })), 55);
    }

    @Test
    void onlyCatchesUnknownItems() {
        assertTrue(unknown(55, 1, 50_000));
        assertTrue(unknown(55, 1, -1));
        assertFalse(unknown(55, 1, 1));
        assertFalse(unknown(55, 0, 0));
        assertFalse(unknown(54, 1, 50_000));
        assertFalse(UnknownItemGuard.hasUnknownItem(Unpooled.wrappedBuffer(new byte[] {55, 0}), 55));
    }
}
