import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.EntityType;

/** Varlık türü boyutları: id ad genişlik yükseklik göz. */
public class DumpEntities {
   public static void main(String[] a) {
      SharedConstants.tryDetectVersion();
      Bootstrap.bootStrap();
      StringBuilder sb = new StringBuilder("[");
      for (EntityType<?> t : BuiltInRegistries.ENTITY_TYPE) {
         int id = BuiltInRegistries.ENTITY_TYPE.getId(t);
         if (sb.length() > 1) sb.append(',');
         sb.append(String.format(java.util.Locale.ROOT, "[%d,\"%s\",%.3f,%.3f,%.3f]", id, BuiltInRegistries.ENTITY_TYPE.getKey(t).getPath(), t.getWidth(), t.getHeight(), t.getDimensions().eyeHeight()));
      }
      System.out.println("ENTJSON" + sb + "]");
   }
}
