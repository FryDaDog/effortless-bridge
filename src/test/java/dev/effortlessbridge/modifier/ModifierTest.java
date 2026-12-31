package dev.effortlessbridge.modifier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.effortlessbridge.build.BuildPlan;
import dev.effortlessbridge.build.PlannedBlock;
import dev.effortlessbridge.config.Limits;
import dev.effortlessbridge.shape.BuildMode;
import dev.effortlessbridge.shape.Pos;
import dev.effortlessbridge.shape.ShapeOptions;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class ModifierTest {
    private static final Limits LIMITS = new Limits(32, 1000, 64, 256, 64, 64);

    private static List<PlannedBlock> build(Modifier... modifiers) {
        Pos pos = new Pos(3, 64, 1);
        return BuildPlan.create(BuildMode.SINGLE, pos, pos, null, ShapeOptions.DEFAULT, List.of(modifiers), LIMITS, p -> true);
    }

    private static List<Pos> positions(Modifier... modifiers) {
        return build(modifiers).stream().map(PlannedBlock::pos).toList();
    }

    @Test
    void mirrorsInTwoPlanes() {
        assertEquals(List.of(new Pos(3, 64, 1), new Pos(-4, 64, 1), new Pos(3, 64, -2), new Pos(-4, 64, -2)),
                positions(new Modifier.Mirror(true, "", true, false, true, 0, 64, 0, 40)));
    }

    @Test
    void rotates() {
        List<PlannedBlock> blocks = build(new Modifier.Radial(true, "", 4, false, 0, 64, 0, 40));
        assertEquals(List.of(new Pos(3, 64, 1), new Pos(-2, 64, 3), new Pos(-4, 64, -2), new Pos(1, 64, -4)),
                blocks.stream().map(PlannedBlock::pos).toList());
        assertEquals(List.of(0, 1, 2, 3), blocks.stream().map(PlannedBlock::quarterTurns).toList());
    }

    @Test
    void repeatsWithinLimits() {
        assertEquals(65, positions(new Modifier.Array(true, "", 1_000_000, 0, 1, 0)).size());
    }

    @Test
    void hostileListsStayCheap() {
        Modifier array = new Modifier.Array(true, "", 64, 1, 1, 1);
        Modifier radial = new Modifier.Radial(true, "", 32, true, 0.5, 64, 0.5, 256);
        Assertions.assertTimeout(Duration.ofSeconds(5), () -> {
            assertEquals(1000, positions(Collections.nCopies(64, array).toArray(Modifier[]::new)).size());
            assertTrue(positions(Collections.nCopies(64, radial).toArray(Modifier[]::new)).size() <= 1000);
        });
    }

    @Test
    void jsonSurvivesARoundTrip() {
        List<Modifier> all = List.of(
                new Modifier.Mirror(true, "minecraft:overworld", true, false, true, 1.5, 70, -2, 100),
                new Modifier.Array(false, "", 3, 1, -2, 5),
                new Modifier.Radial(true, "", 6, true, 0.5, 64, 0.5, 50));
        assertEquals(all, ModifierJson.read(ModifierJson.write(all)));
    }

    @Test
    void jsonFromStrangersDoesNoHarm() {
        for (String text : new String[] {"", "{", "null", "[1,[],null,{}]", "[{\"type\":\"cube\"}]", "[{\"type\":[]}]"}) {
            assertEquals(List.of(), ModifierJson.read(text), text);
        }
        Modifier.Radial radial = (Modifier.Radial) ModifierJson.read(
                "[{\"type\":\"radial_mirror\",\"slices\":2000000000,\"originX\":1e999,\"mirrorSlices\":\"yes\"}]").getFirst();
        assertEquals(32, radial.slices());
        assertEquals(0, radial.originX());
        assertFalse(radial.mirrorSlices());
    }

    @Test
    void onlyActiveInItsDimension() {
        Modifier modifier = new Modifier.Array(true, "minecraft:the_nether", 1, 1, 0, 0);
        assertTrue(modifier.isActiveIn("minecraft:the_nether"));
        assertFalse(modifier.isActiveIn("minecraft:overworld"));
    }
}
