package com.boombox.village;

import com.boombox.BoomboxMod;
import com.boombox.mixin.StructureTemplateAccessor;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * 4.0: plantas de casa. Cada planta é um molde (as casas que vêm no mod, ou arquivos .litematic e .nbt que você põe na
 * pasta boombox/casas da instância, que só existem no seu jogo). De cada uma sai a lista exata de materiais, o preço
 * (pelo tamanho e pelos blocos) e uma imagem de como a casa fica.
 */
public final class Plantas {
    private Plantas() {}

    /** Uma casa que vem no mod: molde boombox:casas/<id>. */
    public record Bundled(String id, String name, String style, String credit, String about) {}

    public static final List<Bundled> BUNDLED = new ArrayList<>(List.of(
            // casas do pacote "kogtyv - Towny and Village" (licença MIT), montadas e salvas como molde (duas de cada)
            new Bundled("kogtyv_persa_pequena_1", "Casinha Persa", "Persa", "kogtyv (MIT)", "Casinha de arenito com móveis."),
            new Bundled("kogtyv_persa_pequena_2", "Casinha Persa II", "Persa", "kogtyv (MIT)", "Casinha de arenito com móveis."),
            new Bundled("kogtyv_persa_media_1", "Casa Persa", "Persa", "kogtyv (MIT)", "Casa de arenito com cozinha e quarto."),
            new Bundled("kogtyv_persa_media_2", "Casa Persa II", "Persa", "kogtyv (MIT)", "Casa de arenito com cozinha e quarto."),
            new Bundled("kogtyv_persa_grande_1", "Casarão Persa", "Persa", "kogtyv (MIT)", "Casarão de arenito com pátio e vários quartos."),
            new Bundled("kogtyv_persa_grande_2", "Casarão Persa II", "Persa", "kogtyv (MIT)", "Casarão de arenito com pátio e vários quartos."),
            new Bundled("kogtyv_casarao_do_deserto_1", "Casarão do Deserto", "Persa", "kogtyv (MIT)", "Casarão comprido de arenito, com lojinha embaixo."),
            new Bundled("kogtyv_casarao_do_deserto_2", "Casarão do Deserto II", "Persa", "kogtyv (MIT)", "Casarão comprido de arenito, com lojinha embaixo."),
            new Bundled("kogtyv_sobrado_europeu_1", "Sobrado Europeu", "Europeia", "kogtyv (MIT)", "Sobrado de pedra com telhado colorido (feito para ficar em fila)."),
            new Bundled("kogtyv_sobrado_europeu_2", "Sobrado Europeu II", "Europeia", "kogtyv (MIT)", "Sobrado de pedra com telhado colorido (feito para ficar em fila)."),
            new Bundled("kogtyv_casa_de_esquina_1", "Casa de Esquina", "Europeia", "kogtyv (MIT)", "Casarão europeu de esquina, com vários cômodos."),
            new Bundled("kogtyv_casa_de_esquina_2", "Casa de Esquina II", "Europeia", "kogtyv (MIT)", "Casarão europeu de esquina, com vários cômodos."),
            new Bundled("kogtyv_casarao_europeu_1", "Casarão Europeu", "Europeia", "kogtyv (MIT)", "Casarão europeu comprido com vários andares."),
            new Bundled("kogtyv_casarao_europeu_2", "Casarão Europeu II", "Europeia", "kogtyv (MIT)", "Casarão europeu comprido com vários andares.")));

    /** Uma planta pronta para o catálogo. */
    public static final class Planta {
        public String id, name, style, credit, about;
        public boolean local;
        public StructureTemplate template;
        public int sx, sy, sz, floorY;
        /** Blocos (sem ar), em ordem de construção: de baixo para cima. */
        public List<StructureTemplate.StructureBlockInfo> blocks = List.of();
        public final Map<Item, Integer> materials = new LinkedHashMap<>();
        public int price, lot, total;
        /** Quantos móveis o pedreiro pôs (casa que veio vazia); 0 = já veio mobiliada. */
        public int furnishedPieces;
        /** Teste: onde o pedreiro mobiliou (posição no molde e para onde a frente do móvel olha). */
        public final List<Object[]> spots = new ArrayList<>();
        byte[] preview;
    }

    private static final Map<String, Planta> CACHE = new LinkedHashMap<>();
    private static final Map<String, Long> FILE_TIME = new HashMap<>();

    public static Path localDir(MinecraftServer server) {
        String env = System.getenv("BOOMBOX_CASAS_DIR");
        return env != null ? Path.of(env) : com.boombox.BoomboxMod.dataDir(server.getServerDirectory(), "boombox", "resenhacraft").resolve("casas");
    }

    static final List<Object[]> LAST_SPOTS = new ArrayList<>();

    /** Casa sem móveis: devolve o molde com a mobília do pedreiro (sala, cozinha, quartos). added[0] = quantos blocos pôs. */
    static StructureTemplate furnishIfEmpty(ServerLevel sl, StructureTemplate t, int[] added) {
        if (System.getenv("BOOMBOX_NO_FURNISH") != null) return t; // teste: ver as casas como vieram
        var infos = ((StructureTemplateAccessor) t).boombox$palettes();
        if (infos.isEmpty() || !Furnisher.needs(infos.get(0).blocks())) return t;
        var add = Furnisher.furnish(infos.get(0).blocks(), t.getSize().getX(), t.getSize().getY(), t.getSize().getZ());
        if (add.isEmpty()) return t;
        CompoundTag t2 = t.save(new CompoundTag());
        ListTag pal = com.boombox.compat.Nbt.getListOrEmpty(t2, "palette"), blocks = com.boombox.compat.Nbt.getListOrEmpty(t2, "blocks"), keep = new ListTag();
        for (Tag bt : blocks) {
            if (!(bt instanceof CompoundTag bc)) continue;
            ListTag ps = com.boombox.compat.Nbt.getListOrEmpty(bc, "pos");
            BlockPos bp = new BlockPos(com.boombox.compat.Nbt.getIntOr(ps, 0, 0), com.boombox.compat.Nbt.getIntOr(ps, 1, 0), com.boombox.compat.Nbt.getIntOr(ps, 2, 0));
            if (!add.containsKey(bp)) keep.add(bc);
        }
        Map<String, Integer> idx = new HashMap<>();
        for (var e : add.entrySet()) {
            CompoundTag st = net.minecraft.nbt.NbtUtils.writeBlockState(e.getValue());
            Integer k = idx.get(st.toString());
            if (k == null) {
                k = pal.size();
                pal.add(st);
                idx.put(st.toString(), k);
            }
            CompoundTag b = new CompoundTag();
            ListTag pos = new ListTag();
            pos.add(IntTag.valueOf(e.getKey().getX()));
            pos.add(IntTag.valueOf(e.getKey().getY()));
            pos.add(IntTag.valueOf(e.getKey().getZ()));
            b.put("pos", pos);
            b.putInt("state", k);
            keep.add(b);
        }
        t2.put("palette", pal);
        t2.put("blocks", keep);
        StructureTemplate nt = new StructureTemplate();
        nt.load(sl.registryAccess().lookupOrThrow(Registries.BLOCK), t2);
        added[0] = add.size();
        LAST_SPOTS.clear();
        for (var e : add.entrySet()) {
            BlockState st = e.getValue();
            Direction front = null;
            if (st.getBlock() instanceof net.minecraft.world.level.block.BedBlock && st.getValue(net.minecraft.world.level.block.BedBlock.PART) == net.minecraft.world.level.block.state.properties.BedPart.HEAD)
                front = st.getValue(net.minecraft.world.level.block.BedBlock.FACING).getOpposite();
            else if (st.is(Blocks.SMOKER)) front = st.getValue(net.minecraft.world.level.block.SmokerBlock.FACING);
            else if (st.is(Blocks.CHISELED_BOOKSHELF)) front = st.getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING);
            else if (st.is(Blocks.TRIPWIRE_HOOK)) front = st.getValue(net.minecraft.world.level.block.TripWireHookBlock.FACING);
            else if (st.getBlock() instanceof com.boombox.BoomboxBlock && st.hasProperty(com.boombox.BoomboxBlock.FACING)) front = st.getValue(com.boombox.BoomboxBlock.FACING);
            if (front != null && LAST_SPOTS.size() < 10) LAST_SPOTS.add(new Object[]{e.getKey(), front});
        }
        return nt;
    }

    /** Todas as plantas (as do mod e as da pasta). Carrega na primeira vez (e de novo se um arquivo mudar). */
    public static synchronized List<Planta> all(ServerLevel sl) {
        for (Bundled b : BUNDLED) {
            if (CACHE.containsKey(b.id)) continue;
            StructureTemplate t = sl.getServer().getStructureManager().get(BoomboxMod.id("casas/" + b.id)).orElse(null);
            if (t == null) continue;
            int[] added = {0};
            // as casas do Boombox já foram desenhadas com os móveis; as outras (kogtyv) ganham móveis nos cômodos vazios
            if (!b.credit.equals("Boombox")) t = furnishIfEmpty(sl, t, added);
            Planta p = build(b.id, b.name, b.style, b.credit, b.about + (added[0] > 0 ? " Mobiliada pelo pedreiro." : ""), false, t);
            p.furnishedPieces = added[0];
            if (added[0] > 0) p.spots.addAll(LAST_SPOTS);
            CACHE.put(p.id, p);
        }
        Path dir = localDir(sl.getServer());
        try {
            Files.createDirectories(dir);
        } catch (Exception ignored) {
            // sem pasta: só as do mod
        }
        java.util.Set<String> seen = new java.util.HashSet<>();
        try (Stream<Path> files = Files.list(dir)) {
            for (Path f : files.sorted().toList()) {
                String fn = f.getFileName().toString();
                String low = fn.toLowerCase();
                if (!low.endsWith(".litematic") && !low.endsWith(".nbt") && !low.endsWith(".schem")) continue;
                String id = "local/" + fn;
                seen.add(id);
                long mt = Files.getLastModifiedTime(f).toMillis();
                if (CACHE.containsKey(id) && FILE_TIME.getOrDefault(id, -1L) == mt) continue;
                try {
                    StructureTemplate t = new StructureTemplate();
                    String[] meta = new String[]{"", ""};
                    CompoundTag tag = low.endsWith(".schem") ? fromSchem(NbtIo.readCompressed(f, NbtAccounter.unlimitedHeap()), meta)
                            : low.endsWith(".litematic") ? fromLitematic(NbtIo.readCompressed(f, NbtAccounter.unlimitedHeap()), meta)
                            : NbtIo.readCompressed(f, NbtAccounter.unlimitedHeap());
                    com.boombox.compat.Nbt.fixNewStructure(tag); // .nbt salvo no 26.3: paleta com id/properties
                    int ver = com.boombox.compat.Nbt.getIntOr(tag, "DataVersion", 1343);
                    tag = DataFixTypes.STRUCTURE.updateToCurrentVersion(sl.getServer().getFixerUpper(), tag, ver);
                    t.load(sl.registryAccess().lookupOrThrow(Registries.BLOCK), tag);
                    // 4.0: casa vazia (sem móveis): o pedreiro mobilia (sala, cozinha, quartos)
                    int[] added = {0};
                    t = furnishIfEmpty(sl, t, added);
                    boolean furnished = added[0] > 0;
                    String name = prettyName(fn, meta[0]);
                    String credit = meta[1].isEmpty() ? "arquivo seu" : meta[1];
                    Planta p = build(id, name, "Sua pasta", credit, "Casa do arquivo " + fn + (meta[1].isEmpty() ? "" : " (de " + meta[1] + ")") + ". Só existe no seu jogo."
                            + (furnished ? " Veio sem móveis: o pedreiro mobiliou (sala com TV, cozinha e quartos)." : ""), true, t);
                    p.furnishedPieces = added[0];
                    if (added[0] > 0) p.spots.addAll(LAST_SPOTS);
                    CACHE.put(id, p);
                    FILE_TIME.put(id, mt);
                } catch (Exception e) {
                    BoomboxMod.LOGGER.warn("Boombox: não deu para ler a casa {}: {}", fn, e.toString());
                }
            }
        } catch (Exception ignored) {
            // pasta sumiu
        }
        CACHE.keySet().removeIf(k -> k.startsWith("local/") && !seen.contains(k));
        List<Planta> out = new ArrayList<>(CACHE.values());
        out.sort(Comparator.comparing((Planta p) -> p.local).thenComparingInt(p -> p.lot).thenComparing(p -> p.name));
        return out;
    }

    public static Planta get(ServerLevel sl, String id) {
        Planta p = CACHE.get(id);
        if (p == null) {
            all(sl);
            p = CACHE.get(id);
        }
        return p;
    }

    private static String prettyName(String fn, String meta) {
        String n = meta == null ? "" : meta.trim();
        if (n.isEmpty() || n.equalsIgnoreCase("unnamed") || n.equalsIgnoreCase("schematelizer")) {
            n = fn.replaceAll("\\.(litematic|nbt)$", "").replaceAll("(?i)-?from-abfielder", "").replaceAll("\\(\\d+\\)", "")
                    .replace('_', ' ').replace('-', ' ').trim();
        }
        if (n.isEmpty()) n = fn;
        if (n.length() <= 3) n = "Casa " + n.toUpperCase();
        return Character.toUpperCase(n.charAt(0)) + n.substring(1);
    }

    // ------------------------------------------------------------ litematic -> molde do jogo
    /**
     * Converte um .litematic (Litematica) para o formato de molde do jogo (o mesmo dos arquivos .nbt de estrutura), com
     * o DataVersion de quando ele foi salvo (o jogo atualiza os blocos antigos sozinho).
     */
    public static CompoundTag fromLitematic(CompoundTag lit, String[] meta) {
        CompoundTag md = com.boombox.compat.Nbt.getCompoundOrEmpty(lit, "Metadata");
        meta[0] = com.boombox.compat.Nbt.getStringOr(md, "Name", "");
        meta[1] = com.boombox.compat.Nbt.getStringOr(md, "Author", "");
        CompoundTag regions = com.boombox.compat.Nbt.getCompoundOrEmpty(lit, "Regions");
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (String rn : regions.getAllKeys()) {
            CompoundTag r = com.boombox.compat.Nbt.getCompoundOrEmpty(regions, rn);
            int[] p = xyz(com.boombox.compat.Nbt.getCompoundOrEmpty(r, "Position")), s = xyz(com.boombox.compat.Nbt.getCompoundOrEmpty(r, "Size"));
            for (int a = 0; a < 3; a++) {
                int lo = p[a] + (s[a] < 0 ? s[a] + 1 : 0), hi = lo + Math.abs(s[a]) - 1;
                if (a == 0) { minX = Math.min(minX, lo); maxX = Math.max(maxX, hi); }
                if (a == 1) { minY = Math.min(minY, lo); maxY = Math.max(maxY, hi); }
                if (a == 2) { minZ = Math.min(minZ, lo); maxZ = Math.max(maxZ, hi); }
            }
        }
        ListTag palette = new ListTag(), blocks = new ListTag();
        Map<String, Integer> palIndex = new HashMap<>();
        for (String rn : regions.getAllKeys()) {
            CompoundTag r = com.boombox.compat.Nbt.getCompoundOrEmpty(regions, rn);
            int[] p = xyz(com.boombox.compat.Nbt.getCompoundOrEmpty(r, "Position")), s = xyz(com.boombox.compat.Nbt.getCompoundOrEmpty(r, "Size"));
            int ox = p[0] + (s[0] < 0 ? s[0] + 1 : 0) - minX, oy = p[1] + (s[1] < 0 ? s[1] + 1 : 0) - minY, oz = p[2] + (s[2] < 0 ? s[2] + 1 : 0) - minZ;
            int ax = Math.abs(s[0]), ay = Math.abs(s[1]), az = Math.abs(s[2]);
            ListTag pal = com.boombox.compat.Nbt.getListOrEmpty(r, "BlockStatePalette");
            int[] map = new int[pal.size()];
            boolean[] air = new boolean[pal.size()];
            for (int i = 0; i < pal.size(); i++) {
                CompoundTag e = com.boombox.compat.Nbt.getCompoundOrEmpty(pal, i);
                String key = e.toString();
                String name = com.boombox.compat.Nbt.getStringOr(e, "Name", "minecraft:air");
                air[i] = name.equals("minecraft:air") || name.equals("minecraft:cave_air") || name.equals("minecraft:void_air");
                Integer idx = palIndex.get(key);
                if (idx == null) {
                    idx = palette.size();
                    palette.add(e.copy());
                    palIndex.put(key, idx);
                }
                map[i] = idx;
            }
            long[] arr = r.getLongArray("BlockStates");
            int bits = Math.max(2, 32 - Integer.numberOfLeadingZeros(Math.max(1, pal.size() - 1)));
            long mask = (1L << bits) - 1;
            // entidades de bloco (baú, placa...) por posição
            Map<Long, CompoundTag> tiles = new HashMap<>();
            for (Tag t : com.boombox.compat.Nbt.getListOrEmpty(r, "TileEntities")) {
                if (t instanceof CompoundTag ct) tiles.put(BlockPos.asLong(com.boombox.compat.Nbt.getIntOr(ct, "x", 0), com.boombox.compat.Nbt.getIntOr(ct, "y", 0), com.boombox.compat.Nbt.getIntOr(ct, "z", 0)), ct);
            }
            long vol = (long) ax * ay * az;
            for (long i = 0; i < vol; i++) {
                long bi = i * bits;
                int li = (int) (bi >> 6), off = (int) (bi & 63);
                if (li >= arr.length) break;
                long v = arr[li] >>> off;
                if (off + bits > 64 && li + 1 < arr.length) v |= arr[li + 1] << (64 - off);
                int idx = (int) (v & mask);
                if (idx >= map.length || air[idx]) continue;
                int x = (int) (i % ax), z = (int) ((i / ax) % az), y = (int) (i / ((long) ax * az));
                CompoundTag b = new CompoundTag();
                ListTag pos = new ListTag();
                pos.add(IntTag.valueOf(x + ox));
                pos.add(IntTag.valueOf(y + oy));
                pos.add(IntTag.valueOf(z + oz));
                b.put("pos", pos);
                b.putInt("state", map[idx]);
                CompoundTag te = tiles.get(BlockPos.asLong(x, y, z));
                if (te != null) {
                    CompoundTag n = te.copy();
                    n.remove("x");
                    n.remove("y");
                    n.remove("z");
                    b.put("nbt", n);
                }
                blocks.add(b);
            }
        }
        ListTag entities = new ListTag();
        for (String rn : regions.getAllKeys()) {
            CompoundTag r = com.boombox.compat.Nbt.getCompoundOrEmpty(regions, rn);
            int[] p = xyz(com.boombox.compat.Nbt.getCompoundOrEmpty(r, "Position")), s = xyz(com.boombox.compat.Nbt.getCompoundOrEmpty(r, "Size"));
            int ox = p[0] + (s[0] < 0 ? s[0] + 1 : 0) - minX, oy = p[1] + (s[1] < 0 ? s[1] + 1 : 0) - minY, oz = p[2] + (s[2] < 0 ? s[2] + 1 : 0) - minZ;
            for (Tag t : com.boombox.compat.Nbt.getListOrEmpty(r, "Entities")) {
                if (!(t instanceof CompoundTag e)) continue;
                String eid = com.boombox.compat.Nbt.getStringOr(e, "id", "");
                if (eid.isEmpty() || eid.contains("player") || eid.contains("villager") || eid.contains("zombie") || eid.contains("skeleton")) continue;
                ListTag ps = com.boombox.compat.Nbt.getListOrEmpty(e, "Pos");
                if (ps.size() < 3) continue;
                double x = com.boombox.compat.Nbt.getDoubleOr(ps, 0, 0) + ox, y = com.boombox.compat.Nbt.getDoubleOr(ps, 1, 0) + oy, z = com.boombox.compat.Nbt.getDoubleOr(ps, 2, 0) + oz;
                CompoundTag n = e.copy();
                n.remove("UUID");
                CompoundTag en = new CompoundTag();
                ListTag pos = new ListTag();
                pos.add(net.minecraft.nbt.DoubleTag.valueOf(x));
                pos.add(net.minecraft.nbt.DoubleTag.valueOf(y));
                pos.add(net.minecraft.nbt.DoubleTag.valueOf(z));
                en.put("pos", pos);
                ListTag bpos = new ListTag();
                bpos.add(IntTag.valueOf((int) Math.floor(x)));
                bpos.add(IntTag.valueOf((int) Math.floor(y)));
                bpos.add(IntTag.valueOf((int) Math.floor(z)));
                en.put("blockPos", bpos);
                en.put("nbt", n);
                entities.add(en);
            }
        }
        CompoundTag out = new CompoundTag();
        ListTag size = new ListTag();
        size.add(IntTag.valueOf(maxX - minX + 1));
        size.add(IntTag.valueOf(maxY - minY + 1));
        size.add(IntTag.valueOf(maxZ - minZ + 1));
        out.put("size", size);
        out.put("palette", palette);
        out.put("blocks", blocks);
        out.put("entities", entities);
        out.putInt("DataVersion", com.boombox.compat.Nbt.getIntOr(lit, "MinecraftDataVersion", SharedConstants.getCurrentVersion().getDataVersion().getVersion()));
        return out;
    }

    /** 6.0: arquivo .schem (Sponge/WorldEdit, versões 2 e 3) → molde de estrutura. */
    public static CompoundTag fromSchem(CompoundTag root, String[] meta) {
        CompoundTag sc = root.contains("Schematic") ? com.boombox.compat.Nbt.getCompoundOrEmpty(root, "Schematic") : root;
        CompoundTag md = com.boombox.compat.Nbt.getCompoundOrEmpty(sc, "Metadata");
        meta[0] = com.boombox.compat.Nbt.getStringOr(md, "Name", "");
        meta[1] = com.boombox.compat.Nbt.getStringOr(md, "Author", "");
        int w = com.boombox.compat.Nbt.getShortOr(sc, "Width", (short) 0) & 0xFFFF, h = com.boombox.compat.Nbt.getShortOr(sc, "Height", (short) 0) & 0xFFFF, l = com.boombox.compat.Nbt.getShortOr(sc, "Length", (short) 0) & 0xFFFF;
        CompoundTag blocksTag = sc.contains("Blocks") ? com.boombox.compat.Nbt.getCompoundOrEmpty(sc, "Blocks") : sc;
        CompoundTag pal = com.boombox.compat.Nbt.getCompoundOrEmpty(blocksTag, "Palette");
        byte[] data = (sc.contains("Blocks") ? blocksTag.getByteArray("Data") : sc.getByteArray("BlockData"));
        ListTag tilesList = sc.contains("Blocks") ? com.boombox.compat.Nbt.getListOrEmpty(blocksTag, "BlockEntities") : com.boombox.compat.Nbt.getListOrEmpty(sc, "BlockEntities");
        // paleta: "minecraft:oak_stairs[facing=east,half=bottom]" → {Name, Properties}
        int maxIdx = 0;
        for (String k : pal.getAllKeys()) maxIdx = Math.max(maxIdx, com.boombox.compat.Nbt.getIntOr(pal, k, 0));
        CompoundTag[] states = new CompoundTag[maxIdx + 1];
        boolean[] air = new boolean[maxIdx + 1];
        for (String k : pal.getAllKeys()) {
            int idx = com.boombox.compat.Nbt.getIntOr(pal, k, 0);
            CompoundTag e = new CompoundTag();
            int br = k.indexOf('[');
            String name = br < 0 ? k : k.substring(0, br);
            e.putString("Name", name);
            if (br >= 0 && k.endsWith("]")) {
                CompoundTag props = new CompoundTag();
                for (String kv : k.substring(br + 1, k.length() - 1).split(",")) {
                    int eq = kv.indexOf('=');
                    if (eq > 0) props.putString(kv.substring(0, eq), kv.substring(eq + 1));
                }
                e.put("Properties", props);
            }
            states[idx] = e;
            air[idx] = name.equals("minecraft:air") || name.equals("minecraft:cave_air") || name.equals("minecraft:void_air") || name.equals("minecraft:structure_void");
        }
        ListTag palette = new ListTag();
        int[] map = new int[states.length];
        for (int i = 0; i < states.length; i++) {
            map[i] = palette.size();
            CompoundTag st = states[i];
            if (st == null) {
                st = new CompoundTag();
                st.putString("Name", "minecraft:air");
            }
            palette.add(st);
        }
        Map<Long, CompoundTag> tiles = new HashMap<>();
        for (Tag t : tilesList) {
            if (!(t instanceof CompoundTag ct)) continue;
            int[] pos = ct.getIntArray("Pos");
            if (pos.length < 3) continue;
            CompoundTag n = ct.contains("Data") ? com.boombox.compat.Nbt.getCompoundOrEmpty(ct, "Data").copy() : ct.copy();
            n.remove("Pos");
            n.remove("x");
            n.remove("y");
            n.remove("z");
            String id = com.boombox.compat.Nbt.getStringOr(ct, "Id", com.boombox.compat.Nbt.getStringOr(n, "id", ""));
            if (!id.isEmpty()) n.putString("id", id);
            tiles.put(BlockPos.asLong(pos[0], pos[1], pos[2]), n);
        }
        ListTag blocks = new ListTag();
        int i = 0, index = 0;
        while (i < data.length) {
            int v = 0, shift = 0;
            byte b;
            do {
                b = data[i++];
                v |= (b & 0x7F) << shift;
                shift += 7;
            } while ((b & 0x80) != 0 && i < data.length);
            int x = index % w, z = (index / w) % l, y = index / (w * l);
            index++;
            if (v < 0 || v >= map.length || air[v] || states[v] == null) continue;
            CompoundTag bt = new CompoundTag();
            ListTag pos = new ListTag();
            pos.add(IntTag.valueOf(x));
            pos.add(IntTag.valueOf(y));
            pos.add(IntTag.valueOf(z));
            bt.put("pos", pos);
            bt.putInt("state", map[v]);
            CompoundTag te = tiles.get(BlockPos.asLong(x, y, z));
            if (te != null) bt.put("nbt", te);
            blocks.add(bt);
        }
        CompoundTag out = new CompoundTag();
        ListTag size = new ListTag();
        size.add(IntTag.valueOf(w));
        size.add(IntTag.valueOf(h));
        size.add(IntTag.valueOf(l));
        out.put("size", size);
        out.put("palette", palette);
        out.put("blocks", blocks);
        out.put("entities", new ListTag());
        out.putInt("DataVersion", com.boombox.compat.Nbt.getIntOr(sc, "DataVersion", SharedConstants.getCurrentVersion().getDataVersion().getVersion()));
        return out;
    }

    private static int[] xyz(CompoundTag t) {
        return new int[]{com.boombox.compat.Nbt.getIntOr(t, "x", 0), com.boombox.compat.Nbt.getIntOr(t, "y", 0), com.boombox.compat.Nbt.getIntOr(t, "z", 0)};
    }

    // ------------------------------------------------------------ materiais e preço
    private static Planta build(String id, String name, String style, String credit, String about, boolean local, StructureTemplate t) {
        Planta p = new Planta();
        p.id = id;
        p.name = name;
        p.style = style;
        p.credit = credit;
        p.about = about;
        p.local = local;
        p.template = t;
        var size = t.getSize();
        p.sx = size.getX();
        p.sy = size.getY();
        p.sz = size.getZ();
        var pals = ((StructureTemplateAccessor) t).boombox$palettes();
        List<StructureTemplate.StructureBlockInfo> list = new ArrayList<>();
        if (!pals.isEmpty()) {
            for (var info : pals.get(0).blocks()) {
                if (info.state().isAir() || info.state().is(Blocks.STRUCTURE_VOID) || info.state().is(Blocks.JIGSAW)) continue;
                list.add(info);
            }
        }
        list.sort(Comparator.comparingInt((StructureTemplate.StructureBlockInfo i) -> i.pos().getY()).thenComparingInt(i -> i.pos().getZ()).thenComparingInt(i -> i.pos().getX()));
        p.blocks = list;
        p.total = list.size();
        // piso: a camada mais baixa que cobre pelo menos 1/4 do chão da casa fica no nível do chão
        int[] perY = new int[Math.max(1, p.sy)];
        for (var i : list) perY[i.pos().getY()]++;
        p.floorY = 0;
        for (int y = 0; y < perY.length; y++) {
            if (perY[y] >= p.sx * p.sz / 4) { p.floorY = y; break; }
        }
        double value = 0;
        Map<Item, Integer> mats = new HashMap<>();
        for (var i : list) {
            Item it = material(i.state());
            if (it == Items.AIR) continue;
            int n = i.state().getBlock() instanceof SlabBlock && i.state().hasProperty(SlabBlock.TYPE) && i.state().getValue(SlabBlock.TYPE) == SlabType.DOUBLE ? 2 : 1;
            mats.merge(it, n, Integer::sum);
            value += n * value(i.state());
        }
        mats.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).forEach(e -> p.materials.put(e.getKey(), e.getValue()));
        p.lot = Math.max(p.sx, p.sz) + 4;
        // 6.0: preço mais barato e proporcional ao tamanho (área do chão e quantidade de blocos)
        p.price = Math.max(3, (int) Math.round(1 + p.sx * p.sz / 60.0 + p.total / 500.0));
        return p;
    }

    /** O item que a obra gasta para pôr esse bloco (AIR = não gasta nada: metade de cima de porta, água...). */
    public static Item material(BlockState s) {
        Block b = s.getBlock();
        if (s.isAir() || b instanceof LiquidBlock || s.is(Blocks.FIRE) || s.is(Blocks.SOUL_FIRE) || s.is(Blocks.NETHER_PORTAL) || s.is(Blocks.END_PORTAL)
                || s.is(Blocks.BUBBLE_COLUMN) || s.is(Blocks.PISTON_HEAD) || s.is(Blocks.MOVING_PISTON) || s.is(Blocks.LIGHT) || s.is(Blocks.BARRIER)) return Items.AIR;
        if (b instanceof DoorBlock && s.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER) return Items.AIR;
        if (b instanceof DoublePlantBlock && s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) return Items.AIR;
        if (b instanceof BedBlock && s.getValue(BedBlock.PART) == BedPart.HEAD) return Items.AIR;
        if (s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.DIRT_PATH) || s.is(Blocks.FARMLAND) || s.is(Blocks.PODZOL) || s.is(Blocks.MYCELIUM)) return Items.DIRT;
        Item it = b.asItem();
        return it == null ? Items.AIR : it;
    }

    /** Quantos itens o bloco gasta (laje dupla = 2). */
    public static int count(BlockState s) {
        return s.getBlock() instanceof SlabBlock && s.hasProperty(SlabBlock.TYPE) && s.getValue(SlabBlock.TYPE) == SlabType.DOUBLE ? 2 : 1;
    }

    /** Quanto o bloco "vale" no preço (bloco comum = 1). */
    private static double value(BlockState s) {
        String n = BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
        if (n.contains("netherite")) return 400;
        if (n.equals("beacon")) return 120;
        if (n.contains("diamond")) return 90;
        if (n.equals("emerald_block")) return 70;
        if (n.contains("gold")) return n.contains("block") ? 45 : 6;
        if (n.equals("iron_block")) return 25;
        if (n.contains("amethyst") || n.contains("prismarine") || n.contains("sea_lantern") || n.contains("end_rod")) return 4;
        if (n.contains("quartz") || n.contains("copper") || n.contains("purpur") || n.contains("lantern") || n.contains("glowstone")) return 3;
        if (n.contains("concrete") || n.contains("terracotta") || n.contains("glass") || n.contains("wool") || n.contains("bookshelf")) return 1.6;
        if (n.contains("chest") || n.contains("barrel") || n.contains("bed") || n.contains("furnace") || n.contains("smoker") || n.contains("anvil")) return 5;
        return 1;
    }

    // ------------------------------------------------------------ imagem da casa
    /** Imagem (PNG) da casa vista de cima e de lado (a frente, do sul, à esquerda). */
    public static synchronized byte[] preview(Planta p) {
        if (p.preview != null) return p.preview;
        int W = 240, H = 170;
        int[] px = new int[W * H];
        java.util.Arrays.fill(px, 0x00000000);
        // escala para caber
        double a = Math.min(W / (double) (p.sx + p.sz + 1), (H - 4) / ((p.sx + p.sz) / 2.0 + p.sy + 1));
        double minSx = -p.sz * a, minSy = -p.sy * a;
        double ox = -minSx + (W - (p.sx + p.sz) * a) / 2, oy = -minSy + (H - ((p.sx + p.sz) / 2.0 * a + p.sy * a)) / 2;
        List<StructureTemplate.StructureBlockInfo> order = new ArrayList<>(p.blocks);
        order.sort(Comparator.comparingInt((StructureTemplate.StructureBlockInfo i) -> i.pos().getX() + i.pos().getZ()).thenComparingInt(i -> i.pos().getY()));
        // poucos blocos visíveis por casa enorme: pula os que estão tampados dos três lados
        java.util.Set<Long> occ = new java.util.HashSet<>();
        for (var i : p.blocks) occ.add(i.pos().asLong());
        for (var i : order) {
            BlockPos q = i.pos();
            if (occ.contains(q.above().asLong()) && occ.contains(q.south().asLong()) && occ.contains(q.east().asLong())) continue;
            int c = color(i.state());
            if (c == 0) continue;
            int x = q.getX(), y = q.getY(), z = q.getZ();
            double[][] top = {P(x, y + 1, z, a, ox, oy), P(x + 1, y + 1, z, a, ox, oy), P(x + 1, y + 1, z + 1, a, ox, oy), P(x, y + 1, z + 1, a, ox, oy)};
            double[][] south = {P(x, y + 1, z + 1, a, ox, oy), P(x + 1, y + 1, z + 1, a, ox, oy), P(x + 1, y, z + 1, a, ox, oy), P(x, y, z + 1, a, ox, oy)};
            double[][] east = {P(x + 1, y + 1, z, a, ox, oy), P(x + 1, y + 1, z + 1, a, ox, oy), P(x + 1, y, z + 1, a, ox, oy), P(x + 1, y, z, a, ox, oy)};
            if (!occ.contains(q.south().asLong())) quad(px, W, H, south, shade(c, 0.78));
            if (!occ.contains(q.east().asLong())) quad(px, W, H, east, shade(c, 0.62));
            if (!occ.contains(q.above().asLong())) quad(px, W, H, top, c);
        }
        try {
            var img = new java.awt.image.BufferedImage(W, H, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            img.setRGB(0, 0, W, H, px, 0, W);
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            javax.imageio.ImageIO.write(img, "png", bo);
            p.preview = bo.toByteArray();
        } catch (Exception e) {
            p.preview = new byte[0];
        }
        return p.preview;
    }

    private static double[] P(double x, double y, double z, double a, double ox, double oy) {
        return new double[]{(x - z) * a + ox, (x + z) * a / 2 - y * a + oy};
    }

    private static int color(BlockState s) {
        if (s.getBlock() instanceof LiquidBlock) return 0xFF3F76E4;
        String n = BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
        if (n.contains("glass")) return 0xFFB8DCEC;
        int c = s.getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).col;
        if (c == 0) return n.contains("torch") || n.contains("lantern") ? 0xFFFFD060 : 0;
        return 0xFF000000 | c;
    }

    private static int shade(int c, double k) {
        int r = (int) (((c >> 16) & 255) * k), g = (int) (((c >> 8) & 255) * k), b = (int) ((c & 255) * k);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    /** Pinta um quadrilátero convexo (varredura por linha). */
    private static void quad(int[] px, int W, int H, double[][] q, int color) {
        double minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (double[] v : q) { minY = Math.min(minY, v[1]); maxY = Math.max(maxY, v[1]); }
        int y0 = Math.max(0, (int) Math.floor(minY)), y1 = Math.min(H - 1, (int) Math.ceil(maxY));
        for (int y = y0; y <= y1; y++) {
            double yc = y + 0.5, xl = Double.MAX_VALUE, xr = -Double.MAX_VALUE;
            for (int k = 0; k < 4; k++) {
                double[] a = q[k], b = q[(k + 1) % 4];
                if ((a[1] <= yc && b[1] > yc) || (b[1] <= yc && a[1] > yc)) {
                    double x = a[0] + (yc - a[1]) / (b[1] - a[1]) * (b[0] - a[0]);
                    xl = Math.min(xl, x);
                    xr = Math.max(xr, x);
                }
            }
            if (xl > xr) continue;
            int xa = Math.max(0, (int) Math.round(xl)), xb = Math.min(W - 1, (int) Math.round(xr));
            for (int x = xa; x <= xb; x++) px[y * W + x] = color;
        }
    }

    /** Lista de materiais em texto ("12 Tábuas de carvalho, ..."), os n primeiros. */
    public static String materialsText(Planta p, int n) {
        StringBuilder sb = new StringBuilder();
        int k = 0;
        for (var e : p.materials.entrySet()) {
            if (k++ >= n) break;
            if (sb.length() > 0) sb.append(", ");
            sb.append(e.getValue()).append(" ").append(e.getKey().getName(e.getKey().getDefaultInstance()).getString());
        }
        if (p.materials.size() > n) sb.append(" e mais ").append(p.materials.size() - n).append(" tipos");
        return sb.toString();
    }
}
