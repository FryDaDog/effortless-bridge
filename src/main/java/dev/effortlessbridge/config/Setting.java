package dev.effortlessbridge.config;

// names used in the sync packet, and our config.yml paths
public enum Setting {
    SURVIVAL_REACH("survivalReach", "max-reach", 32, 1000),
    SURVIVAL_MAX_BLOCKS("survivalMaxBlocksPlaced", "max-blocks-placed", 2000, 100_000),
    SURVIVAL_MAX_AXIS("survivalMaxBlocksPerAxis", "survival.max-blocks-per-axis", 64, 1000),
    SURVIVAL_MAX_MIRROR("survivalMaxMirrorSize", "survival.max-mirror-size", 256, 1000),
    SURVIVAL_MAX_ARRAY_COUNT("survivalMaxArrayCount", "survival.max-array-count", 64, 1000),
    SURVIVAL_MAX_ARRAY_OFFSET("survivalMaxArrayOffset", "survival.max-array-offset", 64, 1000),
    SURVIVAL_ALLOW_BREAKING("survivalAllowBreaking", "allow-survival-break", true),
    SURVIVAL_ONLY_PLACED("survivalOnlyPlacedBlocks", "survival.only-break-blocks-placed-in-session", true),
    SURVIVAL_MAX_HARDNESS("survivalMaxHardness", "survival.max-hardness", -1f),
    SURVIVAL_REQUIRE_TOOLS("survivalRequireTools", "survival.require-tools", false),
    SURVIVAL_USE_DURABILITY("survivalUseDurability", "survival.use-durability", false),
    SHOW_WELCOME("showWelcomeMessage", "messages.welcome", true),
    SHOW_MODE_HINT("showBuildModeHint", "messages.build-mode-hint", true),
    CREATIVE_REACH("creativeReach", "creative.max-reach", 200, 1000),
    CREATIVE_MAX_BLOCKS("creativeMaxBlocksPlaced", "creative.max-blocks-placed", 50_000, 100_000),
    CREATIVE_MAX_AXIS("creativeMaxBlocksPerAxis", "creative.max-blocks-per-axis", 1000, 1000),
    CREATIVE_MAX_MIRROR("creativeMaxMirrorSize", "creative.max-mirror-size", 256, 1000),
    CREATIVE_MAX_ARRAY_COUNT("creativeMaxArrayCount", "creative.max-array-count", 256, 1000),
    CREATIVE_MAX_ARRAY_OFFSET("creativeMaxArrayOffset", "creative.max-array-offset", 256, 1000);

    final String jsonKey;
    final String path;
    final Object fallback;
    private final int max;

    Setting(String jsonKey, String path, Object fallback) {
        this(jsonKey, path, fallback, 0);
    }

    Setting(String jsonKey, String path, Object fallback, int max) {
        this.jsonKey = jsonKey;
        this.path = path;
        this.fallback = fallback;
        this.max = max;
    }

    Object clean(Object raw) {
        if (fallback instanceof Boolean) return raw instanceof Boolean ? raw : null;
        if (!(raw instanceof Number number)) return null;
        if (fallback instanceof Integer) return Math.clamp(number.longValue(), 1, max);
        float value = number.floatValue();
        return Float.isFinite(value) ? value : null;
    }
}
