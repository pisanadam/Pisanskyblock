package tr.pisan.tutus;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.codex.tacticalarsenal.client.animation.Bone;
import dev.codex.tacticalarsenal.client.animation.GunAnimationEngine;
import dev.codex.tacticalarsenal.client.animation.GunReloadAnimationLibrary;
import dev.codex.tacticalarsenal.client.animation.Transform;
import dev.codex.tacticalarsenal.client.settings.TacticalArsenalClientConfig;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.entity.player.PlayerModelType;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import tr.pisan.tutus.mixin.ClipAccess;
import tr.pisan.tutus.mixin.EngineAccess;
import tr.pisan.tutus.mixin.MeshAccess;

/**
 * CS2 tutusu. Olculer inc (Source birimi). Goz uzayi: +x sag, +y yukari, -z ileri. Silah modeli: +z namlu, +y yukari, +x sol.
 * Namlu noktalari modun GunVisualProfile tablosundaki CS2 "muzzle" noktalaridir (ileri, sag, asagi).
 */
public final class Tutus {
   private static final float INCH = 0.0254F;
   /** CS2 viewmodel_fov 60 (4:3'e gore; dikey 46,8 derece), Minecraft'ta el 70 derece dikey cizilir. */
   private static final float ZOOM = (float) (Math.tan(Math.toRadians(35.0)) / (Math.tan(Math.toRadians(30.0)) * 0.75));
   private static final float YAW = 2.0F;
   private static final float PITCH = -0.5F;
   private static final float BOB = 0.33F;

   /** namlu (ileri, sag, asagi) + sag elin ve sol elin silah ustundeki yeri (sol, yukari, ileri). */
   private record Grip(float[] muzzle, float[] right, float[] left) {
   }

   private static Grip g(double mf, double mr, double md, double ry, double rz, double lx, double ly, double lz) {
      return new Grip(new float[]{(float) mf, (float) mr, (float) md}, new float[]{0, (float) ry, (float) rz}, new float[]{(float) lx, (float) ly, (float) lz});
   }

   private static final Map<String, Grip> GRIPS = Map.ofEntries(
      Map.entry("desert_eagle", g(24.317, 3.83, 1.22, 0.3, -0.8, 1.1, 0.0, 0.6)),
      Map.entry("revolver", g(24.558, 3.634, 1.894, 0.3, -0.2, 1.1, 0.0, 1.2)),
      Map.entry("elite", g(23.752, 3.066, 1.754, 0.6, 1.2, 0, 0, 0)),
      Map.entry("fiveseven", g(22.214, 2.825, 1.692, 4.0, -0.6, 1.1, 3.7, 0.8)),
      Map.entry("cz75a", g(23.526, 2.805, 1.753, 1.8, 0.9, 1.1, 1.5, 2.3)),
      Map.entry("glock", g(21.775, 2.805, 1.975, -0.2, -0.6, 1.1, -0.5, 0.8)),
      Map.entry("tec9", g(27.931, 5.126, 3.697, 1.8, 4.6, 0.9, 1.5, 10.2)),
      Map.entry("hkp2000", g(21.32, 2.801, 1.704, 0.5, 2.7, 1.1, 0.2, 4.1)),
      Map.entry("usp_silencer", g(30.599, 2.8, 2.361, 1.0, 2.9, 1.1, 0.7, 4.3)),
      Map.entry("p250", g(21.729, 2.82, 1.623, 2.2, 1.2, 1.1, 1.9, 2.6)),
      Map.entry("mac10", g(28.289, 6.171, 3.444, -0.3, 4.8, 0.6, 0.7, 10.8)),
      Map.entry("p90", g(24.058, 5.247, 3.181, 1.6, 7.0, 0.6, 1.3, 12.2)),
      Map.entry("ump45", g(34.674, 5.162, 4.139, -0.7, 2.9, 0.4, 0.2, 14.7)),
      Map.entry("bizon", g(33.442, 5.107, 3.014, -1.4, -0.6, 0.6, -0.8, 12.5)),
      Map.entry("mp7", g(27.101, 5.278, 3.958, -1.3, -1.8, 0.4, -1.4, 4.7)),
      Map.entry("mp5sd", g(38.905, 5.166, 4.33, -1.0, -0.6, 0.5, 1.9, 11.5)),
      Map.entry("mp9", g(22.783, 4.759, 2.531, 1.9, 4.6, 0.4, 1.5, 10.2)),
      Map.entry("ak47", g(37.422, 4.938, 3.394, -1.5, -0.4, 0.5, 0.4, 14.5)),
      Map.entry("aug", g(29.957, 3.597, 2.666, 0.0, 0.1, 0.4, -0.2, 8.5)),
      Map.entry("awp", g(54.128, 5.022, 3.124, 4.8, 1.7, 0.5, 5.3, 16.5)),
      Map.entry("famas", g(36.464, 6.028, 4.783, -1.0, 4.2, 0.5, 0.7, 13.0)),
      Map.entry("g3sg1", g(45.492, 5.287, 4.119, 1.2, 14.3, 0.5, 3.3, 28.0)),
      Map.entry("galilar", g(34.673, 5.319, 3.601, -0.5, 2.5, 0.5, 1.0, 15.0)),
      Map.entry("m4a4", g(35.62, 4.975, 3.707, 7.9, 14.4, 0.5, 10.3, 26.5)),
      Map.entry("m4a1_silencer", g(46.463, 4.83, 3.374, 0.2, 0.0, 0.5, 2.3, 13.0)),
      Map.entry("scar20", g(44.474, 5.69, 4.37, 7.9, 14.7, 0.5, 10.1, 28.0)),
      Map.entry("sg556", g(40.466, 5.134, 3.871, -1.0, 3.2, 0.5, 0.5, 15.0)),
      Map.entry("ssg08", g(48.901, 5.688, 3.681, -0.3, 0.0, 0.5, 1.5, 14.0)),
      Map.entry("m249", g(52.925, 7.43, 3.928, -0.6, 0.0, 0.5, -0.2, 14.5)),
      Map.entry("negev", g(45.371, 7.503, 3.87, 0.3, -0.5, 0.4, 0.0, 14.9)),
      Map.entry("xm1014", g(39.73, 4.274, 4.177, -0.1, -2.4, 0.5, 0.9, 10.5)),
      Map.entry("mag7", g(39.795, 6.293, 5.04, 3.9, -0.1, 0.4, 5.6, 10.5)),
      Map.entry("sawedoff", g(35.318, 4.309, 2.752, -2.2, 2.0, 0.5, -1.2, 18.0)),
      Map.entry("nova", g(42.23, 4.268, 3.652, 0.9, 1.4, 0.5, 1.6, 16.5))
   );

   private Tutus() {
   }

   public static boolean has(String weapon) {
      return GRIPS.containsKey(weapon) && MeshAccess.pisan$hasMesh(weapon);
   }

   private static float side(HumanoidArm arm) {
      return arm == HumanoidArm.RIGHT ? 1.0F : -1.0F;
   }

   /** CS2 merceği: silah ve kok animasyonunun disina uygulanir. */
   public static Matrix4f lens() {
      return new Matrix4f().scaling(ZOOM, ZOOM, 1.0F);
   }

   /**
    * Minecraft'in yurume sallanmasi elde CS2'dekinden cok buyuktur; ucte birine indirilir. El uzayi kamera donusuyle baslar
    * (poz = kamera donusu * sallanma): kamera donusu oyuncunun bakisindan alinir, yalniz kalani azaltilir. Eskiden en yakin eksen
    * sayiliyordu; bakis bir eksene yakinken (or. guneye bakip yukari kaldirinca) kamera donusu de azaltiliyor, silah kayiyordu.
    */
   public static void calm(PoseStack poses, AbstractClientPlayer player, float partialTick) {
      Matrix4f now = new Matrix4f(poses.last().pose());
      Matrix4f base = new Matrix4f().rotationYXZ(
         (float) Math.PI - (float) Math.toRadians(player.getViewYRot(partialTick)), -(float) Math.toRadians(player.getViewXRot(partialTick)), 0.0F
      );
      Matrix4f bob = new Matrix4f(base).invert().mul(now);
      Quaternionf turn = bob.getNormalizedRotation(new Quaternionf());
      Vector3f shift = bob.getTranslation(new Vector3f());
      if (turn.w < 0.0F) {
         turn.set(-turn.x, -turn.y, -turn.z, -turn.w);
      }

      // sinir yok: bir esikte acilip kapanan azaltma, hizli donuste silahi bir karede yer degistirtir
      poses.mulPose(now.invert().mul(base.translate(shift.mul(BOB)).rotate(new Quaternionf().slerp(turn, BOB))));
   }

   /** Silah modelini CS2'deki yerine koyan matris (mercek haric). */
   private static Matrix4f place(String weapon, HumanoidArm arm, Vector3fc muzzle) {
      Grip grip = GRIPS.get(weapon);
      float side = side(arm);
      // ince silahlar tek namlu ucu noktasindan, digerleri de ayni noktadan asilir
      return new Matrix4f()
         .translate(side * grip.muzzle[1] * INCH, -grip.muzzle[2] * INCH, -grip.muzzle[0] * INCH)
         .rotateY((float) Math.toRadians(180.0F + side * YAW))
         .rotateX((float) Math.toRadians(PITCH))
         .translate(-muzzle.x(), -muzzle.y(), -muzzle.z());
   }

   private static Vector3fc muzzle(String weapon, HumanoidArm arm, boolean dual) {
      return dual ? MeshAccess.pisan$muzzle(weapon, arm == HumanoidArm.LEFT) : MeshAccess.pisan$muzzle(weapon);
   }

   /** Eski (modun) silah pozunu yenisine ceviren matris; animasyonlar bunun icinde aynen calisir. */
   public static Matrix4f delta(String weapon, HumanoidArm arm, boolean dual, Matrix4f oldPose) {
      Vector3fc muzzle = muzzle(weapon, arm, dual);
      return muzzle == null ? new Matrix4f() : place(weapon, arm, muzzle).mul(new Matrix4f(oldPose).invert());
   }

   /** Iki elli tutus; poses modun kok donusumu + delta icindedir. */
   public static void hands(AbstractClientPlayer player, String weapon, Matrix4f delta, float partialTick, PoseStack poses, SubmitNodeCollector collector, int light) {
      HumanoidArm main = player.getMainArm();
      Grip grip = GRIPS.get(weapon);
      Vector3fc muzzle = muzzle(weapon, main, false);
      if (muzzle == null) {
         return;
      }

      Matrix4f place = place(weapon, main, muzzle);
      Matrix4f back = new Matrix4f(delta).invert();
      boolean recorded = GunAnimationEngine.INSTANCE.isReloading() && recorded(weapon);
      for (boolean right : new boolean[]{true, false}) {
         HumanoidArm arm = right ? main : main.getOpposite();
         Vector3f palm = palm(right ? grip.right : grip.left, right, place, main);
         Transform bone = Transform.IDENTITY;
         if (recorded) {
            ClipAccess reload = reload();
            palm = Reload.palm(weapon, reload.pisan$clip(), time(reload, partialTick), main, right, palm, place);
         } else {
            bone = bone(right ? Bone.RIGHT_HAND : Bone.LEFT_HAND, main, partialTick);
         }

         hand(player, arm, palm, right, bone, back, poses, collector, light);
      }
   }

   public static void dualHand(AbstractClientPlayer player, HumanoidArm arm, Matrix4f delta, Transform bone, PoseStack poses, SubmitNodeCollector collector, int light) {
      Vector3fc muzzle = muzzle("elite", arm, true);
      if (muzzle != null) {
         float[] at = GRIPS.get("elite").right.clone();
         at[0] = muzzle.x() / INCH;
         hand(player, arm, palm(at, true, place("elite", arm, muzzle), arm), true, bone, new Matrix4f(delta).invert(), poses, collector, light);
      }
   }

   /**
    * Sarjor kayitlari CS2'nin goz merkezli hareketleridir ama eksenleri +x sol, +z ileri; mod bunlari cevirmeden kullaniyor
    * (silah ekrandan cikiyor). Y ekseninde yarim tur ile goz uzayina cevrilir; solakta sag-sol aynalanir.
    */
   public static Transform toView(Transform t, HumanoidArm main) {
      if (main == HumanoidArm.LEFT) {
         return new Transform(
            new Vector3f(t.translation().x(), t.translation().y(), -t.translation().z()),
            new Quaternionf(-t.rotation().x(), -t.rotation().y(), t.rotation().z(), t.rotation().w()), t.scale());
      }

      return new Transform(
         new Vector3f(-t.translation().x(), t.translation().y(), -t.translation().z()),
         new Quaternionf(-t.rotation().x(), t.rotation().y(), -t.rotation().z(), t.rotation().w()), t.scale());
   }

   public static boolean recorded(String weapon) {
      return !weapon.equals("elite") && has(weapon) && GunReloadAnimationLibrary.hasClip(weapon);
   }

   static Matrix4f matrix(Transform t) {
      return new Matrix4f().translate(t.translation()).rotate(new Quaternionf(t.rotation())).scale(t.scale());
   }

   private static ClipAccess reload() {
      return (ClipAccess) (Object) ((EngineAccess) (Object) GunAnimationEngine.INSTANCE).pisan$reload();
   }

   private static float time(ClipAccess reload, float partialTick) {
      return Math.min(reload.pisan$clip().durationSeconds(), reload.pisan$elapsed() + Math.max(0.0F, partialTick) / 20.0F);
   }

   /** Sarjor ya da mekanizmanin kayitli hareketi, silah modelinin kendi uzayinda. */
   public static Matrix4f part(String weapon, HumanoidArm arm, Bone bone, float partialTick) {
      ClipAccess reload = reload();
      return Reload.move(reload.pisan$clip(), bone, time(reload, partialTick), arm, place(weapon, arm, muzzle(weapon, arm, false)));
   }

   private static Transform bone(Bone bone, HumanoidArm main, float partialTick) {
      Transform t = GunAnimationEngine.INSTANCE.boneTransform(bone, partialTick);
      return main == HumanoidArm.RIGHT ? t : new Transform(
         new Vector3f(-t.translation().x(), t.translation().y(), t.translation().z()),
         new Quaternionf(t.rotation().x(), -t.rotation().y(), -t.rotation().z(), t.rotation().w()), t.scale());
   }

   private static Vector3f palm(float[] at, boolean grip, Matrix4f place, HumanoidArm main) {
      return place.transformPosition(new Vector3f((grip ? at[0] : side(main) * at[0]) * INCH, at[1] * INCH, at[2] * INCH));
   }

   private static void hand(
      AbstractClientPlayer player, HumanoidArm arm, Vector3f palm, boolean grip, Transform bone, Matrix4f back,
      PoseStack poses, SubmitNodeCollector collector, int light
   ) {
      float side = side(arm);
      // dirsekten ele dogru yon: sag kol sag alttan, sol kol sol alttan gelir
      Vector3f y = grip ? new Vector3f(-side * 0.30F, 0.42F, -0.86F) : new Vector3f(-side * 0.52F, 0.50F, -0.70F);
      y.normalize();
      Vector3f z = new Vector3f(0, 1, 0).sub(new Vector3f(y).mul(y.y)).normalize();
      Vector3f x = new Vector3f(y).cross(z);
      boolean slim = player.getSkin().model() == PlayerModelType.SLIM;
      float size = TacticalArsenalClientConfig.handScale() / 0.6F;
      float width = 0.40F * size;
      float length = 0.78F;
      float zr = side * 0.1F;
      Matrix4f local = new Matrix4f().translate(-side * 5.0F / 16.0F, 2.0F / 16.0F, 0.0F).rotateZ(zr);
      Matrix4f m = new Matrix4f()
         .translate(palm)
         .mul(new Matrix4f(x.x, x.y, x.z, 0, y.x, y.y, y.z, 0, z.x, z.y, z.z, 0, 0, 0, 0, 1))
         .translate(0.0F, 1.7F * INCH, 0.0F)
         .scale(width, length, width)
         .translate(slim ? side * 0.5F / 16.0F : side * 1.0F / 16.0F, -10.0F / 16.0F, 0.0F)
         .mul(local.invert());
      poses.pushPose();
      poses.mulPose(back);
      poses.translate(bone.translation().x(), bone.translation().y(), bone.translation().z());
      poses.mulPose(new Matrix4f().rotation(new Quaternionf(bone.rotation())));
      poses.scale(bone.scale().x(), bone.scale().y(), bone.scale().z());
      poses.mulPose(m);
      @SuppressWarnings("unchecked")
      AvatarRenderer<AbstractClientPlayer> renderer = (AvatarRenderer<AbstractClientPlayer>) Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player);
      var skin = player.getSkin().body().texturePath();
      if (arm == HumanoidArm.RIGHT) {
         renderer.renderRightHand(poses, collector, light, skin, player.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE));
      } else {
         renderer.renderLeftHand(poses, collector, light, skin, player.isModelPartShown(PlayerModelPart.LEFT_SLEEVE));
      }

      poses.popPose();
   }
}
