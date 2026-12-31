package dev.effortlessbridge.net;

import dev.effortlessbridge.compat.BedrockGuard;
import dev.effortlessbridge.config.BridgeConfig;
import dev.effortlessbridge.net.NeoForgeCodec.Offer;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

// The mod's channels are mandatory on NeoForge, so the client disconnects when it gets the brand without having
// been asked for its channels. Ask first, then accept ours. Other clients ignore the query.
// Basically we put on a fake moustache and say we're a NeoForge server.
public final class NeoForgeHandshake {
    static final String QUERY = "neoforge:register";
    private static final String AGREEMENT = "neoforge:network";
    private static final String CONFIG_FILE = "neoforge:config_file";
    private static final String RECIPES = "neoforge:recipe_content";

    interface Link {
        UUID id();

        String name();

        void send(String channel, byte[] payload);

        void addChannel(String channel);

        Set<String> mods();
    }

    private final Plugin plugin;
    private final BridgeConfig config;
    private final BedrockGuard bedrock;
    // uuid -> wants recipe packet
    private final Map<UUID, Boolean> negotiated = new HashMap<>();

    public NeoForgeHandshake(Plugin plugin, BridgeConfig config, BedrockGuard bedrock) {
        this.plugin = plugin;
        this.config = config;
        this.bedrock = bedrock;
    }

    public void register() {
        plugin.getServer().getMessenger().registerOutgoingPluginChannel(plugin, RECIPES);
        if (!NeoForgePacketFix.prepare(plugin.getLogger())) return;
        if (hasConfigurationApi()) ModernNeoForgeLink.register(plugin, this);
        else LegacyNeoForgeLink.register(plugin, this);
    }

    public void unregister() {
        NeoForgePacketFix.undo();
        if (!hasConfigurationApi()) LegacyNeoForgeLink.unregister();
    }

    private static boolean hasConfigurationApi() {
        try {
            Class.forName("io.papermc.paper.event.connection.configuration.PlayerConnectionInitialConfigureEvent");
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    boolean appliesTo(UUID id) {
        return config.neoForgeHandshake() && !bedrock.isBedrock(id);
    }

    void onAnswer(Link link, byte[] message) {
        if (!appliesTo(link.id())) return;
        try {
            answer(link, NeoForgeCodec.decodeOffers(message));
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "Could not negotiate with the NeoForge client of " + link.name(), e);
        }
    }

    private void answer(Link link, Map<Integer, List<Offer>> offers) {
        List<Offer> play = offers.getOrDefault(NeoForgeCodec.PLAY, List.of());
        List<Offer> configuration = offers.getOrDefault(NeoForgeCodec.CONFIGURATION, List.of());

        Map<Integer, List<Offer>> accepted = new HashMap<>();
        accepted.put(NeoForgeCodec.PLAY, play.stream()
                .filter(offer -> Channels.isOurs(offer.id()) || offer.id().equals(RECIPES)).toList());
        accepted.put(NeoForgeCodec.CONFIGURATION, configuration.stream()
                .filter(offer -> offer.id().equals(CONFIG_FILE)).toList());
        link.send(AGREEMENT, NeoForgeCodec.agreement(accepted));

        // neoforge only lists its play channels here
        boolean wantsRecipes = false;
        for (Offer offer : accepted.get(NeoForgeCodec.PLAY)) {
            if (offer.id().equals(RECIPES)) wantsRecipes = true;
            if (offer.id().equals(RECIPES) || Channels.CLIENTBOUND.contains(offer.id())) link.addChannel(offer.id());
        }
        negotiated.put(link.id(), wantsRecipes);
        if (!accepted.get(NeoForgeCodec.CONFIGURATION).isEmpty()) sendDefaultConfigs(link, offers);

        List<String> refused = play.stream()
                .filter(offer -> !offer.optional() && !Channels.isOurs(offer.id()) && !offer.id().startsWith("neoforge:"))
                .map(Offer::id).toList();
        if (!refused.isEmpty()) {
            plugin.getLogger().warning(link.name() + " has other NeoForge mods that expect to be on the server: " + refused);
        }
    }

    // After negotiating, the client waits for server configs instead of loading the defaults, and mods that read
    // one too early crash. Empty files work, and unknown file names are ignored.
    private void sendDefaultConfigs(Link link, Map<Integer, List<Offer>> offers) {
        Set<String> mods = new LinkedHashSet<>(link.mods());
        offers.values().forEach(channels -> channels.forEach(offer -> mods.add(offer.id().split(":", 2)[0])));
        mods.addAll(config.neoForgeConfigMods());
        for (String mod : mods) {
            link.send(CONFIG_FILE, NeoForgeCodec.emptyConfigFile(mod + "-server.toml"));
            link.send(CONFIG_FILE, NeoForgeCodec.emptyConfigFile(mod + "-synced.toml")); // since 26.4
        }
    }

    void onJoin(Player player) {
        Boolean wantsRecipes = negotiated.get(player.getUniqueId());
        if (wantsRecipes == null) return;
        NeoForgePacketFix.install(player);
        // JEI and friends wait for this
        if (wantsRecipes) player.sendPluginMessage(plugin, RECIPES, NeoForgeCodec.noRecipes());
    }

    void forget(UUID id) {
        negotiated.remove(id);
    }
}
