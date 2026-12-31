package com.pisan.core;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scoreboard.*;

import java.util.*;

/** Yan panel (sidebar) scoreboard + /siralama komutu. */
public final class ScoreboardManager implements Listener, CommandExecutor, TabCompleter {

    private final PisanCore plugin;
    private final LevelHook levels = new LevelHook();
    private final Set<UUID> hidden = new HashSet<>();
    private final Map<UUID, Scoreboard> boards = new HashMap<>();
    private Map<UUID, Integer> moneyRank = new HashMap<>(), smpMoneyRank = new HashMap<>();

    public ScoreboardManager(PisanCore plugin) { this.plugin = plugin; }

    LevelHook levels() { return levels; }

    public void start() {
        for (Player p : Bukkit.getOnlinePlayers()) setup(p);
        Bukkit.getScheduler().runTaskTimer(plugin, this::updateAll, 20L, 40L);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) { Bukkit.getScheduler().runTaskLater(plugin, () -> setup(e.getPlayer()), 10L); }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { boards.remove(e.getPlayer().getUniqueId()); }

    private void setup(Player p) {
        if (!p.isOnline() || hidden.contains(p.getUniqueId())) return;
        Scoreboard sb = Bukkit.getScoreboardManager().getNewScoreboard();
        Objective o = sb.registerNewObjective("pisan", Criteria.DUMMY, PisanCore.color("&6&l✦ PISAN SKY/SMP ✦"));
        o.setDisplaySlot(DisplaySlot.SIDEBAR);
        boards.put(p.getUniqueId(), sb);
        p.setScoreboard(sb);
        update(p);
    }

    private void recomputeMoneyRank() {
        moneyRank = ranks(InventoryManager.SKY);
        smpMoneyRank = ranks(InventoryManager.SMP);
    }

    private Map<UUID, Integer> ranks(String mode) {
        Map<UUID, Integer> r = new HashMap<>();
        int i = 1;
        for (Map.Entry<UUID, Double> e : plugin.store().top(mode, Integer.MAX_VALUE)) r.put(e.getKey(), i++);
        return r;
    }

    private int moneyRank(UUID id) {
        return (InventoryManager.SMP.equals(plugin.store().mode(id)) ? smpMoneyRank : moneyRank).getOrDefault(id, 0);
    }

    private void updateAll() {
        recomputeMoneyRank();
        for (Player p : Bukkit.getOnlinePlayers()) update(p);
    }

    private String mode(Player p) {
        if (plugin.smp() != null && plugin.smp().isSmp(p.getWorld())) return "&aSMP";
        if (plugin.lobbyWorld(p.getWorld())) return "&eLobi";
        return "&bSkyblock";
    }

    private static String rank(int r) { return r <= 0 ? "&7-" : "&e#" + r; }

    private void update(Player p) {
        Scoreboard sb = boards.get(p.getUniqueId());
        if (sb == null) return;
        UUID id = p.getUniqueId();
        long islandLevel = levels.level(id);
        int islandRank = levels.rank(id);
        double avg = plugin.skills().average(id);
        boolean smpMode = plugin.invs() != null && InventoryManager.SMP.equals(plugin.invs().mode(p));
        List<String> lines = List.of(
                "&8&m-------------------",
                "&f" + p.getName(),
                "&7Mod: " + mode(p),
                "&7Rütbe: " + (plugin.ranks() == null ? "-" : plugin.pack().glyph(p, "rutbe_" + plugin.ranks().rank(id).id(), plugin.ranks().prefix(id))),
                "",
                "&7Para: &6" + PisanCore.fmt(Math.floor(plugin.store().get(id))) + " " + plugin.pack().glyph(p, "coin", "⛁"),
                "&7Para Sırası: " + rank(moneyRank(id)),
                " ",
                smpMode ? "&7Öldürme: &c" + (plugin.smpExtras() == null ? 0 : plugin.smpExtras().kills(id)) : "&7Ada Puanı: &a" + PisanCore.fmt(islandLevel),
                smpMode ? "&7Hayatta: &a" + Util.time(plugin.smpExtras() == null ? 0 : plugin.smpExtras().life(id)) : "&7Ada Sırası: " + rank(islandRank),
                "  ",
                smpMode && plugin.kingdoms() != null ? "&7Krallık: " + plugin.kingdoms().label(id) : "&7Skill Ort.: &b" + String.format(Locale.ROOT, "%.1f", avg),
                "&7Çevrimiçi: &f" + plugin.separator().count(p),
                "&8&m------------------- ",
                "&episangames.exaroton.me");
        Objective o = sb.getObjective("pisan");
        o.setDisplayName(PisanCore.color(smpMode ? "&2&l⚔ PISAN SMP ⚔" : "&b&l☁ PISAN SKYBLOCK ☁"));
        int score = lines.size();
        for (int i = 0; i < lines.size(); i++) {
            String entry = ChatColor.values()[i].toString() + ChatColor.RESET;
            Team t = sb.getTeam("l" + i);
            if (t == null) { t = sb.registerNewTeam("l" + i); t.addEntry(entry); }
            t.setPrefix(PisanCore.color(lines.get(i)));
            o.getScore(entry).setScore(score--);
        }
    }

    // /scoreboard -> ac/kapat ; /siralama [para|ada|skill]
    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        String pre = PisanCore.color(plugin.getConfig().getString("messages.prefix", ""));
        if (cmd.getName().equalsIgnoreCase("scoreboard")) {
            if (!(s instanceof Player p)) return true;
            if (hidden.remove(p.getUniqueId())) { setup(p); p.sendMessage(pre + "§aScoreboard açıldı."); }
            else {
                hidden.add(p.getUniqueId());
                boards.remove(p.getUniqueId());
                p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
                p.sendMessage(pre + "§7Scoreboard kapatıldı. §8(/sb ile tekrar aç)");
            }
            return true;
        }
        String what = a.length > 0 ? a[0].toLowerCase(Locale.ROOT) : "hepsi";
        boolean inSmp = s instanceof Player x && InventoryManager.SMP.equals(plugin.store().mode(x.getUniqueId())), console = !(s instanceof Player);
        if (!console && (what.equals("ada") && inSmp || what.equals("smp") && !inSmp)) { s.sendMessage(pre + "§cBu sıralama " + (inSmp ? "Skyblock" : "SMP") + " moduna ait."); return true; }
        if (what.equals("para") || what.equals("hepsi")) {
            String m = s instanceof Player pl ? plugin.store().mode(pl.getUniqueId()) : InventoryManager.SKY;
            s.sendMessage(PisanCore.color("&6&l💰 " + InventoryManager.modeName(m) + " Para Sıralaması"));
            int i = 1;
            for (Map.Entry<UUID, Double> e : plugin.store().top(m, 10))
                s.sendMessage(PisanCore.color(" &e" + (i++) + ". &f" + plugin.store().name(e.getKey()) + " &8- &6" + PisanCore.fmt(Math.floor(e.getValue())) + " Coin"));
            if (s instanceof Player p) s.sendMessage(PisanCore.color(" &7Senin sıran: " + rank(moneyRank(p.getUniqueId()))));
        }
        if (what.equals("ada") || what.equals("hepsi") && !inSmp) {
            s.sendMessage(PisanCore.color("&a&l🏝 Ada Sıralaması"));
            Map<String, Long> top = levels.top(10);
            if (top.isEmpty()) s.sendMessage(PisanCore.color(" &7Henüz hesaplanmış ada yok. &8(/is level)"));
            int i = 1;
            for (Map.Entry<String, Long> e : top.entrySet())
                s.sendMessage(PisanCore.color(" &e" + (i++) + ". &f" + e.getKey() + " &8- &a" + PisanCore.fmt(e.getValue()) + " puan"));
            if (s instanceof Player p) s.sendMessage(PisanCore.color(" &7Senin sıran: " + rank(levels.rank(p.getUniqueId())) + " &8(puanı güncellemek için /is level)"));
        }
        if (what.equals("skill") || what.equals("hepsi")) {
            String m = s instanceof Player pl ? plugin.store().mode(pl.getUniqueId()) : InventoryManager.SKY;
            s.sendMessage(PisanCore.color("&b&l⚔ " + InventoryManager.modeName(m) + " Skill Sıralaması &7(ortalama)"));
            int i = 1;
            for (Map.Entry<UUID, Double> e : plugin.skills().topAverage(m, 10))
                s.sendMessage(PisanCore.color(" &e" + (i++) + ". &f" + plugin.store().name(e.getKey()) + " &8- &b" + String.format(Locale.ROOT, "%.1f", e.getValue())));
        }
        if ((what.equals("smp") || what.equals("hepsi") && inSmp) && plugin.smpExtras() != null) plugin.smpExtras().printTop(s);
        if (what.equals("klan") && s instanceof Player pl) pl.performCommand("klan sira");
        if (!List.of("para", "ada", "skill", "hepsi", "smp", "klan").contains(what)) s.sendMessage(pre + "Kullanım: §f/siralama [para|" + (inSmp ? "smp" : "ada") + "|skill|klan]");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        if (!cmd.getName().equalsIgnoreCase("siralama") || a.length != 1) return List.of();
        List<String> out = new ArrayList<>(List.of("para", s instanceof Player x && InventoryManager.SMP.equals(plugin.store().mode(x.getUniqueId())) ? "smp" : "ada", "skill", "klan"));
        out.removeIf(x -> !x.startsWith(a[0].toLowerCase(Locale.ROOT)));
        return out;
    }
}
