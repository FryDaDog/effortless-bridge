package dev.effortlessbridge.shape;

public record ShapeOptions(ActionOption fill, ActionOption cubeFill, ActionOption raisedEdge,
                           ActionOption circleStart, ActionOption orientation) {

    public static final ShapeOptions DEFAULT = new ShapeOptions(ActionOption.FULL, ActionOption.CUBE_FULL,
            ActionOption.SHORT_EDGE, ActionOption.CIRCLE_START_CORNER, ActionOption.HORIZONTAL);

    boolean filled() {
        return fill == ActionOption.FULL;
    }

    boolean fromCorner() {
        return circleStart == ActionOption.CIRCLE_START_CORNER;
    }

    boolean vertical() {
        return orientation == ActionOption.VERTICAL;
    }
}
