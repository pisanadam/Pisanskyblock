package tr.pisan.tutus.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.codex.tacticalarsenal.client.animation.Bone;
import dev.codex.tacticalarsenal.client.animation.GunAnimationEngine;
import dev.codex.tacticalarsenal.client.animation.Transform;
import dev.codex.tacticalarsenal.client.compat.HandItemRenderer;
import dev.codex.tacticalarsenal.client.render.GunViewmodelRenderer;
import dev.codex.tacticalarsenal.gun.GunItem;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tr.pisan.tutus.Poses;
import tr.pisan.tutus.Tutus;

/** Kok animasyondan hemen sonra eski poz -> CS2 pozu gecisini ekler; geri kalan butun cizim kodu ayni kalir. */
@Mixin(value = GunViewmodelRenderer.class, remap = false)
public abstract class ViewmodelMixin {
   @Unique
   private static final String APPLY = "Ldev/codex/tacticalarsenal/client/render/GunViewmodelRenderer;apply(Lcom/mojang/blaze3d/vertex/PoseStack;Ldev/codex/tacticalarsenal/client/animation/Transform;)V";

   @Shadow
   private static void apply(PoseStack poses, Transform transform) {
      throw new AssertionError();
   }

   @Shadow
   private static void applyImportedWeaponPose(PoseStack poses, String weaponId, HumanoidArm arm) {
      throw new AssertionError();
   }

   @Shadow
   private static void applyImportedBerettaPose(PoseStack poses, String weaponId, HumanoidArm arm, boolean positiveX) {
      throw new AssertionError();
   }

   @Shadow
   private static void applyImportedAction(PoseStack poses, Transform transform) {
      throw new AssertionError();
   }

   @Inject(method = "<clinit>", at = @At("TAIL"))
   private static void pisan$init(CallbackInfo ci) {
      Poses.old = (poses, weapon, arm, dual) -> {
         if (dual) {
            applyImportedBerettaPose(poses, weapon, arm, arm == HumanoidArm.LEFT);
         } else {
            applyImportedWeaponPose(poses, weapon, arm);
         }
      };
   }

   @Unique
   private static void pisan$single(PoseStack poses, Transform root, AbstractClientPlayer player, String id, float pt) {
      boolean ours = !id.equals("elite") && Tutus.has(id);
      if (ours) {
         Tutus.calm(poses, player, pt);
         poses.mulPose(Tutus.lens());
      }
      apply(poses, root);
      if (ours) {
         poses.mulPose(Poses.single(id, player.getMainArm()));
      }
   }

   /** Sarjor (ordinal 2) ve mekanizma: doldururken kayitli CS2 hareketi, digerinde modun kendi hareketi. */
   @Redirect(method = "render", at = @At(value = "INVOKE", target = APPLY, ordinal = 2))
   private static void pisan$magazine(PoseStack poses, Transform t, HandItemRenderer r, AbstractClientPlayer player, ItemStack stack, float pt, PoseStack p, SubmitNodeCollector c, int light) {
      String id = ((GunItem) stack.getItem()).definition().id();
      if (GunAnimationEngine.INSTANCE.isReloading() && Tutus.recorded(id)) {
         poses.mulPose(Tutus.part(id, player.getMainArm(), Bone.MAGAZINE, pt));
      } else {
         apply(poses, t);
      }
   }

   @Redirect(method = "render", at = @At(value = "INVOKE", target = "Ldev/codex/tacticalarsenal/client/render/GunViewmodelRenderer;applyImportedAction(Lcom/mojang/blaze3d/vertex/PoseStack;Ldev/codex/tacticalarsenal/client/animation/Transform;)V"))
   private static void pisan$action(PoseStack poses, Transform t, HandItemRenderer r, AbstractClientPlayer player, ItemStack stack, float pt, PoseStack p, SubmitNodeCollector c, int light) {
      String id = ((GunItem) stack.getItem()).definition().id();
      if (GunAnimationEngine.INSTANCE.isReloading() && Tutus.recorded(id)) {
         poses.mulPose(Tutus.part(id, player.getMainArm(), Bone.ACTION, pt));
      } else {
         applyImportedAction(poses, t);
      }
   }

   @Redirect(method = "render", at = @At(value = "INVOKE", target = APPLY, ordinal = 0))
   private static void pisan$hands(PoseStack poses, Transform root, HandItemRenderer r, AbstractClientPlayer player, ItemStack stack, float pt, PoseStack p, SubmitNodeCollector c, int light) {
      pisan$single(poses, root, player, ((GunItem) stack.getItem()).definition().id(), pt);
   }

   @Redirect(method = "render", at = @At(value = "INVOKE", target = APPLY, ordinal = 1))
   private static void pisan$weapon(PoseStack poses, Transform root, HandItemRenderer r, AbstractClientPlayer player, ItemStack stack, float pt, PoseStack p, SubmitNodeCollector c, int light) {
      pisan$single(poses, root, player, ((GunItem) stack.getItem()).definition().id(), pt);
   }

   /** Yeni yerde silah gozden daha uzak; doldurma savrulmasi yarilanmazsa ekrandan cikar. */
   @Redirect(method = "renderImportedBeretta", at = @At(value = "INVOKE", target = APPLY, ordinal = 1))
   private static void pisan$berettaReload(PoseStack poses, Transform t) {
      apply(poses, Tutus.has("elite") ? Transform.blend(Transform.IDENTITY, t, 0.5F) : t);
   }

   @Redirect(method = "renderImportedBeretta", at = @At(value = "INVOKE", target = APPLY, ordinal = 2))
   private static void pisan$beretta(PoseStack poses, Transform fire, AbstractClientPlayer player, String id, HumanoidArm arm, Transform root, float pt, PoseStack p, SubmitNodeCollector c, int light) {
      apply(poses, fire);
      if (Tutus.has(id)) {
         poses.mulPose(Tutus.lens().mul(Poses.dual(arm)));
      }
   }

   /** Mermi izi yeni namlu ucundan ciksin. */
   @Redirect(method = "firstPersonMuzzle", at = @At(value = "INVOKE", target = APPLY, ordinal = 3))
   private static void pisan$muzzleRoot(PoseStack poses, Transform root, LocalPlayer player, GunItem gun, int patternIndex, float partialTick) {
      if (Tutus.has(gun.definition().id())) {
         poses.mulPose(Tutus.lens());
      }
      apply(poses, root);
   }

   @Redirect(method = "firstPersonMuzzle", at = @At(value = "INVOKE", target = "Ldev/codex/tacticalarsenal/client/render/GunViewmodelRenderer;applyImportedWeaponPose(Lcom/mojang/blaze3d/vertex/PoseStack;Ljava/lang/String;Lnet/minecraft/world/entity/HumanoidArm;)V"))
   private static void pisan$muzzle(PoseStack poses, String id, HumanoidArm arm) {
      if (Tutus.has(id)) {
         poses.mulPose(Poses.single(id, arm));
      }
      applyImportedWeaponPose(poses, id, arm);
   }

   @Redirect(method = "firstPersonMuzzle", at = @At(value = "INVOKE", target = "Ldev/codex/tacticalarsenal/client/render/GunViewmodelRenderer;applyImportedBerettaPose(Lcom/mojang/blaze3d/vertex/PoseStack;Ljava/lang/String;Lnet/minecraft/world/entity/HumanoidArm;Z)V"))
   private static void pisan$dualMuzzle(PoseStack poses, String id, HumanoidArm arm, boolean positiveX) {
      if (Tutus.has(id)) {
         poses.mulPose(Tutus.lens().mul(Poses.dual(arm)));
      }
      applyImportedBerettaPose(poses, id, arm, positiveX);
   }
}
