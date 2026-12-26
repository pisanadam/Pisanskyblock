package tr.pisan.tutus;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Matrix4f;

/** Modun kendi silah pozlarina gore gecis matrisleri. */
public final class Poses {
   public interface Old {
      void apply(PoseStack poses, String weapon, HumanoidArm arm, boolean dual);
   }

   public static Old old;

   private Poses() {
   }

   public static Matrix4f single(String weapon, HumanoidArm arm) {
      return get(weapon, arm, false);
   }

   public static Matrix4f dual(HumanoidArm arm) {
      return get("elite", arm, true);
   }

   private static Matrix4f get(String weapon, HumanoidArm arm, boolean dual) {
      PoseStack poses = new PoseStack();
      old.apply(poses, weapon, arm, dual);
      return Tutus.delta(weapon, arm, dual, poses.last().pose());
   }
}
