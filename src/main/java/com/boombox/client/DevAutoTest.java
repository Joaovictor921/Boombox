package com.boombox.client;

import com.boombox.BoomboxMod;
import com.boombox.ModBlocks;
import com.boombox.SpeakerType;
import com.boombox.Target;
import com.boombox.compat.fabric.ClientPlayNetworking;
import com.boombox.net.Payloads;
import com.boombox.village.Casas;
import com.boombox.village.Villages;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/**
 * Teste automático só de desenvolvimento (liga com -Dresenhacraft.autotest=true, ver o run "autotest" no build.gradle):
 * cria um mundo, vai até uma vila, confere o estádio, coloca e toca uma caixa e uma TV, abre o catálogo do pedreiro e
 * começa uma obra. Tira prints em run/screenshots e escreve "AUTOTEST" no log. Fora do teste não faz nada.
 */
public final class DevAutoTest {
    private static int step, wait;
    private static BlockPos speaker, tv, lot;
    private static int polls;

    private DevAutoTest() {}

    public static boolean enabled() {
        return Boolean.getBoolean("resenhacraft.autotest");
    }

    private static void log(String s) {
        BoomboxMod.LOGGER.info("AUTOTEST " + s);
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "autotest_" + name + ".png", mc.getMainRenderTarget(), c -> log("print " + name));
    }

    public static void tick(Minecraft mc) {
        if (!enabled()) return;
        if (wait > 0) {
            wait--;
            return;
        }
        try {
            run(mc);
        } catch (Throwable t) {
            log("FALHOU no passo " + step + ": " + t);
            BoomboxMod.LOGGER.error("AUTOTEST", t);
            step = 99;
        }
    }

    private static void server(Minecraft mc, java.util.function.Consumer<ServerPlayer> job) {
        var srv = mc.getSingleplayerServer();
        if (srv == null || mc.player == null) return;
        srv.execute(() -> {
            try {
                job.accept(srv.getPlayerList().getPlayer(mc.player.getUUID()));
            } catch (Throwable t) {
                log("FALHOU (servidor) no passo " + step + ": " + t);
                BoomboxMod.LOGGER.error("AUTOTEST", t);
            }
        });
    }

    private static void run(Minecraft mc) {
        switch (step) {
            case 0 -> {
                if (!(mc.screen instanceof TitleScreen)) return;
                mc.options.pauseOnLostFocus = false;
                log("criando mundo");
                String name = "autoteste_" + System.currentTimeMillis() / 1000;
                LevelSettings ls = new LevelSettings(name, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(),
                        WorldDataConfiguration.DEFAULT);
                mc.createWorldOpenFlows().createFreshLevel(name, ls, new WorldOptions(424242L, true, false),
                        reg -> reg.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.NORMAL).value().createWorldDimensions(),
                        new TitleScreen());
                step = 1;
            }
            case 1 -> {
                if (mc.player == null || mc.level == null || mc.player.tickCount < 60) return;
                log("mundo aberto");
                server(mc, p -> {
                    ServerLevel sl = p.serverLevel();
                    var villages = sl.registryAccess().lookupOrThrow(Registries.STRUCTURE).get(StructureTags.VILLAGE).orElseThrow();
                    var hit = sl.getChunkSource().getGenerator().findNearestMapStructure(sl, villages, p.blockPosition(), 100, false);
                    if (hit == null) {
                        log("nenhuma vila achada");
                        return;
                    }
                    BlockPos c = hit.getFirst();
                    log("vila em " + c.toShortString() + " (" + hit.getSecond().unwrapKey().map(Object::toString).orElse("?") + ")");
                    p.teleportTo(sl, c.getX() + 0.5, 140, c.getZ() + 0.5, java.util.Set.of(), 0, 60);
                    p.getAbilities().flying = true;
                    p.onUpdateAbilities();
                });
                step = 2;
                wait = 200;
            }
            case 2 -> {
                server(mc, p -> {
                    ServerLevel sl = p.serverLevel();
                    Villages.Info in = Villages.nearest(sl, p.blockPosition());
                    if (in == null) {
                        log("Villages.nearest = null");
                        return;
                    }
                    log("vila " + in.place() + " time " + in.team() + " estadio " + in.stadiumName() + " em "
                            + (in.stadium() == null ? "null" : in.stadium().toShortString()) + " varzea " + (in.varzea() == null ? "null" : in.varzea().toShortString()));
                    var start = sl.structureManager().getStructureWithPieceAt(in.center(),
                            s -> s.is(StructureTags.VILLAGE));
                    if (start.isValid()) {
                        int n = 0;
                        for (var piece : start.getPieces()) {
                            String s = piece.toString();
                            if (s.contains("resenhacraft")) {
                                log("peça do mod: " + s);
                                n++;
                            }
                        }
                        log("peças do mod na vila: " + n + " de " + start.getPieces().size());
                    }
                    BlockPos look = in.stadium() != null ? in.stadium() : in.center();
                    int y = sl.getHeight(Heightmap.Types.MOTION_BLOCKING, look.getX(), look.getZ());
                    p.teleportTo(sl, look.getX() + 0.5, y + 40, look.getZ() - 30.5, java.util.Set.of(), 0, 45);
                });
                step = 3;
                wait = 160;
            }
            case 3 -> {
                shot(mc, "estadio");
                server(mc, p -> {
                    ServerLevel sl = p.serverLevel();
                    Villages.Info in = Villages.nearest(sl, p.blockPosition());
                    BlockPos c = in.center();
                    int y = sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, c.getX() + 6, c.getZ() + 6);
                    BlockPos base = new BlockPos(c.getX() + 6, y, c.getZ() + 6);
                    speaker = base;
                    tv = base.east(3);
                    sl.setBlock(speaker, ModBlocks.BLOCKS.get(SpeakerType.PARTY_LARGE).defaultBlockState().setValue(com.boombox.BoomboxBlock.FACING, Direction.NORTH), 3);
                    sl.setBlock(tv, ModBlocks.BLOCKS.get(SpeakerType.TV_MEDIUM).defaultBlockState().setValue(com.boombox.BoomboxBlock.FACING, Direction.NORTH), 3);
                    p.teleportTo(sl, base.getX() + 2, y + 1.5, base.getZ() - 5.5, java.util.Set.of(), 0, 15);
                    p.getInventory().setItem(0, new net.minecraft.world.item.ItemStack(ModBlocks.BOOMBOX_ITEM));
                    p.getInventory().selected = 0;
                    log("caixa em " + speaker.toShortString() + ", TV em " + tv.toShortString());
                });
                step = 4;
                wait = 60;
            }
            case 4 -> {
                String url = "https://www.youtube.com/watch?v=jNQXAC9IVRw";
                ClientPlayNetworking.send(new Payloads.PlayRequest(Target.block(speaker), url, "Me at the zoo", 19));
                ClientPlayNetworking.send(new Payloads.PlayRequest(Target.block(tv), url, "Me at the zoo", 19));
                log("pedido para tocar enviado");
                step = 5;
                wait = 400;
            }
            case 5 -> {
                // espera as ferramentas (ffmpeg/yt-dlp) baixarem e a música começar (até ~3 min)
                if (ClientBoomboxManager.playingNear(mc, speaker.getCenter(), 4) == null && ++polls < 180) {
                    wait = 20;
                    return;
                }
                var st = ClientBoomboxManager.getBlock(mc, speaker);
                var st2 = ClientBoomboxManager.getBlock(mc, tv);
                log("estado da caixa: " + (st == null ? "null" : "tocando=" + (ClientBoomboxManager.playingNear(mc, speaker.getCenter(), 4) != null)));
                log("estado da TV: " + (st2 == null ? "null" : "video=" + VideoManager.frameFor(st2)));
                shot(mc, "caixa_tv");
                step = 6;
                wait = 100;
            }
            case 6 -> {
                server(mc, p -> {
                    ServerLevel sl = p.serverLevel();
                    Villages.Info in = Villages.nearest(sl, p.blockPosition());
                    var ped = Casas.ensurePedreiro(sl, in);
                    log("pedreiro: " + (ped == null ? "null" : ped.blockPosition().toShortString()));
                    Casas.open(p);
                });
                step = 7;
                wait = 60;
            }
            case 7 -> {
                log("tela aberta: " + (mc.screen == null ? "nenhuma" : mc.screen.getClass().getSimpleName()));
                shot(mc, "catalogo");
                step = 8;
                wait = 20;
            }
            case 8 -> {
                mc.setScreen(null);
                server(mc, p -> {
                    ServerLevel sl = p.serverLevel();
                    Casas.buy(p, "kogtyv_persa_pequena_1\t0");
                    int slot = -1;
                    for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
                        if (Casas.plantaModel(p.getInventory().getItem(i)) != null) slot = i;
                    }
                    if (slot < 0) {
                        log("planta não veio para o inventário");
                        return;
                    }
                    p.setItemInHand(InteractionHand.MAIN_HAND, p.getInventory().getItem(slot).copy());
                    BlockPos c = Villages.nearest(sl, p.blockPosition()).center();
                    int x = c.getX() + 40, z = c.getZ() + 40;
                    lot = new BlockPos(x, sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
                    p.teleportTo(sl, x + 0.5, lot.getY() + 1, z - 10.5, java.util.Set.of(), 0, 20);
                    var r1 = Casas.useOn(p, lot);
                    var r2 = Casas.useOn(p, lot);
                    log("planta: cliques " + r1 + " / " + r2 + "; obras: " + Casas.obrasInfo(sl.getServer()).replace("\n", " | "));
                });
                step = 9;
                wait = 100;
            }
            case 9 -> {
                server(mc, p -> {
                    for (int i = 0; i < 40; i++) Casas.hurry(p.server);
                    log("obras depois de apressar: " + Casas.obrasInfo(p.server).replace("\n", " | "));
                });
                step = 10;
                wait = 600;
            }
            case 10 -> {
                server(mc, p -> {
                    log("obras: " + Casas.obrasInfo(p.server).replace("\n", " | "));
                    p.teleportTo(p.serverLevel(), lot.getX() + 0.5, lot.getY() + 14, lot.getZ() - 16.5, java.util.Set.of(), 0, 30);
                });
                step = 11;
                wait = 80;
            }
            case 11 -> {
                shot(mc, "obra");
                log("FIM");
                step = 99;
            }
            default -> { }
        }
    }
}
