package com.boombox;

import com.boombox.net.Payloads;
import com.boombox.server.ServerBoomboxManager;
import com.boombox.server.ServerFiles;
import com.boombox.compat.fabric.FabricBridge;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.function.Consumer;

@Mod(BoomboxMod.MOD_ID)
public class BoomboxMod {
    public static final String MOD_ID = "resenhacraft";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    /** Preenchido pelo lado cliente: abre a tela da boombox. Nulo em servidor dedicado. */
    public static Consumer<BlockPos> openScreenHook;

    /**
     * Pasta de dados do mod dentro de "base". Desde o Resenha Craft as pastas se chamam resenhacraft*; se ainda existir a
     * pasta antiga (boombox*), ela é renomeada na primeira vez, para não perder músicas, playlists e casas.
     */
    public static java.nio.file.Path dataDir(java.nio.file.Path base, String oldName, String newName) {
        java.nio.file.Path n = base.resolve(newName), o = base.resolve(oldName);
        if (!java.nio.file.Files.exists(n) && java.nio.file.Files.isDirectory(o)) {
            try {
                java.nio.file.Files.move(o, n);
            } catch (java.io.IOException e) {
                LOGGER.warn("Resenha Craft: não deu para renomear {} para {}: {}", o, n, e.toString());
                return o;
            }
        }
        return n;
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    private static boolean registered;

    public BoomboxMod(IEventBus modBus, net.neoforged.fml.ModContainer container) {
        // Registros: no NeoForge todos os registros ficam abertos durante os RegisterEvent; na primeira chamada
        // registramos tudo de uma vez (as classes do mod registram nos inicializadores estáticos, como no Fabric).
        modBus.addListener(RegisterEvent.class, e -> {
            if (registered) return;
            registered = true;
            registerContent();
        });
        FabricBridge.init(modBus);
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
            com.boombox.client.BoomboxClient.init(modBus);
        }
        if (net.neoforged.fml.ModList.get().isLoaded("voicechat")) {
            LOGGER.info("Resenha Craft: Simple Voice Chat encontrado (microfone liberado)");
        }
        registerEvents();
    }

    private static void registerContent() {
        ModBlocks.init();
        com.boombox.entity.ModEntities.init();
        com.boombox.bar.BarBlocks.init();
        com.boombox.bar.Blocks34.init();
        Achievements.registerStats();
        Payloads.register();
        ServerBoomboxManager.registerReceivers();
        com.boombox.server.Features38.register(); // 3.8: mapa da vila, liga, apostas e ranking
        com.boombox.bar.Blocks39.init(); // 3.9: medalha de craque e chinelo
        com.boombox.bar.Blocks40.init(); // 4.0: móveis, painel de TV e controle remoto
        com.boombox.village.CasaItems.init(); // 4.1: ovo do pedreiro e Livro de Casas
        ServerFiles.registerReceivers();

        // aba própria do mod no modo criativo
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, id("speakers"), CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.resenhacraft.speakers"))
                .icon(() -> new ItemStack(ModBlocks.BOOMBOX_ITEM))
                .displayItems((params, output) -> ModBlocks.ALL_ITEMS.forEach(output::accept))
                .build());
        Watchdog.init();
    }

    private static void registerEvents() {
        var bus = NeoForge.EVENT_BUS;
        // 3.10: planta da casa própria: clique no chão marca o terreno (e o segundo clique começa a obra)
        bus.addListener(PlayerInteractEvent.RightClickBlock.class, e -> {
            var player = e.getEntity();
            if (e.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND || com.boombox.village.Casas.plantaModel(player.getItemInHand(e.getHand())) == null) {
                return;
            }
            e.setCanceled(true);
            if (e.getLevel().isClientSide()) {
                e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
                return;
            }
            e.setCancellationResult(com.boombox.village.Casas.useOn(player, e.getHitVec().getBlockPos()));
        });

        // paredão de carro: clique num barco ou carrinho de mina com uma caixa na mão
        bus.addListener(PlayerInteractEvent.EntityInteract.class, e -> {
            var player = e.getEntity();
            var stack = player.getItemInHand(e.getHand());
            var entity = e.getTarget();
            SpeakerType type = BoomboxItem.type(stack);
            if (type == null || !(entity instanceof net.minecraft.world.entity.vehicle.Boat
                    || entity instanceof net.minecraft.world.entity.vehicle.AbstractMinecart)) {
                return;
            }
            e.setCanceled(true);
            e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
            if (e.getLevel() instanceof net.minecraft.server.level.ServerLevel sl) {
                if (com.boombox.entity.MountedSpeaker.fromItem(sl, stack, type, entity) == null) {
                    player.displayClientMessage(Component.literal("Não cabe mais nada nesse veículo"), true);
                    e.setCancellationResult(net.minecraft.world.InteractionResult.FAIL);
                    return;
                }
                if (!player.getAbilities().instabuild) stack.shrink(1);
                player.displayClientMessage(Component.literal("Paredão montado! Clique nele para abrir o menu (agachado para tirar)"), true);
            }
        });

        bus.addListener(RegisterCommandsEvent.class, e -> {
            var dispatcher = e.getDispatcher();
            // /carnaval: chama um trio elétrico na hora, perto de você
            dispatcher.register(net.minecraft.commands.Commands.literal("carnaval").executes(c -> {
                var p = c.getSource().getPlayerOrException();
                boolean ok = com.boombox.entity.Trio.start(p.serverLevel(), p.position());
                if (!ok) c.getSource().sendFailure(Component.literal("Não dá para começar o carnaval aqui: já tem um passando por perto, ou tem jogo de futebol/vôlei do lado."));
                return ok ? 1 : 0;
            }));
            // /aniversario: festa de aniversário de aldeão agora, na vila mais perto
            dispatcher.register(net.minecraft.commands.Commands.literal("aniversario").executes(c -> {
                var p = c.getSource().getPlayerOrException();
                boolean ok = com.boombox.bar.Birthday.start(p.serverLevel(), p);
                if (!ok) c.getSource().sendFailure(Component.literal("Nenhum aldeão por perto (ou já tem uma festa acontecendo)."));
                return ok ? 1 : 0;
            }));
            // /reveillon: solta os fogos de ano novo agora (para testar ou comemorar fora de época)
            dispatcher.register(net.minecraft.commands.Commands.literal("reveillon").executes(c -> {
                var server = c.getSource().getServer();
                server.getPlayerList().broadcastSystemMessage(Component.literal("§e§l✦ FELIZ ANO NOVO! ✦"), false);
                for (int i = 0; i < 12; i++) ServerBoomboxManager.newYearFireworks(server);
                ServerBoomboxManager.newYearGifts(server);
                return 1;
            }));
        });

        bus.addListener(PlayerEvent.PlayerLoggedInEvent.class, e -> {
            if (!(e.getEntity() instanceof net.minecraft.server.level.ServerPlayer p)) return;
            ServerBoomboxManager.sendAllTo(p);
            WorldStats.get(p.server).onJoin(p); // 3.8: esmeraldas de apostas guardadas
            com.boombox.server.CopaVilas.onJoin(p); // 3.9: jogo marcado em outro estádio
        });
        // 3.8: o mundo abriu: apostas de jogos que não acabaram voltam para quem apostou
        bus.addListener(ServerStartedEvent.class, e -> WorldStats.get(e.getServer()).refundOpenBets());
        bus.addListener(PlayerEvent.PlayerLoggedOutEvent.class, e -> {
            if (!(e.getEntity() instanceof net.minecraft.server.level.ServerPlayer p)) return;
            ServerFiles.onDisconnect(p);
            ServerBoomboxManager.onDisconnect(p);
        });
        bus.addListener(ServerTickEvent.Post.class, e -> {
            var server = e.getServer();
            if (server.getTickCount() % 5 == 0) ServerBoomboxManager.tickPlayers(server);
            if (server.getTickCount() % 20 == 0) ServerBoomboxManager.tickDancers(server);
            if (server.getTickCount() % 20 == 0) ServerBoomboxManager.tickShow(server);
            ServerBoomboxManager.tickNewYear(server);
            com.boombox.bar.Birthday.tick(server);
            if (server.getTickCount() % 2400 == 0) com.boombox.entity.Trio.maybeStart(server); // carnaval de vez em quando
            com.boombox.server.CopaVilas.tickServer(server); // 3.9: busca de vilas e provocação do clássico
            com.boombox.server.StreetPelada.tick(server); // 3.9: pelada das crianças na rua
            com.boombox.village.StadiumRepair.tick(server); // 3.9.2: monta o pedaço do estádio que o jogo não montou
            com.boombox.village.Casas.tick(server); // 3.10: pedreiro e obras da casa própria
        });
        bus.addListener(ServerStoppedEvent.class, e -> ServerBoomboxManager.clear());
        bus.addListener(ServerStoppingEvent.class, e -> { com.boombox.server.StreetPelada.clear(); com.boombox.village.StadiumRepair.clear(); }); // 3.9: chinelo não fica na rua
        LOGGER.info("Resenha Craft carregado!");
    }
}
