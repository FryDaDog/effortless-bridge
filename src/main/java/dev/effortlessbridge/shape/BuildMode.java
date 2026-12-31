package dev.effortlessbridge.shape;

// wire order
public enum BuildMode {
    DISABLED(1),
    SINGLE(1),
    LINE(2),
    WALL(2),
    FLOOR(2),
    CUBE(3),
    DIAGONAL_LINE(3),
    DIAGONAL_WALL(3),
    SLOPE_FLOOR(3),
    CIRCLE(2),
    CYLINDER(3),
    CONE(3),
    SPHERE(3);

    private final int clicks;

    BuildMode(int clicks) {
        this.clicks = clicks;
    }

    public boolean needsThirdPosition() {
        return clicks == 3;
    }
}
