package com.boombox.client;

import com.boombox.BoomboxItem;
import com.boombox.BoomboxMod;
import com.boombox.Target;
import com.boombox.net.Payloads;
import com.boombox.compat.fabric.ClientPlayNetworking;
import com.boombox.compat.fabric.ClientTickEvents;
import com.boombox.compat.fabric.EntityRendererRegistry;
import com.boombox.compat.fabric.HudElementRegistry;
import com.boombox.compat.fabric.KeyMappingHelper;
import com.boombox.compat.gui.GuiGraphicsExtractor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;
import com.boombox.ModBlocks;
import com.boombox.client.render.BoomboxBlockRenderer;
import com.boombox.client.render.BoomboxItemRenderer;
import com.boombox.client.render.HeldBoomboxLayer;
import com.boombox.compat.fabric.BlockEntityRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;

public class BoomboxClient {
    private static boolean initialized;

    /** Chamado no construtor do mod (só no cliente): liga os eventos do NeoForge. */
    public static void init(IEventBus modBus) {
        // os registros já estão prontos quando o RegisterRenderers chega: é ali que o resto do cliente inicia
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class, e -> {
            BlockEntityRendererRegistry.event = e;
            EntityRendererRegistry.event = e;
            if (!initialized) {
                initialized = true;
                new BoomboxClient().onInitializeClient();
            }
            BlockEntityRendererRegistry.event = null;
            EntityRendererRegistry.event = null;
        });
        modBus.addListener(RegisterKeyMappingsEvent.class, e -> KeyMappingHelper.PENDING.forEach(e::register));
        modBus.addListener(RegisterGuiLayersEvent.class, e -> {
            for (HudElementRegistry.Entry en : HudElementRegistry.PENDING) {
                net.minecraft.client.gui.LayeredDraw.Layer layer = (gg, dt) -> en.element().render(new GuiGraphicsExtractor(gg), dt);
                if (en.first()) e.registerBelowAll(en.id(), layer);
                else e.registerAboveAll(en.id(), layer);
            }
        });
        modBus.addListener(EntityRenderersEvent.AddLayers.class, e -> {
            for (var skin : e.getSkins()) {
                if (e.getSkin(skin) instanceof PlayerRenderer avatar) {
                    avatar.addLayer(new HeldBoomboxLayer(avatar));
                    avatar.addLayer(new com.boombox.client.render.Renderers33.BraceletLayer(avatar));
                }
            }
        });
        modBus.addListener(net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent.class,
                com.boombox.client.render.BoomboxItemRenderer::registerExtensions);
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(ClientTickEvent.Pre.class, e -> ClientTickEvents.START_CLIENT_TICK.forEach(l -> l.onTick(Minecraft.getInstance())));
        bus.addListener(ClientTickEvent.Post.class, e -> ClientTickEvents.END_CLIENT_TICK.forEach(l -> l.onTick(Minecraft.getInstance())));
        bus.addListener(ClientPlayerNetworkEvent.LoggingOut.class, e -> Minecraft.getInstance().execute(() -> {
            ClientBoomboxManager.clear();
            VideoManager.clear();
            SmokeMachines.clear();
            ClientFiles.clear();
        }));
        bus.addListener(ClientPlayerNetworkEvent.LoggingIn.class, e ->
                Tools.ensureReady().exceptionally(ex -> {
                    Tools.chat("§cNão foi possível preparar as ferramentas: " + ex.getMessage());
                    return null;
                }));
        // playlists salvas em .minecraft/resenhacraft_playlists/*.txt são lidas ao iniciar
        modBus.addListener(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent.class, e -> e.enqueueWork(Playlists::load));
        bus.addListener(net.neoforged.neoforge.event.GameShuttingDownEvent.class, e -> ClientBoomboxManager.clear());
    }

    private void onInitializeClient() {
        Client38.register(); // 3.8: mapa da vila, liga, apostas, ranking e a seta
        ClientTickEvents.END_CLIENT_TICK.register(mc -> com.boombox.Watchdog.clientTick(mc.isPaused()));
        BoomboxMod.openScreenHook = pos -> Minecraft.getInstance().setScreen(new BoomboxScreen(Target.block(pos)));
        BoomboxItem.openHeldScreenHook = hand -> Minecraft.getInstance().setScreen(new BoomboxScreen(Target.held(hand)));

        // modelo 3D animado: bloco, item e boombox na mão
        BlockEntityRendererRegistry.register(ModBlocks.BOOMBOX_BE, BoomboxBlockRenderer::new);
        BlockEntityRendererRegistry.register(ModBlocks.RAVE_LED_BE, com.boombox.client.render.RaveLedRenderer::new);
        BlockEntityRendererRegistry.register(ModBlocks.RAVE_SCREEN_BE, com.boombox.client.render.RaveScreenRenderer::new);
        BlockEntityRendererRegistry.register(com.boombox.bar.Blocks40.PAINEL_BE, com.boombox.client.render.PainelRenderer::new); // 4.0: painel de TV
        BlockEntityRendererRegistry.register(ModBlocks.DISCO_BALL_BE, com.boombox.client.render.DiscoBallRenderer::new);
        com.boombox.SmokeMachineBlock.clientTicker = SmokeMachines::tick;
        BarClient.register();
        PartyClient33.register();
        PartyClient34.register();
        SportsClient.register();
        com.boombox.entity.DjLeo.openRequestHook = id -> Minecraft.getInstance().setScreen(new DjRequestScreen(id));
        com.boombox.entity.Raver.openTrucoHook = id -> Minecraft.getInstance().setScreen(new TrucoScreen(id));
        com.boombox.entity.MountedSpeaker.openMenuHook = id -> Minecraft.getInstance().setScreen(new BoomboxScreen(Target.entity(id)));
        EntityRendererRegistry.register(
                com.boombox.entity.ModEntities.MOUNTED_SPEAKER, com.boombox.client.render.MountedSpeakerRenderer::new);
        EntityRendererRegistry.register(
                com.boombox.entity.ModEntities.DJ_LEO, com.boombox.client.render.DjLeoRenderer::new);
        EntityRendererRegistry.register(
                com.boombox.entity.ModEntities.RAVER, com.boombox.client.render.RaverRenderer::new);
        EntityRendererRegistry.register(
                com.boombox.entity.ModEntities.SEU_ZE, com.boombox.client.render.SeuZeRenderer::new);

        ClientPlayNetworking.registerGlobalReceiver(Payloads.BoomboxState.TYPE,
                (payload, ctx) -> ClientBoomboxManager.onState(payload));
        ClientPlayNetworking.registerGlobalReceiver(Payloads.UploadNeeded.TYPE,
                (payload, ctx) -> ClientFiles.onUploadNeeded(payload.sha1()));
        ClientPlayNetworking.registerGlobalReceiver(Payloads.FileReady.TYPE,
                (payload, ctx) -> ClientFiles.onFileReady(payload.sha1()));
        ClientPlayNetworking.registerGlobalReceiver(Payloads.FileChunk.TYPE,
                (payload, ctx) -> ClientFiles.onFileChunk(payload));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            ClientBoomboxManager.tick(mc);
            VideoManager.tick();
            BarClient.tick(mc);
            PartyClient33.tick(mc);
            SportsClient.tick(mc);
            ClientFiles.tick();
            DevAutoTest.tick(mc);
        });
    }
}
