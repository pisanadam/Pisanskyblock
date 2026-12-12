// İstemci jar'ından tüm varlık model katmanlarını JSON'a döker (geometri + UV, vanilla birebir).
// Derle/çalıştır: javac -cp client.jar:libs/* DumpModels.java && java -cp .:client.jar:libs/* DumpModels out.json
import java.io.*;
import java.lang.reflect.*;
import java.util.*;

public class DumpModels {
    static Field f(Class<?> c, String n) throws Exception { Field x = c.getDeclaredField(n); x.setAccessible(true); return x; }
    static String num(float v) { if (Float.isNaN(v) || Float.isInfinite(v)) return "0"; if (v == (int) v) return Integer.toString((int) v); return String.format(Locale.ROOT, "%.4f", v).replaceAll("0+$", "").replaceAll("\\.$", "").replace("-0", "-0").replaceAll("^-0$", "0"); }

    public static void main(String[] a) throws Exception {
        Class<?> sc = Class.forName("net.minecraft.SharedConstants");
        try { sc.getMethod("tryDetectVersion").invoke(null); } catch (Throwable t) { }
        try { Class.forName("net.minecraft.server.Bootstrap").getMethod("bootStrap").invoke(null); } catch (Throwable t) { System.err.println("bootstrap: " + t); }
        Map<?, ?> roots = (Map<?, ?>) Class.forName("net.minecraft.client.model.geom.LayerDefinitions").getMethod("createRoots").invoke(null);
        Class<?> ld = Class.forName("net.minecraft.client.model.geom.builders.LayerDefinition");
        Class<?> mp = Class.forName("net.minecraft.client.model.geom.ModelPart");
        Class<?> mat = Class.forName("net.minecraft.client.model.geom.builders.MaterialDefinition");
        StringBuilder sb = new StringBuilder("{");
        boolean first = true; int n = 0;
        List<Map.Entry<?, ?>> es = new ArrayList<>(roots.entrySet());
        es.sort(Comparator.comparing(e -> e.getKey().toString()));
        for (Map.Entry<?, ?> e : es) {
            Object def = e.getValue(); Object part;
            try { part = ld.getMethod("bakeRoot").invoke(def); } catch (Throwable t) { System.err.println("atla " + e.getKey() + " " + t); continue; }
            Object m = f(ld, "material").get(def);
            int tw = 64, th = 32;
            for (Field x : mat.getDeclaredFields()) { x.setAccessible(true); if (x.getType() == int.class) { if (x.getName().startsWith("x")) tw = x.getInt(m); else th = x.getInt(m); } }
            if (!first) sb.append(","); first = false;
            sb.append("\n\"").append(e.getKey().toString()).append("\":{\"tw\":").append(tw).append(",\"th\":").append(th).append(",\"root\":");
            part(sb, mp, part); sb.append("}"); n++;
        }
        sb.append("\n}");
        try (Writer w = new OutputStreamWriter(new FileOutputStream(a[0]), "UTF-8")) { w.write(sb.toString()); }
        System.out.println("katman " + n);
    }

    static void part(StringBuilder sb, Class<?> mp, Object p) throws Exception {
        sb.append("{\"p\":[");
        String[] fs = {"x", "y", "z", "xRot", "yRot", "zRot", "xScale", "yScale", "zScale"};
        for (int i = 0; i < fs.length; i++) { if (i > 0) sb.append(","); sb.append(num(mp.getField(fs[i]).getFloat(p))); }
        sb.append("]");
        List<?> cubes = (List<?>) f(mp, "cubes").get(p);
        if (!cubes.isEmpty()) {
            sb.append(",\"q\":[");
            boolean fq = true;
            for (Object c : cubes) {
                Object[] polys = (Object[]) c.getClass().getField("polygons").get(c);
                for (Object poly : polys) {
                    Object[] vs = (Object[]) poly.getClass().getMethod("vertices").invoke(poly);
                    if (!fq) sb.append(","); fq = false;
                    sb.append("[");
                    for (int i = 0; i < vs.length; i++) {
                        Object v = vs[i]; Class<?> vc = v.getClass();
                        if (i > 0) sb.append(",");
                        sb.append(num((float) vc.getMethod("x").invoke(v))).append(",").append(num((float) vc.getMethod("y").invoke(v))).append(",").append(num((float) vc.getMethod("z").invoke(v)))
                          .append(",").append(num((float) vc.getMethod("u").invoke(v))).append(",").append(num((float) vc.getMethod("v").invoke(v)));
                    }
                    sb.append("]");
                }
            }
            sb.append("]");
        }
        Map<?, ?> ch = (Map<?, ?>) f(mp, "children").get(p);
        if (!ch.isEmpty()) {
            sb.append(",\"c\":{"); boolean fc = true;
            for (Map.Entry<?, ?> e : ch.entrySet()) { if (!fc) sb.append(","); fc = false; sb.append("\"").append(e.getKey()).append("\":"); part(sb, mp, e.getValue()); }
            sb.append("}");
        }
        sb.append("}");
    }
}
