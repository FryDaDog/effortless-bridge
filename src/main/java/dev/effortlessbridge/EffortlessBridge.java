package dev.effortlessbridge;

import dev.effortlessbridge.build.BuildService;
import dev.effortlessbridge.build.PlacedBlockTracker;
import dev.effortlessbridge.compat.BedrockGuard;
import dev.effortlessbridge.compat.Internals;
import dev.effortlessbridge.config.BridgeConfig;
import dev.effortlessbridge.modifier.ModifierStore;
import dev.effortlessbridge.net.ModdedClients;
import dev.effortlessbridge.net.NeoForgeHandshake;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

public final class EffortlessBridge extends JavaPlugin {
    private BridgeConfig config;
    private ModdedClients clients;
    private NeoForgeHandshake neoForge;

    @Override
    public void onEnable() {
        Internals.check();
        config = new BridgeConfig(this);
        BedrockGuard bedrock = new BedrockGuard(getServer().getPluginManager(), getLogger());
        ModifierStore modifiers = new ModifierStore(getDataPath().resolve("modifiers"), getLogger());
        PlacedBlockTracker tracker = new PlacedBlockTracker();
        BuildService builds = new BuildService(config, modifiers, tracker);
        neoForge = new NeoForgeHandshake(this, config, bedrock);
        clients = new ModdedClients(this, config, bedrock, neoForge, modifiers, tracker, builds);
        neoForge.register();
        clients.register();
    }

    @Override
    public void onDisable() {
        if (neoForge != null) neoForge.unregister();
        getServer().getMessenger().unregisterIncomingPluginChannel(this);
        getServer().getMessenger().unregisterOutgoingPluginChannel(this);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            config.reload();
            clients.sendSettingsToAll();
            sender.sendMessage(Component.text("Reloaded the configuration."));
            return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("status")) {
            sender.sendMessage(Component.text(clients.count() + " player(s) online with Effortless Building."));
            return true;
        }
        return false;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return args.length == 1
                ? List.of("reload", "status").stream().filter(option -> option.startsWith(args[0].toLowerCase())).toList()
                : List.of();
    }
}
