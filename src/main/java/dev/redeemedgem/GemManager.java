package dev.redeemedgem;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.EntityEffect;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BoundingBox;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Core of the Redeemed Gem: charges and cooldowns, the action bar, the always-on passives (permanent hearts and
 * Hero of the Village) and the helpers (targeting, damage, particles) the abilities share.
 */
public final class GemManager {

    private static final String P = "redeemed-gem.";

    private static final TextColor GREEN = TextColor.color(0x55FF55);
    private static final TextColor RED = TextColor.color(0xFF5555);
    private static final TextColor BLUE = TextColor.color(0x9FEFFF);

    private final RedeemedGemPlugin plugin;
    private final TrustManager trust;
    private final GemState state = new GemState();
    private final ChargeState charges = new ChargeState();
    private final GemAbilities abilities;
    private final MiniMessage mm = MiniMessage.miniMessage();
    private final NamespacedKey heartsKey;

    private BukkitTask hudTask;
    private BukkitTask passiveTask;

    /** True while the gem itself is dealing damage, so its own damage isn't counted as a normal hit. */
    private boolean dealing;

    // Cached particle settings (refreshed on start/reload).
    private Color primary = Color.fromRGB(0xFFC933);
    private Color secondary = Color.fromRGB(0xFFF3B0);
    private double density = 1.0;
    private double sizeMul = 1.0;

    public GemManager(RedeemedGemPlugin plugin, TrustManager trust) {
        this.plugin = plugin;
        this.trust = trust;
        this.heartsKey = new NamespacedKey(plugin, "granted_hearts");
        this.abilities = new GemAbilities(plugin, this);
    }

    public GemState state() {
        return state;
    }

    public ChargeState charges() {
        return charges;
    }

    public TrustManager trust() {
        return trust;
    }

    public GemAbilities abilities() {
        return abilities;
    }

    // ------------------------------------------------------------------
    // Lifecycle
    // ------------------------------------------------------------------

    /** (Re)starts the action bar and passive timers. Abilities that are running are left alone. */
    public void start() {
        stopTasks();
        refreshParticleSettings();
        int hudTicks = Math.max(1, plugin.getConfig().getInt(P + "hud.update-ticks", 4));
        hudTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickHud, 20L, hudTicks);
        passiveTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickPassives, 20L, 10L);
    }

    private void stopTasks() {
        if (hudTask != null) {
            hudTask.cancel();
            hudTask = null;
        }
        if (passiveTask != null) {
            passiveTask.cancel();
            passiveTask = null;
        }
    }

    /** Plugin is shutting down: stop everything, including running abilities. */
    public void shutdown() {
        stopTasks();
        abilities.shutdown();
    }

    /** Clears every timer, charge and running ability for a player (/redeemed cooldown reset, /redeemed take). */
    public void resetAll(UUID id) {
        state.resetAll(id);
        charges.reset(id);
        abilities.cancelFor(id);
    }

    private void refreshParticleSettings() {
        FileConfiguration c = plugin.getConfig();
        density = Math.max(0.1, c.getDouble(P + "particles.density", 1.0));
        sizeMul = Math.max(0.1, c.getDouble(P + "particles.size", 1.0));
        primary = parseColor(c.getString(P + "particles.primary-color", "#FFC933"), 0xFFC933);
        secondary = parseColor(c.getString(P + "particles.secondary-color", "#FFF3B0"), 0xFFF3B0);
    }

    private static Color parseColor(String hex, int fallback) {
        try {
            String h = hex.startsWith("#") ? hex.substring(1) : hex;
            return Color.fromRGB(Integer.parseInt(h, 16) & 0xFFFFFF);
        } catch (RuntimeException e) {
            return Color.fromRGB(fallback);
        }
    }

    // ------------------------------------------------------------------
    // Item helpers
    // ------------------------------------------------------------------

    public boolean isGem(ItemStack item) {
        return plugin.items().isGem(item);
    }

    /** Gem in the hotbar or offhand (abilities and the combat passives need this). */
    public boolean carriesGem(Player p) {
        PlayerInventory inv = p.getInventory();
        if (isGem(inv.getItemInOffHand())) {
            return true;
        }
        for (int i = 0; i < 9; i++) {
            if (isGem(inv.getItem(i))) {
                return true;
            }
        }
        return false;
    }

    /** Gem anywhere in the inventory. */
    public boolean hasGem(Player p) {
        for (ItemStack item : p.getInventory().getContents()) {
            if (isGem(item)) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------
    // Charges (Left) and cooldowns (Middle and Right)
    // ------------------------------------------------------------------

    public int maxCharges() {
        return Math.max(1, plugin.getConfig().getInt(P + "charges.max", 3));
    }

    public long rechargeMs() {
        return (long) (Math.max(1.0, plugin.getConfig().getDouble(P + "charges.recharge-seconds", 10.0)) * 1000);
    }

    public int chargesOf(UUID id) {
        return charges.charges(id, maxCharges(), rechargeMs());
    }

    public boolean spendCharges(UUID id, int amount) {
        return charges.spend(id, amount, maxCharges(), rechargeMs());
    }

    public long cooldownMs(GemState.Slot slot) {
        double def = slot == GemState.Slot.MIDDLE ? 45 : 90;
        double secs = plugin.getConfig().getDouble(P + "cooldowns." + slot.name().toLowerCase(), def);
        return (long) (Math.max(0, secs) * 1000);
    }

    /**
     * Activates Boogie Woogie (middle) or Ice Formation (right). Cleave and Dismantle start from hitting
     * a player or the air, see GemAbilities.
     */
    public void activate(Player p, GemText.Ability ab) {
        if (p.isDead()) {
            return;
        }
        UUID id = p.getUniqueId();
        GemState.Slot slot = ab.slot();
        FileConfiguration c = plugin.getConfig();
        if (state.status(id, slot).phase() != GemState.Phase.READY) {
            return;
        }

        switch (ab) {
            case BOOGIE_WOOGIE -> {
                if (!abilities.boogieWoogie(p)) {
                    p.sendMessage(plugin.msg("no-swap-target")); // nothing was used, so no cooldown
                    return;
                }
                state.start(id, slot, cooldownMs(slot), 0);
            }
            case ICE_FORMATION -> {
                long active = (long) (Math.max(1.0, c.getDouble(ab.base() + "duration-seconds", 5.0)) * 1000);
                state.start(id, slot, cooldownMs(slot), active);
                abilities.iceFormation(p);
            }
            default -> {
                return; // Cleave and Dismantle don't come through here
            }
        }
        announce(p, ab);
    }

    /** Only the holder sees this:  <middle icon> You have activated <icon> <ability name> */
    public void announce(Player p, GemText.Ability ab) {
        FileConfiguration c = plugin.getConfig();
        Component msg = Component.empty();
        Component prefix = icon(c.getString(P + "icons.chat-prefix", c.getString(P + "icons.hud-middle", "")));
        if (prefix != null) {
            msg = msg.append(prefix).append(Component.text(" "));
        }
        msg = msg.append(Component.text("You have activated ", NamedTextColor.WHITE));
        Component abilityIcon = icon(c.getString(P + "icons.hud-" + ab.slot().name().toLowerCase(), ""));
        if (abilityIcon != null) {
            msg = msg.append(abilityIcon).append(Component.text(" "));
        }
        msg = msg.append(Component.text(GemText.name(c, ab), GemText.color(c, ab)));
        p.sendMessage(msg);
    }

    /** An icon from config.yml (MiniMessage), or null if none is set. */
    private Component icon(String raw) {
        return (raw == null || raw.isEmpty()) ? null : mm.deserialize(raw);
    }

    // ------------------------------------------------------------------
    // Action bar:  Left = Ready! or  2/3 24s  |  Middle and Right = Ready! / Active / time left
    // ------------------------------------------------------------------

    private void tickHud() {
        if (!plugin.getConfig().getBoolean(P + "hud.enabled", true)) {
            return;
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.isDead() || !carriesGem(p)) {
                continue;
            }
            p.sendActionBar(hudLine(p));
        }
    }

    private Component hudLine(Player p) {
        FileConfiguration c = plugin.getConfig();
        UUID id = p.getUniqueId();
        TextComponent.Builder b = Component.text();
        GemState.Slot[] order = {GemState.Slot.LEFT, GemState.Slot.MIDDLE, GemState.Slot.RIGHT};

        for (int i = 0; i < order.length; i++) {
            if (i > 0) {
                b.append(Component.text("   "));
            }
            String icon = c.getString(P + "icons.hud-" + order[i].name().toLowerCase(), "");
            if (icon != null && !icon.isEmpty()) {
                b.append(mm.deserialize(icon));
                b.append(Component.text(" "));
            }

            if (order[i] == GemState.Slot.LEFT) {
                b.append(leftText(id));
                continue;
            }
            GemState.Status st = state.status(id, order[i]);
            switch (st.phase()) {
                case READY -> b.append(Component.text("Ready!", GREEN));
                case ACTIVE -> b.append(Component.text("Active", RED));
                case COOLDOWN -> b.append(Component.text(GemState.formatTime(st.remainingMs()), BLUE));
            }
        }
        return b.build();
    }

    /** "Ready!" while full, otherwise "2/3 24s" (charges, then the time until the next one). */
    private Component leftText(UUID id) {
        int slashesLeft = abilities.dismantleSlashesLeft(id);
        if (slashesLeft > 0) {
            int total = Math.max(1, plugin.getConfig().getInt(GemText.Ability.DISMANTLE.base() + "slashes", 6));
            return Component.text(slashesLeft + "/" + total, BLUE);
        }
        int max = maxCharges();
        long every = rechargeMs();
        int have = charges.charges(id, max, every);
        if (have >= max) {
            return Component.text("Ready!", GREEN);
        }
        return Component.text(have + "/" + max + " " + GemState.formatTime(charges.msToNext(id, max, every)), BLUE);
    }

    // ------------------------------------------------------------------
    // Always-on passives: permanent hearts and Hero of the Village
    // (double crit and fall immunity are in GemListener)
    // ------------------------------------------------------------------

    private void tickPassives() {
        FileConfiguration c = plugin.getConfig();
        boolean needHotbar = c.getBoolean(P + "passives.permanent-needs-hotbar", false);
        boolean heartsOn = c.getBoolean(P + "passives.hearts.enabled", true);
        boolean heroOn = c.getBoolean(P + "passives.hero-of-the-village.enabled", true);

        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.isDead()) {
                continue;
            }
            boolean has = needHotbar ? carriesGem(p) : hasGem(p);
            syncHearts(p, has && heartsOn);
            syncHero(p, has && heroOn);
        }
    }

    /** Sets max health to the gem's hearts while the player has it, and back to normal when they don't. */
    private void syncHearts(Player p, boolean on) {
        AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
        if (max == null) {
            return;
        }
        FileConfiguration c = plugin.getConfig();
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        boolean granted = pdc.has(heartsKey, PersistentDataType.BYTE);

        if (on) {
            double target = Math.max(1.0, c.getDouble(P + "passives.hearts.hearts", 15)) * 2.0;
            double before = max.getBaseValue();
            if (Math.abs(before - target) > 0.01) {
                max.setBaseValue(target);
                double cap = max.getValue();
                if (!granted) {
                    p.setHealth(cap); // first time: the new hearts start full
                } else if (target > before) {
                    p.setHealth(Math.min(cap, p.getHealth() + (target - before)));
                } else if (p.getHealth() > cap) {
                    p.setHealth(cap);
                }
            }
            if (!granted) {
                pdc.set(heartsKey, PersistentDataType.BYTE, (byte) 1);
            }
        } else if (granted) {
            max.setBaseValue(Math.max(1.0, c.getDouble("default-hearts", 10)) * 2.0);
            double cap = max.getValue();
            if (p.getHealth() > cap) {
                p.setHealth(cap);
            }
            pdc.remove(heartsKey);
        }
    }

    /** Keeps an endless Hero of the Village effect on while the player has the gem. */
    private void syncHero(Player p, boolean on) {
        PotionEffect current = p.getPotionEffect(PotionEffectType.HERO_OF_THE_VILLAGE);
        if (on) {
            int amplifier = Math.max(0, plugin.getConfig().getInt(P + "passives.hero-of-the-village.level", 1) - 1);
            if (current == null || !current.isInfinite() || current.getAmplifier() != amplifier) {
                p.addPotionEffect(new PotionEffect(PotionEffectType.HERO_OF_THE_VILLAGE,
                        PotionEffect.INFINITE_DURATION, amplifier, false, false, true));
            }
        } else if (current != null && current.isInfinite()) {
            // Only our endless one is removed, a real Hero of the Village (it has a timer) is left alone.
            p.removePotionEffect(PotionEffectType.HERO_OF_THE_VILLAGE);
        }
    }

    /** Takes the gem's hearts and Hero effect away right now (used when an admin takes the gem). */
    public void clearPassives(Player p) {
        syncHearts(p, false);
        syncHero(p, false);
    }

    // ------------------------------------------------------------------
    // Shared helpers for abilities
    // ------------------------------------------------------------------

    public boolean abilityParticles(GemText.Ability ab) {
        return plugin.getConfig().getBoolean(ab.base() + "particles", true);
    }

    public double density() {
        return density;
    }

    /** True while the gem is the one dealing damage (so listeners don't treat it as a normal hit). */
    public boolean isDealing() {
        return dealing;
    }

    /** One gold or pale dust particle. */
    public void dust(World w, double x, double y, double z, boolean usePrimary, double baseSize) {
        float size = (float) Math.max(0.2, Math.min(4.0, baseSize * sizeMul));
        Particle.DustOptions opts = new Particle.DustOptions(usePrimary ? primary : secondary, size);
        w.spawnParticle(Particle.DUST, x, y, z, 1, 0, 0, 0, 0, opts);
    }

    /** True if the holder's abilities may hit this entity: not the holder, not trusted, not a spectator. */
    public boolean isTarget(Player holder, LivingEntity le) {
        if (le.equals(holder) || le instanceof ArmorStand || le.isDead()) {
            return false;
        }
        if (le instanceof Player t) {
            return t.getGameMode() != GameMode.SPECTATOR
                    && !trust.isTrusted(holder.getUniqueId(), t.getUniqueId());
        }
        return plugin.getConfig().getBoolean(P + "affect-mobs", false);
    }

    /** Everything the gem's abilities can hit near {@code center}. */
    public List<LivingEntity> targets(Player holder, Location center, double radius) {
        List<LivingEntity> out = new ArrayList<>();
        World w = center.getWorld();
        if (w == null) {
            return out;
        }
        double rSq = radius * radius;
        for (Entity e : w.getNearbyEntities(center, radius, radius, radius)) {
            if (!(e instanceof LivingEntity le) || !isTarget(holder, le)) {
                continue;
            }
            if (distanceSq(center, le.getBoundingBox()) > rSq) {
                continue;
            }
            out.add(le);
        }
        return out;
    }

    /** Squared distance from a point to the nearest point of a bounding box ("touching"). */
    static double distanceSq(Location p, BoundingBox bb) {
        double dx = Math.max(Math.max(bb.getMinX() - p.getX(), 0), p.getX() - bb.getMaxX());
        double dy = Math.max(Math.max(bb.getMinY() - p.getY(), 0), p.getY() - bb.getMaxY());
        double dz = Math.max(Math.max(bb.getMinZ() - p.getZ(), 0), p.getZ() - bb.getMaxZ());
        return dx * dx + dy * dy + dz * dz;
    }

    /** Normal ability damage: {@code hearts} hearts credited to the holder (ignores armor if configured). */
    public void hurt(Player holder, LivingEntity target, double hearts) {
        double damage = hearts * 2.0;
        if (damage <= 0) {
            return;
        }
        dealing = true;
        try {
            target.setNoDamageTicks(0);
            if (plugin.getConfig().getBoolean(P + "ignore-armor", true)) {
                DamageSource source = DamageSource.builder(DamageType.MAGIC)
                        .withCausingEntity(holder)
                        .withDirectEntity(holder)
                        .build();
                target.damage(damage, source);
            } else {
                target.damage(damage, holder);
            }
        } finally {
            dealing = false;
        }
    }

    /**
     * TRUE damage: takes the health straight off, so armor, absorption, resistance and enchantments can't
     * reduce it. If it would kill, the death is credited to the holder (and totems can't save the target).
     */
    public void trueHurt(Player holder, LivingEntity target, double hearts) {
        double damage = hearts * 2.0;
        if (damage <= 0 || target.isDead()) {
            return;
        }
        double health = target.getHealth();
        if (health - damage > 0.0) {
            target.setHealth(health - damage);
            target.playEffect(EntityEffect.HURT); // the red flash and the hurt sound
            return;
        }
        dealing = true;
        try {
            DamageSource source = DamageSource.builder(DamageType.GENERIC_KILL)
                    .withCausingEntity(holder)
                    .withDirectEntity(holder)
                    .build();
            target.damage(1000.0, source);
        } finally {
            dealing = false;
        }
    }
}
