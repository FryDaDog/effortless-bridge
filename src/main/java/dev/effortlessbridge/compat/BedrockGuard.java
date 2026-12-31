package dev.effortlessbridge.compat;

import java.lang.reflect.Method;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.plugin.PluginManager;
import org.geysermc.floodgate.api.FloodgateApi;

// If Floodgate or Geyser is there but fails, treat the player as Bedrock. Worst case a Java player can't use the mod.
public final class BedrockGuard {
    private final Logger logger;
    private final Predicate<UUID> floodgate;
    private final Predicate<UUID> geyser;
    private boolean failureLogged;

    public BedrockGuard(PluginManager plugins, Logger logger) {
        this.logger = logger;
        this.floodgate = plugins.isPluginEnabled("floodgate") ? Floodgate::isBedrock : id -> false;
        this.geyser = plugins.isPluginEnabled("Geyser-Spigot") ? new Geyser() : id -> false;
    }

    public boolean isBedrock(UUID id) {
        try {
            return floodgate.test(id) || geyser.test(id);
        } catch (RuntimeException | LinkageError e) {
            if (!failureLogged) {
                failureLogged = true;
                logger.log(Level.WARNING, "Floodgate or Geyser did not answer; treating players as Bedrock players to be safe", e);
            }
            return true;
        }
    }

    // own class so the API is only loaded if floodgate is installed
    private static final class Floodgate {
        static boolean isBedrock(UUID id) {
            return FloodgateApi.getInstance().isFloodgatePlayer(id);
        }
    }

    // for Geyser without Floodgate
    private static final class Geyser implements Predicate<UUID> {
        private Method api;
        private Method isBedrockPlayer;

        @Override
        public boolean test(UUID id) {
            try {
                if (isBedrockPlayer == null) {
                    Class<?> type = Class.forName("org.geysermc.geyser.api.GeyserApi");
                    api = type.getMethod("api");
                    isBedrockPlayer = type.getMethod("isBedrockPlayer", UUID.class);
                }
                return (boolean) isBedrockPlayer.invoke(api.invoke(null), id);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Cannot query Geyser", e);
            }
        }
    }
}
