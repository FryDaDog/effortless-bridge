package dev.effortlessbridge.modifier;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

public final class ModifierJson {
    private static final int MAX_MODIFIERS = 64;
    // max in the client gui
    private static final int MAX_SLICES = 32;
    private static final int MAX_DIMENSION_LENGTH = 256;

    private ModifierJson() {}

    public static String write(List<Modifier> modifiers) {
        JsonArray array = new JsonArray();
        for (Modifier modifier : modifiers) {
            JsonObject json = new JsonObject();
            json.addProperty("enabled", modifier.enabled());
            json.addProperty("dimension", modifier.dimension());
            switch (modifier) {
                case Modifier.Mirror mirror -> {
                    json.addProperty("type", "mirror");
                    json.addProperty("mirrorX", mirror.mirrorX());
                    json.addProperty("mirrorY", mirror.mirrorY());
                    json.addProperty("mirrorZ", mirror.mirrorZ());
                    writeArea(json, mirror.originX(), mirror.originY(), mirror.originZ(), mirror.size());
                }
                case Modifier.Array repeat -> {
                    json.addProperty("type", "array");
                    json.addProperty("count", repeat.count());
                    json.addProperty("offsetX", repeat.offsetX());
                    json.addProperty("offsetY", repeat.offsetY());
                    json.addProperty("offsetZ", repeat.offsetZ());
                }
                case Modifier.Radial radial -> {
                    json.addProperty("type", "radial_mirror");
                    json.addProperty("slices", radial.slices());
                    json.addProperty("mirrorSlices", radial.mirrorSlices());
                    writeArea(json, radial.originX(), radial.originY(), radial.originZ(), radial.size());
                }
            }
            array.add(json);
        }
        return array.toString();
    }

    private static void writeArea(JsonObject json, double x, double y, double z, int size) {
        json.addProperty("originX", x);
        json.addProperty("originY", y);
        json.addProperty("originZ", z);
        json.addProperty("size", size);
    }

    public static List<Modifier> read(String text) {
        List<Modifier> modifiers = new ArrayList<>();
        JsonElement root;
        try {
            root = JsonParser.parseString(text);
        } catch (JsonParseException e) {
            return modifiers;
        }
        if (!root.isJsonArray()) return modifiers;
        for (JsonElement element : root.getAsJsonArray()) {
            if (modifiers.size() == MAX_MODIFIERS) break;
            Modifier modifier = element.isJsonObject() ? readOne(element.getAsJsonObject()) : null;
            if (modifier != null) modifiers.add(modifier);
        }
        return modifiers;
    }

    private static @Nullable Modifier readOne(JsonObject json) {
        boolean enabled = flag(json, "enabled", true);
        String dimension = text(json, "dimension");
        if (dimension.length() > MAX_DIMENSION_LENGTH) return null;
        double x = decimal(json, "originX", 0);
        double y = decimal(json, "originY", 64);
        double z = decimal(json, "originZ", 0);
        int size = number(json, "size", 40);
        return switch (text(json, "type")) {
            case "mirror" -> new Modifier.Mirror(enabled, dimension,
                    flag(json, "mirrorX", true), flag(json, "mirrorY", false), flag(json, "mirrorZ", false), x, y, z, size);
            case "array" -> new Modifier.Array(enabled, dimension, number(json, "count", 1),
                    number(json, "offsetX", 1), number(json, "offsetY", 0), number(json, "offsetZ", 0));
            case "radial_mirror" -> new Modifier.Radial(enabled, dimension,
                    Math.min(number(json, "slices", 4), MAX_SLICES), flag(json, "mirrorSlices", false), x, y, z, size);
            default -> null;
        };
    }

    private static @Nullable JsonPrimitive primitive(JsonObject json, String key) {
        return json.get(key) instanceof JsonPrimitive value ? value : null;
    }

    private static boolean flag(JsonObject json, String key, boolean fallback) {
        JsonPrimitive value = primitive(json, key);
        return value != null && value.isBoolean() ? value.getAsBoolean() : fallback;
    }

    private static String text(JsonObject json, String key) {
        JsonPrimitive value = primitive(json, key);
        return value != null && value.isString() ? value.getAsString() : "";
    }

    private static double decimal(JsonObject json, String key, double fallback) {
        JsonPrimitive value = primitive(json, key);
        if (value == null || !value.isNumber()) return fallback;
        double number = value.getAsDouble();
        return Double.isFinite(number) ? number : fallback;
    }

    private static int number(JsonObject json, String key, int fallback) {
        return (int) decimal(json, key, fallback);
    }
}
