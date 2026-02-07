package me.GamingMaster0211.ChunkLoadersUltimate;

import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.ComponentBuilder;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import java.util.*;

public class CLUMain extends JavaPlugin implements Listener {

    private final Material placeholderBlock = Material.STRUCTURE_VOID;
    private final Map<Block, ChunkLoaderData> chunkLoaders = new HashMap<>();
    private final Map<UUID, Integer> pendingPurchases = new HashMap<>();
    private FileConfiguration config;

    @Override
    public void onEnable() {
        this.saveDefaultConfig();
        this.config = getConfig();
        getServer().getPluginManager().registerEvents(this, this);
        loadChunkLoaders();
        getLogger().info("ChunkLoadersUltimate enabled.");
    }

    @Override
    public void onDisable() {
        saveChunkLoaders();
        for (ChunkLoaderData data : chunkLoaders.values()) {
            data.getArmorStand().remove();
            data.getBlock().getWorld().getChunkAt(data.getBlock().getLocation()).setForceLoaded(false);
        }
        chunkLoaders.clear();
        pendingPurchases.clear();
        getLogger().info("ChunkLoadersUltimate disabled.");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage(ChatColor.RED + "Only players can use this command!");
            return true;
        }

        Player player = (Player) sender;

        if (args.length == 0) {
            sendUsage(player);
            return true;
        }

        String sub = args[0].toLowerCase();

        switch (sub) {
            case "get":
                requestChunkLoaderPurchase(player, 1);
                return true;

            case "confirm":
                if (!pendingPurchases.containsKey(player.getUniqueId())) {
                    player.sendMessage(ChatColor.RED + "You have no pending purchase.");
                    return true;
                }

                int amount = pendingPurchases.get(player.getUniqueId());
                giveChunkLoader(player, amount);
                pendingPurchases.remove(player.getUniqueId());
                return true;

            case "massbuy":
                if (args.length < 2) {
                    player.sendMessage(ChatColor.RED + "Usage: /clu massbuy <amount>");
                    return true;
                }

                int massAmount;
                try {
                    massAmount = Integer.parseInt(args[1]);
                    if (massAmount <= 0) throw new NumberFormatException();
                } catch (NumberFormatException e) {
                    player.sendMessage(ChatColor.RED + "Please provide a valid positive number.");
                    return true;
                }

                requestChunkLoaderPurchase(player, massAmount);
                return true;

            case "version":
                player.sendMessage(ChatColor.AQUA + "ChunkLoadersUltimate v" + getDescription().getVersion());
                return true;

            case "usage":
                sendUsage(player);
                return true;

            case "reload":
                reloadConfig();
                config = getConfig();
                player.sendMessage(ChatColor.GREEN + "ChunkLoadersUltimate config reloaded!");
                return true;

            default:
                sendUsage(player);
                return true;
        }
    }

    private void sendUsage(Player player) {
        player.sendMessage(ChatColor.AQUA + "===== ChunkLoadersUltimate Commands =====");
        player.sendMessage(ChatColor.YELLOW + "/clu get" + ChatColor.WHITE + " - Purchase a Chunk Loader block.");
        player.sendMessage(ChatColor.YELLOW + "/clu massbuy <amount>" + ChatColor.WHITE + " - Purchase multiple Chunk Loader blocks.");
        player.sendMessage(ChatColor.YELLOW + "/clu confirm" + ChatColor.WHITE + " - Confirm pending purchase.");
        player.sendMessage(ChatColor.YELLOW + "/clu version" + ChatColor.WHITE + " - Show plugin version.");
        player.sendMessage(ChatColor.YELLOW + "/clu usage" + ChatColor.WHITE + " - Show this usage info.");
        player.sendMessage(ChatColor.YELLOW + "/clu reload" + ChatColor.WHITE + " - Reload the plugin and config.");
    }

    private void requestChunkLoaderPurchase(Player player, int amount) {
        Material priceItem = Material.valueOf(config.getString("chunkloader-price.item", "DIAMOND"));
        int priceAmount = config.getInt("chunkloader-price.amount", 3);
        int totalPrice = priceAmount * amount;

        if (!player.getInventory().contains(priceItem, totalPrice)) {
            player.sendMessage(ChatColor.RED + "You need " + totalPrice + " " + priceItem.name() + "(s) to buy " + amount + " Chunk Loader(s)!");
            return;
        }

        pendingPurchases.put(player.getUniqueId(), amount);

        TextComponent message = new TextComponent(ChatColor.YELLOW + "Click ");
        TextComponent click = new TextComponent("[here]");
        click.setColor(net.md_5.bungee.api.ChatColor.GREEN);
        click.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/clu confirm"));
        click.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                new ComponentBuilder(ChatColor.GRAY + "Confirm purchase of " + amount + " Chunk Loader(s)").create()));
        message.addExtra(click);
        message.addExtra(ChatColor.YELLOW + " or type " + ChatColor.GREEN + "/clu confirm" + ChatColor.YELLOW + " to confirm your purchase!");
        player.spigot().sendMessage(message);
    }

    private void giveChunkLoader(Player player, int amount) {
        Material priceItem = Material.valueOf(config.getString("chunkloader-price.item", "DIAMOND"));
        int priceAmount = config.getInt("chunkloader-price.amount", 3);
        int totalPrice = priceAmount * amount;

        if (!player.getInventory().contains(priceItem, totalPrice)) {
            player.sendMessage(ChatColor.RED + "You no longer have enough " + priceItem.name() + "!");
            return;
        }

        player.getInventory().removeItem(new ItemStack(priceItem, totalPrice));
        ItemStack chunkLoader = createChunkLoaderItem();
        chunkLoader.setAmount(amount);
        player.getInventory().addItem(chunkLoader);
        player.sendMessage(ChatColor.GREEN + "You bought " + amount + " Chunk Loader(s) for " + totalPrice + " " + priceItem.name() + "!");
    }

    private ItemStack createChunkLoaderItem() {
        ItemStack beacon = new ItemStack(Material.BEACON);
        ItemMeta meta = beacon.getItemMeta();
        meta.setDisplayName(ChatColor.GOLD + "Chunk Loader");
        meta.setLore(Arrays.asList(
                ChatColor.GRAY + "Place this in a chunk",
                ChatColor.GRAY + "to keep the chunk always",
                ChatColor.GRAY + "loaded!"
        ));
        NamespacedKey key = new NamespacedKey(this, "chunkloader_item");
        meta.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
        beacon.setItemMeta(meta);
        return beacon;
    }

    @EventHandler
    public void onPlayerPlaceChunkLoader(PlayerInteractEvent event) {
        if (!event.hasItem()) return;
        ItemStack item = event.getItem();
        if (item.getType() != Material.BEACON) return;

        NamespacedKey key = new NamespacedKey(this, "chunkloader_item");
        if (!item.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.BYTE)) return;

        event.setCancelled(true);
        Block targetBlock = event.getClickedBlock().getRelative(event.getBlockFace());
        targetBlock.setType(placeholderBlock);

        ArmorStand stand = targetBlock.getWorld().spawn(targetBlock.getLocation().add(0.5, -1, 0.5), ArmorStand.class);
        stand.setVisible(false);
        stand.setMarker(true);
        stand.setGravity(false);
        stand.setHelmet(new ItemStack(Material.BEACON));

        targetBlock.getWorld().getChunkAt(targetBlock.getLocation()).setForceLoaded(true);
        ChunkLoaderData data = new ChunkLoaderData(targetBlock, stand, true);
        chunkLoaders.put(targetBlock, data);
        saveChunkLoaders();

        item.setAmount(item.getAmount() - 1);
    }

    @EventHandler
    public void onBeaconClick(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (block != null && chunkLoaders.containsKey(block)) {
            event.setCancelled(true);
            openChunkLoaderMenu((Player) event.getPlayer(), block);
        }
    }

    private void openChunkLoaderMenu(Player player, Block block) {
        Inventory inv = Bukkit.createInventory((InventoryHolder) null, 9, ChatColor.DARK_GREEN + "Chunk Loader");
        ChunkLoaderData data = chunkLoaders.get(block);
        data.setInventory(inv);

        ItemStack toggle = new ItemStack(data.isEnabled() ? Material.EMERALD_BLOCK : Material.REDSTONE_BLOCK);
        ItemMeta toggleMeta = toggle.getItemMeta();
        toggleMeta.setDisplayName(ChatColor.AQUA + "Toggle Chunk Loader");
        toggleMeta.setLore(Arrays.asList(ChatColor.GRAY + "Turn this chunk", ChatColor.GRAY + "loader on or off."));
        toggle.setItemMeta(toggleMeta);
        inv.setItem(3, toggle);

        ItemStack pickup = new ItemStack(Material.DIAMOND_BLOCK);
        ItemMeta pickupMeta = pickup.getItemMeta();
        pickupMeta.setDisplayName(ChatColor.GREEN + "Pickup Chunk Loader");
        pickupMeta.setLore(Arrays.asList(ChatColor.GRAY + "Picks up the", ChatColor.GRAY + "chunk loader."));
        pickup.setItemMeta(pickupMeta);
        inv.setItem(5, pickup);

        for (int i = 0; i < 9; i++) {
            if (i != 3 && i != 5) {
                ItemStack pane = new ItemStack(data.isEnabled() ? Material.LIME_STAINED_GLASS_PANE : Material.RED_STAINED_GLASS_PANE);
                ItemMeta pm = pane.getItemMeta();
                pm.setDisplayName(" ");
                pane.setItemMeta(pm);
                inv.setItem(i, pane);
            }
        }

        player.openInventory(inv);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) return;
        Player player = (Player) event.getWhoClicked();
        if (!event.getView().getTitle().equals(ChatColor.DARK_GREEN + "Chunk Loader")) return;

        event.setCancelled(true);
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || clicked.getType() == Material.AIR) return;

        Block placeholderBlock = null;
        ChunkLoaderData data = null;

        for (Map.Entry<Block, ChunkLoaderData> entry : chunkLoaders.entrySet()) {
            if (entry.getValue().getInventory() == event.getInventory()) {
                placeholderBlock = entry.getKey();
                data = entry.getValue();
                break;
            }
        }

        if (data == null || placeholderBlock == null) return;

        Material type = clicked.getType();
        if (type == Material.EMERALD_BLOCK || type == Material.REDSTONE_BLOCK) {
            data.toggle();
            player.closeInventory();
            openChunkLoaderMenu(player, placeholderBlock);
            saveChunkLoaders();
        } else if (type == Material.DIAMOND_BLOCK) {
            placeholderBlock.getWorld().getChunkAt(placeholderBlock.getLocation()).setForceLoaded(false);
            placeholderBlock.getWorld().dropItemNaturally(placeholderBlock.getLocation(), createChunkLoaderItem());
            data.getArmorStand().remove();
            chunkLoaders.remove(placeholderBlock);
            placeholderBlock.setType(Material.AIR);
            player.sendMessage(ChatColor.GREEN + "Chunk Loader picked up!");
            player.closeInventory();
            saveChunkLoaders();
        }
    }

    @EventHandler
    public void onChunkLoaderBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (!chunkLoaders.containsKey(block)) return;

        event.setCancelled(true);
        ChunkLoaderData data = chunkLoaders.get(block);
        block.getWorld().getChunkAt(block.getLocation()).setForceLoaded(false);
        data.getArmorStand().remove();
        block.setType(Material.AIR);
        block.getWorld().dropItemNaturally(block.getLocation(), createChunkLoaderItem());
        chunkLoaders.remove(block);
        saveChunkLoaders();
    }

    private void saveChunkLoaders() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (ChunkLoaderData data : chunkLoaders.values()) {
            Map<String, Object> map = new HashMap<>();
            map.put("world", data.getBlock().getWorld().getName());
            map.put("x", data.getBlock().getX());
            map.put("y", data.getBlock().getY());
            map.put("z", data.getBlock().getZ());
            map.put("enabled", data.isEnabled());
            list.add(map);
        }
        config.set("chunkloaders", list);
        saveConfig();
    }

    private void loadChunkLoaders() {
        List<Map<?, ?>> list = config.getMapList("chunkloaders");
        for (Map<?, ?> map : list) {
            String worldName = (String) map.get("world");
            int x = (int) map.get("x");
            int y = (int) map.get("y");
            int z = (int) map.get("z");
            boolean enabled = (boolean) map.get("enabled");

            Block block = Bukkit.getWorld(worldName).getBlockAt(x, y, z);
            block.setType(placeholderBlock);

            ArmorStand stand = block.getWorld().spawn(block.getLocation().add(0.5, -1, 0.5), ArmorStand.class);
            stand.setVisible(false);
            stand.setMarker(true);
            stand.setGravity(false);
            stand.setHelmet(new ItemStack(Material.BEACON));

            block.getWorld().getChunkAt(block.getLocation()).setForceLoaded(enabled);

            chunkLoaders.put(block, new ChunkLoaderData(block, stand, enabled));
        }
    }

    private class ChunkLoaderData {
        private final Block block;
        private final ArmorStand armorStand;
        private boolean enabled;
        private Inventory inventory;

        public ChunkLoaderData(Block block, ArmorStand armorStand, boolean enabled) {
            this.block = block;
            this.armorStand = armorStand;
            this.enabled = enabled;
        }

        public Block getBlock() { return block; }
        public ArmorStand getArmorStand() { return armorStand; }
        public boolean isEnabled() { return enabled; }
        public void setInventory(Inventory inv) { this.inventory = inv; }
        public Inventory getInventory() { return inventory; }
        public void toggle() {
            enabled = !enabled;
            block.getWorld().getChunkAt(block.getLocation()).setForceLoaded(enabled);
        }
    }
}
