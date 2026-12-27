package com.pisan.games;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.*;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class PisanGames extends JavaPlugin {
    private Preload preload;
    /** Istemci su an doku yukluyor mu (gecis bekletilsin mi)? */
    public boolean loadingPacks(java.util.UUID u) { return preload != null && preload.busy(u); }
    private ExarotonClient api;
    private Connector connector;
    private Auth auth;
    private LobbyDecor decor;
    private AddressBoard addressBoard;
    private final Map<String, GameServer> servers = new LinkedHashMap<>();
    /** sunucu anahtari -> son bilinen durum (menude gosterilir) */
    private final Map<String, ExarotonClient.ServerInfo> status = new ConcurrentHashMap<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        load();
        connector = new Connector(this);
        auth = new Auth(this);
        getServer().getPluginManager().registerEvents(auth, this);
        if (getConfig().getString("auth-secret", "").length() < 16) {
            byte[] b = new byte[32]; new java.security.SecureRandom().nextBytes(b);
            getConfig().set("auth-secret", java.util.HexFormat.of().formatHex(b));
            saveConfig();
            getLogger().warning("Yeni auth-secret uretildi; ayni degeri hedef sunucularin PisanHub ayarina koy.");
        }
        getServer().getPluginManager().registerEvents(new LobbyPack(this), this);
        getServer().getPluginManager().registerEvents(preload = new Preload(this), this);
        getServer().getPluginManager().registerEvents(new ConnLog(this), this);
        if (PackHttp.install(this)) {
            getLogger().info("Paket HTTP sunucusu oyun portunda hazir (plugins/PisanGames/packs/).");
            resolveSelfPackUrl(0);
        }
        decor = new LobbyDecor(this);
        LobbyListener listener = new LobbyListener(this);
        getServer().getPluginManager().registerEvents(listener, this);
        Bukkit.getScheduler().runTask(this, () -> {
            setupWorld();
            if (getConfig().getInt("lobby-version", 0) < LobbyBuilder.VERSION) {
                getLogger().info("Lobi yeni duzene gore yeniden kuruluyor (surum " + LobbyBuilder.VERSION + ").");
                new LobbyBuilder(this).build(spawn());
            }
            decor.setup(spawn());
        });
        Bukkit.getScheduler().runTaskTimer(this, () -> decor.tick(), 40L, 40L);
        Bukkit.getScheduler().runTaskTimerAsynchronously(this, this::refreshStatus, 20L, 20L * 15);
        if (!api.hasToken()) getLogger().warning("config.yml icinde exaroton-token ayarlanmamis!");
        if (getConfig().getBoolean("address-board", true)) {
            addressBoard = new AddressBoard(this, getConfig().getString("address-board-title", "§6§lPISAN GAMES"));
            addressBoard.start();
        }
    }

    @Override
    public void onDisable() {
        if (addressBoard != null) addressBoard.stop();
        if (decor != null) decor.clear();
        PackHttp.uninstall();
    }

    private void load() {
        reloadConfig();
        api = new ExarotonClient(getConfig().getString("exaroton-token", ""));
        servers.clear();
        ConfigurationSection sec = getConfig().getConfigurationSection("servers");
        if (sec != null) for (String k : sec.getKeys(false)) {
            ConfigurationSection s = sec.getConfigurationSection(k);
            Material icon = Material.matchMaterial(s.getString("icon", "COMPASS"));
            servers.put(k, new GameServer(k, s.getString("id"), s.getString("name", k),
                    icon == null ? Material.COMPASS : icon, s.getInt("slot", 13), s.getStringList("lore"),
                    s.getStringList("requires"), s.getString("arcade", ""), s.getString("group", ""), s.getStringList("sign")));
        }
    }

    private void setupWorld() {
        World w = spawn().getWorld();
        if (w == null) return;
        w.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, false);
        w.setGameRule(GameRule.DO_WEATHER_CYCLE, false);
        w.setGameRule(GameRule.DO_MOB_SPAWNING, false);
        w.setGameRule(GameRule.DO_FIRE_TICK, false);
        w.setGameRule(GameRule.ANNOUNCE_ADVANCEMENTS, false);
        w.setGameRule(GameRule.SHOW_DEATH_MESSAGES, false);
        w.setTime(6000);
        w.setStorm(false);
        w.setSpawnLocation(spawn());
        w.setDifficulty(Difficulty.PEACEFUL);
    }

    private void refreshStatus() {
        if (!api.hasToken()) return;
        for (GameServer gs : servers.values()) {
            try { status.put(gs.key(), api.get(gs.id())); }
            catch (Exception e) { /* gecici hata, sonraki turda tekrar */ }
        }
    }

    public ExarotonClient api() { return api; }
    public Connector connector() { return connector; }
    public Auth auth() { return auth; }
    public LobbyDecor decor() { return decor; }

    /** Oyun portundan sunulan lobi paketinin adresi (exaroton host:port her acilista degisebilir). */
    private volatile String selfPackUrl = "";
    public String selfPackUrl() { return selfPackUrl; }

    private void resolveSelfPackUrl(int attempt) {
        String id = getConfig().getString("resource-pack.self-server", "");
        String file = getConfig().getString("resource-pack.self-file", "PisanLobby.zip");
        String fixed = getConfig().getString("resource-pack.self-url", "");
        if (!fixed.isBlank()) { selfPackUrl = fixed; return; }
        if (id.isBlank() || !api.hasToken() || !new java.io.File(getDataFolder(), "packs/" + file).isFile()) return;
        Bukkit.getScheduler().runTaskLaterAsynchronously(this, () -> {
            try {
                ExarotonClient.ServerInfo si = api.get(id);
                if (si.host() != null && !si.host().isBlank() && si.port() > 0) {
                    selfPackUrl = "http://" + si.host() + ":" + si.port() + "/" + file;
                    getLogger().info("Lobi paketi oyun portundan: " + selfPackUrl);
                    return;
                }
            } catch (Exception e) { getLogger().warning("Paket adresi alinamadi: " + e.getMessage()); }
            if (attempt < 30) resolveSelfPackUrl(attempt + 1);
        }, attempt == 0 ? 40L : 200L);
    }
    public String secret() { return getConfig().getString("auth-secret", ""); }
    public String probeName() { return getConfig().getString("probe-name", "PisanTest"); }
    @SuppressWarnings("deprecation")
    public int protocol() { return Bukkit.getUnsafe().getProtocolVersion(); }
    public Collection<GameServer> servers() { return servers.values(); }
    public GameServer server(String key) { return servers.get(key); }
    /** Lobide kendi portali olan sunucular (bir grubun altinda olmayanlar). */
    public List<GameServer> topServers() { return servers.values().stream().filter(g -> !g.grouped()).toList(); }
    /** Bu portalin alt menusundeki sunucular. */
    public List<GameServer> children(String key) { return servers.values().stream().filter(g -> key.equals(g.group())).toList(); }

    /** Portal / menu secimi: alt oyunlari varsa alt menu acilir, yoksa dogrudan baglanir. */
    public void enter(Player p, GameServer gs) {
        if (children(gs.key()).isEmpty()) connector.connect(p, gs);
        else GameMenu.openGroup(this, p, gs);
    }
    public ExarotonClient.ServerInfo status(String key) { return status.get(key); }

    public Location spawn() {
        ConfigurationSection s = getConfig().getConfigurationSection("spawn");
        World w = Bukkit.getWorld(s == null ? "world" : s.getString("world", "world"));
        if (w == null) w = Bukkit.getWorlds().get(0);
        if (s == null) return new Location(w, 0.5, 151, 0.5);
        return new Location(w, s.getDouble("x"), s.getDouble("y"), s.getDouble("z"),
                (float) s.getDouble("yaw"), (float) s.getDouble("pitch"));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        String name = cmd.getName().toLowerCase(Locale.ROOT);
        if (name.equals("pisangames")) return admin(sender, args);
        if (!(sender instanceof Player p)) { sender.sendMessage("Sadece oyuncular."); return true; }
        if (name.equals("giris") || name.equals("kayit") || name.equals("sifredegistir")) { auth.command(p, name, args); return true; }
        if (!auth.isAuthed(p)) { p.sendMessage(Component.text("Önce giriş yap.", NamedTextColor.RED)); return true; }
        switch (name) {
            case "lobi" -> p.teleport(spawn());
            case "pvp", "skyblock", "sfleague", "strike", "bedwars", "skywars", "arcade" -> go(p, name);
            case "oyun" -> {
                if (args.length > 0) go(p, args[0].toLowerCase(Locale.ROOT));
                else GameMenu.open(this, p);
            }
        }
        return true;
    }

    private void go(Player p, String key) {
        GameServer gs = servers.get(key);
        if (gs == null) { p.sendMessage(Component.text("Boyle bir oyun yok. Secenekler: " + String.join(", ", servers.keySet()), NamedTextColor.RED)); return; }
        connector.connect(p, gs);
    }

    private boolean admin(CommandSender sender, String[] args) {
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "reload" -> { load(); decor.setup(spawn()); sender.sendMessage(Component.text("PisanGames yenilendi.", NamedTextColor.GREEN)); }
            case "setspawn" -> {
                if (!(sender instanceof Player p)) return true;
                Location l = p.getLocation();
                getConfig().set("spawn.world", l.getWorld().getName());
                getConfig().set("spawn.x", l.getX()); getConfig().set("spawn.y", l.getY()); getConfig().set("spawn.z", l.getZ());
                getConfig().set("spawn.yaw", (double) l.getYaw()); getConfig().set("spawn.pitch", (double) l.getPitch());
                saveConfig();
                l.getWorld().setSpawnLocation(l);
                sender.sendMessage(Component.text("Lobi spawn ayarlandi.", NamedTextColor.GREEN));
            }
            case "rebuild" -> {
                new LobbyBuilder(this).build(spawn());
                decor.setup(spawn());
                sender.sendMessage(Component.text("Lobi yeniden kuruldu.", NamedTextColor.GREEN));
            }
            default -> sender.sendMessage(Component.text("/pisangames reload | setspawn | rebuild", NamedTextColor.YELLOW)
                    .decoration(TextDecoration.ITALIC, false));
        }
        return true;
    }
}
