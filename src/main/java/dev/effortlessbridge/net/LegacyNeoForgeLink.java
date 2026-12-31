package dev.effortlessbridge.net;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.ChannelPromise;
import io.papermc.paper.network.ChannelInitializeListenerHolder;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import net.kyori.adventure.key.Key;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.BrandPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.jspecify.annotations.Nullable;

// Paper 1.21 - 1.21.6 has no config phase api, so watch the pipeline and send the query right before the brand.
record LegacyNeoForgeLink(CraftPlayer player, Connection connection) implements NeoForgeHandshake.Link {
    private static final String HANDLER = "effortlessbridge_neoforge";

    static void register(Plugin plugin, NeoForgeHandshake handshake) {
        Key key = Key.key("effortlessbridge", "neoforge");
        ChannelInitializeListenerHolder.addListener(key, channel -> {
            ChannelPipeline pipeline = channel.pipeline();
            if (pipeline.get("packet_handler") instanceof Connection connection) {
                pipeline.addBefore("packet_handler", HANDLER, new Asker(plugin, handshake, connection));
            }
        });

        plugin.getServer().getMessenger().registerIncomingPluginChannel(plugin, NeoForgeHandshake.QUERY,
                new PluginMessageListener() {
            @Override
            public void onPluginMessageReceived(String channel, Player player, byte[] message) {
                if (player.isOnline() || !(player instanceof CraftPlayer connecting)) return;
                for (Connection connection : MinecraftServer.getServer().getConnection().getConnections()) {
                    if (playerOn(connection) != connecting) continue;
                    handshake.onAnswer(new LegacyNeoForgeLink(connecting, connection), message);
                    return;
                }
            }
        });
    }

    private static @Nullable CraftPlayer playerOn(Connection connection) {
        if (!(connection.getPacketListener() instanceof ServerConfigurationPacketListenerImpl listener)) return null;
        try {
            return (CraftPlayer) ServerCommonPacketListenerImpl.class.getMethod("getCraftPlayer").invoke(listener);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    static void unregister() {
        ChannelInitializeListenerHolder.removeListener(Key.key("effortlessbridge", "neoforge"));
    }

    private static final class Asker extends ChannelOutboundHandlerAdapter {
        private final Plugin plugin;
        private final NeoForgeHandshake handshake;
        private final Connection connection;

        Asker(Plugin plugin, NeoForgeHandshake handshake, Connection connection) {
            this.plugin = plugin;
            this.handshake = handshake;
            this.connection = connection;
        }

        @Override
        public void write(ChannelHandlerContext context, Object message, ChannelPromise promise) throws Exception {
            if (message instanceof ClientboundCustomPayloadPacket packet && packet.payload() instanceof BrandPayload) {
                try {
                    CraftPlayer player = playerOn(connection);
                    if (player != null && handshake.appliesTo(player.getUniqueId())) {
                        context.write(RawPayloads.packet(NeoForgeHandshake.QUERY, NeoForgeCodec.query()));
                    }
                } catch (RuntimeException e) {
                    plugin.getLogger().log(Level.WARNING, "Could not ask a client about NeoForge", e);
                }
                context.pipeline().remove(this);
            }
            context.write(message, promise);
        }
    }

    @Override
    public UUID id() {
        return player.getUniqueId();
    }

    @Override
    public String name() {
        return player.getName();
    }

    @Override
    public void send(String channel, byte[] payload) {
        connection.send(RawPayloads.packet(channel, payload));
    }

    @Override
    public void addChannel(String channel) {
        try {
            CraftPlayer.class.getMethod("addChannel", String.class).invoke(player, channel);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public Set<String> mods() {
        return Set.of();
    }
}
