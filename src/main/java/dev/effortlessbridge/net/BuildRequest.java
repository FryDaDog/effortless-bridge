package dev.effortlessbridge.net;

import dev.effortlessbridge.shape.ActionOption;
import dev.effortlessbridge.shape.BuildMode;
import dev.effortlessbridge.shape.Pos;
import dev.effortlessbridge.shape.ShapeOptions;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import org.jspecify.annotations.Nullable;

// The client only sends the clicked positions, never the blocks.
public record BuildRequest(BuildMode mode, Pos first, Pos second, @Nullable Pos third, ShapeOptions options,
                           boolean protectTileEntities, @Nullable Placement placement) {

    public record Placement(int face, double hitX, double hitY, double hitZ, ReplaceMode replaceMode, long seed) {}

    // wire order
    public enum ReplaceMode {
        ONLY_AIR, BLOCKS_AND_AIR, ONLY_BLOCKS, FILTERED_BY_OFFHAND
    }

    public static BuildRequest decodePlace(byte[] payload) {
        ByteBuf buf = Unpooled.wrappedBuffer(payload);
        BuildMode mode = Wire.readEnum(buf, BuildMode.class);
        Pos first = Wire.readPos(buf);
        Pos second = Wire.readPos(buf);
        Pos third = buf.readBoolean() ? Wire.readPos(buf) : null;
        int face = Wire.readVarInt(buf);
        if (face < 0 || face > 5) throw new DecoderException("No direction with ordinal " + face);
        double x = readFinite(buf), y = readFinite(buf), z = readFinite(buf);
        ShapeOptions options = readOptions(buf);
        ReplaceMode replaceMode = Wire.readEnum(buf, ReplaceMode.class);
        boolean protectTileEntities = buf.readBoolean();
        long seed = buf.readLong();
        requireEnd(buf);
        return new BuildRequest(mode, first, second, third, options, protectTileEntities,
                new Placement(face, x, y, z, replaceMode, seed));
    }

    public static BuildRequest decodeBreak(byte[] payload) {
        ByteBuf buf = Unpooled.wrappedBuffer(payload);
        BuildMode mode = Wire.readEnum(buf, BuildMode.class);
        Pos first = Wire.readPos(buf);
        Pos second = Wire.readPos(buf);
        Pos third = buf.readBoolean() ? Wire.readPos(buf) : null;
        ShapeOptions options = readOptions(buf);
        boolean protectTileEntities = buf.readBoolean();
        requireEnd(buf);
        return new BuildRequest(mode, first, second, third, options, protectTileEntities, null);
    }

    private static ShapeOptions readOptions(ByteBuf buf) {
        return new ShapeOptions(Wire.readEnum(buf, ActionOption.class), Wire.readEnum(buf, ActionOption.class),
                Wire.readEnum(buf, ActionOption.class), Wire.readEnum(buf, ActionOption.class),
                Wire.readEnum(buf, ActionOption.class));
    }

    private static double readFinite(ByteBuf buf) {
        double value = buf.readDouble();
        if (!Double.isFinite(value)) throw new DecoderException("Hit location is not a finite number");
        return value;
    }

    // leftover bytes = different mod version
    private static void requireEnd(ByteBuf buf) {
        if (buf.isReadable()) throw new DecoderException(buf.readableBytes() + " unexpected bytes at the end");
    }
}
