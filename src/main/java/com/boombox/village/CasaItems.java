package com.boombox.village;

import com.boombox.BoomboxMod;
import com.boombox.ModBlocks;
import com.boombox.entity.ModEntities;
import com.boombox.entity.Raver;
import com.boombox.entity.RaverRoles;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import java.util.function.Function;

/**
 * 4.1: ovo do pedreiro (chama um pedreiro onde você quiser) e o Livro de Casas (catálogo de bolso: pelo livro quem
 * constrói é você; dá para chamar o pedreiro, mas aí ele cobra a taxa de vir até você).
 */
public final class CasaItems {
    private CasaItems() {}

    private static Item item(String name, Function<Item.Properties, Item> make, Item.Properties props) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, BoomboxMod.id(name));
        Item it = Registry.register(BuiltInRegistries.ITEM, key, make.apply(props));
        ModBlocks.ALL_ITEMS.add(it);
        return it;
    }

    /** Ovo do pedreiro: nasce um pedreiro (Tião) no bloco clicado. */
    public static class PedreiroEgg extends Item {
        public PedreiroEgg(Properties p) {
            super(p);
        }

        @Override
        public InteractionResult useOn(UseOnContext ctx) {
            Level level = ctx.getLevel();
            if (!(level instanceof ServerLevel sl)) return InteractionResult.SUCCESS;
            BlockPos at = ctx.getClickedPos().relative(ctx.getClickedFace());
            Raver r = ModEntities.RAVER.create(sl);
            if (r == null) return InteractionResult.FAIL;
            Player p = ctx.getPlayer();
            r.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, p == null ? 0 : p.getYRot() + 180, 0);
            r.setRole(RaverRoles.PEDREIRO);
            r.setPersistenceRequired();
            sl.addFreshEntity(r);
            if (p == null || !p.isCreative()) ctx.getItemInHand().shrink(1);
            return InteractionResult.SUCCESS;
        }
    }

    /** Livro de Casas: abre o catálogo de qualquer lugar. */
    public static class LivroCasas extends Item {
        public LivroCasas(Properties p) {
            super(p);
        }

        @Override
        public net.minecraft.world.InteractionResultHolder<net.minecraft.world.item.ItemStack> use(Level level, Player player, InteractionHand hand) {
            if (player instanceof ServerPlayer sp) Casas.open(sp, true);
            return com.boombox.compat.Results.hold(InteractionResult.SUCCESS, player.getItemInHand(hand));
        }
    }

    public static final Item PEDREIRO_EGG = item("pedreiro_spawn_egg", PedreiroEgg::new, new Item.Properties());
    public static final Item LIVRO_CASAS = item("livro_casas", LivroCasas::new, new Item.Properties().stacksTo(1));

    public static void init() {
        // carrega a classe (registra os itens)
    }

    /** Mensagem curta do pedreiro. */
    static Component say(String msg) {
        return Component.literal("§6<" + Casas.PEDREIRO_NAME + "> §f" + msg);
    }
}
