package dev.redeemedgem;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;

/** Builds and recognizes the Redeemed Gem item. */
public final class ItemManager {

    private static final String TYPE = "redeemed_gem";

    private final RedeemedGemPlugin plugin;
    private final NamespacedKey typeKey;
    private final MiniMessage mm = MiniMessage.miniMessage();

    public ItemManager(RedeemedGemPlugin plugin) {
        this.plugin = plugin;
        this.typeKey = new NamespacedKey(plugin, "item_type");
    }

    /** Builds a fresh Redeemed Gem from config.yml. */
    public ItemStack createGem() {
        FileConfiguration c = plugin.getConfig();

        Material material = Material.ECHO_SHARD;
        Material m = Material.matchMaterial(c.getString("items.redeemed_gem.material", "ECHO_SHARD"));
        if (m != null && m.isItem()) {
            material = m;
        }

        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();

        meta.displayName(mm.deserialize(c.getString("items.redeemed_gem.name",
                "<!italic><#FFB300><bold>Redeemed</bold></#FFB300> <gradient:#FFB300:#FFE066>Gem</gradient>")));
        meta.lore(lore());
        meta.setMaxStackSize(1);

        NamespacedKey model = NamespacedKey.fromString(
                c.getString("items.redeemed_gem.item-model", "redeemedgem:redeemed_gem"));
        if (model != null) {
            meta.setItemModel(model);
        }
        String style = c.getString("items.redeemed_gem.tooltip-style", "");
        if (style != null && !style.isEmpty()) {
            NamespacedKey styleKey = NamespacedKey.fromString(style);
            if (styleKey != null) {
                meta.setTooltipStyle(styleKey);
            }
        }

        meta.getPersistentDataContainer().set(typeKey, PersistentDataType.STRING, TYPE);
        stack.setItemMeta(meta);
        return stack;
    }

    /** True if this stack is a Redeemed Gem. */
    public boolean isGem(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return false;
        }
        String id = item.getItemMeta().getPersistentDataContainer().get(typeKey, PersistentDataType.STRING);
        return TYPE.equals(id);
    }

    // ------------------------------------------------------------------
    // Tooltip: Passives, then the Ability (middle), then the Powers (left and right)
    // ------------------------------------------------------------------

    private List<Component> lore() {
        FileConfiguration c = plugin.getConfig();
        String p = "redeemed-gem.";
        List<Component> lore = new ArrayList<>();

        // "(Mythic)" in purple right under the name, like on the Flux Gem.
        String rarity = c.getString("items.redeemed_gem.rarity", "Mythic");
        if (rarity != null && !rarity.isEmpty()) {
            String rarityHex = c.getString("items.redeemed_gem.rarity-color", "#9E6DD7");
            lore.add(mm.deserialize("<!italic><" + rarityHex + ">(" + escape(rarity) + ")</" + rarityHex + ">"));
        }
        String tagline = c.getString("items.redeemed_gem.tagline", "Unchained");
        lore.add(mm.deserialize("<!italic><white><bold>" + escape(tagline) + "</bold></white>"));
        // A line of spaces: the tooltip is as wide as its widest line, so this stops it being slim.
        int pad = Math.max(0, c.getInt("items.redeemed_gem.tooltip-padding-spaces", 36));
        lore.add(pad > 0 ? Component.text(" ".repeat(pad)) : Component.empty());

        lore.add(heading(c, "passives", "Passives", "#FFE9A8"));
        lore.add(passive("Double Crit"));
        lore.add(passive("Fall Damage Immunity"));
        lore.add(passive(trim(c.getDouble(p + "passives.hearts.hearts", 15)) + " Permanent Hearts"));
        lore.add(passive("Hero of the Village"));
        lore.add(Component.empty());

        lore.add(heading(c, "ability", "Ability", "#FFD27A"));
        lore.add(abilityLine(c, GemText.Ability.BOOGIE_WOOGIE));
        lore.add(Component.empty());

        lore.add(heading(c, "powers", "Powers", "#FFD27A"));
        lore.add(abilityLine(c, GemText.Ability.CLEAVE));
        lore.add(abilityLine(c, GemText.Ability.DISMANTLE));
        lore.add(Component.empty());
        lore.add(abilityLine(c, GemText.Ability.ICE_FORMATION));

        if (c.getBoolean(p + "soulbound", true)) {
            lore.add(Component.empty());
            lore.add(mm.deserialize("<!italic><dark_gray>Soulbound"));
        }
        return lore;
    }

    private Component heading(FileConfiguration c, String iconKey, String text, String hex) {
        String icon = c.getString("redeemed-gem.icons." + iconKey, "");
        String prefix = (icon == null || icon.isEmpty()) ? "" : icon + " ";
        return mm.deserialize("<!italic>" + prefix + "<" + hex + "><bold>" + text + "</bold></" + hex + ">");
    }

    private Component passive(String text) {
        return mm.deserialize("<!italic><gray>- " + escape(text));
    }

    /** "- [icon] Name  hint". The icon sits outside the color tag so it keeps its own colors. */
    private Component abilityLine(FileConfiguration c, GemText.Ability a) {
        String name = escape(GemText.name(c, a));
        String hex = GemText.colorHex(c, a);
        String icon = c.getString("redeemed-gem.icons.line-" + a.key(), "");
        String iconPart = (icon == null || icon.isEmpty()) ? "" : "<white>" + icon + "</white> ";
        String hint = c.getBoolean("redeemed-gem.show-hints", true)
                ? " <dark_gray>(" + escape(a.hint()) + ")</dark_gray>" : "";
        return mm.deserialize("<!italic><gray>- </gray>" + iconPart + "<" + hex + ">" + name + "</" + hex + ">" + hint);
    }

    /** Stops config text from being read as MiniMessage tags. */
    private static String escape(String s) {
        return s.replace("<", "\\<");
    }

    /** 15.0 -> "15", 7.5 -> "7.5" */
    private static String trim(double v) {
        return v == Math.floor(v) ? String.valueOf((long) v) : String.valueOf(v);
    }
}
