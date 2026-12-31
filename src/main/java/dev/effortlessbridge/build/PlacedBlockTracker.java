package dev.effortlessbridge.build;

import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

public final class PlacedBlockTracker {
    // same as the mod
    private static final int MAX_PER_PLAYER = 10_000;

    private record Place(ResourceKey<Level> dimension, BlockPos pos) {}

    private final Map<UUID, LinkedHashSet<Place>> placed = new HashMap<>();

    // also takes the position away from other players, or they could break someone else's block
    public void add(UUID player, Level level, BlockPos pos) {
        Place place = new Place(level.dimension(), pos.immutable());
        removeFromOthers(player, place);
        LinkedHashSet<Place> places = placed.computeIfAbsent(player, id -> new LinkedHashSet<>());
        places.add(place);
        if (places.size() > MAX_PER_PLAYER) {
            Iterator<Place> oldest = places.iterator();
            oldest.next();
            oldest.remove();
        }
    }

    public void addUntracked(UUID player, Level level, BlockPos pos) {
        removeFromOthers(player, new Place(level.dimension(), pos.immutable()));
    }

    private void removeFromOthers(UUID player, Place place) {
        placed.forEach((other, places) -> {
            if (!other.equals(player)) places.remove(place);
        });
    }

    public boolean contains(UUID player, Level level, BlockPos pos) {
        LinkedHashSet<Place> places = placed.get(player);
        return places != null && places.contains(new Place(level.dimension(), pos));
    }

    public void clear(UUID player) {
        placed.remove(player);
    }
}
