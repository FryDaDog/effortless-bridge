package dev.effortlessbridge.config;

import java.util.List;
import java.util.Map;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.permissions.Permissible;
import org.bukkit.plugin.java.JavaPlugin;

public final class BridgeConfig {
    public static final String BYPASS_PERMISSION = "effortlessbridge.bypasslimits";

    private final JavaPlugin plugin;
    private Settings settings;
    private Settings bypassSettings;
    private boolean requireItems;
    private boolean respectProtection;
    private boolean ignoreBedrock;
    // also read from netty threads
    private volatile boolean neoForgeHandshake;
    private List<String> neoForgeConfigMods;
    private int operationsPerSecond;
    private int anchorDistance;

    public BridgeConfig(JavaPlugin plugin) {
        this.plugin = plugin;
        plugin.saveDefaultConfig();
        reload();
    }

    public void reload() {
        plugin.reloadConfig();
        read();
    }

    private void read() {
        FileConfiguration yaml = plugin.getConfig();
        settings = Settings.load(yaml::get);
        bypassSettings = settings.withoutSurvivalLimits();
        requireItems = yaml.getBoolean("require-items-in-survival", true);
        respectProtection = yaml.getBoolean("respect-protection-plugins", true);
        ignoreBedrock = yaml.getBoolean("ignore-geyser-players", true);
        neoForgeHandshake = yaml.getBoolean("neoforge-handshake", true);
        neoForgeConfigMods = List.copyOf(yaml.getStringList("neoforge-config-mods"));
        anchorDistance = Math.clamp(yaml.getInt("anchor-distance", 64), 0, 1000);
        operationsPerSecond = Math.max(1, yaml.getInt("max-operations-per-second", 10));
    }

    public void apply(Map<Setting, Object> changes) {
        FileConfiguration yaml = plugin.getConfig();
        changes.forEach((setting, value) -> yaml.set(Settings.pathOf(setting), value));
        plugin.saveConfig();
        read();
    }

    public Settings settingsFor(Permissible player) {
        return player.hasPermission(BYPASS_PERMISSION) ? bypassSettings : settings;
    }

    public boolean requireItems() {
        return requireItems;
    }

    public boolean respectProtection() {
        return respectProtection;
    }

    public boolean ignoreBedrock() {
        return ignoreBedrock;
    }

    public boolean neoForgeHandshake() {
        return neoForgeHandshake;
    }

    public List<String> neoForgeConfigMods() {
        return neoForgeConfigMods;
    }

    public int anchorDistance() {
        return anchorDistance;
    }

    public int operationsPerSecond() {
        return operationsPerSecond;
    }
}
