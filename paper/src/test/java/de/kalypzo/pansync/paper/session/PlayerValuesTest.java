package de.kalypzo.pansync.paper.session;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import net.kyori.adventure.key.Key;
import org.bukkit.NamespacedKey;
import org.junit.jupiter.api.Test;

class PlayerValuesTest {

    private static boolean own(String key, Key... worn) {
        return PlayerValues.own(NamespacedKey.fromString(key), Set.of(worn));
    }

    @Test
    void whatTheGameSetsItselfIsNotSaved() {
        assertThat(own("minecraft:effect.health_boost")).isFalse();
        assertThat(own("minecraft:creative_mode_entity_range")).isFalse();
        assertThat(own("minecraft:armor.helmet")).isFalse();
        assertThat(own("minecraft:enchantment.swift_sneak/legs")).isFalse();
        assertThat(own("plugin:plate", Key.key("plugin:plate"))).isFalse();
    }

    @Test
    void modifiersOfPluginsAndCommandsAreSaved() {
        assertThat(own("plugin:skill/health")).isTrue();
        assertThat(own("minecraft:from_a_command")).isTrue();
        assertThat(own("plugin:legs")).isTrue();
    }
}
