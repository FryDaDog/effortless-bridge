package dev.effortlessbridge.net;

import dev.effortlessbridge.build.BuildService;
import dev.effortlessbridge.build.PlacedBlockTracker;
import dev.effortlessbridge.compat.BedrockGuard;
import dev.effortlessbridge.config.BridgeConfig;
import dev.effortlessbridge.config.Setting;
import dev.effortlessbridge.config.Settings;
import dev.effortlessbridge.modifier.ModifierJson;
import dev.effortlessbridge.modifier.ModifierStore;
import io.netty.buffer.Unpooled;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.craftbukkit.block.CraftBlock;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRegisterChannelEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.messaging.PluginMessageListener;

public final class ModdedClients implements Listener, PluginMessageListener {
    public static final String USE_PERMISSION = "effortlessbridge.use";
    public static final String ADMIN_PERMISSION = "effortlessbridge.admin";

    private final Plugin plugin;
    private final BridgeConfig config;
    private final BedrockGuard bedrock;
    private final NeoForgeHandshake neoForge;
    private final ModifierStore modifiers;
    private final PlacedBlockTracker tracker;
    private final BuildService builds;
    private final NamespacedKey welcomed;
    private final NamespacedKey hinted;

    private final Set<UUID> modded = new HashSet<>();
    // needed to see what an admin changed
    private final Map<UUID, Settings> sentSettings = new HashMap<>();
    private final Map<UUID, RateLimit> rateLimits = new HashMap<>();
    private final Set<UUID> reportedMalformed = new HashSet<>();

    public ModdedClients(Plugin plugin, BridgeConfig config, BedrockGuard bedrock, NeoForgeHandshake neoForge,
                         ModifierStore modifiers, PlacedBlockTracker tracker, BuildService builds) {
        this.plugin = plugin;
        this.config = config;
        this.bedrock = bedrock;
        this.neoForge = neoForge;
        this.modifiers = modifiers;
        this.tracker = tracker;
        this.builds = builds;
        this.welcomed = new NamespacedKey(plugin, "welcomed");
        this.hinted = new NamespacedKey(plugin, "hinted");
    }

    public void register() {
        var messenger = plugin.getServer().getMessenger();
        for (String channel : Channels.SERVERBOUND) messenger.registerIncomingPluginChannel(plugin, channel, this);
        for (String channel : Channels.CLIENTBOUND) messenger.registerOutgoingPluginChannel(plugin, channel);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    public int count() {
        return modded.size();
    }

    // fabric registers after joining
    @EventHandler
    public void onRegisterChannel(PlayerRegisterChannelEvent event) {
        // before 1.21.7 this also fires during the config phase
        if (event.getPlayer().isOnline()) greet(event.getPlayer(), event.getChannel());
    }

    // neoforge registers in the config phase, which fires no event
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        neoForge.onJoin(player);
        for (String channel : Set.copyOf(player.getListeningPluginChannels())) greet(player, channel);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        neoForge.forget(id);
        if (!modded.remove(id)) return;
        sentSettings.remove(id);
        rateLimits.remove(id);
        reportedMalformed.remove(id);
        modifiers.unload(id);
        builds.forget(id);
    }

    // Paper drops messages on channels that aren't registered yet
    private void greet(Player player, String channel) {
        if (!Channels.CLIENTBOUND.contains(channel)) return;
        if (config.ignoreBedrock() && bedrock.isBedrock(player.getUniqueId())) return;
        if (modded.add(player.getUniqueId())) {
            plugin.getLogger().info(player.getName() + " joined with Effortless Building");
            UnknownItemGuard.install(plugin, player);
        }
        switch (channel) {
            case Channels.SYNC_MODIFIERS -> sendModifiers(player);
            case Channels.SYNC_CONFIG -> {
                sendSettings(player);
                showOnce(player, welcomed, Setting.SHOW_WELCOME, "welcome_message",
                        "Thank you for using Effortless Building! To get started, hold %s to open the build menu.");
            }
            default -> { /* the AE2 channel only carries answers */ }
        }
    }

    // normal placements count too, same as in the mod
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (!event.canBuild()) return;
        UUID id = event.getPlayer().getUniqueId();
        ServerLevel level = ((CraftWorld) event.getBlock().getWorld()).getHandle();
        BlockPos pos = ((CraftBlock) event.getBlock()).getPosition();
        if (modded.contains(id)) tracker.add(id, level, pos);
        else tracker.addUntracked(id, level, pos);
    }

    private void send(Player player, String channel, byte[] payload) {
        if (modded.contains(player.getUniqueId())) player.sendPluginMessage(plugin, channel, payload);
    }

    private void sendModifiers(Player player) {
        String json = ModifierJson.write(modifiers.get(player.getUniqueId()));
        send(player, Channels.SYNC_MODIFIERS, Wire.bytes(buf -> Wire.writeString(buf, json)));
    }

    private void sendSettings(Player player) {
        Settings settings = config.settingsFor(player);
        sentSettings.put(player.getUniqueId(), settings);
        send(player, Channels.SYNC_CONFIG, Wire.bytes(buf -> Wire.writeString(buf, settings.toJson())));
    }

    public void sendSettingsToAll() {
        for (UUID id : modded) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) sendSettings(player);
        }
    }

    private void showOnce(Player player, NamespacedKey shown, Setting setting, String key, String fallback) {
        if (!config.settingsFor(player).flag(setting) || !player.hasPermission(USE_PERMISSION)) return;
        var data = player.getPersistentDataContainer();
        if (data.has(shown)) return;
        data.set(shown, PersistentDataType.BOOLEAN, true);
        player.sendMessage(Component.translatable("effortlessbuilding.message." + key, fallback,
                Component.keybind("key.effortlessbuilding.open_radial_menu", NamedTextColor.BLUE)));
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        UUID id = player.getUniqueId();
        if (!modded.contains(id)) return;
        if (!rateLimits.computeIfAbsent(id, key -> new RateLimit()).allow(config.operationsPerSecond())) return;
        if (!player.hasPermission(USE_PERMISSION)) {
            player.sendActionBar(Component.text("You are not allowed to use Effortless Building here"));
            return;
        }
        try {
            handle(channel, player, message);
        } catch (IndexOutOfBoundsException | io.netty.handler.codec.CodecException e) {
            // don't kick, just log it once
            if (reportedMalformed.add(id)) {
                plugin.getLogger().log(Level.WARNING, player.getName() + " sent a payload on " + channel
                        + " that does not match Effortless Building 4.4. Is their version different?", e);
            }
        }
    }

    private void handle(String channel, Player player, byte[] message) {
        switch (channel) {
            case Channels.PLACE -> builds.place(player, BuildRequest.decodePlace(message));
            case Channels.BREAK -> builds.breakBlocks(player, BuildRequest.decodeBreak(message));
            case Channels.UNDO -> builds.undo(player);
            case Channels.REDO -> builds.redo(player);
            case Channels.UPDATE_MODIFIERS -> {
                modifiers.set(player.getUniqueId(), ModifierJson.read(readText(message)));
                sendModifiers(player);
            }
            case Channels.UPDATE_CONFIG -> updateSettings(player, readText(message));
            case Channels.QUERY_AE2 -> {
                // no AE2 on paper. it works on paper, just not on Paper
                String item = readText(message);
                send(player, Channels.SYNC_AE2, Wire.bytes(buf -> {
                    Wire.writeString(buf, item);
                    Wire.writeVarInt(buf, 0);
                }));
            }
            case Channels.MODE_HINT -> showOnce(player, hinted, Setting.SHOW_MODE_HINT, "build_mode_hint",
                    "You have activated a build mode! Right-click to pick the starting position, then right-click "
                            + "again to build the shape. To deactivate, hold %s and select Disable.");
            default -> { /* not one of ours */ }
        }
    }

    private void updateSettings(Player player, String json) {
        if (!player.hasPermission(ADMIN_PERMISSION)) {
            player.sendMessage(Component.translatable("effortlessbuilding.message.not_operator",
                    "Only admins can edit functional settings."));
            sendSettings(player); // the client has already applied its own edits
            return;
        }
        Settings shown = sentSettings.getOrDefault(player.getUniqueId(), config.settingsFor(player));
        Map<Setting, Object> changes = shown.changesIn(json);
        if (!changes.isEmpty()) {
            config.apply(changes);
            plugin.getLogger().info(player.getName() + " changed settings: " + changes);
        }
        sendSettingsToAll();
    }

    private static String readText(byte[] message) {
        return Wire.readString(Unpooled.wrappedBuffer(message), Wire.MAX_STRING);
    }

    private static final class RateLimit {
        private double allowance = Double.MAX_VALUE;
        private long last = System.nanoTime();

        boolean allow(int perSecond) {
            long now = System.nanoTime();
            allowance = Math.min(perSecond, allowance + (now - last) / 1e9 * perSecond);
            last = now;
            if (allowance < 1) return false;
            allowance--;
            return true;
        }
    }
}
