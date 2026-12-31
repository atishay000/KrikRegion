package com.krik.region;

import cn.nukkit.Player;
import cn.nukkit.block.Block;
import cn.nukkit.block.BlockID;
import cn.nukkit.command.Command;
import cn.nukkit.command.CommandSender;
import cn.nukkit.entity.passive.EntityAnimal;
import cn.nukkit.event.EventHandler;
import cn.nukkit.event.EventPriority;
import cn.nukkit.event.Listener;
import cn.nukkit.event.block.BlockBreakEvent;
import cn.nukkit.event.block.BlockBurnEvent;
import cn.nukkit.event.block.BlockIgniteEvent;
import cn.nukkit.event.block.BlockPlaceEvent;
import cn.nukkit.event.entity.CreatureSpawnEvent;
import cn.nukkit.event.entity.EntityDamageByEntityEvent;
import cn.nukkit.event.entity.EntityDamageEvent;
import cn.nukkit.event.entity.EntityExplodeEvent;
import cn.nukkit.event.inventory.InventoryPickupItemEvent;
import cn.nukkit.event.player.PlayerDropItemEvent;
import cn.nukkit.event.player.PlayerFormRespondedEvent;
import cn.nukkit.event.player.PlayerInteractEvent;
import cn.nukkit.event.player.PlayerQuitEvent;
import cn.nukkit.form.element.ElementButton;
import cn.nukkit.form.element.ElementButtonImageData;
import cn.nukkit.form.element.ElementDropdown;
import cn.nukkit.form.element.ElementInput;
import cn.nukkit.form.element.ElementLabel;
import cn.nukkit.form.element.ElementToggle;
import cn.nukkit.form.response.FormResponseCustom;
import cn.nukkit.form.response.FormResponseSimple;
import cn.nukkit.form.window.FormWindowCustom;
import cn.nukkit.form.window.FormWindowSimple;
import cn.nukkit.inventory.InventoryHolder;
import cn.nukkit.item.ItemID;
import cn.nukkit.level.GlobalBlockPalette;
import cn.nukkit.level.Position;
import cn.nukkit.math.Vector3;
import cn.nukkit.network.protocol.UpdateBlockPacket;
import cn.nukkit.permission.PermissionAttachmentInfo;
import cn.nukkit.plugin.PluginBase;
import cn.nukkit.utils.Config;
import cn.nukkit.utils.TextFormat;

import java.io.File;
import java.util.*;

public class Main extends PluginBase implements Listener {

    private Config messages;
    private Config regionsConfig;

    private final Map<String, Position> pos1Map = new HashMap<>();
    private final Map<String, Position> pos2Map = new HashMap<>();
    private final Map<String, List<Vector3>> activeWireframes = new HashMap<>();
    private final Map<String, String> selectedRegion = new HashMap<>();
    private final Map<String, List<String>> listCache = new HashMap<>();

    private static final String[] FLAGS = {
        "pvp", "block-break", "block-place", "chest", "interact", "explosion",
        "item-drop", "item-pickup", "mob-spawn", "damage-animals", "fall-damage", "fire"
    };

    private static final String[] FLAG_NAMES = {
        "1. PvP (Player Combat)",
        "2. Block Break (Outsiders)",
        "3. Block Place (Outsiders)",
        "4. Chest Access (Outsiders)",
        "5. Interact (Doors & Buttons)",
        "6. Explosion (TNT & Creeper)",
        "7. Item Drop",
        "8. Item Pickup",
        "9. Mob Spawn",
        "10. Damage Animals",
        "11. Fall Damage",
        "12. Fire Spread & Ignite"
    };

    private static final int F_MAIN = 88100;
    private static final int F_CREATE = 88101;
    private static final int F_MANAGE_LIST = 88102;
    private static final int F_MANAGE_RG = 88103;
    private static final int F_ADD_RES = 88104;
    private static final int F_REM_RES = 88105;
    private static final int F_ADD_GST = 88106;
    private static final int F_REM_GST = 88107;
    private static final int F_FLAGS = 88108;
    private static final int F_TRANSFER = 88109;
    private static final int F_DELETE = 88110;
    private static final int F_MY_RG = 88111;
    private static final int F_GUIDE = 88112;

    @Override
    public void onEnable() {
        getDataFolder().mkdirs();
        saveDefaultConfig();
        if (!new File(getDataFolder(), "messages.yml").exists()) {
            saveResource("messages.yml", false);
        }
        loadConfigs();
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info(TextFormat.GREEN + "KrikRegion v2.3 enabled for Nukkit-MOT!");
    }

    @Override
    public void onDisable() {
        if (regionsConfig != null) {
            regionsConfig.save();
        }
    }

    private void loadConfigs() {
        reloadConfig();
        messages = new Config(new File(getDataFolder(), "messages.yml"), Config.YAML);
        regionsConfig = new Config(new File(getDataFolder(), "regions.yml"), Config.YAML);

        Map<String, Object> defaults = new LinkedHashMap<>();
        defaults.put("prefix", "§8[§6KrikRegion§8] §r");
        defaults.put("menu-title", "§l§6KrikRegion Menu");
        defaults.put("menu-content", "§7Select an option to create or manage your regions:");
        defaults.put("btn-region-management", "§eRegion Management\n§7Manage your owned regions");
        defaults.put("btn-create-region", "§aCreate Region\n§7Create a region from Pos1 & Pos2");
        defaults.put("btn-my-regions", "§bMy Regions\n§7View all your regions");
        defaults.put("btn-current-info", "§dCurrent Info\n§7Check region details at your location");
        defaults.put("btn-guide", "§fRegion Guide\n§7Commands and help");
        defaults.put("manage-select-title", "§l§eRegion Management");
        defaults.put("manage-select-content", "§7Select a region to manage:");
        defaults.put("manage-region-title", "§l§6Manage: §e%region%");
        defaults.put("btn-add-resident", "§aAdd Resident\n§7Allow building, breaking & opening");
        defaults.put("btn-remove-resident", "§cRemove Resident\n§7Remove a resident from this region");
        defaults.put("btn-add-guest", "§bAdd Guest\n§7Allow opening chests & doors only");
        defaults.put("btn-remove-guest", "§6Remove Guest\n§7Remove a guest from this region");
        defaults.put("btn-flags", "§dRegion Flags (12)\n§7Configure PvP, Chest, Mob & Fire");
        defaults.put("btn-transfer", "§eTransfer Region\n§7Transfer ownership to another player");
        defaults.put("btn-delete-region", "§4Delete Region\n§7Permanently delete this region");
        defaults.put("btn-back", "§7« Back");
        defaults.put("pos1-set", "§aPosition 1 set to: §f%x%, %y%, %z%");
        defaults.put("pos2-set", "§aPosition 2 set to: §f%x%, %y%, %z%");
        defaults.put("selection-incomplete", "§cSelect Pos1 & Pos2 first using Wooden Axe or /rg pos1 & /rg pos2!");
        defaults.put("selection-cleared", "§eYour selection and 3D lines have been cleared.");
        defaults.put("region-created", "§aRegion §e%region% §ahas been successfully created!");
        defaults.put("region-deleted", "§cRegion §e%region% §chas been deleted.");
        defaults.put("region-exists", "§cA region with this name already exists!");
        defaults.put("region-overlap", "§cThis selection overlaps with existing region §e%region%§c!");
        defaults.put("region-not-found", "§cRegion §e%region% §cwas not found!");
        defaults.put("not-owner", "§cYou are not the owner of this region!");
        defaults.put("limit-reached", "§cYou reached your maximum region limit (§e%limit%§c)!");
        defaults.put("no-regions", "§eYou do not own any regions yet.");
        defaults.put("not-in-region", "§eYou are not standing inside any region.");
        defaults.put("resident-added", "§a%player% §eadded as §aResident §eto region §6%region%§e!");
        defaults.put("resident-removed", "§c%player% §eremoved from Residents of §6%region%§e.");
        defaults.put("guest-added", "§a%player% §eadded as §bGuest §eto region §6%region%§e!");
        defaults.put("guest-removed", "§c%player% §eremoved from Guests of §6%region%§e.");
        defaults.put("region-transferred", "§aRegion §6%region% §atransferred to §e%player%§a!");
        defaults.put("cannot-target-self", "§cYou cannot add or transfer to yourself!");
        defaults.put("protected-break", "§cProtected by §e%region% §c(Owner: %owner%)! Cannot break blocks.");
        defaults.put("protected-place", "§cProtected by §e%region% §c(Owner: %owner%)! Cannot place blocks.");
        defaults.put("protected-chest", "§cContainers are locked in region §e%region%§c!");
        defaults.put("protected-interact", "§cInteract is disabled in region §e%region%§c!");
        defaults.put("protected-pvp", "§cPvP is disabled in this region!");
        defaults.put("protected-drop", "§cDropping items is disabled here!");
        defaults.put("protected-animals", "§cHarming animals is disabled here!");
        defaults.put("flags-updated", "§aAll 12 region flags have been saved!");
        defaults.put("reloaded", "§aConfig and messages reloaded!");
        defaults.put("limit-updated", "§aLimit for §e%target% §aset to §e%limit%§a!");
        defaults.put("no-permission", "§cYou do not have permission!");

        boolean save = false;
        for (Map.Entry<String, Object> entry : defaults.entrySet()) {
            if (!messages.exists(entry.getKey())) {
                messages.set(entry.getKey(), entry.getValue());
                save = true;
            }
        }
        if (save) {
            messages.save();
        }
    }

    private String msg(String key) {
        return TextFormat.colorize('&', messages.getString(key, key));
    }

    private String pMsg(String key) {
        return msg("prefix") + msg(key);
    }

    private boolean getFlag(String rg, String flag) {
        boolean def = getConfig().getBoolean("default-flags." + flag, false);
        return regionsConfig.getBoolean(rg + ".flags." + flag, def);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!cmd.getName().equalsIgnoreCase("rg")) {
            return false;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("krikregion.admin")) {
                sender.sendMessage(pMsg("no-permission"));
                return true;
            }
            loadConfigs();
            sender.sendMessage(pMsg("reloaded"));
            return true;
        }
        if (args.length >= 3 && args[0].equalsIgnoreCase("setlimit")) {
            if (!sender.hasPermission("krikregion.admin")) {
                sender.sendMessage(pMsg("no-permission"));
                return true;
            }
            try {
                int lim = Integer.parseInt(args[2]);
                getConfig().set("limits." + args[1].toLowerCase(), lim);
                saveConfig();
                sender.sendMessage(pMsg("limit-updated")
                    .replace("%target%", args[1])
                    .replace("%limit%", String.valueOf(lim)));
            } catch (NumberFormatException e) {
                sender.sendMessage(msg("prefix") + "§cUsage: /rg setlimit <rank/player> <number>");
            }
            return true;
        }
        if (!(sender instanceof Player)) {
            sender.sendMessage("This command can only be used in-game.");
            return true;
        }

        Player p = (Player) sender;
        if (!p.hasPermission("krikregion.use")) {
            p.sendMessage(pMsg("no-permission"));
            return true;
        }
        if (args.length == 0) {
            openMainMenu(p);
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "pos1":
                setPos(p, p.getPosition().floor(), true);
                break;
            case "pos2":
                setPos(p, p.getPosition().floor(), false);
                break;
            case "clear":
                clearSelection(p);
                p.sendMessage(pMsg("selection-cleared"));
                break;
            case "create":
                if (args.length < 2) p.sendMessage(msg("prefix") + "§cUsage: /rg create <name>");
                else createRegion(p, args[1]);
                break;
            case "delete":
            case "remove":
                if (args.length < 2) p.sendMessage(msg("prefix") + "§cUsage: /rg delete <name>");
                else deleteRegion(p, args[1]);
                break;
            case "info":
                sendCurrentInfo(p);
                break;
            case "list":
                openMyRegionsMenu(p);
                break;
            case "addresident":
                if (args.length < 3) p.sendMessage(msg("prefix") + "§cUsage: /rg addresident <rg> <player>");
                else addMember(p, args[1], args[2], "residents");
                break;
            case "removeresident":
                if (args.length < 3) p.sendMessage(msg("prefix") + "§cUsage: /rg removeresident <rg> <player>");
                else removeMember(p, args[1], args[2], "residents");
                break;
            case "addguest":
                if (args.length < 3) p.sendMessage(msg("prefix") + "§cUsage: /rg addguest <rg> <player>");
                else addMember(p, args[1], args[2], "guests");
                break;
            case "removeguest":
                if (args.length < 3) p.sendMessage(msg("prefix") + "§cUsage: /rg removeguest <rg> <player>");
                else removeMember(p, args[1], args[2], "guests");
                break;
            case "transfer":
                if (args.length < 3) p.sendMessage(msg("prefix") + "§cUsage: /rg transfer <rg> <player>");
                else transferRegion(p, args[1], args[2]);
                break;
            case "flag":
                if (args.length < 4) p.sendMessage(msg("prefix") + "§cUsage: /rg flag <rg> <flag> <true|false>");
                else setFlagCmd(p, args[1], args[2].toLowerCase(), args[3]);
                break;
            default:
                openMainMenu(p);
                break;
        }
        return true;
    }

    private void setFlagCmd(Player p, String rawRg, String flag, String valStr) {
        String rg = findRegionKey(rawRg);
        if (rg == null) {
            p.sendMessage(pMsg("region-not-found").replace("%region%", rawRg));
            return;
        }
        if (!isOwner(rg, p)) {
            p.sendMessage(pMsg("not-owner"));
            return;
        }
        if (!Arrays.asList(FLAGS).contains(flag)) {
            p.sendMessage(msg("prefix") + "§cValid flags: §f" + String.join(", ", FLAGS));
            return;
        }
        boolean val = valStr.equalsIgnoreCase("true") || valStr.equalsIgnoreCase("on");
        regionsConfig.set(rg + ".flags." + flag, val);
        regionsConfig.save();
        p.sendMessage(msg("prefix") + "§aFlag §e" + flag + " §aset to §f" + val);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWandClick(PlayerInteractEvent e) {
        if (!getConfig().getBoolean("settings.wand-enabled", true)) return;
        if (e.getBlock() == null) return;
        Player p = e.getPlayer();
        if (p.getInventory().getItemInHand().getId() != ItemID.WOODEN_AXE) return;

        if (e.getAction() == PlayerInteractEvent.Action.LEFT_CLICK_BLOCK) {
            setPos(p, e.getBlock().getLocation().floor(), true);
        } else if (e.getAction() == PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK) {
            setPos(p, e.getBlock().getLocation().floor(), false);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onWandBreakProtect(BlockBreakEvent e) {
        if (!getConfig().getBoolean("settings.wand-enabled", true)) return;
        if (e.getPlayer().getInventory().getItemInHand().getId() == ItemID.WOODEN_AXE) {
            e.setCancelled(true);
            setPos(e.getPlayer(), e.getBlock().getLocation().floor(), true);
        }
    }

    private void setPos(Player p, Position pos, boolean isFirst) {
        String k = p.getName().toLowerCase();
        Position existing = isFirst ? pos1Map.get(k) : pos2Map.get(k);
        if (existing != null && existing.equals(pos)) {
            return;
        }
        if (isFirst) pos1Map.put(k, pos);
        else pos2Map.put(k, pos);

        p.sendMessage(pMsg(isFirst ? "pos1-set" : "pos2-set")
            .replace("%x%", String.valueOf((int) pos.x))
            .replace("%y%", String.valueOf((int) pos.y))
            .replace("%z%", String.valueOf((int) pos.z)));
        updateWireframe(p);
    }

    private void clearSelection(Player p) {
        String k = p.getName().toLowerCase();
        clearWireframeOnly(p);
        pos1Map.remove(k);
        pos2Map.remove(k);
    }

    private void clearWireframeOnly(Player p) {
        List<Vector3> old = activeWireframes.remove(p.getName().toLowerCase());
        if (old == null) return;
        for (Vector3 v : old) {
            Block b = p.getLevel().getBlock(v);
            sendFakeBlock(p, v, GlobalBlockPalette.getOrCreateRuntimeId(b.getId(), b.getDamage()));
        }
    }

    private void updateWireframe(Player p) {
        String k = p.getName().toLowerCase();
        clearWireframeOnly(p);
        Position p1 = pos1Map.get(k), p2 = pos2Map.get(k);
        if (p1 == null || p2 == null || !p1.getLevel().equals(p2.getLevel())) return;

        int minX = (int) Math.min(p1.x, p2.x);
        int maxX = (int) Math.max(p1.x, p2.x);
        int minY = (int) Math.min(p1.y, p2.y);
        int maxY = (int) Math.max(p1.y, p2.y);
        int minZ = (int) Math.min(p1.z, p2.z);
        int maxZ = (int) Math.max(p1.z, p2.z);
        int maxB = getConfig().getInt("settings.max-wireframe-blocks", 450);

        Set<Vector3> edges = new LinkedHashSet<>();
        for (int x = minX; x <= maxX && edges.size() < maxB; x++) {
            edges.add(new Vector3(x, minY, minZ));
            edges.add(new Vector3(x, minY, maxZ));
            edges.add(new Vector3(x, maxY, minZ));
            edges.add(new Vector3(x, maxY, maxZ));
        }
        for (int y = minY; y <= maxY && edges.size() < maxB; y++) {
            edges.add(new Vector3(minX, y, minZ));
            edges.add(new Vector3(maxX, y, minZ));
            edges.add(new Vector3(minX, y, maxZ));
            edges.add(new Vector3(maxX, y, maxZ));
        }
        for (int z = minZ; z <= maxZ && edges.size() < maxB; z++) {
            edges.add(new Vector3(minX, minY, z));
            edges.add(new Vector3(maxX, minY, z));
            edges.add(new Vector3(minX, maxY, z));
            edges.add(new Vector3(maxX, maxY, z));
        }

        int blockId = getConfig().getInt("settings.selection-block-id", 252);
        int blockMeta = getConfig().getInt("settings.selection-block-meta", 0);
        int rid = GlobalBlockPalette.getOrCreateRuntimeId(blockId, blockMeta);

        List<Vector3> placed = new ArrayList<>(edges);
        for (Vector3 v : placed) {
            sendFakeBlock(p, v, rid);
        }
        activeWireframes.put(k, placed);
    }

    private void sendFakeBlock(Player p, Vector3 v, int rid) {
        UpdateBlockPacket pk = new UpdateBlockPacket();
        pk.x = (int) v.x;
        pk.y = (int) v.y;
        pk.z = (int) v.z;
        pk.blockRuntimeId = rid;
        pk.flags = UpdateBlockPacket.FLAG_NETWORK;
        pk.dataLayer = 0;
        p.dataPacket(pk);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        String k = e.getPlayer().getName().toLowerCase();
        activeWireframes.remove(k);
        pos1Map.remove(k);
        pos2Map.remove(k);
        selectedRegion.remove(k);
        listCache.remove(k);
    }
    private int getPlayerLimit(Player p) {
        if (p.hasPermission("krikregion.unlimited") || p.hasPermission("krikregion.admin")) {
            return -1;
        }
        int max = getConfig().getInt("settings.default-region-limit", 2);
        for (PermissionAttachmentInfo info : p.getEffectivePermissions().values()) {
            if (info.getValue() && info.getPermission().startsWith("krikregion.limit.")) {
                try {
                    int val = Integer.parseInt(info.getPermission().substring(17));
                    if (val > max) max = val;
                } catch (NumberFormatException ignored) {}
            }
        }
        String pk = "limits." + p.getName().toLowerCase();
        if (getConfig().exists(pk)) {
            return getConfig().getInt(pk);
        }
        if (getConfig().isSection("limits")) {
            for (String rank : getConfig().getSection("limits").getKeys(false)) {
                if (p.hasPermission("krikregion.rank." + rank) || p.hasPermission("group." + rank)) {
                    int rl = getConfig().getInt("limits." + rank);
                    if (rl == -1) return -1;
                    if (rl > max) max = rl;
                }
            }
        }
        return max;
    }

    private List<String> getOwnedRegions(String name) {
        List<String> list = new ArrayList<>();
        for (String rg : regionsConfig.getKeys(false)) {
            if (regionsConfig.getString(rg + ".owner", "").equalsIgnoreCase(name)) {
                list.add(rg);
            }
        }
        return list;
    }

    private String findRegionKey(String input) {
        for (String k : regionsConfig.getKeys(false)) {
            if (k.equalsIgnoreCase(input)) return k;
        }
        return null;
    }

    private boolean isOwner(String rg, Player p) {
        return p.hasPermission("krikregion.admin") ||
               regionsConfig.getString(rg + ".owner", "").equalsIgnoreCase(p.getName());
    }

    private boolean isOwnerOrResident(String rg, Player p) {
        if (isOwner(rg, p)) return true;
        for (String r : regionsConfig.getStringList(rg + ".residents")) {
            if (r.equalsIgnoreCase(p.getName())) return true;
        }
        return false;
    }

    private boolean isGuest(String rg, Player p) {
        for (String g : regionsConfig.getStringList(rg + ".guests")) {
            if (g.equalsIgnoreCase(p.getName())) return true;
        }
        return false;
    }

    private void createRegion(Player p, String raw) {
        String name = raw.replaceAll("[^a-zA-Z0-9_-]", "");
        if (name.isEmpty()) {
            p.sendMessage(msg("prefix") + "§cInvalid region name!");
            return;
        }
        if (findRegionKey(name) != null) {
            p.sendMessage(pMsg("region-exists"));
            return;
        }

        String k = p.getName().toLowerCase();
        Position p1 = pos1Map.get(k);
        Position p2 = pos2Map.get(k);
        if (p1 == null || p2 == null || !p1.getLevel().equals(p2.getLevel())) {
            p.sendMessage(pMsg("selection-incomplete"));
            return;
        }

        int lim = getPlayerLimit(p);
        if (lim != -1 && getOwnedRegions(p.getName()).size() >= lim) {
            p.sendMessage(pMsg("limit-reached").replace("%limit%", String.valueOf(lim)));
            return;
        }

        int minX = (int) Math.min(p1.x, p2.x);
        int maxX = (int) Math.max(p1.x, p2.x);
        int minY = (int) Math.min(p1.y, p2.y);
        int maxY = (int) Math.max(p1.y, p2.y);
        int minZ = (int) Math.min(p1.z, p2.z);
        int maxZ = (int) Math.max(p1.z, p2.z);
        String w = p1.getLevel().getName();

        for (String ex : regionsConfig.getKeys(false)) {
            if (!regionsConfig.getString(ex + ".world", "").equals(w)) continue;
            if (minX <= regionsConfig.getInt(ex + ".maxX") && maxX >= regionsConfig.getInt(ex + ".minX") &&
                minY <= regionsConfig.getInt(ex + ".maxY") && maxY >= regionsConfig.getInt(ex + ".minY") &&
                minZ <= regionsConfig.getInt(ex + ".maxZ") && maxZ >= regionsConfig.getInt(ex + ".minZ")) {
                p.sendMessage(pMsg("region-overlap").replace("%region%", ex));
                return;
            }
        }

        regionsConfig.set(name + ".owner", p.getName());
        regionsConfig.set(name + ".world", w);
        regionsConfig.set(name + ".minX", minX);
        regionsConfig.set(name + ".maxX", maxX);
        regionsConfig.set(name + ".minY", minY);
        regionsConfig.set(name + ".maxY", maxY);
        regionsConfig.set(name + ".minZ", minZ);
        regionsConfig.set(name + ".maxZ", maxZ);
        regionsConfig.set(name + ".residents", new ArrayList<String>());
        regionsConfig.set(name + ".guests", new ArrayList<String>());
        for (String f : FLAGS) {
            regionsConfig.set(name + ".flags." + f, getConfig().getBoolean("default-flags." + f, false));
        }
        regionsConfig.save();

        clearSelection(p);
        p.sendMessage(pMsg("region-created").replace("%region%", name));
    }

    private void deleteRegion(Player p, String raw) {
        String rg = findRegionKey(raw);
        if (rg == null) {
            p.sendMessage(pMsg("region-not-found").replace("%region%", raw));
            return;
        }
        if (!isOwner(rg, p)) {
            p.sendMessage(pMsg("not-owner"));
            return;
        }
        regionsConfig.remove(rg);
        regionsConfig.save();
        p.sendMessage(pMsg("region-deleted").replace("%region%", rg));
    }

    private void addMember(Player p, String rawRg, String target, String role) {
        String rg = findRegionKey(rawRg);
        if (rg == null) {
            p.sendMessage(pMsg("region-not-found").replace("%region%", rawRg));
            return;
        }
        if (!isOwner(rg, p)) {
            p.sendMessage(pMsg("not-owner"));
            return;
        }
        if (target.equalsIgnoreCase(regionsConfig.getString(rg + ".owner", ""))) {
            p.sendMessage(pMsg("cannot-target-self"));
            return;
        }

        String other = role.equals("residents") ? "guests" : "residents";
        List<String> ol = regionsConfig.getStringList(rg + "." + other);
        ol.removeIf(s -> s.equalsIgnoreCase(target));
        regionsConfig.set(rg + "." + other, ol);

        List<String> list = regionsConfig.getStringList(rg + "." + role);
        if (list.stream().noneMatch(s -> s.equalsIgnoreCase(target))) {
            list.add(target);
        }
        regionsConfig.set(rg + "." + role, list);
        regionsConfig.save();

        String key = role.equals("residents") ? "resident-added" : "guest-added";
        p.sendMessage(pMsg(key).replace("%player%", target).replace("%region%", rg));
    }

    private void removeMember(Player p, String rawRg, String target, String role) {
        String rg = findRegionKey(rawRg);
        if (rg == null) {
            p.sendMessage(pMsg("region-not-found").replace("%region%", rawRg));
            return;
        }
        if (!isOwner(rg, p)) {
            p.sendMessage(pMsg("not-owner"));
            return;
        }
        List<String> list = regionsConfig.getStringList(rg + "." + role);
        list.removeIf(s -> s.equalsIgnoreCase(target));
        regionsConfig.set(rg + "." + role, list);
        regionsConfig.save();

        String key = role.equals("residents") ? "resident-removed" : "guest-removed";
        p.sendMessage(pMsg(key).replace("%player%", target).replace("%region%", rg));
    }

    private void transferRegion(Player p, String rawRg, String newOwner) {
        String rg = findRegionKey(rawRg);
        if (rg == null) {
            p.sendMessage(pMsg("region-not-found").replace("%region%", rawRg));
            return;
        }
        if (!isOwner(rg, p)) {
            p.sendMessage(pMsg("not-owner"));
            return;
        }
        if (newOwner.equalsIgnoreCase(regionsConfig.getString(rg + ".owner", ""))) {
            p.sendMessage(pMsg("cannot-target-self"));
            return;
        }

        List<String> r = regionsConfig.getStringList(rg + ".residents");
        r.removeIf(s -> s.equalsIgnoreCase(newOwner));
        List<String> g = regionsConfig.getStringList(rg + ".guests");
        g.removeIf(s -> s.equalsIgnoreCase(newOwner));
        regionsConfig.set(rg + ".residents", r);
        regionsConfig.set(rg + ".guests", g);
        regionsConfig.set(rg + ".owner", newOwner);
        regionsConfig.save();

        p.sendMessage(pMsg("region-transferred").replace("%region%", rg).replace("%player%", newOwner));
    }

    private String getRegionAt(Position pos) {
        if (pos == null || pos.getLevel() == null) return null;
        String w = pos.getLevel().getName();
        int x = pos.getFloorX();
        int y = pos.getFloorY();
        int z = pos.getFloorZ();

        for (String rg : regionsConfig.getKeys(false)) {
            if (!regionsConfig.getString(rg + ".world", "").equals(w)) continue;
            if (x >= regionsConfig.getInt(rg + ".minX") && x <= regionsConfig.getInt(rg + ".maxX") &&
                y >= regionsConfig.getInt(rg + ".minY") && y <= regionsConfig.getInt(rg + ".maxY") &&
                z >= regionsConfig.getInt(rg + ".minZ") && z <= regionsConfig.getInt(rg + ".maxZ")) {
                return rg;
            }
        }
        return null;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        String rg = getRegionAt(e.getBlock().getLocation());
        if (rg != null && !isOwnerOrResident(rg, e.getPlayer()) && !getFlag(rg, "block-break")) {
            e.setCancelled(true);
            String owner = regionsConfig.getString(rg + ".owner", "Unknown");
            e.getPlayer().sendMessage(pMsg("protected-break").replace("%region%", rg).replace("%owner%", owner));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        String rg = getRegionAt(e.getBlock().getLocation());
        if (rg != null && !isOwnerOrResident(rg, e.getPlayer()) && !getFlag(rg, "block-place")) {
            e.setCancelled(true);
            String owner = regionsConfig.getString(rg + ".owner", "Unknown");
            e.getPlayer().sendMessage(pMsg("protected-place").replace("%region%", rg).replace("%owner%", owner));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onUse(PlayerInteractEvent e) {
        if (e.getBlock() == null) return;
        Block b = e.getBlock();
        String rg = getRegionAt(b.getLocation());
        if (rg == null || isOwnerOrResident(rg, e.getPlayer())) return;

        int id = b.getId();
        boolean isContainer = b instanceof InventoryHolder ||
            id == BlockID.CHEST || id == BlockID.TRAPPED_CHEST || id == BlockID.ENDER_CHEST ||
            id == BlockID.BARREL || id == BlockID.SHULKER_BOX || id == BlockID.FURNACE ||
            id == BlockID.BURNING_FURNACE || id == BlockID.HOPPER_BLOCK ||
            id == BlockID.DISPENSER || id == BlockID.DROPPER || id == BlockID.BREWING_STAND_BLOCK;

        if (isContainer) {
            if (!isGuest(rg, e.getPlayer()) && !getFlag(rg, "chest")) {
                e.setCancelled(true);
                e.getPlayer().sendMessage(pMsg("protected-chest").replace("%region%", rg));
            }
        } else if (!isGuest(rg, e.getPlayer()) && !getFlag(rg, "interact")) {
            e.setCancelled(true);
            e.getPlayer().sendMessage(pMsg("protected-interact").replace("%region%", rg));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        String rg = getRegionAt(e.getEntity().getLocation());
        if (rg == null) return;

        if (e.getCause() == EntityDamageEvent.DamageCause.FALL && !getFlag(rg, "fall-damage")) {
            e.setCancelled(true);
            return;
        }
        if (!(e instanceof EntityDamageByEntityEvent)) return;
        EntityDamageByEntityEvent ev = (EntityDamageByEntityEvent) e;

        if (ev.getEntity() instanceof Player && ev.getDamager() instanceof Player) {
            Player atk = (Player) ev.getDamager();
            if (!atk.hasPermission("krikregion.admin") && !getFlag(rg, "pvp")) {
                ev.setCancelled(true);
                atk.sendMessage(pMsg("protected-pvp"));
            }
        } else if (ev.getEntity() instanceof EntityAnimal && ev.getDamager() instanceof Player) {
            Player atk = (Player) ev.getDamager();
            if (!isOwnerOrResident(rg, atk) && !getFlag(rg, "damage-animals")) {
                ev.setCancelled(true);
                atk.sendMessage(pMsg("protected-animals"));
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent e) {
        e.getBlockList().removeIf(b -> {
            String rg = getRegionAt(b.getLocation());
            return rg != null && !getFlag(rg, "explosion");
        });
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent e) {
        if (e.getPlayer().hasPermission("krikregion.admin")) return;
        String rg = getRegionAt(e.getPlayer().getLocation());
        if (rg != null && !getFlag(rg, "item-drop")) {
            e.setCancelled(true);
            e.getPlayer().sendMessage(pMsg("protected-drop"));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPickup(InventoryPickupItemEvent e) {
        if (!(e.getInventory().getHolder() instanceof Player)) return;
        Player p = (Player) e.getInventory().getHolder();
        if (p.hasPermission("krikregion.admin")) return;
        String rg = getRegionAt(e.getItem().getLocation());
        if (rg != null && !getFlag(rg, "item-pickup")) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent e) {
        String rg = getRegionAt(e.getPosition());
        if (rg != null && !getFlag(rg, "mob-spawn")) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent e) {
        String rg = getRegionAt(e.getBlock().getLocation());
        if (rg != null && !getFlag(rg, "fire")) {
            if (e.getEntity() instanceof Player && isOwnerOrResident(rg, (Player) e.getEntity())) return;
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBurn(BlockBurnEvent e) {
        String rg = getRegionAt(e.getBlock().getLocation());
        if (rg != null && !getFlag(rg, "fire")) {
            e.setCancelled(true);
        }
    }

    private void openMainMenu(Player p) {
        FormWindowSimple f = new FormWindowSimple(msg("menu-title"), msg("menu-content"));
        f.addButton(new ElementButton(msg("btn-region-management"), new ElementButtonImageData("path", "textures/items/book_writable")));
        f.addButton(new ElementButton(msg("btn-create-region"), new ElementButtonImageData("path", "textures/items/campfire")));
        f.addButton(new ElementButton(msg("btn-my-regions"), new ElementButtonImageData("path", "textures/items/book_normal")));
        f.addButton(new ElementButton(msg("btn-current-info"), new ElementButtonImageData("path", "textures/items/compass_item")));
        f.addButton(new ElementButton(msg("btn-guide"), new ElementButtonImageData("path", "textures/items/book_enchanted")));
        p.showFormWindow(f, F_MAIN);
    }

    private void openCreateMenu(Player p) {
        String k = p.getName().toLowerCase();
        Position p1 = pos1Map.get(k);
        Position p2 = pos2Map.get(k);
        String st = (p1 != null && p2 != null)
            ? "§aSelection Ready! §7(" + (int) p1.x + "," + (int) p1.y + "," + (int) p1.z + " -> " + (int) p2.x + "," + (int) p2.y + "," + (int) p2.z + ")"
            : "§cPlease select Pos1 & Pos2 first!";

        FormWindowCustom f = new FormWindowCustom(msg("btn-create-region").split("\n")[0]);
        f.addElement(new ElementLabel(st));
        f.addElement(new ElementInput("§eRegion Name:", "e.g. MyHome"));
        p.showFormWindow(f, F_CREATE);
    }

    private void openManageSelectMenu(Player p) {
        List<String> owned = getOwnedRegions(p.getName());
        if (owned.isEmpty()) {
            p.sendMessage(pMsg("no-regions"));
            return;
        }
        listCache.put(p.getName().toLowerCase(), owned);
        FormWindowSimple f = new FormWindowSimple(msg("manage-select-title"), msg("manage-select-content"));
        for (String rg : owned) {
            f.addButton(new ElementButton("§l§6" + rg + "\n§r§7Owner: " + regionsConfig.getString(rg + ".owner"),
                new ElementButtonImageData("path", "textures/items/book_writable")));
        }
        f.addButton(new ElementButton(msg("btn-back")));
        p.showFormWindow(f, F_MANAGE_LIST);
    }

    private void openManageRegionMenu(Player p, String rg) {
        String real = findRegionKey(rg);
        if (real == null) return;
        selectedRegion.put(p.getName().toLowerCase(), real);

        List<String> res = regionsConfig.getStringList(real + ".residents");
        List<String> gst = regionsConfig.getStringList(real + ".guests");
        String info = "§7Owner: §e" + regionsConfig.getString(real + ".owner") +
            "\n§7Residents: §a" + (res.isEmpty() ? "None" : String.join(", ", res)) +
            "\n§7Guests: §b" + (gst.isEmpty() ? "None" : String.join(", ", gst));

        FormWindowSimple f = new FormWindowSimple(msg("manage-region-title").replace("%region%", real), info);
        f.addButton(new ElementButton(msg("btn-add-resident"), new ElementButtonImageData("path", "textures/items/emerald")));
        f.addButton(new ElementButton(msg("btn-remove-resident"), new ElementButtonImageData("path", "textures/items/redstone_dust")));
        f.addButton(new ElementButton(msg("btn-add-guest"), new ElementButtonImageData("path", "textures/items/name_tag")));
        f.addButton(new ElementButton(msg("btn-remove-guest"), new ElementButtonImageData("path", "textures/items/paper")));
        f.addButton(new ElementButton(msg("btn-flags"), new ElementButtonImageData("path", "textures/items/repeater")));
        f.addButton(new ElementButton(msg("btn-transfer"), new ElementButtonImageData("path", "textures/items/gold_ingot")));
        f.addButton(new ElementButton(msg("btn-delete-region"), new ElementButtonImageData("path", "textures/blocks/barrier")));
        f.addButton(new ElementButton(msg("btn-back")));
        p.showFormWindow(f, F_MANAGE_RG);
    }

    private void openPlayerPicker(Player p, int fid, String title) {
        List<String> names = new ArrayList<>();
        names.add("-- Select Online Player --");
        for (Player op : getServer().getOnlinePlayers().values()) {
            if (!op.getName().equalsIgnoreCase(p.getName())) {
                names.add(op.getName());
            }
        }
        listCache.put(p.getName().toLowerCase(), names);
        FormWindowCustom f = new FormWindowCustom(title);
        f.addElement(new ElementDropdown("§eSelect Online Player:", names, 0));
        f.addElement(new ElementInput("§7Or type offline player name:", "PlayerName"));
        p.showFormWindow(f, fid);
    }

        private void openRemoveList(Player p, String rg, String role, int fid, String title) {
        List<String> list = regionsConfig.getStringList(rg + "." + role);
        if (list.isEmpty()) {
            p.sendMessage(msg("prefix") + "§eNo members found.");
            openManageRegionMenu(p, rg);
            return;
        }
        listCache.put(p.getName().toLowerCase(), list);
        FormWindowSimple f = new FormWindowSimple(title, "§7Click a player to remove:");
        for (String m : list) {
            f.addButton(new ElementButton("§c" + m, new ElementButtonImageData("path", "textures/items/name_tag")));
        }
        f.addButton(new ElementButton(msg("btn-back")));
        p.showFormWindow(f, fid);
    }

    private void openFlagsMenu(Player p, String rg) {
        FormWindowCustom f = new FormWindowCustom("§l§dFlags (12): §e" + rg);
        for (int i = 0; i < FLAGS.length; i++) {
            f.addElement(new ElementToggle("§e" + FLAG_NAMES[i], getFlag(rg, FLAGS[i])));
        }
        p.showFormWindow(f, F_FLAGS);
    }

    private void openDeleteConfirm(Player p, String rg) {
        FormWindowSimple f = new FormWindowSimple("§l§4Delete: " + rg, "§cDelete region §e" + rg + " §cpermanently?");
        f.addButton(new ElementButton("§4§lYES, DELETE", new ElementButtonImageData("path", "textures/blocks/barrier")));
        f.addButton(new ElementButton(msg("btn-back")));
        p.showFormWindow(f, F_DELETE);
    }

    private void openMyRegionsMenu(Player p) {
        List<String> owned = getOwnedRegions(p.getName());
        int lim = getPlayerLimit(p);
        StringBuilder sb = new StringBuilder("§7Regions (§e" + owned.size() + "§7/§e" + (lim == -1 ? "Unlimited" : lim) + "§7):\n\n");
        if (owned.isEmpty()) sb.append("§cNo regions found.");
        else for (String rg : owned) sb.append("§6• §e").append(rg).append("\n");

        FormWindowSimple f = new FormWindowSimple(msg("btn-my-regions").split("\n")[0], sb.toString());
        f.addButton(new ElementButton(msg("btn-back")));
        p.showFormWindow(f, F_MY_RG);
    }

    private void sendCurrentInfo(Player p) {
        String rg = getRegionAt(p.getLocation());
        if (rg == null) {
            p.sendMessage(pMsg("not-in-region"));
            return;
        }
        p.sendMessage("§6Region: §e" + rg + " §7| §6Owner: §f" + regionsConfig.getString(rg + ".owner"));
        p.sendMessage("§6Residents: §a" + String.join(", ", regionsConfig.getStringList(rg + ".residents")));
        p.sendMessage("§6Guests: §b" + String.join(", ", regionsConfig.getStringList(rg + ".guests")));
    }

    private void openGuideMenu(Player p) {
        String g = "§e1. §fUse Wooden Axe (Left=Pos1, Right=Pos2) for 3D lines.\n" +
            "§e2. §fOpen /rg -> Create Region to protect your build.\n" +
            "§e3. §aResident: §fFull build, break & chest access.\n" +
            "§e4. §bGuest: §fOnly open chests & doors (no break/place).";
        FormWindowSimple f = new FormWindowSimple(msg("btn-guide").split("\n")[0], g);
        f.addButton(new ElementButton(msg("btn-back")));
        p.showFormWindow(f, F_GUIDE);
    }

    @EventHandler
    public void onForm(PlayerFormRespondedEvent e) {
        if (e.wasClosed() || e.getResponse() == null) return;
        Player p = e.getPlayer();
        String k = p.getName().toLowerCase();
        int id = e.getFormID();

        if (id == F_MAIN && e.getResponse() instanceof FormResponseSimple) {
            int b = ((FormResponseSimple) e.getResponse()).getClickedButtonId();
            if (b == 0) openManageSelectMenu(p);
            else if (b == 1) openCreateMenu(p);
            else if (b == 2) openMyRegionsMenu(p);
            else if (b == 3) sendCurrentInfo(p);
            else if (b == 4) openGuideMenu(p);
        } else if (id == F_CREATE && e.getResponse() instanceof FormResponseCustom) {
            String name = ((FormResponseCustom) e.getResponse()).getInputResponse(1);
            if (name != null && !name.trim().isEmpty()) createRegion(p, name.trim());
        } else if (id == F_MANAGE_LIST && e.getResponse() instanceof FormResponseSimple) {
            int b = ((FormResponseSimple) e.getResponse()).getClickedButtonId();
            List<String> owned = listCache.getOrDefault(k, Collections.emptyList());
            if (b >= 0 && b < owned.size()) openManageRegionMenu(p, owned.get(b));
            else openMainMenu(p);
        } else if (id == F_MANAGE_RG && e.getResponse() instanceof FormResponseSimple) {
            String rg = selectedRegion.get(k);
            if (rg == null) return;
            int b = ((FormResponseSimple) e.getResponse()).getClickedButtonId();
            if (b == 0) openPlayerPicker(p, F_ADD_RES, "§l§aAdd Resident: " + rg);
            else if (b == 1) openRemoveList(p, rg, "residents", F_REM_RES, "§l§cRemove Resident: " + rg);
            else if (b == 2) openPlayerPicker(p, F_ADD_GST, "§l§bAdd Guest: " + rg);
            else if (b == 3) openRemoveList(p, rg, "guests", F_REM_GST, "§l§6Remove Guest: " + rg);
            else if (b == 4) openFlagsMenu(p, rg);
            else if (b == 5) openPlayerPicker(p, F_TRANSFER, "§l§eTransfer: " + rg);
            else if (b == 6) openDeleteConfirm(p, rg);
            else openManageSelectMenu(p);
        } else if ((id == F_ADD_RES || id == F_ADD_GST || id == F_TRANSFER) && e.getResponse() instanceof FormResponseCustom) {
            String rg = selectedRegion.get(k);
            if (rg == null) return;
            FormResponseCustom r = (FormResponseCustom) e.getResponse();
            int idx = r.getDropdownResponse(0).getElementID();
            List<String> names = listCache.getOrDefault(k, Collections.emptyList());
            String txt = r.getInputResponse(1);
            String target = (txt != null && !txt.trim().isEmpty()) ? txt.trim() : (idx > 0 && idx < names.size() ? names.get(idx) : "");
            if (target.isEmpty()) {
                p.sendMessage(msg("prefix") + "§cSelect or type a player name!");
                return;
            }
            if (id == F_ADD_RES) addMember(p, rg, target, "residents");
            else if (id == F_ADD_GST) addMember(p, rg, target, "guests");
            else transferRegion(p, rg, target);
        } else if ((id == F_REM_RES || id == F_REM_GST) && e.getResponse() instanceof FormResponseSimple) {
            String rg = selectedRegion.get(k);
            int b = ((FormResponseSimple) e.getResponse()).getClickedButtonId();
            List<String> list = listCache.getOrDefault(k, Collections.emptyList());
            if (rg != null && b >= 0 && b < list.size()) {
                removeMember(p, rg, list.get(b), id == F_REM_RES ? "residents" : "guests");
            } else if (rg != null) {
                openManageRegionMenu(p, rg);
            }
        } else if (id == F_FLAGS && e.getResponse() instanceof FormResponseCustom) {
            String rg = selectedRegion.get(k);
            if (rg == null) return;
            FormResponseCustom r = (FormResponseCustom) e.getResponse();
            for (int i = 0; i < FLAGS.length; i++) {
                regionsConfig.set(rg + ".flags." + FLAGS[i], r.getToggleResponse(i));
            }
            regionsConfig.save();
            p.sendMessage(pMsg("flags-updated"));
        } else if (id == F_DELETE && e.getResponse() instanceof FormResponseSimple) {
            String rg = selectedRegion.get(k);
            int b = ((FormResponseSimple) e.getResponse()).getClickedButtonId();
            if (rg != null && b == 0) deleteRegion(p, rg);
            else if (rg != null) openManageRegionMenu(p, rg);
        } else if ((id == F_MY_RG || id == F_GUIDE) && e.getResponse() instanceof FormResponseSimple) {
            openMainMenu(p);
        }
    }
}
