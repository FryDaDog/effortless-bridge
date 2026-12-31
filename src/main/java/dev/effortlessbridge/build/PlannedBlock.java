package dev.effortlessbridge.build;

import dev.effortlessbridge.shape.Pos;

public record PlannedBlock(Pos pos, boolean mirrorX, boolean mirrorY, boolean mirrorZ, int quarterTurns) {

    static PlannedBlock plain(Pos pos) {
        return new PlannedBlock(pos, false, false, false, 0);
    }

    public PlannedBlock movedTo(Pos target) {
        return new PlannedBlock(target, mirrorX, mirrorY, mirrorZ, quarterTurns);
    }

    public PlannedBlock flippedX() {
        return new PlannedBlock(pos, !mirrorX, mirrorY, mirrorZ, quarterTurns);
    }

    public PlannedBlock flippedY() {
        return new PlannedBlock(pos, mirrorX, !mirrorY, mirrorZ, quarterTurns);
    }

    public PlannedBlock flippedZ() {
        return new PlannedBlock(pos, mirrorX, mirrorY, !mirrorZ, quarterTurns);
    }

    public PlannedBlock turned(int quarters) {
        return new PlannedBlock(pos, mirrorX, mirrorY, mirrorZ, (quarterTurns + quarters) % 4);
    }
}
