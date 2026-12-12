import java.io.*;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Her blok durumu için: çarpışma kutuları, ışık, opaklık, sıvı. Çıktı: blockdata.json */
public class DumpBlocks {
   public static void main(String[] a) throws Exception {
      SharedConstants.tryDetectVersion();
      Bootstrap.bootStrap();
      StringBuilder sb = new StringBuilder("[");
      int n = 0;
      for (BlockState s : Block.BLOCK_STATE_REGISTRY) {
         int id = Block.getId(s);
         if (id != n) throw new IllegalStateException("id " + id + " != " + n);
         if (n++ > 0) sb.append(',');
         StringBuilder boxes = new StringBuilder();
         for (AABB b : s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).toAabbs()) {
            if (boxes.length() > 0) boxes.append(',');
            boxes.append(String.format(Locale.ROOT, "%s,%s,%s,%s,%s,%s", f(b.minX), f(b.minY), f(b.minZ), f(b.maxX), f(b.maxY), f(b.maxZ)));
         }
         int flags = (s.canOcclude() ? 1 : 0) | (s.isAir() ? 2 : 0) | (!s.getFluidState().isEmpty() ? 4 : 0) | (s.getFluidState().is(net.minecraft.tags.FluidTags.LAVA) ? 8 : 0)
            | (s.isSolidRender() ? 16 : 0) | (s.liquid() ? 32 : 0);
         sb.append('[').append(flags).append(',').append(s.getLightEmission()).append(",[").append(boxes).append("]]");
      }
      sb.append(']');
      try (Writer w = new FileWriter(a[0])) { w.write(sb.toString()); }
      System.out.println("states " + n);
   }
   static String f(double d) { String s = String.format(Locale.ROOT, "%.4f", d); s = s.replaceAll("0+$", "").replaceAll("\\.$", ""); return s; }
}
