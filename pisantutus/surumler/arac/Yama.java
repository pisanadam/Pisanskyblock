import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.objectweb.asm.*;
import org.objectweb.asm.commons.*;

/** Modun hazir jar'indaki siniflari yakin bir Minecraft surumune uyarlar.
 *  Kullanim: java Yama <1.21.11|26.1|26.2|26.3|26.4> <girdi jar> <cikti dizini>   (yalniz .class dosyalari yazilir) */
public final class Yama {
   static final String MC = "net/minecraft/", FAB = "net/fabricmc/fabric/api/client/rendering/v1/";
   static final Map<String, String> TYPES = new HashMap<>();      // sinif adi degisiklikleri
   static final Map<String, String> METHODS = new HashMap<>();    // sahip.ad -> yeni ad
   static final Map<String, String> CALLS = new HashMap<>();      // sahip.ad -> uyum sinifi.ad (statik)
   static final Map<String, String> TEXT = new HashMap<>();       // mixin aciklamalarindaki hedef adlari
   static boolean v264, scan;

   public static void main(String[] a) throws Exception {
      String u = "tr/pisan/uyum/Uyum.";
      scan = a[0].equals("26.3") || a[0].equals("26.4");
      switch (a[0]) {
         case "26.1" -> {
            TYPES.put(FAB + "level/LevelExtractionEvents", FAB + "level/LevelRenderEvents");
            TYPES.put(FAB + "level/LevelExtractionEvents$EndExtraction", FAB + "level/LevelRenderEvents$EndExtraction");
            CALLS.put(MC + "client/gui/Gui.screen", u + "screen");
            TEXT.put("submitArmWithItem", "renderArmWithItem");
         }
         case "1.21.11" -> {   // Fabric ara adlari; aciklama metinlerini tiny-remapper cevirmiyor
            TEXT.put("com/mojang/blaze3d/vertex/PoseStack", MC + "class_4587");
            TEXT.put(MC + "world/entity/HumanoidArm", MC + "class_1306");
         }
         case "26.2", "26.3" -> { }
         case "26.4" -> {
            v264 = true;
            TYPES.put(FAB + "level/LevelRenderContext", FAB + "level/LevelSubmitContext");
            METHODS.put(MC + "client/renderer/entity/player/AvatarRenderer.renderRightHand", "submitRightHand");
            METHODS.put(MC + "client/renderer/entity/player/AvatarRenderer.renderLeftHand", "submitLeftHand");
            METHODS.put(MC + "world/item/Item$Properties.spawnEgg", "spawns");
            CALLS.put(FAB + "EntityRendererRegistry.register", u + "renderer");
            CALLS.put(FAB + "hud/HudElement.extractRenderState", u + "hud");
            CALLS.put(MC + "util/Mth.clamp", "tr/pisan/uyum/Sayi.clamp");
            CALLS.put(MC + "client/gui/components/CycleButton$Builder.withValues", u + "values");
            CALLS.put(MC + "client/gui/components/CycleButton$Builder.withTooltip", u + "tooltip");
            CALLS.put(MC + "sounds/SoundEvents.CHAIN_HIT", u + "chainHit");
            CALLS.put(MC + "sounds/SoundEvents.IRON_HIT", u + "ironHit");
            CALLS.put(MC + "sounds/SoundEvents.SHEARS_SNIP", u + "shearsSnip");
            TEXT.put("renderPlayerArm", "submitPlayerArm");
         }
         default -> throw new IllegalArgumentException(a[0]);
      }
      // Tutus kodu 26.3'un HandItemRenderer'i ile derlenir; daha eskilerde Minecraft'in kendi sinifi var.
      String hand = switch (a[0]) { case "1.21.11" -> MC + "class_759"; case "26.1", "26.2" -> MC + "client/renderer/ItemInHandRenderer"; default -> null; };
      Path out = Path.of(a[2]);
      try (ZipFile z = new ZipFile(a[1])) {
         for (ZipEntry e : Collections.list(z.entries())) {
            if (!e.getName().endsWith(".class")) continue;
            boolean mine = e.getName().startsWith("tr/");
            if (hand != null && mine) TYPES.put("dev/codex/tacticalarsenal/client/compat/HandItemRenderer", hand);
            ClassReader r = new ClassReader(z.getInputStream(e).readAllBytes());
            ClassWriter w = new ClassWriter(0);
            r.accept(new Patch(new ClassRemapper(w, new Remapper(Opcodes.ASM9) {
               @Override public String map(String n) { return TYPES.getOrDefault(n, n); }
            })), ClassReader.EXPAND_FRAMES);
            Path p = out.resolve(e.getName());
            Files.createDirectories(p.getParent());
            Files.write(p, w.toByteArray());
         }
      }
   }

   static final class Patch extends ClassVisitor {
      static final String ARM = "Lnet/minecraft/world/entity/HumanoidArm;", HAND = "Lnet/minecraft/world/InteractionHand;";
      static final String SCREEN4 = "(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V", SCREEN1 = "(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V";
      static final String CHANGE = MC + "client/gui/components/CycleButton$OnValueChange", CHANGE2 = MC + "client/gui/components/AbstractCycleButton$OnValueChange";
      String name, sup;

      Patch(ClassVisitor v) { super(Opcodes.ASM9, v); }

      @Override public void visit(int v, int acc, String n, String sig, String s, String[] it) { name = n; sup = s; super.visit(v, acc, n, sig, s, it); }

      @Override public MethodVisitor visitMethod(int acc, String n, String d, String sig, String[] ex) {
         String mname = n;
         boolean arm = v264 && name.endsWith("mixin/ItemInHandRendererMixin") && n.endsWith("KnifeOrGrenadeArm");
         boolean screen = v264 && n.equals("extractRenderState") && d.equals(SCREEN4) && sup.endsWith("/Screen");
         if (arm) { if (!d.contains("IFF" + ARM)) throw new IllegalStateException(d); d = d.replace("IFF" + ARM, "IFF" + HAND + ARM); sig = null; }
         if (screen) {
            MethodVisitor b = super.visitMethod(acc, "extractRenderState", SCREEN1, null, null);
            b.visitCode();
            b.visitVarInsn(Opcodes.ALOAD, 0); b.visitVarInsn(Opcodes.ALOAD, 1);
            String g = MC + "client/gui/GuiGraphicsExtractor";
            b.visitVarInsn(Opcodes.ALOAD, 1); b.visitMethodInsn(Opcodes.INVOKEVIRTUAL, g, "mouseX", "()I", false);
            b.visitVarInsn(Opcodes.ALOAD, 1); b.visitMethodInsn(Opcodes.INVOKEVIRTUAL, g, "mouseY", "()I", false);
            b.visitVarInsn(Opcodes.ALOAD, 1); b.visitMethodInsn(Opcodes.INVOKEVIRTUAL, g, "partialTicks", "()F", false);
            b.visitMethodInsn(Opcodes.INVOKEVIRTUAL, name, "eskiCizim", SCREEN4, false);
            b.visitInsn(Opcodes.RETURN); b.visitMaxs(5, 2); b.visitEnd();
            n = "eskiCizim";
         }
         return new MethodVisitor(Opcodes.ASM9, super.visitMethod(acc, n, d, sig, ex)) {
            int at(int v) { return arm && v >= 6 ? v + 1 : v; }
            @Override public void visitVarInsn(int op, int v) { super.visitVarInsn(op, at(v)); }
            @Override public void visitIincInsn(int v, int i) { super.visitIincInsn(at(v), i); }
            @Override public void visitLocalVariable(String x, String xd, String s, Label b, Label e, int i) { super.visitLocalVariable(x, xd, s, b, e, at(i)); }
            @Override public void visitMaxs(int s, int l) { super.visitMaxs(s + 1, arm ? l + 1 : l); }
            @Override public void visitFrame(int t, int nl, Object[] l, int ns, Object[] s) {
               if (arm && nl > 6) {
                  List<Object> x = new ArrayList<>(Arrays.asList(l).subList(0, nl));
                  x.add(6, HAND.substring(1, HAND.length() - 1));
                  l = x.toArray(); nl++;
               }
               super.visitFrame(t, nl, l, ns, s);
            }

            @Override public AnnotationVisitor visitAnnotation(String ad, boolean vis) { return text(super.visitAnnotation(ad, vis)); }

            @Override public void visitFieldInsn(int op, String o, String f, String fd) {
               String c = CALLS.get(o + "." + f);
               if (c != null) { call(c, "()" + fd); return; }
               if (v264 && f.equals("GUI_TEXTURED")) {
                  super.visitFieldInsn(op, MC + "client/gui/GuiPipeline", "TEXTURED", "L" + MC + "client/gui/GuiPipeline;");
                  return;
               }
               super.visitFieldInsn(op, o, f, fd);
            }

            // 26.3 tus numaralarini degistirdi: R artik 82 degil 21 (82 yukari ok).
            @Override public void visitIntInsn(int op, int x) {
               super.visitIntInsn(op, scan && x == 82 && name.endsWith("/GunClientController") && mname.equals("<clinit>") ? 21 : x);
            }

            void call(String c, String cd) { int i = c.lastIndexOf('.'); super.visitMethodInsn(Opcodes.INVOKESTATIC, c.substring(0, i), c.substring(i + 1), cd, false); }

            @Override public void visitMethodInsn(int op, String o, String m, String md, boolean itf) {
               if (v264 && m.equals("extractRenderState") && md.equals(SCREEN4) && op == Opcodes.INVOKESPECIAL) {
                  super.visitInsn(Opcodes.POP); super.visitInsn(Opcodes.POP2);
                  super.visitMethodInsn(op, o, m, SCREEN1, false);
                  return;
               }
               String c = CALLS.get(o + "." + m);
               if (c != null) { call(c, op == Opcodes.INVOKESTATIC ? md : "(L" + o + ";" + md.substring(1)); return; }
               if (v264) {
                  if (o.endsWith("/GuiGraphicsExtractor") && m.equals("blit")) md = md.replace("com/mojang/renderpearl/api/pipeline/RenderPipeline", MC + "client/gui/GuiPipeline");
                  md = md.replace(CHANGE + ";", CHANGE2 + ";");
               }
               super.visitMethodInsn(op, o, METHODS.getOrDefault(o + "." + m, m), md, itf);
            }

            @Override public void visitInvokeDynamicInsn(String m, String md, Handle h, Object... args) {
               if (v264) {
                  md = md.replace(")L" + FAB + "hud/HudElement;", ")Ltr/pisan/uyum/EskiHud;").replace(")L" + CHANGE + ";", ")Ltr/pisan/uyum/EskiSecim;");
                  for (int i = 0; i < args.length; i++)
                     if (args[i] instanceof Handle x) {
                        String c = CALLS.get(x.getOwner() + "." + x.getName());
                        if (c != null) throw new IllegalStateException("metot referansi: " + c);
                     }
               }
               super.visitInvokeDynamicInsn(m, md, h, args);
            }
         };
      }

      static String swap(String s) {
         if (TEXT.containsKey(s)) return TEXT.get(s);
         if (s.startsWith("L")) for (var e : TEXT.entrySet()) if (e.getKey().indexOf('/') > 0) s = s.replace("L" + e.getKey() + ";", "L" + e.getValue() + ";");
         return s;
      }

      static AnnotationVisitor text(AnnotationVisitor v) {
         return v == null ? null : new AnnotationVisitor(Opcodes.ASM9, v) {
            @Override public void visit(String n, Object x) { super.visit(n, x instanceof String s ? swap(s) : x); }
            @Override public AnnotationVisitor visitAnnotation(String n, String d) { return text(super.visitAnnotation(n, d)); }
            @Override public AnnotationVisitor visitArray(String n) { return text(super.visitArray(n)); }
         };
      }
   }
}
