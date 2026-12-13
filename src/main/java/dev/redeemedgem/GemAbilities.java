package dev.redeemedgem;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The Redeemed Gem's powers.
 * <ul>
 *   <li>LEFT (charges): Cleave (hit a player) or Dismantle (hit the air)</li>
 *   <li>MIDDLE: Boogie Woogie (swap places with an untrusted player)</li>
 *   <li>RIGHT: Ice Formation (freezes everyone untrusted inside the radius)</li>
 * </ul>
 */
public final class GemAbilities {

    /** A running Cleave: automatic slashes at one target. */
    private static final class Cleave {
        final UUID holder;
        final UUID target;
        BukkitTask task;

        Cleave(UUID holder, UUID target) {
            this.holder = holder;
            this.target = target;
        }
    }

    /** A running Dismantle: slashes left, and when they are lost if the holder stops. */
    private static final class Dismantle {
        int left;
        long lastAt;
        long expireAt;
        BukkitTask timer;
    }

    /** An Ice Formation: a fixed circle where untrusted players are frozen until it ends. */
    private static final class Formation {
        final UUID owner;
        final Location center;
        final double radius;
        final long endAt;
        final boolean frost;
        final Set<UUID> frozen = new HashSet<>();
        BukkitTask task;
        int ticks;

        Formation(UUID owner, Location center, double radius, long endAt, boolean frost) {
            this.owner = owner;
            this.center = center;
            this.radius = radius;
            this.endAt = endAt;
            this.frost = frost;
        }
    }

    private static final int FROST_TICKS = 138; // just under the 140 where powder snow starts to hurt

    private final RedeemedGemPlugin plugin;
    private final GemManager gem;

    private final Map<UUID, Cleave> cleaves = new HashMap<>();
    private final Map<UUID, Dismantle> dismantles = new HashMap<>();
    private final Map<UUID, Formation> formations = new HashMap<>();
    private final Map<UUID, Formation> iceFrozen = new HashMap<>();
    private final Set<BukkitTask> tasks = new HashSet<>();

    public GemAbilities(RedeemedGemPlugin plugin, GemManager gem) {
        this.plugin = plugin;
        this.gem = gem;
    }

    /** Held in place by an Ice Formation. */
    public boolean isFrozen(UUID id) {
        return iceFrozen.containsKey(id);
    }

    public int dismantleSlashesLeft(UUID id) {
        Dismantle d = dismantles.get(id);
        return d == null ? 0 : Math.max(0, d.left);
    }

    private BukkitTask run(BukkitRunnable r, long delay, long period) {
        BukkitTask t = r.runTaskTimer(plugin, delay, period);
        tasks.removeIf(BukkitTask::isCancelled);
        tasks.add(t);
        return t;
    }

    // ==================================================================
    // LEFT (hit a player): CLEAVE
    // One hit starts a run of automatic slashes. Each slash spends a charge and deals 2 hearts of TRUE damage,
    // one every 2 seconds, until the charges are gone (3 charges = 3 slashes, 2 charges = 2 slashes...).
    // ==================================================================

    /** Called for every melee hit a player lands (before the damage is applied). */
    public void onMeleeHit(Player holder, LivingEntity victim) {
        UUID hid = holder.getUniqueId();
        if (cleaves.containsKey(hid) || dismantles.containsKey(hid)) {
            return;
        }
        if (!gem.isGem(holder.getInventory().getItemInMainHand())) {
            return;
        }
        if (!gem.isTarget(holder, victim)) {
            return; // yourself, trusted players and spectators are never cleaved
        }
        if (gem.chargesOf(hid) < 1) {
            return;
        }
        startCleave(holder, victim);
    }

    private void startCleave(Player holder, LivingEntity victim) {
        FileConfiguration c = plugin.getConfig();
        String b = GemText.Ability.CLEAVE.base();
        final UUID hid = holder.getUniqueId();
        final long interval = Math.max(2L, (long) (c.getDouble(b + "slash-interval-seconds", 2.0) * 20));
        final double hearts = c.getDouble(b + "slash-damage-hearts", 2.0);
        final double range = Math.max(3.0, c.getDouble(b + "max-range", 30.0));
        final boolean particles = gem.abilityParticles(GemText.Ability.CLEAVE);

        final Cleave cl = new Cleave(hid, victim.getUniqueId());
        cleaves.put(hid, cl);
        gem.announce(holder, GemText.Ability.CLEAVE);

        cl.task = run(new BukkitRunnable() {
            @Override
            public void run() {
                Player hp = Bukkit.getPlayer(hid);
                Entity te = Bukkit.getEntity(cl.target);
                if (hp == null || !hp.isOnline() || hp.isDead()
                        || !(te instanceof LivingEntity t) || !gem.isTarget(hp, t)
                        || !t.getWorld().equals(hp.getWorld())
                        || t.getLocation().distanceSquared(hp.getLocation()) > range * range) {
                    endCleave(hid);
                    return;
                }
                if (!gem.spendCharges(hid, 1)) {
                    endCleave(hid); // out of charges
                    return;
                }
                slash(hp, t, hearts, particles);
                if (gem.chargesOf(hid) <= 0 || t.isDead()) {
                    endCleave(hid);
                }
            }
        }, 1L, interval);
    }

    private void endCleave(UUID holder) {
        Cleave cl = cleaves.remove(holder);
        if (cl != null && cl.task != null) {
            cl.task.cancel();
        }
    }

    /** One Cleave slash: a diagonal cut through the target and the true damage. */
    private void slash(Player holder, LivingEntity target, double hearts, boolean particles) {
        World w = target.getWorld();
        Location mid = target.getLocation().add(0, target.getHeight() / 2.0, 0);
        w.playSound(mid, Sound.ENTITY_PLAYER_ATTACK_SWEEP, SoundCategory.PLAYERS, 1.2f, 0.8f);
        w.playSound(mid, Sound.ENTITY_PLAYER_ATTACK_CRIT, SoundCategory.PLAYERS, 0.9f, 1.3f);

        if (particles) {
            w.spawnParticle(Particle.SWEEP_ATTACK, mid, 2, 0.3, 0.3, 0.3, 0);
            w.spawnParticle(Particle.CRIT, mid, 12, 0.3, 0.4, 0.3, 0.2);
            Vector look = holder.getLocation().getDirection();
            Vector side = new Vector(-look.getZ(), 0, look.getX());
            if (side.lengthSquared() < 1.0E-6) {
                side = new Vector(1, 0, 0);
            }
            side.normalize().multiply(1.2);
            int points = (int) Math.max(8, Math.round(16 * gem.density()));
            for (int i = 0; i <= points; i++) {
                double f = (double) i / points * 2.0 - 1.0; // -1 .. 1 along the cut
                gem.dust(w, mid.getX() + side.getX() * f, mid.getY() + f * 0.9, mid.getZ() + side.getZ() * f,
                        i % 2 == 0, 1.3);
            }
        }
        gem.trueHurt(holder, target, hearts);
    }

    // ==================================================================
    // LEFT (hit the air): DISMANTLE
    // Needs every charge. Spends them all, then each time you hit the air a slash flies out the way you're looking
    // (6 in total) and cuts every untrusted player in its path for 0.5 hearts.
    // ==================================================================

    /** The holder swung at the air with the gem in their main hand. */
    public void onAirSwing(Player holder) {
        UUID hid = holder.getUniqueId();
        if (cleaves.containsKey(hid) || !gem.isGem(holder.getInventory().getItemInMainHand())) {
            return;
        }
        FileConfiguration c = plugin.getConfig();
        String b = GemText.Ability.DISMANTLE.base();
        long now = System.currentTimeMillis();
        long minGap = Math.max(0, c.getInt(b + "min-interval-ticks", 4)) * 50L;
        long idle = (long) (Math.max(1.0, c.getDouble(b + "idle-timeout-seconds", 6.0)) * 1000);

        Dismantle d = dismantles.get(hid);
        if (d == null) {
            // Starting needs ALL the charges, and spends all of them.
            if (!gem.spendCharges(hid, gem.maxCharges())) {
                return;
            }
            d = new Dismantle();
            d.left = Math.max(1, c.getInt(b + "slashes", 6));
            d.expireAt = now + idle;
            dismantles.put(hid, d);
            gem.announce(holder, GemText.Ability.DISMANTLE);
            startDismantleTimer(hid, d);
        } else if (now - d.lastAt < minGap) {
            return;
        }

        d.lastAt = now;
        d.expireAt = now + idle;
        d.left--;
        dismantleSlash(holder);
        if (d.left <= 0) {
            endDismantle(hid);
        }
    }

    private void startDismantleTimer(UUID hid, Dismantle d) {
        d.timer = run(new BukkitRunnable() {
            @Override
            public void run() {
                Player hp = Bukkit.getPlayer(hid);
                if (hp == null || !hp.isOnline() || hp.isDead() || System.currentTimeMillis() > d.expireAt) {
                    endDismantle(hid); // the slashes you didn't use are lost
                }
            }
        }, 10L, 10L);
    }

    private void endDismantle(UUID holder) {
        Dismantle d = dismantles.remove(holder);
        if (d != null && d.timer != null) {
            d.timer.cancel();
        }
    }

    private void dismantleSlash(Player p) {
        FileConfiguration c = plugin.getConfig();
        String b = GemText.Ability.DISMANTLE.base();
        final double range = Math.max(3.0, c.getDouble(b + "range", 20.0));
        final double width = Math.max(0.2, c.getDouble(b + "width", 1.2));
        final double hearts = c.getDouble(b + "damage-hearts", 0.5);
        final boolean particles = gem.abilityParticles(GemText.Ability.DISMANTLE);

        World w = p.getWorld();
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();

        // A wall stops the slash.
        double reach = range;
        RayTraceResult wall = w.rayTraceBlocks(eye, dir, range, FluidCollisionMode.NEVER, true);
        if (wall != null) {
            reach = Math.max(0.5, wall.getHitPosition().distance(eye.toVector()));
        }

        w.playSound(eye, Sound.ENTITY_PLAYER_ATTACK_SWEEP, SoundCategory.PLAYERS, 1.2f,
                (float) (0.7 + ThreadLocalRandom.current().nextDouble() * 0.4));
        if (particles) {
            drawSlash(w, eye, dir, reach);
        }

        for (LivingEntity target : gem.targets(p, eye, reach + 1.0)) {
            BoundingBox box = target.getBoundingBox().clone().expand(width / 2.0);
            if (box.rayTrace(eye.toVector(), dir, reach) == null) {
                continue;
            }
            gem.hurt(p, target, hearts);
            if (particles) {
                w.spawnParticle(Particle.SWEEP_ATTACK, target.getLocation().add(0, target.getHeight() / 2.0, 0),
                        1, 0.2, 0.2, 0.2, 0);
            }
        }
    }

    /** A line of curved cuts travelling along the slash, tilted differently every time. */
    private void drawSlash(World w, Location eye, Vector dir, double reach) {
        Vector up = Math.abs(dir.getY()) > 0.95 ? new Vector(1, 0, 0) : new Vector(0, 1, 0);
        Vector u = dir.clone().crossProduct(up).normalize();
        Vector v = dir.clone().crossProduct(u).normalize();
        double tilt = ThreadLocalRandom.current().nextDouble(-0.9, 0.9);
        Vector axis = u.clone().multiply(Math.cos(tilt)).add(v.clone().multiply(Math.sin(tilt)));
        double step = 0.2 / Math.max(0.5, gem.density());
        Vector origin = eye.toVector();

        for (double d = 2.0; d <= reach; d += 2.5) {
            for (double s = -1.4; s <= 1.4; s += step) {
                Vector p = origin.clone()
                        .add(dir.clone().multiply(d - s * s * 0.2))   // bends the cut into a crescent
                        .add(axis.clone().multiply(s));
                gem.dust(w, p.getX(), p.getY() - 0.2, p.getZ(), (int) (s * 10) % 2 == 0, 1.3);
            }
        }
    }

    // ==================================================================
    // MIDDLE: BOOGIE WOOGIE
    // Swap places with an untrusted player within the radius: whoever you're looking at, otherwise the nearest.
    // A burst of particles and a clap show that it was used.
    // ==================================================================

    /** @return false if there was nobody to swap with (nothing is used then). */
    public boolean boogieWoogie(Player p) {
        FileConfiguration c = plugin.getConfig();
        String b = GemText.Ability.BOOGIE_WOOGIE.base();
        double radius = Math.max(2.0, c.getDouble(b + "radius", 10.0));
        boolean preferAimed = c.getBoolean(b + "prefer-aimed", true);

        Location here = p.getLocation();
        Vector eye = p.getEyeLocation().toVector();
        Vector look = p.getEyeLocation().getDirection().normalize();
        Player nearest = null;
        double nearestSq = Double.MAX_VALUE;
        Player aimed = null;
        double aimedDot = 0.9; // roughly within 25 degrees of the crosshair

        for (LivingEntity le : gem.targets(p, here, radius)) {
            if (!(le instanceof Player t)) {
                continue; // players only
            }
            double distSq = t.getLocation().distanceSquared(here);
            if (distSq < nearestSq) {
                nearestSq = distSq;
                nearest = t;
            }
            Vector to = t.getEyeLocation().toVector().subtract(eye);
            if (to.lengthSquared() > 1.0E-6) {
                double dot = look.dot(to.normalize());
                if (dot > aimedDot) {
                    aimedDot = dot;
                    aimed = t;
                }
            }
        }
        Player target = (preferAimed && aimed != null) ? aimed : nearest;
        if (target == null) {
            return false;
        }

        // Each player takes the other's spot but keeps their own view direction.
        Location holderSpot = p.getLocation();
        Location targetSpot = target.getLocation();
        Location holderGoes = targetSpot.clone();
        holderGoes.setYaw(holderSpot.getYaw());
        holderGoes.setPitch(holderSpot.getPitch());
        Location targetGoes = holderSpot.clone();
        targetGoes.setYaw(targetSpot.getYaw());
        targetGoes.setPitch(targetSpot.getPitch());

        boolean particles = gem.abilityParticles(GemText.Ability.BOOGIE_WOOGIE);
        if (particles) {
            burst(holderSpot);
            burst(targetSpot);
        }
        p.teleport(holderGoes);
        target.teleport(targetGoes);
        if (particles) {
            burst(holderGoes);
            burst(targetGoes);
        }
        clap(holderSpot);
        clap(targetSpot);
        return true;
    }

    private void burst(Location at) {
        World w = at.getWorld();
        if (w == null) {
            return;
        }
        Location mid = at.clone().add(0, 1.0, 0);
        w.spawnParticle(Particle.CLOUD, mid, 25, 0.4, 0.6, 0.4, 0.05);
        w.spawnParticle(Particle.END_ROD, mid, 20, 0.4, 0.6, 0.4, 0.1);
        int count = (int) Math.max(12, Math.round(30 * gem.density()));
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        for (int i = 0; i < count; i++) {
            double a = rnd.nextDouble() * Math.PI * 2;
            double r = 0.4 + rnd.nextDouble() * 0.9;
            gem.dust(w, mid.getX() + Math.cos(a) * r, mid.getY() + rnd.nextGaussian() * 0.6,
                    mid.getZ() + Math.sin(a) * r, i % 2 == 0, 1.5);
        }
    }

    /** The clap comes from the resource pack. The snare is the vanilla fallback for players without it. */
    private void clap(Location at) {
        World w = at.getWorld();
        if (w == null) {
            return;
        }
        w.playSound(at, "redeemedgem:clap", SoundCategory.PLAYERS, 1.4f, 1.0f);
        w.playSound(at, Sound.BLOCK_NOTE_BLOCK_SNARE, SoundCategory.PLAYERS, 0.6f, 1.8f);
    }

    // ==================================================================
    // RIGHT: ICE FORMATION
    // A circle of ice and snow around where you stand. Every untrusted player inside is frozen in place, with
    // frost around their screen, until the formation ends.
    // ==================================================================

    public void iceFormation(Player p) {
        FileConfiguration c = plugin.getConfig();
        String b = GemText.Ability.ICE_FORMATION.base();
        double radius = Math.max(1.0, c.getDouble(b + "radius", 5.0));
        long endAt = System.currentTimeMillis() + (long) (Math.max(1.0, c.getDouble(b + "duration-seconds", 5.0)) * 1000);
        boolean frost = c.getBoolean(b + "frost-screen", true);
        boolean particles = gem.abilityParticles(GemText.Ability.ICE_FORMATION);

        Formation previous = formations.get(p.getUniqueId());
        if (previous != null) {
            endFormation(previous);
        }
        final Formation f = new Formation(p.getUniqueId(), p.getLocation().clone(), radius, endAt, frost);
        formations.put(f.owner, f);

        World w = f.center.getWorld();
        if (w != null) {
            w.playSound(f.center, Sound.ENTITY_PLAYER_HURT_FREEZE, SoundCategory.PLAYERS, 1.6f, 0.7f);
            w.playSound(f.center, Sound.BLOCK_GLASS_BREAK, SoundCategory.PLAYERS, 1.0f, 1.4f);
            if (particles) {
                w.spawnParticle(Particle.SNOWFLAKE, f.center.clone().add(0, 1, 0), 120, radius / 2, 0.8, radius / 2, 0.05);
                w.spawnParticle(Particle.CLOUD, f.center.clone().add(0, 0.2, 0), 40, radius / 2, 0.1, radius / 2, 0.02);
            }
        }

        f.task = run(new BukkitRunnable() {
            @Override
            public void run() {
                tickFormation(f, particles);
            }
        }, 0L, 2L);
    }

    private void tickFormation(Formation f, boolean particles) {
        World w = f.center.getWorld();
        if (w == null || System.currentTimeMillis() >= f.endAt) {
            endFormation(f);
            return;
        }
        f.ticks += 2;
        Player owner = Bukkit.getPlayer(f.owner);

        // Freeze whoever is inside (the owner and trusted players never are).
        if (owner != null && owner.isOnline()) {
            double rSq = f.radius * f.radius;
            for (Entity e : w.getNearbyEntities(f.center, f.radius, f.radius, f.radius)) {
                if (!(e instanceof LivingEntity le) || !gem.isTarget(owner, le)) {
                    continue;
                }
                if (le.getLocation().distanceSquared(f.center) > rSq) {
                    continue;
                }
                if (le instanceof Player pl) {
                    if (f.frozen.add(pl.getUniqueId())) {
                        iceFrozen.put(pl.getUniqueId(), f);
                        w.playSound(pl.getLocation(), Sound.BLOCK_GLASS_BREAK, SoundCategory.PLAYERS, 0.8f, 1.8f);
                    }
                } else {
                    // Mobs (only when affect-mobs is on) can't be held by the move listener.
                    le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 12, 9, false, false, false));
                }
            }
        }

        // Keep the frost on their screen (kept just under the level where powder snow starts to hurt).
        if (f.frost) {
            for (UUID id : f.frozen) {
                Player pl = Bukkit.getPlayer(id);
                if (pl != null && pl.isOnline() && !pl.isDead()) {
                    pl.setFreezeTicks(FROST_TICKS);
                }
            }
        }

        if (particles) {
            iceParticles(w, f);
        }
    }

    private void iceParticles(World w, Formation f) {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        Location c = f.center;
        Particle.DustOptions pale = new Particle.DustOptions(Color.fromRGB(0x8CEBFF), 1.4f);

        // A ring on the ground marking the edge.
        int points = (int) Math.max(20, Math.round(40 * gem.density()));
        for (int i = 0; i < points; i++) {
            double a = i * 2 * Math.PI / points + f.ticks * 0.05;
            double x = c.getX() + Math.cos(a) * f.radius;
            double z = c.getZ() + Math.sin(a) * f.radius;
            w.spawnParticle(Particle.DUST, x, c.getY() + 0.1, z, 1, 0, 0, 0, 0, pale);
        }

        // Snow falling inside and shards of ice on the ground.
        int flakes = (int) Math.max(10, Math.round(24 * gem.density()));
        for (int i = 0; i < flakes; i++) {
            double a = rnd.nextDouble() * Math.PI * 2;
            double r = Math.sqrt(rnd.nextDouble()) * f.radius;
            w.spawnParticle(Particle.SNOWFLAKE, c.getX() + Math.cos(a) * r, c.getY() + rnd.nextDouble() * 3.0,
                    c.getZ() + Math.sin(a) * r, 1, 0, -0.05, 0, 0.01);
        }
        for (int i = 0; i < 6; i++) {
            double a = rnd.nextDouble() * Math.PI * 2;
            double r = Math.sqrt(rnd.nextDouble()) * f.radius;
            w.spawnParticle(Particle.BLOCK, c.getX() + Math.cos(a) * r, c.getY() + 0.15, c.getZ() + Math.sin(a) * r,
                    2, 0.15, 0.05, 0.15, 0, Material.PACKED_ICE.createBlockData());
        }
    }

    private void endFormation(Formation f) {
        if (f.task != null) {
            f.task.cancel();
            f.task = null;
        }
        formations.remove(f.owner, f);
        for (UUID id : new ArrayList<>(f.frozen)) {
            iceFrozen.remove(id, f);
            Player pl = Bukkit.getPlayer(id);
            if (pl != null) {
                pl.setFreezeTicks(0);
            }
        }
        f.frozen.clear();
        World w = f.center.getWorld();
        if (w != null) {
            w.playSound(f.center, Sound.BLOCK_GLASS_BREAK, SoundCategory.PLAYERS, 1.2f, 0.7f);
        }
    }

    // ==================================================================
    // Clean-up
    // ==================================================================

    /** Stops everything this player has running as the holder (/redeemed take, cooldown reset). */
    public void cancelFor(UUID id) {
        endCleave(id);
        endDismantle(id);
        Formation f = formations.get(id);
        if (f != null) {
            endFormation(f);
        }
    }

    /** A player left the server. */
    public void onQuit(UUID id) {
        endCleave(id);
        endDismantle(id);
        Formation f = iceFrozen.remove(id);
        if (f != null) {
            f.frozen.remove(id);
        }
    }

    /** A player died. */
    public void onDeath(Player p) {
        UUID id = p.getUniqueId();
        onQuit(id);
        p.setFreezeTicks(0);
    }

    public void shutdown() {
        for (BukkitTask t : new ArrayList<>(tasks)) {
            t.cancel();
        }
        tasks.clear();
        for (UUID id : new ArrayList<>(iceFrozen.keySet())) {
            Player pl = Bukkit.getPlayer(id);
            if (pl != null) {
                pl.setFreezeTicks(0);
            }
        }
        iceFrozen.clear();
        formations.clear();
        cleaves.clear();
        dismantles.clear();
    }
}
