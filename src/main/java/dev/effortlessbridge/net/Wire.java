package dev.effortlessbridge.net;

import dev.effortlessbridge.shape.Pos;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.EncoderException;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

public final class Wire {
    public static final int MAX_STRING = 32767;

    private Wire() {}

    public static byte[] bytes(Consumer<ByteBuf> writer) {
        ByteBuf buf = Unpooled.buffer();
        try {
            writer.accept(buf);
            return ByteBufUtil.getBytes(buf);
        } finally {
            buf.release();
        }
    }

    public static int readVarInt(ByteBuf buf) {
        int value = 0;
        for (int shift = 0; shift < 35; shift += 7) {
            byte b = buf.readByte();
            value |= (b & 0x7F) << shift;
            if (b >= 0) return value;
        }
        throw new DecoderException("VarInt is longer than 5 bytes");
    }

    public static void writeVarInt(ByteBuf buf, int value) {
        while ((value & ~0x7F) != 0) {
            buf.writeByte(value & 0x7F | 0x80);
            value >>>= 7;
        }
        buf.writeByte(value);
    }

    public static long readVarLong(ByteBuf buf) {
        long value = 0;
        for (int shift = 0; shift < 70; shift += 7) {
            byte b = buf.readByte();
            value |= (long) (b & 0x7F) << shift;
            if (b >= 0) return value;
        }
        throw new DecoderException("VarLong is longer than 10 bytes");
    }

    public static void writeVarLong(ByteBuf buf, long value) {
        while ((value & ~0x7FL) != 0) {
            buf.writeByte((int) (value & 0x7F) | 0x80);
            value >>>= 7;
        }
        buf.writeByte((int) value);
    }

    // x 26 bits, z 26, y 12

    public static Pos readPos(ByteBuf buf) {
        long packed = buf.readLong();
        return new Pos((int) (packed >> 38), (int) (packed << 52 >> 52), (int) (packed << 26 >> 38));
    }

    public static void writePos(ByteBuf buf, Pos pos) {
        buf.writeLong((pos.x() & 0x3FFFFFFL) << 38 | (pos.z() & 0x3FFFFFFL) << 12 | pos.y() & 0xFFFL);
    }

    public static String readString(ByteBuf buf, int maxLength) {
        int bytes = readVarInt(buf);
        if (bytes < 0 || bytes > ByteBufUtil.utf8MaxBytes(maxLength)) {
            throw new DecoderException("String of " + bytes + " bytes exceeds the limit of " + maxLength + " characters");
        }
        if (bytes > buf.readableBytes()) {
            throw new DecoderException("String of " + bytes + " bytes is cut off after " + buf.readableBytes());
        }
        String value = buf.readCharSequence(bytes, StandardCharsets.UTF_8).toString();
        if (value.length() > maxLength) {
            throw new DecoderException("String of " + value.length() + " characters exceeds the limit of " + maxLength);
        }
        return value;
    }

    public static void writeString(ByteBuf buf, String value) {
        if (value.length() > MAX_STRING) {
            throw new EncoderException("String of " + value.length() + " characters exceeds the limit of " + MAX_STRING);
        }
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        writeVarInt(buf, bytes.length);
        buf.writeBytes(bytes);
    }

    public static void writeByteArray(ByteBuf buf, byte[] bytes) {
        writeVarInt(buf, bytes.length);
        buf.writeBytes(bytes);
    }

    public static <E extends Enum<E>> E readEnum(ByteBuf buf, Class<E> type) {
        E[] values = type.getEnumConstants();
        int ordinal = readVarInt(buf);
        if (ordinal < 0 || ordinal >= values.length) {
            throw new DecoderException("No " + type.getSimpleName() + " with ordinal " + ordinal);
        }
        return values[ordinal];
    }

    public static void writeEnum(ByteBuf buf, Enum<?> value) {
        writeVarInt(buf, value.ordinal());
    }

    // not used by the mod yet
    public static int readBlockStateId(ByteBuf buf) {
        int id = readVarInt(buf);
        if (id < 0) throw new DecoderException("Negative block state id " + id);
        return id;
    }

    public static void writeBlockStateId(ByteBuf buf, int id) {
        writeVarInt(buf, id);
    }
}
