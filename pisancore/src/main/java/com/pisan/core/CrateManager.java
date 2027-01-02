package com.pisan.core;

import org.bukkit.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.ArmorMeta;
import org.bukkit.inventory.meta.trim.*;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/** Sanal anahtarli kasa sistemi. Kasalar crates.yml'den, anahtar bakiyeleri keys.yml'den. */
public final class CrateManager {

    public record Reward(String id, double weight, ItemStack item, double coins, List<String> commands,
                         String displayName, boolean broadcast, String mode) { }

    public record Crate(String id, String name, String keyName, Material icon, int slot, List<String> lore, List<Reward> rewards) {
        double totalWeight() { double t = 0; for (Reward r : rewards) t += r.weight(); return t; }
        /** Kasanin bu moddaki hali: yalniz diger modda cikan oduller (mode: sky / smp) olmadan. */
        Crate in(String mode) { return new Crate(id, name, keyName, icon, slot, lore, rewards.stream().filter(r -> r.mode() == null || r.mode().equals(mode)).toList()); }
    }

    private final PisanCore plugin;
    private final File cratesFile, keysFile;
    private final Map<String, Crate> crates = new LinkedHashMap<>();
    private final Map<String, Map<String, Integer>> pending = new ConcurrentHashMap<>(); // "<uuid>.<mod>" -> kasa -> adet
    private final Set<UUID> smpStarter = ConcurrentHashMap.newKeySet(); // SMP baslangic anahtarini alanlar
    private volatile boolean dirty;

    public CrateManager(PisanCore plugin) {
        this.plugin = plugin;
        this.cratesFile = new File(plugin.getDataFolder(), "crates.yml");
        this.keysFile = new File(plugin.getDataFolder(), "keys.yml");
    }

    // ---------------- yukleme ----------------
    public void load() {
        if (!cratesFile.exists()) plugin.saveResource("crates.yml", false);
        crates.clear();
        YamlConfiguration y = YamlConfiguration.loadConfiguration(cratesFile);
        ConfigurationSection cs = y.getConfigurationSection("crates");
        if (cs != null) for (String id : cs.getKeys(false)) {
            ConfigurationSection c = cs.getConfigurationSection(id);
            List<Reward> rewards = new ArrayList<>();
            ConfigurationSection rs = c.getConfigurationSection("rewards");
            if (rs != null) for (String rid : rs.getKeys(false)) {
                try { rewards.add(parseReward(rid, rs.getConfigurationSection(rid))); }
                catch (Exception ex) { plugin.getLogger().warning("Kasa " + id + " odul " + rid + " hatali: " + ex.getMessage()); }
            }
            Material icon = Material.matchMaterial(c.getString("icon", "CHEST"));
            crates.put(id, new Crate(id, c.getString("name", id), c.getString("key-name", null), icon == null ? Material.CHEST : icon,
                    c.getInt("slot", -1), c.getStringList("lore"), rewards));
        }
        plugin.getLogger().info(crates.size() + " kasa yuklendi.");

    }

    /** keys.yml: <uuid>.sky.<kasa> / <uuid>.smp.<kasa> = bekleyen anahtar (eski <uuid>.<kasa> kayitlari Skyblock sayilir). */
    public void loadKeys() {
        pending.clear(); smpStarter.clear();
        if (!keysFile.exists()) return;
        YamlConfiguration k = YamlConfiguration.loadConfiguration(keysFile);
        for (String u : k.getKeys(false)) {
            try {
                UUID id = UUID.fromString(u);
                ConfigurationSection s = k.getConfigurationSection(u);
                if (s == null) continue;
                if (s.getBoolean("smp-starter")) smpStarter.add(id);
                for (String kid : s.getKeys(false)) {
                    if (s.isInt(kid)) hold(id, InventoryManager.SKY, kid, s.getInt(kid));
                    else if (s.isConfigurationSection(kid))
                        for (String c : s.getConfigurationSection(kid).getKeys(false)) hold(id, kid, c, s.getInt(kid + "." + c));
                }
            } catch (IllegalArgumentException ignored) { }
        }
    }

    private void hold(UUID id, String mode, String crate, int amt) {
        pending.computeIfAbsent(id + "." + mode, x -> new ConcurrentHashMap<>()).merge(crate, amt, Integer::sum);
        dirty = true;
    }

    public void reloadCrates() { load(); }

    private Reward parseReward(String rid, ConfigurationSection r) {
        double weight = r.getDouble("weight", 1);
        double coins = r.getDouble("coins", 0);
        List<String> cmds = r.getStringList("commands");
        ItemStack item = null;
        String itemName = r.getString("item");
        if (itemName != null) {
            Material m = Material.matchMaterial(itemName);
            if (m == null) throw new IllegalArgumentException("bilinmeyen esya " + itemName);
            item = new ItemStack(m, Math.max(1, r.getInt("amount", 1)));
            ItemMeta meta = item.getItemMeta();
            if (r.isString("name")) meta.setDisplayName(PisanCore.color(r.getString("name")));
            if (r.isList("lore")) { List<String> l = new ArrayList<>(); for (String s : r.getStringList("lore")) l.add(PisanCore.color(s)); meta.setLore(l); }
            ConfigurationSection en = r.getConfigurationSection("enchants");
            if (en != null) for (String e : en.getKeys(false)) {
                Enchantment ench = Registry.ENCHANTMENT.get(NamespacedKey.minecraft(e.toLowerCase(Locale.ROOT)));
                if (ench == null) throw new IllegalArgumentException("bilinmeyen buyu " + e);
                if (meta instanceof EnchantmentStorageMeta esm) esm.addStoredEnchant(ench, en.getInt(e), true);
                else meta.addEnchant(ench, en.getInt(e), true);
            }
            if (r.getBoolean("unbreakable")) meta.setUnbreakable(true);
            if (r.isString("trim") && meta instanceof ArmorMeta am) { // "desen malzeme", ornek: "dune gold"
                String[] t = r.getString("trim").toLowerCase(Locale.ROOT).split(" ");
                TrimPattern tp = Registry.TRIM_PATTERN.get(NamespacedKey.minecraft(t[0])); TrimMaterial tm = t.length < 2 ? null : Registry.TRIM_MATERIAL.get(NamespacedKey.minecraft(t[1]));
                if (tp == null || tm == null) throw new IllegalArgumentException("bilinmeyen susleme " + r.getString("trim"));
                am.setTrim(new ArmorTrim(tm, tp)); am.addItemFlags(ItemFlag.HIDE_ARMOR_TRIM);
            }
            item.setItemMeta(meta);
            plugin.pack().fix(item); // adi olan kasa silahlarinin 3B modeli
        }
        String display = r.getString("display", null);
        if (display == null) display = item != null ? null : (coins > 0 ? "&6" + PisanCore.fmt(coins) + " Coin" : rid);
        if (item == null && coins <= 0 && cmds.isEmpty()) throw new IllegalArgumentException("odul bos");
        return new Reward(rid, weight, item, coins, cmds, display, r.getBoolean("broadcast", false), r.getString("mode", null));
    }

    // ---------------- anahtarlar ----------------
    public Collection<Crate> crates() { return crates.values(); }
    public Crate crate(String id) { return crates.get(id.toLowerCase(Locale.ROOT)); }

    // ---- fiziksel anahtar esyasi ----
    public org.bukkit.NamespacedKey tag() { return new NamespacedKey(plugin, "crate_key"); }

    public String keyName(Crate c) {
        return c.keyName() != null ? c.keyName()
                : c.name().replace("Sandığı", "Anahtarı").replace("Sandık", "Anahtar");
    }

    public ItemStack keyItem(Crate c, int amount) {
        ItemStack it = new ItemStack(Material.TRIPWIRE_HOOK, Math.max(1, Math.min(64, amount)));
        ItemMeta m = it.getItemMeta();
        m.setDisplayName(PisanCore.color(keyName(c)));
        m.setLore(List.of(
                PisanCore.color("&7Bu anahtar " + c.name() + " &7kasasını açar."),
                "",
                PisanCore.color("&eKullanmak için &f/kasa &eyaz,"),
                PisanCore.color("&ekasaya tıklayarak aç."),
                PisanCore.color("&8Yere koyulamaz • İsmi değiştirilemez")));
        m.addItemFlags(ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_ATTRIBUTES);
        m.getPersistentDataContainer().set(tag(), org.bukkit.persistence.PersistentDataType.STRING, c.id());
        PackManager.model(m, "anahtar_" + c.id());
        it.setItemMeta(m);
        return it;
    }

    /** Esya bir kasa anahtariysa kasa id'sini, degilse null dondurur. */
    public String keyId(ItemStack it) {
        if (it == null || it.getType() != Material.TRIPWIRE_HOOK || !it.hasItemMeta()) return null;
        return it.getItemMeta().getPersistentDataContainer().get(tag(), org.bukkit.persistence.PersistentDataType.STRING);
    }

    public int count(Player p, String crate) {
        int n = 0;
        for (ItemStack it : p.getInventory().getContents()) if (crate.equals(keyId(it))) n += it.getAmount();
        return n;
    }

    /** Envanterden bir anahtar alir. Elindekini oncelikli kullanir. */
    private boolean takeKey(Player p, String crate) {
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (crate.equals(keyId(hand))) { hand.setAmount(hand.getAmount() - 1); return true; }
        ItemStack[] cont = p.getInventory().getContents();
        for (int i = 0; i < cont.length; i++) {
            if (crate.equals(keyId(cont[i]))) {
                cont[i].setAmount(cont[i].getAmount() - 1);
                p.getInventory().setItem(i, cont[i].getAmount() <= 0 ? null : cont[i]);
                return true;
            }
        }
        return false;
    }

    /**
     * Anahtari verilen modun envanterine ekler. Oyuncu cevrimdisiysa ya da diger moddaysa bekletilir,
     * o moda gectiginde teslim edilir. Aninda teslim edildiyse true.
     */
    public boolean addKeys(UUID id, String mode, String crate, int amt) {
        Crate c = crate(crate);
        if (c == null || amt <= 0) return false;
        Player p = Bukkit.getPlayer(id);
        if (p == null || !p.isOnline() || !mode.equals(plugin.store().mode(id))) { hold(id, mode, c.id(), amt); return false; }
        int left = amt;
        while (left > 0) {
            int n = Math.min(64, left);
            for (ItemStack over : p.getInventory().addItem(keyItem(c, n)).values()) {
                // lobide yerden esya alinamaz: sigmayani beklet
                if (plugin.lobbyWorld(p.getWorld())) hold(id, mode, c.id(), over.getAmount());
                else p.getWorld().dropItemNaturally(p.getLocation(), over);
            }
            left -= n;
        }
        return true;
    }

    /** Oyuncunun su anki moduna ait bekleyen anahtarlari teslim eder; SMP'ye ilk giriste baslangic anahtarlarini verir. */
    public void deliverPending(Player p) {
        UUID id = p.getUniqueId();
        String mode = plugin.store().mode(id), pre = plugin.getConfig().getString("messages.prefix", "");
        Map<String, Integer> m = pending.remove(id + "." + mode);
        if (m != null) {
            dirty = true;
            int total = 0;
            for (var e : m.entrySet()) if (e.getValue() > 0) { addKeys(id, mode, e.getKey(), e.getValue()); total += e.getValue(); }
            Map<String, Integer> rest = pending.get(id + "." + mode);
            if (rest != null) for (int n : rest.values()) total -= n;
            if (total > 0) p.sendMessage(PisanCore.color(pre + "&eBekleyen &f" + total + " &ekasa anahtarın envanterine eklendi."));
        }
        ConfigurationSection st = plugin.getConfig().getConfigurationSection("starter-keys.keys");
        if (st != null && InventoryManager.SMP.equals(mode) && plugin.getConfig().getBoolean("starter-keys.enabled", true) && smpStarter.add(id)) {
            dirty = true;
            for (String k : st.getKeys(false)) addKeys(id, mode, k, st.getInt(k, 1));
            p.sendMessage(PisanCore.color(pre + "&eSMP başlangıç anahtarların verildi. &7/kasa ile aç."));
        }
    }

    public synchronized void saveKeys(boolean force) {
        if (!dirty && !force) return;
        YamlConfiguration y = new YamlConfiguration();
        for (var e : pending.entrySet()) for (var k : e.getValue().entrySet()) y.set(e.getKey() + "." + k.getKey(), k.getValue());
        for (UUID id : smpStarter) y.set(id + ".smp-starter", true);
        try { plugin.getDataFolder().mkdirs(); y.save(keysFile); dirty = false; }
        catch (IOException ex) { plugin.getLogger().severe("keys.yml kaydedilemedi: " + ex.getMessage()); }
    }

    // ---------------- acma ----------------
    public Reward roll(Crate c) {
        double t = c.totalWeight(), x = ThreadLocalRandom.current().nextDouble() * t, acc = 0;
        for (Reward r : c.rewards()) { acc += r.weight(); if (x < acc) return r; }
        return c.rewards().get(c.rewards().size() - 1);
    }

    public boolean open(Player p, Crate c) { return open(p, c, null, true, null); }

    /**
     * Kasayi acar. Odul hemen envantere girer; show ise paketi olana once acilis animasyonu, sonra odul yazisi gosterilir.
     * at: lobideki kasanin anahtari (yoksa animasyon oyuncunun onunde olur). after: gosteri bitince calisir.
     */
    public boolean open(Player p, Crate crate, String at, boolean show, Runnable after) {
        Crate c = crate.in(plugin.store().mode(p.getUniqueId()));
        if (c.rewards().isEmpty()) { p.sendMessage(PisanCore.color("&cBu kasa boş.")); return false; }
        if (!takeKey(p, c.id())) {
            p.sendMessage(PisanCore.color(plugin.getConfig().getString("messages.prefix", "") + "&cBu kasa için anahtarın yok. &7Taş jeneratöründe taş kırarak bulabilirsin."));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return false;
        }
        Reward r = roll(c);
        give(p, r);
        Runnable tell = () -> { if (p.isOnline()) announce(p, c, r); if (after != null && p.isOnline()) after.run(); };
        if (show && plugin.pack().has(p) && Rig.exists("kasa_" + c.id())) plugin.crateShow().play(p, c.id(), prize(c, r), at, tell); else tell.run();
        return true;
    }

    private ItemStack prize(Crate c, Reward r) { return r.item() != null ? r.item().clone() : new ItemStack(r.coins() > 0 ? Material.GOLD_INGOT : Material.PAPER); }

    private void announce(Player p, Crate c, Reward r) {
        String rn = rewardName(r);
        double chance = r.weight() / c.totalWeight() * 100.0;
        p.sendMessage(PisanCore.color(plugin.getConfig().getString("messages.prefix", "") + c.name() + " &7» &f" + rn
                + " &8(%" + String.format(Locale.ROOT, "%.2f", chance) + ")"));
        p.sendTitle(PisanCore.color(c.name()), PisanCore.color("&f" + rn), 5, 40, 10);
        p.playSound(p.getLocation(), chance < 5 ? Sound.UI_TOAST_CHALLENGE_COMPLETE : Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f);
        if (r.broadcast() || chance < 2)
            plugin.broadcast(plugin.store().mode(p.getUniqueId()), PisanCore.color(plugin.getConfig().getString("messages.prefix", "")
                    + "&6" + p.getName() + " &e" + c.name() + " &eaçtı ve &f" + rn + " &ekazandı!"));
    }

    private void give(Player p, Reward r) {
        if (r.item() != null) {
            for (ItemStack left : p.getInventory().addItem(r.item().clone()).values())
                p.getWorld().dropItemNaturally(p.getLocation(), left);
        }
        if (r.coins() > 0) plugin.store().deposit(p.getUniqueId(), r.coins());
        for (String cmd : r.commands()) Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("%player%", p.getName()));
    }

    public String rewardName(Reward r) {
        if (r.displayName() != null) return PisanCore.color(r.displayName());
        ItemStack i = r.item();
        ItemMeta m = i.getItemMeta();
        String base = m != null && m.hasDisplayName() ? m.getDisplayName() : pretty(i.getType().name());
        StringBuilder sb = new StringBuilder();
        if (i.getAmount() > 1) sb.append(i.getAmount()).append("x ");
        sb.append(base);
        Map<Enchantment, Integer> en = m instanceof EnchantmentStorageMeta esm ? esm.getStoredEnchants() : i.getEnchantments();
        if (!en.isEmpty()) {
            List<String> parts = new ArrayList<>();
            for (var e : en.entrySet()) parts.add(pretty(e.getKey().getKey().getKey()) + " " + roman(e.getValue()));
            sb.append(" §7(").append(String.join(", ", parts)).append(")");
        }
        return sb.toString();
    }

    public ItemStack previewIcon(Crate c, Reward r) {
        ItemStack icon = r.item() != null ? r.item().clone()
                : new ItemStack(r.coins() > 0 ? Material.GOLD_INGOT : Material.PAPER);
        ItemMeta m = icon.getItemMeta();
        if (r.item() == null) m.setDisplayName(PisanCore.color(r.displayName()));
        List<String> lore = m.hasLore() ? new ArrayList<>(m.getLore()) : new ArrayList<>();
        lore.add("");
        lore.add(PisanCore.color("&7Şans: &e%" + String.format(Locale.ROOT, "%.2f", r.weight() / c.totalWeight() * 100)));
        m.setLore(lore);
        m.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        icon.setItemMeta(m);
        return icon;
    }

    static String pretty(String s) {
        String[] w = s.toLowerCase(Locale.ROOT).split("_");
        StringBuilder sb = new StringBuilder();
        for (String x : w) if (!x.isEmpty()) sb.append(Character.toUpperCase(x.charAt(0))).append(x.substring(1)).append(' ');
        return sb.toString().trim();
    }

    static String roman(int n) {
        String[] r = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
        return n >= 0 && n < r.length ? r[n] : String.valueOf(n);
    }
}
