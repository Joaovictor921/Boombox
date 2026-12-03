package com.boombox.village;

import com.boombox.BoomboxMod;
import com.boombox.WorldStats;
import com.boombox.entity.ModEntities;
import com.boombox.entity.Raver;
import com.boombox.entity.RaverRoles;
import com.boombox.mixin.BlockDisplayInvoker;
import com.boombox.mixin.DisplayInvoker;
import com.boombox.server.Features38;
import com.mojang.math.Transformation;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Casa própria (3.10, refeita na 4.0). O pedreiro da vila vende plantas de casa. Duas formas de construir:
 * <ul>
 *     <li><b>Pedreiro</b>: você paga a mão de obra em esmeraldas e põe os materiais (a lista exata da casa) no barril
 *     "Depósito da Obra" que fica no canto do terreno. Ele limpa o terreno e levanta a casa bloco a bloco, gastando o que
 *     está no depósito; se faltar algo, a obra para e ele avisa o que falta.</li>
 *     <li><b>Eu construo</b>: você paga só o projeto e aparecem blocos-guia (pequenos e brilhando) mostrando o bloco de
 *     cada lugar, uma camada por vez, como no Litematica. Pôs o bloco certo, o guia some.</li>
 * </ul>
 * O terreno pode ser em qualquer lugar onde a casa caiba. 4.0: as vilas também crescem sozinhas (aldeões novos e casas
 * novas que o pedreiro levanta de tempos em tempos).
 */
public class Casas extends SavedData {
    public static final int MODE_PEDREIRO = 0, MODE_SELF = 1, MODE_VILA = 2;
    public static final int UI_CASAS = 6, A_CASA_BUY = 7, UI_CASA_PREVIEW = 8, A_CASA_PREVIEW = 9;
    public static final String PEDREIRO_NAME = "Pedreiro Tião";
    public static final String GUIDE_TAG = "boombox_guia";

    /** Uma obra (ou casa pronta). */
    public static final class Obra {
        UUID owner;
        String ownerName = "", planta = "";
        int mode;
        BlockPos center = BlockPos.ZERO, origin = BlockPos.ZERO, deposit;
        int rot, lot, ground;
        /** 0 = limpando o terreno, 1 = construindo, 2 = pronta. */
        int phase;
        int idx, clearX;
        boolean freeMats, done;
        long villageId;
        // só na memória
        int stuckTicks;
        Item missing;
        final Map<Long, UUID> guides = new HashMap<>();
        int guideLayer = Integer.MIN_VALUE;

        public String plantaId() { return planta; }
        public int mode() { return mode; }
        public boolean done() { return done; }
        public int progress() { return idx; }
        public int phase() { return phase; }
        public BlockPos deposit() { return deposit; }
        public BlockPos origin() { return origin; }
        public int rot() { return rot; }
    }

    private final List<Obra> obras = new ArrayList<>();
    /** Vilas: casas que já cresceram (id da vila → [quantas, último dia]). */
    private final Map<Long, int[]> growth = new HashMap<>();

    public static final SavedDataType<Casas> TYPE = new SavedDataType<>(BoomboxMod.id("casas"), Casas::new,
            Codec.STRING.fieldOf("data").codec().xmap(Casas::decode, Casas::encode), null);

    public static Casas get(MinecraftServer server) {
        return server.getDataStorage().computeIfAbsent(TYPE);
    }

    public List<Obra> obras() {
        return obras;
    }

    private String encode() {
        StringBuilder sb = new StringBuilder();
        for (Obra o : obras) {
            sb.append("O\t").append(o.owner).append('\t').append(b64(o.ownerName)).append('\t').append(b64(o.planta)).append('\t').append(o.mode).append('\t')
                    .append(o.center.asLong()).append('\t').append(o.origin.asLong()).append('\t').append(o.deposit == null ? 0 : o.deposit.asLong()).append('\t')
                    .append(o.rot).append('\t').append(o.lot).append('\t').append(o.ground).append('\t').append(o.phase).append('\t').append(o.idx).append('\t')
                    .append(o.clearX).append('\t').append(o.freeMats ? 1 : 0).append('\t').append(o.done ? 1 : 0).append('\t').append(o.villageId).append('\n');
        }
        for (var e : growth.entrySet()) sb.append("G\t").append(e.getKey()).append('\t').append(e.getValue()[0]).append('\t').append(e.getValue()[1]).append('\n');
        return sb.toString();
    }

    private static Casas decode(String s) {
        Casas c = new Casas();
        for (String line : s.split("\n")) {
            String[] f = line.split("\t", -1);
            try {
                if (f[0].equals("O") && f.length >= 18) {
                    Obra o = new Obra();
                    o.owner = UUID.fromString(f[1]);
                    o.ownerName = unb64(f[2]);
                    o.planta = unb64(f[3]);
                    o.mode = Integer.parseInt(f[4]);
                    o.center = BlockPos.of(Long.parseLong(f[5]));
                    o.origin = BlockPos.of(Long.parseLong(f[6]));
                    long dep = Long.parseLong(f[7]);
                    o.deposit = dep == 0 ? null : BlockPos.of(dep);
                    o.rot = Integer.parseInt(f[8]);
                    o.lot = Integer.parseInt(f[9]);
                    o.ground = Integer.parseInt(f[10]);
                    o.phase = Integer.parseInt(f[11]);
                    o.idx = Integer.parseInt(f[12]);
                    o.clearX = Integer.parseInt(f[13]);
                    o.freeMats = f[14].equals("1");
                    o.done = f[15].equals("1");
                    o.villageId = Long.parseLong(f[16]);
                    c.obras.add(o);
                } else if (f[0].equals("G") && f.length >= 4) {
                    c.growth.put(Long.parseLong(f[1]), new int[]{Integer.parseInt(f[2]), Integer.parseInt(f[3])});
                }
            } catch (RuntimeException ignored) {
                // linha estragada
            }
        }
        return c;
    }

    private static String b64(String s) {
        return Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8));
    }

    private static String unb64(String s) {
        return new String(Base64.getDecoder().decode(s), StandardCharsets.UTF_8);
    }

    // ------------------------------------------------------------ pedreiro e tique do servidor
    public static void tick(MinecraftServer server) {
        long t = server.getTickCount();
        Casas data = get(server);
        ServerLevel ov = server.overworld();
        for (Obra o : new ArrayList<>(data.obras)) {
            if (o.done || !ov.isLoaded(o.center)) continue;
            tickObra(ov, data, o);
        }
        if (t % 10 == 0) {
            for (var e : new ArrayList<>(PENDING.entrySet())) {
                Pending p = e.getValue();
                if (ov.getGameTime() - p.time > 20 * 15) {
                    PENDING.remove(e.getKey());
                    continue;
                }
                outline(ov, p.fp, ParticleTypes.HAPPY_VILLAGER);
            }
        }
        if (t % 200 != 33) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.level() != ov) continue;
            BlockPos at = new BlockPos(p.getBlockX(), ov.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getBlockX(), p.getBlockZ()), p.getBlockZ());
            Villages.Info v = Villages.at(ov, at);
            if (v == null) continue;
            Raver ped = ensurePedreiro(ov, v);
            if (ped != null) grow(ov, data, v);
        }
    }

    public static Raver ensurePedreiro(ServerLevel sl, Villages.Info v) {
        var near = sl.getEntitiesOfClass(Raver.class, new AABB(v.center()).inflate(120, 60, 120), r -> r.role() == RaverRoles.PEDREIRO);
        if (!near.isEmpty()) return near.get(0);
        if (!sl.isLoaded(v.center())) return null;
        int y = sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, v.center().getX() + 3, v.center().getZ() + 3);
        Raver r = ModEntities.RAVER.create(sl, net.minecraft.world.entity.EntitySpawnReason.EVENT);
        if (r == null) return null;
        r.snapTo(v.center().getX() + 3.5, y, v.center().getZ() + 3.5, 0, 0);
        r.setRole(RaverRoles.PEDREIRO);
        r.setPersistenceRequired();
        sl.addFreshEntity(r);
        return r;
    }

    // ------------------------------------------------------------ 4.0: vila que cresce
    /** De quanto em quanto tempo a vila cresce (tiques; um dia do jogo = 24000). O teste diminui. */
    public static int growEvery = 24000;
    public static final int MAX_GROWTH = 12;

    /** Uma vez por dia do jogo a vila ganha um aldeão novo e, se tiver lugar, o pedreiro levanta uma casa para ele. */
    private static void grow(ServerLevel sl, Casas data, Villages.Info v) {
        long day = sl.getGameTime() / Math.max(1, growEvery);
        int[] g = data.growth.get(v.id());
        if (g == null) {
            data.growth.put(v.id(), new int[]{0, (int) day});
            data.setDirty();
            return;
        }
        if (day <= g[1]) return;
        g[1] = (int) day;
        data.setDirty();
        int villagers = sl.getEntitiesOfClass(net.minecraft.world.entity.npc.villager.Villager.class, new AABB(v.center()).inflate(96, 40, 96)).size();
        if (villagers < 40) spawnVillagers(sl, v.center(), 1);
        if (g[0] >= MAX_GROWTH) return;
        for (Obra o : data.obras) if (o.mode == MODE_VILA && !o.done && o.villageId == v.id()) return;
        List<Plantas.Planta> small = new ArrayList<>();
        for (Plantas.Planta p : Plantas.all(sl)) if (!p.local && p.lot <= 26) small.add(p);
        if (small.isEmpty()) return;
        var rnd = sl.getRandom();
        Plantas.Planta pick = small.get(rnd.nextInt(small.size()));
        for (int tries = 0; tries < 40; tries++) {
            double a = rnd.nextDouble() * Math.PI * 2, r = 40 + rnd.nextDouble() * 90;
            int x = v.center().getX() + (int) (Math.cos(a) * r), z = v.center().getZ() + (int) (Math.sin(a) * r);
            if (!sl.isLoaded(new BlockPos(x, 64, z))) continue;
            BlockPos c = new BlockPos(x, sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
            Direction door = Direction.getApproximateNearest(v.center().getX() - x, 0, v.center().getZ() - z);
            if (check(sl, footprint(pick, c, door).inflatedBy(2, 0, 2), true) != null) continue;
            Obra o = startObra(sl, null, pick, c, door, MODE_VILA);
            o.villageId = v.id();
            g[0]++;
            data.setDirty();
            for (ServerPlayer p : sl.players()) {
                if (p.distanceToSqr(Vec3.atCenterOf(v.center())) < 160 * 160) {
                    p.sendSystemMessage(Component.literal("§6<" + PEDREIRO_NAME + "> §fA " + v.name() + " está crescendo! Chegou família nova e eu vou levantar uma casa ("
                            + pick.name + ") para ela."));
                }
            }
            return;
        }
    }

    private static void spawnVillagers(ServerLevel sl, BlockPos at, int n) {
        for (int i = 0; i < n; i++) {
            var vil = EntityTypes.VILLAGER.create(sl, net.minecraft.world.entity.EntitySpawnReason.BREEDING);
            if (vil == null) return;
            int x = at.getX() + sl.getRandom().nextInt(7) - 3, z = at.getZ() + sl.getRandom().nextInt(7) - 3;
            vil.snapTo(x + 0.5, sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z + 0.5, 0, 0);
            sl.addFreshEntity(vil);
        }
    }

    /** Para o teste: quantas casas a vila já ganhou. */
    public static int grown(MinecraftServer server, long villageId) {
        int[] g = get(server).growth.get(villageId);
        return g == null ? 0 : g[0];
    }

    // ------------------------------------------------------------ catálogo
    /** Clique no pedreiro: catálogo. 1ª linha: esmeraldas da pessoa e se está no criativo; depois uma casa por linha. */
    public static void open(ServerPlayer p) {
        open(p, false);
    }

    /** Por onde a pessoa abriu o catálogo da última vez (livro = o pedreiro cobra taxa). */
    private static final Map<UUID, Boolean> VIA_BOOK = new HashMap<>();

    /** 4.1: pelo Livro de Casas o pedreiro cobra a taxa de vir até você; falando com ele na vila, não tem taxa. */
    public static int fee(Plantas.Planta pl) {
        return Math.max(2, (int) Math.round(pl.price * 0.35));
    }

    public static void open(ServerPlayer p, boolean book) {
        ServerLevel sl = (ServerLevel) p.level();
        VIA_BOOK.put(p.getUUID(), book);
        StringBuilder sb = new StringBuilder();
        sb.append(WorldStats.countEmeralds(p)).append('\t').append(p.isCreative() ? 1 : 0).append('\t').append(book ? 1 : 0).append('\n');
        for (Plantas.Planta pl : Plantas.all(sl)) {
            int fee = book ? fee(pl) : 0;
            sb.append(pl.id).append('\t').append(pl.name).append('\t').append(pl.style).append('\t').append(pl.credit).append('\t')
                    .append(pl.lot).append('\t').append(pl.price + fee).append('\t').append(selfPrice(pl)).append('\t').append(pl.total).append('\t')
                    .append(pl.sx).append(" x ").append(pl.sz).append(" (altura ").append(pl.sy).append(")").append('\t').append(Plantas.materialsText(pl, 6)).append('\t')
                    .append((pl.about + (pl.interior ? " Já vem com os móveis do autor." : " Vem sem móveis: o interior é você quem faz.")).replace('\t', ' '))
                    .append('\t').append(fee).append('\n');
        }
        Features38.send(p, UI_CASAS, sb.toString());
    }

    public static int selfPrice(Plantas.Planta p) {
        return Math.max(1, p.price / 4);
    }

    public static void preview(ServerPlayer p, String id) {
        Plantas.Planta pl = Plantas.get((ServerLevel) p.level(), id);
        if (pl == null) return;
        Features38.send(p, UI_CASA_PREVIEW, id + "\t" + Base64.getEncoder().encodeToString(Plantas.preview(pl)));
    }

    /** Comprou a planta (pedreiro ou eu construo): paga e leva o papel. "data" = id e modo. */
    public static void buy(ServerPlayer p, String data) {
        String[] f = data.split("\t");
        Plantas.Planta pl = Plantas.get((ServerLevel) p.level(), f[0]);
        if (pl == null) return;
        int mode = f.length > 1 && f[1].equals("1") ? MODE_SELF : MODE_PEDREIRO;
        boolean book = VIA_BOOK.getOrDefault(p.getUUID(), false);
        int fee = mode == MODE_PEDREIRO && book ? fee(pl) : 0;
        int price = mode == MODE_SELF ? selfPrice(pl) : pl.price + fee;
        boolean free = p.isCreative();
        if (!free && WorldStats.countEmeralds(p) < price) {
            p.sendSystemMessage(Component.literal("§c<" + PEDREIRO_NAME + "> §f" + (mode == MODE_SELF ? "O projeto" : "A obra") + " (" + pl.name + ") custa "
                    + price + " esmeraldas" + (fee > 0 ? " (com " + fee + " de taxa para eu ir até você)" : "") + ". Junta mais um pouco!"));
            return;
        }
        if (!free) WorldStats.takeEmeralds(p, price);
        ItemStack planta = planta(pl, mode);
        if (!p.getInventory().add(planta)) net.minecraft.world.Containers.dropItemStack(p.level(), p.getX(), p.getY(), p.getZ(), planta);
        p.sendSystemMessage(Component.literal("§6<" + PEDREIRO_NAME + "> §fFechado! Aqui a planta: §e" + pl.name + "§f (" + pl.sx + " x " + pl.sz + "). "
                + "Clique no chão com ela onde quer a casa, olhando para onde vai ficar a frente. "
                + (mode == MODE_SELF ? "§bVão aparecer blocos-guia mostrando o que pôr em cada lugar."
                : free ? "§7(Modo criativo: não precisa de material.)" : "§bPonha os materiais no barril \"Depósito da Obra\" que vai aparecer no canto do terreno.")));
        if (mode == MODE_PEDREIRO && !free) p.sendSystemMessage(Component.literal("§7Materiais: " + Plantas.materialsText(pl, 60)));
        if (!pl.interior) p.sendSystemMessage(Component.literal("§eAtenção: §fessa casa vem sem móveis. O interior é você quem faz."));
    }

    public static ItemStack planta(Plantas.Planta pl, int mode) {
        ItemStack s = new ItemStack(Items.PAPER);
        s.set(DataComponents.CUSTOM_NAME, Component.literal((mode == MODE_SELF ? "§bProjeto: " : "§ePlanta: ") + pl.name + " §7(" + pl.sx + "x" + pl.sz + ")"));
        CompoundTag tag = new CompoundTag();
        tag.putString("boombox_casa", pl.id);
        tag.putInt("boombox_modo", mode);
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        s.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        return s;
    }

    public static String plantaModel(ItemStack s) {
        if (!s.is(Items.PAPER)) return null;
        CustomData cd = s.get(DataComponents.CUSTOM_DATA);
        if (cd == null) return null;
        return cd.copyTag().getStringOr("boombox_casa", null);
    }

    private static int plantaMode(ItemStack s) {
        CustomData cd = s.get(DataComponents.CUSTOM_DATA);
        return cd == null ? 0 : cd.copyTag().getIntOr("boombox_modo", 0);
    }

    // ------------------------------------------------------------ marcar o terreno
    private record Pending(String planta, int mode, BlockPos center, BoundingBox fp, Direction door, long time) {}

    private static final Map<UUID, Pending> PENDING = new HashMap<>();

    public static InteractionResult useOn(Player player, BlockPos clicked) {
        if (!(player instanceof ServerPlayer p) || !(p.level() instanceof ServerLevel sl)) return InteractionResult.PASS;
        ItemStack hand = p.getMainHandItem();
        String id = plantaModel(hand);
        Plantas.Planta pl = id == null ? null : Plantas.get(sl, id);
        if (pl == null) return InteractionResult.PASS;
        int mode = plantaMode(hand);
        Direction face = p.getDirection();
        // a frente da casa fica no bloco depois do clique; o terreno é só o tamanho da casa
        BoundingBox fp0 = footprint(pl, BlockPos.ZERO, face.getOpposite());
        int depth = face.getAxis() == Direction.Axis.X ? fp0.getXSpan() : fp0.getZSpan();
        BlockPos center = clicked.relative(face, depth / 2 + 1);
        // 4.1: o chão da casa fica na altura do bloco clicado (no morro o pedreiro aplaina nessa altura). Se clicou no fundo de
        // um lago/rio (o clique atravessa a água), vale a superfície da água.
        int gy = clicked.getY() + 1;
        if (!sl.getFluidState(clicked.above()).isEmpty()) gy = sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, clicked.getX(), clicked.getZ());
        center = new BlockPos(center.getX(), gy, center.getZ());
        Pending old = PENDING.get(p.getUUID());
        if (old != null && old.planta.equals(id) && old.center.distManhattan(center) <= 4 && sl.getGameTime() - old.time < 20 * 15) {
            PENDING.remove(p.getUUID());
            String why = check(sl, old.fp, false);
            if (why != null) {
                p.sendSystemMessage(Component.literal("§c<" + PEDREIRO_NAME + "> §f" + why));
                return InteractionResult.SUCCESS;
            }
            hand.shrink(1);
            startObra(sl, p, pl, old.center, old.door, old.mode);
            return InteractionResult.SUCCESS;
        }
        BoundingBox fp = footprint(pl, center, face.getOpposite());
        String why = check(sl, fp, false);
        if (why != null) {
            p.sendSystemMessage(Component.literal("§c<" + PEDREIRO_NAME + "> §f" + why));
            return InteractionResult.SUCCESS;
        }
        PENDING.put(p.getUUID(), new Pending(id, mode, center, fp, face.getOpposite(), sl.getGameTime()));
        outline(sl, fp, ParticleTypes.HAPPY_VILLAGER);
        int kind = siteKind(sl, fp);
        p.sendSystemMessage(Component.literal("§a▣ Terreno " + fp.getXSpan() + " x " + fp.getZSpan() + " (o tamanho da casa) marcado (contorno verde). §fClique de novo no mesmo lugar para começar. "
                + "§7Tudo que estiver dentro do terreno vai para o chão."
                + ((kind & 1) != 0 ? " §bTem água: o pedreiro faz o chão e uma ponte até a margem." : "")
                + ((kind & 2) != 0 ? " §6Tem morro: o pedreiro corta o que atrapalha e aplaina." : "")));
        return InteractionResult.SUCCESS;
    }

    /** O terreno serve? null = serve. Para o jogador vale qualquer lugar: na água o pedreiro faz o chão e a ponte, no morro ele corta o que atrapalha. */
    public static String check(ServerLevel sl, BlockPos center, int size) {
        return check(sl, square(center, size), false);
    }

    public static String check(ServerLevel sl, BlockPos center, int size, boolean strict) {
        return check(sl, square(center, size), strict);
    }

    /** strict = só chão firme e plano (as casas novas da vila). */
    public static String check(ServerLevel sl, BoundingBox fp, boolean strict) {
        int ground = fp.minY();
        if (ground + 4 >= sl.getMaxY()) return "Alto demais: a casa passaria do limite do mundo.";
        int stepX = Math.max(1, fp.getXSpan() / 8), stepZ = Math.max(1, fp.getZSpan() / 8);
        for (int x = fp.minX(); x <= fp.maxX() + stepX - 1; x += stepX) {
            for (int z = fp.minZ(); z <= fp.maxZ() + stepZ - 1; z += stepZ) {
                BlockPos q = new BlockPos(Math.min(x, fp.maxX()), ground, Math.min(z, fp.maxZ()));
                if (!sl.isLoaded(q)) return "Chegue mais perto do terreno (ele ainda não carregou inteiro).";
                int top = sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, q.getX(), q.getZ());
                if (strict) {
                    int floor = sl.getHeight(Heightmap.Types.OCEAN_FLOOR, q.getX(), q.getZ());
                    if (top - floor > 1) return "Tem água no terreno.";
                    if (Math.abs(top - ground) > 14) return "O terreno é inclinado demais.";
                }
                if (sl.getBlockState(new BlockPos(q.getX(), top - 1, q.getZ())).getFluidState().is(net.minecraft.tags.FluidTags.LAVA)) return "Tem lava no terreno. Aí não dá.";
                BlockPos at = new BlockPos(q.getX(), top, q.getZ());
                var s = sl.structureManager().getStructureWithPieceAt(at, StructureTags.VILLAGE);
                if (s != null && s.isValid()) {
                    for (StructurePiece pc : s.getPieces()) {
                        if (pc.getBoundingBox().isInside(at) && !(pc instanceof PoolElementStructurePiece pe && pe.getElement().toString().contains("/streets/"))) {
                            return "Esse terreno pega numa construção da vila. Escolha um lugar livre.";
                        }
                    }
                }
            }
        }
        for (Obra o : get(sl.getServer()).obras) {
            BoundingBox ob = obraBox(sl, o).inflatedBy(1, 0, 1);
            if (ob.minX() <= fp.maxX() && ob.maxX() >= fp.minX() && ob.minZ() <= fp.maxZ() && ob.maxZ() >= fp.minZ()) {
                return "Esse terreno pega na casa " + (o.done ? "" : "(em obra) ") + "de " + o.ownerName + ".";
            }
        }
        return null;
    }

    /** 4.1: o terreno é do tamanho exato da casa: o contorno do molde (girado para a porta) em volta do centro. */
    public static BoundingBox footprint(Plantas.Planta pl, BlockPos center, Direction door) {
        Rotation rot = Rotation.NONE;
        for (Rotation r : Rotation.values()) if (r.rotate(Direction.SOUTH) == door) rot = r;
        BoundingBox b0 = pl.template.getBoundingBox(settings(rot.ordinal()), BlockPos.ZERO);
        int ox = center.getX() - (b0.minX() + b0.maxX()) / 2, oz = center.getZ() - (b0.minZ() + b0.maxZ()) / 2;
        return new BoundingBox(b0.minX() + ox, center.getY(), b0.minZ() + oz, b0.maxX() + ox, center.getY(), b0.maxZ() + oz);
    }

    /** Terreno quadrado (para quem ainda chama com o tamanho do lado). */
    private static BoundingBox square(BlockPos center, int size) {
        int h = size / 2;
        return new BoundingBox(center.getX() - h, center.getY(), center.getZ() - h, center.getX() + h, center.getY(), center.getZ() + h);
    }

    /** O chão que a obra ocupa (o molde no lugar); obra antiga sem molde: o quadrado do terreno. */
    private static BoundingBox obraBox(ServerLevel sl, Obra o) {
        Plantas.Planta pl = Plantas.get(sl, o.planta);
        if (pl == null) return square(o.center, o.lot);
        BoundingBox b = pl.template.getBoundingBox(settings(o.rot), o.origin);
        return new BoundingBox(b.minX(), o.ground, b.minZ(), b.maxX(), o.ground, b.maxZ());
    }

    private static void outline(ServerLevel sl, BoundingBox fp, net.minecraft.core.particles.ParticleOptions part) {
        int step = Math.max(fp.getXSpan(), fp.getZSpan()) > 60 ? 2 : 1;
        List<int[]> cells = new ArrayList<>();
        for (int x = fp.minX(); x <= fp.maxX(); x += step) { cells.add(new int[]{x, fp.minZ()}); cells.add(new int[]{x, fp.maxZ()}); }
        for (int z = fp.minZ(); z <= fp.maxZ(); z += step) { cells.add(new int[]{fp.minX(), z}); cells.add(new int[]{fp.maxX(), z}); }
        for (int[] c : cells) {
            if (!sl.isLoaded(new BlockPos(c[0], fp.minY(), c[1]))) continue;
            int y = Math.max(fp.minY(), sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, c[0], c[1]));
            sl.sendParticles(part, c[0] + 0.5, y + 0.3, c[1] + 0.5, 1, 0, 0, 0, 0);
        }
    }

    // ------------------------------------------------------------ obra
    private static StructurePlaceSettings settings(int rot) {
        return new StructurePlaceSettings().setRotation(Rotation.values()[rot]).setMirror(Mirror.NONE);
    }

    public static Obra startObra(ServerLevel sl, ServerPlayer p, Plantas.Planta pl, BlockPos center, Direction door, int mode) {
        Casas data = get(sl.getServer());
        Obra o = new Obra();
        o.owner = p == null ? new UUID(0, 0) : p.getUUID();
        o.ownerName = p == null ? "a vila" : p.getName().getString();
        o.planta = pl.id;
        o.mode = mode;
        o.center = center;
        o.lot = pl.lot;
        o.ground = center.getY();
        o.freeMats = mode == MODE_VILA || (p != null && p.isCreative());
        Rotation rot = Rotation.NONE;
        for (Rotation r : Rotation.values()) if (r.rotate(Direction.SOUTH) == door) rot = r;
        o.rot = rot.ordinal();
        StructurePlaceSettings st = settings(o.rot);
        BoundingBox b0 = pl.template.getBoundingBox(st, BlockPos.ZERO);
        o.origin = new BlockPos(center.getX() - (b0.minX() + b0.maxX()) / 2, o.ground - 1 - pl.floorY, center.getZ() - (b0.minZ() + b0.maxZ()) / 2);
        o.clearX = 0;
        data.obras.add(o);
        data.setDirty();
        if (mode == MODE_PEDREIRO && !o.freeMats) {
            // barril do depósito no canto da frente, do lado de fora do terreno
            Direction left = door.getClockWise();
            // no canto da frente do terreno, já no nível do chão (o terreno é aplainado em volta dele)
            BoundingBox fp = footprint(pl, center, door);
            int halfDepth = (door.getAxis() == Direction.Axis.X ? fp.getXSpan() : fp.getZSpan()) / 2;
            int halfWidth = (door.getAxis() == Direction.Axis.X ? fp.getZSpan() : fp.getXSpan()) / 2;
            BlockPos d = center.relative(door, halfDepth + 2).relative(left, halfWidth);
            d = new BlockPos(d.getX(), o.ground, d.getZ());
            if (!sl.getFluidState(d.below()).isEmpty()) sl.setBlock(d.below(), Blocks.SPRUCE_PLANKS.defaultBlockState(), 3); // na água: um tablado
            sl.setBlock(d, Blocks.BARREL.defaultBlockState(), 3);
            // placa em cima do barril: "Depósito da Obra"
            BlockPos sp = d.above();
            sl.setBlock(sp, Blocks.OAK_SIGN.defaultBlockState(), 3);
            if (sl.getBlockEntity(sp) instanceof net.minecraft.world.level.block.entity.SignBlockEntity sign) {
                sign.setText(new net.minecraft.world.level.block.entity.SignText(List.of(Component.literal("Depósito"), Component.literal("da Obra"),
                        Component.literal(pl.name.length() > 15 ? pl.name.substring(0, 15) : pl.name), Component.literal("ponha o material")),
                        List.of(Component.empty(), Component.empty(), Component.empty(), Component.empty()), net.minecraft.world.item.DyeColor.BLACK, false),
                        net.minecraft.world.level.block.entity.SignTextSlot.FRONT);
            }
            o.deposit = d;
        }
        if (mode != MODE_SELF) {
            Villages.Info v = Villages.nearest(sl, center);
            Raver ped = null;
            if (v != null && Math.hypot(v.center().getX() - center.getX(), v.center().getZ() - center.getZ()) < 400) ped = ensurePedreiro(sl, v);
            if (ped == null) {
                var any = sl.getEntitiesOfClass(Raver.class, new AABB(center).inflate(400, 100, 400), r -> r.role() == RaverRoles.PEDREIRO);
                if (!any.isEmpty()) ped = any.get(0);
            }
            if (ped != null) ped.workAt = center;
        }
        if (p != null) {
            String msg = mode == MODE_SELF ? "Mãos à obra! Vou limpar o terreno e aparecem os blocos-guia: cada bloquinho brilhante é o bloco que vai ali. Uma camada por vez."
                    : o.freeMats ? "Bora! A obra da sua casa (§e" + pl.name + "§f) começou."
                    : "Bora! Limpo o terreno e já começo. Vou usando o que estiver no §ebarril Depósito da Obra§f; se faltar, eu aviso.";
            p.sendSystemMessage(Component.literal("§6<" + PEDREIRO_NAME + "> §f" + msg));
        }
        return o;
    }

    private static void tickObra(ServerLevel sl, Casas data, Obra o) {
        Plantas.Planta pl = Plantas.get(sl, o.planta);
        if (pl == null) return;
        if (o.phase == 0) {
            clearStep(sl, o, pl);
            return;
        }
        if (o.mode == MODE_SELF) {
            tickSelf(sl, data, o, pl);
            return;
        }
        StructurePlaceSettings st = settings(o.rot);
        Rotation rot = Rotation.values()[o.rot];
        int rate = Math.max(3, pl.total / 1800);
        Container dep = o.deposit != null && sl.getBlockEntity(o.deposit) instanceof Container c ? c : null;
        int placed = 0;
        o.missing = null;
        while (placed < rate && o.idx < pl.blocks.size()) {
            var info = pl.blocks.get(o.idx);
            Item need = Plantas.material(info.state());
            int count = Plantas.count(info.state());
            if (need != Items.AIR && !o.freeMats) {
                if (dep == null || !take(dep, need, count)) {
                    o.missing = need;
                    break;
                }
            }
            BlockPos at = o.origin.offset(StructureTemplate.calculateRelativePosition(st, info.pos()));
            sl.setBlock(at, info.state().mirror(Mirror.NONE).rotate(rot), 2 | 16);
            o.idx++;
            placed++;
        }
        if (placed > 0 && sl.getGameTime() % 6 == 0) {
            var info = pl.blocks.get(Math.max(0, o.idx - 1));
            BlockPos at = o.origin.offset(StructureTemplate.calculateRelativePosition(st, info.pos()));
            sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, info.state()), at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 6, 0.3, 0.3, 0.3, 0.05);
            sl.playSound(null, at, info.state().getSoundType().getPlaceSound(), SoundSource.BLOCKS, 0.7f, 0.9f);
        }
        ServerPlayer owner = sl.getServer().getPlayerList().getPlayer(o.owner);
        if (o.missing != null) {
            o.stuckTicks++;
            if (owner != null && o.stuckTicks % 60 == 1) {
                owner.sendOverlayMessage(Component.literal("§c⚒ Obra parada: §ffalta §e" + o.missing.getName(o.missing.getDefaultInstance()).getString()
                        + "§f no Depósito da Obra (" + pct(o, pl) + "% pronta)"));
            }
            if (owner != null && o.stuckTicks % 1200 == 1) {
                owner.sendSystemMessage(Component.literal("§6<" + PEDREIRO_NAME + "> §fA obra parou em " + pct(o, pl) + "%. Ainda falta: " + missingText(o, pl, dep, 10)));
            }
        } else {
            o.stuckTicks = 0;
            if (owner != null && sl.getGameTime() % 100 == 0 && owner.distanceToSqr(Vec3.atCenterOf(o.center)) < 96 * 96) {
                owner.sendOverlayMessage(Component.literal("§6⚒ Obra (" + pl.name + "): §f" + pct(o, pl) + "%"));
            }
        }
        if (o.idx >= pl.blocks.size()) finish(sl, data, o, pl, owner);
    }

    private static int pct(Obra o, Plantas.Planta pl) {
        return pl.total == 0 ? 100 : o.idx * 100 / pl.total;
    }

    /** Tira "n" do item do depósito; false se não tem. */
    private static boolean take(Container c, Item it, int n) {
        int have = 0;
        for (int i = 0; i < c.getContainerSize(); i++) if (c.getItem(i).is(it)) have += c.getItem(i).getCount();
        if (have < n) return false;
        for (int i = 0; i < c.getContainerSize() && n > 0; i++) {
            ItemStack s = c.getItem(i);
            if (!s.is(it)) continue;
            int k = Math.min(n, s.getCount());
            s.shrink(k);
            n -= k;
        }
        c.setChanged();
        return true;
    }

    /** O que ainda falta para terminar (já descontando o que está no depósito). */
    public static String missingText(Obra o, Plantas.Planta pl, Container dep, int n) {
        Map<Item, Integer> need = new LinkedHashMap<>();
        for (int i = o.idx; i < pl.blocks.size(); i++) {
            var st = pl.blocks.get(i).state();
            Item it = Plantas.material(st);
            if (it != Items.AIR) need.merge(it, Plantas.count(st), Integer::sum);
        }
        if (dep != null) {
            for (int i = 0; i < dep.getContainerSize(); i++) {
                ItemStack s = dep.getItem(i);
                if (!s.isEmpty()) need.computeIfPresent(s.getItem(), (k, v) -> v - s.getCount() <= 0 ? null : v - s.getCount());
            }
        }
        StringBuilder sb = new StringBuilder();
        int k = 0;
        for (var e : need.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).toList()) {
            if (k++ >= n) break;
            if (sb.length() > 0) sb.append(", ");
            sb.append(e.getValue()).append(" ").append(e.getKey().getName(e.getKey().getDefaultInstance()).getString());
        }
        if (need.size() > n) sb.append(" e mais ").append(need.size() - n).append(" tipos");
        return sb.length() == 0 ? "nada!" : sb.toString();
    }

    /** O que tem no terreno: 1 = água (o pedreiro faz o chão e a ponte), 2 = morro (ele corta o que atrapalha). */
    public static int siteKind(ServerLevel sl, BlockPos center, int size) {
        return siteKind(sl, square(center, size));
    }

    public static int siteKind(ServerLevel sl, BoundingBox fp) {
        int kind = 0;
        int stepX = Math.max(1, fp.getXSpan() / 8), stepZ = Math.max(1, fp.getZSpan() / 8);
        for (int x = fp.minX(); x <= fp.maxX(); x += stepX) {
            for (int z = fp.minZ(); z <= fp.maxZ(); z += stepZ) {
                int top = sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                if (!sl.getFluidState(new BlockPos(x, top - 1, z)).isEmpty()) kind |= 1;
                if (Math.abs(top - fp.minY()) > 2) kind |= 2;
            }
        }
        return kind;
    }

    private static boolean firm(net.minecraft.world.level.block.state.BlockState s) {
        return !s.isAir() && !s.canBeReplaced() && s.getFluidState().isEmpty() && !s.is(net.minecraft.tags.BlockTags.LEAVES) && !s.is(net.minecraft.tags.BlockTags.LOGS);
    }

    /**
     * Limpa o terreno aos poucos (umas colunas por tique): tira tudo o que está acima do chão (até o alto do morro), aplaina e põe grama.
     * Embaixo enche de terra até achar chão firme; se for água, faz uma ilha com muro de pedra na borda até o fundo.
     */
    private static void clearStep(ServerLevel sl, Obra o, Plantas.Planta pl) {
        int h = o.lot / 2;
        StructurePlaceSettings st = settings(o.rot);
        BoundingBox box = pl.template.getBoundingBox(st, o.origin);
        // 4.1: limpa só o chão da casa (o tamanho exato do molde); em volta o pedreiro faz a calçada e as rampas
        int x0 = box.minX(), x1 = box.maxX(), z0 = box.minZ(), z1 = box.maxZ();
        int baseTop = Math.max(o.ground + 12, box.maxY() + 3);
        int minY = sl.getMinY();
        int budget = 12000;
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
        var air = Blocks.AIR.defaultBlockState();
        Terrain ter = terrain(sl, o);
        int x = x0 + o.clearX;
        while (x <= x1 && budget > 0) {
            for (int z = z0; z <= z1; z++) {
                // morro: limpa até o alto da coluna (com árvore e tudo)
                int top = Math.min(sl.getMaxY(), Math.max(baseTop, sl.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) + 1));
                for (int y = o.ground; y <= top; y++) {
                    q.set(x, y, z);
                    if (o.deposit != null && (q.equals(o.deposit) || q.equals(o.deposit.above()))) continue;
                    var s0 = sl.getBlockState(q);
                    if (s0.isAir()) continue;
                    // água acima do chão na borda (lago mais alto que o terreno): vira mureta para não alagar
                    boolean rim = (x == x0 || x == x1 || z == z0 || z == z1) && !s0.getFluidState().isEmpty();
                    sl.setBlock(q, rim ? ter.at(1, x, y, z) : air, 2 | 16);
                }
                boolean edge = x == x0 || x == x1 || z == z0 || z == z1;
                q.set(x, o.ground - 1, z);
                boolean wet = !sl.getFluidState(q).isEmpty();
                if (!sl.getBlockState(q).is(Blocks.BARREL)) sl.setBlock(q, ter.surface(), 2);
                int filled = 0;
                for (int y = o.ground - 2; y > minY; y--) {
                    q.set(x, y, z);
                    var s2 = sl.getBlockState(q);
                    if (firm(s2)) break;
                    boolean w = !s2.getFluidState().isEmpty();
                    wet |= w;
                    if (!w && ++filled > 40) break; // buraco seco muito fundo
                    sl.setBlock(q, ter.at(o.ground - 1 - y, x, y, z), 2);
                    budget--;
                }
                budget -= (top - o.ground + 3);
            }
            x++;
            o.clearX++;
        }
        if (x > x1) {
            o.phase = 1;
            // a ponte primeiro (ela procura a água); depois o terreno em volta, que não mexe na ponte
            buildBridge(sl, o, x0, x1, z0, z1);
            buildSkirt(sl, o, x0, x1, z0, z1);
            fixDeposit(sl, o);
        }
        if (sl.getGameTime() % 10 == 0) {
            sl.sendParticles(ParticleTypes.CLOUD, o.center.getX() + 0.5, o.ground + 1, o.center.getZ() + 0.5, 10, h * 0.4, 0.5, h * 0.4, 0.02);
        }
    }

    public static final int SKIRT = 18;

    /** O terreno lido em volta de cada obra (só na memória; se o jogo reabrir, lê de novo). */
    private static final Map<Obra, Terrain> TERRAIN = new java.util.WeakHashMap<>();

    static Terrain terrain(ServerLevel sl, Obra o) {
        return TERRAIN.computeIfAbsent(o, k -> Terrain.sample(sl, obraBox(sl, o)));
    }

    /**
     * Em volta do terreno (fora da água): morro acima vira rampa cortada e morro abaixo vira aterro em rampa, um bloco de altura por bloco
     * de distância, para não ficar paredão e dar para subir e descer a pé.
     */
    static void buildSkirt(ServerLevel sl, Obra o, int x0, int x1, int z0, int z1) {
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
        var air = Blocks.AIR.defaultBlockState();
        Terrain ter = terrain(sl, o);
        int base = o.ground - 1;
        int seaLevel = sl.getSeaLevel();
        for (int x = x0 - SKIRT; x <= x1 + SKIRT; x++) {
            for (int z = z0 - SKIRT; z <= z1 + SKIRT; z++) {
                int dx = Math.max(0, Math.max(x0 - x, x - x1)), dz = Math.max(0, Math.max(z0 - z, z - z1));
                if (dx == 0 && dz == 0) continue;
                double dist = Math.sqrt(dx * dx + dz * dz);
                q.set(x, base, z);
                if (!sl.isLoaded(q)) continue;
                if (o.deposit != null && x == o.deposit.getX() && z == o.deposit.getZ()) continue;
                // a ponte (tábua no nível da casa ou corrimão em cima) fica como está
                q.set(x, base, z);
                if (sl.getBlockState(q).is(Blocks.SPRUCE_PLANKS) || sl.getBlockState(q.above()).is(Blocks.SPRUCE_FENCE)) continue;
                int surf = sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
                q.set(x, surf, z);
                double n = Terrain.noise(x, z);
                if (!sl.getFluidState(q).isEmpty()) {
                    // água: praia que desce até o fundo (a beira fica no nível da água, depois afunda aos poucos)
                    int bed = sl.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z) - 1;
                    int target = (int) Math.round(base - Math.max(0, dist - 1.5) * 0.7 + n * 0.8);
                    if (dist <= 1.5) target = base;
                    if (target <= bed) continue;
                    for (int y = bed + 1; y <= target; y++) {
                        q.set(x, y, z);
                        int depth = target - y;
                        boolean under = target < base || dist > 2.5;
                        BlockState b = depth == 0 ? (under ? (n > 0.5 ? Blocks.GRAVEL : Blocks.SAND).defaultBlockState() : ter.surface())
                                : depth < 3 ? Blocks.SAND.defaultBlockState() : ter.at(depth, x, y, z);
                        sl.setBlock(q, b, 2);
                    }
                    continue;
                }
                int diff = surf - base;
                if (diff == 0) continue;
                // até onde vai a emenda: mais longe quanto maior o desnível, com a borda tremida
                double reach = Math.min(SKIRT, Math.abs(diff) * 1.5 + 3 + n * 2.5);
                double t = (dist - 1.2) / reach;
                if (t >= 1) continue;
                t = Math.max(0, t);
                double sm = t * t * (3 - 2 * t);
                int target = (int) Math.round(base + diff * sm + n * 1.3 * Math.sin(Math.PI * t));
                if (dist <= 1.5) target = base; // calçada em volta, no nível da porta
                if (target == surf) continue;
                if (surf > target) {
                    int top = sl.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
                    for (int y = target + 1; y <= top; y++) {
                        q.set(x, y, z);
                        if (!sl.getBlockState(q).isAir()) sl.setBlock(q, air, 2 | 16);
                    }
                    // o corte ganha as camadas do lugar em cima (grama/terra/areia), a pedra fica embaixo
                    for (int dep = 0; dep < Math.min(3, ter.layers.size()); dep++) {
                        q.set(x, target - dep, z);
                        sl.setBlock(q, ter.at(dep, x, target - dep, z), 2);
                    }
                } else {
                    for (int y = surf + 1; y <= target; y++) {
                        q.set(x, y, z);
                        var st = sl.getBlockState(q);
                        if (!st.isAir() && !st.canBeReplaced()) continue;
                        sl.setBlock(q, ter.at(target - y, x, y, z), 2);
                    }
                    // o que era a superfície antiga fica enterrado: grama vira terra
                    q.set(x, surf, z);
                    if (sl.getBlockState(q).is(Blocks.GRASS_BLOCK)) sl.setBlock(q, Blocks.DIRT.defaultBlockState(), 2);
                }
                if (ter.snowy && target >= seaLevel) {
                    q.set(x, target + 1, z);
                    if (sl.getBlockState(q).isAir()) sl.setBlock(q, Blocks.SNOW.defaultBlockState(), 2);
                }
            }
        }
    }

    /** O barril do depósito fica fora da casa: firma o chão embaixo dele e tira o que estiver em cima. */
    static void fixDeposit(ServerLevel sl, Obra o) {
        if (o.deposit == null) return;
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
        int x = o.deposit.getX(), z = o.deposit.getZ();
        int top = sl.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
        for (int y = o.deposit.getY() + 2; y <= top; y++) {
            q.set(x, y, z);
            if (!sl.getBlockState(q).isAir()) sl.setBlock(q, Blocks.AIR.defaultBlockState(), 2 | 16);
        }
        for (int y = o.deposit.getY() - 1, n = 0; y > sl.getMinY() && n < 40; y--, n++) {
            q.set(x, y, z);
            var st = sl.getBlockState(q);
            if (!st.isAir() && !st.canBeReplaced() && st.getFluidState().isEmpty()) break;
            sl.setBlock(q, n == 0 ? Blocks.SPRUCE_PLANKS.defaultBlockState() : terrain(sl, o).at(n, x, y, z), 2);
        }
    }

    /** Até onde vai a ponte numa direção: quantos blocos de água (ou buraco) até a margem; -1 se não acha margem. */
    private static int bridgeLength(ServerLevel sl, Obra o, Direction d, int x0, int x1, int z0, int z1) {
        int start = switch (d) {
            case EAST -> x1 - o.center.getX();
            case WEST -> o.center.getX() - x0;
            case SOUTH -> z1 - o.center.getZ();
            default -> o.center.getZ() - z0;
        } + 1;
        for (int k = 0; k < MAX_BRIDGE; k++) {
            BlockPos c = o.center.relative(d, start + k);
            BlockPos g = new BlockPos(c.getX(), o.ground - 1, c.getZ());
            if (!sl.isLoaded(g)) return -1;
            // só é "água" se tem água ali ou logo embaixo; morro abaixo seco não ganha ponte
            if (sl.getFluidState(g).isEmpty() && sl.getFluidState(g.below()).isEmpty()) return k;
        }
        return -1;
    }

    public static final int MAX_BRIDGE = 96;

    /** Terreno na água: ponte de madeira (5 de largura, com corrimão, pilares e lanternas) da frente da casa até a margem mais perto. */
    static int buildBridge(ServerLevel sl, Obra o, int x0, int x1, int z0, int z1) {
        // a frente da casa: o molde olha para o sul, girado pela rotação da obra
        Direction door = Rotation.values()[o.rot].rotate(Direction.SOUTH);
        if (bridgeLength(sl, o, door, x0, x1, z0, z1) == 0) return 0; // já sai em terra firme
        Direction best = null;
        int bestLen = Integer.MAX_VALUE;
        for (Direction d : new Direction[]{door, door.getClockWise(), door.getCounterClockWise(), door.getOpposite()}) {
            int len = bridgeLength(sl, o, d, x0, x1, z0, z1);
            if (len == 0) return 0;
            if (len < 0) continue;
            int score = d == door ? len * 2 / 3 : len; // prefere a frente
            if (score < bestLen) {
                bestLen = score;
                best = d;
            }
        }
        ServerPlayer owner = sl.getServer().getPlayerList().getPlayer(o.owner);
        if (best == null) {
            if (owner != null) owner.sendSystemMessage(Component.literal("§6<" + PEDREIRO_NAME + "> §fNão achei margem perto, então a casa vai ficar numa ilha. Leve um barco!"));
            return -1;
        }
        int len = bridgeLength(sl, o, best, x0, x1, z0, z1);
        int start = switch (best) {
            case EAST -> x1 - o.center.getX();
            case WEST -> o.center.getX() - x0;
            case SOUTH -> z1 - o.center.getZ();
            default -> o.center.getZ() - z0;
        } + 1;
        Direction side = best.getClockWise();
        var deck = Blocks.SPRUCE_PLANKS.defaultBlockState();
        var fence = Blocks.SPRUCE_FENCE.defaultBlockState();
        var log = Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState();
        for (int k = -1; k < len + 1; k++) {
            BlockPos c = o.center.relative(best, start + k);
            for (int w = -2; w <= 2; w++) {
                BlockPos g = new BlockPos(c.getX(), o.ground - 1, c.getZ()).relative(side, w);
                if (k < 0 || k >= len) {
                    // emenda com o terreno e com a margem: só preenche se estiver vazio
                    if (!firm(sl.getBlockState(g))) sl.setBlock(g, deck, 3);
                    continue;
                }
                sl.setBlock(g, deck, 3);
                for (int y = 0; y <= 2; y++) sl.setBlock(g.above(1 + y), Blocks.AIR.defaultBlockState(), 3);
                if (Math.abs(w) == 2) {
                    sl.setBlock(g.above(), fence, 3);
                    if (k % 8 == 0) sl.setBlock(g.above(2), Blocks.LANTERN.defaultBlockState(), 3);
                    if (k % 4 == 0) {
                        for (int y = o.ground - 2, n = 0; y > sl.getMinY() && n < 64; y--, n++) {
                            BlockPos pp = new BlockPos(g.getX(), y, g.getZ());
                            if (firm(sl.getBlockState(pp))) break;
                            sl.setBlock(pp, log, 3);
                        }
                    }
                }
            }
        }
        if (owner != null) owner.sendSystemMessage(Component.literal("§6<" + PEDREIRO_NAME + "> §fFiz o chão em cima da água e uma ponte de " + len + " blocos até a margem."));
        return len;
    }

    private static void finish(ServerLevel sl, Casas data, Obra o, Plantas.Planta pl, ServerPlayer owner) {
        // última passada: o molde inteiro de uma vez (põe o que tem dentro dos baús, placas, quadros...) e acerta as cercas
        if (o.mode != MODE_SELF) pl.template.placeInWorld(sl, o.origin, o.origin, settings(o.rot), sl.getRandom(), 2);
        o.done = true;
        o.phase = 2;
        data.setDirty();
        for (Raver ped : sl.getEntitiesOfClass(Raver.class, new AABB(o.center).inflate(400, 100, 400), r -> r.role() == RaverRoles.PEDREIRO && o.center.equals(r.workAt))) {
            ped.workAt = null;
        }
        clearGuides(sl, o);
        sl.sendParticles(ParticleTypes.FIREWORK, o.center.getX() + 0.5, o.ground + 6, o.center.getZ() + 0.5, 80, o.lot * 0.2, 2, o.lot * 0.2, 0.1);
        sl.playSound(null, o.center, SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1f, 1f);
        if (o.mode == MODE_VILA) {
            spawnVillagers(sl, o.center.relative(Direction.from2DDataValue(o.rot), o.lot / 2 + 1), 2);
            return;
        }
        if (owner != null) {
            owner.sendSystemMessage(Component.literal("§a§l★ Casa pronta! §r§fA sua casa (§e" + pl.name + "§f) ficou pronta. Bem-vindo ao lar!"
                    + (pl.local ? "" : " §7(casa de " + pl.credit + ")")));
            if (!pl.interior) owner.sendSystemMessage(Component.literal("§6<" + PEDREIRO_NAME + "> §fA casa vem sem móveis: §eo interior é com você§f! "
                    + "Monte a sala, a cozinha, os quartos e o banheiro do seu jeito."));
            com.boombox.Achievements.award(owner, "casa_propria");
        }
    }

    // ------------------------------------------------------------ construir sozinho: blocos-guia
    private static void tickSelf(ServerLevel sl, Casas data, Obra o, Plantas.Planta pl) {
        if (sl.getGameTime() % 10 != 0) return;
        StructurePlaceSettings st = settings(o.rot);
        Rotation rot = Rotation.values()[o.rot];
        // pula o que já está certo (e o que não precisa de item: água vai sozinha; metade de cima de porta e cama vêm junto)
        while (o.idx < pl.blocks.size()) {
            var info = pl.blocks.get(o.idx);
            BlockPos at = o.origin.offset(StructureTemplate.calculateRelativePosition(st, info.pos()));
            BlockState want = info.state().mirror(Mirror.NONE).rotate(rot);
            if (sl.getBlockState(at).is(want.getBlock())) { o.idx++; continue; }
            if (Plantas.material(info.state()) == Items.AIR) {
                if (want.getBlock() instanceof LiquidBlock) sl.setBlock(at, want, 3);
                o.idx++;
                continue;
            }
            break;
        }
        ServerPlayer owner = sl.getServer().getPlayerList().getPlayer(o.owner);
        if (o.idx >= pl.blocks.size()) {
            finish(sl, data, o, pl, owner);
            return;
        }
        int layer = pl.blocks.get(o.idx).pos().getY();
        if (layer != o.guideLayer) {
            clearGuides(sl, o);
            o.guideLayer = layer;
            if (owner != null) {
                int first = pl.blocks.get(0).pos().getY(), last = pl.blocks.get(pl.blocks.size() - 1).pos().getY();
                owner.sendOverlayMessage(Component.literal("§b▣ Camada " + (layer - first + 1) + " de " + (last - first + 1) + " §f(" + pct(o, pl) + "% da casa)"));
            }
        }
        List<Object[]> todo = new ArrayList<>();
        for (int i = o.idx; i < pl.blocks.size(); i++) {
            var info = pl.blocks.get(i);
            if (info.pos().getY() != layer) break;
            if (Plantas.material(info.state()) == Items.AIR) continue;
            BlockPos at = o.origin.offset(StructureTemplate.calculateRelativePosition(st, info.pos()));
            BlockState want = info.state().mirror(Mirror.NONE).rotate(rot);
            if (sl.getBlockState(at).is(want.getBlock())) continue;
            todo.add(new Object[]{at, want});
        }
        if (owner != null) todo.sort((a, b) -> Double.compare(((BlockPos) a[0]).distSqr(owner.blockPosition()), ((BlockPos) b[0]).distSqr(owner.blockPosition())));
        java.util.Set<Long> keep = new java.util.HashSet<>();
        int shown = 0;
        for (Object[] t : todo) {
            if (shown++ >= 500) break;
            BlockPos at = (BlockPos) t[0];
            keep.add(at.asLong());
            UUID have = o.guides.get(at.asLong());
            if (have != null && sl.getEntity(have) != null) continue;
            Display.BlockDisplay d = EntityTypes.BLOCK_DISPLAY.create(sl, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
            if (d == null) continue;
            d.snapTo(at.getX(), at.getY(), at.getZ(), 0, 0);
            ((BlockDisplayInvoker) d).boombox$setBlockState((BlockState) t[1]);
            ((DisplayInvoker) d).boombox$setTransformation(new Transformation(new Vector3f(0.3f, 0.3f, 0.3f), new Quaternionf(), new Vector3f(0.4f, 0.4f, 0.4f), new Quaternionf()));
            ((DisplayInvoker) d).boombox$setGlowColorOverride(0x55FFFF);
            d.setGlowingTag(true);
            d.addTag(GUIDE_TAG);
            sl.addFreshEntity(d);
            o.guides.put(at.asLong(), d.getUUID());
        }
        for (var it = o.guides.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            if (keep.contains(e.getKey())) continue;
            Entity g = sl.getEntity(e.getValue());
            if (g != null) g.discard();
            it.remove();
        }
    }

    private static void clearGuides(ServerLevel sl, Obra o) {
        for (UUID g : o.guides.values()) {
            Entity e = sl.getEntity(g);
            if (e != null) e.discard();
        }
        o.guides.clear();
        for (Entity e : sl.getEntitiesOfClass(Display.BlockDisplay.class, new AABB(o.center).inflate(o.lot, 160, o.lot), x -> x.entityTags().contains(GUIDE_TAG))) e.discard();
    }

    public static int guideCount(Obra o) {
        return o.guides.size();
    }

    // ------------------------------------------------------------ para o teste
    public static void hurry(MinecraftServer server) {
        for (Obra o : get(server).obras) if (!o.done && o.mode != MODE_SELF) o.freeMats = true;
    }

    public static String obrasInfo(MinecraftServer server) {
        StringBuilder sb = new StringBuilder();
        for (Obra o : get(server).obras) {
            sb.append(o.planta).append(o.mode == MODE_SELF ? " (sozinho)" : o.mode == MODE_VILA ? " (vila)" : "").append(o.done ? " pronta" : " fase " + o.phase + " bloco " + o.idx)
                    .append(o.missing != null ? " faltando " + o.missing : "").append(" em ").append(o.center.toShortString()).append("; ");
        }
        return sb.toString();
    }

    /** Para o teste: põe a casa já pronta (sem obra). */
    public static BoundingBox testBuild(ServerLevel sl, String id, BlockPos center, Direction door) {
        Plantas.Planta pl = Plantas.get(sl, id);
        if (pl == null) return null;
        Rotation rot = Rotation.NONE;
        for (Rotation r : Rotation.values()) if (r.rotate(Direction.SOUTH) == door) rot = r;
        StructurePlaceSettings st = settings(rot.ordinal());
        BoundingBox b0 = pl.template.getBoundingBox(st, BlockPos.ZERO);
        BlockPos origin = new BlockPos(center.getX() - (b0.minX() + b0.maxX()) / 2, center.getY() - 1 - pl.floorY, center.getZ() - (b0.minZ() + b0.maxZ()) / 2);
        pl.template.placeInWorld(sl, origin, origin, st, sl.getRandom(), 2);
        return pl.template.getBoundingBox(st, origin);
    }
}
