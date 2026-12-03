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
            // chão de terra, grama, areia...: é quintal ou chão natural, não cômodo
            String fn = BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
            if (fn.equals("grass_block") || fn.contains("dirt") || fn.equals("sand") || fn.equals("red_sand") || fn.equals("gravel") || fn.equals("mud")
                    || fn.equals("podzol") || fn.equals("mycelium") || fn.contains("moss") || fn.equals("farmland") || fn.equals("snow_block") || fn.equals("stone")) continue;
            BlockPos c = i.pos().above();
            if (occ.containsKey(c.asLong()) || occ.containsKey(c.above().asLong())) continue;
            boolean roof = false;
            for (int k = 2; k <= 8 && !roof; k++) roof = occ.containsKey(c.above(k).asLong());
            // 4.1: só conta como dentro de casa se tiver parede, janela ou porta nos quatro lados (varanda e quintal não)
            if (roof && enclosed(occ, c)) floor.add(c.asLong());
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
            int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
            for (BlockPos p : room) { minX = Math.min(minX, p.getX()); maxX = Math.max(maxX, p.getX()); minZ = Math.min(minZ, p.getZ()); maxZ = Math.max(maxZ, p.getZ()); }
            // corredor comprido e estreito não vira cômodo; cômodo pequeno ou estreito vira banheiro
            int small = Math.min(maxX - minX, maxZ - minZ) + 1;
            if (room.size() >= 4 && (small >= 3 || room.size() <= 16)) rooms.add(room);
        }
        rooms.sort((a, b) -> b.size() - a.size());
        Ctx ctx = new Ctx(occ, floor, blocked, out);
        Style st = style(occ);
        // 4.1: só mobilia cômodo vazio; o que a casa já tem (sala, cozinha, quarto) não se repete
        boolean hasLiving = false, hasKitchen = false, hasBed = false;
        for (BlockState bs0 : occ.values()) {
            String n = BuiltInRegistries.BLOCK.getKey(bs0.getBlock()).getPath();
            if (bs0.getBlock() instanceof BedBlock) hasBed = true;
            if (n.contains("sofa") || n.startsWith("tv_") || n.equals("painel_tv")) hasLiving = true;
            if (n.contains("furnace") || n.contains("smoker") || n.contains("crafting") || n.contains("cauldron")) hasKitchen = true;
        }
        int bedrooms = 0, baths = 0;
        for (int r = 0, done = 0; r < rooms.size() && done < 24; r++) {
            List<BlockPos> room = rooms.get(r);
            if (!emptyRoom(occ, room)) continue;
            Set<Long> cells = new HashSet<>();
            for (BlockPos p : room) cells.add(p.asLong());
            int before = out.size();
            int rx0 = Integer.MAX_VALUE, rx1 = Integer.MIN_VALUE, rz0 = Integer.MAX_VALUE, rz1 = Integer.MIN_VALUE;
            for (BlockPos p : room) { rx0 = Math.min(rx0, p.getX()); rx1 = Math.max(rx1, p.getX()); rz0 = Math.min(rz0, p.getZ()); rz1 = Math.max(rz1, p.getZ()); }
            int narrow = Math.min(rx1 - rx0, rz1 - rz0) + 1;
            boolean bedroomRoom = false;
            if (room.size() <= 12 || narrow <= 2) {
                // banheiro: pequeno ou estreito
                if (baths < 3) { bathroom(ctx, room, cells, st); baths++; }
                else storage(ctx, room, cells, st);
            } else if (!hasLiving && room.size() >= 12) {
                living(ctx, room, cells, st);
                if (out.size() > before) hasLiving = true;
                if (!hasKitchen && room.size() > 60) { int k = out.size(); kitchen(ctx, room, cells, st); if (out.size() > k) hasKitchen = true; }
                if (!hasBed && rooms.size() == 1) { int k = out.size(); bedroom(ctx, room, cells, 0, st); if (out.size() > k) hasBed = true; }
            } else if (!hasKitchen && room.size() >= 10) {
                kitchen(ctx, room, cells, st);
                if (out.size() > before) hasKitchen = true;
            } else if (bedrooms < 8) {
                bedroom(ctx, room, cells, bedrooms, st);
                bedroomRoom = true;
                if (out.size() > before) { bedrooms++; hasBed = true; }
            } else {
                storage(ctx, room, cells, st);
            }
            if (out.size() > before) {
                if (room.size() > 12 && narrow > 2) decorate(ctx, room, cells, st, bedroomRoom);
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
                bedroom(ctx, room, cells, bedrooms, st);
                if (out.size() > before) break;
            }
        }
        return out;
    }

    /** Fechado: andando nas quatro direções acha parede (bloco cheio), vidro ou porta antes de 14 blocos. */
    static boolean enclosed(Map<Long, BlockState> occ, BlockPos c) {
        for (Direction d : H) {
            boolean hit = false;
            for (int k = 1; k <= 40 && !hit; k++) {
                for (int dy = 0; dy <= 1 && !hit; dy++) {
                    BlockState s = occ.get(c.relative(d, k).above(dy).asLong());
                    if (s == null) continue;
                    String n = BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
                    if (n.contains("leaves")) continue;
                    hit = s.getBlock() instanceof DoorBlock || n.contains("glass") || n.contains("iron_bars")
                            || s.isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
                }
            }
            if (!hit) return false;
        }
        return true;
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
                "decorated_pot", "chair", "table", "trapdoor", "pressure_plate", "end_rod"};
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

        /** Bloco firme (parede de verdade, não vidro/porta) em p e até "up" blocos acima. */
        boolean solid(BlockPos p, int up) {
            for (int k = 0; k <= up; k++) {
                BlockState s = occ.get(p.above(k).asLong());
                if (s == null || s.getBlock() instanceof DoorBlock || !s.isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) return false;
                String n = BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
                if (n.contains("glass") || n.contains("leaves") || n.contains("ice")) return false;
            }
            return true;
        }

        void put(BlockPos p, BlockState s) {
            out.put(p, s);
        }
    }

    // ------------------------------------------------------------------ estilo da casa
    /** Madeira e jeito da casa: os móveis são feitos com a madeira dela, como os construtores fazem. */
    record Style(String wood, boolean modern, net.minecraft.world.item.DyeColor rug, net.minecraft.world.item.DyeColor rug2) {}

    private static final String[] WOODS = {"pale_oak", "dark_oak", "oak", "spruce", "birch", "jungle", "acacia", "mangrove", "cherry", "bamboo", "crimson", "warped"};

    static Style style(Map<Long, BlockState> occ) {
        Map<String, Integer> wood = new HashMap<>();
        int modern = 0, total = 0;
        for (BlockState st : occ.values()) {
            String n = BuiltInRegistries.BLOCK.getKey(st.getBlock()).getPath();
            total++;
            if (n.contains("quartz") || n.contains("concrete") || n.contains("glass") || n.equals("smooth_stone") || n.contains("white_terracotta")
                    || n.contains("iron") || n.contains("calcite") || n.contains("polished_diorite") || n.contains("polished_andesite")) modern++;
            if (n.endsWith("_planks") || n.endsWith("_log") || n.endsWith("_wood") || n.endsWith("_stairs") || n.endsWith("_slab") || n.endsWith("_stem")) {
                for (String w : WOODS) {
                    if (n.startsWith(w + "_") || n.startsWith("stripped_" + w + "_")) {
                        wood.merge(w, 1, Integer::sum);
                        break;
                    }
                }
            }
        }
        String w = wood.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse("oak");
        boolean mod = total > 0 && modern * 4 > total;
        var D = net.minecraft.world.item.DyeColor.class;
        if (mod) return new Style(w.equals("dark_oak") || w.equals("spruce") ? w : (wood.containsKey("birch") ? "birch" : w), true,
                net.minecraft.world.item.DyeColor.LIGHT_GRAY, net.minecraft.world.item.DyeColor.GRAY);
        return new Style(w, false, net.minecraft.world.item.DyeColor.RED, net.minecraft.world.item.DyeColor.BROWN);
    }

    private static Block wood(Style st, String suffix) {
        Block b = BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.withDefaultNamespace(st.wood() + "_" + suffix));
        if (b == null || b == Blocks.AIR) b = BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.withDefaultNamespace("oak_" + suffix));
        return b;
    }

    private static BlockState stairs(Style st, Direction back, boolean top) {
        return wood(st, "stairs").defaultBlockState().setValue(net.minecraft.world.level.block.StairBlock.FACING, back)
                .setValue(net.minecraft.world.level.block.StairBlock.HALF, top ? net.minecraft.world.level.block.state.properties.Half.TOP : net.minecraft.world.level.block.state.properties.Half.BOTTOM);
    }

    /** Alçapão: aberto = painel em pé no lado oposto a "facing"; fechado no alto = tampo fininho. */
    private static BlockState trapdoor(Style st, Direction facing, boolean open, boolean top) {
        return wood(st, "trapdoor").defaultBlockState().setValue(net.minecraft.world.level.block.TrapDoorBlock.FACING, facing)
                .setValue(net.minecraft.world.level.block.TrapDoorBlock.OPEN, open)
                .setValue(net.minecraft.world.level.block.TrapDoorBlock.HALF, top ? net.minecraft.world.level.block.state.properties.Half.TOP : net.minecraft.world.level.block.state.properties.Half.BOTTOM);
    }

    private static BlockState slabTop(Style st) {
        return wood(st, "slab").defaultBlockState().setValue(net.minecraft.world.level.block.SlabBlock.TYPE, net.minecraft.world.level.block.state.properties.SlabType.TOP);
    }

    private static BlockState barrel(Direction f) {
        return Blocks.BARREL.defaultBlockState().setValue(net.minecraft.world.level.block.BarrelBlock.FACING, f);
    }

    private static BlockState carpet(net.minecraft.world.item.DyeColor c) {
        return com.boombox.compat.Colors.block_CARPET(c).defaultBlockState();
    }

    private static final Block[] PLANTS = {Blocks.POTTED_FERN, Blocks.POTTED_AZALEA, Blocks.POTTED_RED_TULIP, Blocks.POTTED_BLUE_ORCHID, Blocks.POTTED_OXEYE_DAISY,
            Blocks.POTTED_FLOWERING_AZALEA, Blocks.POTTED_LILY_OF_THE_VALLEY};

    private static BlockState plant(BlockPos p) {
        return PLANTS[Math.floorMod(p.getX() * 31 + p.getZ() * 17 + p.getY(), PLANTS.length)].defaultBlockState();
    }

    // ------------------------------------------------------------------ cômodos
    /** Uma fileira de "n" células livres encostadas na mesma parede (parede firme até a altura "tall"). */
    private static BlockPos[] wallRun(Ctx c, List<BlockPos> room, Set<Long> cells, int n, int tall, Direction[] wallOut) {
        for (BlockPos p : room) {
            Direction w = c.wall(p);
            if (w == null) continue;
            Direction along = w.getClockWise();
            BlockPos[] run = new BlockPos[n];
            boolean ok = true;
            for (int i = 0; i < n && ok; i++) {
                run[i] = p.relative(along, i);
                ok = c.free(run[i], cells) && c.solid(run[i].relative(w), tall) && c.free(run[i].relative(w.getOpposite()), cells);
            }
            if (ok) {
                wallOut[0] = w;
                return run;
            }
        }
        return null;
    }

    /** Canto livre (duas paredes). */
    private static BlockPos corner(Ctx c, List<BlockPos> room, Set<Long> cells) {
        for (BlockPos p : room) {
            if (!c.free(p, cells)) continue;
            int walls = 0;
            for (Direction d : H) if (c.solid(p.relative(d), 2)) walls++;
            if (walls >= 2) return p;
        }
        return null;
    }

    /** Sala: sofá (de madeira com braços, ou o sofá do mod na casa moderna) encostado numa parede, mesinha de centro com tapete,
     *  na parede da frente a TV (casa moderna) ou uma estante; abajur de pé e plantas nos cantos. */
    private static void living(Ctx c, List<BlockPos> room, Set<Long> cells, Style st) {
        Direction[] wo = new Direction[1];
        BlockPos[] sofa = wallRun(c, room, cells, 3, 1, wo);
        if (sofa != null) {
            Direction w = wo[0], face = w.getOpposite(), along = w.getClockWise();
            for (int i = 0; i < 3; i++) {
                if (st.modern()) {
                    Blocks40.Part part = i == 0 ? Blocks40.Part.RIGHT : i == 1 ? Blocks40.Part.MIDDLE : Blocks40.Part.LEFT;
                    BlockState s = Blocks40.SOFAS[0].defaultBlockState().setValue(FacingBlock.FACING, face).setValue(Blocks40.PART, part);
                    c.put(sofa[i], s);
                } else {
                    c.put(sofa[i], stairs(st, w, false));
                }
            }
            if (!st.modern()) {
                // braços: alçapão aberto do lado de fora de cada ponta
                BlockPos l = sofa[0].relative(along.getOpposite()), r = sofa[2].relative(along);
                if (c.free(l, cells)) c.put(l, trapdoor(st, along.getOpposite(), true, false));
                if (c.free(r, cells)) c.put(r, trapdoor(st, along, true, false));
            }
            // mesinha de centro (1 de distância) e tapete em volta
            BlockPos mid = sofa[1].relative(face, 2);
            if (c.free(mid, cells) && c.free(mid.relative(face), cells)) {
                c.put(mid, st.modern() ? slabTop(st) : trapdoor(st, face, false, true));
                for (int a = -1; a <= 1; a++) {
                    for (int b = -1; b <= 1; b++) {
                        BlockPos q = mid.relative(along, a).relative(face, b);
                        if (q.equals(mid)) continue;
                        if (c.free(q, cells)) c.put(q, carpet((a == 0 || b == 0) ? st.rug() : st.rug2()));
                    }
                }
                if (st.modern()) c.put(mid.above(), plant(mid));
            }
            // parede da frente: TV (moderna) ou estante
            BlockPos q = sofa[1];
            BlockPos front = null;
            for (int k = 1; k <= 10; k++) {
                q = q.relative(face);
                if (!cells.contains(q.asLong())) break;
                if (k >= 4 && c.solid(q.relative(face), 2)) { front = q; break; }
            }
            if (front != null && c.free(front, cells)) {
                if (st.modern()) {
                    c.put(front, ModBlocks.BLOCKS.get(SpeakerType.TV_MEDIUM).defaultBlockState().setValue(BoomboxBlock.FACING, w));
                    for (Direction side : new Direction[]{along, along.getOpposite()}) {
                        BlockPos s = front.relative(side);
                        if (c.free(s, cells)) c.put(s, ModBlocks.BLOCKS.get(SpeakerType.PARTY_SMALL).defaultBlockState().setValue(BoomboxBlock.FACING, w));
                    }
                } else {
                    for (Direction side : new Direction[]{null, along, along.getOpposite()}) {
                        BlockPos s = side == null ? front : front.relative(side);
                        if (!c.free(s, cells) || !c.solid(s.relative(face), 2)) continue;
                        c.put(s, side == null ? Blocks.CHISELED_BOOKSHELF.defaultBlockState().setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, w)
                                : Blocks.BOOKSHELF.defaultBlockState());
                        c.put(s.above(), side == null ? plant(s) : Blocks.BOOKSHELF.defaultBlockState());
                    }
                }
            }
        }
        // abajur de pé e planta nos cantos
        BlockPos k1 = corner(c, room, cells);
        if (k1 != null) {
            c.put(k1, wood(st, "fence").defaultBlockState());
            c.put(k1.above(), Blocks.LANTERN.defaultBlockState());
        }
        BlockPos k2 = corner(c, room, cells);
        if (k2 != null) c.put(k2, plant(k2));
    }

    /** Cozinha: bancada na parede (balcão de escada virada, fogão, pia, gaveteiro), armário alto em cima, e a mesa de jantar
     *  com cadeiras no meio do cômodo. */
    private static void kitchen(Ctx c, List<BlockPos> room, Set<Long> cells, Style st) {
        Direction[] wo = new Direction[1];
        BlockPos[] run = null;
        for (int n = 6; n >= 3 && run == null; n--) run = wallRun(c, room, cells, n, 1, wo);
        if (run != null) {
            Direction w = wo[0], face = w.getOpposite();
            for (int i = 0; i < run.length; i++) {
                BlockState b = switch (i % 6) {
                    case 1 -> Blocks.SMOKER.defaultBlockState().setValue(net.minecraft.world.level.block.SmokerBlock.FACING, face);
                    case 3 -> Blocks.WATER_CAULDRON.defaultBlockState().setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3);
                    case 5 -> barrel(face);
                    default -> stairs(st, w, true);
                };
                c.put(run[i], b);
                // armário: painel na altura da cabeça, só onde a parede é firme
                BlockPos up = run[i].above(2);
                if (c.solid(up.relative(w), 0) && !c.occ().containsKey(up.asLong()) && !c.out().containsKey(up)) c.put(up, trapdoor(st, w, true, true));
            }
            BlockPos top = run[0].above();
            if (!c.occ().containsKey(top.asLong())) c.put(top, plant(top));
        }
        dining(c, room, cells, st);
    }

    /** Mesa de jantar (2 lugares de comprimento) com 4 cadeiras. */
    private static void dining(Ctx c, List<BlockPos> room, Set<Long> cells, Style st) {
        for (BlockPos p : room) {
            BlockPos e = p.relative(Direction.EAST);
            BlockPos[] around = {p.north(), e.north(), p.south(), e.south(), p.west(), e.east(), p.north(2), e.north(2), p.south(2), e.south(2)};
            if (!c.free(p, cells) || !c.free(e, cells) || c.wall(p) != null || c.wall(e) != null) continue;
            boolean ok = true;
            for (BlockPos a : around) ok &= c.free(a, cells);
            if (!ok) continue;
            if (st.modern()) {
                c.put(p, Blocks40.MESA_JANTAR_BRANCA.defaultBlockState());
                c.put(e, Blocks40.MESA_JANTAR_BRANCA.defaultBlockState());
                c.put(p.north(), Blocks40.CADEIRA_JANTAR.defaultBlockState().setValue(FacingBlock.FACING, Direction.SOUTH));
                c.put(e.north(), Blocks40.CADEIRA_JANTAR.defaultBlockState().setValue(FacingBlock.FACING, Direction.SOUTH));
                c.put(p.south(), Blocks40.CADEIRA_JANTAR.defaultBlockState().setValue(FacingBlock.FACING, Direction.NORTH));
                c.put(e.south(), Blocks40.CADEIRA_JANTAR.defaultBlockState().setValue(FacingBlock.FACING, Direction.NORTH));
            } else {
                // tampo de laje com toalha (placa de pressão) e cadeiras de escada com o encosto para fora
                c.put(p, slabTop(st));
                c.put(e, slabTop(st));
                c.put(p.above(), wood(st, "pressure_plate").defaultBlockState());
                c.put(e.above(), plant(e));
                c.put(p.north(), stairs(st, Direction.NORTH, false));
                c.put(e.north(), stairs(st, Direction.NORTH, false));
                c.put(p.south(), stairs(st, Direction.SOUTH, false));
                c.put(e.south(), stairs(st, Direction.SOUTH, false));
            }
            return;
        }
    }

    private static final String[] BED_COLORS = {"red", "light_blue", "lime", "purple", "pink", "yellow", "white", "orange"};

    /** Quarto: cama com a cabeceira na parede e criados-mudos dos dois lados, guarda-roupa de gavetas, escrivaninha com cadeira e tapete. */
    private static void bedroom(Ctx c, List<BlockPos> room, Set<Long> cells, int n, Style st) {
        for (BlockPos p : room) {
            Direction w = c.wall(p);
            if (w == null || !c.free(p, cells) || !c.solid(p.relative(w), 1)) continue;
            BlockPos foot = p.relative(w.getOpposite());
            if (!c.free(foot, cells) || !c.free(foot.relative(w.getOpposite()), cells)) continue;
            String color = st.modern() ? (n % 2 == 0 ? "white" : "light_gray") : BED_COLORS[n % BED_COLORS.length];
            Block bed = BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.withDefaultNamespace(color + "_bed"));
            c.put(p, bed.defaultBlockState().setValue(BedBlock.FACING, w).setValue(BedBlock.PART, BedPart.HEAD));
            c.put(foot, bed.defaultBlockState().setValue(BedBlock.FACING, w).setValue(BedBlock.PART, BedPart.FOOT));
            // criados-mudos
            for (Direction side : new Direction[]{w.getClockWise(), w.getCounterClockWise()}) {
                BlockPos s = p.relative(side);
                if (!c.free(s, cells) || !c.solid(s.relative(w), 0)) continue;
                if (st.modern()) {
                    c.put(s, slabTop(st));
                    c.put(s.above(), Blocks.END_ROD.defaultBlockState());
                } else {
                    c.put(s, barrel(Direction.UP));
                    c.put(s.above(), Blocks.LANTERN.defaultBlockState());
                }
            }
            // tapete aos pés da cama
            BlockPos r = foot.relative(w.getOpposite());
            for (BlockPos q : new BlockPos[]{r, r.relative(w.getClockWise()), r.relative(w.getCounterClockWise())}) {
                if (c.free(q, cells)) c.put(q, carpet(st.rug()));
            }
            // guarda-roupa: 2 x 2 de gavetas (barris) numa parede longe da cama
            Direction[] wo = new Direction[1];
            BlockPos[] ward = null;
            for (BlockPos q : room) {
                if (q.distManhattan(p) < 3) continue;
                Direction qw = c.wall(q);
                if (qw == null) continue;
                BlockPos q2 = q.relative(qw.getClockWise());
                if (c.free(q, cells) && c.free(q2, cells) && c.solid(q.relative(qw), 1) && c.solid(q2.relative(qw), 1)
                        && c.free(q.relative(qw.getOpposite()), cells) && c.free(q2.relative(qw.getOpposite()), cells)) {
                    ward = new BlockPos[]{q, q2};
                    wo[0] = qw;
                    break;
                }
            }
            if (ward != null) {
                for (BlockPos q : ward) {
                    c.put(q, barrel(wo[0].getOpposite()));
                    c.put(q.above(), barrel(wo[0].getOpposite()));
                }
            }
            // escrivaninha com cadeira
            for (BlockPos q : room) {
                if (q.distManhattan(p) < 3) continue;
                Direction qw = c.wall(q);
                if (qw == null || !c.free(q, cells) || !c.solid(q.relative(qw), 0)) continue;
                BlockPos chair = q.relative(qw.getOpposite());
                if (!c.free(chair, cells) || !c.free(chair.relative(qw.getOpposite()), cells)) continue;
                c.put(q, slabTop(st));
                c.put(q.above(), st.modern() ? plant(q) : Blocks.CANDLE.defaultBlockState());
                c.put(chair, stairs(st, qw.getOpposite(), false));
                break;
            }
            return;
        }
    }

    /** Despensa: barris e baú encostados, e um vaso. */
    private static void storage(Ctx c, List<BlockPos> room, Set<Long> cells, Style st) {
        int n = 0;
        for (BlockPos p : room) {
            Direction w = c.wall(p);
            if (w == null || !c.free(p, cells) || !c.solid(p.relative(w), 0)) continue;
            c.put(p, n == 1 ? Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.FACING, w.getOpposite()) : barrel(w.getOpposite()));
            if (n == 0) c.put(p.above(), barrel(Direction.UP));
            if (++n >= 4) break;
        }
        BlockPos k = corner(c, room, cells);
        if (k != null) c.put(k, Blocks.DECORATED_POT.defaultBlockState());
    }

    // ------------------------------------------------------------------ enfeitar o cômodo todo
    /**
     * Depois do móvel principal: anda pelas paredes e põe, a cada poucos blocos, poltrona com braços, estante de dois
     * andares, aparador com abajur, planta, baú com vaso, atril; no meio dos cômodos grandes um tapete com borda e uma
     * mesinha com planta; e lustres espalhados pelo teto.
     */
    private static void decorate(Ctx c, List<BlockPos> room, Set<Long> cells, Style st, boolean bedroom) {
        // ---- tapete grande no meio
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
        for (BlockPos p : room) { minX = Math.min(minX, p.getX()); maxX = Math.max(maxX, p.getX()); minZ = Math.min(minZ, p.getZ()); maxZ = Math.max(maxZ, p.getZ()); }
        int y = room.get(0).getY();
        int w = maxX - minX + 1, d = maxZ - minZ + 1;
        if (w >= 7 && d >= 7) {
            int cx = (minX + maxX) / 2, cz = (minZ + maxZ) / 2;
            int rx = Math.min(3, (w - 4) / 2), rz = Math.min(3, (d - 4) / 2);
            BlockPos mid = new BlockPos(cx, y, cz);
            boolean clear = true;
            for (int dx = -rx; dx <= rx && clear; dx++) for (int dz = -rz; dz <= rz && clear; dz++) clear = cells.contains(mid.offset(dx, 0, dz).asLong());
            if (clear) {
                for (int dx = -rx; dx <= rx; dx++) {
                    for (int dz = -rz; dz <= rz; dz++) {
                        BlockPos q = mid.offset(dx, 0, dz);
                        if (!c.free(q, cells)) continue;
                        boolean border = Math.abs(dx) == rx || Math.abs(dz) == rz;
                        c.put(q, carpet(border ? st.rug2() : st.rug()));
                    }
                }
                if (!bedroom && c.out().get(mid) != null && c.out().get(mid).getBlock().getDescriptionId().contains("carpet")) {
                    c.out().remove(mid);
                    c.put(mid, st.modern() ? slabTop(st) : trapdoor(st, Direction.NORTH, false, true));
                    c.put(mid.above(), plant(mid));
                }
            }
        }
        // ---- coisas encostadas nas paredes, espaçadas
        List<BlockPos> placed = new ArrayList<>();
        for (BlockPos p : c.out().keySet()) if (p.getY() == y && cells.contains(p.asLong()) && !c.out().get(p).getBlock().getDescriptionId().contains("carpet")) placed.add(p);
        int[] kinds = bedroom ? new int[]{1, 0, 3, 2, 4} : new int[]{0, 1, 2, 3, 4, 5};
        int n = 0, limit = Math.max(2, room.size() / 7);
        for (BlockPos p : room) {
            if (n >= limit) break;
            Direction wd = c.wall(p);
            if (wd == null || !c.free(p, cells) || !c.solid(p.relative(wd), 1)) continue;
            if (!c.free(p.relative(wd.getOpposite()), cells) && !isCarpet(c, p.relative(wd.getOpposite()))) continue;
            boolean near = false;
            for (BlockPos q : placed) if (q.distManhattan(p) < 3) { near = true; break; }
            if (near) continue;
            Direction face = wd.getOpposite(), along = wd.getClockWise();
            int kind = kinds[n % kinds.length];
            boolean ok = true;
            switch (kind) {
                case 0 -> { // estante de dois andares
                    if (c.occ().containsKey(p.above().asLong())) { ok = false; break; }
                    c.put(p, Blocks.BOOKSHELF.defaultBlockState());
                    c.put(p.above(), Blocks.BOOKSHELF.defaultBlockState());
                }
                case 1 -> { // poltrona com braços e mesinha do lado
                    c.put(p, stairs(st, wd, false));
                    BlockPos l = p.relative(along.getOpposite()), r = p.relative(along);
                    if (c.free(l, cells)) c.put(l, trapdoor(st, along.getOpposite(), true, false));
                    if (c.free(r, cells) && c.solid(r.relative(wd), 0)) {
                        c.put(r, barrel(Direction.UP));
                        c.put(r.above(), st.modern() ? Blocks.END_ROD.defaultBlockState() : Blocks.LANTERN.defaultBlockState());
                    }
                }
                case 2 -> { // aparador com abajur e planta
                    c.put(p, stairs(st, wd, true));
                    c.put(p.above(), st.modern() ? Blocks.END_ROD.defaultBlockState() : Blocks.LANTERN.defaultBlockState());
                    BlockPos r = p.relative(along);
                    if (c.free(r, cells) && c.solid(r.relative(wd), 0)) {
                        c.put(r, stairs(st, wd, true));
                        c.put(r.above(), plant(r));
                    }
                }
                case 3 -> c.put(p, plant(p)); // planta
                case 4 -> { // baú com vaso decorado do lado
                    c.put(p, Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.FACING, face));
                    BlockPos r = p.relative(along);
                    if (c.free(r, cells)) c.put(r, Blocks.DECORATED_POT.defaultBlockState());
                }
                default -> { // atril (rústico) ou luminária de pé (moderno)
                    if (st.modern()) {
                        c.put(p, wood(st, "fence").defaultBlockState());
                        c.put(p.above(), Blocks.END_ROD.defaultBlockState());
                    } else {
                        c.put(p, Blocks.LECTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LecternBlock.FACING, face));
                    }
                }
            }
            if (!ok) continue;
            placed.add(p);
            n++;
        }
        // ---- lustres pelo teto (um a cada 5 blocos)
        for (BlockPos p : room) {
            if (Math.floorMod(p.getX(), 5) != 2 || Math.floorMod(p.getZ(), 5) != 2) continue;
            for (int k = 2; k <= 8; k++) {
                if (c.occ().containsKey(p.above(k).asLong())) {
                    BlockPos at = p.above(k - 1);
                    if (k >= 3 && !c.out().containsKey(at) && !c.out().containsKey(at.below()))
                        c.put(at, Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true));
                    break;
                }
            }
        }
    }

    private static boolean isCarpet(Ctx c, BlockPos p) {
        BlockState s = c.out().get(p);
        return s != null && s.getBlock().getDescriptionId().contains("carpet");
    }

    /** Banheiro: vaso, pia, banheira (ou chuveiro), tapete branco, planta e luz. */
    private static void bathroom(Ctx c, List<BlockPos> room, Set<Long> cells, Style st) {
        List<BlockPos> walls = new ArrayList<>();
        for (BlockPos p : room) {
            Direction w = c.wall(p);
            if (w != null && c.free(p, cells) && c.solid(p.relative(w), 0)) walls.add(p);
        }
        BlockState white = BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.withDefaultNamespace("quartz_stairs")).defaultBlockState();
        int step = 0;
        for (BlockPos p : walls) {
            if (!c.free(p, cells)) continue;
            Direction w = c.wall(p);
            Direction along = w.getClockWise();
            boolean spaced = true;
            for (BlockPos q : c.out().keySet()) if (q.getY() == p.getY() && q.distManhattan(p) < 2 && cells.contains(q.asLong())) spaced = false;
            if (!spaced) continue;
            switch (step) {
                case 0 -> { // vaso sanitário: escada branca com o encosto na parede e a caixa (alçapão de ferro) atrás
                    c.put(p, white.setValue(net.minecraft.world.level.block.StairBlock.FACING, w));
                    BlockPos up = p.above();
                    if (!c.occ().containsKey(up.asLong())) c.put(up, Blocks.IRON_TRAPDOOR.defaultBlockState()
                            .setValue(net.minecraft.world.level.block.TrapDoorBlock.FACING, w.getOpposite()).setValue(net.minecraft.world.level.block.TrapDoorBlock.OPEN, true));
                }
                case 1 -> { // pia com espelho (vidro) e torneira (gancho)
                    c.put(p, Blocks.WATER_CAULDRON.defaultBlockState().setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3));
                    BlockPos up = p.above();
                    if (!c.occ().containsKey(up.asLong())) c.put(up, Blocks.TRIPWIRE_HOOK.defaultBlockState()
                            .setValue(net.minecraft.world.level.block.TripWireHookBlock.FACING, w.getOpposite()));
                }
                case 2 -> { // banheira de dois (ou chuveiro de um)
                    BlockPos r = p.relative(along);
                    c.put(p, Blocks.WATER_CAULDRON.defaultBlockState().setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3));
                    if (c.free(r, cells) && c.wall(r) == w) c.put(r, Blocks.WATER_CAULDRON.defaultBlockState().setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3));
                    else {
                        BlockPos head = p.above(2);
                        if (!c.occ().containsKey(head.asLong())) c.put(head, Blocks.IRON_TRAPDOOR.defaultBlockState()
                                .setValue(net.minecraft.world.level.block.TrapDoorBlock.HALF, net.minecraft.world.level.block.state.properties.Half.TOP));
                    }
                }
                case 3 -> c.put(p, plant(p));
                default -> { }
            }
            step++;
            if (step > 3) break;
        }
        for (BlockPos p : room) if (c.free(p, cells)) c.put(p, carpet(net.minecraft.world.item.DyeColor.WHITE));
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
