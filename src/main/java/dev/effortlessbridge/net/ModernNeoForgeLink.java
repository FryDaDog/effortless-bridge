package dev.effortlessbridge.net;

import com.destroystokyo.paper.profile.PlayerProfile;
import io.papermc.paper.connection.PaperCommonConnection;
import io.papermc.paper.connection.PlayerConfigurationConnection;
import io.papermc.paper.connection.PlayerConnection;
import io.papermc.paper.connection.PluginMessageBridgeImpl;
import io.papermc.paper.event.connection.configuration.PlayerConnectionInitialConfigureEvent;
import java.lang.reflect.Field;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.key.Key;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.messaging.PluginMessageListener;

record ModernNeoForgeLink(PlayerConfigurationConnection connection) implements NeoForgeHandshake.Link {

    static void register(Plugin plugin, NeoForgeHandshake handshake) {
        Events events = new Events(handshake);
        plugin.getServer().getMessenger().registerIncomingPluginChannel(plugin, NeoForgeHandshake.QUERY, events);
        plugin.getServer().getPluginManager().registerEvents(events, plugin);
    }

    private record Events(NeoForgeHandshake handshake) implements Listener, PluginMessageListener {
        // fires right before the brand is sent
        @EventHandler
        public void onConfigure(PlayerConnectionInitialConfigureEvent event) {
            PlayerProfile profile = event.getConnection().getProfile();
            if (profile.getId() == null || !handshake.appliesTo(profile.getId())) return;
            new ModernNeoForgeLink(event.getConnection()).send(NeoForgeHandshake.QUERY, NeoForgeCodec.query());
        }

        @Override
        public void onPluginMessageReceived(String channel, PlayerConnection source, byte[] message) {
            if (source instanceof PlayerConfigurationConnection connection && connection.getProfile().getId() != null) {
                handshake.onAnswer(new ModernNeoForgeLink(connection), message);
            }
        }

        @Override
        public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        }
    }

    @Override
    public UUID id() {
        return Objects.requireNonNull(connection.getProfile().getId());
    }

    @Override
    public String name() {
        return String.valueOf(connection.getProfile().getName());
    }

    // the api only has sendPluginMessage since 1.21.8
    @Override
    public void send(String channel, byte[] payload) {
        // field name differs between versions, so go by type
        for (Field field : PaperCommonConnection.class.getDeclaredFields()) {
            if (!ServerCommonPacketListenerImpl.class.isAssignableFrom(field.getType())) continue;
            try {
                field.setAccessible(true);
                ((ServerCommonPacketListenerImpl) field.get(connection)).send(RawPayloads.packet(channel, payload));
                return;
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
        throw new IllegalStateException("This version of Paper is not supported");
    }

    @Override
    public void addChannel(String channel) {
        ((PluginMessageBridgeImpl) connection).addChannel(channel);
    }

    @Override
    public Set<String> mods() {
        Set<String> mods = new HashSet<>();
        try {
            connection.getModList().mods().forEach(mod -> {
                Key key = mod.key();
                mods.add(key.namespace());
                mods.add(key.value());
            });
        } catch (NoSuchMethodError e) {
            // getModList is 26.4.1+
        }
        return mods;
    }
}
