package dev.redeemedgem;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class RedeemedCommand implements CommandExecutor, TabCompleter {

    private final RedeemedGemPlugin plugin;

    public RedeemedCommand(RedeemedGemPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        String sub = args.length == 0 ? "" : args[0].toLowerCase();
        // Trust commands are for every player; everything else is admin only.
        boolean open = sub.equals("trust") || sub.equals("untrust") || sub.equals("trusted");
        if (!open && !sender.hasPermission("redeemedgem.admin")) {
            sender.sendMessage(plugin.msg("no-permission"));
            return true;
        }
        if (args.length == 0) {
            usage(sender);
            return true;
        }

        switch (sub) {
            case "trust" -> trust(sender, args);
            case "untrust" -> {
                if (args.length < 2) {
                    sender.sendMessage(Component.text("Usage: /redeemed untrust <player>", NamedTextColor.RED));
                } else {
                    untrust(sender, args[1]);
                }
            }
            case "trusted" -> listTrusted(sender);
            case "give" -> give(sender, args);
            case "take" -> take(sender, args);
            case "config" -> openConfig(sender);
            case "status" -> status(sender, args);
            case "cooldown" -> cooldown(sender, args);
            case "reload" -> {
                plugin.reload();
                sender.sendMessage(Component.text("RedeemedGem reloaded.", NamedTextColor.GREEN));
            }
            default -> usage(sender);
        }
        return true;
    }

    // ------------------------------------------------------------------
    // Trust: the gem's abilities never affect trusted players. Everyone else is a normal target.
    // ------------------------------------------------------------------

    private OfflinePlayer findPlayer(String name) {
        Player online = Bukkit.getPlayerExact(name);
        return online != null ? online : Bukkit.getOfflinePlayerIfCached(name);
    }

    private void trust(CommandSender sender, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage(Component.text("Players only.", NamedTextColor.RED));
            return;
        }
        if (!p.hasPermission("redeemedgem.trust")) {
            p.sendMessage(plugin.msg("no-permission"));
            return;
        }
        if (args.length < 2) {
            p.sendMessage(Component.text("Usage: /redeemed trust <player> | /redeemed trust remove <player> | /redeemed trust list",
                    NamedTextColor.GRAY));
            return;
        }
        String first = args[1].toLowerCase();
        if (first.equals("list")) {
            listTrusted(p);
            return;
        }
        if (first.equals("remove")) {
            if (args.length < 3) {
                p.sendMessage(Component.text("Usage: /redeemed trust remove <player>", NamedTextColor.RED));
            } else {
                untrust(p, args[2]);
            }
            return;
        }

        OfflinePlayer target = findPlayer(args[1]);
        if (target == null) {
            p.sendMessage(Component.text("Player not found.", NamedTextColor.RED));
            return;
        }
        if (target.getUniqueId().equals(p.getUniqueId())) {
            p.sendMessage(Component.text("You can't trust yourself.", NamedTextColor.RED));
            return;
        }
        String name = target.getName() != null ? target.getName() : args[1];
        if (plugin.trust().add(p.getUniqueId(), target.getUniqueId())) {
            p.sendMessage(Component.text(name + " is now trusted. Your gem's abilities won't affect them, "
                    + "and your Sanctified Hearth will heal them.", NamedTextColor.GREEN));
        } else {
            p.sendMessage(Component.text(name + " is already trusted.", NamedTextColor.GRAY));
        }
    }

    private void untrust(CommandSender sender, String name) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage(Component.text("Players only.", NamedTextColor.RED));
            return;
        }
        OfflinePlayer target = findPlayer(name);
        if (target == null) {
            p.sendMessage(Component.text("Player not found.", NamedTextColor.RED));
            return;
        }
        if (plugin.trust().remove(p.getUniqueId(), target.getUniqueId())) {
            p.sendMessage(Component.text((target.getName() != null ? target.getName() : name)
                    + " is no longer trusted. They are a normal target again.", NamedTextColor.YELLOW));
        } else {
            p.sendMessage(Component.text("That player isn't trusted.", NamedTextColor.GRAY));
        }
    }

    private void listTrusted(CommandSender sender) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage(Component.text("Players only.", NamedTextColor.RED));
            return;
        }
        List<String> names = new ArrayList<>();
        for (UUID id : plugin.trust().list(p.getUniqueId())) {
            String n = Bukkit.getOfflinePlayer(id).getName();
            names.add(n != null ? n : id.toString());
        }
        p.sendMessage(Component.text(
                names.isEmpty() ? "You haven't trusted anyone." : "Trusted: " + String.join(", ", names),
                NamedTextColor.GRAY));
    }

    // ------------------------------------------------------------------
    // Admin
    // ------------------------------------------------------------------

    private void give(CommandSender sender, String[] args) {
        if (!canUseAdmin(sender)) {
            sender.sendMessage(plugin.msg("no-permission"));
            return;
        }
        Player target = args.length >= 2 ? Bukkit.getPlayer(args[1])
                : (sender instanceof Player p ? p : null);
        if (target == null) {
            sender.sendMessage(Component.text("Player not found. Use /redeemed give <player> [amount]", NamedTextColor.RED));
            return;
        }
        int amount = 1;
        if (args.length >= 3) {
            try {
                amount = Math.max(1, Math.min(8, Integer.parseInt(args[2])));
            } catch (NumberFormatException ignored) {
                amount = 1;
            }
        }
        for (int i = 0; i < amount; i++) {
            ItemStack item = plugin.items().createGem();
            for (ItemStack leftover : target.getInventory().addItem(item).values()) {
                target.getWorld().dropItemNaturally(target.getLocation(), leftover);
            }
        }
        sender.sendMessage(Component.text("Gave " + amount + "x Redeemed Gem to " + target.getName() + ".",
                NamedTextColor.GREEN));
    }

    /** Takes every Redeemed Gem from a player and removes its hearts and Hero of the Village with it. */
    private void take(CommandSender sender, String[] args) {
        if (!canUseAdmin(sender)) {
            sender.sendMessage(plugin.msg("no-permission"));
            return;
        }
        if (args.length < 2) {
            sender.sendMessage(Component.text("Usage: /redeemed take <player>", NamedTextColor.RED));
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            sender.sendMessage(Component.text("Player not found (they have to be online).", NamedTextColor.RED));
            return;
        }
        int removed = 0;
        ItemStack[] contents = target.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) {
            if (plugin.items().isGem(contents[i])) {
                target.getInventory().setItem(i, null);
                removed++;
            }
        }
        plugin.gem().clearPassives(target);
        plugin.gem().resetAll(target.getUniqueId());
        sender.sendMessage(Component.text("Took " + removed + " gem(s) from " + target.getName() + ".",
                NamedTextColor.GREEN));
    }

    /** /redeemed cooldown reset [player]: refills the charges and clears the cooldowns (handy for testing). */
    private void cooldown(CommandSender sender, String[] args) {
        if (args.length < 2 || !args[1].equalsIgnoreCase("reset")) {
            sender.sendMessage(Component.text("Usage: /redeemed cooldown reset [player]", NamedTextColor.GRAY));
            return;
        }
        Player target = args.length >= 3 ? Bukkit.getPlayerExact(args[2])
                : (sender instanceof Player p ? p : null);
        if (target == null) {
            sender.sendMessage(Component.text("Player not found.", NamedTextColor.RED));
            return;
        }
        plugin.gem().resetAll(target.getUniqueId());
        sender.sendMessage(Component.text("Reset the Redeemed Gem charges and cooldowns for " + target.getName() + ".",
                NamedTextColor.GREEN));
    }

    /** The dialog config menu (needs Paper 1.21.7+). Limited to the same names as /redeemed give. */
    private void openConfig(CommandSender sender) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage(Component.text("Players only.", NamedTextColor.RED));
            return;
        }
        if (!canUseAdmin(sender)) {
            sender.sendMessage(plugin.msg("no-permission"));
            return;
        }
        try {
            new ConfigMenu(plugin).open(p);
        } catch (NoClassDefFoundError | NoSuchMethodError e) {
            p.sendMessage(Component.text("The config menu needs Paper 1.21.7 or newer.", NamedTextColor.RED));
        }
    }

    /** What the plugin knows about a player, handy for checking things. */
    private void status(CommandSender sender, String[] args) {
        Player target = args.length >= 2 ? Bukkit.getPlayerExact(args[1])
                : (sender instanceof Player p ? p : null);
        if (target == null) {
            sender.sendMessage(Component.text("Player not found.", NamedTextColor.RED));
            return;
        }
        GemManager gem = plugin.gem();
        sender.sendMessage(Component.text("--- " + target.getName() + " ---", NamedTextColor.GOLD));
        sender.sendMessage(Component.text("Has the gem: " + (gem.hasGem(target) ? "yes" : "no")
                + (gem.carriesGem(target) ? " (in hotbar or offhand)" : ""), NamedTextColor.GRAY));
        sender.sendMessage(Component.text("left: " + gem.chargesOf(target.getUniqueId()) + "/" + gem.maxCharges()
                + " charges", NamedTextColor.GRAY));
        for (GemState.Slot slot : new GemState.Slot[] {GemState.Slot.MIDDLE, GemState.Slot.RIGHT}) {
            GemState.Status st = gem.state().status(target.getUniqueId(), slot);
            String text = switch (st.phase()) {
                case READY -> "ready";
                case ACTIVE -> "active";
                case COOLDOWN -> GemState.formatTime(st.remainingMs());
            };
            sender.sendMessage(Component.text(slot.name().toLowerCase() + ": " + text, NamedTextColor.GRAY));
        }
        sender.sendMessage(Component.text("Max health: " + target.getAttribute(
                org.bukkit.attribute.Attribute.MAX_HEALTH).getValue() / 2.0 + " hearts", NamedTextColor.GRAY));
    }

    /** Only the names in give-restricted-to may use the admin commands (console always can). */
    private boolean canUseAdmin(CommandSender sender) {
        if (!(sender instanceof Player p)) {
            return true;
        }
        List<String> allowed = plugin.getConfig().getStringList("give-restricted-to");
        if (allowed.isEmpty()) {
            return true;
        }
        return allowed.stream().anyMatch(n -> n.equalsIgnoreCase(p.getName()));
    }

    private void usage(CommandSender sender) {
        sender.sendMessage(Component.text(
                "/redeemed trust <player|remove <player>|list> | give [player] [amount] | take <player> | config | status [player] | cooldown reset [player] | reload",
                NamedTextColor.GRAY));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        boolean admin = sender.hasPermission("redeemedgem.admin");
        if (args.length == 1) {
            List<String> subs = new ArrayList<>(List.of("trust", "untrust", "trusted"));
            if (admin) {
                subs.addAll(List.of("give", "take", "config", "status", "cooldown", "reload"));
            }
            return filter(subs, args[0]);
        }
        List<String> online = Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
        if (sender instanceof Player self) {
            List<String> trusted = plugin.trust().list(self.getUniqueId()).stream()
                    .map(id -> Bukkit.getOfflinePlayer(id).getName())
                    .filter(n -> n != null).toList();
            if (args[0].equalsIgnoreCase("trust")) {
                if (args.length == 2) {
                    List<String> opts = new ArrayList<>(online);
                    opts.addAll(List.of("remove", "list"));
                    return filter(opts, args[1]);
                }
                if (args.length == 3 && args[1].equalsIgnoreCase("remove")) {
                    return filter(trusted, args[2]);
                }
            }
            if (args[0].equalsIgnoreCase("untrust") && args.length == 2) {
                return filter(trusted, args[1]);
            }
        }
        if (!admin) {
            return List.of();
        }
        if (args[0].equalsIgnoreCase("cooldown") && args.length == 2) {
            return filter(List.of("reset"), args[1]);
        }
        if ((args[0].equalsIgnoreCase("give") || args[0].equalsIgnoreCase("take")
                || args[0].equalsIgnoreCase("status")) && args.length == 2) {
            return filter(online, args[1]);
        }
        if (args[0].equalsIgnoreCase("cooldown") && args.length == 3) {
            return filter(online, args[2]);
        }
        return List.of();
    }

    private List<String> filter(List<String> options, String prefix) {
        String p = prefix.toLowerCase();
        return options.stream().filter(o -> o.toLowerCase().startsWith(p)).toList();
    }
}
