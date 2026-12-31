package dev.effortlessbridge.modifier;

import dev.effortlessbridge.build.BuildPlan;
import dev.effortlessbridge.build.PlannedBlock;
import dev.effortlessbridge.config.Limits;
import dev.effortlessbridge.shape.Pos;

// Rounding and order have to match the mod, otherwise the result differs from the preview.
public sealed interface Modifier {

    boolean enabled();

    // empty = all dimensions
    String dimension();

    void apply(BuildPlan plan, Limits limits);

    default boolean isActiveIn(String currentDimension) {
        return enabled() && (dimension().isEmpty() || dimension().equals(currentDimension));
    }

    record Array(boolean enabled, String dimension, int count, int offsetX, int offsetY, int offsetZ) implements Modifier {
        @Override
        public void apply(BuildPlan plan, Limits limits) {
            int max = limits.maxArrayOffset();
            int dx = Math.clamp(offsetX, -max, max);
            int dy = Math.clamp(offsetY, -max, max);
            int dz = Math.clamp(offsetZ, -max, max);
            var originals = plan.snapshot();
            for (int i = 1; i <= Math.min(count, limits.maxArrayCount()); i++) {
                for (PlannedBlock block : originals) {
                    plan.add(block.movedTo(block.pos().offset(dx * i, dy * i, dz * i)));
                }
            }
        }
    }

    record Mirror(boolean enabled, String dimension, boolean mirrorX, boolean mirrorY, boolean mirrorZ,
                  double originX, double originY, double originZ, int size) implements Modifier {
        @Override
        public void apply(BuildPlan plan, Limits limits) {
            double reach = Math.min(size, limits.maxMirrorSize()) / 2.0;
            if (mirrorX) {
                for (PlannedBlock block : plan.snapshot()) {
                    Pos p = block.pos();
                    addWithin(plan, reach, block, new Pos(floor(2 * originX - p.x() - 1), p.y(), p.z()), block.flippedX());
                }
            }
            if (mirrorY) {
                for (PlannedBlock block : plan.snapshot()) {
                    Pos p = block.pos();
                    addWithin(plan, reach, block, new Pos(p.x(), floor(2 * originY - p.y() - 1), p.z()), block.flippedY());
                }
            }
            if (mirrorZ) {
                for (PlannedBlock block : plan.snapshot()) {
                    Pos p = block.pos();
                    addWithin(plan, reach, block, new Pos(p.x(), p.y(), floor(2 * originZ - p.z() - 1)), block.flippedZ());
                }
            }
        }

        private void addWithin(BuildPlan plan, double reach, PlannedBlock original, Pos target, PlannedBlock flipped) {
            boolean within = Math.abs(target.x() + 0.5 - originX) <= reach
                    && Math.abs(target.y() + 0.5 - originY) <= reach
                    && Math.abs(target.z() + 0.5 - originZ) <= reach;
            if (within && !target.equals(original.pos())) plan.add(flipped.movedTo(target));
            else plan.skip();
        }
    }

    record Radial(boolean enabled, String dimension, int slices, boolean mirrorSlices,
                  double originX, double originY, double originZ, int size) implements Modifier {
        // rounding noise would shift whole slices
        private static final double BIAS = 1e-6;

        @Override
        public void apply(BuildPlan plan, Limits limits) {
            if (slices <= 1) return;
            double radius = Math.min(size, limits.maxMirrorSize()) / 2.0;
            var originals = plan.snapshot();
            for (int i = 1; i < slices; i++) addSlice(plan, originals, i, false, radius);
            if (mirrorSlices) {
                for (int i = 0; i < slices; i++) addSlice(plan, originals, i, true, radius);
            }
        }

        private void addSlice(BuildPlan plan, Iterable<PlannedBlock> originals, int slice, boolean mirrored, double radius) {
            double angle = 2 * Math.PI * slice / slices;
            double cos = Math.cos(angle);
            double sin = Math.sin(angle);
            // looks pointless, but decides how 45 degrees gets rounded. load-bearing nonsense
            double normalized = (angle % (2 * Math.PI) + 2 * Math.PI) % (2 * Math.PI);
            int quarters = (int) Math.round(normalized / (Math.PI / 2)) % 4;
            for (PlannedBlock block : originals) {
                Pos p = block.pos();
                double dx = p.x() + 0.5 - originX;
                double dz = p.z() + 0.5 - originZ;
                if (mirrored) dz = -dz;
                Pos target = new Pos(floor(originX + dx * cos - dz * sin - 0.5 + 0.5 + BIAS), p.y(),
                        floor(originZ + dx * sin + dz * cos - 0.5 + 0.5 + BIAS));
                double fromAxisX = target.x() + 0.5 - originX;
                double fromAxisZ = target.z() + 0.5 - originZ;
                if (target.equals(p) || fromAxisX * fromAxisX + fromAxisZ * fromAxisZ > radius * radius) {
                    plan.skip();
                    continue;
                }
                PlannedBlock turned = block.movedTo(target).turned(quarters);
                plan.add(mirrored ? turned.flippedZ() : turned);
            }
        }
    }

    private static int floor(double value) {
        return (int) Math.floor(value);
    }
}
