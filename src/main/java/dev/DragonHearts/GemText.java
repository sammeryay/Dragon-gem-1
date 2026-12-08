package dev.dragonhearts;

import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.configuration.file.FileConfiguration;

/** Ability names and colors, read from config.yml (shared by the item tooltip and the chat messages). */
final class GemText {

    private GemText() { }

    static String key(GemState.Slot slot) {
        return switch (slot) {
            case LEFT -> "breath";
            case MIDDLE -> "maw";
            case RIGHT -> "roar";
        };
    }

    static String name(FileConfiguration c, GemState.Slot slot) {
        String def = switch (slot) {
            case LEFT -> "Void Breath";
            case MIDDLE -> "Devouring Maw";
            case RIGHT -> "Dread Roar";
        };
        return c.getString("dragon-gem.abilities." + key(slot) + ".name", def);
    }

    static String colorHex(FileConfiguration c, GemState.Slot slot) {
        String def = switch (slot) {
            case LEFT -> "#C77DFF";
            case MIDDLE -> "#9D4EDD";
            case RIGHT -> "#FF4DFF";
        };
        return c.getString("dragon-gem.abilities." + key(slot) + ".color", def);
    }

    static TextColor color(FileConfiguration c, GemState.Slot slot) {
        TextColor parsed = TextColor.fromHexString(colorHex(c, slot));
        return parsed != null ? parsed : NamedTextColor.LIGHT_PURPLE;
    }
}
