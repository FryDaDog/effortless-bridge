package dev.effortlessbridge.shape;

// Has to match the mod exactly, including the order (the block limit keeps the first ones).
public final class Shapes {

    private Shapes() {}

    public static boolean generate(BuildMode mode, Pos first, Pos second, Pos third, ShapeOptions options,
                                   int axisLimit, PositionSink out) {
        if (mode == BuildMode.DISABLED || mode == BuildMode.SINGLE) {
            out.accept(first.x(), first.y(), first.z());
            return true;
        }
        if (mode.needsThirdPosition() && third == null) return false;

        int x1 = first.x(), y1 = first.y(), z1 = first.z();
        int x2 = limit(x1, second.x(), axisLimit), y2 = limit(y1, second.y(), axisLimit), z2 = limit(z1, second.z(), axisLimit);
        Pos end = third == null ? second : third;
        int x3 = limit(x1, end.x(), axisLimit), y3 = limit(y1, end.y(), axisLimit), z3 = limit(z1, end.z(), axisLimit);

        switch (mode) {
            case LINE -> line(x1, y1, z1, x2, y2, z2, out);
            case WALL -> wall(x1, y1, z1, x2, y2, z2, options, out);
            case FLOOR -> {
                if (options.filled()) floor(x1, x2, y1, z1, z2, out);
                else hollowFloor(x1, x2, y1, z1, z2, out);
            }
            case CUBE -> cube(x1, y1, z1, x3, y3, z3, options, out);
            case DIAGONAL_LINE -> diagonal(x1, y1, z1, x3, y3, z3, out);
            case DIAGONAL_WALL -> {
                for (int y = Math.min(y1, y3); y <= Math.max(y1, y3); y++) {
                    int layer = y;
                    diagonal(x1, y1, z1, x2, y2, z2, (x, ignored, z) -> out.accept(x, layer, z));
                }
            }
            case SLOPE_FLOOR -> slope(x1, y1, z1, x2, z2, y3, options, axisLimit, out);
            case CIRCLE -> circle(x1, y1, z1, x2, y2, z2, options, out);
            case CYLINDER -> cylinder(x1, y1, z1, x2, y2, z2, x3, y3, z3, options, out);
            case CONE -> cone(x1, y1, z1, x2, y2, z2, x3, y3, z3, options, out);
            case SPHERE -> sphere(x1, y1, z1, x2, z2, y3, options, out);
            default -> throw new IllegalStateException("Unhandled build mode " + mode);
        }
        return true;
    }

    // long because the client can send any int
    private static int limit(int from, int to, int max) {
        long length = (long) to - from;
        if (length >= max) return from + max - 1;
        if (-length >= max) return from - max + 1;
        return to;
    }

    private static int step(int from, int to) {
        return from < to ? 1 : -1;
    }

    private static void lineX(int x1, int x2, int y, int z, PositionSink out) {
        int step = step(x1, x2);
        for (int i = 0, x = x1; i <= Math.abs(x2 - x1); i++, x += step) out.accept(x, y, z);
    }

    private static void lineY(int y1, int y2, int x, int z, PositionSink out) {
        int step = step(y1, y2);
        for (int i = 0, y = y1; i <= Math.abs(y2 - y1); i++, y += step) out.accept(x, y, z);
    }

    private static void lineZ(int z1, int z2, int x, int y, PositionSink out) {
        int step = step(z1, z2);
        for (int i = 0, z = z1; i <= Math.abs(z2 - z1); i++, z += step) out.accept(x, y, z);
    }

    private static void line(int x1, int y1, int z1, int x2, int y2, int z2, PositionSink out) {
        if (x1 != x2) lineX(x1, x2, y1, z1, out);
        else if (y1 != y2) lineY(y1, y2, x1, z1, out);
        else lineZ(z1, z2, x1, y1, out);
    }

    private static void wallAlongZ(int x, int y1, int y2, int z1, int z2, PositionSink out) {
        int step = step(z1, z2);
        for (int i = 0, z = z1; i <= Math.abs(z2 - z1); i++, z += step) lineY(y1, y2, x, z, out);
    }

    private static void wallAlongX(int x1, int x2, int y1, int y2, int z, PositionSink out) {
        int step = step(x1, x2);
        for (int i = 0, x = x1; i <= Math.abs(x2 - x1); i++, x += step) lineY(y1, y2, x, z, out);
    }

    private static void wall(int x1, int y1, int z1, int x2, int y2, int z2, ShapeOptions options, PositionSink out) {
        if (x1 == x2) {
            if (options.filled()) {
                wallAlongZ(x1, y1, y2, z1, z2, out);
            } else {
                lineZ(z1, z2, x1, y1, out);
                lineZ(z1, z2, x1, y2, out);
                lineY(y1, y2, x1, z1, out);
                lineY(y1, y2, x1, z2, out);
            }
        } else if (options.filled()) {
            wallAlongX(x1, x2, y1, y2, z1, out);
        } else {
            lineX(x1, x2, y1, z1, out);
            lineX(x1, x2, y2, z1, out);
            lineY(y1, y2, x1, z1, out);
            lineY(y1, y2, x2, z1, out);
        }
    }

    private static void floor(int x1, int x2, int y, int z1, int z2, PositionSink out) {
        int step = step(x1, x2);
        for (int i = 0, x = x1; i <= Math.abs(x2 - x1); i++, x += step) lineZ(z1, z2, x, y, out);
    }

    private static void hollowFloor(int x1, int x2, int y, int z1, int z2, PositionSink out) {
        lineX(x1, x2, y, z1, out);
        lineX(x1, x2, y, z2, out);
        lineZ(z1, z2, x1, y, out);
        lineZ(z1, z2, x2, y, out);
    }

    private static void cube(int x1, int y1, int z1, int x2, int y2, int z2, ShapeOptions options, PositionSink out) {
        switch (options.cubeFill()) {
            case CUBE_FULL -> {
                int step = step(x1, x2);
                for (int i = 0, x = x1; i <= Math.abs(x2 - x1); i++, x += step) wallAlongZ(x, y1, y2, z1, z2, out);
            }
            case CUBE_HOLLOW -> {
                wallAlongZ(x1, y1, y2, z1, z2, out);
                wallAlongZ(x2, y1, y2, z1, z2, out);
                wallAlongX(x1, x2, y1, y2, z1, out);
                wallAlongX(x1, x2, y1, y2, z2, out);
                floor(x1, x2, y1, z1, z2, out);
                floor(x1, x2, y2, z1, z2, out);
            }
            case CUBE_SKELETON -> {
                lineX(x1, x2, y1, z1, out);
                lineX(x1, x2, y1, z2, out);
                lineX(x1, x2, y2, z1, out);
                lineX(x1, x2, y2, z2, out);
                lineY(y1, y2, x1, z1, out);
                lineY(y1, y2, x1, z2, out);
                lineY(y1, y2, x2, z1, out);
                lineY(y1, y2, x2, z2, out);
                lineZ(z1, z2, x1, y1, out);
                lineZ(z1, z2, x1, y2, out);
                lineZ(z1, z2, x2, y1, out);
                lineZ(z1, z2, x2, y2, out);
            }
            default -> { /* not a cube option: nothing to build */ }
        }
    }

    private static void diagonal(int x1, int y1, int z1, int x2, int y2, int z2, PositionSink out) {
        int steps = Math.max(Math.abs(x2 - x1), Math.max(Math.abs(y2 - y1), Math.abs(z2 - z1)));
        for (int i = 0; i <= steps; i++) {
            out.accept(between(x1, x2, i, steps), between(y1, y2, i, steps), between(z1, z2, i, steps));
        }
    }

    private static int between(int from, int to, int step, int steps) {
        if (steps == 0) return from;
        int offset = (2 * step * Math.abs(to - from) + steps) / (2 * steps);
        return to >= from ? from + offset : from - offset;
    }

    private static void slope(int x1, int y1, int z1, int x2, int z2, int top, ShapeOptions options,
                              int axisLimit, PositionSink out) {
        boolean zIsLonger = Math.abs(z2 - z1) > Math.abs(x2 - x1);
        boolean riseAlongX = options.raisedEdge() == ActionOption.SHORT_EDGE ? !zIsLonger : zIsLonger;
        if (riseAlongX) {
            int lowest = Math.min(z1, z2);
            int highest = Math.min(Math.max(z1, z2), lowest + axisLimit - 1);
            for (int z = lowest; z <= highest; z++) {
                int row = z;
                diagonal(x1, y1, z1, x2, top, z1, (x, y, ignored) -> out.accept(x, y, row));
            }
        } else {
            int lowest = Math.min(x1, x2);
            int highest = Math.min(Math.max(x1, x2), lowest + axisLimit - 1);
            for (int x = lowest; x <= highest; x++) {
                int row = x;
                diagonal(x1, y1, z1, x1, top, z2, (ignored, y, z) -> out.accept(row, y, z));
            }
        }
    }

    // faces along x if both clicks have the same x, like a wall
    private static boolean facesX(int x1, int x2) {
        return x1 == x2;
    }

    private static void circle(int x1, int y1, int z1, int x2, int y2, int z2, ShapeOptions options, PositionSink out) {
        if (!options.vertical()) {
            ellipse(x1, z1, x2, z2, options, out, (a, b) -> out.accept(a, y1, b));
        } else if (facesX(x1, x2)) {
            ellipse(y1, z1, y2, z2, options, out, (a, b) -> out.accept(x1, a, b));
        } else {
            ellipse(x1, y1, x2, y2, options, out, (a, b) -> out.accept(a, b, z1));
        }
    }

    private static void ellipse(int a1, int b1, int a2, int b2, ShapeOptions options, PositionSink budget, Plane out) {
        if (!options.fromCorner()) {
            a1 -= a2 - a1;
            b1 -= b2 - b1;
        }
        int lengthA = Math.abs(a2 - a1);
        int lengthB = Math.abs(b2 - b1);
        RoundAxis axisA = new RoundAxis(lengthA + 1);
        RoundAxis axisB = new RoundAxis(lengthB + 1);
        for (int i = 0; i <= lengthA; i++) {
            for (int k = 0; k <= lengthB; k++) {
                if (!RoundAxis.inside(axisA.at(i), axisB.at(k))
                        || !options.filled() && !RoundAxis.edge(axisA, i, axisB, k)) {
                    budget.skip();
                    continue;
                }
                out.accept(a1 + i * step(a1, a2), b1 + k * step(b1, b2));
            }
        }
    }

    private static void cylinder(int x1, int y1, int z1, int x2, int y2, int z2, int x3, int y3, int z3,
                                 ShapeOptions options, PositionSink out) {
        boolean alongX = options.vertical() && facesX(x1, x2);
        boolean alongZ = options.vertical() && !alongX;
        int from = alongX ? x1 : alongZ ? z1 : y1;
        int to = alongX ? x3 : alongZ ? z3 : y3;
        for (int i = Math.min(from, to); i <= Math.max(from, to); i++) {
            int layer = i;
            circle(x1, y1, z1, x2, y2, z2, options, new PositionSink() {
                @Override
                public void accept(int x, int y, int z) {
                    out.accept(alongX ? layer : x, alongX || alongZ ? y : layer, alongZ ? layer : z);
                }

                @Override
                public void skip() {
                    out.skip();
                }
            });
        }
    }

    private static void cone(int x1, int y1, int z1, int x2, int y2, int z2, int x3, int y3, int z3,
                             ShapeOptions options, PositionSink out) {
        if (!options.vertical()) {
            cone(x1, z1, x2, z2, y1, y3, options, out, (a, b, c) -> out.accept(a, c, b));
        } else if (facesX(x1, x2)) {
            cone(y1, z1, y2, z2, x1, x3, options, out, (a, b, c) -> out.accept(c, a, b));
        } else {
            cone(x1, y1, x2, y2, z1, z3, options, out, out);
        }
    }

    private static void cone(int a1, int b1, int a2, int b2, int base, int tip, ShapeOptions options,
                             PositionSink budget, PositionSink out) {
        if (!options.fromCorner()) {
            a1 -= a2 - a1;
            b1 -= b2 - b1;
        }
        int minA = Math.min(a1, a2);
        int minB = Math.min(b1, b2);
        int sizeA = Math.abs(a2 - a1) + 1;
        int sizeB = Math.abs(b2 - b1) + 1;
        int layers = Math.abs(tip - base) + 1;
        for (int layer = 0; layer < layers; layer++) {
            RoundAxis axisA = coneAxis(sizeA, layer, layers);
            RoundAxis axisB = coneAxis(sizeB, layer, layers);
            RoundAxis nextA = coneAxis(sizeA, layer + 1, layers);
            RoundAxis nextB = coneAxis(sizeB, layer + 1, layers);
            int c = tip >= base ? base + layer : base - layer;
            for (int a = 0; a < sizeA; a++) {
                for (int b = 0; b < sizeB; b++) {
                    boolean inside = RoundAxis.inside(axisA.at(a), axisB.at(b));
                    boolean hidden = !options.filled() && !RoundAxis.edge(axisA, a, axisB, b)
                            && layer + 1 < layers && RoundAxis.inside(nextA.at(a), nextB.at(b));
                    if (inside && !hidden) out.accept(minA + a, minB + b, c);
                    else budget.skip();
                }
            }
        }
    }

    private static RoundAxis coneAxis(int size, int layer, int layers) {
        double scale = layers == 1 ? 1 : Math.max(0, 1 - layer / (layers - 1.0));
        return new RoundAxis(size, (size - 1) / 2.0 * scale);
    }

    private static void sphere(int x1, int y1, int z1, int x2, int z2, int y2, ShapeOptions options, PositionSink out) {
        if (!options.fromCorner()) {
            x1 -= x2 - x1;
            y1 -= y2 - y1;
            z1 -= z2 - z1;
        }
        int lengthX = Math.abs(x2 - x1);
        int lengthY = Math.abs(y2 - y1);
        int lengthZ = Math.abs(z2 - z1);
        RoundAxis axisX = new RoundAxis(lengthX + 1);
        RoundAxis axisY = new RoundAxis(lengthY + 1);
        RoundAxis axisZ = new RoundAxis(lengthZ + 1);
        for (int i = 0; i <= lengthX; i++) {
            for (int k = 0; k <= lengthZ; k++) {
                double flat = axisX.at(i) + axisZ.at(k);
                for (int j = 0; j <= lengthY; j++) {
                    boolean inside = RoundAxis.inside(flat, axisY.at(j));
                    boolean enclosed = !options.filled()
                            && (lengthY == 0 || RoundAxis.inside(flat, axisY.outer(j)))
                            && RoundAxis.inside(axisX.outer(i) + axisZ.at(k), axisY.at(j))
                            && RoundAxis.inside(axisX.at(i) + axisZ.outer(k), axisY.at(j));
                    if (inside && !enclosed) {
                        out.accept(x1 + i * step(x1, x2), y1 + j * step(y1, y2), z1 + k * step(z1, z2));
                    } else {
                        out.skip();
                    }
                }
            }
        }
    }

    @FunctionalInterface
    private interface Plane {
        void accept(int a, int b);
    }
}
