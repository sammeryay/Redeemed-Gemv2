package dev.redeemedgem;

import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.configuration.file.FileConfiguration;

/** Ability names, colors and hints, read from config.yml (shared by the tooltip and the chat messages). */
final class GemText {

    private GemText() { }

    /** The four powers. Left has two variations that share the charges. */
    enum Ability {
        CLEAVE(GemState.Slot.LEFT, "cleave", "Cleave", "#FFD24A", "Hit a player"),
        DISMANTLE(GemState.Slot.LEFT, "dismantle", "Dismantle", "#FFC21A", "Hit the air, needs all charges"),
        BOOGIE_WOOGIE(GemState.Slot.MIDDLE, "boogie-woogie", "Boogie Woogie", "#FFB020", "Double right click, offhand"),
        ICE_FORMATION(GemState.Slot.RIGHT, "ice-formation", "Ice Formation", "#8CEBFF", "Right click");

        private final GemState.Slot slot;
        private final String key;
        private final String defName;
        private final String defColor;
        private final String hint;

        Ability(GemState.Slot slot, String key, String defName, String defColor, String hint) {
            this.slot = slot;
            this.key = key;
            this.defName = defName;
            this.defColor = defColor;
            this.hint = hint;
        }

        GemState.Slot slot() {
            return slot;
        }

        String key() {
            return key;
        }

        /** Config path of this ability's section, with a trailing dot. */
        String base() {
            return "redeemed-gem.abilities." + key + ".";
        }

        String hint() {
            return hint;
        }
    }

    static String name(FileConfiguration c, Ability a) {
        return c.getString(a.base() + "name", a.defName);
    }

    static String colorHex(FileConfiguration c, Ability a) {
        return c.getString(a.base() + "color", a.defColor);
    }

    static TextColor color(FileConfiguration c, Ability a) {
        TextColor parsed = TextColor.fromHexString(colorHex(c, a));
        return parsed != null ? parsed : NamedTextColor.GOLD;
    }
}
