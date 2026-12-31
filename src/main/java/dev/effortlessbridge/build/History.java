package dev.effortlessbridge.build;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

final class History {
    private static final int MAX_OPERATIONS = 50;

    record Operation(ResourceKey<Level> dimension, List<Change> changes) {}

    private static final class Stacks {
        final Deque<Operation> undo = new ArrayDeque<>();
        final Deque<Operation> redo = new ArrayDeque<>();
    }

    private final Map<UUID, Stacks> players = new HashMap<>();

    void record(UUID player, Operation operation) {
        Stacks stacks = stacks(player);
        push(stacks.undo, operation);
        stacks.redo.clear();
    }

    @Nullable Operation takeUndo(UUID player) {
        return stacks(player).undo.poll();
    }

    @Nullable Operation takeRedo(UUID player) {
        return stacks(player).redo.poll();
    }

    void pushUndo(UUID player, Operation operation) {
        push(stacks(player).undo, operation);
    }

    void pushRedo(UUID player, Operation operation) {
        push(stacks(player).redo, operation);
    }

    void clear(UUID player) {
        players.remove(player);
    }

    private Stacks stacks(UUID player) {
        return players.computeIfAbsent(player, id -> new Stacks());
    }

    private static void push(Deque<Operation> stack, Operation operation) {
        if (operation.changes().isEmpty()) return;
        stack.push(operation);
        if (stack.size() > MAX_OPERATIONS) stack.removeLast();
    }
}
