import org.objectweb.asm.*; import org.objectweb.asm.tree.*; import java.nio.file.*;
public class Patch {
  public static void main(String[] a) throws Exception {
    ClassNode cn = new ClassNode(); new ClassReader(Files.readAllBytes(Path.of(a[0]))).accept(cn, 0);
    int done = 0;
    for (MethodNode m : cn.methods) {
      if (!m.name.equals("board") || !m.desc.equals("(Lorg/bukkit/entity/Player;)V")) continue;
      for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
        if (!(n instanceof MethodInsnNode mi) || !mi.name.equals("shorten")) continue;
        if (!(n.getPrevious() instanceof IntInsnNode ip) || ip.operand != 40) continue;
        AbstractInsnNode p = ip.getPrevious(); // checkcast
        p = p.getPrevious(); // get
        p = p.getPrevious(); // iload i
        VarInsnNode lines = (VarInsnNode) p.getPrevious();
        if (lines.getOpcode() != Opcodes.ALOAD) throw new RuntimeException("lines bulunamadi");
        AbstractInsnNode q = n;
        while (!(q.getOpcode() == Opcodes.ICONST_0 && q.getNext().getOpcode() == Opcodes.ISTORE)) q = q.getPrevious();
        InsnList ins = new InsnList();
        ins.add(new VarInsnNode(Opcodes.ALOAD, lines.var));
        ins.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "dev/nexuspvp/PisanFooter", "add", "(Ljava/util/List;)V", false));
        m.instructions.insertBefore(q, ins); done++;
        System.out.println("yama: lines=" + lines.var);
        break;
      }
    }
    if (done != 1) throw new RuntimeException("yama sayisi " + done);
    ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS); cn.accept(cw);
    Files.write(Path.of(a[1]), cw.toByteArray());
  }
}
