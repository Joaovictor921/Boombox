package com.boombox.village;

import com.boombox.BoomboxMod;
import com.boombox.WorldStats;
import com.boombox.entity.ModEntities;
import com.boombox.entity.Raver;
import com.boombox.entity.RaverRoles;
import com.boombox.server.Features38;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import net.minecraft.world.level.levelgen.structure.pools.alias.PoolAliasLookup;
import net.minecraft.world.level.levelgen.structure.structures.JigsawStructure;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * 3.10: casa própria. O pedreiro da vila vende plantas de casa (cada uma para um tamanho de terreno); com a planta na
 * mão você marca o terreno (clica no chão, depois clica de novo para confirmar) e o pedreiro faz a obra. As casas
 * "do Boombox" são moldes do mod; as outras vêm do pacote "kogtyv - Towny and Village" (licença MIT, do kogtyv), e o
 * jogo monta cada uma por peças, então cada casa sai um pouco diferente.
 */
public class Casas extends SavedData {
    /** Terrenos: nome, lado (blocos) e preço (esmeraldas). */
    public static final String[] LOTS = {"Pequeno", "Médio", "Grande", "Mansão"};
    public static final int[] LOT_SIZE = {13, 21, 29, 37};
    public static final int[] LOT_PRICE = {16, 32, 64, 128};
    /** Quanto tempo a obra leva em cada terreno (tiques). */
    public static final int[] BUILD_TIME = {600, 900, 1200, 1800};

    /** Um modelo de casa: molde do mod (template) ou pool de peças (kogtyv). */
    public record Model(String id, String name, int lot, boolean pool, String credit, String about) {}

    public static final List<Model> MODELS = List.of(
            new Model("casinha_praia", "Casinha de Praia", 0, false, "Boombox", "Casinha de madeira com varanda, rede e horta."),
            new Model("persa_pequena", "Casinha Persa", 0, true, "kogtyv", "Casinha de arenito com móveis; cada uma sai diferente."),
            new Model("persa_media", "Casa Persa", 1, true, "kogtyv", "Casa de arenito com cozinha e quarto; vinte jeitos diferentes."),
            new Model("chale_madeira", "Chalé de Madeira", 1, false, "Boombox", "Dois andares, lareira, cozinha e varanda."),
            new Model("sobrado_europeu", "Sobrado Europeu", 1, true, "kogtyv", "Sobrado de pedra com telhado colorido; cada um sai diferente."),
            new Model("casa_de_esquina", "Casa de Esquina", 1, true, "kogtyv", "Casarão europeu de esquina, com vários cômodos."),
            new Model("casa_moderna", "Casa Moderna", 2, false, "Boombox", "Vidro e concreto, piscina, sala com TV e jardim."),
            new Model("persa_grande", "Casarão Persa", 2, true, "kogtyv", "Casarão de arenito com pátio, vários quartos e móveis."),
            new Model("casarao_do_deserto", "Casarão do Deserto", 2, true, "kogtyv", "Casarão comprido de arenito, com lojinha embaixo."),
            new Model("mansao", "Mansão", 3, false, "Boombox", "Dois andares, piscina, quadra, garagem e fonte no jardim."),
            new Model("casarao_europeu", "Casarão Europeu", 3, true, "kogtyv", "Casarão europeu comprido com vários andares."));

    public static Model model(String id) {
        for (Model m : MODELS) if (m.id.equals(id)) return m;
        return null;
    }

    /** Uma obra (ou casa pronta): de quem, que modelo, onde, para que lado e quanto falta. */
    public static final class Obra {
        UUID owner;
        String ownerName = "", model = "";
        BlockPos center = BlockPos.ZERO;
        int facing; // Direction.get2DDataValue para onde a porta olha
        int left, total;
        boolean done;
        UUID builder;
    }

    private final List<Obra> obras = new ArrayList<>();

    public static final SavedDataType<Casas> TYPE = new SavedDataType<>(BoomboxMod.id("casas"), Casas::new,
            Codec.STRING.fieldOf("data").codec().xmap(Casas::decode, Casas::encode), null);

    public static Casas get(MinecraftServer server) {
        return server.getDataStorage().computeIfAbsent(TYPE);
    }

    private String encode() {
        StringBuilder sb = new StringBuilder();
        for (Obra o : obras) {
            sb.append(o.owner).append('\t').append(b64(o.ownerName)).append('\t').append(o.model).append('\t').append(o.center.asLong()).append('\t')
                    .append(o.facing).append('\t').append(o.left).append('\t').append(o.total).append('\t').append(o.done ? 1 : 0).append('\n');
        }
        return sb.toString();
    }

    private static Casas decode(String s) {
        Casas c = new Casas();
        for (String line : s.split("\n")) {
            String[] f = line.split("\t", -1);
            if (f.length < 8) continue;
            try {
                Obra o = new Obra();
                o.owner = UUID.fromString(f[0]);
                o.ownerName = unb64(f[1]);
                o.model = f[2];
                o.center = BlockPos.of(Long.parseLong(f[3]));
                o.facing = Integer.parseInt(f[4]);
                o.left = Integer.parseInt(f[5]);
                o.total = Integer.parseInt(f[6]);
                o.done = f[7].equals("1");
                c.obras.add(o);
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

    // ------------------------------------------------------------ pedreiro da vila
    public static final String PEDREIRO_NAME = "Pedreiro Tião";

    /** De tempos em tempos: cada vila com gente perto ganha um pedreiro (perto do centro). */
    public static void tick(MinecraftServer server) {
        long t = server.getTickCount();
        Casas data = get(server);
        ServerLevel ov = server.overworld();
        // obras andando
        for (Obra o : new ArrayList<>(data.obras)) {
            if (o.done) continue;
            if (!ov.isLoaded(o.center)) continue;
            tickObra(ov, data, o);
        }
        // terreno marcado: mostra o contorno
        if (t % 10 == 0) {
            for (var e : new ArrayList<>(PENDING.entrySet())) {
                Pending p = e.getValue();
                if (ov.getGameTime() - p.time > 20 * 15) {
                    PENDING.remove(e.getKey());
                    continue;
                }
                outline(ov, p.center, LOT_SIZE[model(p.model).lot], ParticleTypes.HAPPY_VILLAGER);
            }
        }
        if (t % 200 != 33) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.level() != ov) continue;
            Villages.Info v = Villages.at(ov, p.blockPosition());
            if (v == null) continue;
            ensurePedreiro(ov, v);
        }
    }

    public static Raver ensurePedreiro(ServerLevel sl, Villages.Info v) {
        var near = sl.getEntitiesOfClass(Raver.class, new net.minecraft.world.phys.AABB(v.center()).inflate(120, 40, 120), r -> r.role() == RaverRoles.PEDREIRO);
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

    // ------------------------------------------------------------ catálogo (tela)
    public static final int UI_CASAS = 6, A_CASA_BUY = 7;

    /** Clique no pedreiro: abre o catálogo. Primeira linha: esmeraldas da pessoa. */
    public static void open(ServerPlayer p) {
        StringBuilder sb = new StringBuilder();
        sb.append(WorldStats.countEmeralds(p)).append('\n');
        for (Model m : MODELS) {
            sb.append(m.id).append('\t').append(m.name).append('\t').append(m.lot).append('\t').append(LOT_PRICE[m.lot]).append('\t')
                    .append(m.credit).append('\t').append(m.about).append('\n');
        }
        Features38.send(p, UI_CASAS, sb.toString());
    }

    /** Comprou a planta: paga e leva o papel da planta (com ele você marca o terreno). */
    public static void buy(ServerPlayer p, String id) {
        Model m = model(id);
        if (m == null) return;
        int price = LOT_PRICE[m.lot];
        boolean free = p.isCreative();
        if (!free && WorldStats.countEmeralds(p) < price) {
            p.sendSystemMessage(Component.literal("§c<" + PEDREIRO_NAME + "> §fA planta (" + m.name + ") custa " + price + " esmeraldas. Junta mais um pouco!"));
            return;
        }
        if (!free) WorldStats.takeEmeralds(p, price);
        ItemStack planta = planta(m);
        if (!p.getInventory().add(planta)) net.minecraft.world.Containers.dropItemStack(p.level(), p.getX(), p.getY(), p.getZ(), planta);
        p.sendSystemMessage(Component.literal("§6<" + PEDREIRO_NAME + "> §fFechado! Aqui a planta: §e" + m.name + "§f (terreno " + LOTS[m.lot].toLowerCase()
                + ", " + LOT_SIZE[m.lot] + " x " + LOT_SIZE[m.lot] + "). Clique no chão com ela onde quer a casa, olhando para onde vai ficar a frente."));
        p.closeContainer();
    }

    public static ItemStack planta(Model m) {
        ItemStack s = new ItemStack(Items.PAPER);
        s.set(DataComponents.CUSTOM_NAME, Component.literal("§ePlanta: " + m.name + " §7(terreno " + LOTS[m.lot].toLowerCase() + ")"));
        CompoundTag tag = new CompoundTag();
        tag.putString("boombox_casa", m.id);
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

    // ------------------------------------------------------------ marcar o terreno
    private record Pending(String model, BlockPos center, int facing, long time) {}

    private static final Map<UUID, Pending> PENDING = new HashMap<>();

    /** Clique no chão com a planta: primeiro marca o terreno (contorno verde), no segundo clique o pedreiro começa a obra. */
    public static InteractionResult useOn(Player player, BlockPos clicked) {
        if (!(player instanceof ServerPlayer p) || !(p.level() instanceof ServerLevel sl)) return InteractionResult.PASS;
        ItemStack hand = p.getMainHandItem();
        String id = plantaModel(hand);
        Model m = id == null ? null : model(id);
        if (m == null) return InteractionResult.PASS;
        int size = LOT_SIZE[m.lot];
        Direction face = p.getDirection(); // a pessoa olha para o terreno: a frente da casa fica virada para ela
        // o terreno começa na frente da pessoa: o meio fica metade do terreno para a frente do clique
        BlockPos center = clicked.relative(face, size / 2);
        center = new BlockPos(center.getX(), sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, center.getX(), center.getZ()), center.getZ());
        Pending old = PENDING.get(p.getUUID());
        if (old != null && old.model.equals(id) && old.center.distManhattan(center) <= 4 && sl.getGameTime() - old.time < 20 * 15) {
            String why = check(sl, old.center, size);
            if (why != null) {
                p.sendSystemMessage(Component.literal("§c<" + PEDREIRO_NAME + "> §f" + why));
                PENDING.remove(p.getUUID());
                return InteractionResult.SUCCESS;
            }
            PENDING.remove(p.getUUID());
            hand.shrink(1);
            startObra(sl, p, m, old.center, old.facing);
            return InteractionResult.SUCCESS;
        }
        String why = check(sl, center, size);
        if (why != null) {
            p.sendSystemMessage(Component.literal("§c<" + PEDREIRO_NAME + "> §f" + why));
            return InteractionResult.SUCCESS;
        }
        PENDING.put(p.getUUID(), new Pending(id, center, face.getOpposite().get2DDataValue(), sl.getGameTime()));
        outline(sl, center, size, ParticleTypes.HAPPY_VILLAGER);
        p.sendSystemMessage(Component.literal("§a▣ Terreno " + size + " x " + size + " marcado (contorno verde). §fClique de novo no mesmo lugar para o pedreiro começar a obra. "
                + "§7Tudo que estiver dentro do terreno vai para o chão."));
        return InteractionResult.SUCCESS;
    }

    /** O terreno serve? null = serve; senão o motivo. */
    public static String check(ServerLevel sl, BlockPos center, int size) {
        Villages.Info v = Villages.nearest(sl, center);
        if (v == null || Math.hypot(v.center().getX() - center.getX(), v.center().getZ() - center.getZ()) > 260) {
            return "Aqui é longe demais da vila. O terreno tem que ser perto de uma vila.";
        }
        int h = size / 2;
        int ground = center.getY();
        for (int dx = -h; dx <= h; dx += Math.max(1, h / 3)) {
            for (int dz = -h; dz <= h; dz += Math.max(1, h / 3)) {
                BlockPos q = center.offset(dx, 0, dz);
                if (!sl.isLoaded(q)) return "Chegue mais perto do terreno (ele ainda não carregou inteiro).";
                int top = sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, q.getX(), q.getZ());
                int floor = sl.getHeight(Heightmap.Types.OCEAN_FLOOR, q.getX(), q.getZ());
                if (top - floor > 1) return "Tem água no terreno. Escolha um lugar seco.";
                if (Math.abs(top - ground) > 8) return "O terreno é muito inclinado (morro). Escolha um lugar mais plano.";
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
        Casas data = get(sl.getServer());
        for (Obra o : data.obras) {
            Model om = model(o.model);
            int oh = (om == null ? 20 : LOT_SIZE[om.lot]) / 2;
            if (Math.abs(o.center.getX() - center.getX()) <= oh + h && Math.abs(o.center.getZ() - center.getZ()) <= oh + h) {
                return "Esse terreno pega na casa " + (o.done ? "" : "(em obra) ") + "de " + o.ownerName + ".";
            }
        }
        return null;
    }

    private static void outline(ServerLevel sl, BlockPos center, int size, net.minecraft.core.particles.ParticleOptions part) {
        int h = size / 2;
        for (int k = -h; k <= h; k += 1) {
            for (int[] d : new int[][]{{k, -h}, {k, h}, {-h, k}, {h, k}}) {
                int x = center.getX() + d[0], z = center.getZ() + d[1];
                int y = sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                sl.sendParticles(part, x + 0.5, y + 0.3, z + 0.5, 1, 0, 0, 0, 0);
            }
        }
    }

    // ------------------------------------------------------------ obra
    public static Obra startObra(ServerLevel sl, ServerPlayer p, Model m, BlockPos center, int facing) {
        Casas data = get(sl.getServer());
        Obra o = new Obra();
        o.owner = p == null ? UUID.randomUUID() : p.getUUID();
        o.ownerName = p == null ? "Teste" : p.getName().getString();
        o.model = m.id;
        o.center = center;
        o.facing = facing;
        o.left = o.total = BUILD_TIME[m.lot];
        data.obras.add(o);
        data.setDirty();
        // o pedreiro vem para a obra
        Villages.Info v = Villages.nearest(sl, center);
        Raver ped = v == null ? null : ensurePedreiro(sl, v);
        if (ped != null) {
            o.builder = ped.getUUID();
            ped.workAt = center;
        }
        if (p != null) {
            p.sendSystemMessage(Component.literal("§6<" + PEDREIRO_NAME + "> §fBora! A obra da sua casa (§e" + m.name + "§f) começou. Fica pronta em uns "
                    + (o.total / 20) + " segundos. Pode ficar olhando!"));
        }
        // cerquinha nos cantos do terreno
        int h = LOT_SIZE[m.lot] / 2;
        for (int[] d : new int[][]{{-h, -h}, {-h, h}, {h, -h}, {h, h}}) {
            int x = center.getX() + d[0], z = center.getZ() + d[1];
            int y = sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            for (int k = 0; k < 3; k++) sl.setBlock(new BlockPos(x, y + k, z), Blocks.SCAFFOLDING.defaultBlockState(), 2);
        }
        return o;
    }

    private static void tickObra(ServerLevel sl, Casas data, Obra o) {
        o.left--;
        Model m = model(o.model);
        if (m == null) {
            data.obras.remove(o);
            data.setDirty();
            return;
        }
        int h = LOT_SIZE[m.lot] / 2;
        if (o.left % 10 == 0) {
            var rnd = sl.getRandom();
            double x = o.center.getX() + 0.5 + (rnd.nextDouble() - 0.5) * h * 1.6, z = o.center.getZ() + 0.5 + (rnd.nextDouble() - 0.5) * h * 1.6;
            sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BRICKS.defaultBlockState()), x, o.center.getY() + 1, z, 12, 0.6, 0.5, 0.6, 0.1);
            sl.sendParticles(ParticleTypes.CLOUD, x, o.center.getY() + 0.5, z, 3, 0.5, 0.2, 0.5, 0.02);
            sl.playSound(null, BlockPos.containing(x, o.center.getY(), z), rnd.nextBoolean() ? SoundEvents.STONE_PLACE : SoundEvents.WOOD_HIT, SoundSource.BLOCKS, 0.8f, 0.8f + rnd.nextFloat() * 0.4f);
        }
        if (o.left % 200 == 0 && o.left > 0) {
            int pct = 100 - o.left * 100 / Math.max(1, o.total);
            ServerPlayer owner = sl.getServer().getPlayerList().getPlayer(o.owner);
            if (owner != null && owner.distanceToSqr(Vec3.atCenterOf(o.center)) < 120 * 120) {
                owner.sendOverlayMessage(Component.literal("§6⚒ Obra (" + m.name + "): §f" + pct + "%"));
            }
        }
        if (o.left > 0) return;
        build(sl, m, o.center, Direction.from2DDataValue(o.facing));
        o.done = true;
        data.setDirty();
        if (o.builder != null && sl.getEntity(o.builder) instanceof Raver ped) ped.workAt = null;
        ServerPlayer owner = sl.getServer().getPlayerList().getPlayer(o.owner);
        if (owner != null) {
            owner.sendSystemMessage(Component.literal("§a§l★ Casa pronta! §r§fA sua casa (§e" + m.name + "§f) ficou pronta. Bem-vindo ao lar!"
                    + (m.pool ? " §7(casa do pacote de " + m.credit + ", licença MIT)" : "")));
            com.boombox.Achievements.award(owner, "casa_propria");
        }
        sl.sendParticles(ParticleTypes.FIREWORK, o.center.getX() + 0.5, o.center.getY() + 6, o.center.getZ() + 0.5, 80, h * 0.4, 2, h * 0.4, 0.1);
        sl.playSound(null, o.center, SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1f, 1f);
    }

    /** Para o teste: termina a obra já (deixa 1 tique). */
    public static void hurry(MinecraftServer server) {
        for (Obra o : get(server).obras) if (!o.done) o.left = Math.min(o.left, 2);
    }

    public static String obrasInfo(MinecraftServer server) {
        StringBuilder sb = new StringBuilder();
        for (Obra o : get(server).obras) sb.append(o.model).append(o.done ? " pronta" : " obra " + o.left).append(" em ").append(o.center.toShortString()).append("; ");
        return sb.toString();
    }

    // ------------------------------------------------------------ construir
    /** Limpa o terreno e põe a casa (porta virada para "door"). Devolve a caixa da casa (para o teste). */
    public static BoundingBox build(ServerLevel sl, Model m, BlockPos center, Direction door) {
        int size = LOT_SIZE[m.lot];
        int ground = center.getY(); // primeiro bloco de ar em cima do chão
        if (!m.pool) {
            StructureTemplate t = sl.getStructureTemplateManager().get(BoomboxMod.id("casas/" + m.id)).orElse(null);
            if (t == null) {
                BoomboxMod.LOGGER.warn("Boombox: não achei o molde da casa {}", m.id);
                return null;
            }
            Rotation rot = Rotation.NONE;
            for (Rotation r : Rotation.values()) if (r.rotate(Direction.SOUTH) == door) rot = r;
            StructurePlaceSettings st = new StructurePlaceSettings().setRotation(rot).setMirror(Mirror.NONE);
            BoundingBox b0 = t.getBoundingBox(st, BlockPos.ZERO);
            BlockPos origin = new BlockPos(center.getX() - (b0.minX() + b0.maxX()) / 2, ground - 1, center.getZ() - (b0.minZ() + b0.maxZ()) / 2);
            BoundingBox box = t.getBoundingBox(st, origin);
            clear(sl, center, size, box, ground);
            t.placeInWorld(sl, origin, origin, st, sl.getRandom(), 2);
            return box;
        }
        // casa por peças (kogtyv): o piso da peça principal fica no y 32 do molde
        var lookup = sl.registryAccess().lookupOrThrow(Registries.TEMPLATE_POOL);
        var pool = lookup.get(ResourceKey.create(Registries.TEMPLATE_POOL, BoomboxMod.id("casas/" + m.id))).orElse(null);
        if (pool == null) {
            BoomboxMod.LOGGER.warn("Boombox: não achei as peças da casa {}", m.id);
            return null;
        }
        var gen = sl.getChunkSource().getGenerator();
        var rs = sl.getChunkSource().randomState();
        BlockPos start = new BlockPos(center.getX(), ground - 1 - 32, center.getZ());
        // a frente das casas do pacote (sem girar): as de arenito abrem para o oeste, as europeias para o leste
        Direction front0 = m.id.contains("europeu") || m.id.contains("esquina") ? Direction.EAST : Direction.WEST;
        Rotation want = Rotation.NONE;
        for (Rotation r : Rotation.values()) if (r.rotate(front0) == door) want = r;
        List<StructurePiece> pieces = null;
        for (int tries = 0; tries < 24; tries++) {
            // o jogo sorteia o giro: tenta de novo até a frente ficar virada para quem marcou o terreno
            var ctx = new Structure.GenerationContext(sl.registryAccess(), gen, gen.getBiomeSource(),
                    rs.createClimateSampler(net.minecraft.world.level.levelgen.densityfunction.SamplerContext.EMPTY_UNCACHED), rs,
                    sl.getStructureTemplateManager(), sl.getRandom().nextLong(), net.minecraft.world.level.ChunkPos.containing(start), sl, b -> true);
            var stub = JigsawPlacement.addPieces(ctx, pool, Optional.empty(), 10, start, false, Optional.empty(),
                    new JigsawStructure.MaxDistance(128), PoolAliasLookup.EMPTY, JigsawStructure.DEFAULT_DIMENSION_PADDING, JigsawStructure.DEFAULT_LIQUID_SETTINGS);
            if (stub.isEmpty()) continue;
            List<StructurePiece> ps = stub.get().getPiecesBuilder().build().pieces();
            if (ps.isEmpty()) continue;
            pieces = ps;
            if (ps.get(0).getRotation() == want) break;
        }
        if (pieces == null) {
            BoomboxMod.LOGGER.warn("Boombox: as peças da casa {} não encaixaram", m.id);
            return null;
        }
        // centraliza no terreno (só no chão: a altura já está certa)
        int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE, maxY = ground;
        for (StructurePiece pc : pieces) {
            BoundingBox b = pc.getBoundingBox();
            minX = Math.min(minX, b.minX()); maxX = Math.max(maxX, b.maxX());
            minZ = Math.min(minZ, b.minZ()); maxZ = Math.max(maxZ, b.maxZ());
            maxY = Math.max(maxY, b.maxY());
        }
        int dx = center.getX() - (minX + maxX) / 2, dz = center.getZ() - (minZ + maxZ) / 2;
        for (StructurePiece pc : pieces) pc.move(dx, 0, dz);
        BoundingBox box = new BoundingBox(minX + dx, ground - 1, minZ + dz, maxX + dx, Math.min(maxY, ground + 40), maxZ + dz);
        clear(sl, center, size, box, ground);
        var rnd = sl.getRandom();
        for (StructurePiece pc : pieces) {
            if (pc instanceof PoolElementStructurePiece pe) pe.place(sl, sl.structureManager(), gen, rnd, BoundingBox.infinite(), start, false);
        }
        return box;
    }

    /** Terreno limpo: tira tudo de cima do chão (até 40 blocos), aplaina e põe grama; enche buraco com terra. */
    private static void clear(ServerLevel sl, BlockPos center, int size, BoundingBox house, int ground) {
        int h = size / 2;
        int x0 = Math.min(center.getX() - h, house.minX() - 1), x1 = Math.max(center.getX() + h, house.maxX() + 1);
        int z0 = Math.min(center.getZ() - h, house.minZ() - 1), z1 = Math.max(center.getZ() + h, house.maxZ() + 1);
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
        var air = Blocks.AIR.defaultBlockState();
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                for (int y = ground; y <= ground + 40; y++) {
                    q.set(x, y, z);
                    if (!sl.getBlockState(q).isAir()) sl.setBlock(q, air, 2 | 16);
                }
                q.set(x, ground - 1, z);
                sl.setBlock(q, Blocks.GRASS_BLOCK.defaultBlockState(), 2);
                for (int y = ground - 2; y >= ground - 12; y--) {
                    q.set(x, y, z);
                    var st = sl.getBlockState(q);
                    if (!st.isAir() && !st.canBeReplaced() && st.getFluidState().isEmpty()) break;
                    sl.setBlock(q, Blocks.DIRT.defaultBlockState(), 2);
                }
            }
        }
    }

    /** Para o teste: põe uma casa já pronta. */
    public static BoundingBox testBuild(ServerLevel sl, String id, BlockPos center, Direction door) {
        Model m = model(id);
        return m == null ? null : build(sl, m, center, door);
    }

    public static Identifier id(String path) {
        return BoomboxMod.id(path);
    }
}
