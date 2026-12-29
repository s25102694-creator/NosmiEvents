package ru.nosmiworld.nosmievents;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Barrel;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
import org.bukkit.block.data.Levelled;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class NosmiEvents extends JavaPlugin implements CommandExecutor, TabCompleter, Listener {

    private Economy econ;
    private File cooldownFile;
    private YamlConfiguration cooldownCfg;

    private static final long AUTO_INTERVAL_SEC = 30 * 60L;
    private static final long PLAYER_COOLDOWN_MS = 3L * 24 * 60 * 60 * 1000;
    private static final String HOLO_TAG = "nosmievents_holo";

    private long secondsUntilNext = AUTO_INTERVAL_SEC;
    private ActiveEvent currentEvent = null;
    private BossBar bossBar;

    public enum EventType {
        BARREL("barrel", "&#FF5500&lБочка-убийца"),
        MYSTIC("mystic", "&#AA00FF&lСундук мистики");

        public final String id;
        public final String displayName;

        EventType(String id, String displayName) {
            this.id = id;
            this.displayName = displayName;
        }

        public static EventType fromString(String s) {
            for (EventType t : values()) {
                if (t.id.equalsIgnoreCase(s)) return t;
            }
            return null;
        }
    }

    public enum Rarity {
        GOVNO("govno", "&#8B4513&lГовно", BarColor.WHITE, 180, 150, 400),
        SREDNYACHOK("srednyachok", "&#FFD700&lСреднячок", BarColor.YELLOW, 240, 400, 1200),
        TOPCHIK("topchik", "&#FF2A2A&lТопчик", BarColor.RED, 300, 1000, 3500);

        public final String id;
        public final String displayName;
        public final BarColor barColor;
        public final int durationSec;
        public final int minMoneyTick;
        public final int maxMoneyTick;

        Rarity(String id, String displayName, BarColor barColor, int durationSec, int minMoneyTick, int maxMoneyTick) {
            this.id = id;
            this.displayName = displayName;
            this.barColor = barColor;
            this.durationSec = durationSec;
            this.minMoneyTick = minMoneyTick;
            this.maxMoneyTick = maxMoneyTick;
        }

        public static Rarity fromString(String s) {
            for (Rarity r : values()) {
                if (r.id.equalsIgnoreCase(s)) return r;
            }
            return null;
        }
    }

    private static class ActiveEvent {
        final EventType type;
        final Rarity rarity;
        final Location center;
        final Location holoLoc;
        final List<BlockState> savedBlocks = new ArrayList<>();
        final List<Location> containerLocs = new ArrayList<>();
        final Queue<ItemStack> pendingLoot = new LinkedList<>();
        UUID hologramId;
        int timeLeft;
        int maxTime;
        boolean opened = false;
        int cleanupTimer = 180;

        ActiveEvent(EventType type, Rarity rarity, Location center, Location holoLoc) {
            this.type = type;
            this.rarity = rarity;
            this.center = center;
            this.holoLoc = holoLoc;
            this.timeLeft = rarity.durationSec;
            this.maxTime = rarity.durationSec;
        }
    }

    @Override
    public void onEnable() {
        if (!setupEconomy()) {
            getLogger().severe("Vault или экономика не найдены! Отключение плагина...");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        cooldownFile = new File(getDataFolder(), "cooldowns.yml");
        if (!cooldownFile.exists()) {
            getDataFolder().mkdirs();
            try {
                cooldownFile.createNewFile();
            } catch (IOException ignored) {
            }
        }
        cooldownCfg = YamlConfiguration.loadConfiguration(cooldownFile);
        if (getCommand("event") != null) {
            getCommand("event").setExecutor(this);
            getCommand("event").setTabCompleter(this);
        }
        Bukkit.getPluginManager().registerEvents(this, this);
        startMainLoop();
    }

    @Override
    public void onDisable() {
        if (currentEvent != null) {
            endCurrentEvent(true);
        }
    }

    private boolean setupEconomy() {
        if (getServer().getPluginManager().getPlugin("Vault") == null) return false;
        RegisteredServiceProvider<Economy> rsp = getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp == null) return false;
        econ = rsp.getProvider();
        return econ != null;
    }

    private void startMainLoop() {
        new BukkitRunnable() {
            @Override
            public void run() {
                if (currentEvent != null) {
                    tickActiveEvent();
                    return;
                }
                secondsUntilNext--;
                if (secondsUntilNext == 300 || secondsUntilNext == 60) {
                    Bukkit.broadcastMessage(color("&#FF6A00&l[Ивенты] &fСлучайный ивент появится через &#FFD700" + formatTime(secondsUntilNext) + "&f!"));
                }
                if (secondsUntilNext <= 0) {
                    secondsUntilNext = AUTO_INTERVAL_SEC;
                    EventType randType = EventType.values()[ThreadLocalRandom.current().nextInt(EventType.values().length)];
                    int roll = ThreadLocalRandom.current().nextInt(100);
                    Rarity randRarity = roll < 45 ? Rarity.GOVNO : (roll < 80 ? Rarity.SREDNYACHOK : Rarity.TOPCHIK);
                    spawnEvent(randType, randRarity);
                }
            }
        }.runTaskTimer(this, 20L, 20L);
    }

    private void tickActiveEvent() {
        ActiveEvent ev = currentEvent;
        World w = ev.center.getWorld();
        if (w == null) return;

        for (Player p : Bukkit.getOnlinePlayers()) {
            if (bossBar != null && !bossBar.getPlayers().contains(p)) {
                bossBar.addPlayer(p);
            }
        }

        if (!ev.opened) {
            ev.timeLeft--;

            if (ev.type == EventType.BARREL) {
                for (int deg = 0; deg < 360; deg += 15) {
                    double rad = Math.toRadians(deg);
                    Location pLoc = ev.center.clone().add(Math.cos(rad) * 10.0, 0.5, Math.sin(rad) * 10.0);
                    w.spawnParticle(Particle.SOUL_FIRE_FLAME, pLoc, 1, 0, 0, 0, 0);
                }

                if (ev.timeLeft % 5 == 0 && ev.timeLeft > 0) {
                    double progressMult = 1.0 + (1.0 - ((double) ev.timeLeft / ev.maxTime));
                    for (Player p : w.getPlayers()) {
                        if (p.getLocation().distanceSquared(ev.center) <= 100.0 && p.getGameMode() == GameMode.SURVIVAL) {
                            double raw = ThreadLocalRandom.current().nextDouble(ev.rarity.minMoneyTick, ev.rarity.maxMoneyTick) * progressMult;
                            double amount = Math.round(raw);
                            econ.depositPlayer(p, amount);
                            p.sendActionBar(color("&#55FF55+ " + (int) amount + "$ &7(Зона Бочки-убийцы)"));
                            p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.5f, 1.5f);
                        }
                    }
                }

                if (ev.timeLeft % 15 == 0 && ev.timeLeft > 0) {
                    w.strikeLightningEffect(ev.center.clone().add(0, 3, 0));
                }
            } else {
                w.spawnParticle(Particle.PORTAL, ev.center.clone().add(0.5, 1.2, 0.5), 25, 0.7, 0.7, 0.7, 0.2);
            }

            double prog = Math.max(0.0, Math.min(1.0, (double) ev.timeLeft / ev.maxTime));
            if (bossBar != null) {
                bossBar.setProgress(prog);
                bossBar.setTitle(color(ev.type.displayName + " &7[" + ev.rarity.displayName + "&7] &f| Коорд: &#FFD700"
                        + ev.center.getBlockX() + " " + ev.center.getBlockY() + " " + ev.center.getBlockZ()
                        + " &f| До открытия: &#55FF55" + formatTime(ev.timeLeft)));
            }

            updateHologram(ev, false);

            if (ev.timeLeft <= 0) {
                openEventLoot(ev);
            }
        } else {
            ev.cleanupTimer--;

            // Постепенный спавн лута каждую секунду (1-2 предмета в сек, как на FunTime)
            if (!ev.pendingLoot.isEmpty()) {
                int perSec = ThreadLocalRandom.current().nextInt(1, 3);
                for (int i = 0; i < perSec && !ev.pendingLoot.isEmpty(); i++) {
                    insertSingleItem(ev, ev.pendingLoot.poll());
                }
                w.playSound(ev.center, Sound.ENTITY_ITEM_PICKUP, 0.45f, 1.4f);
                w.spawnParticle(Particle.HAPPY_VILLAGER, ev.center.clone().add(0.5, 2.0, 0.5), 8, 0.6, 0.8, 0.6, 0.05);
            }

            if (bossBar != null) {
                bossBar.setProgress(Math.max(0.0, (double) ev.cleanupTimer / 180.0));
                bossBar.setTitle(color(ev.type.displayName + " &a&lОТКРЫТ! &fКоорд: &#FFD700"
                        + ev.center.getBlockX() + " " + ev.center.getBlockY() + " " + ev.center.getBlockZ()
                        + " &7(Исчезнет через " + formatTime(ev.cleanupTimer) + ")"));
            }

            updateHologram(ev, true);

            if (ev.cleanupTimer <= 0) {
                endCurrentEvent(false);
            }
        }
    }

    private void openEventLoot(ActiveEvent ev) {
        ev.opened = true;
        World w = ev.center.getWorld();
        if (w != null) {
            w.strikeLightningEffect(ev.center.clone().add(0, 2, 0));
            w.playSound(ev.center, Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.5f, 1.0f);
            w.spawnParticle(Particle.TOTEM_OF_UNDYING, ev.center.clone().add(0.5, 2.0, 0.5), 100, 1.5, 1.5, 1.5, 0.3);
        }

        List<ItemStack> lootPool = NShopLootBridge.generateLoot(ev.rarity);
        ev.pendingLoot.clear();
        ev.pendingLoot.addAll(lootPool);

        // Сразу кладём стартовую волну (6 предметов), остальное доспавнится каждую секунду
        for (int i = 0; i < 6 && !ev.pendingLoot.isEmpty(); i++) {
            insertSingleItem(ev, ev.pendingLoot.poll());
        }

        updateHologram(ev, true);

        Bukkit.broadcastMessage("");
        Bukkit.broadcastMessage(color("&#FF6A00╔══════════════════════════════════════════╗"));
        Bukkit.broadcastMessage(color("  " + ev.type.displayName + " &7[" + ev.rarity.displayName + "&7] &#55FF55&lОТКРЫТ!"));
        Bukkit.broadcastMessage(color("  &fРесурсы начали появляться внутри! Координаты:"));
        Bukkit.broadcastMessage(color("  &#FFD700X: " + ev.center.getBlockX() + "  Y: " + ev.center.getBlockY() + "  Z: " + ev.center.getBlockZ()));
        Bukkit.broadcastMessage(color("&#FF6A00╚══════════════════════════════════════════╝"));
        Bukkit.broadcastMessage("");
    }

    private void insertSingleItem(ActiveEvent ev, ItemStack item) {
        if (item == null || ev.containerLocs.isEmpty()) return;
        Location cLoc = ev.containerLocs.get(ThreadLocalRandom.current().nextInt(ev.containerLocs.size()));
        BlockState state = cLoc.getBlock().getState();
        Inventory inv = null;
        if (state instanceof Barrel b) {
            inv = b.getInventory();
        } else if (state instanceof Chest c) {
            inv = c.getInventory();
        }
        if (inv == null) return;

        List<Integer> emptySlots = new ArrayList<>();
        for (int s = 0; s < inv.getSize(); s++) {
            ItemStack cur = inv.getItem(s);
            if (cur == null || cur.getType().isAir()) {
                emptySlots.add(s);
            }
        }
        if (!emptySlots.isEmpty()) {
            int chosen = emptySlots.get(ThreadLocalRandom.current().nextInt(emptySlots.size()));
            inv.setItem(chosen, item);
        } else {
            inv.addItem(item);
        }
    }

    public boolean spawnEvent(EventType type, Rarity rarity) {
        if (currentEvent != null) return false;
        World world = Bukkit.getWorld("world");
        if (world == null) world = Bukkit.getWorlds().get(0);

        Location loc = findSafeLocation(world);
        Location holoLoc = loc.clone().add(0.5, type == EventType.BARREL ? 4.3 : 2.3, 0.5);
        ActiveEvent ev = new ActiveEvent(type, rarity, loc, holoLoc);
        currentEvent = ev;

        if (type == EventType.BARREL) {
            buildKillerBarrel(ev);
        } else {
            buildMysticChest(ev);
        }

        getOrCreateHologram(ev);
        updateHologram(ev, false);

        bossBar = Bukkit.createBossBar(color(type.displayName), rarity.barColor, BarStyle.SEGMENTED_10);
        for (Player p : Bukkit.getOnlinePlayers()) {
            bossBar.addPlayer(p);
            p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.7f, 1.2f);
        }

        Bukkit.broadcastMessage("");
        Bukkit.broadcastMessage(color("&#FF6A00╔══════════════════════════════════════════╗"));
        Bukkit.broadcastMessage(color("  &fНа сервере появился ивент: " + type.displayName));
        Bukkit.broadcastMessage(color("  &fРедкость лута: " + rarity.displayName));
        Bukkit.broadcastMessage(color("  &fКоординаты: &#FFD700X: " + loc.getBlockX() + "  Y: " + loc.getBlockY() + "  Z: " + loc.getBlockZ()));
        Bukkit.broadcastMessage(color("  &fОткрытие через: &#55FF55" + formatTime(rarity.durationSec)));
        Bukkit.broadcastMessage(color("&#FF6A00╚══════════════════════════════════════════╝"));
        Bukkit.broadcastMessage("");
        return true;
    }

    private void buildKillerBarrel(ActiveEvent ev) {
        Location c = ev.center;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                setAndSave(ev, c.clone().add(dx, 0, dz), Material.DARK_PRISMARINE);
                if (Math.abs(dx) == 2 || Math.abs(dz) == 2) {
                    Material borderMat = (Math.abs(dx) == 2 && Math.abs(dz) == 2)
                            ? Material.CHISELED_SANDSTONE
                            : Material.PRISMARINE_BRICKS;
                    setAndSave(ev, c.clone().add(dx, 1, dz), borderMat);
                } else if (dx != 0 || dz != 0) {
                    Block waterBlock = setAndSave(ev, c.clone().add(dx, 1, dz), Material.WATER);
                    if (waterBlock.getBlockData() instanceof Levelled lvl) {
                        lvl.setLevel(0);
                        waterBlock.setBlockData(lvl);
                    }
                }
            }
        }
        for (int dy = 1; dy <= 3; dy++) {
            Location bLoc = c.clone().add(0, dy, 0);
            setAndSave(ev, bLoc, Material.BARREL);
            ev.containerLocs.add(bLoc);
        }
    }

    private void buildMysticChest(ActiveEvent ev) {
        Location c = ev.center;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                Material mat = (dx == 0 && dz == 0) ? Material.CRYING_OBSIDIAN : Material.OBSIDIAN;
                setAndSave(ev, c.clone().add(dx, 0, dz), mat);
            }
        }
        Location chestLoc = c.clone().add(0, 1, 0);
        setAndSave(ev, chestLoc, Material.CHEST);
        ev.containerLocs.add(chestLoc);
    }

    private Block setAndSave(ActiveEvent ev, Location loc, Material mat) {
        Block b = loc.getBlock();
        ev.savedBlocks.add(b.getState());
        b.setType(mat, false);
        return b;
    }

    private void endCurrentEvent(boolean silent) {
        if (currentEvent == null) return;
        ActiveEvent ev = currentEvent;

        removeHologram(ev);

        if (bossBar != null) {
            bossBar.removeAll();
            bossBar = null;
        }

        for (Player p : Bukkit.getOnlinePlayers()) {
            Location topLoc = p.getOpenInventory().getTopInventory().getLocation();
            if (topLoc != null && ev.containerLocs.contains(topLoc)) {
                p.closeInventory();
            }
        }

        Collections.reverse(ev.savedBlocks);
        for (BlockState state : ev.savedBlocks) {
            state.update(true, false);
        }

        currentEvent = null;
        if (!silent) {
            Bukkit.broadcastMessage(color("&#FF6A00&l[Ивенты] &7Ивент завершился и исчез. Следующий через &#FFD70030 мин."));
        }
    }

    private TextDisplay getOrCreateHologram(ActiveEvent ev) {
        World w = ev.holoLoc.getWorld();
        if (w == null) return null;
        if (!w.isChunkLoaded(ev.holoLoc.getBlockX() >> 4, ev.holoLoc.getBlockZ() >> 4)) return null;

        if (ev.hologramId != null) {
            Entity ent = Bukkit.getEntity(ev.hologramId);
            if (ent instanceof TextDisplay td && !td.isDead()) {
                return td;
            }
        }

        for (Entity nearby : w.getNearbyEntities(ev.holoLoc, 4, 4, 4)) {
            if (nearby instanceof TextDisplay td && td.getScoreboardTags().contains(HOLO_TAG)) {
                ev.hologramId = td.getUniqueId();
                return td;
            }
        }

        TextDisplay td = (TextDisplay) w.spawnEntity(ev.holoLoc, EntityType.TEXT_DISPLAY);
        td.setBillboard(Display.Billboard.CENTER);
        td.setSeeThrough(true);
        td.setShadowed(true);
        td.addScoreboardTag(HOLO_TAG);
        ev.hologramId = td.getUniqueId();
        return td;
    }

    private void removeHologram(ActiveEvent ev) {
        if (ev.hologramId != null) {
            Entity ent = Bukkit.getEntity(ev.hologramId);
            if (ent != null) ent.remove();
        }
        World w = ev.holoLoc.getWorld();
        if (w != null) {
            for (Entity nearby : w.getNearbyEntities(ev.holoLoc, 10, 10, 10)) {
                if (nearby instanceof TextDisplay td && td.getScoreboardTags().contains(HOLO_TAG)) {
                    td.remove();
                }
            }
        }
    }

    private void updateHologram(ActiveEvent ev, boolean opened) {
        TextDisplay td = getOrCreateHologram(ev);
        if (td == null || td.isDead()) return;

        String status = opened
                ? "&#55FF55&lОТКРЫТ! &fИсчезнет через: &#FFD700" + formatTime(ev.cleanupTimer)
                : "&fДо открытия: &#FFD700" + formatTime(ev.timeLeft);
        String extra = (ev.type == EventType.BARREL && !opened)
                ? "\n&#55FFFFСтойте рядом (10м) для получения $!"
                : "";
        td.setText(color(ev.type.displayName + "\n&7Редкость: " + ev.rarity.displayName + "\n" + status + extra));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onContainerInteract(PlayerInteractEvent e) {
        if (currentEvent == null) return;
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Block clicked = e.getClickedBlock();
        if (clicked == null) return;

        Location loc = clicked.getLocation();
        if (!currentEvent.containerLocs.contains(loc)) return;

        if (!currentEvent.opened) {
            e.setCancelled(true);
            Player p = e.getPlayer();
            String msg = color("&#FF6A00&l[Ивенты] &cИвент ещё заперт! Дождитесь открытия (осталось &#FFD700"
                    + formatTime(currentEvent.timeLeft) + "&c).");
            p.sendMessage(msg);
            p.sendActionBar(color("&c✖ Заперто! Откроется через &#FFD700" + formatTime(currentEvent.timeLeft)));
            p.playSound(loc, Sound.BLOCK_CHEST_LOCKED, 0.8f, 1.0f);
        }
    }

    private Location findSafeLocation(World world) {
        for (int attempt = 0; attempt < 40; attempt++) {
            int x = ThreadLocalRandom.current().nextInt(-1500, 1500);
            int z = ThreadLocalRandom.current().nextInt(-1500, 1500);
            int y = world.getHighestBlockYAt(x, z);
            Block highest = world.getBlockAt(x, y, z);
            if (!highest.isLiquid() && y > 55 && y < 220) {
                return new Location(world, x, y + 1, z);
            }
        }
        return new Location(world, 0, world.getHighestBlockYAt(0, 0) + 1, 0);
    }

    @EventHandler
    public void onBreak(BlockBreakEvent e) {
        if (isEventBlock(e.getBlock().getLocation())) {
            e.setCancelled(true);
            e.getPlayer().sendMessage(color("&cНельзя ломать блоки активного ивента!"));
        }
    }

    @EventHandler
    public void onExplode(EntityExplodeEvent e) {
        e.blockList().removeIf(b -> isEventBlock(b.getLocation()));
    }

    @EventHandler
    public void onBlockExplode(BlockExplodeEvent e) {
        e.blockList().removeIf(b -> isEventBlock(b.getLocation()));
    }

    private boolean isEventBlock(Location loc) {
        if (currentEvent == null) return false;
        for (BlockState bs : currentEvent.savedBlocks) {
            if (bs.getLocation().equals(loc)) return true;
        }
        return false;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (args.length == 0) {
            sender.sendMessage(color("&#FF6A00&lNosmiEvents &8| &fПомощь:"));
            sender.sendMessage(color("&e/event delay &7— узнать время до следующего ивента"));
            sender.sendMessage(color("&e/event start <barrel|mystic> <govno|srednyachok|topchik> &7— запустить ивент"));
            return true;
        }

        if (args[0].equalsIgnoreCase("delay")) {
            if (currentEvent != null) {
                sender.sendMessage(color("&#FF6A00&l[Ивенты] &fСейчас идёт " + currentEvent.type.displayName
                        + " &7[" + currentEvent.rarity.displayName + "&7] &fна &#FFD700"
                        + currentEvent.center.getBlockX() + " " + currentEvent.center.getBlockY() + " " + currentEvent.center.getBlockZ()));
            } else {
                sender.sendMessage(color("&#FF6A00&l[Ивенты] &fДо следующего случайного ивента осталось: &#55FF55" + formatTime(secondsUntilNext)));
            }
            return true;
        }

        if (args[0].equalsIgnoreCase("start")) {
            if (!sender.hasPermission("nosmievents.start.use")) {
                sender.sendMessage(color("&cУ вас нет прав на запуск ивентов!"));
                return true;
            }
            if (args.length < 3) {
                sender.sendMessage(color("&cИспользование: /event start <barrel|mystic> <govno|srednyachok|topchik>"));
                return true;
            }
            EventType type = EventType.fromString(args[1]);
            Rarity rarity = Rarity.fromString(args[2]);
            if (type == null || rarity == null) {
                sender.sendMessage(color("&cНеверный тип ивента или редкость! Доступно: barrel/mystic и govno/srednyachok/topchik"));
                return true;
            }
            if (!sender.hasPermission("nosmievents.start.rarity." + rarity.id)) {
                sender.sendMessage(color("&cВаш донат не позволяет запускать ивент редкости " + rarity.displayName + "&c!"));
                return true;
            }
            if (currentEvent != null) {
                sender.sendMessage(color("&cСейчас уже активен другой ивент! Дождитесь его окончания."));
                return true;
            }

            if (sender instanceof Player p && !p.isOp() && !p.hasPermission("nosmievents.bypass.cooldown")) {
                long lastUsed = cooldownCfg.getLong("players." + p.getUniqueId(), 0L);
                long now = System.currentTimeMillis();
                if (now - lastUsed < PLAYER_COOLDOWN_MS) {
                    long remSec = (PLAYER_COOLDOWN_MS - (now - lastUsed)) / 1000L;
                    sender.sendMessage(color("&cВы уже запускали ивент! Повторный запуск будет доступен через &#FFD700" + formatDurationLong(remSec)));
                    return true;
                }
                cooldownCfg.set("players." + p.getUniqueId(), now);
                try {
                    cooldownCfg.save(cooldownFile);
                } catch (IOException ignored) {
                }
            }

            secondsUntilNext = AUTO_INTERVAL_SEC;
            spawnEvent(type, rarity);
            sender.sendMessage(color("&#55FF55✔ Вы успешно запустили ивент " + type.displayName + " &a[" + rarity.displayName + "&a]!"));
            return true;
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        if (args.length == 1) return List.of("delay", "start");
        if (args.length == 2 && args[0].equalsIgnoreCase("start")) return List.of("barrel", "mystic");
        if (args.length == 3 && args[0].equalsIgnoreCase("start")) {
            List<String> list = new ArrayList<>();
            for (Rarity r : Rarity.values()) {
                if (sender.hasPermission("nosmievents.start.rarity." + r.id)) {
                    list.add(r.id);
                }
            }
            return list;
        }
        return List.of();
    }

    private String formatTime(long totalSec) {
        long m = totalSec / 60;
        long s = totalSec % 60;
        return String.format("%02d:%02d", m, s);
    }

    private String formatDurationLong(long totalSec) {
        long days = totalSec / 86400;
        long hours = (totalSec % 86400) / 3600;
        long mins = (totalSec % 3600) / 60;
        return days + " дн. " + hours + " ч. " + mins + " мин.";
    }

    private static final Pattern HEX_PATTERN = Pattern.compile("&#([A-Fa-f0-9]{6})");

    public static String color(String text) {
        Matcher matcher = HEX_PATTERN.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            String hex = matcher.group(1);
            StringBuilder rep = new StringBuilder("§x");
            for (char c : hex.toCharArray()) {
                rep.append('§').append(c);
            }
            matcher.appendReplacement(sb, rep.toString());
        }
        matcher.appendTail(sb);
        return ChatColor.translateAlternateColorCodes('&', sb.toString());
    }
}
