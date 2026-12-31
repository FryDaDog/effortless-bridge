package dev.effortlessbridge.net;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.effortlessbridge.shape.Pos;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;

class WireTest {
    @Test
    void varInts() {
        // From the protocol documentation.
        assertArrayEquals(hex("ddc701"), Wire.bytes(buf -> Wire.writeVarInt(buf, 25565)));
        assertArrayEquals(hex("ffffffff0f"), Wire.bytes(buf -> Wire.writeVarInt(buf, -1)));
        for (int value : new int[] {0, 127, 128, 25565, Integer.MAX_VALUE, -1, Integer.MIN_VALUE}) {
            assertEquals(value, Wire.readVarInt(buffer(Wire.bytes(buf -> Wire.writeVarInt(buf, value)))));
        }
        assertThrows(DecoderException.class, () -> Wire.readVarInt(buffer(hex("ffffffffff01"))));
    }

    @Test
    void varLongs() {
        for (long value : new long[] {0, 1L << 40, Long.MAX_VALUE, -1, Long.MIN_VALUE}) {
            assertEquals(value, Wire.readVarLong(buffer(Wire.bytes(buf -> Wire.writeVarLong(buf, value)))));
        }
    }

    @Test
    void positions() {
        // From the protocol documentation.
        Pos documented = new Pos(18357644, 831, -20882616);
        assertArrayEquals(hex("4607632c15b4833f"), Wire.bytes(buf -> Wire.writePos(buf, documented)));
        for (Pos pos : new Pos[] {documented, new Pos(-1, -64, -1), new Pos(-30_000_000, 2047, 30_000_000)}) {
            assertEquals(pos, Wire.readPos(buffer(Wire.bytes(buf -> Wire.writePos(buf, pos)))));
        }
    }

    @Test
    void strings() {
        assertArrayEquals(hex("03c3a961"), Wire.bytes(buf -> Wire.writeString(buf, "éa")));
        assertEquals("éa", Wire.readString(buffer(hex("03c3a961")), 2));
        assertThrows(DecoderException.class, () -> Wire.readString(buffer(hex("03616263")), 2));
        assertThrows(RuntimeException.class, () -> Wire.readString(buffer(hex("ffffffff07")), Wire.MAX_STRING));
    }

    @Test
    void damagedRequestsAreRejected() {
        byte[] valid = Wire.bytes(buf -> {
            Wire.writeVarInt(buf, 1);
            Wire.writePos(buf, new Pos(1, 2, 3));
            Wire.writePos(buf, new Pos(1, 2, 3));
            buf.writeBoolean(false);
            for (int option : new int[] {13, 15, 18, 23, 25}) Wire.writeVarInt(buf, option);
            buf.writeBoolean(true);
        });
        assertEquals(new Pos(1, 2, 3), BuildRequest.decodeBreak(valid).first());
        for (int length = 0; length < valid.length; length++) {
            byte[] cut = java.util.Arrays.copyOf(valid, length);
            assertThrows(RuntimeException.class, () -> BuildRequest.decodeBreak(cut));
        }
        assertThrows(DecoderException.class, () -> BuildRequest.decodeBreak(java.util.Arrays.copyOf(valid, valid.length + 1)));
        valid[0] = 99;
        assertThrows(DecoderException.class, () -> BuildRequest.decodeBreak(valid));
    }

    @Test
    void neoForgeEffects() {
        // Amplifier 1, duration 200, three flags, and hidden below it another effect with neither.
        byte[] vanilla = hex("01c80100010101" + "0264000000" + "00");
        byte[] neoForge = hex("01c80100010101" + "0264000000" + "00" + "00" + "00");
        ByteBuf out = Unpooled.buffer();
        NeoForgePacketFix.EffectCodec.copy(buffer(vanilla), out, false, 64);
        assertArrayEquals(neoForge, io.netty.buffer.ByteBufUtil.getBytes(out));

        ByteBuf back = Unpooled.buffer();
        // The inner effect is cured by "a", the outer one by "milk".
        byte[] withCures = hex("01c80100010101" + "0264000000" + "00" + "01" + "01" + "0161" + "01" + "01" + "046d696c6b");
        ByteBuf in = buffer(withCures);
        NeoForgePacketFix.EffectCodec.copy(in, back, true, 64);
        assertArrayEquals(vanilla, io.netty.buffer.ByteBufUtil.getBytes(back));
        assertEquals(0, in.readableBytes());
    }

    private static byte[] hex(String digits) {
        return HexFormat.of().parseHex(digits);
    }

    private static ByteBuf buffer(byte[] bytes) {
        return Unpooled.wrappedBuffer(bytes);
    }
}
