package dev.effortlessbridge.shape;

public interface PositionSink {

    void accept(int x, int y, int z);

    // rejected candidates count as work too
    default void skip() {}

    // thrown to stop early
    final class Full extends RuntimeException {
        public static final Full INSTANCE = new Full();

        private Full() {
            super("position budget used up", null, false, false);
        }
    }
}
