package com.pisan.bots;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.inventory.*;

import java.util.*;

/** Tezgah isi: sunucunun kendi tariflerini kullanir, malzemeyi envanterden duser. Eksik ara malzemeyi (tahta, cubuk...) once kendisi uretir. */
final class Craft {
    private final Bot b;
    private static final Map<Material, List<Recipe>> CACHE = new HashMap<>();

    Craft(Bot b) { this.b = b; }

    private static List<Recipe> recipes(Material m) {
        return CACHE.computeIfAbsent(m, k -> {
            List<Recipe> l = new ArrayList<>();
            for (Recipe r : Bukkit.getRecipesFor(new ItemStack(k))) if (r instanceof ShapedRecipe || r instanceof ShapelessRecipe) l.add(r);
            l.sort(Comparator.comparingInt(r -> choices(r).size()));
            return l;
        });
    }
    private static List<RecipeChoice> choices(Recipe r) {
        List<RecipeChoice> l = new ArrayList<>();
        if (r instanceof ShapedRecipe s) { for (String row : s.getShape()) for (char c : row.toCharArray()) { RecipeChoice x = s.getChoiceMap().get(c); if (x != null) l.add(x); } }
        else if (r instanceof ShapelessRecipe s) for (RecipeChoice x : s.getChoiceList()) if (x != null) l.add(x);
        return l;
    }
    private static boolean big(Recipe r) {
        if (r instanceof ShapedRecipe s) { if (s.getShape().length > 2) return true; for (String row : s.getShape()) if (row.length() > 2) return true; return false; }
        return choices(r).size() > 4;
    }

    /** n tane olacak sekilde uretir (eldekiler sayilir). Olmazsa false; malzeme bosa harcanmaz. */
    boolean make(Material m, int n) {
        for (int i = 0; i < 40 && b.hands.count(m) < n; i++) {
            Recipe r = b.until(() -> Optional.ofNullable(plan(m, stock(), new ArrayDeque<>(), 0))).orElse(null);
            if (r == null) return b.hands.count(m) >= n;
            int before = b.hands.count(m);
            if (!run(m, 0) || b.hands.count(m) <= before) return false;
        }
        return b.hands.count(m) >= n;
    }
    /** Simdi, elimdekiyle yapilabilir mi. */
    boolean can(Material m) { return b.until(() -> plan(m, stock(), new ArrayDeque<>(), 0) != null); }

    private Map<Material, Integer> stock() {
        Map<Material, Integer> s = new HashMap<>();
        for (int i = 0; i < 36; i++) { ItemStack it = b.hands.inv().getItem(i); if (it != null && plain(it)) s.merge(it.getType(), it.getAmount(), Integer::sum); }
        return s;
    }
    static boolean plain(ItemStack it) { return !it.hasItemMeta() || it.getItemMeta().getPersistentDataContainer().isEmpty() && !it.getItemMeta().hasDisplayName(); }

    /** Tarif bulunur ve stoktan dusulurse o tarif doner (stok kopyasi degisir). */
    private Recipe plan(Material m, Map<Material, Integer> stock, Deque<Material> busy, int depth) {
        if (depth > 3 || busy.contains(m)) return null;
        busy.push(m);
        try {
            for (Recipe r : recipes(m)) {
                Map<Material, Integer> s = new HashMap<>(stock);
                if (take(r, s, busy, depth)) { s.merge(m, r.getResult().getAmount(), Integer::sum); stock.clear(); stock.putAll(s); return r; }
            }
            return null;
        } finally { busy.pop(); }
    }
    private boolean take(Recipe r, Map<Material, Integer> s, Deque<Material> busy, int depth) {
        for (RecipeChoice c : choices(r)) {
            Material got = pick(c, s);
            if (got == null) {
                for (Material x : options(c)) { if (!worth(x)) continue; if (plan(x, s, busy, depth + 1) != null) { got = x; break; } }
                if (got == null) return false;
            }
            int left = s.merge(got, -1, Integer::sum);
            if (left <= 0) s.remove(got);
        }
        return true;
    }
    /** Ara urun olarak uretmeye deger esyalar (blok-kulce donusumleri dolasip durmasin). */
    private static boolean worth(Material m) { return m == Material.STICK || Tag.PLANKS.isTagged(m) || Tag.WOODEN_SLABS.isTagged(m) || m == Material.PAPER || m == Material.IRON_NUGGET || m == Material.TORCH || Tag.WOOL.isTagged(m) || m == Material.STONE_BRICKS || m == Material.WHITE_WOOL || m.name().endsWith("_DYE") || m == Material.IRON_NUGGET || m.name().startsWith("POLISHED_"); }
    private static List<Material> options(RecipeChoice c) {
        if (c instanceof RecipeChoice.MaterialChoice x) return x.getChoices();
        if (c instanceof RecipeChoice.ExactChoice x) { List<Material> l = new ArrayList<>(); for (ItemStack i : x.getChoices()) l.add(i.getType()); return l; }
        return List.of();
    }
    private static Material pick(RecipeChoice c, Map<Material, Integer> s) {
        Material best = null; int n = 0;
        for (Material m : options(c)) { int k = s.getOrDefault(m, 0); if (k > n) { n = k; best = m; } }
        return best;
    }

    private boolean run(Material m, int depth) {
        Recipe r = b.until(() -> Optional.ofNullable(plan(m, stock(), new ArrayDeque<>(), depth))).orElse(null);
        if (r == null || depth > 3) return false;
        if (big(r)) { if (!b.life.table()) return false; r = b.until(() -> Optional.ofNullable(plan(m, stock(), new ArrayDeque<>(), depth))).orElse(null); if (r == null) return false; }
        Recipe rr = r;
        for (int guard = 0; guard < 12; guard++) { // eksik ara urunler
            Map<Material, Integer> s = b.until(this::stock);
            Material need = null;
            for (RecipeChoice c : choices(r)) {
                Material got = pick(c, s);
                if (got == null) { for (Material x : options(c)) if (worth(x) && b.until(() -> plan(x, stock(), new ArrayDeque<>(), depth + 1) != null)) { need = x; break; } if (need == null) return false; break; }
                if (s.merge(got, -1, Integer::sum) <= 0) s.remove(got);
            }
            if (need == null) break;
            if (!run(need, depth + 1)) return false;
        }
        b.sleep(6 + b.body.getRandom().nextInt(10));
        return b.until(() -> {
            Map<Material, Integer> s = stock(); List<Material> use = new ArrayList<>();
            for (RecipeChoice c : choices(rr)) { Material got = pick(c, s); if (got == null) return false; use.add(got); if (s.merge(got, -1, Integer::sum) <= 0) s.remove(got); }
            for (Material x : use) remove(x, 1);
            give(rr.getResult().clone());
            b.body.getBukkitEntity().swingMainHand();
            return true;
        });
    }

    void remove(Material m, int n) {
        var v = b.hands.inv();
        for (int i = 35; i >= 0 && n > 0; i--) {
            ItemStack it = v.getItem(i);
            if (it == null || it.getType() != m || !plain(it)) continue;
            int k = Math.min(n, it.getAmount()); n -= k;
            if (k == it.getAmount()) v.setItem(i, null); else { it.setAmount(it.getAmount() - k); v.setItem(i, it); }
        }
    }
    void give(ItemStack it) { for (ItemStack rest : b.hands.inv().addItem(it).values()) b.player().getWorld().dropItem(b.player().getLocation(), rest); }
}
