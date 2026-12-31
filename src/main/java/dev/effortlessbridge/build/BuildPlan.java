package dev.effortlessbridge.build;

import dev.effortlessbridge.config.Limits;
import dev.effortlessbridge.modifier.Modifier;
import dev.effortlessbridge.shape.BuildMode;
import dev.effortlessbridge.shape.Pos;
import dev.effortlessbridge.shape.PositionSink;
import dev.effortlessbridge.shape.ShapeOptions;
import dev.effortlessbridge.shape.Shapes;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

// Stops once maxBlocks is reached, so a packet asking for a billion blocks costs nothing. Nice try though.
public final class BuildPlan implements PositionSink {
    // about a hollow sphere of 250 across
    private static final int MAX_WORK = 16_000_000;
    // kept because a mirror can bring them back into the world
    private static final int MAX_OUTSIDE = 100_000;

    private final Map<Pos, PlannedBlock> blocks = new LinkedHashMap<>();
    private final Predicate<Pos> insideWorld;
    private final int maxBlocks;
    private int inside;
    private int outside;
    private int work;

    private BuildPlan(int maxBlocks, Predicate<Pos> insideWorld) {
        this.maxBlocks = maxBlocks;
        this.insideWorld = insideWorld;
    }

    public static @Nullable List<PlannedBlock> create(BuildMode mode, Pos first, Pos second, @Nullable Pos third,
                                                      ShapeOptions options, List<Modifier> modifiers, Limits limits,
                                                      Predicate<Pos> insideWorld) {
        BuildPlan plan = new BuildPlan(limits.maxBlocks(), insideWorld);
        try {
            if (!Shapes.generate(mode, first, second, third, options, limits.maxAxis(), plan)) return null;
            for (Modifier modifier : modifiers) modifier.apply(plan, limits);
        } catch (Full e) {
        }
        List<PlannedBlock> result = new ArrayList<>(plan.inside);
        for (PlannedBlock block : plan.blocks.values()) {
            if (insideWorld.test(block.pos())) result.add(block);
        }
        return result;
    }

    public static void sortByDistance(List<PlannedBlock> blocks, Pos origin) {
        blocks.sort(Comparator.comparingDouble(block -> block.pos().distanceSquared(origin)));
    }

    public Collection<PlannedBlock> snapshot() {
        return List.copyOf(blocks.values());
    }

    @Override
    public void accept(int x, int y, int z) {
        add(PlannedBlock.plain(new Pos(x, y, z)));
    }

    public void add(PlannedBlock block) {
        skip();
        if (blocks.putIfAbsent(block.pos(), block) != null) return;
        if (insideWorld.test(block.pos())) {
            if (++inside >= maxBlocks) throw Full.INSTANCE;
        } else if (++outside >= MAX_OUTSIDE) {
            throw Full.INSTANCE;
        }
    }

    @Override
    public void skip() {
        if (++work > MAX_WORK) throw Full.INSTANCE;
    }
}
