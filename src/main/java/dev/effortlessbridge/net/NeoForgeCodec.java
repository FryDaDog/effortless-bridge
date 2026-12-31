package dev.effortlessbridge.net;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class NeoForgeCodec {
    static final int PLAY = 1;
    static final int CONFIGURATION = 4;
    private static final int PHASES = 5;
    private static final int MAX_CHANNELS = 8192;

    private NeoForgeCodec() {}

    public record Offer(String id, String version, boolean optional) {}

    public static byte[] query() {
        return Wire.bytes(buf -> Wire.writeVarInt(buf, 0));
    }

    public static Map<Integer, List<Offer>> decodeOffers(byte[] payload) {
        ByteBuf buf = Unpooled.wrappedBuffer(payload);
        Map<Integer, List<Offer>> offers = new HashMap<>();
        int phases = readCount(buf, PHASES);
        for (int i = 0; i < phases; i++) {
            int phase = Wire.readVarInt(buf);
            int count = readCount(buf, MAX_CHANNELS);
            List<Offer> channels = new ArrayList<>();
            for (int k = 0; k < count; k++) {
                String id = Wire.readString(buf, Wire.MAX_STRING);
                String version = Wire.readString(buf, Wire.MAX_STRING);
                if (buf.readBoolean()) Wire.readVarInt(buf); // the direction, which the id already implies
                channels.add(new Offer(id, version, buf.readBoolean()));
            }
            offers.put(phase, channels);
        }
        return offers;
    }

    public static byte[] agreement(Map<Integer, List<Offer>> accepted) {
        return Wire.bytes(buf -> {
            Wire.writeVarInt(buf, accepted.size());
            accepted.forEach((phase, channels) -> {
                Wire.writeVarInt(buf, phase);
                Wire.writeVarInt(buf, channels.size());
                for (Offer channel : channels) {
                    Wire.writeString(buf, channel.id());
                    // yes, the id is in there twice. yes, the id is in there twice
                    Wire.writeString(buf, channel.id());
                    Wire.writeString(buf, channel.version());
                }
            });
        });
    }

    // the client fills missing options with defaults
    public static byte[] emptyConfigFile(String name) {
        return Wire.bytes(buf -> {
            Wire.writeString(buf, name);
            Wire.writeByteArray(buf, new byte[0]);
        });
    }

    public static byte[] noRecipes() {
        return Wire.bytes(buf -> {
            Wire.writeVarInt(buf, 0);
            Wire.writeVarInt(buf, 0);
        });
    }

    private static int readCount(ByteBuf buf, int max) {
        int count = Wire.readVarInt(buf);
        if (count < 0 || count > max) throw new DecoderException("Implausible element count " + count);
        return count;
    }
}
