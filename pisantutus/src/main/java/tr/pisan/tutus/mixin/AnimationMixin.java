package tr.pisan.tutus.mixin;

import dev.codex.tacticalarsenal.client.animation.Bone;
import dev.codex.tacticalarsenal.client.animation.ClipPlayer;
import dev.codex.tacticalarsenal.client.animation.GunAnimationEngine;
import dev.codex.tacticalarsenal.client.animation.Transform;
import dev.codex.tacticalarsenal.gun.GunItem;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import tr.pisan.tutus.Tutus;

/** CS2'de kosarken silah yana yatmaz. */
@Mixin(value = GunAnimationEngine.class, remap = false)
public abstract class AnimationMixin {
   @ModifyVariable(method = "tick", at = @At("HEAD"), argsOnly = true, ordinal = 1)
   private boolean pisan$noSprintPose(boolean sprinting) {
      return false;
   }

   @Shadow
   private GunItem currentGun;

   /** Sarjor kaydinin kok hareketi goz uzayina cevrilir (rootTransform'daki ornekler: donatma, sarjor, ates). */
   @Redirect(method = "rootTransform", at = @At(value = "INVOKE", target = "Ldev/codex/tacticalarsenal/client/animation/ClipPlayer;sample(Ldev/codex/tacticalarsenal/client/animation/Bone;F)Ldev/codex/tacticalarsenal/client/animation/Transform;"))
   private Transform pisan$reloadRoot(ClipPlayer player, Bone bone, float partialTick) {
      Transform t = player.sample(bone, partialTick);
      return player == this.reloadPlayer && player.isPlaying() && Tutus.recorded(this.currentGun.definition().id()) ? Tutus.toView(t, Minecraft.getInstance().player.getMainArm()) : t;
   }

   @Shadow
   @Final
   private ClipPlayer reloadPlayer;
}
