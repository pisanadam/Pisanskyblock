package com.pisan.bots;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

/** Bloklari yol bulmanin anladigi siniflara ayirir (sinif basina bir kez hesaplanir). */
final class Cells {
    /** Yuklu parcadan okur, parca yukletmez (bot beyni parca beklerse sunucuyla kilitlenir). */
    static net.minecraft.world.level.block.state.BlockState at(net.minecraft.world.level.Level l, net.minecraft.core.BlockPos p) {
        var ch = l.getChunkIfLoaded(p.getX() >> 4, p.getZ() >> 4);
        return ch == null ? net.minecraft.world.level.block.Blocks.VOID_AIR.defaultBlockState() : ch.getBlockState(p);
    }

    private Cells() { }

    static final int PASS = 1, FLOOR = 2, HALF = 4, WATER = 8, BAD = 16, DOOR = 32, NATURAL = 64, REPL = 128, CLIMB = 256, FALLS = 512, LAVA = 1024, UNKNOWN = 2048;

    private static final Map<BlockState, Integer> CACHE = new IdentityHashMap<>();
    private static final Set<Block> DANGER = Set.of(Blocks.CACTUS, Blocks.SWEET_BERRY_BUSH, Blocks.WITHER_ROSE, Blocks.MAGMA_BLOCK, Blocks.POWDER_SNOW, Blocks.COBWEB,
            Blocks.POINTED_DRIPSTONE, Blocks.TRIPWIRE, Blocks.END_PORTAL, Blocks.NETHER_PORTAL);

    static int of(BlockState s) {
        Integer c = CACHE.get(s);
        if (c == null) CACHE.put(s, c = compute(s));
        return c;
    }

    private static int compute(BlockState s) {
        Block b = s.getBlock();
        if (s.isAir()) return PASS | REPL;
        if (s.getFluidState().is(FluidTags.LAVA)) return BAD | LAVA;
        int f = 0;
        if (s.canBeReplaced()) f |= REPL;
        if (natural(s)) f |= NATURAL;
        if (b instanceof FallingBlock) f |= FALLS;
        if (DANGER.contains(b) || b instanceof BaseFireBlock || b instanceof CampfireBlock || b instanceof BasePressurePlateBlock) return f | BAD;
        if (b instanceof DoorBlock && s.is(BlockTags.WOODEN_DOORS) || b instanceof FenceGateBlock) return f | DOOR;
        VoxelShape v = s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        boolean water = s.getFluidState().is(FluidTags.WATER);
        if (b instanceof LadderBlock || b instanceof VineBlock) return f | PASS | CLIMB;
        if (v.isEmpty()) return f | (water ? WATER : PASS);
        if (water) return f; // su icindeki yarim bloklar: ugrasma
        double top = v.max(net.minecraft.core.Direction.Axis.Y);
        if (top <= 0.2) return f | PASS;
        if (top <= 0.5626) return f | HALF;
        if (top > 0.85 && top <= 1.0 && v.bounds().getXsize() > 0.85 && v.bounds().getZsize() > 0.85) return f | FLOOR;
        return f;
    }

    private static final Set<Block> WILD = Set.of(Blocks.STONE, Blocks.GRANITE, Blocks.DIORITE, Blocks.ANDESITE, Blocks.DEEPSLATE, Blocks.TUFF, Blocks.CALCITE,
            Blocks.DRIPSTONE_BLOCK, Blocks.GRAVEL, Blocks.SAND, Blocks.RED_SAND, Blocks.SANDSTONE, Blocks.RED_SANDSTONE, Blocks.CLAY, Blocks.SNOW, Blocks.SNOW_BLOCK,
            Blocks.NETHERRACK, Blocks.END_STONE, Blocks.TERRACOTTA, Blocks.MOSS_BLOCK, Blocks.SMOOTH_BASALT, Blocks.COBBLESTONE, Blocks.COBBLED_DEEPSLATE,
            Blocks.MELON, Blocks.PUMPKIN, Blocks.BROWN_MUSHROOM_BLOCK, Blocks.RED_MUSHROOM_BLOCK, Blocks.MUSHROOM_STEM, Blocks.ICE);

    /** Dogada bulunan, kazilmasi kimsenin yapisina zarar vermeyen bloklar. */
    static boolean natural(BlockState s) {
        Block b = s.getBlock();
        return WILD.contains(b) || s.is(BlockTags.DIRT) || b == Blocks.GRASS_BLOCK || b == Blocks.PODZOL || b == Blocks.MYCELIUM || b == Blocks.COARSE_DIRT || b == Blocks.DIRT || b == Blocks.ROOTED_DIRT || b == Blocks.MUD
                || s.is(BlockTags.LEAVES) || log(s) || ore(s) || s.is(BlockTags.FLOWERS)
                || s.canBeReplaced() && s.getFluidState().isEmpty();
    }

    static boolean log(BlockState s) { return s.is(BlockTags.OVERWORLD_NATURAL_LOGS); }

    static boolean ore(BlockState s) {
        String n = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
        return n.endsWith("_ore") && !n.startsWith("nether");
    }

    /** Yuklu chunk'lardan okuyan kucuk pencere; yuklu degilse UNKNOWN. Chunk yuklemez, uretmez. */
    static final class View {
        final ServerLevel level;
        private LevelChunk last;
        private int lx = Integer.MIN_VALUE, lz;
        private final BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();

        View(ServerLevel level) { this.level = level; }

        void forget() { last = null; lx = Integer.MIN_VALUE; }

        BlockState state(int x, int y, int z) {
            int cx = x >> 4, cz = z >> 4;
            if (cx != lx || cz != lz) { last = level.getChunkIfLoaded(cx, cz); lx = cx; lz = cz; }
            if (last == null) return null;
            if (y < level.getMinY() || y > level.getMaxY()) return y < level.getMinY() ? Blocks.BEDROCK.defaultBlockState() : Blocks.AIR.defaultBlockState();
            return last.getBlockState(m.set(x, y, z));
        }

        int cell(int x, int y, int z) { BlockState s = state(x, y, z); return s == null ? UNKNOWN : of(s); }
        int cell(BlockPos p) { return cell(p.getX(), p.getY(), p.getZ()); }
        BlockState state(BlockPos p) { return state(p.getX(), p.getY(), p.getZ()); }

        /** (x,z) sutununda ustunde durulabilecek yer: en ustteki yuruyebilir zemin; yuklu degilse MIN_VALUE. Agaclari zemin saymaz. */
        int ground(int x, int z) {
            if (state(x, 64, z) == null) return Integer.MIN_VALUE;
            int y = last.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15);
            for (int i = 0; i < 40 && y > level.getMinY(); i++, y--) { BlockState s = state(x, y, z); if (!log(s) && !s.is(BlockTags.LEAVES) && (of(s) & (FLOOR | WATER | LAVA | HALF)) != 0) break; }
            return y + 1;
        }
    }
}
