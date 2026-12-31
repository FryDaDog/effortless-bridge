package dev.effortlessbridge.shape;

// Constants are from the mod, don't touch or the preview won't match.
// Making round things out of cubes was never going to be pretty.
final class RoundAxis {
    private static final double ROUNDING = 0.4;

    private final double[] squared;

    RoundAxis(int size) {
        this(size, (size - 1) / 2.0);
    }

    RoundAxis(int size, double radius) {
        squared = new double[size + 2];
        double middle = (size - 1) / 2.0;
        for (int i = 0; i < squared.length; i++) {
            double offset = Math.abs(i - 1 - middle);
            double distance = offset < 1 ? 0 : offset / (radius + ROUNDING);
            squared[i] = distance * distance;
        }
    }

    double at(int index) {
        return squared[index + 1];
    }

    double outer(int index) {
        return Math.max(squared[index], squared[index + 2]);
    }

    static boolean inside(double a, double b) {
        return a + b < 1;
    }

    static boolean edge(RoundAxis a, int i, RoundAxis b, int k) {
        return !inside(a.outer(i), b.at(k)) || !inside(a.at(i), b.outer(k));
    }
}
