// Kazma verisi: blok sertliği + doğru alet gereksinimi, eşyaların varsayılan "tool" bileşeni (etiket adlarıyla).
// Derle/çalıştır: javac -cp client.jar:libs/* DumpMining.java && java -cp .:client.jar:libs/* DumpMining mining.json
import java.io.*;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.level.block.Block;

public class DumpMining {
   public static void main(String[] a) throws Exception {
      SharedConstants.tryDetectVersion();
      Bootstrap.bootStrap();
      StringBuilder sb = new StringBuilder("{\"blocks\":[");
      int n = 0;
      for (Block b : BuiltInRegistries.BLOCK) {
         if (n++ > 0) sb.append(',');
         sb.append('[').append(f(b.defaultDestroyTime())).append(',').append(b.defaultBlockState().requiresCorrectToolForDrops() ? 1 : 0).append(']');
      }
      // Blok ses türleri (kır/adım/koy/vur/düş) — benzersiz liste + blok başına indeks
      List<String> st = new ArrayList<>(); Map<String,Integer> sti = new HashMap<>(); StringBuilder bi = new StringBuilder();
      int q = 0;
      for (Block b : BuiltInRegistries.BLOCK) {
         net.minecraft.world.level.block.SoundType t = b.defaultBlockState().getSoundType();
         String k = "[" + f(t.getVolume()) + "," + f(t.getPitch()) + ",\"" + t.getBreakSound().location().getPath() + "\",\"" + t.getStepSound().location().getPath() + "\",\"" + t.getPlaceSound().location().getPath() + "\",\"" + t.getHitSound().location().getPath() + "\",\"" + t.getFallSound().location().getPath() + "\"]";
         Integer id = sti.get(k); if (id == null) { id = st.size(); st.add(k); sti.put(k, id); }
         if (q++ > 0) bi.append(','); bi.append(id);
      }
      sb.append("],\"soundTypes\":[").append(String.join(",", st)).append("],\"blockSound\":[").append(bi).append("],\"tools\":{");
      int m = 0;
      // Etiketleri adıyla boş küme olarak çözen kayıt sağlayıcısı (gerçek içerik sunucudan update_tags ile gelir)
      net.minecraft.core.HolderLookup.Provider prov = new net.minecraft.core.HolderLookup.Provider() {
         public java.util.stream.Stream<net.minecraft.resources.ResourceKey<? extends net.minecraft.core.Registry<?>>> listRegistryKeys() { return BuiltInRegistries.REGISTRY.registryKeySet().stream().map(k -> (net.minecraft.resources.ResourceKey) k); }
         @SuppressWarnings("unchecked")
         public <T> Optional<net.minecraft.core.HolderLookup.RegistryLookup<T>> lookup(net.minecraft.resources.ResourceKey<? extends net.minecraft.core.Registry<? extends T>> key) {
            net.minecraft.core.Registry<T> reg = (net.minecraft.core.Registry<T>) BuiltInRegistries.REGISTRY.getValue((net.minecraft.resources.ResourceKey) key);
            if (reg == null) return Optional.of(new Fake<T>((net.minecraft.resources.ResourceKey) key));
            return Optional.of(new net.minecraft.core.HolderLookup.RegistryLookup.Delegate<T>() {
               public net.minecraft.core.HolderLookup.RegistryLookup<T> parent() { return reg; }
               public Optional<HolderSet.Named<T>> get(net.minecraft.tags.TagKey<T> tag) { return Optional.of(HolderSet.emptyNamed(reg, tag)); }
            });
         }
      };
      Map<Item, net.minecraft.core.component.DataComponentMap> comps = new HashMap<>();
      for (var pc : BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(prov)) pc.forEach((h, map) -> { if (h.value() instanceof Item i) comps.put(i, map); });
      for (Item it : BuiltInRegistries.ITEM) {
         var cm = comps.get(it); Tool t = cm == null ? null : cm.get(DataComponents.TOOL);
         if (t == null) continue;
         if (m++ > 0) sb.append(',');
         sb.append('"').append(BuiltInRegistries.ITEM.getKey(it).getPath()).append("\":{\"d\":").append(f(t.defaultMiningSpeed())).append(",\"r\":[");
         int k = 0;
         for (Tool.Rule r : t.rules()) {
            if (k++ > 0) sb.append(',');
            sb.append("{\"b\":");
            HolderSet<Block> hs = r.blocks();
            Optional<net.minecraft.tags.TagKey<Block>> tag = hs.unwrapKey();
            if (tag.isPresent()) sb.append('"').append('#').append(tag.get().location().getPath()).append('"');
            else { sb.append('['); int j = 0; for (Holder<Block> h : hs) { if (j++ > 0) sb.append(','); sb.append('"').append(BuiltInRegistries.BLOCK.getKey(h.value()).getPath()).append('"'); } sb.append(']'); }
            r.speed().ifPresent(s -> sb.append(",\"s\":").append(f(s)));
            r.correctForDrops().ifPresent(c -> sb.append(",\"c\":").append(c ? 1 : 0));
            sb.append('}');
         }
         sb.append("]}");
      }
      sb.append("}}");
      try (Writer w = new FileWriter(a[0])) { w.write(sb.toString()); }
      System.out.println("blocks " + n + " tools " + m);
   }
   static class Fake<T> implements net.minecraft.core.HolderLookup.RegistryLookup<T> {
      final net.minecraft.resources.ResourceKey<? extends net.minecraft.core.Registry<? extends T>> k;
      Fake(net.minecraft.resources.ResourceKey<? extends net.minecraft.core.Registry<? extends T>> k) { this.k = k; }
      public net.minecraft.resources.ResourceKey<? extends net.minecraft.core.Registry<? extends T>> key() { return k; }
      public com.mojang.serialization.Lifecycle registryLifecycle() { return com.mojang.serialization.Lifecycle.stable(); }
      public java.util.stream.Stream<Holder.Reference<T>> listElements() { return java.util.stream.Stream.empty(); }
      public java.util.stream.Stream<HolderSet.Named<T>> listTags() { return java.util.stream.Stream.empty(); }
      public Optional<Holder.Reference<T>> get(net.minecraft.resources.ResourceKey<T> id) { return Optional.of(Holder.Reference.createStandAlone(this, id)); }
      public Optional<HolderSet.Named<T>> get(net.minecraft.tags.TagKey<T> tag) { return Optional.of(HolderSet.emptyNamed(this, tag)); }
   }
   static String f(float d) { if (d > 1e30f) return "1e30"; if (d == (int) d) return Integer.toString((int) d); return String.format(Locale.ROOT, "%.4f", d).replaceAll("0+$", ""); }
}
