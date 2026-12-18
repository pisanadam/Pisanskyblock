package com.pisan.hub;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;

import java.util.ArrayList;
import java.util.List;

/**
 * Ana skor tablosuna (main scoreboard) sabit bir sidebar koyar: en altta her zaman pisangames.exaroton.me.
 * Kendi skor tablosu olan eklentiler (oyun/lobi tabloları) bunu örter; oyuncu ana tabloya döndüğü her an
 * (Strike lobisi, SF League, geçişler) bu tablo görünür. Ana tablodaki takımlara (isim renkleri) dokunmaz.
 */
final class AddressBoard {
    static final String NAME = "pisanadres";
    static final String ADDRESS = "§episangames.exaroton.me";

    private final Plugin plugin;
    private final String title;
    private final List<String> shown = new ArrayList<>();

    AddressBoard(Plugin plugin, String title) {
        this.plugin = plugin;
        this.title = title;
    }

    static String autoTitle() {
        var pm = Bukkit.getPluginManager();
        if (pm.getPlugin("PisanStrike") != null) return "§6§lPISAN §f§lSTRIKE";
        if (pm.getPlugin("PisanSFLeague") != null) return "§a§lPISAN SF LEAGUE";
        if (pm.getPlugin("PisanArcade") != null) return "§d§lPISAN ARCADE";
        if (pm.getPlugin("PisanCore") != null) return "§6§lPISAN SKYBLOCK";
        return "§6§lPISAN GAMES";
    }

    void start() {
        Scoreboard main = Bukkit.getScoreboardManager().getMainScoreboard();
        Objective old = main.getObjective(NAME);
        if (old != null) old.unregister();
        Objective o = main.registerNewObjective(NAME, "dummy", title);
        o.setDisplaySlot(DisplaySlot.SIDEBAR);
        shown.clear();
        Bukkit.getScheduler().runTaskTimer(plugin, this::update, 20L, 40L);
    }

    void stop() {
        Objective o = Bukkit.getScoreboardManager().getMainScoreboard().getObjective(NAME);
        if (o != null) o.unregister();
    }

    private void update() {
        Scoreboard main = Bukkit.getScoreboardManager().getMainScoreboard();
        Objective o = main.getObjective(NAME);
        if (o == null) return;
        List<String> lines = List.of(
                "§0",
                "§fÇevrim içi: §a" + Bukkit.getOnlinePlayers().size(),
                "§1",
                "§7/analobi §8• §7Pisan Games",
                "§2",
                ADDRESS);
        if (lines.equals(shown)) return;
        for (String s : shown) if (!lines.contains(s)) main.resetScores(s);
        int score = lines.size();
        for (String s : lines) o.getScore(s).setScore(score--);
        shown.clear();
        shown.addAll(lines);
    }
}
