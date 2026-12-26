package tr.pisan.tutus.mixin;

import dev.codex.tacticalarsenal.client.render.Cs2MeshManager;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = Cs2MeshManager.class, remap = false)
public interface MeshAccess {
   @Invoker("hasMesh")
   static boolean pisan$hasMesh(String id) {
      throw new AssertionError();
   }

   @Invoker("muzzleAnchor")
   static Vector3fc pisan$muzzle(String id) {
      throw new AssertionError();
   }

   @Invoker("muzzleAnchor")
   static Vector3fc pisan$muzzle(String id, boolean positiveX) {
      throw new AssertionError();
   }
}
