package com.pisan.bots;

import com.pisan.core.KingdomManager;
import com.pisan.core.PisanCore;
import org.bukkit.Location;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.*;

/** PisanCore'daki krallik ve gorev bilgisini okur (siniflar paket ici oldugu icin yansima ile). Degistirme hep oyuncu komutlariyla yapilir. */
final class Realm {

    record K(Object raw, String name, String tag, UUID king, Set<UUID> members, Set<UUID> officers, Set<Integer> land, int capital, double treasury, Location center, Set<String> allies, long shield) {
        boolean leads(UUID u) { return king.equals(u) || officers.contains(u); }
    }
    record W(K att, K def, long start, long end) { boolean active() { return System.currentTimeMillis() >= start; } }
    record Quest(String kind, int target, int progress, boolean weekly) { }

    final PisanCore core;
    private final Map<String, Field> fields = new HashMap<>();
    private Method of, ownerOf, kingdoms, warOf, claimCost, homeError, sellPrice; private Object quests, sell; private Method questGet;
    private com.pisan.core.WorldMap map;

    Realm(PisanCore core) {
        this.core = core;
        try {
            Class<?> c = KingdomManager.class;
            of = m(c, "of", UUID.class); ownerOf = m(c, "ownerOf", int.class); kingdoms = m(c, "kingdoms");
            for (Method x : c.getDeclaredMethods()) if (x.getName().equals("warOf")) { x.setAccessible(true); warOf = x; }
            for (Field f : PisanCore.class.getDeclaredFields()) if (f.getType().getSimpleName().equals("QuestManager")) { f.setAccessible(true); quests = f.get(core); } else if (f.getType().getSimpleName().equals("SellManager")) { f.setAccessible(true); sell = f.get(core); }
            for (Method x : c.getDeclaredMethods()) { if (x.getName().equals("claimCost")) { x.setAccessible(true); claimCost = x; } if (x.getName().equals("homeError")) { x.setAccessible(true); homeError = x; } if (x.getReturnType() == com.pisan.core.WorldMap.class && x.getParameterCount() == 0) { x.setAccessible(true); map = (com.pisan.core.WorldMap) x.invoke(km()); } }
            if (sell != null) sellPrice = m(sell.getClass(), "price", org.bukkit.inventory.ItemStack.class, String.class);
            if (quests != null) questGet = m(quests.getClass(), "get", UUID.class);
        } catch (ReflectiveOperationException e) { core.getLogger().warning("[PisanBots] krallik bilgisi okunamiyor: " + e); }
    }
    private static Method m(Class<?> c, String n, Class<?>... p) throws NoSuchMethodException { Method m = c.getDeclaredMethod(n, p); m.setAccessible(true); return m; }

    @SuppressWarnings("unchecked")
    private <T> T f(Object o, String n) {
        try {
            Field f = fields.computeIfAbsent(o.getClass().getName() + "." + n, k -> { try { Field x = o.getClass().getDeclaredField(n); x.setAccessible(true); return x; } catch (NoSuchFieldException e) { throw new IllegalStateException(e); } });
            return (T) f.get(o);
        } catch (IllegalAccessException e) { throw new IllegalStateException(e); }
    }
    private Object call(Method m, Object on, Object... a) { try { return m == null ? null : m.invoke(on, a); } catch (ReflectiveOperationException e) { return null; } }

    private K wrap(Object k) {
        if (k == null) return null;
        return new K(k, f(k, "name"), f(k, "tag"), f(k, "king"), f(k, "members"), f(k, "officers"), f(k, "land"), f(k, "capital"), f(k, "treasury"), f(k, "center"), f(k, "allies"), f(k, "shieldUntil"));
    }

    KingdomManager km() { return core.kingdoms(); }
    K of(UUID u) { return wrap(call(of, km(), u)); }
    K owner(int province) { return province < 0 ? null : wrap(call(ownerOf, km(), province)); }
    List<K> all() { List<K> l = new ArrayList<>(); Object c = call(kingdoms, km()); if (c instanceof Collection<?> x) for (Object o : x) l.add(wrap(o)); return l; }
    W war(K k) {
        Object w = k == null ? null : call(warOf, km(), k.raw);
        return w == null ? null : new W(wrap(f(w, "att")), wrap(f(w, "def")), f(w, "start"), f(w, "end"));
    }
    int province(Location l) { return km().provinceAt(l); }
    int cx(int id) { return map().centerX(id); }
    int cz(int id) { return map().centerZ(id); }
    com.pisan.core.WorldMap map() { return map; }
    /** Boss topragi: orada kazilmaz, ev ve krallik kurulmaz. */
    boolean boss(int id) { try { return id >= 0 && km().bossLand(id); } catch (NoSuchMethodError e) { return false; } }
    double claimCost(K k) { Object o = call(claimCost, km(), k.raw); return o instanceof Double d ? d : 1e9; }
    /** Bu bolgede birinin evi var mi (varsa orada krallik kurulamaz). */
    boolean homes(int id) { return boss(id) || call(homeError, km(), null, id) != null; }
    double price(org.bukkit.inventory.ItemStack it) { Object o = call(sellPrice, sell, it, "smp"); return o instanceof Double d ? d : 0; }

    double coins(UUID u) { return core.store().get(u, "smp"); }

    List<Quest> quests(UUID u) {
        List<Quest> out = new ArrayList<>();
        try {
            Object d = call(questGet, quests, u);
            if (d == null) return out;
            for (String s : List.of("daily", "weekly")) for (Object q : this.<List<Object>>f(d, s)) {
                boolean done = f(q, "done"); if (done) continue;
                out.add(new Quest(this.<Object>f(q, "kind").toString(), f(q, "target"), f(q, "progress"), s.equals("weekly")));
            }
        } catch (RuntimeException ignored) { }
        return out;
    }
}
