package tr.pisan.tutus.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.codex.tacticalarsenal.client.animation.GunAnimationEngine;
import dev.codex.tacticalarsenal.client.render.GunHandsRenderer;
import dev.codex.tacticalarsenal.gun.GunDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tr.pisan.tutus.Tutus;
import tr.pisan.tutus.Poses;

@Mixin(value = GunHandsRenderer.class, remap = false)
public abstract class HandsMixin {
   @Shadow
   private static boolean handsUnavailable(AbstractClientPlayer player) {
      throw new AssertionError();
   }

   @Inject(method = "render", at = @At("HEAD"), cancellable = true)
   private static void pisan$twoHands(AbstractClientPlayer player, GunDefinition gun, float partialTick, PoseStack poses, SubmitNodeCollector collector, int light, CallbackInfo ci) {
      if (!gun.id().equals("elite") && Tutus.has(gun.id())) {
         ci.cancel();
         if (!handsUnavailable(player)) {
            Tutus.hands(player, gun.id(), Poses.single(gun.id(), player.getMainArm()), partialTick, poses, collector, light);
         }
      }
   }

   @Inject(method = "renderDualHand", at = @At("HEAD"), cancellable = true)
   private static void pisan$dualHand(AbstractClientPlayer player, HumanoidArm arm, float partialTick, PoseStack poses, SubmitNodeCollector collector, int light, CallbackInfo ci) {
      if (Tutus.has("elite")) {
         ci.cancel();
         if (!handsUnavailable(player)) {
            Tutus.dualHand(player, arm, Poses.dual(arm), GunAnimationEngine.INSTANCE.dualWieldHandTransform(arm, partialTick), poses, collector, light);
         }
      }
   }
}
