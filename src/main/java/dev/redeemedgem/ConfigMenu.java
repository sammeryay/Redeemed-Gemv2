package dev.redeemedgem;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.function.Supplier;

/**
 * The in-game config menu, built with Paper's dialog API (Paper 1.21.7 or newer).
 * A main menu opens one page per area; Save writes config.yml and applies it straight away.
 */
public final class ConfigMenu {

    private static final String P = "redeemed-gem.";
    private static final TextColor GOLD = TextColor.color(0xFFC933);

    /** Reads the submitted inputs of one page and writes them into the config. */
    private interface SaveHandler {
        void save(DialogResponseView view, Player player);
    }

    private static final ClickCallback.Options ONCE = ClickCallback.Options.builder()
            .uses(1)
            .lifetime(ClickCallback.DEFAULT_LIFETIME)
            .build();

    private final RedeemedGemPlugin plugin;

    public ConfigMenu(RedeemedGemPlugin plugin) {
        this.plugin = plugin;
    }

    public void open(Player player) {
        player.showDialog(mainMenu());
    }

    // ------------------------------------------------------------------
    // Main menu
    // ------------------------------------------------------------------

    private Dialog mainMenu() {
        FileConfiguration c = plugin.getConfig();
        List<ActionButton> buttons = List.of(
                pageButton("Left: " + GemText.name(c, GemText.Ability.CLEAVE) + " & "
                                + GemText.name(c, GemText.Ability.DISMANTLE),
                        "Charges, recharge time, slash damage, range, how many slashes", this::leftPage),
                pageButton("Middle: " + GemText.name(c, GemText.Ability.BOOGIE_WOOGIE),
                        "Cooldown, swap radius, aimed or nearest", this::middlePage),
                pageButton("Right: " + GemText.name(c, GemText.Ability.ICE_FORMATION),
                        "Cooldown, radius, how long everyone stays frozen, frost screen", this::rightPage),
                pageButton("Passives", "Double crit, fall immunity, permanent hearts, Hero of the Village",
                        this::passivesPage),
                pageButton("General, HUD & particles",
                        "Soulbound, double click speed, armor, mobs, action bar, particles", this::generalPage)
        );
        ActionButton close = ActionButton.create(Component.text("Close", NamedTextColor.RED), null, 200, null);

        return Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text("RedeemedGem Config", GOLD))
                        .canCloseWithEscape(true)
                        .body(List.of(DialogBody.plainMessage(Component.text(
                                "Pick a section. Pressing Save writes config.yml and applies it right away. "
                                        + "Trusted players are never affected by the gem (use /redeemed trust).",
                                NamedTextColor.GRAY))))
                        .build())
                .type(DialogType.multiAction(buttons, close, 1)));
    }

    private ActionButton pageButton(String label, String tooltip, Supplier<Dialog> page) {
        return ActionButton.create(
                Component.text(label, GOLD),
                Component.text(tooltip),
                250,
                DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player player) {
                        Bukkit.getScheduler().runTask(plugin, () -> player.showDialog(page.get()));
                    }
                }, ONCE));
    }

    // ------------------------------------------------------------------
    // Pages
    // ------------------------------------------------------------------

    private Dialog leftPage() {
        FileConfiguration c = plugin.getConfig();
        String cl = GemText.Ability.CLEAVE.base();
        String di = GemText.Ability.DISMANTLE.base();
        String cn = GemText.name(c, GemText.Ability.CLEAVE);
        String dn = GemText.name(c, GemText.Ability.DISMANTLE);

        List<DialogInput> inputs = List.of(
                slider("ch_max", "Charges (the 3 in 2/3)", 1, 6, 1, c.getDouble(P + "charges.max", 3)),
                slider("ch_rech", "Seconds for one charge to come back", 1, 60, 1, c.getDouble(P + "charges.recharge-seconds", 10)),

                slider("c_dmg", cn + ": true damage per slash (hearts)", 0, 10, 0.5f, c.getDouble(cl + "slash-damage-hearts", 2)),
                slider("c_int", cn + ": seconds between slashes", 0.5f, 10, 0.5f, c.getDouble(cl + "slash-interval-seconds", 2)),
                slider("c_range", cn + ": it stops if the target gets this far (blocks)", 5, 60, 1, c.getDouble(cl + "max-range", 30)),

                slider("d_slashes", dn + ": slashes (times you hit the air)", 1, 12, 1, c.getDouble(di + "slashes", 6)),
                slider("d_dmg", dn + ": damage per slash (hearts)", 0, 5, 0.25f, c.getDouble(di + "damage-hearts", 0.5)),
                slider("d_range", dn + ": how far a slash goes (blocks)", 5, 50, 1, c.getDouble(di + "range", 20)),
                slider("d_width", dn + ": how wide a slash is (blocks)", 0.5f, 4, 0.25f, c.getDouble(di + "width", 1.2)),
                slider("d_idle", dn + ": seconds you can wait between slashes", 1, 15, 1, c.getDouble(di + "idle-timeout-seconds", 6)),
                slider("d_gap", dn + ": fastest you can slash (ticks)", 0, 20, 1, c.getDouble(di + "min-interval-ticks", 4))
        );
        return page(cn + " & " + dn,
                cn + " = hit a player once and it slashes by itself, spending a charge each time. " + dn
                        + " = needs every charge, then hit the air to send out slashes. Both use the same charges.",
                inputs, (view, p) -> {
                    FileConfiguration cfg = plugin.getConfig();
                    setInt(view, cfg, "ch_max", P + "charges.max");
                    setNumber(view, cfg, "ch_rech", P + "charges.recharge-seconds", 1);
                    setNumber(view, cfg, "c_dmg", cl + "slash-damage-hearts", 0.5);
                    setNumber(view, cfg, "c_int", cl + "slash-interval-seconds", 0.5);
                    setNumber(view, cfg, "c_range", cl + "max-range", 1);
                    setInt(view, cfg, "d_slashes", di + "slashes");
                    setNumber(view, cfg, "d_dmg", di + "damage-hearts", 0.25);
                    setNumber(view, cfg, "d_range", di + "range", 1);
                    setNumber(view, cfg, "d_width", di + "width", 0.25);
                    setNumber(view, cfg, "d_idle", di + "idle-timeout-seconds", 1);
                    setInt(view, cfg, "d_gap", di + "min-interval-ticks");
                });
    }

    private Dialog middlePage() {
        FileConfiguration c = plugin.getConfig();
        String bw = GemText.Ability.BOOGIE_WOOGIE.base();
        String bn = GemText.name(c, GemText.Ability.BOOGIE_WOOGIE);

        List<DialogInput> inputs = List.of(
                slider("m_cd", "Middle cooldown (seconds)", 1, 300, 1, c.getDouble(P + "cooldowns.middle", 45)),
                slider("m_radius", bn + ": swap radius (blocks)", 2, 40, 1, c.getDouble(bw + "radius", 10)),
                toggle("m_aim", bn + ": swap with whoever you're looking at (otherwise the nearest)",
                        c.getBoolean(bw + "prefer-aimed", true))
        );
        return page(bn,
                "Double right click with the gem in your offhand. You and an untrusted player in range swap places, "
                        + "with a burst of particles and a clap.",
                inputs, (view, p) -> {
                    FileConfiguration cfg = plugin.getConfig();
                    setNumber(view, cfg, "m_cd", P + "cooldowns.middle", 1);
                    setNumber(view, cfg, "m_radius", bw + "radius", 1);
                    setBool(view, cfg, "m_aim", bw + "prefer-aimed");
                });
    }

    private Dialog rightPage() {
        FileConfiguration c = plugin.getConfig();
        String ice = GemText.Ability.ICE_FORMATION.base();
        String in = GemText.name(c, GemText.Ability.ICE_FORMATION);

        List<DialogInput> inputs = List.of(
                slider("r_cd", "Right cooldown (seconds)", 1, 300, 1, c.getDouble(P + "cooldowns.right", 90)),
                slider("r_radius", in + ": radius (blocks)", 2, 15, 1, c.getDouble(ice + "radius", 5)),
                slider("r_dur", in + ": how long everyone inside stays frozen (seconds)", 1, 30, 1,
                        c.getDouble(ice + "duration-seconds", 5)),
                toggle("r_frost", in + ": frost around the frozen players' screen", c.getBoolean(ice + "frost-screen", true))
        );
        return page(in,
                "Right click with the gem in your main hand. Every untrusted player inside the circle is frozen in "
                        + "place until it ends. The frost needs the resource pack.",
                inputs, (view, p) -> {
                    FileConfiguration cfg = plugin.getConfig();
                    setNumber(view, cfg, "r_cd", P + "cooldowns.right", 1);
                    setNumber(view, cfg, "r_radius", ice + "radius", 1);
                    setNumber(view, cfg, "r_dur", ice + "duration-seconds", 1);
                    setBool(view, cfg, "r_frost", ice + "frost-screen");
                });
    }

    private Dialog passivesPage() {
        FileConfiguration c = plugin.getConfig();
        String dc = P + "passives.double-crit.";
        String fi = P + "passives.fall-immunity.";
        String he = P + "passives.hearts.";
        String hv = P + "passives.hero-of-the-village.";

        List<DialogInput> inputs = List.of(
                toggle("dc_on", "Double crit", c.getBoolean(dc + "enabled", true)),
                slider("dc_chance", "Double crit: chance on each hit (percent)", 0, 100, 5, c.getDouble(dc + "chance-percent", 25)),
                slider("dc_mult", "Double crit: damage multiplier", 1, 5, 0.25f, c.getDouble(dc + "multiplier", 2)),
                toggle("dc_full", "Double crit: only fully charged swings", c.getBoolean(dc + "require-full-charge", true)),
                toggle("fi_on", "Fall damage immunity", c.getBoolean(fi + "enabled", true)),
                toggle("he_on", "Permanent hearts", c.getBoolean(he + "enabled", true)),
                slider("he_hearts", "Permanent hearts: how many (10 is the normal bar)", 1, 40, 1, c.getDouble(he + "hearts", 15)),
                toggle("hv_on", "Permanent Hero of the Village", c.getBoolean(hv + "enabled", true)),
                slider("hv_level", "Hero of the Village: level", 1, 5, 1, c.getDouble(hv + "level", 1)),
                toggle("perm_hotbar", "Hearts and Hero of the Village need the gem in the hotbar or offhand",
                        c.getBoolean(P + "passives.permanent-needs-hotbar", false))
        );
        return page("Passives",
                "Double crit and fall immunity need the gem in the hotbar or offhand. Hearts and Hero of the Village "
                        + "work with the gem anywhere in the inventory, unless you turn on the last switch.",
                inputs, (view, p) -> {
                    FileConfiguration cfg = plugin.getConfig();
                    setBool(view, cfg, "dc_on", dc + "enabled");
                    setNumber(view, cfg, "dc_chance", dc + "chance-percent", 5);
                    setNumber(view, cfg, "dc_mult", dc + "multiplier", 0.25);
                    setBool(view, cfg, "dc_full", dc + "require-full-charge");
                    setBool(view, cfg, "fi_on", fi + "enabled");
                    setBool(view, cfg, "he_on", he + "enabled");
                    setNumber(view, cfg, "he_hearts", he + "hearts", 1);
                    setBool(view, cfg, "hv_on", hv + "enabled");
                    setInt(view, cfg, "hv_level", hv + "level");
                    setBool(view, cfg, "perm_hotbar", P + "passives.permanent-needs-hotbar");
                });
    }

    private Dialog generalPage() {
        FileConfiguration c = plugin.getConfig();
        List<DialogInput> inputs = List.of(
                toggle("soulbound", "Soulbound (can't be dropped, stored or lost on death)", c.getBoolean(P + "soulbound", true)),
                slider("dc_ms", "Double click window (milliseconds)", 150, 1000, 50, c.getDouble(P + "double-click-ms", 400)),
                toggle("ignore_armor", "Dismantle damage ignores armor (Cleave is always true damage)", c.getBoolean(P + "ignore-armor", true)),
                toggle("mobs", "Abilities also hit mobs", c.getBoolean(P + "affect-mobs", false)),
                toggle("hints", "Show hints like \"Hit a player\" in the tooltip", c.getBoolean(P + "show-hints", true)),
                toggle("hud_on", "Show the Ready! / Active / time action bar", c.getBoolean(P + "hud.enabled", true)),
                slider("hud_ticks", "Action bar update speed (ticks)", 2, 20, 1, c.getDouble(P + "hud.update-ticks", 4)),

                toggle("pt_cleave", "Particles: " + GemText.name(c, GemText.Ability.CLEAVE),
                        c.getBoolean(GemText.Ability.CLEAVE.base() + "particles", true)),
                toggle("pt_dismantle", "Particles: " + GemText.name(c, GemText.Ability.DISMANTLE),
                        c.getBoolean(GemText.Ability.DISMANTLE.base() + "particles", true)),
                toggle("pt_boogie", "Particles: " + GemText.name(c, GemText.Ability.BOOGIE_WOOGIE),
                        c.getBoolean(GemText.Ability.BOOGIE_WOOGIE.base() + "particles", true)),
                toggle("pt_ice", "Particles: " + GemText.name(c, GemText.Ability.ICE_FORMATION),
                        c.getBoolean(GemText.Ability.ICE_FORMATION.base() + "particles", true)),
                slider("density", "Particle amount (1 = normal)", 0.2f, 3, 0.1f, c.getDouble(P + "particles.density", 1.0)),
                slider("psize", "Particle size (1 = normal)", 0.5f, 3, 0.1f, c.getDouble(P + "particles.size", 1.0)),
                textInput("primary", "Main particle color (hex, like #FFC933)", c.getString(P + "particles.primary-color", "#FFC933")),
                textInput("secondary", "Second particle color (hex, like #FFF3B0)",
                        c.getString(P + "particles.secondary-color", "#FFF3B0"))
        );
        return page("General, HUD & particles",
                "Soulbound only affects gems from now on; the tooltip refreshes on a newly given gem. "
                        + "Turning particles off doesn't change what the abilities hit.",
                inputs, (view, p) -> {
                    FileConfiguration cfg = plugin.getConfig();
                    setBool(view, cfg, "soulbound", P + "soulbound");
                    setInt(view, cfg, "dc_ms", P + "double-click-ms");
                    setBool(view, cfg, "ignore_armor", P + "ignore-armor");
                    setBool(view, cfg, "mobs", P + "affect-mobs");
                    setBool(view, cfg, "hints", P + "show-hints");
                    setBool(view, cfg, "hud_on", P + "hud.enabled");
                    setInt(view, cfg, "hud_ticks", P + "hud.update-ticks");
                    setBool(view, cfg, "pt_cleave", GemText.Ability.CLEAVE.base() + "particles");
                    setBool(view, cfg, "pt_dismantle", GemText.Ability.DISMANTLE.base() + "particles");
                    setBool(view, cfg, "pt_boogie", GemText.Ability.BOOGIE_WOOGIE.base() + "particles");
                    setBool(view, cfg, "pt_ice", GemText.Ability.ICE_FORMATION.base() + "particles");
                    setNumber(view, cfg, "density", P + "particles.density", 0.1);
                    setNumber(view, cfg, "psize", P + "particles.size", 0.1);
                    setHex(view, cfg, "primary", P + "particles.primary-color");
                    setHex(view, cfg, "secondary", P + "particles.secondary-color");
                });
    }

    // ------------------------------------------------------------------
    // Page + input helpers
    // ------------------------------------------------------------------

    private Dialog page(String title, String help, List<DialogInput> inputs, SaveHandler handler) {
        ActionButton save = ActionButton.create(
                Component.text("Save", NamedTextColor.GREEN),
                Component.text("Write config.yml and apply it now"),
                120,
                DialogAction.customClick((view, audience) -> {
                    if (!(audience instanceof Player player)) {
                        return;
                    }
                    runOnMain(() -> {
                        try {
                            handler.save(view, player);
                            plugin.saveConfig();
                            plugin.reload();
                            player.sendMessage(Component.text("Saved and applied.", NamedTextColor.GREEN));
                        } catch (RuntimeException ex) {
                            player.sendMessage(Component.text("Could not save: " + ex.getMessage(), NamedTextColor.RED));
                        }
                        Bukkit.getScheduler().runTask(plugin, () -> player.showDialog(mainMenu()));
                    });
                }, ONCE));

        ActionButton back = ActionButton.create(
                Component.text("Back", NamedTextColor.GRAY),
                Component.text("Discard changes on this page"),
                120,
                DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player player) {
                        Bukkit.getScheduler().runTask(plugin, () -> player.showDialog(mainMenu()));
                    }
                }, ONCE));

        return Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text(title, GOLD))
                        .canCloseWithEscape(true)
                        .body(List.of(DialogBody.plainMessage(Component.text(help, NamedTextColor.GRAY))))
                        .inputs(inputs)
                        .build())
                .type(DialogType.confirmation(save, back)));
    }

    private void runOnMain(Runnable r) {
        if (Bukkit.isPrimaryThread()) {
            r.run();
        } else {
            Bukkit.getScheduler().runTask(plugin, r);
        }
    }

    private static DialogInput slider(String key, String label, float min, float max, float step, double current) {
        float initial = (float) Math.max(min, Math.min(max, current));
        return DialogInput.numberRange(key, 300, Component.text(label), "%s: %s", min, max, initial, step);
    }

    private static DialogInput toggle(String key, String label, boolean current) {
        return DialogInput.bool(key, Component.text(label), current, "true", "false");
    }

    private static DialogInput textInput(String key, String label, String current) {
        return DialogInput.text(key, 300, Component.text(label), true, current, 200, null);
    }

    private static void setNumber(DialogResponseView view, FileConfiguration cfg, String key, String path, double step) {
        Float f = view.getFloat(key);
        if (f == null) {
            return;
        }
        double v = Math.round(f / step) * step;
        cfg.set(path, Math.round(v * 1000.0) / 1000.0);
    }

    private static void setInt(DialogResponseView view, FileConfiguration cfg, String key, String path) {
        Float f = view.getFloat(key);
        if (f != null) {
            cfg.set(path, (int) Math.round(f));
        }
    }

    private static void setHex(DialogResponseView view, FileConfiguration cfg, String key, String path) {
        String t = view.getText(key);
        if (t == null) {
            return;
        }
        t = t.trim();
        if (!t.startsWith("#")) {
            t = "#" + t;
        }
        if (t.matches("#[0-9a-fA-F]{6}")) {
            cfg.set(path, t.toUpperCase());
        }
    }

    private static void setBool(DialogResponseView view, FileConfiguration cfg, String key, String path) {
        Boolean b = view.getBoolean(key);
        if (b != null) {
            cfg.set(path, b);
        }
    }
}
