package dev.effortlessbridge.modifier;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class ModifierStore {
    private final Path folder;
    private final Logger logger;
    private final Map<UUID, List<Modifier>> loaded = new HashMap<>();

    public ModifierStore(Path folder, Logger logger) {
        this.folder = folder;
        this.logger = logger;
    }

    public List<Modifier> get(UUID player) {
        return loaded.computeIfAbsent(player, this::load);
    }

    public void set(UUID player, List<Modifier> modifiers) {
        loaded.put(player, List.copyOf(modifiers));
        try {
            Files.createDirectories(folder);
            Files.writeString(file(player), ModifierJson.write(modifiers));
        } catch (IOException e) {
            logger.log(Level.WARNING, "Could not save the modifiers of " + player, e);
        }
    }

    public void unload(UUID player) {
        loaded.remove(player);
    }

    private List<Modifier> load(UUID player) {
        Path file = file(player);
        if (!Files.exists(file)) return List.of();
        try {
            return ModifierJson.read(Files.readString(file));
        } catch (IOException e) {
            logger.log(Level.WARNING, "Could not load the modifiers of " + player, e);
            return List.of();
        }
    }

    private Path file(UUID player) {
        return folder.resolve(player + ".json");
    }
}
