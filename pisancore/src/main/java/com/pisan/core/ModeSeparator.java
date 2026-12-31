package com.pisan.core;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.PluginIdentifiableCommand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.*;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Skyblock ve SMP'yi iki ayri sunucu gibi hissettirir: oyuncu listesi (TAB), sohbet, giris/cikis, olum ve
 * basarim mesajlari, /msg /me /list sadece ayni gruptaki oyunculara gider; diger modun komutlari kapalidir.
 * Gruplar: "sky", "smp" ve mod secimi lobisi ("hub"). Yetkililer mesajin basina "!" koyup herkese yazabilir.
 */
public final class ModeSeparator implements Listener {

    private static final String HUB = "hub";
    private static final Set<String> SMP_ONLY = Set.of("sethome", "home", "delhome", "homes", "tpa", "tpahere", "tpaccept", "tpdeny", "rtp", "krallik", "harita", "rehber", "bosslar");
    private static final Set<String> SKY_ONLY = Set.of("adayukselt", "minyon");
    private static final Set<String> WHISPER = Set.of("msg", "tell", "w");

    private final PisanCore plugin;
    private final Map<UUID, String> groups = new ConcurrentHashMap<>(); // sohbet async oldugu icin onbellek

    public ModeSeparator(PisanCore plugin) { this.plugin = plugin; }

    public void start() { Bukkit.getScheduler().runTaskTimer(plugin, this::refresh, 20L, 20L); }

    private String compute(Player p) {
        String m = plugin.invs().modeAt(p.getLocation());
        if (m != null) return m;
        return plugin.lobbyWorld(p.getWorld()) ? HUB : plugin.store().mode(p.getUniqueId()); // duel: kendi modu
    }

    /** "sky", "smp" ya da mod secimindeyse "hub". */
    public String group(Player p) { return groups.computeIfAbsent(p.getUniqueId(), k -> compute(p)); }

    /** Oyuncunun grubundaki kisi sayisi. */
    public int count(Player p) {
        int n = 0;
        for (Player o : Bukkit.getOnlinePlayers()) if (same(p, o)) n++;
        return n;
    }

    private boolean same(Player a, Player b) { return a.equals(b) || group(a).equals(group(b)); }

    void refresh() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            String now = compute(p), old = groups.put(p.getUniqueId(), now);
            if (now.equals(old) && announced.contains(p.getUniqueId())) continue;
            if (announced.add(p.getUniqueId())) old = null; // ilk giris
            if (old != null) left(p, old);
            for (Player o : Bukkit.getOnlinePlayers()) if (!o.equals(p) && now.equals(group(o)))
                o.sendMessage(PisanCore.color(!now.equals(HUB) && plugin.friends().areFriends(now, o.getUniqueId(), p.getUniqueId())
                        ? "&8[&a+&8] &aArkadaşın &f" + p.getName() + " &agirdi" : "&8[&a+&8] &7" + p.getName()));
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            for (Player o : Bukkit.getOnlinePlayers()) {
                if (o.equals(p)) continue;
                if (same(p, o)) p.showPlayer(plugin, o); else p.hidePlayer(plugin, o);
            }
            String g = group(p);
            String title = g.equals(InventoryManager.SMP) ? "&2&l⚔ PISAN SMP ⚔\n&7Krallıklar ve savaşlar dünyası"
                    : g.equals(InventoryManager.SKY) ? "&b&l☁ PISAN SKYBLOCK ☁\n&7Adanı büyüt, puanını yükselt" : "&6&l✦ PISAN SKYBLOCK/SMP ✦\n&7Bir mod seç: &f/menu";
            p.setPlayerListHeaderFooter(PisanCore.color("\n" + title + "\n"), PisanCore.color("\n&7Çevrimiçi: &f" + count(p) + "\n"));
        }
    }

    private final Set<UUID> announced = new HashSet<>();

    private void left(Player p, String group) {
        for (Player o : Bukkit.getOnlinePlayers()) if (!o.equals(p) && group.equals(group(o))) o.sendMessage(PisanCore.color("&8[&c-&8] &7" + p.getName()));
    }

    // ======================= giris / cikis =======================
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onJoin(PlayerJoinEvent e) {
        e.joinMessage(null);
        // ilk yenilemeye kadar yanlis kisiler gorunmesin
        Player p = e.getPlayer();
        groups.put(p.getUniqueId(), compute(p));
        for (Player o : Bukkit.getOnlinePlayers()) if (!same(p, o)) { p.hidePlayer(plugin, o); o.hidePlayer(plugin, p); }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onQuit(PlayerQuitEvent e) {
        e.quitMessage(null);
        String g = groups.remove(e.getPlayer().getUniqueId());
        if (announced.remove(e.getPlayer().getUniqueId()) && g != null) left(e.getPlayer(), g);
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) { Bukkit.getScheduler().runTask(plugin, this::refresh); }

    // ======================= mesajlar =======================
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onChat(AsyncPlayerChatEvent e) {
        if (e.getMessage().length() > 1 && e.getMessage().startsWith("!") && e.getPlayer().hasPermission("pisancore.admin")) {
            e.setMessage(e.getMessage().substring(1).trim());
            e.setFormat(PisanCore.color("&6[Genel] ") + e.getFormat());
            return;
        }
        e.getRecipients().removeIf(r -> !same(e.getPlayer(), r));
    }

    private void toGroup(Player p, net.kyori.adventure.text.Component msg) {
        for (Player o : Bukkit.getOnlinePlayers()) if (same(p, o)) o.sendMessage(msg);
        Bukkit.getConsoleSender().sendMessage(msg);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent e) {
        var msg = e.deathMessage();
        if (msg == null) return;
        e.deathMessage(null);
        toGroup(e.getEntity(), msg);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onAdvancement(PlayerAdvancementDoneEvent e) {
        var msg = e.message();
        if (msg == null) return;
        e.message(null);
        toGroup(e.getPlayer(), msg);
    }

    // ======================= komutlar =======================
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        Player p = e.getPlayer();
        String[] a = e.getMessage().substring(1).trim().split("\\s+");
        String c = a[0].toLowerCase(Locale.ROOT);
        String plain = c.substring(c.indexOf(':') + 1), pre = PisanCore.color(plugin.getConfig().getString("messages.prefix", ""));
        boolean admin = p.hasPermission("pisancore.admin");
        if (WHISPER.contains(plain) && a.length > 1 && !admin) {
            Player t = Bukkit.getPlayerExact(a[1]);
            if (a[1].startsWith("@") || t != null && !same(p, t)) { e.setCancelled(true); p.sendMessage(pre + "§cOyuncu çevrimiçi değil."); }
            return;
        }
        if (plain.equals("me") && a.length > 1) {
            e.setCancelled(true);
            toGroup(p, net.kyori.adventure.text.Component.text("* " + p.getName() + " " + String.join(" ", Arrays.copyOfRange(a, 1, a.length))));
            return;
        }
        if (plain.equals("list") && !admin) {
            e.setCancelled(true);
            List<String> names = new ArrayList<>();
            for (Player o : Bukkit.getOnlinePlayers()) if (same(p, o)) names.add(o.getName());
            p.sendMessage(pre + "§7Çevrimiçi (" + names.size() + "): §f" + String.join("§7, §f", names));
            return;
        }
        String g = group(p);
        if (g.equals(HUB)) return;
        Command cmd = Bukkit.getCommandMap().getCommand(c);
        if (!(cmd instanceof PluginIdentifiableCommand pc)) return;
        boolean mine = pc.getPlugin().equals(plugin);
        boolean island = pc.getPlugin().getName().equals("BentoBox") && !cmd.getName().contains("admin") && !cmd.getName().equals("bentobox");
        boolean smp = g.equals(InventoryManager.SMP);
        if (smp && (island || mine && SKY_ONLY.contains(cmd.getName()) && !(admin && a.length > 1)) || !smp && mine && SMP_ONLY.contains(cmd.getName())) {
            e.setCancelled(true);
            p.sendMessage(pre + "§cBu komut " + (smp ? "Skyblock" : "SMP") + " moduna ait. §7Mod değiştirmek için §f/menu");
        }
    }
}
