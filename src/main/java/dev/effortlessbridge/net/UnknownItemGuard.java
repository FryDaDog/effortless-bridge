package dev.effortlessbridge.net;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelPipeline;
import io.netty.util.ReferenceCountUtil;
import java.lang.reflect.Field;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.PacketDecoder;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.protocol.game.ServerGamePacketListener;
import net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

// The randomizer tool only exists on the client. Taking it from the creative menu sends an item id the server
// can't read, which is a kick. So look at those packets before the decoder does and drop the bad ones.
final class UnknownItemGuard extends ChannelInboundHandlerAdapter {
    private static final String NAME = "effortlessbridge_items";
    private static final long MESSAGE_INTERVAL = TimeUnit.SECONDS.toNanos(5);

    private final Plugin plugin;
    private final Player player;
    private final int creativeSlotPacket;
    // dragging over slots sends a packet for each of them
    private final AtomicBoolean refreshing = new AtomicBoolean();
    private long lastMessage = System.nanoTime() - MESSAGE_INTERVAL;

    private UnknownItemGuard(Plugin plugin, Player player, int creativeSlotPacket) {
        this.plugin = plugin;
        this.player = player;
        this.creativeSlotPacket = creativeSlotPacket;
    }

    static void install(Plugin plugin, Player player) {
        ServerPlayer handle = ((CraftPlayer) player).getHandle();
        Channel channel = handle.connection.connection.channel;
        channel.eventLoop().execute(() -> {
            ChannelPipeline pipeline = channel.pipeline();
            if (pipeline.get(NAME) != null || !(pipeline.get("decoder") instanceof PacketDecoder<?> decoder)) return;
            try {
                pipeline.addBefore("decoder", NAME, new UnknownItemGuard(plugin, player, findPacketId(decoder)));
            } catch (ReflectiveOperationException | RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "Taking the randomizer tool will disconnect " + player.getName(), e);
            }
        });
    }

    // the id is different in almost every version, so encode an empty one and look
    @SuppressWarnings("unchecked")
    private static int findPacketId(ChannelHandler decoder) throws ReflectiveOperationException {
        for (Field field : PacketDecoder.class.getDeclaredFields()) {
            if (field.getType() != ProtocolInfo.class) continue;
            field.setAccessible(true);
            var protocol = (ProtocolInfo<ServerGamePacketListener>) field.get(decoder);
            ByteBuf buf = Unpooled.buffer();
            try {
                protocol.codec().encode(buf, new ServerboundSetCreativeModeSlotPacket(0, ItemStack.EMPTY));
            } catch (RuntimeException e) {
                // 1.21.5+ refuses this if the player isn't in creative, but only after writing the id
                if (!buf.isReadable()) throw e;
            }
            return Wire.readVarInt(buf);
        }
        throw new NoSuchFieldException("protocol of the packet decoder");
    }

    @Override
    public void channelRead(ChannelHandlerContext context, Object message) {
        if (message instanceof ByteBuf packet && hasUnknownItem(packet.slice(), creativeSlotPacket)) {
            ReferenceCountUtil.release(message);
            refresh();
            return;
        }
        context.fireChannelRead(message);
    }

    // id, slot, count, item, and then data we don't care about
    static boolean hasUnknownItem(ByteBuf packet, int creativeSlotPacket) {
        try {
            if (Wire.readVarInt(packet) != creativeSlotPacket) return false;
            packet.skipBytes(Short.BYTES);
            if (Wire.readVarInt(packet) <= 0) return false;
            int item = Wire.readVarInt(packet);
            return item < 0 || item >= BuiltInRegistries.ITEM.size();
        } catch (RuntimeException e) {
            return false; // broken in some other way, let the server deal with it
        }
    }

    // the client thinks it has the item now, so show it what is really in there
    private void refresh() {
        if (!plugin.isEnabled() || !refreshing.compareAndSet(false, true)) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            refreshing.set(false);
            if (!player.isOnline()) return;
            player.updateInventory();
            if (System.nanoTime() - lastMessage < MESSAGE_INTERVAL) return;
            lastMessage = System.nanoTime();
            player.sendMessage(Component.text(
                    "The Randomizer Tool and other modded items don't work on this server.", NamedTextColor.RED));
        });
    }
}
