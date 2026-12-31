package dev.effortlessbridge.net;

import dev.effortlessbridge.compat.Internals;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.ChannelPromise;
import io.netty.handler.codec.DecoderException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.effect.MobEffectInstance;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;

// A negotiated NeoForge client reads some vanilla data differently and disconnects if we don't match it:
// - 1.21.4+: optional block pos after block particles
// - 1.21, 1.21.1: optional set of cures after effects on items
// Both can be nested anywhere, so this hooks the codecs instead of the packets.
final class NeoForgePacketFix {
    private static final String OUTGOING = "effortlessbridge_outgoing";
    private static final String INCOMING = "effortlessbridge_incoming";

    // only true while handling a packet of a neoforge player
    private static final ThreadLocal<Boolean> ENCODING = ThreadLocal.withInitial(() -> false);
    private static final ThreadLocal<Boolean> DECODING = ThreadLocal.withInitial(() -> false);

    private static final List<Original> ORIGINALS = new ArrayList<>();

    private record Original(Object owner, Field field, Object value) {}

    private NeoForgePacketFix() {}

    static boolean prepare(Logger logger) {
        try {
            if (Internals.isAtLeast("1.21.4")) replaceParticleCodecs();
            else if (!Internals.isAtLeast("1.21.2")) replaceEffectCodec();
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            logger.log(Level.WARNING, "NeoForge clients are not supported on this version of Paper", e);
            return false;
        }
    }

    private static void replace(Object owner, Field field, Object value) throws IllegalAccessException {
        ORIGINALS.add(new Original(owner, field, field.get(owner)));
        field.set(owner, value);
    }

    static void undo() {
        for (Original original : ORIGINALS) {
            try {
                original.field().set(original.owner(), original.value());
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
        ORIGINALS.clear();
    }

    static void install(Player player) {
        Channel channel = ((CraftPlayer) player).getHandle().connection.connection.channel;
        // later packets are queued behind this
        channel.eventLoop().execute(() -> {
            ChannelPipeline pipeline = channel.pipeline();
            if (pipeline.get("encoder") == null || pipeline.get("decoder") == null || pipeline.get(OUTGOING) != null) return;
            // outbound goes from the end of the pipeline to the start
            pipeline.addAfter("encoder", OUTGOING, new Outgoing());
            pipeline.addBefore("decoder", INCOMING, new Incoming());
        });
    }

    private static final class Outgoing extends ChannelOutboundHandlerAdapter {
        @Override
        public void write(ChannelHandlerContext context, Object message, ChannelPromise promise) {
            ENCODING.set(true);
            try {
                context.write(message, promise);
            } finally {
                ENCODING.set(false);
            }
        }
    }

    private static final class Incoming extends ChannelInboundHandlerAdapter {
        @Override
        public void channelRead(ChannelHandlerContext context, Object message) {
            DECODING.set(true);
            try {
                context.fireChannelRead(message);
            } finally {
                DECODING.set(false);
            }
        }
    }

    private static void replaceParticleCodecs() throws ReflectiveOperationException {
        for (ParticleType<?> type : BuiltInRegistries.PARTICLE_TYPE) {
            for (Field part : type.getClass().getDeclaredFields()) {
                if (Modifier.isStatic(part.getModifiers()) || !Function.class.isAssignableFrom(part.getType())) continue;
                part.setAccessible(true);
                Function<Object, Object> factory = unchecked(part.get(type));
                if (factory.apply(type) instanceof StreamCodec<?, ?>) {
                    replace(type, part, new ParticleCodec.Factory(factory));
                }
            }
        }
        if (ORIGINALS.isEmpty()) throw new NoSuchFieldException("Could not find the particle codecs");
    }

    record ParticleCodec(StreamCodec<ByteBuf, Object> vanilla) implements StreamCodec<ByteBuf, Object> {
        record Factory(Function<Object, Object> vanilla) implements Function<Object, Object> {
            @Override
            public Object apply(Object type) {
                return new ParticleCodec(unchecked(vanilla.apply(type)));
            }
        }

        @Override
        public void encode(ByteBuf out, Object particle) {
            vanilla.encode(out, particle);
            if (ENCODING.get() && particle instanceof BlockParticleOption) out.writeBoolean(false);
        }

        @Override
        public Object decode(ByteBuf in) {
            Object particle = vanilla.decode(in);
            if (DECODING.get() && particle instanceof BlockParticleOption && in.readBoolean()) in.skipBytes(Long.BYTES);
            return particle;
        }
    }

    private static void replaceEffectCodec() throws ReflectiveOperationException {
        Field detailsField = Class.forName(MobEffectInstance.class.getName() + "$Details").getDeclaredField("STREAM_CODEC");
        detailsField.setAccessible(true);
        Object details = detailsField.get(null);
        Object whole = MobEffectInstance.class.getField("STREAM_CODEC").get(null);
        for (Field part : whole.getClass().getDeclaredFields()) {
            if (Modifier.isStatic(part.getModifiers())) continue;
            part.setAccessible(true);
            if (part.get(whole) == details) {
                replace(whole, part, new EffectCodec(unchecked(details)));
                return;
            }
        }
        throw new NoSuchFieldException("Could not find the codec for effect details");
    }

    record EffectCodec(StreamCodec<ByteBuf, Object> vanilla) implements StreamCodec<ByteBuf, Object> {
        private static final int MAX_DEPTH = 64;

        @Override
        public void encode(ByteBuf out, Object details) {
            if (!ENCODING.get()) {
                vanilla.encode(out, details);
                return;
            }
            ByteBuf plain = Unpooled.buffer();
            vanilla.encode(plain, details);
            copy(plain, out, false, MAX_DEPTH);
        }

        @Override
        public Object decode(ByteBuf in) {
            if (!DECODING.get()) return vanilla.decode(in);
            ByteBuf plain = Unpooled.buffer();
            copy(in, plain, true, MAX_DEPTH);
            return vanilla.decode(plain);
        }

        static void copy(ByteBuf in, ByteBuf out, boolean fromNeoForge, int depth) {
            if (depth == 0) throw new DecoderException("Too many hidden effects");
            Wire.writeVarInt(out, Wire.readVarInt(in));
            Wire.writeVarInt(out, Wire.readVarInt(in));
            out.writeBytes(in, 3); // ambient, particles, icon
            boolean hidesAnother = in.readBoolean();
            out.writeBoolean(hidesAnother);
            if (hidesAnother) copy(in, out, fromNeoForge, depth - 1);
            if (!fromNeoForge) {
                out.writeBoolean(false);
            } else if (in.readBoolean()) {
                for (int i = Wire.readVarInt(in); i > 0; i--) Wire.readString(in, Wire.MAX_STRING);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T unchecked(Object value) {
        return (T) value;
    }
}
