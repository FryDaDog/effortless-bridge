package dev.effortlessbridge.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.util.Map;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class SettingsTest {
    private static final Settings DEFAULTS = Settings.load(path -> null);

    @Test
    void shippedConfigHasEverySettingAtItsDefault() {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(new File("src/main/resources/config.yml"));
        for (Setting setting : Setting.values()) assertTrue(yaml.contains(Settings.pathOf(setting)), setting.name());
        assertEquals(DEFAULTS.toJson(), Settings.load(yaml::get).toJson());
    }

    @Test
    void onlyReportsWhatChanged() {
        assertEquals(Map.of(), DEFAULTS.changesIn(DEFAULTS.toJson()));
        String edited = DEFAULTS.toJson().replaceFirst("(\"survivalReach\":\\s*)32", "$1" + "48");
        assertEquals(Map.of(Setting.SURVIVAL_REACH, 48), DEFAULTS.changesIn(edited));
        assertEquals(Map.of(), DEFAULTS.changesIn("not json"));
    }

    @Test
    void bypassRaisesLimitsToCreative() {
        Settings bypass = DEFAULTS.withoutSurvivalLimits();
        assertEquals(DEFAULTS.limits(true), bypass.limits(false));
        assertFalse(bypass.flag(Setting.SURVIVAL_ONLY_PLACED));
    }
}
