package dev.redeemedgem;

import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

/**
 * What the abilities need from the server's events: holding players frozen by an Ice Formation in place,
 * starting Cleave from a hit, and clean-up when somebody leaves or dies.
 */
public final class AbilityListener implements Listener {

    private final GemManager gem;
    private final GemAbilities abilities;

    public AbilityListener(RedeemedGemPlugin plugin, GemManager gem) {
        this.gem = gem;
        this.abilities = gem.abilities();
    }

    // ------------------------------------------------------------------
    // Ice Formation: frozen players can't move, jump, or ender pearl / chorus fruit away
    // (Boogie Woogie can still swap them, that is a plugin teleport)
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (!abilities.isFrozen(e.getPlayer().getUniqueId())) {
            return;
        }
        Location from = e.getFrom();
        Location to = e.getTo();
        if (to == null) {
            return;
        }
        if (from.getX() != to.getX() || from.getY() != to.getY() || from.getZ() != to.getZ()) {
            // Stay where they are, but let them look around.
            Location stay = from.clone();
            stay.setYaw(to.getYaw());
            stay.setPitch(to.getPitch());
            e.setTo(stay);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        if (!abilities.isFrozen(e.getPlayer().getUniqueId())) {
            return;
        }
        PlayerTeleportEvent.TeleportCause cause = e.getCause();
        if (cause == PlayerTeleportEvent.TeleportCause.ENDER_PEARL
                || cause == PlayerTeleportEvent.TeleportCause.CHORUS_FRUIT) {
            e.setCancelled(true);
        }
    }

    // ------------------------------------------------------------------
    // Cleave starts from a normal melee hit with the gem in the main hand
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (gem.isDealing()) {
            return; // the gem's own damage never starts another ability
        }
        if (e.getCause() == EntityDamageEvent.DamageCause.ENTITY_ATTACK
                && e.getDamager() instanceof Player p && e.getEntity() instanceof LivingEntity victim) {
            abilities.onMeleeHit(p, victim);
        }
    }

    // ------------------------------------------------------------------
    // Clean-up
    // ------------------------------------------------------------------

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        abilities.onQuit(e.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        abilities.onDeath(e.getPlayer());
    }
}
