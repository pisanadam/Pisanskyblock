package com.pisan.bots;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Material;
import org.bukkit.inventory.PlayerInventory;

import java.util.function.Predicate;

/** Botun elleri: kirma, koyma, vurma, yeme. Hepsi sunucunun normal oyuncu islemlerinden gecer (sure, menzil, koruma, olaylar). */
final class Hands {

    final Body me;
    private BlockPos digging;
    private BlockState digState;
    private float progress;
    private int cool, placeCool;
    /** Kirdigi + koydugu blok sayisi: takilma kontrolu bununla is yapip yapmadigini anlar. */
    int work;

    Hands(Body me) { this.me = me; }

    PlayerInventory inv() { return me.getBukkitEntity().getInventory(); }

    void tick() { if (cool > 0) cool--; if (placeCool > 0) placeCool--; }

    /** Bir blogu kirmanin ortasinda. */
    boolean busy() { return digging != null; }

    boolean reach(BlockPos p) { return me.isWithinBlockInteractionRange(p, 0.3); }

    // ======================= esya =======================
    int find(Predicate<org.bukkit.inventory.ItemStack> f) {
        PlayerInventory v = inv();
        for (int i = 0; i < 36; i++) { var it = v.getItem(i); if (it != null && f.test(it)) return i; }
        return -1;
    }
    int count(Predicate<Material> f) {
        int n = 0; PlayerInventory v = inv();
        for (int i = 0; i < 36; i++) { var it = v.getItem(i); if (it != null && f.test(it.getType())) n += it.getAmount(); }
        return n;
    }
    int count(Material m) { return count(x -> x == m); }
    int free() { int n = 0; for (int i = 0; i < 36; i++) if (inv().getItem(i) == null) n++; return n; }

    /** Yuvadaki esyayi ele alir; envanterin icindeyse el cubuguna tasir. */
    void hold(int slot) {
        if (slot < 0) return;
        PlayerInventory v = inv();
        if (slot < 9) { if (v.getHeldItemSlot() != slot) { v.setHeldItemSlot(slot); me.resetAttackStrengthTicker(); } return; }
        int to = v.getHeldItemSlot();
        for (int i = 0; i < 9; i++) if (v.getItem(i) == null) { to = i; break; }
        var a = v.getItem(slot); var b = v.getItem(to);
        v.setItem(to, a); v.setItem(slot, b); v.setHeldItemSlot(to);
    }
    boolean hold(Material m) { int s = find(i -> i.getType() == m); if (s < 0) return false; hold(s); return true; }

    /** Bu bloga vurunca tik basina ilerleme (esyaya gore), elde tutmadan hesaplanir. */
    private static float speed(ItemStack it, BlockState s) {
        float hard = s.getDestroySpeed(null, null);
        if (hard < 0) return 0;
        if (hard == 0) return 10;
        boolean ok = !s.requiresCorrectToolForDrops() || it.isCorrectToolForDrops(s);
        float v = it.getDestroySpeed(s);
        if (v > 1) {
            int e = 0;
            for (var x : it.getEnchantments().entrySet()) if (x.getKey().is(net.minecraft.world.item.enchantment.Enchantments.EFFICIENCY)) e = x.getIntValue();
            if (e > 0) v += e * e + 1;
        }
        return v / hard / (ok ? 30 : 100);
    }
    /** Kirilmak uzere olan buyulu alet saklanir (kullanilmaz, yok sayilir); duz alet kirilana kadar kullanilir. */
    static boolean worn(ItemStack it) { return it.isDamageableItem() && it.isEnchanted() && it.getMaxDamage() - it.getDamageValue() < 3; }
    int bestTool(BlockState s) {
        var items = me.getInventory();
        int best = -1; float top = speed(ItemStack.EMPTY, s) * 1.01f;
        boolean need = s.requiresCorrectToolForDrops();
        boolean okBest = !need;
        for (int i = 0; i < 36; i++) {
            ItemStack it = items.getItem(i);
            if (it.isEmpty() || !it.isDamageableItem() && !rented(it) || worn(it)) continue;
            boolean ok = !need || it.isCorrectToolForDrops(s);
            float v = speed(it, s);
            // ucuz alet yetiyorsa iyi aleti harcama: ayni is icin en hizli olan, ama elmasi tasa surme
            if (ok && !okBest || ok == okBest && v > top) { best = i; top = v; okBest = ok; }
        }
        return best;
    }
    /** Eldeki en iyi aletle kac tik surer; alet yoksa ve esya dusmeyecekse yine sure doner. */
    int digTicks(BlockState s) {
        int b = bestTool(s);
        float v = speed(b < 0 ? ItemStack.EMPTY : me.getInventory().getItem(b), s);
        return v <= 0 ? 100000 : (int) Math.ceil(1 / v) + 6;
    }
    boolean canHarvest(BlockState s) {
        if (!s.requiresCorrectToolForDrops()) return true;
        for (int i = 0; i < 36; i++) { ItemStack it = me.getInventory().getItem(i); if (!it.isEmpty() && it.isCorrectToolForDrops(s) && !worn(it)) return true; }
        return false;
    }

    // ======================= pisan kazma =======================
    /** Kiralik Pisan Kazma (kirilmaz netherit kazma, 3x3 kirar). */
    static boolean rented(ItemStack it) { return it.has(net.minecraft.core.component.DataComponents.UNBREAKABLE) && it.is(net.minecraft.world.item.Items.NETHERITE_PICKAXE); }
    boolean rented() { for (int i = 0; i < 36; i++) if (rented(me.getInventory().getItem(i))) return true; return false; }
    /** Madendeyken 3x3 kazilabilir mi: cevredeki bloklara izin var mi. null = hep tek blok. */
    Predicate<BlockPos> wide;
    /** Eldeki Pisan Kazma burada tek blok kirmaliysa egilir. Goz hizasindan kazinca taban saglam kalir; yakinda sivi ya da yapi varsa genis kazmaz. */
    private boolean narrow(BlockPos p) {
        if (!rented(me.getMainHandItem())) return false;
        boolean ok = wide != null && p.getY() > me.getBlockY();
        if (ok) for (BlockPos q : BlockPos.betweenClosed(p.offset(-2, -2, -2), p.offset(2, 2, 2))) {
            BlockState s = Cells.at(me.level(), q);
            if (!s.getFluidState().isEmpty()) { ok = false; break; }
            if (Math.max(Math.abs(q.getX() - p.getX()), Math.max(Math.abs(q.getY() - p.getY()), Math.abs(q.getZ() - p.getZ()))) < 2 && !s.isAir() && (!Cells.natural(s) || !wide.test(q.immutable()))) { ok = false; break; }
        }
        if (!ok) me.setShiftKeyDown(true);
        return !ok;
    }

    // ======================= kirma =======================
    enum R { RUN, DONE, FAIL }

    private BlockPos target;
    R dig(BlockPos p) {
        if (!p.equals(target)) { target = p.immutable(); fails = 0; }
        BlockState s = Cells.at(me.level(), p);
        if (s.isAir() || !s.getFluidState().isEmpty() && s.canBeReplaced()) { stop(); return R.DONE; }
        if (!reach(p)) { stop(); err = "uzak"; return R.FAIL; }
        if (cool > 0) return R.RUN;
        me.look(aim(p));
        if (!p.equals(digging) || digState != s) {
            stop();
            if (!me.facing(20)) return R.RUN;
            hold(bestTool(s));
            digging = p.immutable(); digState = s; progress = 0; fails++;
            boolean s0 = narrow(p); me.gameMode.handleBlockBreakAction(digging, Action.START_DESTROY_BLOCK, side(p), me.level().getMaxY(), 0); if (s0) me.setShiftKeyDown(me.sneak);
            me.getBukkitEntity().swingMainHand();
            BlockState now = Cells.at(me.level(), p);
            if (now != s) { digging = null; fails = 0; work++; return now.isAir() ? R.DONE : R.RUN; }
            if (fails > 6) { fails = 0; stop(); err = "geri geldi"; return R.FAIL; } // korumali / geri gelen blok
        }
        float d = s.getDestroyProgress(me, me.level(), p);
        if (d <= 0) { stop(); err = "kirilmaz"; return R.FAIL; }
        progress += d;
        if (me.tickCount % 5 == 0) me.getBukkitEntity().swingMainHand();
        if (progress < 1) return R.RUN;
        // sure burada tikle doldu. STOP gonderilmez: sunucu geride kaldiysa kirmayi "sonra bitirilecek" diye saklar ve az sonra ayni yere konan yeni blogu kirar
        boolean s0 = narrow(p); me.gameMode.handleBlockBreakAction(digging, Action.ABORT_DESTROY_BLOCK, side(p), me.level().getMaxY(), 0);
        digging = null; cool = 5;
        me.gameMode.destroyBlock(p);
        if (s0) me.setShiftKeyDown(me.sneak);
        if (Cells.at(me.level(), p) == s) { err = "sunucu kirmadi" + fails; return fails > 6 ? R.FAIL : R.RUN; }
        fails = 0; work++;
        return R.DONE;
    }
    private int fails; String err = "";

    void stop() {
        if (digging != null) { me.gameMode.handleBlockBreakAction(digging, Action.ABORT_DESTROY_BLOCK, Direction.UP, me.level().getMaxY(), 0); digging = null; }
    }

    private Direction side(BlockPos p) {
        Vec3 d = me.getEyePosition().subtract(Vec3.atCenterOf(p));
        return Direction.getApproximateNearest(d.x, d.y, d.z);
    }
    private Vec3 aim(BlockPos p) { Direction d = side(p); return Vec3.atCenterOf(p).add(d.getStepX() * 0.4, d.getStepY() * 0.4, d.getStepZ() * 0.4); }

    // ======================= koyma =======================
    boolean placeReady() { return placeCool <= 0; }

    /** Eldeki blogu p hucresine koyar. face = yaslanilacak komsudan p'ye dogru yon (null: uygun olan bulunur); yaw/pitch null degilse once oraya doner. */
    boolean place(BlockPos p, int slot, Direction face, boolean topHalf, Float yaw) {
        if (placeCool > 0 || slot < 0) return false;
        if (face == null) face = support(p);
        if (face == null) return false;
        BlockPos on = p.relative(face.getOpposite());
        if (!reach(p)) return false;
        hold(slot);
        Vec3 hit = Vec3.atCenterOf(on).add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
        if (face.getAxis().isHorizontal()) hit = hit.add(0, topHalf ? 0.3 : -0.3, 0);
        me.look(hit);
        if (!me.facing(25)) return false;
        float y0 = me.getYRot(), x0 = me.getXRot();
        if (yaw != null) { me.setYRot(yaw); me.setXRot(0); }
        BlockState at = Cells.at(me.level(), on), before = Cells.at(me.level(), p);
        boolean shift = me.isShiftKeyDown();
        if (interactive(at)) me.setShiftKeyDown(true);
        BlockPos clicked = before.canBeReplaced() && !before.isAir() && before.getFluidState().isEmpty() ? p : on;
        ItemStack it = me.getMainHandItem();
        InteractionResult r = me.gameMode.useItemOn(me, me.level(), it, InteractionHand.MAIN_HAND, new BlockHitResult(hit, face, clicked, false));
        me.setShiftKeyDown(shift);
        if (yaw != null) { me.setYRot(y0); me.setXRot(x0); }
        placeCool = 4 + me.getRandom().nextInt(4);
        boolean ok = Cells.at(me.level(), p) != before;
        if (ok) { work++; me.getBukkitEntity().swingMainHand(); } else if (r != null) placeCool = 8;
        return ok;
    }

    /** p'nin yaslanabilecegi dolu komsu; donus: komsudan p'ye yon. */
    Direction support(BlockPos p) {
        for (Direction d : new Direction[]{Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.UP}) {
            BlockState s = Cells.at(me.level(), p.relative(d));
            if (!s.canBeReplaced() && !s.getCollisionShape(me.level(), p.relative(d)).isEmpty()) return d.getOpposite();
        }
        return null;
    }

    static boolean interactive(BlockState s) {
        Block b = s.getBlock();
        return b instanceof BaseEntityBlock || b instanceof CraftingTableBlock || b instanceof DoorBlock || b instanceof TrapDoorBlock || b instanceof FenceGateBlock || b instanceof BedBlock || b instanceof AnvilBlock || b instanceof ButtonBlock || b instanceof LeverBlock || b instanceof NoteBlock;
    }

    /** Bloga sag tik (kapi, sandik...). Eller bos sayilir. */
    boolean use(BlockPos p) {
        if (placeCool > 0 || !reach(p)) return false;
        me.look(p);
        if (!me.facing(35)) return false;
        me.gameMode.useItemOn(me, me.level(), me.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(p), side(p), p, false));
        me.getBukkitEntity().swingMainHand();
        placeCool = 6;
        return true;
    }

    // ======================= yemek, dovus =======================
    boolean eat() {
        if (me.isUsingItem()) return true;
        int s = find(i -> food(i.getType()) > 0);
        if (s < 0 || !me.getFoodData().needsFood()) return false;
        int best = -1, top = 0;
        for (int i = 0; i < 36; i++) { var it = inv().getItem(i); if (it != null && food(it.getType()) > top) { top = food(it.getType()); best = i; } }
        hold(best);
        me.gameMode.useItem(me, me.level(), me.getMainHandItem(), InteractionHand.MAIN_HAND);
        return me.isUsingItem();
    }
    /** Yemegin degeri; cig tavuk, curuk et gibi zararlilar 0. */
    static int food(Material m) {
        return switch (m) {
            case COOKED_BEEF, COOKED_PORKCHOP -> 8; case COOKED_MUTTON, COOKED_SALMON -> 7; case COOKED_CHICKEN -> 7; case BREAD, COOKED_COD, COOKED_RABBIT, BAKED_POTATO -> 5;
            case GOLDEN_CARROT -> 9; case BEEF, PORKCHOP, CARROT, RABBIT -> 3; case APPLE -> 4; case MUTTON, MELON_SLICE, SWEET_BERRIES, COOKIE, COD, SALMON -> 2; case PUMPKIN_PIE -> 8;
            default -> 0;
        };
    }

    boolean charged() { return me.getAttackStrengthScale(0.5f) >= 0.95f; }

    void hit(LivingEntity e) {
        me.attack(e);
        me.getBukkitEntity().swingMainHand();
        me.resetAttackStrengthTicker();
    }

    /** Iskaladi: kilici bosa sallar. */
    void miss() { me.getBukkitEntity().swingMainHand(); me.resetAttackStrengthTicker(); }

    static int swordRank(Material m) {
        return switch (m) { case NETHERITE_SWORD -> 12; case DIAMOND_SWORD -> 11; case NETHERITE_AXE -> 10; case DIAMOND_AXE -> 9; case IRON_SWORD -> 8; case IRON_AXE -> 7; case STONE_SWORD -> 6; case STONE_AXE -> 5; case GOLDEN_SWORD, WOODEN_SWORD -> 4; case WOODEN_AXE -> 3; default -> 0; };
    }
    /** Silahin gucu: cinsi + keskinligi. */
    static int power(org.bukkit.inventory.ItemStack it) { int r = swordRank(it.getType()); return r == 0 ? 0 : r * 10 + 6 * it.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.SHARPNESS); }
    /** Dovuste cani azalinca altin elma yer. */
    boolean apple() {
        if (me.getAbsorptionAmount() > 0) return false; int s = find(i -> i.getType() == Material.GOLDEN_APPLE || i.getType() == Material.ENCHANTED_GOLDEN_APPLE); if (s < 0) return false;
        hold(s); me.gameMode.useItem(me, me.level(), me.getMainHandItem(), InteractionHand.MAIN_HAND); return me.isUsingItem();
    }
    void weapon() {
        int best = -1, top = 0;
        for (int i = 0; i < 36; i++) { var it = inv().getItem(i); if (it != null && power(it) > top) { top = power(it); best = i; } }
        hold(best);
    }
}
