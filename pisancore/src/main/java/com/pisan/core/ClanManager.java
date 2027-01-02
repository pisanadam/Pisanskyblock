package com.pisan.core;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Klanlar (/klan) + sohbet bicimi ([rutbe] [KLAN] isim: mesaj).
 * Skyblock ve SMP klanlari tamamen ayridir (clans.yml / clans-smp.yml).
 * Klan uyeleri birbirine vuramaz (duel arenasi haric). Klan puani: SMP oldurme, ejderha, boss.
 */
public final class ClanManager implements Listener, CommandExecutor, TabCompleter {

    static final class Clan {
        String name, tag; UUID leader; final Set<UUID> members = new LinkedHashSet<>(); long points; long created;
    }

    private final PisanCore plugin;

    /** Bir modun klanlari. */
    private final class Book {
        final String mode; final File file;
        final Map<String, Clan> clans = new ConcurrentHashMap<>();        // kucuk harf isim -> klan
        final Map<UUID, Clan> byPlayer = new ConcurrentHashMap<>();
        final Map<UUID, String> invites = new HashMap<>();                 // davet edilen -> klan
        final Set<UUID> clanChat = ConcurrentHashMap.newKeySet();
        Book(String mode, String file) { this.mode = mode; this.file = new File(plugin.getDataFolder(), file); }
        void load() {
            clans.clear(); byPlayer.clear();
            if (!file.exists()) return;
            YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
            for (String k : y.getKeys(false)) {
                ConfigurationSection s = y.getConfigurationSection(k);
                Clan c = new Clan();
                c.name = s.getString("name", k); c.tag = s.getString("tag", k);
                c.leader = UUID.fromString(s.getString("leader"));
                for (String m : s.getStringList("members")) c.members.add(UUID.fromString(m));
                c.points = s.getLong("points"); c.created = s.getLong("created");
                clans.put(c.name.toLowerCase(Locale.ROOT), c);
                for (UUID m : c.members) byPlayer.put(m, c);
            }
        }

        void save() {
            YamlConfiguration y = new YamlConfiguration();
            for (Clan c : clans.values()) {
                String k = c.name.toLowerCase(Locale.ROOT);
                y.set(k + ".name", c.name); y.set(k + ".tag", c.tag); y.set(k + ".leader", c.leader.toString());
                y.set(k + ".members", c.members.stream().map(UUID::toString).toList());
                y.set(k + ".points", c.points); y.set(k + ".created", c.created);
            }
            try { plugin.getDataFolder().mkdirs(); Util.save(y, file); } catch (IOException ex) { plugin.getLogger().severe(file.getName() + ": " + ex.getMessage()); }
        }

        void tell(Clan c, String msg) {
            for (UUID m : c.members) { Player p = plugin.in(mode, m); if (p != null) p.sendMessage(msg); }
        }
    }
    private final Book sky, smp;

    public ClanManager(PisanCore plugin) {
        this.plugin = plugin;
        this.sky = new Book(InventoryManager.SKY, "clans.yml");
        this.smp = new Book(InventoryManager.SMP, "clans-smp.yml");
    }

    private String pre() { return PisanCore.color(plugin.getConfig().getString("messages.prefix", "")); }
    private int maxMembers() { return plugin.getConfig().getInt("clans.max-members", 10); }

    private Book book(String mode) { return InventoryManager.SMP.equals(mode) ? smp : sky; }
    private Book book(Player p) { return book(plugin.store().mode(p.getUniqueId())); }

    public void addPoints(String mode, UUID player, long pts) {
        Clan c = book(mode).byPlayer.get(player);
        if (c == null) return;
        c.points += pts;
        book(mode).save();
    }

    public void load() { sky.load(); smp.load(); }

    // ======================= sohbet =======================
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChat(AsyncPlayerChatEvent e) {
        Player p = e.getPlayer();
        Book b = book(p);
        Clan c = b.byPlayer.get(p.getUniqueId());
        if (c != null && b.clanChat.contains(p.getUniqueId())) {
            e.setCancelled(true);
            String msg = PisanCore.color("&3[Klan] &b" + p.getName() + "&8: &f") + e.getMessage();
            Bukkit.getScheduler().runTask(plugin, () -> b.tell(c, msg));
            return;
        }
        String rank = plugin.ranks() == null ? "" : PisanCore.color(plugin.ranks().prefix(p.getUniqueId())) + " ";
        String tag = c == null ? "" : PisanCore.color("&8[&e" + c.tag + "&8] ");
        boolean smp = plugin.invs() != null && InventoryManager.SMP.equals(plugin.invs().mode(p));
        if (smp && plugin.kingdoms() != null) tag = plugin.kingdoms().chatTag(p.getUniqueId()); // SMP'de klan yerine krallik etiketi
        String mode = plugin.invs() != null && InventoryManager.SMP.equals(plugin.invs().mode(p)) ? PisanCore.color("&a⛏ ") : PisanCore.color("&b☁ ");
        e.setFormat((mode + rank + tag).replace("%", "%%") + "§f%1$s§8: §7%2$s");
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { sky.invites.remove(e.getPlayer().getUniqueId()); smp.invites.remove(e.getPlayer().getUniqueId()); }

    // Klan ici dostu vurma kapali (duel arenasi haric)
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player v)) return;
        Player a = e.getDamager() instanceof Player x ? x
                : e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player x ? x : null;
        if (a == null || a.equals(v) || v.getWorld().getName().equals(DuelManager.WORLD)) return;
        Book b = book(a);
        Clan c = b.byPlayer.get(a.getUniqueId());
        if (c != null && c == b.byPlayer.get(v.getUniqueId())) {
            e.setCancelled(true);
            a.sendActionBar(PisanCore.color("&cKlan arkadaşına vuramazsın."));
        }
    }

    // ======================= komut =======================
    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (!(s instanceof Player p)) { s.sendMessage("Sadece oyuncular."); return true; }
        Book b = book(p);
        if (cmd.getName().equalsIgnoreCase("kc")) {
            Clan c = b.byPlayer.get(p.getUniqueId());
            if (c == null) { p.sendMessage(pre() + "§cBir klanda değilsin."); return true; }
            if (a.length == 0) { toggleChat(p); return true; }
            b.tell(c, PisanCore.color("&3[Klan] &b" + p.getName() + "&8: &f") + String.join(" ", a));
            return true;
        }
        String sub = a.length == 0 ? "bilgi" : a[0].toLowerCase(Locale.ROOT);
        Clan mine = b.byPlayer.get(p.getUniqueId());
        switch (sub) {
            case "kur", "olustur", "create" -> {
                if (mine != null) { p.sendMessage(pre() + "§cZaten bir klandasın."); return true; }
                if (a.length < 3) { p.sendMessage(pre() + "§cKullanım: §f/klan kur <isim> <etiket>"); return true; }
                String name = a[1], tag = a[2].toUpperCase(Locale.ROOT);
                if (!name.matches("[A-Za-z0-9_]{3,16}")) { p.sendMessage(pre() + "§cİsim 3-16 harf/rakam olmalı."); return true; }
                if (!tag.matches("[A-Z0-9]{2,5}")) { p.sendMessage(pre() + "§cEtiket 2-5 harf/rakam olmalı."); return true; }
                if (b.clans.containsKey(name.toLowerCase(Locale.ROOT)) || b.clans.values().stream().anyMatch(c -> c.tag.equals(tag))) {
                    p.sendMessage(pre() + "§cBu isim ya da etiket alınmış."); return true;
                }
                double cost = plugin.getConfig().getDouble("clans.create-cost", 10000);
                if (!plugin.store().withdraw(p.getUniqueId(), cost)) { p.sendMessage(pre() + "§cKlan kurmak §6" + PisanCore.fmt(cost) + " Coin §ctutar."); return true; }
                Clan c = new Clan();
                c.name = name; c.tag = tag; c.leader = p.getUniqueId(); c.members.add(p.getUniqueId()); c.created = System.currentTimeMillis();
                b.clans.put(name.toLowerCase(Locale.ROOT), c);
                b.byPlayer.put(p.getUniqueId(), c);
                b.save();
                plugin.broadcast(b.mode, pre() + "§6" + p.getName() + " §e" + name + " §8[§e" + tag + "§8] §eklanını kurdu!");
            }
            case "davet", "invite" -> {
                if (mine == null || !mine.leader.equals(p.getUniqueId())) { p.sendMessage(pre() + "§cSadece klan lideri davet edebilir."); return true; }
                if (a.length < 2) { p.sendMessage(pre() + "§c/klan davet <oyuncu>"); return true; }
                Player t = plugin.peer(p, a[1]);
                if (t == null) { p.sendMessage(pre() + "§cOyuncu çevrimiçi değil."); return true; }
                if (b.byPlayer.containsKey(t.getUniqueId())) { p.sendMessage(pre() + "§cO zaten bir klanda."); return true; }
                if (mine.members.size() >= maxMembers()) { p.sendMessage(pre() + "§cKlan dolu (" + maxMembers() + ")."); return true; }
                b.invites.put(t.getUniqueId(), mine.name.toLowerCase(Locale.ROOT));
                p.sendMessage(pre() + "§a" + t.getName() + " davet edildi.");
                t.sendMessage(pre() + "§6" + p.getName() + " §eseni §f" + mine.name + " §8[§e" + mine.tag + "§8] §eklanına davet etti. §a/klan kabul §7| §c/klan red");
            }
            case "kabul", "accept" -> {
                String k = b.invites.remove(p.getUniqueId());
                Clan c = k == null ? null : b.clans.get(k);
                if (c == null) { p.sendMessage(pre() + "§cBekleyen klan davetin yok."); return true; }
                if (mine != null) { p.sendMessage(pre() + "§cZaten bir klandasın."); return true; }
                if (c.members.size() >= maxMembers()) { p.sendMessage(pre() + "§cKlan dolu."); return true; }
                c.members.add(p.getUniqueId()); b.byPlayer.put(p.getUniqueId(), c); b.save();
                b.tell(c, pre() + "§a" + p.getName() + " klana katıldı!");
            }
            case "red", "deny" -> { b.invites.remove(p.getUniqueId()); p.sendMessage(pre() + "§7Davet reddedildi."); }
            case "ayril", "ayrıl", "leave" -> {
                if (mine == null) { p.sendMessage(pre() + "§cBir klanda değilsin."); return true; }
                if (mine.leader.equals(p.getUniqueId())) { p.sendMessage(pre() + "§cLider ayrılamaz. §7/klan lider <oyuncu> ya da /klan sil"); return true; }
                mine.members.remove(p.getUniqueId()); b.byPlayer.remove(p.getUniqueId()); b.clanChat.remove(p.getUniqueId()); b.save();
                b.tell(mine, pre() + "§c" + p.getName() + " klandan ayrıldı.");
                p.sendMessage(pre() + "§7Klandan ayrıldın.");
            }
            case "at", "kick" -> {
                if (mine == null || !mine.leader.equals(p.getUniqueId())) { p.sendMessage(pre() + "§cSadece klan lideri atabilir."); return true; }
                if (a.length < 2) { p.sendMessage(pre() + "§c/klan at <oyuncu>"); return true; }
                OfflinePlayer t = Bukkit.getOfflinePlayer(a[1]);
                if (t.getUniqueId().equals(p.getUniqueId()) || !mine.members.remove(t.getUniqueId())) { p.sendMessage(pre() + "§cBu oyuncu klanında değil."); return true; }
                b.byPlayer.remove(t.getUniqueId()); b.clanChat.remove(t.getUniqueId()); b.save();
                b.tell(mine, pre() + "§c" + t.getName() + " klandan atıldı.");
                if (plugin.in(b.mode, t.getUniqueId()) != null) t.getPlayer().sendMessage(pre() + "§c" + mine.name + " klanından atıldın.");
            }
            case "lider", "leader" -> {
                if (mine == null || !mine.leader.equals(p.getUniqueId())) { p.sendMessage(pre() + "§cSadece klan lideri."); return true; }
                if (a.length < 2) { p.sendMessage(pre() + "§c/klan lider <oyuncu>"); return true; }
                OfflinePlayer t = Bukkit.getOfflinePlayer(a[1]);
                if (!mine.members.contains(t.getUniqueId())) { p.sendMessage(pre() + "§cBu oyuncu klanında değil."); return true; }
                mine.leader = t.getUniqueId(); b.save();
                b.tell(mine, pre() + "§e" + t.getName() + " artık klan lideri.");
            }
            case "sil", "dagit", "disband" -> {
                if (mine == null || !mine.leader.equals(p.getUniqueId())) { p.sendMessage(pre() + "§cSadece klan lideri silebilir."); return true; }
                b.tell(mine, pre() + "§c" + mine.name + " klanı dağıtıldı.");
                for (UUID m : mine.members) { b.byPlayer.remove(m); b.clanChat.remove(m); }
                b.clans.remove(mine.name.toLowerCase(Locale.ROOT)); b.save();
            }
            case "sohbet", "chat" -> {
                if (mine == null) { p.sendMessage(pre() + "§cBir klanda değilsin."); return true; }
                toggleChat(p);
            }
            case "liste", "list" -> {
                p.sendMessage(PisanCore.color("&6&l" + InventoryManager.modeName(b.mode) + " Klanları &7(" + b.clans.size() + ")"));
                for (Clan c : b.clans.values()) p.sendMessage(PisanCore.color(" &8[&e" + c.tag + "&8] &f" + c.name + " &7- " + c.members.size() + " üye, " + c.points + " puan"));
            }
            case "sira", "sıra", "top", "siralama" -> {
                p.sendMessage(PisanCore.color("&6&l⚔ " + InventoryManager.modeName(b.mode) + " Klan Sıralaması"));
                List<Clan> l = new ArrayList<>(b.clans.values());
                l.sort((x, y) -> Long.compare(y.points, x.points));
                for (int i = 0; i < Math.min(10, l.size()); i++)
                    p.sendMessage(PisanCore.color(" &e" + (i + 1) + ". &8[&e" + l.get(i).tag + "&8] &f" + l.get(i).name + " &8- &a" + l.get(i).points + " puan"));
                p.sendMessage(PisanCore.color(b == sky ? " &8Puan: bossa en çok hasar +" + plugin.getConfig().getInt("clans.points.boss", 30) : " &8Puan: oyuncu öldürme +" + plugin.getConfig().getInt("clans.points.kill", 5)
                        + ", ejderha +" + plugin.getConfig().getInt("clans.points.dragon", 50) + ", boss +" + plugin.getConfig().getInt("clans.points.boss", 30)));
            }
            case "bilgi", "info" -> {
                Clan c = a.length >= 2 ? b.clans.get(a[1].toLowerCase(Locale.ROOT)) : mine;
                if (c == null) { p.sendMessage(pre() + (a.length >= 2 ? "§cBöyle bir klan yok." : "§7Klanın yok. §e/klan kur <isim> <etiket> §7(" + PisanCore.fmt(plugin.getConfig().getDouble("clans.create-cost", 10000)) + " Coin)")); help(p); return true; }
                p.sendMessage(PisanCore.color("&8[&e" + c.tag + "&8] &6&l" + c.name + " &7- " + c.points + " puan"));
                p.sendMessage(PisanCore.color(" &7Lider: &f" + plugin.store().name(c.leader)));
                StringBuilder sb = new StringBuilder();
                for (UUID m : c.members) sb.append(plugin.in(b.mode, m) != null ? "&a" : "&7").append(plugin.store().name(m)).append("&8, ");
                p.sendMessage(PisanCore.color(" &7Üyeler (" + c.members.size() + "/" + maxMembers() + "): " + sb.substring(0, Math.max(0, sb.length() - 4))));
                if (c == mine) help(p);
            }
            default -> help(p);
        }
        return true;
    }

    private void toggleChat(Player p) {
        Book b = book(p);
        if (b.clanChat.remove(p.getUniqueId())) p.sendMessage(pre() + "§7Klan sohbeti §ckapalı§7.");
        else { b.clanChat.add(p.getUniqueId()); p.sendMessage(pre() + "§7Klan sohbeti §aaçık§7. Yazdıkların sadece klana gider."); }
    }

    private void help(Player p) {
        p.sendMessage(PisanCore.color("&7/klan kur|davet|kabul|red|ayril|at|lider|sil|sohbet|liste|sira|bilgi  &8• &7/kc <mesaj>"));
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        if (cmd.getName().equalsIgnoreCase("kc")) return List.of();
        List<String> out = new ArrayList<>();
        if (a.length == 1) out.addAll(List.of("kur", "davet", "kabul", "red", "ayril", "at", "lider", "sil", "sohbet", "liste", "sira", "bilgi"));
        else if (a.length == 2 && List.of("davet", "at", "lider").contains(a[0].toLowerCase(Locale.ROOT))) out.addAll(plugin.peerNames(s));
        else if (a.length == 2 && a[0].equalsIgnoreCase("bilgi") && s instanceof Player p) for (Clan c : book(p).clans.values()) out.add(c.name);
        String last = a[a.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(x -> !x.toLowerCase(Locale.ROOT).startsWith(last));
        return out;
    }
}
