package com.grandland.xpbottle;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Sign;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Openable;
import org.bukkit.block.data.type.Bed;
import org.bukkit.block.data.type.Switch;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class GrandLandXPBottlePlugin extends JavaPlugin implements Listener, TabCompleter {

    private NamespacedKey xpAmountKey;
    private NamespacedKey bottlerKey;

    private int minXp;
    private int maxXp;
    private boolean returnEmptyBottle;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadSettings();

        this.xpAmountKey = new NamespacedKey(this, "xp_amount");
        this.bottlerKey = new NamespacedKey(this, "bottler");

        getServer().getPluginManager().registerEvents(this, this);
        if (getCommand("xpbottle") != null) {
            getCommand("xpbottle").setExecutor(this);
            getCommand("xpbottle").setTabCompleter(this);
        }

        getLogger().info("GrandLandXPBottle v" + getDescription().getVersion() + " enabled (min=" + minXp + " XP).");
    }

    private void loadSettings() {
        reloadConfig();
        this.minXp = Math.max(1, getConfig().getInt("min-xp", 10));
        this.maxXp = Math.max(this.minXp, getConfig().getInt("max-xp", 1_000_000));
        this.returnEmptyBottle = getConfig().getBoolean("return-empty-bottle", false);
    }

    // -------------------- Events --------------------

    private static boolean isInteractiveBlock(Block b) {
        if (b == null) return false;
        Material m = b.getType();
        if (m == Material.ENDER_CHEST || m == Material.CRAFTING_TABLE || m == Material.ENCHANTING_TABLE
            || m == Material.ANVIL || m == Material.CHIPPED_ANVIL || m == Material.DAMAGED_ANVIL
            || m == Material.GRINDSTONE || m == Material.SMITHING_TABLE || m == Material.STONECUTTER
            || m == Material.LOOM || m == Material.CARTOGRAPHY_TABLE || m == Material.BEACON
            || m == Material.BELL || m == Material.NOTE_BLOCK || m == Material.JUKEBOX
            || m == Material.RESPAWN_ANCHOR || m == Material.REPEATER || m == Material.COMPARATOR
            || m == Material.DAYLIGHT_DETECTOR) {
            return true;
        }
        BlockData data = b.getBlockData();
        if (data instanceof Openable || data instanceof Switch || data instanceof Bed) {
            return true;
        }
        BlockState state = b.getState();
        return state instanceof InventoryHolder || state instanceof Sign;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerInteract(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        ItemStack item = event.getItem();
        int storedXp = getStoredXp(item);
        if (storedXp <= 0) {
            return;
        }

        Player player = event.getPlayer();
        if (action == Action.RIGHT_CLICK_BLOCK && !player.isSneaking() && isInteractiveBlock(event.getClickedBlock())) {
            // Prevent throwing the vanilla XP bottle while allowing normal chest/sign/door interaction!
            event.setUseItemInHand(Event.Result.DENY);
            return;
        }

        // Cancel vanilla Bottle o' Enchanting throw so exact XP is always awarded
        event.setCancelled(true);

        int consumeCount = player.isSneaking() ? item.getAmount() : 1;
        long totalToAddLong = (long) storedXp * consumeCount;
        int totalToAdd = (int) Math.min(Integer.MAX_VALUE, totalToAddLong);

        // Consume bottle(s) from the used hand
        int remaining = item.getAmount() - consumeCount;
        ItemStack updated = remaining > 0 ? item.clone() : null;
        if (updated != null) {
            updated.setAmount(remaining);
        }
        if (event.getHand() == EquipmentSlot.OFF_HAND) {
            player.getInventory().setItemInOffHand(updated);
        } else {
            player.getInventory().setItemInMainHand(updated);
        }

        if (returnEmptyBottle) {
            Map<Integer, ItemStack> overflow = player.getInventory().addItem(new ItemStack(Material.GLASS_BOTTLE, consumeCount));
            for (ItemStack left : overflow.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), left);
            }
        }

        // Award exact XP directly (immune to orb theft, lag, or Mending loss)
        int currentXp = getTotalExperience(player);
        int targetXp = (int) Math.min((long) Integer.MAX_VALUE, (long) currentXp + (long) totalToAdd);
        setTotalExperience(player, targetXp);

        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.9f, 1.15f);
        Particle particle = resolveParticle("HAPPY_VILLAGER", "VILLAGER_HAPPY");
        if (particle != null) {
            player.getWorld().spawnParticle(particle, player.getLocation().add(0, 1.1, 0), 10, 0.4, 0.4, 0.4, 0.05);
        }

        if (consumeCount > 1) {
            player.sendMessage(color("&8[&aXP Bottle&8] &aRedeemed &e" + consumeCount + "x &abottles for &e+"
                + formatInt(totalToAdd) + " XP &7(Level " + player.getLevel() + ")."));
        } else {
            player.sendMessage(color("&8[&aXP Bottle&8] &aRedeemed &e+" + formatInt(totalToAdd)
                + " XP &7(Level " + player.getLevel() + ")."));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDispense(BlockDispenseEvent event) {
        if (getStoredXp(event.getItem()) > 0) {
            event.setCancelled(true);
        }
    }

    // -------------------- Commands & Tab Complete --------------------

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("grandlandxpbottle.admin")) {
                sender.sendMessage(color("&cNo permission."));
                return true;
            }
            loadSettings();
            sender.sendMessage(color("&8[&aXP Bottle&8] &aReloaded config (min=" + minXp + ", max=" + maxXp + ")."));
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can use /xpbottle.");
            return true;
        }

        if (!player.hasPermission("grandlandxpbottle.use") && !player.hasPermission("grandlandxpbottle.admin")) {
            player.sendMessage(color("&cBottling XP unlocks at &5Enchanter &crank! &7(Anyone can still right-click to redeem XP Bottles.)"));
            return true;
        }

        if (args.length == 0 || args[0].equalsIgnoreCase("help")) {
            sendHelp(player);
            return true;
        }

        if (args[0].equalsIgnoreCase("check") || args[0].equalsIgnoreCase("info")) {
            int cur = getTotalExperience(player);
            player.sendMessage(color("&8[&aXP Bottle&8] &7You currently have &e" + formatInt(cur)
                + " XP &7(Level &e" + player.getLevel() + "&7)."));
            return true;
        }

        int currentXp = getTotalExperience(player);
        int amount = parseAmount(args[0], currentXp);
        if (amount <= 0) {
            player.sendMessage(color("&cInvalid amount '&e" + args[0] + "&c'. Use a number (e.g. &e500&c), levels (e.g. &e30L&c), or &eall&c."));
            return true;
        }

        if (amount < minXp) {
            player.sendMessage(color("&cMinimum XP per bottle is &e" + formatInt(minXp) + " XP&c."));
            return true;
        }
        if (amount > maxXp) {
            player.sendMessage(color("&cMaximum XP per bottle is &e" + formatInt(maxXp) + " XP&c."));
            return true;
        }
        if (currentXp < amount) {
            player.sendMessage(color("&cNot enough XP! You have &e" + formatInt(currentXp)
                + " XP &c(need &e" + formatInt(amount) + " XP&c)."));
            return true;
        }

        PlayerInventory inv = player.getInventory();
        if (!inv.contains(Material.GLASS_BOTTLE, 1)) {
            player.sendMessage(color("&cYou need at least &e1 Empty Glass Bottle &cin your inventory to bottle XP."));
            return true;
        }

        // Remove 1 empty glass bottle & deduct exact XP
        removeOneGlassBottle(inv);
        setTotalExperience(player, currentXp - amount);

        ItemStack bottle = createXpBottle(amount, player.getName());
        Map<Integer, ItemStack> overflow = inv.addItem(bottle);
        for (ItemStack left : overflow.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), left);
        }

        player.playSound(player.getLocation(), Sound.ITEM_BOTTLE_FILL, 1.0f, 1.2f);
        player.sendMessage(color("&8[&aXP Bottle&8] &aBottled &e" + formatInt(amount)
            + " XP &ainto an XP Bottle! &7(Remaining: " + formatInt(currentXp - amount) + " XP, Level " + player.getLevel() + ")"));
        return true;
    }

    private void sendHelp(Player player) {
        int cur = getTotalExperience(player);
        player.sendMessage(color("&8&m-----------------------------------------------------"));
        player.sendMessage(color("&5&lGrand Land XP Bottling &7(Enchanter+)"));
        player.sendMessage(color("&7• &e/xpbottle <xp> &7— Bottle an exact amount of XP (e.g. &e/xpbottle 500&7)"));
        player.sendMessage(color("&7• &e/xpbottle <N>L &7— Bottle &eN &7levels' worth of XP (e.g. &e/xpbottle 30L &7= 1,395 XP)"));
        player.sendMessage(color("&7• &e/xpbottle all &7— Bottle all of your current XP (&e" + formatInt(cur) + " XP&7)"));
        player.sendMessage(color("&7• &e/xpbottle check &7— Check your exact current XP points"));
        player.sendMessage(color("&7Requires &f1 Empty Glass Bottle &7per bottle (exact 1:1 XP, 0% loss)."));
        player.sendMessage(color("&7Right-click to redeem &7(Shift+Right-Click to redeem a stack). Tradeable on &e/flea&7!"));
        player.sendMessage(color("&8&m-----------------------------------------------------"));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> opts = new ArrayList<>(Arrays.asList("all", "check", "100", "500", "30L", "help"));
            if (sender.hasPermission("grandlandxpbottle.admin")) {
                opts.add("reload");
            }
            String prefix = args[0].toLowerCase(Locale.ROOT);
            opts.removeIf(s -> !s.toLowerCase(Locale.ROOT).startsWith(prefix));
            return opts;
        }
        return Collections.emptyList();
    }

    // -------------------- Item & XP Math Helpers --------------------

    private ItemStack createXpBottle(int xp, String bottlerName) {
        ItemStack item = new ItemStack(Material.EXPERIENCE_BOTTLE, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(color("&a&lXP Bottle &7(&e" + formatInt(xp) + " XP&7)"));
            meta.setLore(Arrays.asList(
                color("&7Contains: &e" + formatInt(xp) + " XP &8(exact)"),
                color("&7Bottled by: &f" + bottlerName),
                "",
                color("&aRight-Click &7to redeem instantly"),
                color("&aShift+Right-Click &7to redeem stack"),
                color("&8Tradeable with players & on /flea")
            ));
            PersistentDataContainer pdc = meta.getPersistentDataContainer();
            pdc.set(xpAmountKey, PersistentDataType.INTEGER, xp);
            pdc.set(bottlerKey, PersistentDataType.STRING, bottlerName);
            item.setItemMeta(meta);
        }
        return item;
    }

    private int getStoredXp(ItemStack item) {
        if (item == null || item.getType() != Material.EXPERIENCE_BOTTLE || !item.hasItemMeta()) {
            return 0;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return 0;
        Integer xp = meta.getPersistentDataContainer().get(xpAmountKey, PersistentDataType.INTEGER);
        return xp != null ? xp : 0;
    }

    private int parseAmount(String arg, int currentXp) {
        String s = arg.trim().toLowerCase(Locale.ROOT);
        if (s.equals("all")) {
            return currentXp;
        }
        if (s.endsWith("l")) {
            try {
                int levels = Integer.parseInt(s.substring(0, s.length() - 1));
                if (levels <= 0 || levels > 1000) return -1;
                return getExpAtLevel(levels);
            } catch (NumberFormatException e) {
                return -1;
            }
        }
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static void removeOneGlassBottle(PlayerInventory inv) {
        int slot = inv.first(Material.GLASS_BOTTLE);
        if (slot < 0) return;
        ItemStack stack = inv.getItem(slot);
        if (stack == null) return;
        if (stack.getAmount() <= 1) {
            inv.setItem(slot, null);
        } else {
            stack.setAmount(stack.getAmount() - 1);
            inv.setItem(slot, stack);
        }
    }

    // Exact Minecraft XP curve (avoids Bukkit's out-of-sync getTotalExperience)
    private static int getExpAtLevel(int level) {
        if (level <= 16) {
            return level * level + 6 * level;
        }
        if (level <= 31) {
            return (int) Math.round(2.5 * level * level - 40.5 * level + 360.0);
        }
        return (int) Math.round(4.5 * level * level - 162.5 * level + 2220.0);
    }

    private static int getExpToNextLevel(int level) {
        if (level <= 15) {
            return 2 * level + 7;
        }
        if (level <= 30) {
            return 5 * level - 38;
        }
        return 9 * level - 158;
    }

    private static int getTotalExperience(Player player) {
        int level = player.getLevel();
        int base = getExpAtLevel(level);
        int progress = Math.round(player.getExp() * getExpToNextLevel(level));
        return Math.max(0, base + progress);
    }

    private static void setTotalExperience(Player player, int totalXp) {
        int target = Math.max(0, totalXp);
        player.setExp(0.0f);
        player.setLevel(0);
        player.setTotalExperience(0);

        int level = 0;
        while (true) {
            int next = getExpToNextLevel(level);
            if (target < next) {
                break;
            }
            target -= next;
            level++;
        }

        player.setLevel(level);
        float frac = (float) target / (float) getExpToNextLevel(level);
        player.setExp(Math.max(0.0f, Math.min(0.9999f, frac)));
        player.setTotalExperience(Math.max(0, totalXp));
    }

    private static Particle resolveParticle(String... names) {
        for (String name : names) {
            try {
                return Particle.valueOf(name);
            } catch (IllegalArgumentException ignored) {
            }
        }
        return null;
    }

    private static String formatInt(int n) {
        return String.format(Locale.US, "%,d", n);
    }

    private static String color(String s) {
        return ChatColor.translateAlternateColorCodes('&', s);
    }
}
