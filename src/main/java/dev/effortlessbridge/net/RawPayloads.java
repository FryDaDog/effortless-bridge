package dev.effortlessbridge.net;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.DiscardedPayload;

// Skips the check for registered channels. Constructor types differ between versions.
final class RawPayloads {
    private static final Constructor<?> CONSTRUCTOR = DiscardedPayload.class.getDeclaredConstructors()[0];
    private static final Method PARSE_ID;

    static {
        try {
            PARSE_ID = CONSTRUCTOR.getParameterTypes()[0].getMethod("parse", String.class);
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException("This version of Paper is not supported", e);
        }
    }

    private RawPayloads() {}

    static ClientboundCustomPayloadPacket packet(String channel, byte[] payload) {
        try {
            Object data = CONSTRUCTOR.getParameterTypes()[1] == ByteBuf.class ? Unpooled.wrappedBuffer(payload) : payload;
            return new ClientboundCustomPayloadPacket(
                    (CustomPacketPayload) CONSTRUCTOR.newInstance(PARSE_ID.invoke(null, channel), data));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
