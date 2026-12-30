package com.krik.region;

import cn.nukkit.Player;
import cn.nukkit.block.Block;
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
import cn.nukkit.event.entity.EntityDamageByEntityEvent;
import cn.nukkit.event.entity.EntityDamageEvent;
import cn.nukkit.event.entity.EntityExplodeEvent;
import cn.nukkit.event.entity.EntitySpawnEvent;
import cn.nukkit.event.inventory.InventoryPickupItemEvent;
import cn.nukkit.event.player.PlayerDropItemEvent;
import cn.nukkit.event.player.PlayerFormRespondedEvent;
import cn.nukkit.event.player.PlayerInteractEvent;
import cn.nukkit.event.player.PlayerQuitEvent;
import cn.nukkit.form.element.*;
import cn.nukkit.form.response.FormResponseCustom;
import cn.nukkit.form.response.FormResponseSimple;
import cn.nukkit.form.window.FormWindowCustom;
import cn.nukkit.form.window.FormWindowSimple;
import cn.nukkit.item.Item;
import cn.nukkit.level.Location;
import cn.nukkit.level.Position;
import cn.nukkit.math.Vector3;
import cn.nukkit.nbt.NBTIO;
import cn.nukkit.nbt.tag.CompoundTag;
import cn.nukkit.network.protocol.BlockEntityDataPacket;
import cn.nukkit.network.protocol.UpdateBlockPacket;
import cn.nukkit.plugin.PluginBase;
import cn.nukkit.utils.Config;
import cn.nukkit.utils.TextFormat;

import java.io.File;
import java.nio.ByteOrder;
import java.util.*;

public class Main extends PluginBase implements Listener {

    private Config regionsConfig;
    private Config messages;

    private final Map<String, Position> pos1Map = new HashMap<>();
    private final Map<String, Position> pos2Map = new HashMap<>();
    private final Map<String, Position> fakeBoxPosMap = new HashMap<>();
    private final Map<String, String> selectedRegion = new HashMap<>();

    @Override
    public void onEnable() {
        this.saveDefaultConfig();
        this.regionsConfig = new Config(new File(this.getDataFolder(), "regions.yml"), Config.YAML);
        this.messages = new Config(new File(this.getDataFolder(), "messages.yml"), Config.YAML);
        this.getServer().getPluginManager().registerEvents(this, this);
        this.getLogger().info(TextFormat.GREEN + "KrikRegion (3D Border + WorldEdit //wand + English Menu + Flags) enabled!");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("This command can only be used in-game.");
            return true;
        }
        Player player = (Player) sender;

        if (command.getName().equalsIgnoreCase("rg") || command.getName().equalsIgnoreCase("region")) {
            if (args.length == 0) {
                openMainMenu(player);
                return true;
            }

            String sub = args[0].toLowerCase();
            switch (sub) {
                case "claim":
                case "create":
                    if (args.length < 2) {
                        player.sendMessage("§cUsage: /rg claim <name>");
                        return true;
                    }
                    claimRegion(player, args[1]);
                    break;
                case "list":
                    listRegions(player);
                    break;
                case "info":
                    regionInfo(player);
                    break;
                case "delete":
                case "remove":
                    if (args.length < 2) {
                        player.sendMessage("§cUsage: /rg delete <name>");
                        return true;
                    }
                    deleteRegion(player, args[1]);
                    break;
                case "hide":
                case "clear":
                    hideSelectionBox(player);
                    pos1Map.remove(player.getName());
                    pos2Map.remove(player.getName());
                    player.sendMessage("§eSelection border hidden.");
                    break;
                default:
                    openMainMenu(player);
                    break;
            }
            return true;
        }
        return false;
    }

    // ==================== 3D BORDER LINES (STRUCTURE BLOCK PACKET) ====================

    private void showSelectionBox(Player player) {
        Position p1 = pos1Map.get(player.getName());
        Position p2 = pos2Map.get(player.getName());
        if (p1 == null) return;
        if (p2 == null) p2 = p1;

        if (!p1.getLevel().getFolderName().equals(p2.getLevel().getFolderName())) return;

        // Purani border box hatayein taaki duplicate lines na banein
        hideSelectionBox(player);

        int minX = Math.min(p1.getFloorX(), p2.getFloorX());
        int maxX = Math.max(p1.getFloorX(), p2.getFloorX());
        int minY = Math.min(p1.getFloorY(), p2.getFloorY());
        int maxY = Math.max(p1.getFloorY(), p2.getFloorY());
        int minZ = Math.min(p1.getFloorZ(), p2.getFloorZ());
        int maxZ = Math.max(p1.getFloorZ(), p2.getFloorZ());

        int sizeX = (maxX - minX) + 1;
        int sizeY = (maxY - minY) + 1;
        int sizeZ = (maxZ - minZ) + 1;

        int boxX = minX;
        int boxY = Math.max(0, minY - 1);
        int boxZ = minZ;
        int offsetY = minY - boxY;

        // 1. Fake Structure Block packet bhejein (ID 252)
        UpdateBlockPacket blockPk = new UpdateBlockPacket();
        blockPk.x = boxX;
        blockPk.y = boxY;
        blockPk.z = boxZ;
        blockPk.flags = UpdateBlockPacket.FLAG_NETWORK;
        blockPk.blockRuntimeId = Block.get(252).getRuntimeId();
        player.dataPacket(blockPk);

        // 2. Bounding Box NBT data bhejein
        try {
            CompoundTag nbt = new CompoundTag()
                    .putString("id", "StructureBlock")
                    .putInt("x", boxX)
                    .putInt("y", boxY)
                    .putInt("z", boxZ)
                    .putInt("xStructureOffset", 0)
                    .putInt("yStructureOffset", offsetY)
                    .putInt("zStructureOffset", 0)
                    .putInt("xStructureSize", sizeX)
                    .putInt("yStructureSize", sizeY)
                    .putInt("zStructureSize", sizeZ)
                    .putByte("showBoundingBox", 1)
                    .putInt("data", 1);

            BlockEntityDataPacket bePk = new BlockEntityDataPacket();
            bePk.x = boxX;
            bePk.y = boxY;
            bePk.z = boxZ;
            bePk.namedTag = NBTIO.write(nbt, ByteOrder.LITTLE_ENDIAN, true);
            player.dataPacket(bePk);

            fakeBoxPosMap.put(player.getName(), new Position(boxX, boxY, boxZ, p1.getLevel()));
        } catch (Exception ignored) {
        }
    }

    private void hideSelectionBox(Player player) {
        Position oldPos = fakeBoxPosMap.remove(player.getName());
        if (oldPos != null && oldPos.getLevel() != null) {
            oldPos.getLevel().sendBlocks(new Player[]{player}, new Vector3[]{oldPos});
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        String name = event.getPlayer().getName();
        pos1Map.remove(name);
        pos2Map.remove(name);
        fakeBoxPosMap.remove(name);
        selectedRegion.remove(name);
    }

    // ==================== REGION LOGIC ====================

    private void claimRegion(Player player, String name) {
        name = name.toLowerCase().trim();
        if (regionsConfig.exists(name)) {
            player.sendMessage("§cA region with this name already exists!");
            return;
        }
        Position p1 = pos1Map.get(player.getName());
        Position p2 = pos2Map.get(player.getName());
        if (p1 == null || p2 == null) {
            player.sendMessage("§cUse WorldEdit //wand to select Pos1 and Pos2 first!");
            return;
        }
        if (!p1.getLevel().getFolderName().equals(p2.getLevel().getFolderName())) {
            player.sendMessage("§cPos1 and Pos2 must be in the same world!");
            return;
        }

        double minX = Math.min(p1.getX(), p2.getX());
        double maxX = Math.max(p1.getX(), p2.getX());
        double minY = Math.min(p1.getY(), p2.getY());
        double maxY = Math.max(p1.getY(), p2.getY());
        double minZ = Math.min(p1.getZ(), p2.getZ());
        double maxZ = Math.max(p1.getZ(), p2.getZ());

        regionsConfig.set(name + ".owner", player.getName());
        regionsConfig.set(name + ".world", p1.getLevel().getFolderName());
        regionsConfig.set(name + ".minX", minX);
        regionsConfig.set(name + ".maxX", maxX);
        regionsConfig.set(name + ".minY", minY);
        regionsConfig.set(name + ".maxY", maxY);
        regionsConfig.set(name + ".minZ", minZ);
        regionsConfig.set(name + ".maxZ", maxZ);
        regionsConfig.set(name + ".members", new ArrayList<String>());

        // Default Flags
        regionsConfig.set(name + ".flags.pvp", false);
        regionsConfig.set(name + ".flags.block-break", false);
        regionsConfig.set(name + ".flags.block-place", false);
        regionsConfig.set(name + ".flags.chest", false);
        regionsConfig.set(name + ".flags.interact", false);
        regionsConfig.set(name + ".flags.explosion", false);
        regionsConfig.set(name + ".flags.item-drop", true);
        regionsConfig.set(name + ".flags.item-pickup", true);
        regionsConfig.set(name + ".flags.mob-spawn", true);
        regionsConfig.set(name + ".flags.damage-animals", false);
        regionsConfig.set(name + ".flags.fall-damage", true);
        regionsConfig.set(name + ".flags.fire", false);

        regionsConfig.save();

        // Region create hone ke baad border lines hide karein
        hideSelectionBox(player);
        pos1Map.remove(player.getName());
        pos2Map.remove(player.getName());

        player.sendMessage("§aRegion §e" + name + " §acreated! Open §b/rg §ato edit flags.");
    }

    private void listRegions(Player player) {
        List<String> owned = new ArrayList<>();
        for (String key : regionsConfig.getKeys(false)) {
            if (player.getName().equalsIgnoreCase(regionsConfig.getString(key + ".owner"))) {
                owned.add(key);
            }
        }
        if (owned.isEmpty()) {
            player.sendMessage("§eYou don't own any regions yet.");
        } else {
            player.sendMessage("§aYour Regions: §e" + String.join(", ", owned));
        }
    }

    private void regionInfo(Player player) {
        String rg = getRegionAt(player.getLocation());
        if (rg == null) {
            player.sendMessage("§cYou are not standing inside any region.");
            return;
        }
        String owner = regionsConfig.getString(rg + ".owner", "Unknown");
        List<String> members = regionsConfig.getStringList(rg + ".members");
        boolean pvp = regionsConfig.getBoolean(rg + ".flags.pvp", false);
        boolean bBreak = regionsConfig.getBoolean(rg + ".flags.block-break", false);
        boolean bPlace = regionsConfig.getBoolean(rg + ".flags.block-place", false);

        player.sendMessage("§6=== Region Info: §e" + rg + " §6===");
        player.sendMessage("§fOwner: §a" + owner);
        player.sendMessage("§fMembers: §b" + (members.isEmpty() ? "None" : String.join(", ", members)));
        player.sendMessage("§fFlags: §ePvP=" + pvp + ", Break=" + bBreak + ", Place=" + bPlace);
    }

    private void deleteRegion(Player player, String name) {
        name = name.toLowerCase().trim();
        if (!regionsConfig.exists(name)) {
            player.sendMessage("§cRegion not found!");
            return;
        }
        String owner = regionsConfig.getString(name + ".owner", "");
        if (!player.isOp() && !player.getName().equalsIgnoreCase(owner)) {
            player.sendMessage("§cYou are not the owner of this region!");
            return;
        }
        regionsConfig.remove(name);
        regionsConfig.save();
        player.sendMessage("§cRegion §e" + name + " §chas been deleted.");
    }

    public String getRegionAt(Location loc) {
        String world = loc.getLevel().getFolderName();
        double x = loc.getFloorX();
        double y = loc.getFloorY();
        double z = loc.getFloorZ();

        for (String rg : regionsConfig.getKeys(false)) {
            if (!world.equals(regionsConfig.getString(rg + ".world"))) continue;
            double minX = regionsConfig.getDouble(rg + ".minX");
            double maxX = regionsConfig.getDouble(rg + ".maxX");
            double minY = regionsConfig.getDouble(rg + ".minY");
            double maxY = regionsConfig.getDouble(rg + ".maxY");
            double minZ = regionsConfig.getDouble(rg + ".minZ");
            double maxZ = regionsConfig.getDouble(rg + ".maxZ");

            if (x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ) {
                return rg;
            }
        }
        return null;
    }

    private boolean canBypass(Player player, String rg) {
        if (player.isOp()) return true;
        String owner = regionsConfig.getString(rg + ".owner", "");
        if (player.getName().equalsIgnoreCase(owner)) return true;
        for (String member : regionsConfig.getStringList(rg + ".members")) {
            if (player.getName().equalsIgnoreCase(member)) return true;
        }
        return false;
    }

    // ==================== ENGLISH FORM UI MENUS ====================

    public void openMainMenu(Player player) {
        FormWindowSimple form = new FormWindowSimple("Menu", "");

        form.addButton(new ElementButton("Region Management",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_TYPE_PATH, "textures/items/book_writable")));
        form.addButton(new ElementButton("Create Region",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_TYPE_PATH, "textures/items/campfire")));
        form.addButton(new ElementButton("My Regions",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_TYPE_PATH, "textures/items/book_normal")));
        form.addButton(new ElementButton("Current Region Info",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_TYPE_PATH, "textures/items/map_empty")));
        form.addButton(new ElementButton("Guide",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_TYPE_PATH, "textures/items/knowledge_book")));

        player.showFormWindow(form, 1001);
    }

    public void openManageSelect(Player player) {
        FormWindowSimple form = new FormWindowSimple("Region Management", "Select a region to manage:");
        int count = 0;
        for (String rgName : regionsConfig.getKeys(false)) {
            if (player.getName().equalsIgnoreCase(regionsConfig.getString(rgName + ".owner")) || player.isOp()) {
                form.addButton(new ElementButton(rgName));
                count++;
            }
        }
        if (count == 0) {
            form.setContent("§cYou don't have any regions yet. Create one first!");
            form.addButton(new ElementButton("Back"));
            player.showFormWindow(form, 1008);
            return;
        }
        player.showFormWindow(form, 1002);
    }

    public void openRegionOptions(Player player, String rgName) {
        selectedRegion.put(player.getName(), rgName);
        FormWindowSimple form = new FormWindowSimple("Manage: " + rgName, "Choose an option:");

        form.addButton(new ElementButton("Region Flags (PvP, Break, Place...)",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_TYPE_PATH, "textures/items/banner_pattern")));
        form.addButton(new ElementButton("Add Member",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_TYPE_PATH, "textures/items/emerald")));
        form.addButton(new ElementButton("Remove Member",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_TYPE_PATH, "textures/items/redstone_dust")));
        form.addButton(new ElementButton("Delete Region",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_TYPE_PATH, "textures/items/barrier")));

        player.showFormWindow(form, 1003);
    }

    public void openFlagsMenu(Player player, String rgName) {
        String path = rgName + ".flags.";
        FormWindowCustom form = new FormWindowCustom("Flags: " + rgName);

        form.addElement(new ElementToggle("PvP Mode (Allow Fighting)", regionsConfig.getBoolean(path + "pvp", false)));
        form.addElement(new ElementToggle("Block Break (Others)", regionsConfig.getBoolean(path + "block-break", false)));
        form.addElement(new ElementToggle("Block Place (Others)", regionsConfig.getBoolean(path + "block-place", false)));
        form.addElement(new ElementToggle("Chest & Container Access", regionsConfig.getBoolean(path + "chest", false)));
        form.addElement(new ElementToggle("Interact (Doors, Buttons, Levers)", regionsConfig.getBoolean(path + "interact", false)));
        form.addElement(new ElementToggle("Explosions (TNT & Creepers)", regionsConfig.getBoolean(path + "explosion", false)));
        form.addElement(new ElementToggle("Item Drop", regionsConfig.getBoolean(path + "item-drop", true)));
        form.addElement(new ElementToggle("Item Pickup", regionsConfig.getBoolean(path + "item-pickup", true)));
        form.addElement(new ElementToggle("Mob Spawning", regionsConfig.getBoolean(path + "mob-spawn", true)));
        form.addElement(new ElementToggle("Damage Animals", regionsConfig.getBoolean(path + "damage-animals", false)));
        form.addElement(new ElementToggle("Fall Damage", regionsConfig.getBoolean(path + "fall-damage", true)));
        form.addElement(new ElementToggle("Fire Spread & Burn", regionsConfig.getBoolean(path + "fire", false)));

        player.showFormWindow(form, 1004);
    }

    public void openCreateMenu(Player player) {
        FormWindowCustom form = new FormWindowCustom("Create Region");
        form.addElement(new ElementLabel("Select Pos1 & Pos2 with WorldEdit //wand first!"));
        form.addElement(new ElementInput("Region Name", "e.g. myhouse"));
        player.showFormWindow(form, 1005);
    }

    public void openMemberMenu(Player player, boolean isAdd) {
        FormWindowCustom form = new FormWindowCustom(isAdd ? "Add Member" : "Remove Member");
        form.addElement(new ElementInput("Player Name", "Enter exact player name..."));
        player.showFormWindow(form, isAdd ? 1006 : 1007);
    }

    public void openGuideMenu(Player player) {
        String guideText = "§eHow to protect your area:\n\n" +
                "§f1. Type §b//wand §fto get the WorldEdit Axe.\n" +
                "§f2. Select §aPos1 §f(Left-Click) and §aPos2 §f(Right-Click) — 3D border lines will appear.\n" +
                "§f3. Open §b/rg §f-> §aCreate Region§f.\n" +
                "§f4. Use §aRegion Management §fto toggle PvP, Block Break, Block Place, Chest, and other flags.";
        FormWindowSimple form = new FormWindowSimple("Region Guide", guideText);
        form.addButton(new ElementButton("Back to Menu"));
        player.showFormWindow(form, 1008);
    }

    @EventHandler
    public void onFormResponse(PlayerFormRespondedEvent event) {
        Player player = event.getPlayer();
        if (event.wasClosed() || event.getResponse() == null) return;

        int id = event.getFormID();

        if (id == 1001 && event.getResponse() instanceof FormResponseSimple) {
            int btn = ((FormResponseSimple) event.getResponse()).getClickedButtonId();
            switch (btn) {
                case 0: openManageSelect(player); break;
                case 1: openCreateMenu(player); break;
                case 2: listRegions(player); break;
                case 3: regionInfo(player); break;
                case 4: openGuideMenu(player); break;
            }
        } else if (id == 1002 && event.getResponse() instanceof FormResponseSimple) {
            String rgName = ((FormResponseSimple) event.getResponse()).getClickedButton().getText();
            openRegionOptions(player, rgName);
        } else if (id == 1003 && event.getResponse() instanceof FormResponseSimple) {
            String rgName = selectedRegion.get(player.getName());
            if (rgName == null) return;
            int btn = ((FormResponseSimple) event.getResponse()).getClickedButtonId();
            switch (btn) {
                case 0: openFlagsMenu(player, rgName); break;
                case 1: openMemberMenu(player, true); break;
                case 2: openMemberMenu(player, false); break;
                case 3: deleteRegion(player, rgName); break;
            }
        } else if (id == 1004 && event.getResponse() instanceof FormResponseCustom) {
            String rgName = selectedRegion.get(player.getName());
            if (rgName == null) return;

            FormResponseCustom res = (FormResponseCustom) event.getResponse();
            String path = rgName + ".flags.";

            regionsConfig.set(path + "pvp", res.getToggleResponse(0));
            regionsConfig.set(path + "block-break", res.getToggleResponse(1));
            regionsConfig.set(path + "block-place", res.getToggleResponse(2));
            regionsConfig.set(path + "chest", res.getToggleResponse(3));
            regionsConfig.set(path + "interact", res.getToggleResponse(4));
            regionsConfig.set(path + "explosion", res.getToggleResponse(5));
            regionsConfig.set(path + "item-drop", res.getToggleResponse(6));
            regionsConfig.set(path + "item-pickup", res.getToggleResponse(7));
            regionsConfig.set(path + "mob-spawn", res.getToggleResponse(8));
            regionsConfig.set(path + "damage-animals", res.getToggleResponse(9));
            regionsConfig.set(path + "fall-damage", res.getToggleResponse(10));
            regionsConfig.set(path + "fire", res.getToggleResponse(11));
            regionsConfig.save();

            player.sendMessage("§aAll flags saved for region §e" + rgName + "§a!");
        } else if (id == 1005 && event.getResponse() instanceof FormResponseCustom) {
            String name = ((FormResponseCustom) event.getResponse()).getInputResponse(1);
            if (name != null && !name.trim().isEmpty()) {
                claimRegion(player, name);
            }
        } else if (id == 1006 && event.getResponse() instanceof FormResponseCustom) {
            String rgName = selectedRegion.get(player.getName());
            String target = ((FormResponseCustom) event.getResponse()).getInputResponse(0);
            if (rgName != null && target != null && !target.trim().isEmpty()) {
                List<String> members = new ArrayList<>(regionsConfig.getStringList(rgName + ".members"));
                if (!members.contains(target.trim())) members.add(target.trim());
                regionsConfig.set(rgName + ".members", members);
                regionsConfig.save();
                player.sendMessage("§aAdded §e" + target.trim() + " §ato §e" + rgName);
            }
        } else if (id == 1007 && event.getResponse() instanceof FormResponseCustom) {
            String rgName = selectedRegion.get(player.getName());
            String target = ((FormResponseCustom) event.getResponse()).getInputResponse(0);
            if (rgName != null && target != null && !target.trim().isEmpty()) {
                List<String> members = new ArrayList<>(regionsConfig.getStringList(rgName + ".members"));
                members.remove(target.trim());
                regionsConfig.set(rgName + ".members", members);
                regionsConfig.save();
                player.sendMessage("§cRemoved §e" + target.trim() + " §cfrom §e" + rgName);
            }
        } else if (id == 1008) {
            openMainMenu(player);
        }
    }

    // ==================== WORLDEDIT //WAND SYNC & WORKING FLAGS ====================

    @EventHandler(priority = EventPriority.MONITOR)
    public void onBlockBreak(BlockBreakEvent event) {
        Player p = event.getPlayer();
        Block b = event.getBlock();

        if (p.getInventory().getItemInHand().getId() == Item.WOODEN_AXE) {
            pos1Map.put(p.getName(), b.getLocation());
            showSelectionBox(p);
            p.sendActionBar("§a[KrikRegion] Pos1: §e" + b.getFloorX() + ", " + b.getFloorY() + ", " + b.getFloorZ());
            return;
        }

        if (event.isCancelled()) return;
        String rg = getRegionAt(b.getLocation());
        if (rg == null || canBypass(p, rg)) return;

        if (!regionsConfig.getBoolean(rg + ".flags.block-break", false)) {
            event.setCancelled(true);
            p.sendActionBar("§cBlock Break is disabled in this region!");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        Player p = event.getPlayer();
        String rg = getRegionAt(event.getBlock().getLocation());
        if (rg == null || canBypass(p, rg)) return;

        if (!regionsConfig.getBoolean(rg + ".flags.block-place", false)) {
            event.setCancelled(true);
            p.sendActionBar("§cBlock Place is disabled in this region!");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInteract(PlayerInteractEvent event) {
        Player p = event.getPlayer();
        Block b = event.getBlock();
        if (b == null) return;

        if (p.getInventory().getItemInHand().getId() == Item.WOODEN_AXE) {
            if (event.getAction() == PlayerInteractEvent.Action.LEFT_CLICK_BLOCK) {
                pos1Map.put(p.getName(), b.getLocation());
                showSelectionBox(p);
                p.sendActionBar("§a[KrikRegion] Pos1: §e" + b.getFloorX() + ", " + b.getFloorY() + ", " + b.getFloorZ());
                return;
            } else if (event.getAction() == PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK) {
                pos2Map.put(p.getName(), b.getLocation());
                showSelectionBox(p);
                p.sendActionBar("§a[KrikRegion] Pos2: §e" + b.getFloorX() + ", " + b.getFloorY() + ", " + b.getFloorZ());
                return;
            }
        }

        if (event.isCancelled()) return;
        String rg = getRegionAt(b.getLocation());
        if (rg == null || canBypass(p, rg)) return;

        int id = b.getId();
        boolean isContainer = (id == Block.CHEST || id == Block.TRAPPED_CHEST || id == Block.ENDER_CHEST ||
                id == Block.FURNACE || id == Block.BURNING_FURNACE || id == Block.BARREL ||
                id == Block.HOPPER_BLOCK || id == Block.SHULKER_BOX || id == Block.UNDYED_SHULKER_BOX);

        if (isContainer) {
            if (!regionsConfig.getBoolean(rg + ".flags.chest", false)) {
                event.setCancelled(true);
                p.sendActionBar("§cChest access is disabled here!");
            }
        } else if (b.canBeActivated()) {
            if (!regionsConfig.getBoolean(rg + ".flags.interact", false)) {
                event.setCancelled(true);
                p.sendActionBar("§cInteraction is disabled here!");
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player)) return;
        Player damager = (Player) event.getDamager();
        String rg = getRegionAt(event.getEntity().getLocation());
        if (rg == null) return;

        if (event.getEntity() instanceof Player) {
            if (!regionsConfig.getBoolean(rg + ".flags.pvp", false)) {
                event.setCancelled(true);
                damager.sendActionBar("§cPvP is disabled in this region!");
            }
        } else if (event.getEntity() instanceof EntityAnimal && !canBypass(damager, rg)) {
            if (!regionsConfig.getBoolean(rg + ".flags.damage-animals", false)) {
                event.setCancelled(true);
                damager.sendActionBar("§cYou cannot hurt animals here!");
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFallDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player)) return;
        if (event.getCause() == EntityDamageEvent.DamageCause.FALL) {
            String rg = getRegionAt(event.getEntity().getLocation());
            if (rg != null && !regionsConfig.getBoolean(rg + ".flags.fall-damage", true)) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) {
        String rg = getRegionAt(event.getPosition());
        if (rg != null && !regionsConfig.getBoolean(rg + ".flags.explosion", false)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        Player p = event.getPlayer();
        String rg = getRegionAt(p.getLocation());
        if (rg != null && !canBypass(p, rg) && !regionsConfig.getBoolean(rg + ".flags.item-drop", true)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPickup(InventoryPickupItemEvent event) {
        if (event.getInventory().getHolder() instanceof Player) {
            Player p = (Player) event.getInventory().getHolder();
            String rg = getRegionAt(p.getLocation());
            if (rg != null && !canBypass(p, rg) && !regionsConfig.getBoolean(rg + ".flags.item-pickup", true)) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMobSpawn(EntitySpawnEvent event) {
        if (event.getEntity() instanceof Player) return;
        String rg = getRegionAt(event.getPosition());
        if (rg != null && !regionsConfig.getBoolean(rg + ".flags.mob-spawn", true)) {
            event.getEntity().close();
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFire(BlockBurnEvent event) {
        String rg = getRegionAt(event.getBlock().getLocation());
        if (rg != null && !regionsConfig.getBoolean(rg + ".flags.fire", false)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent event) {
        String rg = getRegionAt(event.getBlock().getLocation());
        if (rg != null && !regionsConfig.getBoolean(rg + ".flags.fire", false)) {
            event.setCancelled(true);
        }
    }
}
