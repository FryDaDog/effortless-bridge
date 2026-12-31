package dev.effortlessbridge.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Function;

public final class Settings {
    private final Map<Setting, Object> values;

    private Settings(Map<Setting, Object> values) {
        this.values = values;
    }

    public static Settings load(Function<String, Object> source) {
        Map<Setting, Object> values = new EnumMap<>(Setting.class);
        for (Setting setting : Setting.values()) {
            Object value = setting.clean(source.apply(setting.path));
            values.put(setting, value != null ? value : setting.fallback);
        }
        return new Settings(values);
    }

    public int number(Setting setting) {
        return (Integer) values.get(setting);
    }

    public float decimal(Setting setting) {
        return (Float) values.get(setting);
    }

    public boolean flag(Setting setting) {
        return (Boolean) values.get(setting);
    }

    public Limits limits(boolean creative) {
        return creative
                ? new Limits(number(Setting.CREATIVE_REACH), number(Setting.CREATIVE_MAX_BLOCKS), number(Setting.CREATIVE_MAX_AXIS),
                        number(Setting.CREATIVE_MAX_MIRROR), number(Setting.CREATIVE_MAX_ARRAY_COUNT), number(Setting.CREATIVE_MAX_ARRAY_OFFSET))
                : new Limits(number(Setting.SURVIVAL_REACH), number(Setting.SURVIVAL_MAX_BLOCKS), number(Setting.SURVIVAL_MAX_AXIS),
                        number(Setting.SURVIVAL_MAX_MIRROR), number(Setting.SURVIVAL_MAX_ARRAY_COUNT), number(Setting.SURVIVAL_MAX_ARRAY_OFFSET));
    }

    public Settings withoutSurvivalLimits() {
        Map<Setting, Object> copy = new EnumMap<>(values);
        copy.put(Setting.SURVIVAL_REACH, values.get(Setting.CREATIVE_REACH));
        copy.put(Setting.SURVIVAL_MAX_BLOCKS, values.get(Setting.CREATIVE_MAX_BLOCKS));
        copy.put(Setting.SURVIVAL_MAX_AXIS, values.get(Setting.CREATIVE_MAX_AXIS));
        copy.put(Setting.SURVIVAL_MAX_MIRROR, values.get(Setting.CREATIVE_MAX_MIRROR));
        copy.put(Setting.SURVIVAL_MAX_ARRAY_COUNT, values.get(Setting.CREATIVE_MAX_ARRAY_COUNT));
        copy.put(Setting.SURVIVAL_MAX_ARRAY_OFFSET, values.get(Setting.CREATIVE_MAX_ARRAY_OFFSET));
        copy.put(Setting.SURVIVAL_ALLOW_BREAKING, true);
        copy.put(Setting.SURVIVAL_ONLY_PLACED, false);
        copy.put(Setting.SURVIVAL_MAX_HARDNESS, -1f);
        return new Settings(copy);
    }

    public String toJson() {
        JsonObject json = new JsonObject();
        values.forEach((setting, value) -> json.add(setting.jsonKey,
                value instanceof Boolean flag ? new JsonPrimitive(flag) : new JsonPrimitive((Number) value)));
        return json.toString();
    }

    // Compares with what this admin was shown. With bypasslimits they see higher limits, which must not end up in the config.
    public Map<Setting, Object> changesIn(String json) {
        Map<Setting, Object> changes = new EnumMap<>(Setting.class);
        try {
            JsonObject object = JsonParser.parseString(json).getAsJsonObject();
            for (Setting setting : Setting.values()) {
                JsonElement element = object.get(setting.jsonKey);
                if (element == null || !element.isJsonPrimitive()) continue;
                JsonPrimitive primitive = element.getAsJsonPrimitive();
                Object raw = primitive.isBoolean() ? primitive.getAsBoolean()
                        : primitive.isNumber() ? (Number) primitive.getAsDouble() : null;
                Object value = setting.clean(raw);
                if (value != null && !value.equals(values.get(setting))) changes.put(setting, value);
            }
        } catch (JsonParseException | IllegalStateException | NumberFormatException e) {
            return Map.of();
        }
        return changes;
    }

    public static String pathOf(Setting setting) {
        return setting.path;
    }
}
