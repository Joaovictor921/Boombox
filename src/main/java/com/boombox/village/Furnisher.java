package com.boombox.village;

import com.boombox.BoomboxBlock;
import com.boombox.ModBlocks;
import com.boombox.SpeakerType;
import com.boombox.bar.Blocks40;
import com.boombox.bar.FacingBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 4.0: mobília automática para casas que chegam vazias (arquivos .litematic sem móveis). Acha os cômodos (chão coberto
 * por telhado, separados por paredes e portas) e põe, do maior para o menor: sala (sofá, TV, tapete), cozinha com mesa
 * de jantar e cadeiras, e quartos (cama, criado-mudo, baú). Luz pendurada no meio de cada cômodo.
 */
public final class Furnisher {
    private Furnisher() {}

    private static final Direction[] H = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    /** A casa pode precisar de móveis? (a decisão de verdade é por cômodo, em {@link #furnish}) */
    public static boolean needs(List<StructureTemplate.StructureBlockInfo> blocks) {
        int beds = 0, furn = 0;
        for (var i : blocks) {
            Block b = i.state().getBlock();
            if (b instanceof BedBlock) beds++;
            String n = BuiltInRegistries.BLOCK.getKey(b).getPath();
            if (n.contains("chest") || n.contains("barrel") || n.contains("crafting") || n.contains("furnace") || n.contains("smoker")
                    || n.contains("bookshelf") || n.contains("cauldron") || n.contains("bed") || n.startsWith("potted")) furn++;
        }
        return true;
    }

    /** Móveis para pôr na casa (posição dentro do molde → bloco). */
    public static Map<BlockPos, BlockState> furnish(List<StructureTemplate.StructureBlockInfo> blocks, int sx, int sy, int sz) {
        Map<BlockPos, BlockState> out = new LinkedHashMap<>();
        if ((long) sx * sy * sz > 20_000_000L) return out;
        Map<Long, BlockState> occ = new HashMap<>();
        for (var i : blocks) if (!i.state().isAir()) occ.put(i.pos().asLong(), i.state());
        // células de chão: ar com dois de altura, chão firme embaixo e telhado em cima (até 8 blocos)
        Set<Long> floor = new HashSet<>();
        for (var i : blocks) {
            BlockState s = i.state();
            if (!s.isSolid() || s.getBlock() instanceof DoorBlock) continue;
            BlockPos c = i.pos().above();
            if (occ.containsKey(c.asLong()) || occ.containsKey(c.above().asLong())) continue;
            boolean roof = false;
            for (int k = 2; k <= 8 && !roof; k++) roof = occ.containsKey(c.above(k).asLong());
            if (roof) floor.add(c.asLong());
        }
        // perto de porta: fica livre (passagem)
        Set<Long> blocked = new HashSet<>();
        for (var e : occ.entrySet()) {
            if (!(e.getValue().getBlock() instanceof DoorBlock)) continue;
            BlockPos d = BlockPos.of(e.getKey());
            for (Direction dir : H) for (int k = 1; k <= 2; k++) blocked.add(d.relative(dir, k).asLong());
        }
        // cômodos (componentes do chão no mesmo andar)
        List<List<BlockPos>> rooms = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        for (long f : floor) {
            if (seen.contains(f)) continue;
            List<BlockPos> room = new ArrayList<>();
            ArrayDeque<Long> q = new ArrayDeque<>();
            q.add(f);
            seen.add(f);
            while (!q.isEmpty()) {
                BlockPos p = BlockPos.of(q.poll());
                room.add(p);
                for (Direction d : H) {
                    long n = p.relative(d).asLong();
                    if (floor.contains(n) && seen.add(n)) q.add(n);
                }
            }
            if (room.size() >= 6) rooms.add(room);
        }
        rooms.sort((a, b) -> b.size() - a.size());
        Ctx ctx = new Ctx(occ, floor, blocked, out);
        // 4.1: só mobilia cômodo vazio; o que a casa já tem (sala, cozinha, quarto) não se repete
        boolean hasLiving = false, hasKitchen = false, hasBed = false;
        for (BlockState st : occ.values()) {
            String n = BuiltInRegistries.BLOCK.getKey(st.getBlock()).getPath();
            if (st.getBlock() instanceof BedBlock) hasBed = true;
            if (n.contains("sofa") || n.startsWith("tv_") || n.equals("painel_tv")) hasLiving = true;
            if (n.contains("furnace") || n.contains("smoker") || n.contains("crafting") || n.contains("cauldron")) hasKitchen = true;
        }
        int bedrooms = 0;
        for (int r = 0, done = 0; r < rooms.size() && done < 24; r++) {
            List<BlockPos> room = rooms.get(r);
            if (!emptyRoom(occ, room)) continue;
            Set<Long> cells = new HashSet<>();
            for (BlockPos p : room) cells.add(p.asLong());
            int before = out.size();
            if (!hasLiving && room.size() >= 12) {
                living(ctx, room, cells);
                if (out.size() > before) hasLiving = true;
                if (!hasKitchen && room.size() > 60) { int k = out.size(); kitchen(ctx, room, cells); if (out.size() > k) hasKitchen = true; }
                if (!hasBed && rooms.size() == 1) { int k = out.size(); bedroom(ctx, room, cells, 0); if (out.size() > k) hasBed = true; }
            } else if (!hasKitchen && room.size() >= 10) {
                kitchen(ctx, room, cells);
                if (out.size() > before) hasKitchen = true;
            } else if (bedrooms < 8 && room.size() >= 9) {
                bedroom(ctx, room, cells, bedrooms);
                if (out.size() > before) { bedrooms++; hasBed = true; }
            } else {
                storage(ctx, room, cells);
            }
            if (out.size() > before) {
                light(ctx, room);
                done++;
            }
        }
        // casa sem cama nenhuma: põe ao menos um quarto, no maior cômodo onde couber (mesmo que não esteja vazio)
        if (!hasBed) {
            for (List<BlockPos> room : rooms) {
                Set<Long> cells = new HashSet<>();
                for (BlockPos p : room) cells.add(p.asLong());
                int before = out.size();
                bedroom(ctx, room, cells, bedrooms);
                if (out.size() > before) break;
            }
        }
        return out;
    }

    /** Cômodo vazio: quase nada de móvel encostado nele (na altura do chão e da cabeça). */
    static boolean emptyRoom(Map<Long, BlockState> occ, List<BlockPos> room) {
        Set<Long> cells = new HashSet<>();
        for (BlockPos p : room) cells.add(p.asLong());
        Set<Long> deco = new HashSet<>();
        for (BlockPos p : room) {
            for (Direction d : H) {
                for (int dy = 0; dy <= 1; dy++) {
                    BlockPos n = p.relative(d).above(dy);
                    if (cells.contains(n.asLong())) continue;
                    BlockState st = occ.get(n.asLong());
                    if (st != null && furniture(st)) deco.add(n.asLong());
                }
            }
        }
        return deco.size() < Math.max(2, room.size() / 20);
    }

    /** Bloco que conta como móvel/decoração de dentro de casa. */
    static boolean furniture(BlockState st) {
        Block b = st.getBlock();
        if (b instanceof BedBlock) return true;
        String n = BuiltInRegistries.BLOCK.getKey(b).getPath();
        String[] keys = {"chest", "barrel", "crafting", "furnace", "smoker", "cauldron", "bookshelf", "potted", "flower_pot", "carpet", "banner",
                "lectern", "loom", "anvil", "brewing", "composter", "jukebox", "note_block",
                "sofa", "mesa", "cadeira", "tv_", "painel", "cartography", "fletching", "smithing", "grindstone", "stonecutter", "shelf",
                "decorated_pot", "chair", "table"};
        for (String k : keys) if (n.contains(k)) return true;
        return false;
    }

    private record Ctx(Map<Long, BlockState> occ, Set<Long> floor, Set<Long> blocked, Map<BlockPos, BlockState> out) {
        boolean free(BlockPos p, Set<Long> cells) {
            return cells.contains(p.asLong()) && !blocked.contains(p.asLong()) && !out.containsKey(p);
        }

        /** Parede ao lado (bloco sólido na altura do chão e acima): para que lado. */
        Direction wall(BlockPos p) {
            for (Direction d : H) {
                BlockState a = occ.get(p.relative(d).asLong()), b = occ.get(p.relative(d).above().asLong());
                if (a != null && b != null && !(a.getBlock() instanceof DoorBlock)) return d;
            }
            return null;
        }

        void put(BlockPos p, BlockState s) {
            out.put(p, s);
        }
    }

    private static final String[] BED_COLORS = {"red", "light_blue", "lime", "purple", "pink", "yellow", "white", "orange"};

    private static void bedroom(Ctx c, List<BlockPos> room, Set<Long> cells, int n) {
        for (BlockPos p : room) {
            Direction w = c.wall(p);
            if (w == null || !c.free(p, cells)) continue;
            BlockPos foot = p.relative(w.getOpposite());
            if (!c.free(foot, cells)) continue;
            Block bed = BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.withDefaultNamespace(BED_COLORS[n % BED_COLORS.length] + "_bed"));
            // facing da cama: do pé para a cabeceira (para a parede)
            c.put(p, bed.defaultBlockState().setValue(BedBlock.FACING, w).setValue(BedBlock.PART, BedPart.HEAD));
            c.put(foot, bed.defaultBlockState().setValue(BedBlock.FACING, w).setValue(BedBlock.PART, BedPart.FOOT));
            // criado-mudo com abajur e baú ao lado
            for (Direction side : new Direction[]{w.getClockWise(), w.getCounterClockWise()}) {
                BlockPos s = p.relative(side);
                if (c.free(s, cells) && c.wall(s) != null) {
                    c.put(s, Blocks.CHISELED_BOOKSHELF.defaultBlockState().setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, w.getOpposite()));
                    c.put(s.above(), Blocks.LANTERN.defaultBlockState());
                    break;
                }
            }
            for (BlockPos q : room) {
                Direction qw = c.wall(q);
                if (qw != null && c.free(q, cells) && q.distManhattan(p) >= 3) {
                    c.put(q, Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.FACING, qw.getOpposite()));
                    break;
                }
            }
            // tapete no pé da cama
            BlockPos rug = foot.relative(w.getOpposite());
            if (c.free(rug, cells)) c.put(rug, com.boombox.compat.Colors.block_CARPET(net.minecraft.world.item.DyeColor.WHITE).defaultBlockState());
            return;
        }
    }

    /** Sofá de 3 encostado numa parede, TV na parede da frente e tapete no meio. */
    private static void living(Ctx c, List<BlockPos> room, Set<Long> cells) {
        for (BlockPos p : room) {
            Direction w = c.wall(p);
            if (w == null) continue;
            Direction along = w.getClockWise();
            BlockPos a = p.relative(along.getOpposite()), b = p.relative(along);
            if (!c.free(p, cells) || !c.free(a, cells) || !c.free(b, cells) || c.wall(a) != w || c.wall(b) != w) continue;
            Direction face = w.getOpposite();
            // a TV: andando para a frente do sofá até a outra parede (pelo menos 3 de distância)
            BlockPos tv = null;
            BlockPos q = p;
            for (int k = 1; k <= 10; k++) {
                q = q.relative(face);
                if (!cells.contains(q.asLong())) break;
                if (k >= 3 && c.wall(q) == face) { tv = q; break; }
            }
            if (tv == null || !c.free(tv, cells)) continue;
            Block sofa = Blocks40.SOFAS[0];
            // a ponta "a" fica do lado anti-horário (para quem senta olhando para face): parte certa de cada ponta
            for (BlockPos s : new BlockPos[]{a, p, b}) {
                boolean l = s != b ? true : false, r = s != a;
                // l = vizinho no sentido horário de face; r = no anti-horário
                BlockPos cw = s.relative(face.getClockWise()), ccw = s.relative(face.getCounterClockWise());
                boolean hasCw = cw.equals(a) || cw.equals(p) || cw.equals(b), hasCcw = ccw.equals(a) || ccw.equals(p) || ccw.equals(b);
                Blocks40.Part part = hasCw && hasCcw ? Blocks40.Part.MIDDLE : hasCw ? Blocks40.Part.RIGHT : hasCcw ? Blocks40.Part.LEFT : Blocks40.Part.SINGLE;
                c.put(s, sofa.defaultBlockState().setValue(FacingBlock.FACING, face).setValue(Blocks40.PART, part));
            }
            c.put(tv, ModBlocks.BLOCKS.get(SpeakerType.TV_MEDIUM).defaultBlockState().setValue(BoomboxBlock.FACING, w));
            // caixinhas de som dos lados da TV
            for (Direction side : new Direction[]{face.getClockWise(), face.getCounterClockWise()}) {
                BlockPos s = tv.relative(side);
                if (c.free(s, cells)) c.put(s, ModBlocks.BLOCKS.get(SpeakerType.PARTY_SMALL).defaultBlockState().setValue(BoomboxBlock.FACING, w));
            }
            // tapete entre o sofá e a TV
            BlockPos m = p.relative(face);
            for (int k = 0; k < 2; k++, m = m.relative(face)) {
                for (BlockPos t : new BlockPos[]{m, m.relative(along), m.relative(along.getOpposite())}) {
                    if (c.free(t, cells)) c.put(t, com.boombox.compat.Colors.block_CARPET(net.minecraft.world.item.DyeColor.GRAY).defaultBlockState());
                }
            }
            return;
        }
    }

    /** Bancada de cozinha numa parede e mesa de jantar com cadeiras no meio. */
    private static void kitchen(Ctx c, List<BlockPos> room, Set<Long> cells) {
        boolean counter = false;
        for (BlockPos p : room) {
            Direction w = c.wall(p);
            if (w == null || counter) continue;
            Direction along = w.getClockWise();
            BlockPos[] run = {p.relative(along, -2), p.relative(along, -1), p, p.relative(along), p.relative(along, 2)};
            boolean ok = true;
            for (BlockPos r : run) ok &= c.free(r, cells) && c.wall(r) == w;
            if (!ok) continue;
            Direction face = w.getOpposite();
            c.put(run[0], Blocks.CRAFTING_TABLE.defaultBlockState());
            c.put(run[1], Blocks.BARREL.defaultBlockState().setValue(net.minecraft.world.level.block.BarrelBlock.FACING, face));
            c.put(run[2], Blocks.WATER_CAULDRON.defaultBlockState().setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3));
            c.put(run[3], Blocks.SMOKER.defaultBlockState().setValue(net.minecraft.world.level.block.SmokerBlock.FACING, face));
            c.put(run[4], Blocks.BARREL.defaultBlockState().setValue(net.minecraft.world.level.block.BarrelBlock.FACING, face));
            counter = true;
        }
        // mesa: célula com os quatro lados livres (longe da parede)
        for (BlockPos p : room) {
            if (!c.free(p, cells) || c.wall(p) != null) continue;
            BlockPos e = p.relative(Direction.EAST);
            if (!c.free(e, cells) || c.wall(e) != null) continue;
            BlockPos[] chairs = {p.north(), e.north(), p.south(), e.south()};
            boolean ok = true;
            for (BlockPos ch : chairs) ok &= c.free(ch, cells);
            if (!ok) continue;
            c.put(p, Blocks40.MESA_JANTAR.defaultBlockState());
            c.put(e, Blocks40.MESA_JANTAR.defaultBlockState());
            c.put(chairs[0], Blocks40.CADEIRA_JANTAR.defaultBlockState().setValue(FacingBlock.FACING, Direction.SOUTH));
            c.put(chairs[1], Blocks40.CADEIRA_JANTAR.defaultBlockState().setValue(FacingBlock.FACING, Direction.SOUTH));
            c.put(chairs[2], Blocks40.CADEIRA_JANTAR.defaultBlockState().setValue(FacingBlock.FACING, Direction.NORTH));
            c.put(chairs[3], Blocks40.CADEIRA_JANTAR.defaultBlockState().setValue(FacingBlock.FACING, Direction.NORTH));
            c.put(p.above(), Blocks.POTTED_AZURE_BLUET.defaultBlockState());
            return;
        }
    }

    private static void storage(Ctx c, List<BlockPos> room, Set<Long> cells) {
        int n = 0;
        for (BlockPos p : room) {
            Direction w = c.wall(p);
            if (w == null || !c.free(p, cells)) continue;
            c.put(p, (n % 3 == 2 ? Blocks.BOOKSHELF : Blocks.BARREL).defaultBlockState());
            if (++n >= 4) return;
        }
    }

    /** Lanterna pendurada no teto, no meio do cômodo. */
    private static void light(Ctx c, List<BlockPos> room) {
        long sx = 0, sz = 0;
        for (BlockPos p : room) { sx += p.getX(); sz += p.getZ(); }
        BlockPos mid = new BlockPos((int) (sx / room.size()), room.get(0).getY(), (int) (sz / room.size()));
        BlockPos best = room.get(0);
        for (BlockPos p : room) if (p.distSqr(mid) < best.distSqr(mid)) best = p;
        for (int k = 2; k <= 8; k++) {
            if (c.occ().containsKey(best.above(k).asLong())) {
                BlockPos at = best.above(k - 1);
                if (!c.out().containsKey(at) && k >= 3) c.put(at, Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true));
                return;
            }
        }
    }
}
