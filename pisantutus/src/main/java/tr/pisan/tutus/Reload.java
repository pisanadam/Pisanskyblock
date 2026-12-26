package tr.pisan.tutus;

import dev.codex.tacticalarsenal.client.animation.AnimationClip;
import dev.codex.tacticalarsenal.client.animation.Bone;
import dev.codex.tacticalarsenal.client.animation.Transform;
import java.util.Map;
import java.util.Set;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Sarjor degistirirken elin yeri. Kayitlardaki parmak kemigi izi Minecraft'in blok koluna uymadigi icin el, silahin parcalarina baglanir:
 * once sarjore gider ve onu tasir, sonra mekanizmayi ceker, sonra kundaga doner. Zamanlar oynayan kayittan okunur.
 */
final class Reload {
   private static final float INCH = 0.0254F;
   /** Elin sarjordeki ve mekanizmadaki yeri: silah modelinde inc (sol, yukari, ileri). */
   private static final Map<String, float[]> PARTS = Map.ofEntries(
      Map.entry("ak47", new float[]{0.3F, -4.7F, 8.7F, -1.6F, 2.7F, 8.6F}),
      Map.entry("aug", new float[]{0.3F, -4.4F, -3.4F, 2.0F, 4.3F, 7.0F}),
      Map.entry("awp", new float[]{0.3F, 5.1F, 8.5F, -2.5F, 7.7F, 5.0F}),
      Map.entry("bizon", new float[]{0.3F, -0.4F, 10.8F, -1.9F, 2.9F, 5.5F}),
      Map.entry("cz75a", new float[]{0.3F, 0.1F, 4.4F, 1.7F, 3.5F, 1.9F}),
      Map.entry("desert_eagle", new float[]{0.3F, -1.0F, 0.2F, 1.7F, 2.5F, -0.2F}),
      Map.entry("famas", new float[]{0.3F, -4.2F, -0.5F, 1.0F, 3.6F, 5.0F}),
      Map.entry("fiveseven", new float[]{0.3F, 2.8F, -0.4F, 1.7F, 5.2F, -0.3F}),
      Map.entry("g3sg1", new float[]{0.3F, 0.1F, 21.3F, 0.7F, 7.0F, 31.1F}),
      Map.entry("galilar", new float[]{0.3F, -3.7F, 10.1F, 1.5F, 3.5F, 9.2F}),
      Map.entry("glock", new float[]{0.3F, -1.3F, -0.1F, 1.7F, 0.9F, -0.2F}),
      Map.entry("hkp2000", new float[]{0.3F, -0.6F, 3.3F, 1.7F, 2.0F, 3.2F}),
      Map.entry("m249", new float[]{0.6F, -4.0F, 6.0F, -0.9F, 1.0F, 6.0F}),
      Map.entry("m4a1_silencer", new float[]{0.3F, -2.2F, 6.4F, -1.0F, 5.9F, -0.9F}),
      Map.entry("m4a4", new float[]{0.3F, 5.5F, 21.0F, 1.1F, 13.3F, 14.1F}),
      Map.entry("mac10", new float[]{0.3F, -5.2F, 5.4F, 1.6F, 2.6F, 6.5F}),
      Map.entry("mag7", new float[]{0.3F, 1.7F, -1.3F, 1.0F, 6.9F, 11.2F}),
      Map.entry("mp5sd", new float[]{0.3F, -3.8F, 8.1F, 1.1F, 5.4F, 12.1F}),
      Map.entry("mp7", new float[]{0.3F, -5.4F, -1.1F, 1.2F, 1.4F, -3.5F}),
      Map.entry("mp9", new float[]{0.3F, -2.1F, 5.0F, 0.6F, 4.6F, 4.0F}),
      Map.entry("negev", new float[]{0.6F, -4.0F, 6.0F, -0.9F, 1.0F, 6.0F}),
      Map.entry("p250", new float[]{0.3F, 1.1F, 1.9F, 1.7F, 3.5F, 2.4F}),
      Map.entry("p90", new float[]{0.3F, 5.9F, 7.6F, 1.0F, 4.0F, 10.0F}),
      Map.entry("revolver", new float[]{0.8F, 1.0F, 2.0F, 0.8F, 1.0F, 2.0F}),
      Map.entry("scar20", new float[]{0.3F, 6.9F, 20.3F, 1.6F, 13.1F, 24.4F}),
      Map.entry("sg556", new float[]{0.3F, -3.6F, 9.5F, -0.9F, 2.4F, 8.0F}),
      Map.entry("ssg08", new float[]{0.3F, 1.1F, 7.6F, -3.0F, 3.4F, 2.7F}),
      Map.entry("tec9", new float[]{0.3F, -1.7F, 10.5F, 1.3F, 6.5F, 10.2F}),
      Map.entry("ump45", new float[]{0.3F, -5.0F, 11.7F, 1.1F, 4.9F, 15.6F}),
      Map.entry("usp_silencer", new float[]{0.3F, -0.8F, 2.9F, 1.7F, 2.8F, 2.9F})
   );
   /** Kovani tek tek dolan tufekler: fisek yuvasi. */
   private static final Map<String, float[]> PORTS = Map.of(
      "nova", new float[]{0.0F, 1.6F, 5.5F}, "xm1014", new float[]{0.0F, 0.2F, 3.0F}, "sawedoff", new float[]{0.0F, -1.2F, 4.5F});
   /** Surgu kolunu CS2'deki gibi sag el ceker. */
   private static final Set<String> RIGHT_HANDED = Set.of("awp", "ssg08");
   private static final float SHELL = 0.5F;

   private static AnimationClip last;
   private static float magFrom, magTo, actFrom, actTo;

   private Reload() {
   }

   /** Elin goz uzayindaki yeri; idle: elin durdugu yer. */
   static Vector3f palm(String weapon, AnimationClip clip, float time, HumanoidArm main, boolean rightHand, Vector3fc idle, Matrix4f place) {
      Vector3f out = new Vector3f(idle);
      float end = clip.durationSeconds();
      float[] port = PORTS.get(weapon);
      if (port != null) {
         if (!rightHand) {
            // fisek asagidan alinir, yuvaya itilir
            float push = 0.5F - 0.5F * Mth.cos((float) (2.0 * Math.PI) * time / SHELL);
            Vector3f at = place.transformPosition(inch(port)).add(-0.02F, -0.13F * (1.0F - push), 0.03F * (1.0F - push));
            out.lerp(at, Math.min(smooth(0.0F, 0.15F, time), 1.0F - smooth(end - 0.15F, end, time)));
         }

         return out;
      }

      float[] parts = PARTS.get(weapon);
      if (parts == null) {
         return out;
      }

      if (clip != last) {
         scan(clip);
      }

      boolean mag = magTo > magFrom;
      boolean act = actTo > actFrom;
      boolean rightAct = RIGHT_HANDED.contains(weapon);
      if (!rightHand && mag) {
         out.lerp(place.transformPosition(move(clip, Bone.MAGAZINE, time, main, place).transformPosition(inch(parts, 0))), magFrom < 0.1F ? smooth(0.35F, 0.7F, time) : smooth(Math.max(0.0F, magFrom - 0.28F), magFrom - 0.03F, time));
      }

      float back = mag ? magTo + 0.08F : 0.0F;
      if (act && rightAct == rightHand) {
         float from = rightHand || !mag ? actFrom : Math.max(actFrom, magTo + 0.2F);
         float start = Math.max(from - 0.3F, rightHand ? 0.0F : magTo);
         out.lerp(place.transformPosition(move(clip, Bone.ACTION, time, main, place).transformPosition(inch(parts, 3))), smooth(start, from, time));
         back = actTo;
      } else if (rightHand) {
         return out;
      }

      back = Math.min(back, end - 0.2F);
      return out.lerp(idle, smooth(back, Math.min(back + 0.35F, end), time));
   }

   /** Parcanin hareketi, silah modelinin kendi uzayinda. */
   static Matrix4f move(AnimationClip clip, Bone bone, float time, HumanoidArm main, Matrix4f place) {
      Transform t = clip.sample(bone, time);
      if (bone == Bone.ACTION) {
         // mod mekanizma hareketini 10 kat buyuk ve z'si ters saklar
         t = new Transform(new Vector3f(t.translation().x() * 0.1F, t.translation().y() * 0.1F, -t.translation().z() * 0.1F), t.rotation(), t.scale());
      }

      return new Matrix4f(place).invert().mul(Tutus.matrix(Tutus.toView(t, main))).mul(place);
   }

   private static void scan(AnimationClip clip) {
      last = clip;
      float[] mag = span(clip, Bone.MAGAZINE, 0.4F * INCH);
      float[] act = span(clip, Bone.ACTION, 2.0F * INCH);
      magFrom = mag[0];
      magTo = mag[1];
      actFrom = act[0];
      actTo = act[1];
   }

   private static float[] span(AnimationClip clip, Bone bone, float least) {
      float from = 0.0F;
      float to = 0.0F;
      int steps = Math.round(clip.durationSeconds() * 60.0F);
      for (int i = 1; i < steps; i++) {
         float time = i / 60.0F;
         if (clip.sample(bone, time).translation().length() > least) {
            from = from == 0.0F ? time : from;
            to = time + 1.0F / 60.0F;
         }
      }

      return new float[]{from, to};
   }

   private static float smooth(float from, float to, float t) {
      float x = Mth.clamp((t - from) / Math.max(1.0E-3F, to - from), 0.0F, 1.0F);
      return x * x * (3.0F - 2.0F * x);
   }

   private static Vector3f inch(float[] at) {
      return inch(at, 0);
   }

   private static Vector3f inch(float[] at, int o) {
      return new Vector3f(at[o], at[o + 1], at[o + 2]).mul(INCH);
   }
}
