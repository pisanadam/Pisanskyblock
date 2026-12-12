import java.lang.reflect.*;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.network.syncher.EntityDataAccessor;

/** Varlık veri alanlarının numaraları (sınıf.ALAN=id). */
public class DumpData {
   public static void main(String[] a) throws Exception {
      SharedConstants.tryDetectVersion();
      Bootstrap.bootStrap();
      for (String cn : a) {
         Class<?> c = Class.forName(cn);
         for (Field f : c.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) && EntityDataAccessor.class.isAssignableFrom(f.getType())) {
               f.setAccessible(true);
               EntityDataAccessor<?> acc = (EntityDataAccessor<?>)f.get(null);
               System.out.println(c.getSimpleName() + "." + f.getName() + "=" + acc.id());
            }
         }
      }
   }
}
