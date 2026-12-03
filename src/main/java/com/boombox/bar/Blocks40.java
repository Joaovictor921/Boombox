package com.boombox.bar;

import com.boombox.BoomboxBlock;
import com.boombox.BoomboxMod;
import com.boombox.ModBlocks;
import com.boombox.entity.Seat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.util.RandomSource;

import java.util.function.Function;

/**
 * 4.0: móveis da casa nova e as TVs: mesa e cadeira de jantar, sofá que emenda com o do lado (em quatro cores),
 * painel de TV (vários painéis juntos viram uma tela só, do tamanho que você montar) e o controle remoto.
 * As TVs com pé (pequena, média e grande) são caixas de som com tela: ficam em {@link com.boombox.SpeakerType}.
 */
public final class Blocks40 {
    private Blocks40() {}

    private static Item item(String name, Function<Item.Properties, Item> make, Item.Properties props) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, BoomboxMod.id(name));
        Item it = Registry.register(BuiltInRegistries.ITEM, key, make.apply(props));
        ModBlocks.ALL_ITEMS.add(it);
        return it;
    }

    private static Block block(String name, Function<BlockBehaviour.Properties, Block> make, BlockBehaviour.Properties props) {
        ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, BoomboxMod.id(name));
        Block b = Registry.register(BuiltInRegistries.BLOCK, key, make.apply(props));
        ResourceKey<Item> ik = ResourceKey.create(Registries.ITEM, BoomboxMod.id(name));
        ModBlocks.ALL_ITEMS.add(Registry.register(BuiltInRegistries.ITEM, ik, new BlockItem(b, new Item.Properties())));
        return b;
    }

    // ------------------------------------------------------------ mesa e cadeira de jantar
    public static class MesaBlock extends Block {
        private static final VoxelShape SHAPE = Shapes.or(Block.box(0, 13, 0, 16, 16, 16), Block.box(1, 0, 1, 3, 13, 3), Block.box(13, 0, 1, 15, 13, 3),
                Block.box(1, 0, 13, 3, 13, 15), Block.box(13, 0, 13, 15, 13, 15));

        public MesaBlock(Properties p) {
            super(p);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
            return SHAPE;
        }
    }

    public static class CadeiraBlock extends FacingBlock implements SeatMarker {
        public CadeiraBlock(Properties p) {
            super(p);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
            VoxelShape seat = Block.box(2, 0, 2, 14, 9, 14);
            VoxelShape back = switch (state.getValue(FACING)) {
                case SOUTH -> Block.box(2, 9, 2, 14, 22, 4);
                case WEST -> Block.box(12, 9, 2, 14, 22, 14);
                case EAST -> Block.box(2, 9, 2, 4, 22, 14);
                default -> Block.box(2, 9, 12, 14, 22, 14);
            };
            return Shapes.or(seat, back);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!level.isClientSide() && !player.isPassenger()) Seat.sit(level, pos, player, 0.55, state.getValue(FACING));
            return InteractionResult.SUCCESS;
        }
    }

    // ------------------------------------------------------------ sofá (emenda com o do lado)
    public enum Part implements StringRepresentable {
        SINGLE("single"), LEFT("left"), MIDDLE("middle"), RIGHT("right");
        private final String name;

        Part(String n) {
            name = n;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }

    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);

    public static class SofaBlock extends FacingBlock implements SeatMarker {
        public SofaBlock(Properties p) {
            super(p);
            registerDefaultState(getStateDefinition().any().setValue(FACING, Direction.NORTH).setValue(PART, Part.SINGLE));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING, PART);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext ctx) {
            BlockState s = super.getStateForPlacement(ctx);
            return s == null ? null : withPart(s, ctx.getLevel(), ctx.getClickedPos());
        }

        /** Quem está sentado olhando para "facing": o lado esquerdo dele é o sentido horário de facing. */
        static BlockState withPart(BlockState s, LevelReader level, BlockPos pos) {
            Direction f = s.getValue(FACING);
            boolean l = same(level, pos.relative(f.getClockWise()), f), r = same(level, pos.relative(f.getCounterClockWise()), f);
            Part p = l && r ? Part.MIDDLE : l ? Part.RIGHT : r ? Part.LEFT : Part.SINGLE;
            return s.setValue(PART, p);
        }

        private static boolean same(LevelReader level, BlockPos p, Direction f) {
            BlockState o = level.getBlockState(p);
            return o.getBlock() instanceof SofaBlock && o.getValue(FACING) == f;
        }

        @Override
        protected BlockState updateShape(BlockState state, Direction dir, BlockState nstate, net.minecraft.world.level.LevelAccessor level, BlockPos pos, BlockPos npos) {
            return dir.getAxis().isHorizontal() ? withPart(state, level, pos) : state;
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
            VoxelShape seat = Block.box(0, 0, 0, 16, 8, 16);
            VoxelShape back = switch (state.getValue(FACING)) {
                case SOUTH -> Block.box(0, 8, 0, 16, 16, 4);
                case WEST -> Block.box(12, 8, 0, 16, 16, 16);
                case EAST -> Block.box(0, 8, 0, 4, 16, 16);
                default -> Block.box(0, 8, 12, 16, 16, 16);
            };
            return Shapes.or(seat, back);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!level.isClientSide() && !player.isPassenger()) Seat.sit(level, pos, player, 0.45, state.getValue(FACING));
            return InteractionResult.SUCCESS;
        }
    }

    // ------------------------------------------------------------ painel de TV (telão por blocos)
    public static class PainelBlock extends FacingBlock implements EntityBlock {
        public PainelBlock(Properties p) {
            super(p);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext ctx) {
            Direction face = ctx.getClickedFace();
            Direction facing = face.getAxis().isHorizontal() ? face : ctx.getHorizontalDirection().getOpposite();
            return defaultBlockState().setValue(FACING, facing);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
            return switch (state.getValue(FACING)) {
                case SOUTH -> Block.box(0, 0, 0, 16, 16, 2);
                case WEST -> Block.box(14, 0, 0, 16, 16, 16);
                case EAST -> Block.box(0, 0, 0, 2, 16, 16);
                default -> Block.box(0, 0, 14, 16, 16, 16);
            };
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new PainelBlockEntity(pos, state);
        }
    }

    public static class PainelBlockEntity extends BlockEntity {
        public PainelBlockEntity(BlockPos pos, BlockState state) {
            super(PAINEL_BE, pos, state);
        }
    }

    // ------------------------------------------------------------ controle remoto
    /**
     * Controle remoto: clique numa TV (ou caixa) para parear. Depois, clique no ar para abrir o menu dela de longe (até
     * 48 blocos): escolher vídeo do YouTube, pausar, volume. Agachado, clique numa caixa de som para ligar o som dela na TV
     * pareada (as duas tocam juntas).
     */
    public static class ControleItem extends Item {
        public ControleItem(Properties p) {
            super(p);
        }

        public static BlockPos paired(ItemStack s) {
            CustomData cd = s.get(DataComponents.CUSTOM_DATA);
            if (cd == null) return null;
            CompoundTag t = cd.copyTag();
            if (!t.contains("tv")) return null;
            return BlockPos.of(com.boombox.compat.Nbt.getLongOr(t, "tv", 0));
        }

        @Override
        public InteractionResult useOn(UseOnContext ctx) {
            Level level = ctx.getLevel();
            BlockPos pos = ctx.getClickedPos();
            if (!(level.getBlockState(pos).getBlock() instanceof BoomboxBlock bb)) return InteractionResult.PASS;
            Player p = ctx.getPlayer();
            ItemStack stack = ctx.getItemInHand();
            BlockPos tv = paired(stack);
            if (p != null && p.isShiftKeyDown() && tv != null && !tv.equals(pos)) {
                if (level instanceof ServerLevel sl) {
                    boolean ok = com.boombox.server.ServerBoomboxManager.linkPair(sl, tv, pos, p.getUUID());
                    p.displayClientMessage(Component.literal(ok ? "§a▣ Caixa ligada na TV: as duas tocam juntas" : "§cNão deu para ligar (longe demais ou sem permissão)"), true);
                }
                return InteractionResult.SUCCESS;
            }
            if (!level.isClientSide()) {
                CompoundTag t = new CompoundTag();
                t.putLong("tv", pos.asLong());
                stack.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
                if (p != null) p.displayClientMessage(Component.literal("§b▣ Controle pareado com " + (bb.type().isTv() ? "a TV" : "a caixa")
                        + ". §7Clique no ar para abrir o menu; agachado numa caixa, liga ela na TV."), true);
            }
            return InteractionResult.SUCCESS;
        }

        @Override
        public net.minecraft.world.InteractionResultHolder<net.minecraft.world.item.ItemStack> use(Level level, Player player, InteractionHand hand) {
            BlockPos tv = paired(player.getItemInHand(hand));
            if (tv == null) {
                if (!level.isClientSide()) player.displayClientMessage(Component.literal("§7Clique numa TV com o controle para parear."), true);
                return com.boombox.compat.Results.hold(InteractionResult.SUCCESS, player.getItemInHand(hand));
            }
            if (player.distanceToSqr(tv.getX() + 0.5, tv.getY() + 0.5, tv.getZ() + 0.5) > REMOTE_RANGE * REMOTE_RANGE) {
                if (!level.isClientSide()) player.displayClientMessage(Component.literal("§cA TV está longe demais (até " + (int) REMOTE_RANGE + " blocos)."), true);
                return com.boombox.compat.Results.hold(InteractionResult.SUCCESS, player.getItemInHand(hand));
            }
            if (!(level.getBlockState(tv).getBlock() instanceof BoomboxBlock)) {
                if (!level.isClientSide()) player.displayClientMessage(Component.literal("§cA TV pareada não está mais lá."), true);
                return com.boombox.compat.Results.hold(InteractionResult.SUCCESS, player.getItemInHand(hand));
            }
            if (level.isClientSide() && BoomboxMod.openScreenHook != null) BoomboxMod.openScreenHook.accept(tv);
            return com.boombox.compat.Results.hold(InteractionResult.SUCCESS, player.getItemInHand(hand));
        }
    }

    public static final double REMOTE_RANGE = 48;

    /** O jogador está com o controle pareado com essa caixa na mão? (o menu funciona de longe) */
    public static boolean remoteFor(Player p, BlockPos pos) {
        for (InteractionHand h : InteractionHand.values()) {
            ItemStack s = p.getItemInHand(h);
            if (s.getItem() instanceof ControleItem && pos.equals(ControleItem.paired(s))) return true;
        }
        return false;
    }

    // ------------------------------------------------------------ registro
    private static BlockBehaviour.Properties wood() {
        return BlockBehaviour.Properties.of().strength(1.5f).sound(SoundType.WOOD).noOcclusion();
    }

    public static final Block MESA_JANTAR = block("mesa_jantar", MesaBlock::new, wood());
    public static final Block MESA_JANTAR_BRANCA = block("mesa_jantar_branca", MesaBlock::new, wood());
    public static final Block CADEIRA_JANTAR = block("cadeira_jantar", CadeiraBlock::new, wood());
    public static final Block CADEIRA_JANTAR_BRANCA = block("cadeira_jantar_branca", CadeiraBlock::new, wood());
    public static final String[] SOFA_COLORS = {"cinza", "branco", "marrom", "azul", "vermelho", "verde"};
    public static final Block[] SOFAS = new Block[SOFA_COLORS.length];

    static {
        for (int i = 0; i < SOFA_COLORS.length; i++) {
            SOFAS[i] = block("sofa_" + SOFA_COLORS[i], SofaBlock::new, BlockBehaviour.Properties.of().strength(0.8f).sound(SoundType.WOOL).noOcclusion());
        }
    }

    public static final Block PAINEL_TV = block("painel_tv", PainelBlock::new, BlockBehaviour.Properties.of().strength(0.6f).sound(SoundType.GLASS).noOcclusion());
    public static final BlockEntityType<PainelBlockEntity> PAINEL_BE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, BoomboxMod.id("painel_tv"),
            com.boombox.compat.Reg.beType(PainelBlockEntity::new, java.util.Set.of(PAINEL_TV)));
    public static final Item CONTROLE = item("controle_remoto", ControleItem::new, new Item.Properties().stacksTo(1));

    public static void init() {
        // força o carregamento estático
    }
}
