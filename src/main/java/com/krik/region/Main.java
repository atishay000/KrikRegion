package com.krik.region;

import cn.nukkit.Player;
import cn.nukkit.block.Block;
import cn.nukkit.command.Command;
import cn.nukkit.command.CommandSender;
import cn.nukkit.event.EventHandler;
import cn.nukkit.event.EventPriority;
import cn.nukkit.event.Listener;
import cn.nukkit.event.block.BlockBreakEvent;
import cn.nukkit.event.block.BlockPlaceEvent;
import cn.nukkit.event.entity.EntityDamageByEntityEvent;
import cn.nukkit.event.entity.EntityDamageEvent;
import cn.nukkit.event.entity.EntityExplodeEvent;
import cn.nukkit.event.player.PlayerDropItemEvent;
import cn.nukkit.event.player.PlayerFormRespondedEvent;
import cn.nukkit.event.player.PlayerInteractEvent;
import cn.nukkit.event.player.PlayerMoveEvent;
import cn.nukkit.event.player.PlayerQuitEvent;
import cn.nukkit.form.element.ElementButton;
import cn.nukkit.form.element.ElementButtonImageData;
import cn.nukkit.form.element.ElementInput;
import cn.nukkit.form.element.ElementLabel;
import cn.nukkit.form.element.ElementToggle;
import cn.nukkit.form.response.FormResponseCustom;
import cn.nukkit.form.response.FormResponseSimple;
import cn.nukkit.form.window.FormWindowCustom;
import cn.nukkit.form.window.FormWindowSimple;
import cn.nukkit.item.Item;
import cn.nukkit.level.Level;
import cn.nukkit.level.Position;
import cn.nukkit.math.Vector3;
import cn.nukkit.network.protocol.UpdateBlockPacket;
import cn.nukkit.plugin.PluginBase;
import cn.nukkit.utils.Config;

import java.io.File;
import java.util.*;

public class Main extends PluginBase implements Listener {

    private Config pluginConfig;
    private Config messagesConfig;
    private Config regionsConfig;

    private final Map<String, Position> pos1Map = new HashMap<>();
    private final Map<String, Position> pos2Map = new HashMap<>();
    private final Map<String, Set<String>> fakeBlockKeysMap = new HashMap<>();
    private final Map<String, List<Vector3>> fakeBlocksMap = new HashMap<>();
    private final Map<String, Long> lastSelectTimeMap = new HashMap<>();
    private final Map<String, String> selectedRegionMap = new HashMap<>();

    private static final int FORM_MAIN = 71001;
    private static final int FORM_CREATE = 71002;
    private static final int FORM_MY_REGIONS = 71003;
    private static final int FORM_REGION_MANAGE = 71004;
    private static final int FORM_FLAGS = 71005;
    private static final int FORM_ADD_MEMBER = 71006;
    private static final int FORM_REMOVE_MEMBER = 71007;
    private static final int FORM_DELETE_LIST = 71008;
    private static final int FORM_GUIDE = 71009;

    private static final String[] ALL_FLAGS = {
            "pvp", "block-break", "block-place", "chest",
            "interact", "explosion", "item-drop", "item-pickup",
            "mob-spawn", "damage-animals", "fall-damage", "fire"
    };

    @Override
    public void onEnable() {
        getDataFolder().mkdirs();
        loadConfigs();
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("§aKrikRegion enabled successfully!");
    }

    @Override
    public void onDisable() {
        if (regionsConfig != null) regionsConfig.save();
        if (pluginConfig != null) pluginConfig.save();
        if (messagesConfig != null) messagesConfig.save();
    }

    // ==================== CONFIGS & MESSAGES SETUP ====================

    private void loadConfigs() {
        pluginConfig = new Config(new File(getDataFolder(), "config.yml"), Config.YAML);
        setConfigDefault("prefix", "§l§bᴋʀɪᴋʀᴇɢɪᴏɴ §r§8» ");
        setConfigDefault("border-block-id", 236);
        setConfigDefault("border-block-meta", 15);
        setConfigDefault("max-border-blocks", 2000);

        // Multipass Rank Region Count Limits (No Block Size Limit)
        setConfigDefault("ranks.default.max-regions", 2);
        setConfigDefault("ranks.vip.max-regions", 5);
        setConfigDefault("ranks.creative.max-regions", 10);
        setConfigDefault("ranks.administer.max-regions", 50);

        for (String flag : ALL_FLAGS) {
            boolean def = flag.equals("fall-damage") || flag.equals("item-drop") || flag.equals("item-pickup");
            setConfigDefault("default-flags." + flag, def);
        }
        pluginConfig.save();

        messagesConfig = new Config(new File(getDataFolder(), "messages.yml"), Config.YAML);
        setMsgDefault("only-player", "§cᴛʜɪs ᴄᴏᴍᴍᴀɴᴅ ᴄᴀɴ ᴏɴʟʏ ʙᴇ ᴜsᴇᴅ ɪɴ-ɢᴀᴍᴇ.");
        setMsgDefault("reloaded", "§aᴄᴏɴꜰɪɢ ᴀɴᴅ ᴍᴇssᴀɢᴇs ʀᴇʟᴏᴀᴅᴇᴅ sᴜᴄᴄᴇssꜰᴜʟʟʏ!");
        setMsgDefault("no-permission", "§cʏᴏᴜ ᴅᴏ ɴᴏᴛ ʜᴀᴠᴇ ᴘᴇʀᴍɪssɪᴏɴ ᴛᴏ ᴜsᴇ ᴛʜɪs.");
        setMsgDefault("pos1-set", "§aᴘᴏs1 sᴇᴛ ᴀᴛ §e{x}, {y}, {z}");
        setMsgDefault("pos2-set", "§aᴘᴏs2 sᴇᴛ ᴀᴛ §e{x}, {y}, {z}");
        setMsgDefault("selection-cleared", "§eᴄᴜʀʀᴇɴᴛ sᴇʟᴇᴄᴛɪᴏɴ ᴀɴᴅ ʙᴏʀᴅᴇʀ ʙʟᴏᴄᴋs ᴄʟᴇᴀʀᴇᴅ.");
        setMsgDefault("usage-create", "§cᴜsᴀɢᴇ: /rg create <regionName>");
        setMsgDefault("usage-setlimit", "§cᴜsᴀɢᴇ: /rg setlimit <rank> <maxRegions>");
        setMsgDefault("invalid-number", "§cᴘʟᴇᴀsᴇ ᴇɴᴛᴇʀ ᴀ ᴠᴀʟɪᴅ ɴᴜᴍʙᴇʀ!");
        setMsgDefault("limit-updated", "§aʀᴀɴᴋ §e{rank} §aᴍᴀx ʀᴇɢɪᴏɴs ʟɪᴍɪᴛ sᴀᴠᴇᴅ: §e{regions}§a!");
        setMsgDefault("my-limits", "§bʏᴏᴜʀ ʀᴇɢɪᴏɴ ʟɪᴍɪᴛ §8» §e{used}/{max_regions}");
        setMsgDefault("empty-name", "§cʀᴇɢɪᴏɴ ɴᴀᴍᴇ ᴄᴀɴɴᴏᴛ ʙᴇ ᴇᴍᴘᴛʏ!");
        setMsgDefault("invalid-name", "§cᴜsᴇ ᴏɴʟʏ ʟᴇᴛᴛᴇʀs ᴀɴᴅ ɴᴜᴍʙᴇʀs ꜰᴏʀ ʀᴇɢɪᴏɴ ɴᴀᴍᴇ.");
        setMsgDefault("already-exists", "§cᴛʜɪs ʀᴇɢɪᴏɴ ɴᴀᴍᴇ ᴀʟʀᴇᴀᴅʏ ᴇxɪsᴛs!");
        setMsgDefault("select-positions-first", "§cᴘʟᴇᴀsᴇ sᴇʟᴇᴄᴛ ᴘᴏs1 ᴀɴᴅ ᴘᴏs2 ɪɴ ᴛʜᴇ sᴀᴍᴇ ᴡᴏʀʟᴅ ꜰɪʀsᴛ!");
        setMsgDefault("limit-reached", "§cʏᴏᴜ ʜᴀᴠᴇ ʀᴇᴀᴄʜᴇᴅ ʏᴏᴜʀ ʀᴀɴᴋ ʀᴇɢɪᴏɴ ʟɪᴍɪᴛ (§e{limit}§c)!");
        setMsgDefault("region-created", "§aʀᴇɢɪᴏɴ §e{region} §aᴄʀᴇᴀᴛᴇᴅ ᴀɴᴅ sᴀᴠᴇᴅ!");
        setMsgDefault("region-not-found", "§cʀᴇɢɪᴏɴ ɴᴏᴛ ꜰᴏᴜɴᴅ!");
        setMsgDefault("not-owner", "§cʏᴏᴜ ᴀʀᴇ ɴᴏᴛ ᴛʜᴇ ᴏᴡɴᴇʀ ᴏꜰ ᴛʜɪs ʀᴇɢɪᴏɴ!");
        setMsgDefault("region-deleted", "§cʀᴇɢɪᴏɴ §e{region} §cʜᴀs ʙᴇᴇɴ ᴅᴇʟᴇᴛᴇᴅ.");
        setMsgDefault("flags-saved", "§aᴀʟʟ ꜰʟᴀɢs sᴀᴠᴇᴅ ꜰᴏʀ ʀᴇɢɪᴏɴ §e{region}§a!");
        setMsgDefault("member-added", "§aᴀᴅᴅᴇᴅ §e{player} §aᴛᴏ ʀᴇɢɪᴏɴ §e{region}§a.");
        setMsgDefault("member-removed", "§cʀᴇᴍᴏᴠᴇᴅ §e{player} §cꜰʀᴏᴍ ʀᴇɢɪᴏɴ §e{region}§c.");
        setMsgDefault("not-in-region", "§eʏᴏᴜ ᴀʀᴇ ɴᴏᴛ ɪɴsɪᴅᴇ ᴀɴʏ ʀᴇɢɪᴏɴ ʀɪɢʜᴛ ɴᴏᴡ.");
        setMsgDefault("region-info", "§b§lʀᴇɢɪᴏɴ ɪɴꜰᴏ §8» §e{region}\n§7ᴏᴡɴᴇʀ: §f{owner}\n§7ᴍᴇᴍʙᴇʀs: §f{members}");
        setMsgDefault("deny-break", "§cʏᴏᴜ ᴄᴀɴɴᴏᴛ ʙʀᴇᴀᴋ ʙʟᴏᴄᴋs ɪɴ ᴛʜɪs ʀᴇɢɪᴏɴ!");
        setMsgDefault("deny-place", "§cʏᴏᴜ ᴄᴀɴɴᴏᴛ ᴘʟᴀᴄᴇ ʙʟᴏᴄᴋs ɪɴ ᴛʜɪs ʀᴇɢɪᴏɴ!");
        setMsgDefault("deny-interact", "§cʏᴏᴜ ᴄᴀɴɴᴏᴛ ɪɴᴛᴇʀᴀᴄᴛ ᴡɪᴛʜ ᴛʜɪs ɪɴ ᴛʜɪs ʀᴇɢɪᴏɴ!");

        // UI Menus (GamePE English Style)
        setMsgDefault("ui.main.title", "§l§bᴋʀɪᴋʀᴇɢɪᴏɴ §r§8» §7ʀᴇɢɪᴏɴ ᴍᴇɴᴜ");
        setMsgDefault("ui.main.content", "§7ʏᴏᴜʀ ʀᴇɢɪᴏɴs: §e{used}/{max_regions}");
        setMsgDefault("ui.main.btn-create", "§l§aᴄʀᴇᴀᴛᴇ ʀᴇɢɪᴏɴ");
        setMsgDefault("ui.main.btn-my-regions", "§l§eᴍʏ ʀᴇɢɪᴏɴs");
        setMsgDefault("ui.main.btn-info", "§l§bᴄᴜʀʀᴇɴᴛ ʀᴇɢɪᴏɴ ɪɴꜰᴏ");
        setMsgDefault("ui.main.btn-delete", "§l§cᴅᴇʟᴇᴛᴇ ʀᴇɢɪᴏɴ");
        setMsgDefault("ui.main.btn-guide", "§l§fɢᴜɪᴅᴇ");

        setMsgDefault("ui.create.title", "§l§aᴄʀᴇᴀᴛᴇ ʀᴇɢɪᴏɴ");
        setMsgDefault("ui.create.label", "§7sᴇʟᴇᴄᴛ ᴘᴏs1 ᴀɴᴅ ᴘᴏs2 ᴡɪᴛʜ ᴀ ᴡᴏᴏᴅᴇɴ ᴀxᴇ, ᴛʜᴇɴ ᴇɴᴛᴇʀ ᴀ ɴᴀᴍᴇ:");
        setMsgDefault("ui.create.input-label", "§fʀᴇɢɪᴏɴ ɴᴀᴍᴇ");
        setMsgDefault("ui.create.input-placeholder", "ᴇ.ɢ. sᴘᴀᴡɴ ᴏʀ ʜᴏᴍᴇ1");

        setMsgDefault("ui.my-regions.title", "§l§eᴍʏ ʀᴇɢɪᴏɴs");
        setMsgDefault("ui.my-regions.empty", "§cʏᴏᴜ ᴅᴏ ɴᴏᴛ ᴏᴡɴ ᴀɴʏ ʀᴇɢɪᴏɴs ʏᴇᴛ.");
        setMsgDefault("ui.my-regions.content", "§7ᴄʟɪᴄᴋ ᴀ ʀᴇɢɪᴏɴ ᴛᴏ ᴍᴀɴᴀɢᴇ ɪᴛ:");

        setMsgDefault("ui.manage.title", "§l§bʀᴇɢɪᴏɴ §8» §e{region}");
        setMsgDefault("ui.manage.content", "§7ᴍᴀɴᴀɢᴇ ꜰʟᴀɢs, ᴍᴇᴍʙᴇʀs, ᴏʀ ᴅᴇʟᴇᴛᴇ ᴛʜɪs ʀᴇɢɪᴏɴ:");
        setMsgDefault("ui.manage.btn-flags", "§l§6ᴇᴅɪᴛ ꜰʟᴀɢs");
        setMsgDefault("ui.manage.btn-add-member", "§l§aᴀᴅᴅ ᴍᴇᴍʙᴇʀ");
        setMsgDefault("ui.manage.btn-remove-member", "§l§cʀᴇᴍᴏᴠᴇ ᴍᴇᴍʙᴇʀ");
        setMsgDefault("ui.manage.btn-delete", "§l§cᴅᴇʟᴇᴛᴇ ʀᴇɢɪᴏɴ");

        setMsgDefault("ui.flags.title", "§l§6ꜰʟᴀɢs §8» §e{region}");

        setMsgDefault("ui.add-member.title", "§l§aᴀᴅᴅ ᴍᴇᴍʙᴇʀ §8» §e{region}");
        setMsgDefault("ui.add-member.input-label", "§fᴘʟᴀʏᴇʀ ɴᴀᴍᴇ");
        setMsgDefault("ui.add-member.input-placeholder", "ᴇɴᴛᴇʀ ᴇxᴀᴄᴛ ᴘʟᴀʏᴇʀ ɴᴀᴍᴇ");

        setMsgDefault("ui.remove-member.title", "§l§cʀᴇᴍᴏᴠᴇ ᴍᴇᴍʙᴇʀ §8» §e{region}");
        setMsgDefault("ui.remove-member.input-label", "§fᴘʟᴀʏᴇʀ ɴᴀᴍᴇ");
        setMsgDefault("ui.remove-member.input-placeholder", "ᴇɴᴛᴇʀ ᴍᴇᴍʙᴇʀ ɴᴀᴍᴇ");

        setMsgDefault("ui.delete.title", "§l§cᴅᴇʟᴇᴛᴇ ʀᴇɢɪᴏɴ");
        setMsgDefault("ui.delete.empty", "§cɴᴏ ʀᴇɢɪᴏɴs ᴀᴠᴀɪʟᴀʙʟᴇ ᴛᴏ ᴅᴇʟᴇᴛᴇ.");
        setMsgDefault("ui.delete.content", "§cᴄʟɪᴄᴋ ᴀ ʀᴇɢɪᴏɴ ᴛᴏ ᴘᴇʀᴍᴀɴᴇɴᴛʟʏ ᴅᴇʟᴇᴛᴇ ɪᴛ:");

        setMsgDefault("ui.guide.title", "§l§bᴋʀɪᴋʀᴇɢɪᴏɴ §8» §fɢᴜɪᴅᴇ");
        setMsgDefault("ui.guide.content",
                "§b1. §fʜᴏʟᴅ ᴀ §eᴡᴏᴏᴅᴇɴ ᴀxᴇ §fᴀɴᴅ ʟᴇꜰᴛ-ᴄʟɪᴄᴋ ꜰᴏʀ §aᴘᴏs1 §fᴀɴᴅ ʀɪɢʜᴛ-ᴄʟɪᴄᴋ ꜰᴏʀ §aᴘᴏs2§f.\n" +
                "§b2. §fʙʟᴀᴄᴋ ʙᴏʀᴅᴇʀ ʙʟᴏᴄᴋs ᴡɪʟʟ sʜᴏᴡ ʏᴏᴜʀ sᴇʟᴇᴄᴛɪᴏɴ (ᴛᴏᴜᴄʜ ᴛʜᴇᴍ ᴏʀ ᴄʀᴇᴀᴛᴇ ᴛʜᴇ ʀᴇɢɪᴏɴ ᴛᴏ ᴄʟᴇᴀʀ).\n" +
                "§b3. §fᴏᴘᴇɴ §e/rg §fᴀɴᴅ ᴄʟɪᴄᴋ §aᴄʀᴇᴀᴛᴇ ʀᴇɢɪᴏɴ §fᴛᴏ ᴘʀᴏᴛᴇᴄᴛ ʏᴏᴜʀ ᴀʀᴇᴀ.");

        setMsgDefault("ui.back", "§l§7ʙᴀᴄᴋ");
        messagesConfig.save();

        regionsConfig = new Config(new File(getDataFolder(), "regions.yml"), Config.YAML);
    }

    private void setConfigDefault(String key, Object value) {
        if (!pluginConfig.exists(key)) {
            pluginConfig.set(key, value);
        }
    }

    private void setMsgDefault(String key, String value) {
        if (!messagesConfig.exists(key)) {
            messagesConfig.set(key, value);
        }
    }

    private String msg(String key) {
        String prefix = pluginConfig.getString("prefix", "§l§bᴋʀɪᴋʀᴇɢɪᴏɴ §r§8» ");
        return prefix + messagesConfig.getString(key, key);
    }

    private String rawMsg(String key) {
        return messagesConfig.getString(key, key);
    }

    // ==================== COMMANDS ====================

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        // Console + Admin Commands: /rg reload & /rg setlimit
        if (args.length > 0) {
            String sub = args[0].toLowerCase();
            if (sub.equals("reload")) {
                if (!sender.isOp() && !sender.hasPermission("krikregion.admin")) {
                    sender.sendMessage(msg("no-permission"));
                    return true;
                }
                loadConfigs();
                sender.sendMessage(msg("reloaded"));
                return true;
            }
            if (sub.equals("setlimit")) {
                if (!sender.isOp() && !sender.hasPermission("krikregion.admin")) {
                    sender.sendMessage(msg("no-permission"));
                    return true;
                }
                if (args.length < 3) {
                    sender.sendMessage(msg("usage-setlimit"));
                    return true;
                }
                String rank = args[1].toLowerCase();
                try {
                    int maxRegions = Integer.parseInt(args[2]);
                    pluginConfig.set("ranks." + rank + ".max-regions", maxRegions);
                    pluginConfig.save();
                    sender.sendMessage(msg("limit-updated")
                            .replace("{rank}", rank)
                            .replace("{regions}", String.valueOf(maxRegions)));
                } catch (NumberFormatException e) {
                    sender.sendMessage(msg("invalid-number"));
                }
                return true;
            }
        }

        if (!(sender instanceof Player)) {
            sender.sendMessage(msg("only-player"));
            return true;
        }
        Player player = (Player) sender;

        if (args.length == 0) {
            openMainMenu(player);
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "pos1":
                setPos1(player, player.getPosition());
                break;
            case "pos2":
                setPos2(player, player.getPosition());
                break;
            case "create":
                if (args.length < 2) {
                    player.sendMessage(msg("usage-create"));
                    return true;
                }
                createRegion(player, args[1]);
                break;
            case "delete":
            case "del":
            case "remove":
                if (args.length < 2) {
                    openDeleteMenu(player);
                    return true;
                }
                deleteRegion(player, args[1]);
                break;
            case "clear":
                clearSelectionBlocks(player);
                pos1Map.remove(player.getName());
                pos2Map.remove(player.getName());
                player.sendMessage(msg("selection-cleared"));
                break;
            case "info":
                sendCurrentRegionInfo(player);
                break;
            case "limits":
            case "limit":
                int used = getOwnedCount(player);
                int maxR = getMaxRegionsForPlayer(player);
                player.sendMessage(msg("my-limits")
                        .replace("{used}", String.valueOf(used))
                        .replace("{max_regions}", (player.isOp() || player.hasPermission("krikregion.unlimited")) ? "∞" : String.valueOf(maxR)));
                break;
            default:
                openMainMenu(player);
                break;
        }
        return true;
    }

    // ==================== WAND + TOUCH TO REMOVE FAKE BLOCKS ====================

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        Block block = event.getBlock();

        if (block != null && isFakeBlock(player, block.getFloorX(), block.getFloorY(), block.getFloorZ())) {
            event.setCancelled(true);
            clearSelectionBlocks(player);
            return;
        }

        Item item = event.getItem();
        if (item != null && item.getId() == Item.WOODEN_AXE && block != null) {
            Position clickedPos = block.getLocation();
            if (event.getAction() == PlayerInteractEvent.Action.LEFT_CLICK_BLOCK) {
                event.setCancelled(true);
                setPos1(player, clickedPos);
                return;
            } else if (event.getAction() == PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK) {
                event.setCancelled(true);
                setPos2(player, clickedPos);
                return;
            }
        }

        if (block != null && event.getAction() == PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK) {
            String rg = getRegionAt(block.getLocation());
            if (rg != null && !canBypass(player, rg)) {
                boolean isChest = block.getId() == Block.CHEST || block.getId() == Block.TRAPPED_CHEST || block.getId() == Block.ENDER_CHEST;
                String flagToCheck = isChest ? "chest" : "interact";
                if (!regionsConfig.getBoolean("regions." + rg + ".flags." + flagToCheck, false)) {
                    event.setCancelled(true);
                    player.sendMessage(msg("deny-interact"));
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Block block = event.getBlock();

        if (isFakeBlock(player, block.getFloorX(), block.getFloorY(), block.getFloorZ())) {
            event.setCancelled(true);
            clearSelectionBlocks(player);
            return;
        }

        Item item = player.getInventory().getItemInHand();
        if (item != null && item.getId() == Item.WOODEN_AXE) {
            event.setCancelled(true);
            setPos1(player, block.getLocation());
            return;
        }

        String rg = getRegionAt(block.getLocation());
        if (rg != null && !canBypass(player, rg)) {
            if (!regionsConfig.getBoolean("regions." + rg + ".flags.block-break", false)) {
                event.setCancelled(true);
                player.sendMessage(msg("deny-break"));
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBlockPlace(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        Block block = event.getBlock();

        if (isFakeBlock(player, block.getFloorX(), block.getFloorY(), block.getFloorZ())) {
            event.setCancelled(true);
            clearSelectionBlocks(player);
            return;
        }

        String rg = getRegionAt(block.getLocation());
        if (rg != null && !canBypass(player, rg)) {
            if (!regionsConfig.getBoolean("regions." + rg + ".flags.block-place", false)) {
                event.setCancelled(true);
                player.sendMessage(msg("deny-place"));
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        String name = player.getName();
        if (!fakeBlockKeysMap.containsKey(name)) return;

        long lastSelect = lastSelectTimeMap.getOrDefault(name, 0L);
        if (System.currentTimeMillis() - lastSelect < 600L) return;

        int px = player.getFloorX();
        int py = player.getFloorY();
        int pz = player.getFloorZ();
        if (isFakeBlock(player, px, py, pz) || isFakeBlock(player, px, py + 1, pz) || isFakeBlock(player, px, py - 1, pz)) {
            clearSelectionBlocks(player);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        String name = event.getPlayer().getName();
        clearSelectionBlocks(event.getPlayer());
        pos1Map.remove(name);
        pos2Map.remove(name);
        lastSelectTimeMap.remove(name);
        selectedRegionMap.remove(name);
    }

    // ==================== GAMEPE BLACK BLOCK SELECTION ====================

    private void setPos1(Player player, Position pos) {
        Position cleanPos = new Position(pos.getFloorX(), pos.getFloorY(), pos.getFloorZ(), pos.getLevel());
        pos1Map.put(player.getName(), cleanPos);
        lastSelectTimeMap.put(player.getName(), System.currentTimeMillis());
        player.sendMessage(msg("pos1-set")
                .replace("{x}", String.valueOf(cleanPos.getFloorX()))
                .replace("{y}", String.valueOf(cleanPos.getFloorY()))
                .replace("{z}", String.valueOf(cleanPos.getFloorZ())));
        updateSelectionVisuals(player);
    }

    private void setPos2(Player player, Position pos) {
        Position cleanPos = new Position(pos.getFloorX(), pos.getFloorY(), pos.getFloorZ(), pos.getLevel());
        pos2Map.put(player.getName(), cleanPos);
        lastSelectTimeMap.put(player.getName(), System.currentTimeMillis());
        player.sendMessage(msg("pos2-set")
                .replace("{x}", String.valueOf(cleanPos.getFloorX()))
                .replace("{y}", String.valueOf(cleanPos.getFloorY()))
                .replace("{z}", String.valueOf(cleanPos.getFloorZ())));
        updateSelectionVisuals(player);
    }

    private void updateSelectionVisuals(Player player) {
        clearSelectionBlocks(player);
        String name = player.getName();
        Position p1 = pos1Map.get(name);
        Position p2 = pos2Map.get(name);
        Level level = player.getLevel();

        List<Vector3> sentPositions = new ArrayList<>();
        List<Block> fakeBlocks = new ArrayList<>();
        Set<String> addedKeys = new HashSet<>();

        int blockId = pluginConfig.getInt("border-block-id", 236);
        int blockMeta = pluginConfig.getInt("border-block-meta", 15);
        int maxBlocks = pluginConfig.getInt("max-border-blocks", 2000);

        if (p1 != null && p1.getLevel().getName().equals(level.getName())) {
            addBlackBlock(p1.getFloorX(), p1.getFloorY(), p1.getFloorZ(), blockId, blockMeta, addedKeys, sentPositions, fakeBlocks);
        }
        if (p2 != null && p2.getLevel().getName().equals(level.getName())) {
            addBlackBlock(p2.getFloorX(), p2.getFloorY(), p2.getFloorZ(), blockId, blockMeta, addedKeys, sentPositions, fakeBlocks);
        }

        if (p1 != null && p2 != null && p1.getLevel().getName().equals(p2.getLevel().getName())) {
            int minX = Math.min(p1.getFloorX(), p2.getFloorX());
            int maxX = Math.max(p1.getFloorX(), p2.getFloorX());
            int minY = Math.min(p1.getFloorY(), p2.getFloorY());
            int maxY = Math.max(p1.getFloorY(), p2.getFloorY());
            int minZ = Math.min(p1.getFloorZ(), p2.getFloorZ());
            int maxZ = Math.max(p1.getFloorZ(), p2.getFloorZ());

            int totalEdgeBlocks = 4 * (maxX - minX + 1) + 4 * (maxY - minY + 1) + 4 * (maxZ - minZ + 1);
            if (totalEdgeBlocks <= maxBlocks) {
                for (int x = minX; x <= maxX; x++) {
                    addBlackBlock(x, minY, minZ, blockId, blockMeta, addedKeys, sentPositions, fakeBlocks);
                    addBlackBlock(x, minY, maxZ, blockId, blockMeta, addedKeys, sentPositions, fakeBlocks);
                    addBlackBlock(x, maxY, minZ, blockId, blockMeta, addedKeys, sentPositions, fakeBlocks);
                    addBlackBlock(x, maxY, maxZ, blockId, blockMeta, addedKeys, sentPositions, fakeBlocks);
                }
                for (int y = minY; y <= maxY; y++) {
                    addBlackBlock(minX, y, minZ, blockId, blockMeta, addedKeys, sentPositions, fakeBlocks);
                    addBlackBlock(minX, y, maxZ, blockId, blockMeta, addedKeys, sentPositions, fakeBlocks);
                    addBlackBlock(maxX, y, minZ, blockId, blockMeta, addedKeys, sentPositions, fakeBlocks);
                    addBlackBlock(maxX, y, maxZ, blockId, blockMeta, addedKeys, sentPositions, fakeBlocks);
                }
                for (int z = minZ; z <= maxZ; z++) {
                    addBlackBlock(minX, minY, z, blockId, blockMeta, addedKeys, sentPositions, fakeBlocks);
                    addBlackBlock(minX, maxY, z, blockId, blockMeta, addedKeys, sentPositions, fakeBlocks);
                    addBlackBlock(maxX, minY, z, blockId, blockMeta, addedKeys, sentPositions, fakeBlocks);
                    addBlackBlock(maxX, maxY, z, blockId, blockMeta, addedKeys, sentPositions, fakeBlocks);
                }
            }
        }

        if (!fakeBlocks.isEmpty()) {
            level.sendBlocks(new Player[]{player}, fakeBlocks.toArray(new Block[0]), UpdateBlockPacket.FLAG_ALL_PRIORITY);
            fakeBlocksMap.put(name, sentPositions);
            fakeBlockKeysMap.put(name, addedKeys);
        }
    }

    private void addBlackBlock(int x, int y, int z, int id, int meta, Set<String> addedKeys, List<Vector3> sentPositions, List<Block> fakeBlocks) {
        String key = x + ":" + y + ":" + z;
        if (addedKeys.add(key)) {
            Block block = Block.get(id, meta);
            block.setComponents(x, y, z);
            fakeBlocks.add(block);
            sentPositions.add(new Vector3(x, y, z));
        }
    }

    private boolean isFakeBlock(Player player, int x, int y, int z) {
        Set<String> keys = fakeBlockKeysMap.get(player.getName());
        return keys != null && keys.contains(x + ":" + y + ":" + z);
    }

    private void clearSelectionBlocks(Player player) {
        String name = player.getName();
        fakeBlockKeysMap.remove(name);
        List<Vector3> old = fakeBlocksMap.remove(name);
        if (old != null && !old.isEmpty() && player.isOnline()) {
            Level level = player.getLevel();
            Block[] realBlocks = new Block[old.size()];
            for (int i = 0; i < old.size(); i++) {
                realBlocks[i] = level.getBlock(old.get(i));
            }
            level.sendBlocks(new Player[]{player}, realBlocks, UpdateBlockPacket.FLAG_ALL_PRIORITY);
        }
    }

    // ==================== UI MENUS ====================

    private void openMainMenu(Player player) {
        int used = getOwnedCount(player);
        boolean unlimited = player.isOp() || player.hasPermission("krikregion.unlimited");
        String maxR = unlimited ? "∞" : String.valueOf(getMaxRegionsForPlayer(player));

        String content = rawMsg("ui.main.content")
                .replace("{used}", String.valueOf(used))
                .replace("{max_regions}", maxR);

        FormWindowSimple form = new FormWindowSimple(rawMsg("ui.main.title"), content);
        form.addButton(new ElementButton(rawMsg("ui.main.btn-create"), new ElementButtonImageData("path", "textures/ui/color_plus.png")));
        form.addButton(new ElementButton(rawMsg("ui.main.btn-my-regions"), new ElementButtonImageData("path", "textures/items/book_writable.png")));
        form.addButton(new ElementButton(rawMsg("ui.main.btn-info"), new ElementButtonImageData("path", "textures/items/compass_item.png")));
        form.addButton(new ElementButton(rawMsg("ui.main.btn-delete"), new ElementButtonImageData("path", "textures/blocks/barrier.png")));
        form.addButton(new ElementButton(rawMsg("ui.main.btn-guide"), new ElementButtonImageData("path", "textures/items/paper.png")));
        player.showFormWindow(form, FORM_MAIN);
    }

    private void openCreateMenu(Player player) {
        FormWindowCustom form = new FormWindowCustom(rawMsg("ui.create.title"));
        form.addElement(new ElementLabel(rawMsg("ui.create.label")));
        form.addElement(new ElementInput(rawMsg("ui.create.input-label"), rawMsg("ui.create.input-placeholder")));
        player.showFormWindow(form, FORM_CREATE);
    }

    private void openMyRegionsMenu(Player player) {
        List<String> owned = getPlayerRegions(player);
        String content = owned.isEmpty() ? rawMsg("ui.my-regions.empty") : rawMsg("ui.my-regions.content");
        FormWindowSimple form = new FormWindowSimple(rawMsg("ui.my-regions.title"), content);
        for (String rg : owned) {
            form.addButton(new ElementButton("§l§e" + rg, new ElementButtonImageData("path", "textures/blocks/grass_side_carried.png")));
        }
        form.addButton(new ElementButton(rawMsg("ui.back"), new ElementButtonImageData("path", "textures/ui/arrow_left.png")));
        player.showFormWindow(form, FORM_MY_REGIONS);
    }

    private void openRegionManageMenu(Player player, String rg) {
        selectedRegionMap.put(player.getName(), rg);
        FormWindowSimple form = new FormWindowSimple(
                rawMsg("ui.manage.title").replace("{region}", rg),
                rawMsg("ui.manage.content").replace("{region}", rg)
        );
        form.addButton(new ElementButton(rawMsg("ui.manage.btn-flags"), new ElementButtonImageData("path", "textures/items/banner_pattern.png")));
        form.addButton(new ElementButton(rawMsg("ui.manage.btn-add-member"), new ElementButtonImageData("path", "textures/ui/Friend1.png")));
        form.addButton(new ElementButton(rawMsg("ui.manage.btn-remove-member"), new ElementButtonImageData("path", "textures/ui/cancel.png")));
        form.addButton(new ElementButton(rawMsg("ui.manage.btn-delete"), new ElementButtonImageData("path", "textures/blocks/barrier.png")));
        form.addButton(new ElementButton(rawMsg("ui.back"), new ElementButtonImageData("path", "textures/ui/arrow_left.png")));
        player.showFormWindow(form, FORM_REGION_MANAGE);
    }

    private void openFlagsMenu(Player player, String rg) {
        selectedRegionMap.put(player.getName(), rg);
        FormWindowCustom form = new FormWindowCustom(rawMsg("ui.flags.title").replace("{region}", rg));
        for (String flag : ALL_FLAGS) {
            boolean current = regionsConfig.getBoolean("regions." + rg + ".flags." + flag, getDefaultFlag(flag));
            form.addElement(new ElementToggle("§f" + flag, current));
        }
        player.showFormWindow(form, FORM_FLAGS);
    }

    private void openDeleteMenu(Player player) {
        List<String> owned = getPlayerRegions(player);
        String content = owned.isEmpty() ? rawMsg("ui.delete.empty") : rawMsg("ui.delete.content");
        FormWindowSimple form = new FormWindowSimple(rawMsg("ui.delete.title"), content);
        for (String rg : owned) {
            form.addButton(new ElementButton("§l§c" + rg, new ElementButtonImageData("path", "textures/blocks/barrier.png")));
        }
        form.addButton(new ElementButton(rawMsg("ui.back"), new ElementButtonImageData("path", "textures/ui/arrow_left.png")));
        player.showFormWindow(form, FORM_DELETE_LIST);
    }

    // ==================== FORM RESPONSES ====================

    @EventHandler
    public void onFormResponse(PlayerFormRespondedEvent event) {
        if (event.wasClosed() || event.getResponse() == null) return;
        Player player = event.getPlayer();
        int id = event.getFormID();

        if (id == FORM_MAIN && event.getResponse() instanceof FormResponseSimple) {
            int btn = ((FormResponseSimple) event.getResponse()).getClickedButtonId();
            if (btn == 0) openCreateMenu(player);
            else if (btn == 1) openMyRegionsMenu(player);
            else if (btn == 2) sendCurrentRegionInfo(player);
            else if (btn == 3) openDeleteMenu(player);
            else if (btn == 4) {
                FormWindowSimple guide = new FormWindowSimple(rawMsg("ui.guide.title"), rawMsg("ui.guide.content"));
                guide.addButton(new ElementButton(rawMsg("ui.back"), new ElementButtonImageData("path", "textures/ui/arrow_left.png")));
                player.showFormWindow(guide, FORM_GUIDE);
            }
        } else if (id == FORM_GUIDE) {
            openMainMenu(player);
        } else if (id == FORM_CREATE && event.getResponse() instanceof FormResponseCustom) {
            String name = ((FormResponseCustom) event.getResponse()).getInputResponse(1);
            createRegion(player, name);
        } else if (id == FORM_MY_REGIONS && event.getResponse() instanceof FormResponseSimple) {
            int btn = ((FormResponseSimple) event.getResponse()).getClickedButtonId();
            List<String> owned = getPlayerRegions(player);
            if (btn >= owned.size()) {
                openMainMenu(player);
            } else {
                openRegionManageMenu(player, owned.get(btn));
            }
        } else if (id == FORM_REGION_MANAGE && event.getResponse() instanceof FormResponseSimple) {
            String rg = selectedRegionMap.get(player.getName());
            if (rg == null) return;
            int btn = ((FormResponseSimple) event.getResponse()).getClickedButtonId();
            if (btn == 0) openFlagsMenu(player, rg);
            else if (btn == 1) {
                FormWindowCustom f = new FormWindowCustom(rawMsg("ui.add-member.title").replace("{region}", rg));
                f.addElement(new ElementInput(rawMsg("ui.add-member.input-label"), rawMsg("ui.add-member.input-placeholder")));
                player.showFormWindow(f, FORM_ADD_MEMBER);
            } else if (btn == 2) {
                FormWindowCustom f = new FormWindowCustom(rawMsg("ui.remove-member.title").replace("{region}", rg));
                f.addElement(new ElementInput(rawMsg("ui.remove-member.input-label"), rawMsg("ui.remove-member.input-placeholder")));
                player.showFormWindow(f, FORM_REMOVE_MEMBER);
            } else if (btn == 3) {
                deleteRegion(player, rg);
            } else {
                openMyRegionsMenu(player);
            }
        } else if (id == FORM_FLAGS && event.getResponse() instanceof FormResponseCustom) {
            String rg = selectedRegionMap.get(player.getName());
            if (rg == null) return;
            FormResponseCustom res = (FormResponseCustom) event.getResponse();
            for (int i = 0; i < ALL_FLAGS.length; i++) {
                regionsConfig.set("regions." + rg + ".flags." + ALL_FLAGS[i], res.getToggleResponse(i));
            }
            regionsConfig.save();
            player.sendMessage(msg("flags-saved").replace("{region}", rg));
        } else if (id == FORM_ADD_MEMBER && event.getResponse() instanceof FormResponseCustom) {
            String rg = selectedRegionMap.get(player.getName());
            String target = ((FormResponseCustom) event.getResponse()).getInputResponse(0);
            if (rg != null && target != null && !target.trim().isEmpty()) {
                List<String> members = regionsConfig.getStringList("regions." + rg + ".members");
                if (!members.contains(target.trim())) {
                    members.add(target.trim());
                    regionsConfig.set("regions." + rg + ".members", members);
                    regionsConfig.save();
                }
                player.sendMessage(msg("member-added").replace("{player}", target.trim()).replace("{region}", rg));
            }
        } else if (id == FORM_REMOVE_MEMBER && event.getResponse() instanceof FormResponseCustom) {
            String rg = selectedRegionMap.get(player.getName());
            String target = ((FormResponseCustom) event.getResponse()).getInputResponse(0);
            if (rg != null && target != null && !target.trim().isEmpty()) {
                List<String> members = regionsConfig.getStringList("regions." + rg + ".members");
                members.remove(target.trim());
                regionsConfig.set("regions." + rg + ".members", members);
                regionsConfig.save();
                player.sendMessage(msg("member-removed").replace("{player}", target.trim()).replace("{region}", rg));
            }
        } else if (id == FORM_DELETE_LIST && event.getResponse() instanceof FormResponseSimple) {
            int btn = ((FormResponseSimple) event.getResponse()).getClickedButtonId();
            List<String> owned = getPlayerRegions(player);
            if (btn >= owned.size()) {
                openMainMenu(player);
            } else {
                deleteRegion(player, owned.get(btn));
            }
        }
    }

    // ==================== REGION LOGIC & RANK LIMITS ====================

    private void createRegion(Player player, String rawName) {
        if (rawName == null || rawName.trim().isEmpty()) {
            player.sendMessage(msg("empty-name"));
            return;
        }
        String rg = rawName.trim().toLowerCase().replaceAll("[^a-z0-9_]", "");
        if (rg.isEmpty()) {
            player.sendMessage(msg("invalid-name"));
            return;
        }
        if (regionsConfig.exists("regions." + rg)) {
            player.sendMessage(msg("already-exists"));
            return;
        }

        Position p1 = pos1Map.get(player.getName());
        Position p2 = pos2Map.get(player.getName());
        if (p1 == null || p2 == null || !p1.getLevel().getName().equals(p2.getLevel().getName())) {
            player.sendMessage(msg("select-positions-first"));
            return;
        }

        boolean unlimited = player.isOp() || player.hasPermission("krikregion.unlimited");
        if (!unlimited) {
            int maxRegions = getMaxRegionsForPlayer(player);
            if (getOwnedCount(player) >= maxRegions) {
                player.sendMessage(msg("limit-reached").replace("{limit}", String.valueOf(maxRegions)));
                return;
            }
        }

        int minX = Math.min(p1.getFloorX(), p2.getFloorX());
        int maxX = Math.max(p1.getFloorX(), p2.getFloorX());
        int minY = Math.min(p1.getFloorY(), p2.getFloorY());
        int maxY = Math.max(p1.getFloorY(), p2.getFloorY());
        int minZ = Math.min(p1.getFloorZ(), p2.getFloorZ());
        int maxZ = Math.max(p1.getFloorZ(), p2.getFloorZ());

        String path = "regions." + rg;
        regionsConfig.set(path + ".owner", player.getName());
        regionsConfig.set(path + ".world", p1.getLevel().getName());
        regionsConfig.set(path + ".minX", minX);
        regionsConfig.set(path + ".maxX", maxX);
        regionsConfig.set(path + ".minY", minY);
        regionsConfig.set(path + ".maxY", maxY);
        regionsConfig.set(path + ".minZ", minZ);
        regionsConfig.set(path + ".maxZ", maxZ);
        regionsConfig.set(path + ".members", new ArrayList<String>());

        for (String flag : ALL_FLAGS) {
            regionsConfig.set(path + ".flags." + flag, getDefaultFlag(flag));
        }
        regionsConfig.save();

        clearSelectionBlocks(player);
        pos1Map.remove(player.getName());
        pos2Map.remove(player.getName());
        lastSelectTimeMap.remove(player.getName());

        player.sendMessage(msg("region-created").replace("{region}", rg));
    }

    private void deleteRegion(Player player, String rg) {
        if (!regionsConfig.exists("regions." + rg)) {
            player.sendMessage(msg("region-not-found"));
            return;
        }
        String owner = regionsConfig.getString("regions." + rg + ".owner", "");
        if (!player.isOp() && !owner.equalsIgnoreCase(player.getName())) {
            player.sendMessage(msg("not-owner"));
            return;
        }
        Map<String, Object> all = regionsConfig.getSection("regions").getAllMap();
        all.remove(rg);
        regionsConfig.set("regions", all);
        regionsConfig.save();
        player.sendMessage(msg("region-deleted").replace("{region}", rg));
    }

    private void sendCurrentRegionInfo(Player player) {
        String rg = getRegionAt(player.getPosition());
        if (rg == null) {
            player.sendMessage(msg("not-in-region"));
            return;
        }
        String owner = regionsConfig.getString("regions." + rg + ".owner", "Unknown");
        List<String> members = regionsConfig.getStringList("regions." + rg + ".members");
        String membersText = members.isEmpty() ? "None" : String.join(", ", members);
        player.sendMessage(msg("region-info")
                .replace("{region}", rg)
                .replace("{owner}", owner)
                .replace("{members}", membersText));
    }

    private List<String> getPlayerRegions(Player player) {
        List<String> list = new ArrayList<>();
        if (!regionsConfig.exists("regions")) return list;
        for (String rg : regionsConfig.getSection("regions").getKeys(false)) {
            String owner = regionsConfig.getString("regions." + rg + ".owner", "");
            if (player.isOp() || owner.equalsIgnoreCase(player.getName())) {
                list.add(rg);
            }
        }
        return list;
    }

    private int getOwnedCount(Player player) {
        int count = 0;
        if (!regionsConfig.exists("regions")) return 0;
        for (String rg : regionsConfig.getSection("regions").getKeys(false)) {
            String owner = regionsConfig.getString("regions." + rg + ".owner", "");
            if (owner.equalsIgnoreCase(player.getName())) {
                count++;
            }
        }
        return count;
    }

    private int getMaxRegionsForPlayer(Player player) {
        int highest = pluginConfig.getInt("ranks.default.max-regions", 2);
        if (pluginConfig.exists("ranks")) {
            for (String rank : pluginConfig.getSection("ranks").getKeys(false)) {
                if (player.hasPermission("krikregion.rank." + rank) || player.hasPermission("krikregion.limit." + rank)) {
                    int val = pluginConfig.getInt("ranks." + rank + ".max-regions", 2);
                    if (val > highest) highest = val;
                }
            }
        }
        return highest;
    }

    private boolean getDefaultFlag(String flag) {
        boolean fallback = flag.equals("fall-damage") || flag.equals("item-drop") || flag.equals("item-pickup");
        return pluginConfig.getBoolean("default-flags." + flag, fallback);
    }

    private String getRegionAt(Position pos) {
        if (!regionsConfig.exists("regions")) return null;
        String world = pos.getLevel().getName();
        int x = pos.getFloorX();
        int y = pos.getFloorY();
        int z = pos.getFloorZ();

        for (String rg : regionsConfig.getSection("regions").getKeys(false)) {
            String p = "regions." + rg;
            if (!world.equals(regionsConfig.getString(p + ".world"))) continue;
            if (x >= regionsConfig.getInt(p + ".minX") && x <= regionsConfig.getInt(p + ".maxX") &&
                y >= regionsConfig.getInt(p + ".minY") && y <= regionsConfig.getInt(p + ".maxY") &&
                z >= regionsConfig.getInt(p + ".minZ") && z <= regionsConfig.getInt(p + ".maxZ")) {
                return rg;
            }
        }
        return null;
    }

    private boolean canBypass(Player player, String rg) {
        if (player.isOp()) return true;
        String owner = regionsConfig.getString("regions." + rg + ".owner", "");
        if (owner.equalsIgnoreCase(player.getName())) return true;
        for (String m : regionsConfig.getStringList("regions." + rg + ".members")) {
            if (m.equalsIgnoreCase(player.getName())) return true;
        }
        return false;
    }

    // ==================== EXTRA PROTECTION EVENTS ====================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player)) return;
        Player victim = (Player) event.getEntity();
        String rg = getRegionAt(victim.getPosition());
        if (rg == null) return;

        if (event instanceof EntityDamageByEntityEvent) {
            if (((EntityDamageByEntityEvent) event).getDamager() instanceof Player) {
                if (!regionsConfig.getBoolean("regions." + rg + ".flags.pvp", false)) {
                    event.setCancelled(true);
                }
            }
        } else if (event.getCause() == EntityDamageEvent.DamageCause.FALL) {
            if (!regionsConfig.getBoolean("regions." + rg + ".flags.fall-damage", true)) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) {
        event.getBlockList().removeIf(b -> {
            String rg = getRegionAt(b.getLocation());
            return rg != null && !regionsConfig.getBoolean("regions." + rg + ".flags.explosion", false);
        });
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        String rg = getRegionAt(event.getPlayer().getPosition());
        if (rg != null && !canBypass(event.getPlayer(), rg) && !regionsConfig.getBoolean("regions." + rg + ".flags.item-drop", true)) {
            event.setCancelled(true);
        }
    }
}
