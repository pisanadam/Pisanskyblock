package com.pisan.core;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * SMP evleri (/sethome /home /delhome /homes), oyuncuya isinlanma (/tpa /tpahere /tpkabul /tpred)
 * ve rastgele isinlanma (/rtp). Isinlanmadan once 3 sn bekleme (hareket / hasar iptal eder).
 */
public final class HomeManager implements Listener, CommandExecutor, TabCompleter {

    private record Req(UUID from, boolean here, long time) { }

    private final PisanCore plugin;
    private final File file;
    private final Map<UUID, Map<String, Location>> homes = new HashMap<>();
    private final Map<UUID, Req> tpa = new HashMap<>();             // hedef -> istek
    private final Map<UUID, Integer> warmups = new HashMap<>();      // oyuncu -> gorev id
    private final Map<UUID, Location> warmFrom = new HashMap<>();
    private final Map<UUID, Long> rtpCd = new HashMap<>();

    public HomeManager(PisanCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "homes.yml");
    }

    private String pre() { return PisanCore.color(plugin.getConfig().getString("messages.prefix", "")); }
    private SmpManager smp() { return plugin.smp(); }
    private boolean inSmp(Player p) { return smp() != null && smp().isSmp(p.getWorld()); }

    // ======================= kayit =======================
    public void load() {
        homes.clear();
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        for (String u : y.getKeys(false)) {
            ConfigurationSection s = y.getConfigurationSection(u);
            Map<String, Location> m = new LinkedHashMap<>();
            for (String n : s.getKeys(false)) { Location l = Util.readLoc(s, n); if (l != null) m.put(n, l); }
            homes.put(UUID.fromString(u), m);
        }
    }

    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (var e : homes.entrySet()) for (var h : e.getValue().entrySet()) Util.writeLoc(y, e.getKey() + "." + h.getKey(), h.getValue());
        try { plugin.getDataFolder().mkdirs(); y.save(file); } catch (IOException ex) { plugin.getLogger().severe("homes.yml: " + ex.getMessage()); }
    }

    /** SMP ana dunyasindaki tum evler: sahip -> konumlar (krallik bolge alma kontrolu icin). */
    public Map<UUID, Collection<Location>> all() {
        Map<UUID, Collection<Location>> r = new HashMap<>();
        homes.forEach((id, m) -> r.put(id, m.values()));
        return r;
    }

    private Map<String, Location> of(UUID id) { return homes.computeIfAbsent(id, k -> new LinkedHashMap<>()); }

    // ======================= bekleme + isinlanma =======================
    void warmup(Player p, String what, java.util.function.Supplier<Location> target) {
        if (plugin.combat() != null && plugin.combat().inCombat(p)) { p.sendMessage(pre() + "§cSavaştayken ışınlanamazsın."); return; }
        cancelWarmup(p, null);
        int secs = plugin.getConfig().getInt("homes.warmup-seconds", 3);
        if (secs <= 0 || p.hasPermission("pisancore.admin")) { go(p, what, target.get()); return; }
        p.sendMessage(pre() + "§7" + what + " §7için §f" + secs + " sn §7kıpırdama...");
        warmFrom.put(p.getUniqueId(), p.getLocation());
        int id = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            warmups.remove(p.getUniqueId()); warmFrom.remove(p.getUniqueId());
            if (!p.isOnline()) return;
            go(p, what, target.get());
        }, secs * 20L).getTaskId();
        warmups.put(p.getUniqueId(), id);
    }

    private void go(Player p, String what, Location to) {
        if (to == null) { p.sendMessage(pre() + "§cHedef bulunamadı."); return; }
        p.setFallDistance(0);
        p.teleportAsync(to).thenAccept(ok -> { if (ok) p.sendMessage(pre() + "§a" + what + " §aışınlandın."); });
    }

    private void cancelWarmup(Player p, String why) {
        Integer id = warmups.remove(p.getUniqueId());
        warmFrom.remove(p.getUniqueId());
        if (id != null) { Bukkit.getScheduler().cancelTask(id); if (why != null) p.sendMessage(pre() + "§cIşınlanma iptal: " + why); }
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        Location f = warmFrom.get(e.getPlayer().getUniqueId());
        if (f == null || !f.getWorld().equals(e.getTo().getWorld())) return;
        if (f.distanceSquared(e.getTo()) > 0.25) cancelWarmup(e.getPlayer(), "hareket ettin.");
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) { if (e.getEntity() instanceof Player p && warmups.containsKey(p.getUniqueId())) cancelWarmup(p, "hasar aldın."); }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { cancelWarmup(e.getPlayer(), null); tpa.remove(e.getPlayer().getUniqueId()); }

    // ======================= rtp =======================
    private void rtp(Player p) {
        World w = smp() == null ? null : smp().world();
        if (w == null) { p.sendMessage(pre() + "§cSMP dünyası yok."); return; }
        long cd = plugin.getConfig().getLong("homes.rtp-cooldown-seconds", 300) * 1000;
        long until = rtpCd.getOrDefault(p.getUniqueId(), 0L);
        if (until > System.currentTimeMillis() && !p.hasPermission("pisancore.admin")) {
            p.sendMessage(pre() + "§c/rtp için §f" + Util.time((until - System.currentTimeMillis()) / 1000) + " §cbeklemelisin."); return;
        }
        if (plugin.combat() != null && plugin.combat().inCombat(p)) { p.sendMessage(pre() + "§cSavaştayken ışınlanamazsın."); return; }
        p.sendMessage(pre() + "§7Güvenli bir yer aranıyor...");
        findSafe(w, p, 0);
    }

    private void findSafe(World w, Player p, int tries) {
        if (tries >= 12 || !p.isOnline()) { if (p.isOnline()) p.sendMessage(pre() + "§cGüvenli yer bulunamadı, tekrar dene."); return; }
        double half = w.getWorldBorder().getSize() / 2.0 - 200;
        int min = plugin.getConfig().getInt("homes.rtp-min-distance", 500);
        ThreadLocalRandom r = ThreadLocalRandom.current();
        int x, z;
        do { x = (int) (r.nextDouble(-half, half)); z = (int) (r.nextDouble(-half, half)); } while (Math.abs(x) < min && Math.abs(z) < min);
        if (plugin.bossLands() != null && plugin.bossLands().isLand(new Location(w, x, 0, z))) { findSafe(w, p, tries); return; }
        final int fx = x, fz = z;
        w.getChunkAtAsync(fx >> 4, fz >> 4).thenAccept(ch -> {
            Block top = w.getHighestBlockAt(fx, fz);
            Material m = top.getType();
            if (!m.isSolid() || top.isLiquid() || m.name().contains("LEAVES") || m == Material.MAGMA_BLOCK || m == Material.CACTUS
                    || top.getY() < w.getSeaLevel() - 2 || !top.getRelative(0, 1, 0).isPassable() || !top.getRelative(0, 2, 0).isPassable()) {
                findSafe(w, p, tries + 1); return;
            }
            Location to = top.getLocation().add(0.5, 1, 0.5);
            rtpCd.put(p.getUniqueId(), System.currentTimeMillis() + plugin.getConfig().getLong("homes.rtp-cooldown-seconds", 300) * 1000);
            warmup(p, "Rastgele konuma §f(" + fx + ", " + fz + ")", () -> to);
        });
    }

    // ======================= komutlar =======================
    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (!(s instanceof Player p)) { s.sendMessage("Sadece oyuncular."); return true; }
        String c = cmd.getName().toLowerCase(Locale.ROOT);
        switch (c) {
            case "sethome" -> {
                if (!inSmp(p) || p.getWorld().getEnvironment() == World.Environment.THE_END) { p.sendMessage(pre() + "§cEv sadece SMP dünyasına / nether'ına kurulabilir."); return true; }
                if (plugin.bossLands() != null && plugin.bossLands().isLand(p.getLocation())) { p.sendMessage(pre() + "§cBoss toprağına ev kurulamaz."); return true; }
                String n = a.length > 0 ? a[0].toLowerCase(Locale.ROOT) : "ev";
                if (!n.matches("[a-z0-9_]{1,16}")) { p.sendMessage(pre() + "§cEv adı 1-16 harf/rakam olmalı."); return true; }
                Map<String, Location> m = of(p.getUniqueId());
                int max = plugin.ranks() == null ? 3 : plugin.ranks().homes(p.getUniqueId());
                if (!m.containsKey(n) && m.size() >= max && !p.hasPermission("pisancore.admin")) {
                    p.sendMessage(pre() + "§cEn fazla §f" + max + " §cevin olabilir. §7(Rütbeni yükselt: /rutbe)"); return true;
                }
                m.put(n, p.getLocation()); save();
                p.sendMessage(pre() + "§a'" + n + "' evi kaydedildi. §7(" + m.size() + "/" + max + ")");
            }
            case "home" -> {
                Map<String, Location> m = of(p.getUniqueId());
                if (m.isEmpty()) { p.sendMessage(pre() + "§cHiç evin yok. §7SMP'de §e/sethome [ad]"); return true; }
                String n = a.length > 0 ? a[0].toLowerCase(Locale.ROOT) : (m.containsKey("ev") ? "ev" : m.size() == 1 ? m.keySet().iterator().next() : null);
                if (n == null) { list(p); return true; }
                Location l = m.get(n);
                if (l == null) { p.sendMessage(pre() + "§c'" + n + "' adında evin yok."); list(p); return true; }
                warmup(p, "'" + n + "' evine", () -> l);
            }
            case "delhome" -> {
                if (a.length == 0) { p.sendMessage(pre() + "§c/delhome <ad>"); return true; }
                if (of(p.getUniqueId()).remove(a[0].toLowerCase(Locale.ROOT)) == null) { p.sendMessage(pre() + "§cBöyle bir evin yok."); return true; }
                save(); p.sendMessage(pre() + "§7Ev silindi.");
            }
            case "homes" -> list(p);
            case "rtp" -> rtp(p);
            case "tpa", "tpahere" -> {
                if (a.length == 0) { p.sendMessage(pre() + "§c/" + c + " <oyuncu>"); return true; }
                Player t = plugin.peer(p, a[0]);
                if (t == null || t.equals(p)) { p.sendMessage(pre() + "§cOyuncu bulunamadı."); return true; }
                if (!inSmp(p) || !inSmp(t)) { p.sendMessage(pre() + "§cIşınlanma isteği için ikiniz de SMP dünyasında olmalısınız."); return true; }
                tpa.put(t.getUniqueId(), new Req(p.getUniqueId(), c.equals("tpahere"), System.currentTimeMillis()));
                p.sendMessage(pre() + "§a" + t.getName() + " oyuncusuna istek gönderildi. §8(60 sn)");
                t.sendMessage(pre() + "§6" + p.getName() + (c.equals("tpahere") ? " §eseni yanına çağırıyor." : " §esana ışınlanmak istiyor.")
                        + " §a/tpkabul §7| §c/tpred");
            }
            case "tpaccept" -> {
                Req r = tpa.remove(p.getUniqueId());
                if (r == null || System.currentTimeMillis() - r.time() > 60_000) { p.sendMessage(pre() + "§cBekleyen istek yok."); return true; }
                Player f = Bukkit.getPlayer(r.from());
                if (f == null) { p.sendMessage(pre() + "§cOyuncu çıkmış."); return true; }
                if (!inSmp(p) || !inSmp(f)) { p.sendMessage(pre() + "§cİkiniz de SMP'de olmalısınız."); return true; }
                p.sendMessage(pre() + "§aİstek kabul edildi.");
                if (r.here()) warmup(p, f.getName() + " yanına", f::getLocation);
                else { f.sendMessage(pre() + "§a" + p.getName() + " isteğini kabul etti."); warmup(f, p.getName() + " yanına", p::getLocation); }
            }
            case "tpdeny" -> {
                Req r = tpa.remove(p.getUniqueId());
                p.sendMessage(pre() + "§7İstek reddedildi.");
                if (r != null && Bukkit.getPlayer(r.from()) != null) Bukkit.getPlayer(r.from()).sendMessage(pre() + "§c" + p.getName() + " isteğini reddetti.");
            }
            default -> { }
        }
        return true;
    }

    private void list(Player p) {
        Map<String, Location> m = of(p.getUniqueId());
        int max = plugin.ranks() == null ? 3 : plugin.ranks().homes(p.getUniqueId());
        p.sendMessage(PisanCore.color("&6Evlerin &7(" + m.size() + "/" + max + "): &f" + (m.isEmpty() ? "-" : String.join("&7, &f", m.keySet()))));
        p.sendMessage(PisanCore.color("&7/home <ad> &8• &7/sethome <ad> &8• &7/delhome <ad>"));
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        if (!(s instanceof Player p) || a.length != 1) return List.of();
        String c = cmd.getName().toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        if (c.equals("home") || c.equals("delhome")) out.addAll(of(p.getUniqueId()).keySet());
        else if (c.equals("tpa") || c.equals("tpahere")) out.addAll(plugin.peerNames(p));
        out.removeIf(x -> !x.toLowerCase(Locale.ROOT).startsWith(a[0].toLowerCase(Locale.ROOT)));
        return out;
    }
}
