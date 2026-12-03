package com.boombox.village;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 4.1: o chão que o pedreiro faz imita o terreno do lugar. Lê as camadas das colunas em volta da casa (grama, terra,
 * areia, arenito, terracota...) e, mais fundo, põe pedra do jeito do jogo: manchas de granito/diorito/andesito, cascalho,
 * deepslate lá embaixo e minérios espalhados.
 */
public final class Terrain {
    /** Camadas de cima para baixo (0 = superfície). */
    final List<BlockState> layers;
    /** O terreno em volta tem neve por cima. */
    final boolean snowy;

    private Terrain(List<BlockState> layers, boolean snowy) {
        this.layers = layers;
        this.snowy = snowy;
    }

    public static final Terrain DEFAULT = new Terrain(List.of(Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.DIRT.defaultBlockState(),
            Blocks.DIRT.defaultBlockState(), Blocks.DIRT.defaultBlockState()), false);
    private static final Terrain BEACH = new Terrain(List.of(Blocks.SAND.defaultBlockState(), Blocks.SAND.defaultBlockState(),
            Blocks.SAND.defaultBlockState(), Blocks.SANDSTONE.defaultBlockState(), Blocks.SANDSTONE.defaultBlockState()), false);

    private static final int DEPTH = 6;

    /** Lê o terreno em volta do terreno da casa (anel de 3 a 14 blocos). Se só tem água em volta: praia de areia. */
    public static Terrain sample(ServerLevel sl, BoundingBox box) {
        List<Map<Block, Integer>> votes = new ArrayList<>();
        for (int i = 0; i < DEPTH; i++) votes.add(new HashMap<>());
        int snow = 0, land = 0;
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
        int cx = (box.minX() + box.maxX()) / 2, cz = (box.minZ() + box.maxZ()) / 2;
        int rx = (box.maxX() - box.minX()) / 2, rz = (box.maxZ() - box.minZ()) / 2;
        for (int r = 3; r <= 14; r += 4) {
            for (int a = 0; a < 16; a++) {
                double ang = a * Math.PI / 8;
                int x = cx + (int) Math.round(Math.cos(ang) * (rx + r)), z = cz + (int) Math.round(Math.sin(ang) * (rz + r));
                q.set(x, box.minY(), z);
                if (!sl.isLoaded(q)) continue;
                int y = sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
                q.set(x, y, z);
                BlockState top = sl.getBlockState(q);
                if (!top.getFluidState().isEmpty()) continue;
                // desce por tronco, folha e planta até o chão de verdade
                for (int k = 0; k < 24 && (top.is(BlockTags.LOGS) || top.is(BlockTags.LEAVES) || top.isAir() || top.canBeReplaced()); k++) {
                    q.move(0, -1, 0);
                    top = sl.getBlockState(q);
                }
                if (!top.getFluidState().isEmpty()) continue;
                land++;
                BlockState above = sl.getBlockState(q.above());
                if (above.is(Blocks.SNOW) || top.is(Blocks.SNOW_BLOCK)) snow++;
                int y0 = q.getY();
                for (int d = 0; d < DEPTH; d++) {
                    q.setY(y0 - d);
                    BlockState s = sl.getBlockState(q);
                    if (s.isAir() || !s.getFluidState().isEmpty() || !s.isSolid() || s.is(Blocks.BEDROCK) || s.hasBlockEntity()) break;
                    votes.get(d).merge(s.getBlock(), 1, Integer::sum);
                }
            }
        }
        if (land < 3) return BEACH;
        List<BlockState> layers = new ArrayList<>();
        for (Map<Block, Integer> v : votes) {
            if (v.isEmpty()) break;
            Block best = v.entrySet().stream().max(Map.Entry.comparingByValue()).get().getKey();
            if (ores(best)) best = stoneFor(0) .getBlock();
            layers.add(best.defaultBlockState());
        }
        if (layers.isEmpty()) return DEFAULT;
        return new Terrain(layers, snow * 2 >= land);
    }

    private static boolean ores(Block b) {
        String n = b.getDescriptionId();
        return n.contains("_ore");
    }

    private static BlockState stoneFor(int y) {
        return (y < 0 ? Blocks.DEEPSLATE : Blocks.STONE).defaultBlockState();
    }

    /** O bloco da superfície (o de cima). */
    public BlockState surface() {
        return layers.get(0);
    }

    /** O bloco "depth" blocos abaixo da superfície, na posição (x, y, z). */
    public BlockState at(int depth, int x, int y, int z) {
        if (depth < layers.size()) {
            BlockState s = layers.get(depth);
            // grama só em cima; embaixo dela é terra
            if (depth > 0 && (s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.MYCELIUM) || s.is(Blocks.PODZOL))) return Blocks.DIRT.defaultBlockState();
            return s;
        }
        BlockState last = layers.get(layers.size() - 1);
        boolean soft = last.is(Blocks.DIRT) || last.is(Blocks.GRASS_BLOCK) || last.is(Blocks.SAND) || last.is(Blocks.RED_SAND) || last.is(Blocks.GRAVEL)
                || last.is(Blocks.COARSE_DIRT) || last.is(Blocks.ROOTED_DIRT) || last.is(Blocks.MUD) || last.is(Blocks.CLAY) || last.is(Blocks.PODZOL);
        // terreno de pedra própria (arenito, terracota, neve compactada...): continua um pouco antes da pedra comum
        if (!soft && !last.is(Blocks.STONE) && !last.is(Blocks.DEEPSLATE) && depth < layers.size() + 6) return last;
        if (soft && depth < layers.size() + 1 && (last.is(Blocks.SAND) || last.is(Blocks.RED_SAND))) {
            return (last.is(Blocks.RED_SAND) ? Blocks.RED_SANDSTONE : Blocks.SANDSTONE).defaultBlockState();
        }
        return deep(x, y, z);
    }

    /** Pedra do fundo, com manchas e minérios como no jogo. */
    static BlockState deep(int x, int y, int z) {
        boolean ds = y < 0 || (y < 8 && hash(x, y, z, 7) % 8 < (8 - y));
        // manchas (blocos de 4x4x4 escolhidos por sorteio fixo)
        int blob = hash(x >> 2, y >> 2, z >> 2, 11) % 100;
        if (blob < 5) return (ds ? Blocks.TUFF : Blocks.GRANITE).defaultBlockState();
        if (blob < 10) return (ds ? Blocks.TUFF : Blocks.DIORITE).defaultBlockState();
        if (blob < 15) return (ds ? Blocks.DEEPSLATE : Blocks.ANDESITE).defaultBlockState();
        if (blob < 18 && y > 0) return ((hash(x >> 1, y >> 1, z >> 1, 13) & 1) == 0 ? Blocks.GRAVEL : Blocks.DIRT).defaultBlockState();
        // minério: veio (2x2x2) sorteado e cada bloco do veio com 55%
        int vein = hash(x >> 1, y >> 1, z >> 1, 17) % 1000;
        boolean inVein = hash(x, y, z, 19) % 100 < 55;
        if (inVein) {
            Block ore = null;
            if (vein < 22 && y > -8) ore = ds ? Blocks.DEEPSLATE_COAL_ORE : Blocks.COAL_ORE;
            else if (vein < 36) ore = ds ? Blocks.DEEPSLATE_IRON_ORE : Blocks.IRON_ORE;
            else if (vein < 46 && y > -16 && y < 112) ore = ds ? Blocks.DEEPSLATE_COPPER_ORE : Blocks.COPPER_ORE;
            else if (vein < 50 && y < 32) ore = ds ? Blocks.DEEPSLATE_GOLD_ORE : Blocks.GOLD_ORE;
            else if (vein < 55 && y < 16) ore = ds ? Blocks.DEEPSLATE_REDSTONE_ORE : Blocks.REDSTONE_ORE;
            else if (vein < 57 && y < 64) ore = ds ? Blocks.DEEPSLATE_LAPIS_ORE : Blocks.LAPIS_ORE;
            else if (vein < 58 && y < 16) ore = ds ? Blocks.DEEPSLATE_DIAMOND_ORE : Blocks.DIAMOND_ORE;
            else if (vein < 59 && y > 80) ore = Blocks.EMERALD_ORE;
            if (ore != null) return ore.defaultBlockState();
        }
        return stoneFor(ds ? -1 : 1);
    }

    /** Sorteio fixo por posição (o mesmo lugar dá sempre o mesmo bloco). */
    static int hash(int x, int y, int z, int salt) {
        long h = x * 0x9E3779B97F4A7C15L ^ y * 0xC2B2AE3D27D4EB4FL ^ z * 0x165667B19E3779F9L ^ salt * 0x27D4EB2F165667C5L;
        h ^= h >>> 31;
        h *= 0x94D049BB133111EBL;
        h ^= h >>> 29;
        return (int) (h & 0x7fffffff);
    }

    /** Ruído suave (-1..1) para a encosta não ficar certinha. */
    static double noise(int x, int z) {
        double fx = x / 6.0, fz = z / 6.0;
        int ix = (int) Math.floor(fx), iz = (int) Math.floor(fz);
        double tx = fx - ix, tz = fz - iz;
        tx = tx * tx * (3 - 2 * tx);
        tz = tz * tz * (3 - 2 * tz);
        double a = rnd(ix, iz), b = rnd(ix + 1, iz), c = rnd(ix, iz + 1), d = rnd(ix + 1, iz + 1);
        return (a + (b - a) * tx) + ((c + (d - c) * tx) - (a + (b - a) * tx)) * tz;
    }

    private static double rnd(int x, int z) {
        return hash(x, 0, z, 23) % 2001 / 1000.0 - 1;
    }
}
