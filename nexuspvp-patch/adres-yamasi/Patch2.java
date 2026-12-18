import org.objectweb.asm.*; import org.objectweb.asm.tree.*; import java.nio.file.*;
// ret <in> <out> <method> <desc>        : her ARETURN oncesi DUP + PisanFooter.add
// beforeNew <in> <out> <method> <desc> <type> : ilk NEW <type> oncesi ALOAD <ilk ArrayList degiskeni> + PisanFooter.add
public class Patch2 {
  public static void main(String[] a) throws Exception {
    ClassNode cn = new ClassNode(); new ClassReader(Files.readAllBytes(Path.of(a[1]))).accept(cn, 0);
    int done = 0;
    for (MethodNode m : cn.methods) {
      if (!m.name.equals(a[3]) || !m.desc.equals(a[4])) continue;
      if (a[0].equals("ret")) {
        for (AbstractInsnNode n : m.instructions.toArray()) if (n.getOpcode() == Opcodes.ARETURN) {
          InsnList ins = new InsnList(); ins.add(new InsnNode(Opcodes.DUP));
          ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "dev/nexuspvp/PisanFooter", "add", "(Ljava/util/List;)V", false));
          m.instructions.insertBefore(n, ins); done++;
        }
      } else {
        int var = -1; AbstractInsnNode target = null;
        for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
          if (var < 0 && n instanceof TypeInsnNode t && t.getOpcode() == Opcodes.NEW && t.desc.equals("java/util/ArrayList")) {
            AbstractInsnNode q = n; while (q.getOpcode() != Opcodes.ASTORE) q = q.getNext(); var = ((VarInsnNode) q).var;
          }
          if (var >= 0 && n instanceof TypeInsnNode t && t.getOpcode() == Opcodes.NEW && t.desc.equals(a[5])) { target = n; break; }
        }
        InsnList ins = new InsnList(); ins.add(new VarInsnNode(Opcodes.ALOAD, var));
        ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "dev/nexuspvp/PisanFooter", "add", "(Ljava/util/List;)V", false));
        m.instructions.insertBefore(target, ins); done++;
        System.out.println("liste degiskeni " + var);
      }
    }
    if (done < 1) throw new RuntimeException("yama yok");
    System.out.println("yama " + done);
    ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS); cn.accept(cw); Files.write(Path.of(a[2]), cw.toByteArray());
  }
}
