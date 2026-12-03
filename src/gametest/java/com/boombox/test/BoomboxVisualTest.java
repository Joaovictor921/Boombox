package com.boombox.test;

import com.boombox.BoomboxBlockEntity;
import com.boombox.SongData;
import com.boombox.client.ClientBoomboxManager;
import com.boombox.entity.DjLeo;
import com.boombox.entity.ModEntities;
import com.sun.net.httpserver.HttpServer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.world.phys.Vec3;

import java.io.ByteArrayOutputStream;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import java.util.Locale;

/**
 * Teste visual da 2.1: casa de rave do DJ Leo com música tocando de verdade (uma batida eletrônica gerada
 * aqui e servida por um servidor HTTP local), medição do abafamento do som fora da casa e vilas de todos
 * os tipos (cada uma deve ganhar uma casa do DJ Leo).
 * Rodar com: ./gradlew runClientGameTest — as imagens ficam em build/run/clientGameTest/screenshots.
 */
public class BoomboxVisualTest implements FabricClientGameTest {
    private static final int HX = 30, HY = -61, HZ = 0; // canto da casa

    static volatile long lastServerTick = System.currentTimeMillis(), lastClientTick = System.currentTimeMillis();

    /** Reproduz o travamento: mundo normal, campo de uma vila de verdade, copa, vários gols seguidos. */
    private void trava(ClientGameTestContext ctx) {
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(sv -> lastServerTick = System.currentTimeMillis());
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> lastClientTick = System.currentTimeMillis());
        Thread dog = new Thread(() -> {
            boolean dumped = false;
            while (true) {
                try { Thread.sleep(1000); } catch (InterruptedException e) { return; }
                long now = System.currentTimeMillis();
                long ss = now - lastServerTick, cs = now - lastClientTick;
                if ((ss > 6000 || cs > 6000) && !dumped) {
                    dumped = true;
                    System.out.println("[BoomboxTest] TRAVOU servidor parado " + ss + " ms, cliente parado " + cs + " ms");
                    for (var e : Thread.getAllStackTraces().entrySet()) {
                        String n = e.getKey().getName();
                        if (!n.contains("Server thread") && !n.contains("Render thread")) continue;
                        StringBuilder sb = new StringBuilder("[BoomboxTest] pilha " + n + ":\n");
                        for (var f : e.getValue()) sb.append("    at ").append(f).append('\n');
                        System.out.println(sb);
                    }
                }
                if (ss < 2000 && cs < 2000) dumped = false;
            }
        }, "boombox-watchdog");
        dog.setDaemon(true);
        dog.start();
        try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(st -> st.setSeed("3720")).create()) {
            TestServerContext server = sp.getServer();
            server.runCommand("gamerule spawn_monsters false");
            ctx.runOnClient(mc -> mc.options.renderDistance().set(16));
            String at = server.computeOnServer(s -> {
                var sl = s.overworld();
                var hit = sl.getChunkSource().getGenerator().findNearestMapStructure(sl,
                        sl.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE).getOrThrow(net.minecraft.tags.StructureTags.VILLAGE),
                        new BlockPos(-1248, 64, 320), 20, false);
                var chunk = sl.getChunk(hit.getFirst().getX() >> 4, hit.getFirst().getZ() >> 4, net.minecraft.world.level.chunk.status.ChunkStatus.STRUCTURE_STARTS);
                for (var st : chunk.getAllStarts().values()) for (var pc : st.getPieces()) {
                    if (pc instanceof net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece pe && pe.getElement().toString().contains("resenhacraft:varzea")) {
                        var c = pc.getBoundingBox().getCenter();
                        return c.getX() + " " + c.getZ();
                    }
                }
                return null;
            });
            System.out.println("[BoomboxTest] trava campo em " + at);
            String[] xz = at.split(" ");
            server.runCommand("tp @p " + xz[0] + " 200 " + xz[1]);
            server.runCommand("effect give @p slow_falling 30");
            ctx.waitTicks(200);
            ctx.waitTicks(100);
            String setup = server.computeOnServer(s -> {
                var pl = s.getPlayerList().getPlayers().get(0);
                var bs = s.overworld().getEntities(ModEntities.BALL, e -> e.distanceTo(pl) < 300);
                if (bs.isEmpty()) return "sem bola";
                var b = bs.get(0);
                pl.teleportTo(b.getX(), b.getY() + 1, b.getZ());
                b.setup(pl, com.boombox.entity.Sports.CAMPEONATO, "pix", 0xF0D020, 3);
                return "ok " + b.info();
            });
            System.out.println("[BoomboxTest] trava setup: " + setup);
            for (int g = 0; g < 8; g++) {
                long t0 = System.currentTimeMillis();
                ctx.waitTicks(200);
                long dt = System.currentTimeMillis() - t0;
                String st = server.computeOnServer(s -> {
                    var pl = s.getPlayerList().getPlayers().get(0);
                    var bs = s.overworld().getEntities(ModEntities.BALL, e -> e.distanceTo(pl) < 300);
                    if (bs.isEmpty()) return "sem bola";
                    var b = bs.get(0);
                    String r = b.minute() + " " + b.scoreA() + "x" + b.scoreB() + String.format(Locale.ROOT, " tick médio %.1f ms", s.getAverageTickTimeNanos() / 1e6);
                    // gol do pix: a pessoa chuta de perto
                    b.forcePlay();
                    b.loseOwner();
                    Vec3 gl = b.goal(1);
                    Vec3 from = b.teamPoint(0, b.length() - 6, 0);
                    pl.teleportTo(from.x, from.y, from.z);
                    b.setPos(from.x, from.y + 0.3, from.z);
                    b.setDeltaMovement(new Vec3(gl.x - from.x, 0, gl.z - from.z).normalize().scale(1.4).add(0, 0.12, 0));
                    return r;
                });
                System.out.println("[BoomboxTest] trava " + g + " (" + dt + " ms para 200 ticks): " + st);
            }
            ctx.waitTicks(200);
            ctx.runOnClient(mc -> mc.options.renderDistance().set(12));
        }
    }

    /** 3.7.2: num mundo normal, quantas vilas ganharam o campo de futebol. */
    private void vila(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(st -> st.setSeed("3720")).create()) {
            TestServerContext server = sp.getServer();
            for (int seed = 0; seed < 1; seed++) {
                String r = server.computeOnServer(s -> {
                    var sl = s.overworld();
                    java.util.Set<Long> seen = new java.util.HashSet<>();
                    int villages = 0, fields = 0;
                    StringBuilder where = new StringBuilder();
                    for (int gx = -3; gx <= 3; gx++) for (int gz = -3; gz <= 3; gz++) {
                        var hit = sl.getChunkSource().getGenerator().findNearestMapStructure(sl,
                                sl.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE).getOrThrow(net.minecraft.tags.StructureTags.VILLAGE),
                                new BlockPos(gx * 1500, 64, gz * 1500), 20, false);
                        if (hit == null) continue;
                        BlockPos p = hit.getFirst();
                        if (!seen.add(net.minecraft.world.level.ChunkPos.containing(p).pack())) continue;
                        var chunk = sl.getChunk(p.getX() >> 4, p.getZ() >> 4, net.minecraft.world.level.chunk.status.ChunkStatus.STRUCTURE_STARTS);
                        for (var st : chunk.getAllStarts().values()) {
                            if (!st.isValid()) continue;
                            villages++;
                            boolean f = false;
                            double d = 0;
                            for (var pc : st.getPieces()) {
                                if (pc instanceof net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece pe && pe.getElement().toString().contains("resenhacraft:varzea")) {
                                    f = true;
                                    var bb = pc.getBoundingBox();
                                    d = Math.hypot((bb.minX() + bb.maxX()) / 2.0 - p.getX(), (bb.minZ() + bb.maxZ()) / 2.0 - p.getZ());
                                }
                            }
                            if (f) fields++;
                            where.append(String.format(Locale.ROOT, "(%d,%d %s) ", p.getX(), p.getZ(), f ? String.format(Locale.ROOT, "campo a %.0f", d) : "sem campo"));
                        }
                    }
                    return "vilas=" + villages + " com campo=" + fields + " " + where;
                });
                System.out.println("[BoomboxTest] vila: " + r);
            }
        }
    }

    @Override
    public void runTest(ClientGameTestContext ctx) {
        HttpServer http = startBeatServer();
        String url = "http://127.0.0.1:" + http.getAddress().getPort() + "/batida.wav";
        if ("mapa".equals(System.getenv("BOOMBOX_QUICK"))) {
            mapa(ctx);
            return;
        }
        if ("vigia".equals(System.getenv("BOOMBOX_QUICK"))) {
            try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
                TestServerContext server = sp.getServer();
                ctx.waitTicks(40);
                System.out.println("[BoomboxTest] vigia: travando o mundo por 9 s");
                server.runOnServer(s -> {
                    try { Thread.sleep(9000); } catch (InterruptedException e) { }
                });
                ctx.waitTicks(60);
                System.out.println("[BoomboxTest] vigia: pausando o jogo por 9 s (não pode avisar)");
                ctx.runOnClient(mc -> mc.pauseGame(false));
                ctx.waitTicks(200);
                ctx.runOnClient(mc -> mc.gui.setScreen(null));
                ctx.waitTicks(40);
            }
            return;
        }
        if ("trava".equals(System.getenv("BOOMBOX_QUICK"))) {
            trava(ctx);
            return;
        }
        if ("vila".equals(System.getenv("BOOMBOX_QUICK"))) {
            vila(ctx);
            return;
        }
        if ("v40".equals(System.getenv("BOOMBOX_QUICK"))) {
            v40(ctx);
            return;
        }
        if ("natural".equals(System.getenv("BOOMBOX_QUICK"))) {
            natural(ctx);
            return;
        }
        if ("obra".equals(System.getenv("BOOMBOX_QUICK"))) {
            obra310(ctx);
            return;
        }
        if ("v392".equals(System.getenv("BOOMBOX_QUICK"))) {
            v392(ctx);
            return;
        }
        if ("vilas39".equals(System.getenv("BOOMBOX_QUICK"))) {
            vilas39(ctx);
            return;
        }
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            ctx.waitTicks(100);
            TestServerContext server = sp.getServer();
            server.runCommand("time set midnight");
            server.runCommand("weather clear");
            if ("v39".equals(System.getenv("BOOMBOX_QUICK"))) {
                v39(ctx, server);
                return;
            }
            if ("v310".equals(System.getenv("BOOMBOX_QUICK"))) {
                v310(ctx, server);
                return;
            }
            if ("livro".equals(System.getenv("BOOMBOX_QUICK"))) {
                livro(ctx, server);
                return;
            }
            if ("intshots".equals(System.getenv("BOOMBOX_QUICK"))) {
                intShots(ctx, server);
                return;
            }
            if ("refint".equals(System.getenv("BOOMBOX_QUICK"))) {
                refInterior(ctx, server);
                return;
            }
            if ("interior".equals(System.getenv("BOOMBOX_QUICK"))) {
                interior(ctx, server);
                return;
            }
            if ("tvvideo".equals(System.getenv("BOOMBOX_QUICK"))) {
                tvVideo(ctx, server);
                return;
            }
            if ("v41".equals(System.getenv("BOOMBOX_QUICK"))) {
                v41(ctx, server);
                return;
            }
            if ("moveis".equals(System.getenv("BOOMBOX_QUICK"))) {
                moveis40(ctx, server);
                return;
            }
            if ("casas".equals(System.getenv("BOOMBOX_QUICK"))) {
                casas310(ctx, server);
                return;
            }
            if ("vip".equals(System.getenv("BOOMBOX_QUICK"))) {
                vip381(ctx, server);
                return;
            }
            if ("v38".equals(System.getenv("BOOMBOX_QUICK"))) {
                v38(ctx, server);
                return;
            }
            if ("v37".equals(System.getenv("BOOMBOX_QUICK"))) {
                v37(ctx, server);
                return;
            }
            if ("copa".equals(System.getenv("BOOMBOX_QUICK"))) {
                copa(ctx, server);
                return;
            }
            if ("fut".equals(System.getenv("BOOMBOX_QUICK"))) {
                server.runCommand("time set midnight"); // 3.5.3: tem que jogar de noite também
                server.runCommand("forceload add 70 30 150 90");
                look(ctx, server, new Vec3(110.5, -40, 30.5), 0f, 45f);
                ctx.waitTicks(60);
                server.runCommand("place template resenhacraft:varzea 80 -61 40");
                ctx.waitTicks(60);
                String setup = server.computeOnServer(s -> {
                    var bs = s.overworld().getEntities(ModEntities.BALL, e -> true);
                    if (bs.isEmpty()) return "sem bola";
                    var b = bs.get(0);
                    var pl = s.getPlayerList().getPlayers().get(0);
                    b.setup(pl, com.boombox.entity.Sports.CAMPEONATO, "Bonde do Teste", 0xF0D020, 2);
                    long org = s.overworld().getEntities(ModEntities.RAVER, r -> r.role() == com.boombox.entity.RaverRoles.ORG_FUT).size();
                    long jog = s.overworld().getEntities(ModEntities.RAVER, r -> b.teamOf(r) >= 0).size();
                    return "time A=" + b.teamName(0) + " (cor " + Integer.toHexString(b.teamColor(0)) + ") x " + b.teamName(1) + " (cor " + Integer.toHexString(b.teamColor(1))
                            + ") jogador no time=" + b.teamOf(pl) + " posição=" + com.boombox.entity.Sports.POSITIONS[b.positionOf(pl)]
                            + " banco=" + s.overworld().getEntities(ModEntities.RAVER, r -> b.isBenched(r)).stream().map(r -> r.stall).toList()
                            + " organizadores=" + org + " aldeões jogando=" + jog + " " + b.info();
                });
                System.out.println("[BoomboxTest] fut setup: " + setup);
                java.util.Map<Integer, Vec3> last = new java.util.HashMap<>();
                for (int i = 0; i < 45; i++) {
                    ctx.waitTicks(20);
                    String st = server.computeOnServer(s -> {
                        var bs = s.overworld().getEntities(ModEntities.BALL, e -> true);
                        if (bs.isEmpty()) return "sem bola";
                        var b = bs.get(0);
                        var rs = s.overworld().getEntities(ModEntities.RAVER, r -> r.role() == com.boombox.entity.RaverRoles.TEAM_A || r.role() == com.boombox.entity.RaverRoles.TEAM_B);
                        StringBuilder sb = new StringBuilder();
                        int still = 0;
                        for (var r : rs) {
                            Vec3 o = last.put(r.getId(), r.position());
                            double d = o == null ? 0 : o.distanceTo(r.position());
                            if (d < 0.3) still++;
                            sb.append(String.format(Locale.ROOT, "%.1f ", d));
                        }
                        return b.minute() + " " + b.scoreA() + "x" + b.scoreB() + " parada=" + b.restarting() + " tipo=" + b.restartKind()
                                + String.format(Locale.ROOT, " bola=(%.1f,%.1f) altura=%.1f v=%.2f", b.getX(), b.getZ(), b.getY() + 60, b.getDeltaMovement().horizontalDistance())
                                + " parados=" + still + "/" + rs.size() + "";
                    });
                    System.out.println("[BoomboxTest] fut " + i + ": " + st);
                    server.runOnServer(s -> {
                        var bs = s.overworld().getEntities(ModEntities.BALL, e -> true);
                        if (bs.isEmpty() || !bs.get(0).hasGoals()) return;
                        var b = bs.get(0);
                        for (var r : s.overworld().getEntities(ModEntities.RAVER, r -> b.teamOf(r) >= 0)) {
                            double f = b.uFor(b.teamOf(r), r.position()) / b.length();
                            if (r.stall == 12) ZAG_MAX[0] = Math.max(ZAG_MAX[0], f);
                            if (r.stall == 15) ATA_MIN[0] = Math.min(ATA_MIN[0], f);
                        }
                    });
                    if (i == 20) {
                        // a pessoa encosta na bola (gruda no pé), anda um pouco e chuta
                        String pe = server.computeOnServer(s -> {
                            var b = s.overworld().getEntities(ModEntities.BALL, e -> true).get(0);
                            var pl = s.getPlayerList().getPlayers().get(0);
                            b.forcePlay();
                            pl.teleportTo(b.getX(), b.getY(), b.getZ() - 0.3);
                            return "";
                        });
                        ctx.waitTicks(4);
                        String pe2 = server.computeOnServer(s -> {
                            var b = s.overworld().getEntities(ModEntities.BALL, e -> true).get(0);
                            var pl = s.getPlayerList().getPlayers().get(0);
                            boolean grudou = b.owner() == pl;
                            pl.teleportTo(pl.getX() + 1.5, pl.getY(), pl.getZ());
                            return "grudou=" + grudou;
                        });
                        ctx.waitTicks(3);
                        String pe3 = server.computeOnServer(s -> {
                            var b = s.overworld().getEntities(ModEntities.BALL, e -> true).get(0);
                            var pl = s.getPlayerList().getPlayers().get(0);
                            boolean junto = b.owner() == pl && b.distanceTo(pl) < 1.5;
                            b.playerAction(pl, com.boombox.entity.Sports.FUT_SHOOT);
                            return " foi junto=" + junto + " chutou: velocidade=" + String.format(Locale.ROOT, "%.2f", b.getDeltaMovement().horizontalDistance()) + " dono depois=" + (b.owner() != null);
                        });
                        System.out.println("[BoomboxTest] fut bola no pé: " + pe2 + pe3);
                    }
                }
                String zonas = server.computeOnServer(s -> {
                    var b = s.overworld().getEntities(ModEntities.BALL, e -> true).get(0);
                    return String.format(Locale.ROOT, "zagueiro mais avançado=%.2f atacante mais recuado=%.2f (fração do campo)", ZAG_MAX[0], ATA_MIN[0]);
                });
                System.out.println("[BoomboxTest] fut zonas: " + zonas);
                String falta = server.computeOnServer(s -> {
                    var b = s.overworld().getEntities(ModEntities.BALL, e -> true).get(0);
                    var vit = s.overworld().getEntities(ModEntities.RAVER, r -> b.teamOf(r) == 1 && r.stall == 15);
                    if (vit.isEmpty()) return "sem atacante";
                    b.forcePlay();
                    b.foul(1, vit.get(0));
                    return "cobrador = vítima? " + vit.get(0).getUUID().equals(b.restartTaker());
                });
                System.out.println("[BoomboxTest] fut falta: " + falta);
                ctx.waitTicks(140);
                String cobrou = server.computeOnServer(s -> {
                    var b = s.overworld().getEntities(ModEntities.BALL, e -> true).get(0);
                    return "parada=" + b.restartKind() + " (−1 = já cobrou)";
                });
                System.out.println("[BoomboxTest] fut falta cobrada: " + cobrou);
                String goleiro = server.computeOnServer(s -> {
                    var b = s.overworld().getEntities(ModEntities.BALL, e -> true).get(0);
                    var pl = s.getPlayerList().getPlayers().get(0);
                    b.setup(pl, com.boombox.entity.Sports.AMISTOSO, "", 0, 0);
                    b.forcePlay();
                    Vec3 g = b.goal(0);
                    pl.getAbilities().flying = false;
                    pl.onUpdateAbilities();
                    pl.teleportTo(g.x + 1.5, g.y, g.z);
                    // bola chutada no canto, de frente para ele
                    b.setPos(g.x + 12, g.y + 0.3, g.z + 1.8);
                    b.setDeltaMovement(new Vec3(-0.9, 0.05, 0));
                    return "posição=" + com.boombox.entity.Sports.POSITIONS[b.positionOf(pl)];
                });
                String gpos = server.computeOnServer(s -> {
                    var g = s.overworld().getEntities(ModEntities.BALL, e -> true).get(0).goal(0);
                    return String.format(Locale.ROOT, "%.2f %.2f %.2f", g.x + 1.5, g.y, g.z);
                });
                server.runCommand("tp @a " + gpos + " 0 0"); // olhando para o canto (+z)
                ctx.waitTicks(4);
                String voou = server.computeOnServer(s -> {
                    var b = s.overworld().getEntities(ModEntities.BALL, e -> true).get(0);
                    var pl = s.getPlayerList().getPlayers().get(0);
                    b.playerAction(pl, com.boombox.entity.Sports.GK_DIVE, 0f);
                    return "";
                });
                ctx.waitTicks(12);
                String pegou = server.computeOnServer(s -> {
                    var b = s.overworld().getEntities(ModEntities.BALL, e -> true).get(0);
                    var pl = s.getPlayerList().getPlayers().get(0);
                    return "pegou=" + (b.owner() == pl) + " placar " + b.scoreA() + "x" + b.scoreB();
                });
                System.out.println("[BoomboxTest] fut goleiro: " + goleiro + " " + pegou);
                String rede = server.computeOnServer(s -> {
                    var b = s.overworld().getEntities(ModEntities.BALL, e -> true).get(0);
                    var pl = s.getPlayerList().getPlayers().get(0);
                    b.loseOwner();
                    b.forcePlay();
                    Vec3 g = b.goal(1);
                    int antes = b.scoreA();
                    // tira o goleiro do caminho para ver só a rede
                    for (var k : s.overworld().getEntities(ModEntities.RAVER, r -> r.stall == 1 && b.teamOf(r) == 1)) k.teleportTo(g.x, g.y, g.z + 8);
                    b.setPos(g.x - 3.5, g.y + 0.3, g.z + 1.0);
                    b.setDeltaMovement(new Vec3(0.8, 0.02, 0));
                    return "antes=" + antes;
                });
                ctx.waitTicks(10);
                String rede2 = server.computeOnServer(s -> {
                    var b = s.overworld().getEntities(ModEntities.BALL, e -> true).get(0);
                    return rede + " depois=" + b.scoreA() + String.format(Locale.ROOT, " bola parou em u=%.1f (comprimento %.1f)", b.u(b.position()), b.length());
                });
                System.out.println("[BoomboxTest] fut gol na rede funda: " + rede2);
                String dives = server.computeOnServer(s -> "posições: " + s.overworld().getEntities(ModEntities.RAVER, r -> r.role() == com.boombox.entity.RaverRoles.TEAM_A)
                        .stream().map(r -> r.stall + "@" + String.format(Locale.ROOT, "%.0f,%.0f", r.getX(), r.getZ())).toList());
                System.out.println("[BoomboxTest] fut " + dives);
                look(ctx, server, new Vec3(105.5, -57.5, 47.5), 180f, -5f);
                ctx.waitTicks(30);
                ctx.takeScreenshot("fut_placar");
                look(ctx, server, new Vec3(105.5, -42, 76.5), 180f, 45f);
                ctx.waitTicks(30);
                ctx.takeScreenshot("fut_quick");
                return;
            }
            if ("vol".equals(System.getenv("BOOMBOX_QUICK"))) {
                server.runCommand("time set noon");
                server.runCommand("forceload add -60 40 0 100");
                look(ctx, server, new Vec3(-29.5, -55, 80.5), 160f, 30f);
                ctx.waitTicks(60);
                server.runCommand("place template resenhacraft:volei_praia -40 -61 60");
                ctx.waitTicks(60);
                String antes = server.computeOnServer(s -> {
                    var b = s.overworld().getEntities(ModEntities.VOLLEYBALL, e -> true).get(0);
                    long org = s.overworld().getEntities(ModEntities.RAVER, r -> r.role() == com.boombox.entity.RaverRoles.ORG_VOLEI).size();
                    return "quadra=" + b.hasCourt() + " ativo=" + b.active() + " jogadores=" + b.playerCount() + " organizadores=" + org;
                });
                System.out.println("[BoomboxTest] vol antes: " + antes);
                look(ctx, server, new Vec3(-29.5, -55, 72.5), 160f, 30f);
                ctx.waitTicks(20);
                ctx.takeScreenshot("vol_vazia");
                String setup = server.computeOnServer(s -> {
                    var b = s.overworld().getEntities(ModEntities.VOLLEYBALL, e -> true).get(0);
                    var pl = s.getPlayerList().getPlayers().get(0);
                    pl.teleportTo(-35.5, -60, 66.5);
                    b.setup(pl, com.boombox.entity.Sports.CAMPEONATO, "Areia Teste", 0x8E24AA);
                    return b.teamName(0) + " x " + b.teamName(1) + " jogadores=" + b.playerCount() + " lado da pessoa=" + b.sideOf(pl);
                });
                System.out.println("[BoomboxTest] vol setup: " + setup);
                // 3.5.5: o amigo entra na dupla, um terceiro não consegue atropelar o jogo, e o amigo sai
                String amigoVol = server.computeOnServer(s -> {
                    var b = s.overworld().getEntities(ModEntities.VOLLEYBALL, e -> true).get(0);
                    var amigo = net.fabricmc.fabric.api.entity.FakePlayer.get(s.overworld(), new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "Amigo"));
                    var intruso = net.fabricmc.fabric.api.entity.FakePlayer.get(s.overworld(), new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "Intruso"));
                    b.setup(amigo, com.boombox.entity.Sports.JUNTAR, "", 0);
                    String entrou = "entrou: lado do amigo=" + b.sideOf(amigo) + " pessoas=" + b.humanCount() + " aldeões=" + b.playerCount();
                    b.setup(intruso, com.boombox.entity.Sports.AMISTOSO, "", 0);
                    String intr = " | intruso tentou amistoso: time ainda=" + b.teamName(0) + " pessoas=" + b.humanCount();
                    b.leave(amigo);
                    return entrou + intr + " | amigo saiu: ativo=" + b.active() + " pessoas=" + b.humanCount() + " aldeões=" + b.playerCount();
                });
                System.out.println("[BoomboxTest] vol amigo: " + amigoVol);
                // 3.5.1: aldeão e zumbi dentro da quadra, carnaval do lado e pedido de música ao organizador
                server.runCommand("summon minecraft:villager -32.5 -60 64.5");
                server.runCommand("summon minecraft:zombie -27.5 -60 68.5");
                ctx.waitTicks(30);
                String guard = server.computeOnServer(s -> {
                    var b = s.overworld().getEntities(ModEntities.VOLLEYBALL, e -> true).get(0);
                    long dentro = s.overworld().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, new net.minecraft.world.phys.AABB(-60, -70, 40, 0, -40, 100),
                            m -> b.inArea(m.position(), 0) && !(m instanceof com.boombox.entity.Raver)).size();
                    long zumbis = s.overworld().getEntitiesOfClass(net.minecraft.world.entity.monster.zombie.Zombie.class, new net.minecraft.world.phys.AABB(-60, -70, 40, 0, -40, 100)).size();
                    boolean carnaval = com.boombox.entity.Trio.start(s.overworld(), new Vec3(-30, -60, 66));
                    var org = s.overworld().getEntities(ModEntities.RAVER, r -> r.role() == com.boombox.entity.RaverRoles.ORG_VOLEI).get(0);
                    boolean musica = com.boombox.server.ServerBoomboxManager.playNearest(s.overworld(), org.position(),
                            new com.boombox.QueueItem("https://www.youtube.com/watch?v=jNQXAC9IVRw", "Pedido de teste", 19));
                    return "de fora ainda dentro=" + dentro + " zumbis=" + zumbis + " carnaval começou do lado=" + carnaval + " música tocou=" + musica;
                });
                System.out.println("[BoomboxTest] vol 3.5.1: " + guard);
                for (int i = 0; i < 30; i++) {
                    ctx.waitTicks(20);
                    String st = server.computeOnServer(s -> {
                        var b = s.overworld().getEntities(ModEntities.VOLLEYBALL, e -> true).get(0);
                        var pl = s.getPlayerList().getPlayers().get(0);
                        // a pessoa tenta uma manchete quando a bola chega perto
                        if (b.distanceTo(pl) < 3) {
                            b.playerAction(pl, com.boombox.entity.Sports.VOL_SPIKE, 0.8f);
                            b.playerAction(pl, com.boombox.entity.Sports.VOL_SPIKE, 0.8f); // clique repetido: tem que ser ignorado
                        }
                        return b.debug() + " placar " + b.score(0) + "x" + b.score(1) + " " + b.info();
                    });
                    System.out.println("[BoomboxTest] vol " + i + ": " + st);
                }
                look(ctx, server, new Vec3(-29.5, -55, 72.5), 160f, 30f);
                ctx.waitTicks(10);
                ctx.takeScreenshot("vol_jogo");
                String corte = server.computeOnServer(s -> {
                    var b = s.overworld().getEntities(ModEntities.VOLLEYBALL, e -> true).get(0);
                    var pl = s.getPlayerList().getPlayers().get(0);
                    b.forTestRally(pl);
                    b.playerAction(pl, com.boombox.entity.Sports.VOL_SPIKE, 0.9f);
                    Vec3 v1 = b.getDeltaMovement();
                    b.playerAction(pl, com.boombox.entity.Sports.VOL_SPIKE, 0.9f);
                    return String.format(Locale.ROOT, "velocidade depois do corte=%.2f (para baixo %.2f) placar %dx%d %s", v1.horizontalDistance(), v1.y, b.score(0), b.score(1), b.debug());
                });
                System.out.println("[BoomboxTest] vol corte: " + corte);
                ctx.waitTicks(25);
                System.out.println("[BoomboxTest] vol corte depois: " + server.computeOnServer(s -> {
                    var b = s.overworld().getEntities(ModEntities.VOLLEYBALL, e -> true).get(0);
                    return b.debug() + " placar " + b.score(0) + "x" + b.score(1);
                }));
                // 3.5.2: sair do campeonato de vôlei e de um amistoso de futebol
                String sairVol = server.computeOnServer(s -> {
                    var b = s.overworld().getEntities(ModEntities.VOLLEYBALL, e -> true).get(0);
                    var pl = s.getPlayerList().getPlayers().get(0);
                    com.boombox.entity.Sports.action(pl, com.boombox.entity.Sports.LEAVE);
                    return "ativo=" + b.active() + " jogadores=" + b.playerCount() + " lado da pessoa=" + b.sideOf(pl) + " " + b.info();
                });
                System.out.println("[BoomboxTest] vol saiu: " + sairVol);
                server.runCommand("place template resenhacraft:varzea_small -40 -61 0");
                ctx.waitTicks(80);
                String sairFut = server.computeOnServer(s -> {
                    var b = s.overworld().getEntities(ModEntities.BALL, e -> true).get(0);
                    var pl = s.getPlayerList().getPlayers().get(0);
                    b.setup(pl, com.boombox.entity.Sports.CAMPEONATO, "Desistentes FC", 0x2E8B3A);
                    String antes2 = "antes: time=" + b.teamOf(pl) + " modo=" + b.mode() + " " + b.teamName(0);
                    // 3.5.5: amigo entra de goleiro no mesmo time
                    var amigo = net.fabricmc.fabric.api.entity.FakePlayer.get(s.overworld(), new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "Amigo"));
                    var intruso = net.fabricmc.fabric.api.entity.FakePlayer.get(s.overworld(), new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "Intruso"));
                    int benchAntes = b.benchedCount();
                    b.setup(amigo, com.boombox.entity.Sports.JUNTAR, "", 0, 0);
                    String amigoFut = " | amigo: time=" + b.teamOf(amigo) + " posição=" + com.boombox.entity.Sports.POSITIONS[b.positionOf(amigo)]
                            + " banco " + benchAntes + "->" + b.benchedCount();
                    b.setup(intruso, com.boombox.entity.Sports.AMISTOSO, "", 0, 6);
                    amigoFut += " | intruso: modo=" + b.mode() + " time=" + b.teamName(0) + " intruso no jogo=" + b.teamOf(intruso);
                    b.leave(amigo);
                    amigoFut += " | amigo saiu: banco=" + b.benchedCount() + " modo=" + b.mode();
                    System.out.println("[BoomboxTest] fut amigo:" + amigoFut);
                    com.boombox.entity.Sports.action(pl, com.boombox.entity.Sports.LEAVE);
                    return antes2 + " | depois: time=" + b.teamOf(pl) + " modo=" + b.mode() + " " + b.teamName(0) + " x " + b.teamName(1);
                });
                System.out.println("[BoomboxTest] fut saiu: " + sairFut);
                return;
            }
            if (System.getenv("BOOMBOX_QUICK") != null) {
                server.runCommand("place template resenhacraft:djleo_house " + HX + " " + HY + " " + HZ);
                ctx.waitTicks(40);
                look(ctx, server, new Vec3(HX + 21.5, HY + 6.5, HZ + 25.5), -130f, 32f);
                ctx.waitTicks(40);
                ctx.takeScreenshot("area_vip");
                server.runCommand("time set noon");
                server.runCommand("place template resenhacraft:volei_praia -40 -61 60");
                server.runCommand("place template resenhacraft:casa_piscina -40 -61 90");
                look(ctx, server, new Vec3(-29.5, -55, 80.5), 160f, 30f);
                for (int i = 0; i < 30; i++) {
                    ctx.waitTicks(20);
                    String st = server.computeOnServer(s -> {
                        var b = s.overworld().getEntities(ModEntities.VOLLEYBALL, e -> true);
                        var f = s.overworld().getEntities(ModEntities.POOL_FLOAT, e -> true);
                        return (b.isEmpty() ? "sem bola" : b.get(0).debug() + " placar " + b.get(0).score(0) + "x" + b.get(0).score(1))
                                + " | boias " + f.stream().map(x -> x.debug()).toList();
                    });
                    System.out.println("[BoomboxTest] quick " + i + ": " + st);
                }
                return;
            }
            server.runCommand("gamemode creative @a");
            ctx.runOnClient(mc -> {
                mc.options.chatVisibility().set(ChatVisiblity.HIDDEN);
                mc.options.fov().set(70);
                if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
            });

            // ---- casa do DJ Leo com a batida tocando em todas as caixas dela
            server.runCommand("place template resenhacraft:djleo_house " + HX + " " + HY + " " + HZ);
            ctx.waitTicks(60);
            int speakers = server.computeOnServer(s -> {
                var level = s.overworld();
                SongData song = SongData.EMPTY.withSong(url, "Batida de teste", 120, System.currentTimeMillis() + 1500);
                int n = 0;
                for (BlockPos p : BlockPos.betweenClosed(HX, HY, HZ, HX + 33, HY + 11, HZ + 16)) {
                    if (level.getBlockEntity(p) instanceof BoomboxBlockEntity be) {
                        be.setSong(song);
                        n++;
                    }
                }
                return n;
            });
            System.out.println("[BoomboxTest] caixas na casa: " + speakers);
            look(ctx, server, new Vec3(HX + 4.5, HY + 1, HZ + 7.5), -90f, 0f);
            int waited = ctx.waitFor((Minecraft mc) -> mc.player != null
                    && ClientBoomboxManager.playingNear(mc, mc.player.position(), 40) != null, 20 * 600);
            System.out.println("[BoomboxTest] música começou depois de " + waited + " ticks");
            ctx.waitTicks(60);
            ctx.takeScreenshot("rave_entrance");
            look(ctx, server, new Vec3(HX + 12.5, HY + 2.5, HZ + 2.5), -65f, 2f);
            ctx.waitTicks(30);
            ctx.takeScreenshot("rave_floor");
            look(ctx, server, new Vec3(HX + 20.5, HY + 2.2, HZ + 7.5), -90f, -8f);
            ctx.waitTicks(30);
            ctx.takeScreenshot("rave_stage");
            look(ctx, server, new Vec3(HX + 23.5, HY + 1, HZ + 12.5), -120f, -5f);
            ctx.waitTicks(17);
            ctx.takeScreenshot("rave_side");
            look(ctx, server, new Vec3(HX + 10.5, HY + 1.2, HZ + 7.5), -90f, -14f);
            ctx.waitTicks(60);
            ctx.takeScreenshot("rave_fumaca_globo");

            // ---- tremor da câmera: colado numa caixa vs. longe (maior valor em 3 segundos)
            for (Object[] spot : new Object[][]{{"colado na caixa", new Vec3(HX + 16.5, HY + 1, HZ + 2.6)},
                    {"meio da pista", new Vec3(HX + 12.5, HY + 1, HZ + 7.5)}, {"lá fora", new Vec3(HX - 12.5, HY + 1, HZ + 7.5)}}) {
                look(ctx, server, (Vec3) spot[1], 180f, 0f);
                float[] max = {0};
                for (int i = 0; i < 60; i++) {
                    ctx.runOnClient(mc -> max[0] = Math.max(max[0], ClientBoomboxManager.cameraShake(mc)));
                    ctx.waitTicks(1);
                }
                System.out.println("[BoomboxTest] tremor " + spot[0] + ": " + String.format(Locale.ROOT, "%.2f", max[0]));
            }

            // ---- abafamento: quanto passa pelas paredes, de dentro e de fora
            Vec3 src = new Vec3(HX + 31.5, HY + 2.4, HZ + 7.5);   // paredão do fundo
            Vec3 side = new Vec3(HX + 16.5, HY + 1.4, HZ + 1.5);  // caixa da lateral
            String occ = ctx.computeOnClient(mc -> {
                StringBuilder b = new StringBuilder();
                Object[][] ears = {
                        {"pista", new Vec3(HX + 14.5, HY + 2.6, HZ + 7.5)},
                        {"colado na parede de fora", new Vec3(HX + 16.5, HY + 2.6, HZ - 1.5)},
                        {"12 blocos fora", new Vec3(HX + 16.5, HY + 2.6, HZ - 12.5)},
                        {"porta (fora)", new Vec3(HX - 2.5, HY + 2.6, HZ + 7.5)}};
                for (Object[] e : ears) {
                    Vec3 ear = (Vec3) e[1];
                    float o1 = ClientBoomboxManager.occlusion(mc, src, ear), o2 = ClientBoomboxManager.occlusion(mc, side, ear);
                    b.append(String.format(Locale.ROOT, "%s: fundo=%.2f (volume x%.2f) lateral=%.2f (x%.2f); ", e[0],
                            o1, ClientBoomboxManager.occlusionGain(o1), o2, ClientBoomboxManager.occlusionGain(o2)));
                }
                return b.toString();
            });
            System.out.println("[BoomboxTest] abafamento: " + occ);
            String dancers = server.computeOnServer(s -> {
                var level = s.overworld();
                long ravers = level.getEntities(ModEntities.RAVER, e -> true).size();
                long leos = level.getEntities(ModEntities.DJ_LEO, e -> true).size();
                return "aldeões festeiros=" + ravers + " djleo=" + leos;
            });
            System.out.println("[BoomboxTest] " + dancers);

            // ---- luz: nenhum lugar do chão da casa pode ficar com luz 0 (é onde monstros nascem)
            String light = server.computeOnServer(s -> {
                var level = s.overworld();
                int min = 99, dark = 0, total = 0;
                for (BlockPos p : BlockPos.betweenClosed(HX + 2, HY + 1, HZ + 1, HX + 31, HY + 1, HZ + 14)) {
                    if (!level.getBlockState(p).isAir() || !level.getBlockState(p.below()).isSolidRender()) continue;
                    int l = level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, p);
                    min = Math.min(min, l);
                    total++;
                    if (l == 0) dark++;
                }
                return "luz mínima no chão=" + min + ", lugares escuros=" + dark + " de " + total;
            });
            System.out.println("[BoomboxTest] " + light);

            // ---- pedir música pro DJ Leo com uma barra de ouro
            var djPos = server.computeOnServer(s -> s.overworld().getEntities(ModEntities.DJ_LEO, e -> true).get(0).position());
            look(ctx, server, djPos.add(-3, 0, 0), -90f, 0f);
            server.runCommand("item replace entity @p weapon.mainhand with minecraft:gold_ingot 3");
            ctx.waitTicks(10);
            int djId = server.computeOnServer(s -> s.overworld().getEntities(ModEntities.DJ_LEO, e -> true).get(0).getId());
            String reqUrl = url + "?pedido=1";
            ctx.runOnClient(mc -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(
                    new com.boombox.net.Payloads.DjRequest(djId, reqUrl, "Pedido de teste", 120)));
            ctx.waitTicks(20);
            String req = server.computeOnServer(s -> {
                var level = s.overworld();
                int gold = s.getPlayerList().getPlayers().get(0).getMainHandItem().getCount();
                int playing = 0;
                for (BlockPos p : BlockPos.betweenClosed(HX, HY, HZ, HX + 33, HY + 11, HZ + 16)) {
                    if (level.getBlockEntity(p) instanceof BoomboxBlockEntity be && be.song().url().equals(reqUrl)) playing++;
                }
                return "ouro na mão=" + gold + " (era 3), caixas tocando o pedido=" + playing;
            });
            System.out.println("[BoomboxTest] pedido pro DJ Leo: " + req);

            // ---- telão com o vídeo de verdade (YouTube) em todas as caixas da casa
            String yt = "https://www.youtube.com/watch?v=jNQXAC9IVRw";
            server.runOnServer(s -> {
                var level = s.overworld();
                SongData song = SongData.EMPTY.withSong(yt, "Me at the zoo", 19, System.currentTimeMillis() + 3000);
                for (BlockPos p : BlockPos.betweenClosed(HX, HY, HZ, HX + 33, HY + 11, HZ + 16)) {
                    if (level.getBlockEntity(p) instanceof BoomboxBlockEntity be) be.setSong(song);
                }
            });
            look(ctx, server, new Vec3(HX + 16.5, HY + 2.6, HZ + 7.5), -90f, -6f);
            int vt = -1;
            try {
                vt = ctx.waitFor((Minecraft mc) -> com.boombox.client.VideoManager.anyFrame(), 20 * 90);
            } catch (AssertionError e) {
                System.out.println("[BoomboxTest] telão: o YouTube não respondeu a tempo (internet), seguindo o teste");
            }
            System.out.println("[BoomboxTest] telão mostrou vídeo depois de " + vt + " ticks");
            ctx.waitTicks(60);
            ctx.takeScreenshot("telao_video");

            // ---- bar do Seu Zé: a caixinha tem que começar sozinha com uma música da playlist do bar
            server.runCommand("place template resenhacraft:ze_bar 30 -61 40");
            look(ctx, server, new Vec3(33.5, -60, 44.5), -90f, 4f);
            BlockPos barSpeaker = new BlockPos(40, -59, 42);
            int bw = server.waitFor(s -> s.overworld().getBlockEntity(barSpeaker) instanceof BoomboxBlockEntity be && be.song().hasSong(), 20 * 180);
            String barSong = server.computeOnServer(s -> s.overworld().getBlockEntity(barSpeaker) instanceof BoomboxBlockEntity be
                    ? be.song().title() + " | fila=" + be.song().queue().stream().map(q -> q.title()).toList() : "sem caixa");
            System.out.println("[BoomboxTest] bar do Seu Zé tocou depois de " + bw + " ticks: " + barSong);
            ctx.waitTicks(200);
            ctx.takeScreenshot("ze_bar_inside");
            server.runCommand("time set noon");
            look(ctx, server, new Vec3(22.5, -57, 35.5), -60f, 15f);
            ctx.waitTicks(20);
            ctx.takeScreenshot("ze_bar_outside");

            // ---- 3.0: Seu Zé vende cerveja por uma esmeralda; beber deixa tonto e dá conquista
            String ze = server.computeOnServer(s -> {
                var level = s.overworld();
                var pl = s.getPlayerList().getPlayers().get(0);
                var zes = level.getEntities(ModEntities.SEU_ZE, e -> true);
                if (zes.isEmpty()) return "sem Seu Zé";
                var z = zes.get(0);
                pl.teleportTo(z.getX() - 2, z.getY(), z.getZ());
                pl.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD));
                ((com.boombox.entity.SeuZe) z).order(pl, 0, 0); // compra uma cerveja pelo cardápio
                int slot = -1;
                for (int i = 0; i < pl.getInventory().getContainerSize(); i++) if (pl.getInventory().getItem(i).is(com.boombox.ModBlocks.BEER)) slot = i;
                if (slot < 0) return "Seu Zé não deu a cerveja";
                var beer = pl.getInventory().getItem(slot);
                beer.finishUsingItem(level, pl);
                boolean tonto = pl.hasEffect(net.minecraft.world.effect.MobEffects.NAUSEA);
                return "cerveja comprada, tonto=" + tonto + ", fregueses jogando truco="
                        + level.getEntities(ModEntities.RAVER, e -> e.playingCards()).size();
            });
            System.out.println("[BoomboxTest] bar 3.0: " + ze);
            look(ctx, server, new Vec3(33.5, -59.5, 44.5), -90f, 10f);
            ctx.waitTicks(30);
            ctx.takeScreenshot("ze_bar_seuze");

            // ---- truco: uma partida inteira jogada no automático tem que terminar
            String truco = ctx.computeOnClient(mc -> {
                int games = 0, wins = 0;
                for (int g = 0; g < 20; g++) {
                    com.boombox.client.TrucoGame t = new com.boombox.client.TrucoGame();
                    int steps = 0;
                    while (t.phase != com.boombox.client.TrucoGame.Phase.GAME_OVER && steps++ < 5000) {
                        switch (t.phase) {
                            case PLAYER_TURN -> { if (steps % 7 == 0) t.playerRaises(); else t.playerPlays(0); }
                            case PLAYER_ANSWER -> t.playerAnswers(steps % 3);
                            default -> t.botStep();
                        }
                    }
                    if (t.phase == com.boombox.client.TrucoGame.Phase.GAME_OVER) games++;
                    if (t.playerWon()) wins++;
                }
                return games + " de 20 partidas terminaram (você ganhou " + wins + ")";
            });
            System.out.println("[BoomboxTest] truco: " + truco);
            int raverId = server.computeOnServer(s -> s.overworld().getEntities(ModEntities.RAVER, e -> e.playingCards()).get(0).getId());
            ctx.runOnClient(mc -> mc.gui.setScreen(new com.boombox.client.TrucoScreen(raverId)));
            ctx.waitTicks(30);
            ctx.takeScreenshot("truco");
            ctx.runOnClient(mc -> mc.gui.setScreen(null));

            // ---- de dia a balada fecha: DJ Leo dorme e as caixas param
            ctx.waitTicks(80);
            String day = server.computeOnServer(s -> {
                var level = s.overworld();
                var dj = level.getEntities(ModEntities.DJ_LEO, e -> e.getZ() < 30).get(0);
                int playing = 0;
                for (BlockPos p : BlockPos.betweenClosed(HX, HY, HZ, HX + 33, HY + 11, HZ + 16)) {
                    if (level.getBlockEntity(p) instanceof BoomboxBlockEntity be && be.song().hasSong()) playing++;
                }
                return "DJ dormindo=" + dj.sleepingDay() + " nome=" + dj.getCustomName().getString() + " caixas tocando=" + playing;
            });
            System.out.println("[BoomboxTest] de dia: " + day);
            look(ctx, server, new Vec3(HX + 24.5, HY + 2.6, HZ + 7.5), -90f, 15f);
            ctx.waitTicks(20);
            ctx.takeScreenshot("djleo_dormindo");

            // ---- paredão no barco, tocando
            server.runCommand("summon minecraft:oak_boat 10 -60 -12");
            ctx.waitTicks(10);
            String boat = server.computeOnServer(s -> {
                var level = s.overworld();
                var b = level.getEntitiesOfClass(net.minecraft.world.entity.vehicle.boat.AbstractBoat.class,
                        new net.minecraft.world.phys.AABB(new BlockPos(10, -60, -12)).inflate(4)).get(0);
                var ms = com.boombox.entity.MountedSpeaker.fromItem(level,
                        new net.minecraft.world.item.ItemStack(com.boombox.ModBlocks.ITEMS.get(com.boombox.SpeakerType.PARTY_LARGE)),
                        com.boombox.SpeakerType.PARTY_LARGE, b);
                if (ms == null) return "não montou";
                ms.setSong(SongData.EMPTY.withSong(url, "Paredão de teste", 120, System.currentTimeMillis() + 1500));
                return "montado no barco: " + ms.isPassenger();
            });
            System.out.println("[BoomboxTest] paredão: " + boat);
            look(ctx, server, new Vec3(7.5, -59, -15.5), -40f, 12f);
            int bt = ctx.waitFor((Minecraft mc) -> ClientBoomboxManager.playingNear(mc, new Vec3(10, -59, -12), 6) != null, 20 * 60);
            System.out.println("[BoomboxTest] paredão tocando depois de " + bt + " ticks");
            ctx.waitTicks(30);
            ctx.takeScreenshot("paredao_barco");

            // ---- conquistas ganhas no caminho
            String adv = server.computeOnServer(s -> {
                var pl = s.getPlayerList().getPlayers().get(0);
                StringBuilder b = new StringBuilder();
                for (String n : new String[]{"pediu_musica", "colado_no_paredao", "bebeu_no_bar", "ganhou_no_truco"}) {
                    var h = s.getAdvancements().get(com.boombox.BoomboxMod.id(n));
                    b.append(n).append('=').append(h != null && pl.getAdvancements().getOrStartProgress(h).isDone()).append(' ');
                }
                return b.toString();
            });
            System.out.println("[BoomboxTest] conquistas: " + adv);

            // ======================= 3.1 =======================
            // fiado: pendura duas coisas, vê na lousa, paga
            String fiado = server.computeOnServer(s -> {
                var level = s.overworld();
                var pl = s.getPlayerList().getPlayers().get(0);
                var zeh = (com.boombox.entity.SeuZe) level.getEntities(ModEntities.SEU_ZE, e -> true).get(0);
                pl.teleportTo(zeh.getX() - 2, zeh.getY(), zeh.getZ());
                pl.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                zeh.order(pl, 2, 1);
                zeh.order(pl, 1, 1);
                String depois = zeh.debtsForDisplay().toString();
                var table = level.getBlockEntity(new BlockPos(33, -60, 42)) instanceof com.boombox.bar.PlasticTableBlockEntity t
                        ? t.items.stream().filter(i -> !i.isEmpty()).count() : -1;
                return "fiado na lousa=" + depois + " coisas na mesa=" + table;
            });
            System.out.println("[BoomboxTest] 3.1 bar: " + fiado);
            server.runCommand("time set midnight");
            look(ctx, server, new Vec3(35.5, -59.4, 47.5), -120f, 8f);
            ctx.waitTicks(40);
            ctx.takeScreenshot("bar31_dentro");
            look(ctx, server, new Vec3(39.5, -59.4, 43.0), -60f, -2f);
            ctx.waitTicks(20);
            ctx.takeScreenshot("bar31_lousa");
            look(ctx, server, new Vec3(36.5, -59.4, 46.0), 0f, 10f);
            ctx.waitTicks(20);
            ctx.takeScreenshot("bar31_tv");
            // sentar na cadeira
            String sit = server.computeOnServer(s -> {
                var pl = s.getPlayerList().getPlayers().get(0);
                com.boombox.entity.Seat.sit(s.overworld(), new BlockPos(32, -60, 42), pl, 0.45, net.minecraft.core.Direction.EAST);
                return "sentado=" + pl.isPassenger();
            });
            System.out.println("[BoomboxTest] cadeira: " + sit);
            ctx.waitTicks(10);
            ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
            ctx.waitTicks(20);
            ctx.takeScreenshot("bar31_sentado");
            ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
            server.runOnServer(s -> s.getPlayerList().getPlayers().get(0).stopRiding());
            // ---- 3.3: sinuca com câmera na mesa e regras de bola 8 (parte 0 em 38,-60,46)
            BlockPos mesa = new BlockPos(38, -60, 46);
            look(ctx, server, new Vec3(39.2, -60, 46.6), 90f, 25f);
            server.runOnServer(s -> {
                var pl = s.getPlayerList().getPlayers().get(0);
                pl.getAbilities().flying = false;
                pl.onUpdateAbilities();
            });
            ctx.waitTicks(10);
            ctx.runOnClient(mc -> com.boombox.client.PoolClient.click(mesa));
            ctx.waitTicks(30);
            ctx.takeScreenshot("sinuca_camera");
            String mira = ctx.computeOnClient(mc -> String.format(Locale.ROOT, "modo=%b ângulo=%.2f",
                    com.boombox.client.PoolClient.active(), com.boombox.client.PoolClient.aimAngle(mesa)));
            // saída forte em direção ao triângulo (pelo servidor, como se o jogador tacasse)
            server.runOnServer(s -> {
                var pl = s.getPlayerList().getPlayers().get(0);
                if (s.overworld().getBlockEntity(mesa) instanceof com.boombox.bar.SinucaBlockEntity be) be.playerShot(pl, 0.0, 1.0);
            });
            ctx.waitTicks(12);
            ctx.takeScreenshot("sinuca_vista_cima");
            ctx.waitTicks(260);
            String sinuca = server.computeOnServer(s -> {
                if (!(s.overworld().getBlockEntity(mesa) instanceof com.boombox.bar.SinucaBlockEntity be)) return "sem mesa";
                int in = 0;
                for (int i = 1; i < com.boombox.bar.SinucaBlockEntity.N; i++) if (be.in[i]) in++;
                return "andando=" + be.moving + " encaçapadas=" + in + " grupos=" + be.group[0] + "/" + be.group[1]
                        + " vez=" + be.turnName() + " jogadores=" + be.names[0] + "/" + be.names[1] + " msg=" + be.message;
            });
            System.out.println("[BoomboxTest] sinuca 3.3: " + mira + " | " + sinuca);
            ctx.takeScreenshot("sinuca_depois");
            // regra: tocar primeiro na bola do outro é falta (testa direto na lógica, mirando na bola mais perto)
            String regra = server.computeOnServer(s -> {
                if (!(s.overworld().getBlockEntity(mesa) instanceof com.boombox.bar.SinucaBlockEntity be)) return "";
                be.rack();
                be.names[0] = "Player0"; be.names[1] = "Outro"; be.breakShot = false; be.group[0] = 1; be.group[1] = 2;
                // tira todas as bolas do caminho menos a 9 (listrada, do outro) bem na frente da branca
                for (int i = 1; i < com.boombox.bar.SinucaBlockEntity.N; i++) { be.in[i] = i != 9; }
                be.in[1] = false; be.x[1] = 2.6; be.z[1] = 1.7;
                be.x[9] = be.x[0] + 0.5; be.z[9] = be.z[0];
                be.shoot(0.0, 0.3);
                return "";
            });
            ctx.waitTicks(200);
            String falta = server.computeOnServer(s -> s.overworld().getBlockEntity(mesa) instanceof com.boombox.bar.SinucaBlockEntity be
                    ? "vez=" + be.turnName() + " msg=" + be.message : "");
            System.out.println("[BoomboxTest] sinuca falta: " + falta);
            ctx.runOnClient(mc -> com.boombox.client.PoolClient.stop());
            server.runOnServer(s -> {
                if (s.overworld().getBlockEntity(mesa) instanceof com.boombox.bar.SinucaBlockEntity be) be.rack();
            });

            // churrasqueira (42,-60,49): espetinho, linguiça e pão de alho
            String churras = server.computeOnServer(s -> {
                if (!(s.overworld().getBlockEntity(new BlockPos(42, -60, 49)) instanceof com.boombox.bar.GrillBlockEntity g)) return "sem churrasqueira";
                g.put(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BEEF));
                g.put(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.PORKCHOP));
                g.put(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD));
                return "assando=" + g.isCooking();
            });
            look(ctx, server, new Vec3(40.6, -58.4, 47.2), -45f, 35f);
            ctx.waitTicks(30);
            ctx.takeScreenshot("churrasco");
            ctx.waitTicks(com.boombox.bar.GrillBlockEntity.COOK_TICKS);
            String pronto = server.computeOnServer(s -> {
                var g = (com.boombox.bar.GrillBlockEntity) s.overworld().getBlockEntity(new BlockPos(42, -60, 49));
                return g.items.stream().filter(i -> !i.isEmpty()).map(i -> i.getItem().toString()).toList().toString();
            });
            System.out.println("[BoomboxTest] churrasco: " + churras + " depois=" + pronto);

            // seguranças: antes da meia-noite, sem pulseira, é empurrado; com pulseira, passa
            server.runCommand("time set 14000");
            String bouncer = server.computeOnServer(s -> {
                var level = s.overworld();
                var bs = level.getEntities(ModEntities.BOUNCER, e -> true);
                return bs.size() + " seguranças";
            });
            server.runCommand("tp @a " + (HX - 1.5) + " " + (HY + 1) + " " + (HZ + 7.5) + " -90 0");
            ctx.waitTicks(30);
            double semPulseira = server.computeOnServer(s -> s.getPlayerList().getPlayers().get(0).getX());
            server.runCommand("give @a resenhacraft:vip_bracelet");
            server.runCommand("tp @a " + (HX - 1.5) + " " + (HY + 1) + " " + (HZ + 7.5) + " -90 0");
            ctx.waitTicks(30);
            double comPulseira = server.computeOnServer(s -> s.getPlayerList().getPlayers().get(0).getX());
            System.out.println("[BoomboxTest] " + bouncer + ": sem pulseira x=" + String.format(Locale.ROOT, "%.1f", semPulseira)
                    + " com pulseira x=" + String.format(Locale.ROOT, "%.1f", comPulseira) + " (começou em " + (HX - 1.5) + ")");
            look(ctx, server, new Vec3(HX - 5.5, HY + 2.2, HZ + 7.5), -90f, 8f);
            ctx.waitTicks(20);
            ctx.takeScreenshot("segurancas");

            // ---- 3.3: freguês fiel (7 dias = a cada 3 pedidos um é por conta da casa)
            String fiel = server.computeOnServer(s -> {
                var level = s.overworld();
                var pl = s.getPlayerList().getPlayers().get(0);
                var zeh = (com.boombox.entity.SeuZe) level.getEntities(ModEntities.SEU_ZE, e -> true).get(0);
                pl.teleportTo(zeh.getX() - 2, zeh.getY(), zeh.getZ());
                zeh.setVisitDays(pl.getUUID(), 7);
                int before = zeh.debtsForDisplay().getOrDefault(pl.getName().getString(), 0);
                for (int i = 0; i < 3; i++) zeh.order(pl, 0, 1);
                int after = zeh.debtsForDisplay().getOrDefault(pl.getName().getString(), 0);
                zeh.order(pl, 0, 2);
                return "pediu 3, pendurou " + (after - before) + " (1 foi de graça)";
            });
            System.out.println("[BoomboxTest] freguês fiel: " + fiel);
            look(ctx, server, new Vec3(31.5, -58.6, 44.5), -110f, 30f);
            ctx.waitTicks(20);
            ctx.takeScreenshot("mesa_bebidas");
            // bêbado: fim da noite, vai embora cambaleando
            server.runCommand("time set 22500");
            Vec3 bebIni = server.computeOnServer(s -> s.overworld().getEntities(ModEntities.RAVER, e -> e.role() == 1).stream().findFirst().map(e -> e.position()).orElse(Vec3.ZERO));
            ctx.waitTicks(300);
            Vec3 bebFim = server.computeOnServer(s -> s.overworld().getEntities(ModEntities.RAVER, e -> e.role() == 1).stream().findFirst().map(e -> e.position()).orElse(Vec3.ZERO));
            System.out.println("[BoomboxTest] bêbado: andou " + String.format(Locale.ROOT, "%.1f", bebIni.distanceTo(bebFim)) + " blocos para casa");
            look(ctx, server, bebFim.add(-4, 3, -4), -45f, 30f);
            ctx.waitTicks(10);
            ctx.takeScreenshot("bebado");
            server.runCommand("time set 14000");

            // ---- 3.2: camarote VIP (segurança do camarote barra quem não tem pulseira, até depois da meia-noite)
            server.runCommand("clear @a resenhacraft:vip_bracelet");
            server.runCommand("gamemode survival @a");
            server.runCommand("tp @a " + (HX + 6.5) + " " + (HY + 1) + " " + (HZ + 5.0) + " 0 0");
            ctx.waitTicks(30);
            double camSem = server.computeOnServer(s -> s.getPlayerList().getPlayers().get(0).getZ());
            server.runCommand("give @a resenhacraft:vip_bracelet");
            server.runCommand("tp @a " + (HX + 6.5) + " " + (HY + 1) + " " + (HZ + 6.8) + " 0 0");
            ctx.waitTicks(30);
            double camCom = server.computeOnServer(s -> s.getPlayerList().getPlayers().get(0).getZ());
            System.out.println("[BoomboxTest] camarote: sem pulseira z=" + String.format(Locale.ROOT, "%.1f", camSem)
                    + " com pulseira z=" + String.format(Locale.ROOT, "%.1f", camCom));
            server.runCommand("gamemode creative @a");
            look(ctx, server, new Vec3(HX + 11.5, HY + 6.5, HZ + 7.5), 125f, 22f);
            ctx.waitTicks(60);
            ctx.takeScreenshot("camarote");
            look(ctx, server, new Vec3(HX + 22.5, HY + 3.5, HZ + 6.5), -80f, 5f);
            ctx.waitTicks(40);
            ctx.takeScreenshot("bolhas");

            // ---- 3.3: fila na porta, lounge com piscina, pulseira de luz e drink neon
            server.runCommand("gamemode spectator @a");
            server.runCommand("tp @a " + (HX - 8) + " " + (HY + 3) + " " + (HZ + 7.5) + " -90 10");
            ctx.waitTicks(500);
            long fila = server.computeOnServer(s -> (long) s.overworld().getEntities(ModEntities.RAVER, r -> r.queueSpot != null).size());
            System.out.println("[BoomboxTest] fila na porta: " + fila + " aldeões");
            look(ctx, server, new Vec3(HX - 9.5, HY + 3.5, HZ + 3.5), -60f, 12f);
            ctx.waitTicks(20);
            ctx.takeScreenshot("fila");
            server.runCommand("gamemode creative @a");
            look(ctx, server, new Vec3(HX + 15.5, HY + 7, HZ + 27.5), 180f, 35f);
            ctx.waitTicks(40);
            ctx.takeScreenshot("lounge");
            server.runCommand("item replace entity @p weapon.offhand with resenhacraft:glow_bracelet");
            server.runCommand("item replace entity @p weapon.mainhand with minecraft:air");
            look(ctx, server, new Vec3(HX + 14.5, HY + 1, HZ + 7.5), 0f, 0f);
            ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
            ctx.waitTicks(20);
            ctx.takeScreenshot("pulseira");
            ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
            server.runCommand("item replace entity @p weapon.offhand with minecraft:air");
            server.runOnServer(s -> net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(s.getPlayerList().getPlayers().get(0),
                    new com.boombox.net.Payloads.NeonVision(200)));
            look(ctx, server, new Vec3(HX + 12.5, HY + 2.5, HZ + 7.5), -90f, 5f);
            ctx.runOnClient(mc -> { if (mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
            ctx.waitTicks(40);
            ctx.takeScreenshot("drink_neon");
            ctx.runOnClient(mc -> { if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });

            // fone de ouvido na cabeça (aparece para os outros)
            server.runCommand("item replace entity @p armor.head with resenhacraft:headphones");
            server.runCommand("item replace entity @p weapon.mainhand with resenhacraft:boombox");
            look(ctx, server, new Vec3(HX - 8.5, HY + 1, HZ - 6.5), 0f, 0f);
            ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
            ctx.waitTicks(20);
            ctx.takeScreenshot("fone");
            ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));

            // carnaval
            server.runCommand("time set noon");
            String carnaval = server.computeOnServer(s -> {
                var level = s.overworld();
                boolean ok = com.boombox.entity.Trio.start(level, new Vec3(0, -60, -40));
                var trios = level.getEntities(ModEntities.TRIO, e -> true);
                return "começou=" + ok + " trio com paredão=" + (!trios.isEmpty() && !trios.get(0).getPassengers().isEmpty());
            });
            ctx.waitTicks(100);
            long followers = server.computeOnServer(s -> (long) s.overworld().getEntities(ModEntities.RAVER,
                    e -> e.position().distanceTo(new Vec3(0, -60, -40)) < 20).size());
            System.out.println("[BoomboxTest] carnaval: " + carnaval + " foliões=" + followers);
            var trioPos = server.computeOnServer(s -> s.overworld().getEntities(ModEntities.TRIO, e -> true).get(0).position());
            look(ctx, server, trioPos.add(-9, 4, -9), -45f, 14f);
            ctx.waitTicks(30);
            ctx.takeScreenshot("carnaval");

            // arraiá
            server.runCommand("place template resenhacraft:arraia -40 -61 0");
            ctx.waitTicks(20);
            look(ctx, server, new Vec3(-43.5, -57, -4.5), -40f, 22f);
            ctx.waitTicks(30);
            ctx.takeScreenshot("arraia");

            look(ctx, server, new Vec3(HX - 9.5, HY + 9, HZ - 9.5), -45f, 22f);
            ctx.waitTicks(20);
            ctx.takeScreenshot("house_outside");

            // ---- 3.2: praia, pagode na laje e réveillon
            server.runCommand("place template resenhacraft:beach_hut -40 -61 30");
            server.runCommand("place template resenhacraft:pagode_laje -40 -61 60");
            ctx.waitTicks(20);
            look(ctx, server, new Vec3(-44.5, -56.5, 25.5), -35f, 25f);
            ctx.waitTicks(30);
            ctx.takeScreenshot("praia");
            String pagode = server.computeOnServer(s -> s.overworld().getEntities(ModEntities.RAVER, e -> e.instrument() > 0).stream()
                    .map(e -> e.instrument() + "@" + e.getMainHandItem().getItem()).toList().toString());
            System.out.println("[BoomboxTest] pagode: " + pagode);
            ctx.waitTicks(10);
            String barraqueiro = server.computeOnServer(s -> s.overworld().getEntitiesOfClass(net.minecraft.world.entity.npc.villager.Villager.class,
                    new net.minecraft.world.phys.AABB(-45, -65, 25, -25, -50, 45)).stream().filter(v -> v.hasCustomName())
                    .map(v -> v.getCustomName().getString() + " com " + v.getOffers().size() + " trocas: "
                            + v.getOffers().stream().map(o -> o.getResult().getHoverName().getString()).toList()).toList().toString());
            System.out.println("[BoomboxTest] praia: " + barraqueiro);
            look(ctx, server, new Vec3(-44.5, -54.5, 55.5), -35f, 25f);
            ctx.waitTicks(30);
            ctx.takeScreenshot("pagode_laje");
            server.runCommand("time set midnight");
            server.runCommand("reveillon");
            look(ctx, server, new Vec3(-30.5, -59, 20.5), 0f, -35f);
            ctx.waitTicks(36);
            ctx.takeScreenshot("reveillon");
            long fogos = server.computeOnServer(s -> (long) s.overworld().getEntitiesOfClass(net.minecraft.world.entity.projectile.FireworkRocketEntity.class, new net.minecraft.world.phys.AABB(-200, -100, -200, 200, 400, 200)).size());
            System.out.println("[BoomboxTest] réveillon: foguetes no ar=" + fogos);

            // ---- 3.3: aniversário de aldeão, quermesse, feira, várzea e copos
            server.runCommand("time set noon");
            server.runCommand("summon minecraft:villager 60.5 -60 -30.5");
            server.runCommand("summon minecraft:villager 62.5 -60 -28.5");
            ctx.waitTicks(10);
            boolean festa = server.computeOnServer(s -> {
                var pl = s.getPlayerList().getPlayers().get(0);
                pl.teleportTo(58.5, -60, -34.5);
                return com.boombox.bar.Birthday.start(s.overworld(), pl);
            });
            ctx.waitTicks(80);
            System.out.println("[BoomboxTest] aniversário começou=" + festa + " balões=" + server.computeOnServer(s ->
                    (long) s.overworld().getEntities(ModEntities.BALLOON, e -> true).size()));
            look(ctx, server, new Vec3(56.5, -57, -35.5), -40f, 25f);
            ctx.waitTicks(20);
            ctx.takeScreenshot("aniversario");
            server.runCommand("place template resenhacraft:quermesse 80 -61 0");
            server.runCommand("place template resenhacraft:feira 80 -61 20");
            server.runCommand("place template resenhacraft:varzea 80 -61 40");
            ctx.waitTicks(20);
            look(ctx, server, new Vec3(77.5, -55, -4.5), -40f, 28f);
            ctx.waitTicks(30);
            ctx.takeScreenshot("quermesse");
            String barraca = server.computeOnServer(s -> {
                var pl = s.getPlayerList().getPlayers().get(0);
                var st = s.overworld().getBlockState(new BlockPos(84, -60, 1));
                st.useWithoutItem(s.overworld(), pl, new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(new BlockPos(84, -60, 1)),
                        net.minecraft.core.Direction.UP, new BlockPos(84, -60, 1), false));
                return st.getBlock().getName().getString() + " kind=" + (st.hasProperty(com.boombox.bar.StallBlock.KIND) ? st.getValue(com.boombox.bar.StallBlock.KIND) : -1);
            });
            System.out.println("[BoomboxTest] quermesse: " + barraca);
            look(ctx, server, new Vec3(77.5, -56, 15.5), -40f, 28f);
            ctx.waitTicks(30);
            ctx.takeScreenshot("feira");
            ctx.waitTicks(200);
            // várzea: entra no time azul, testa lateral, gol e chute do jogador
            String varzea = server.computeOnServer(s -> {
                var balls = s.overworld().getEntities(ModEntities.BALL, e -> true);
                if (balls.isEmpty()) return "sem bola";
                var b = balls.get(0);
                var pl = s.getPlayerList().getPlayers().get(0);
                b.setup(pl, com.boombox.entity.Sports.AMISTOSO, "", 0);
                String camisa = pl.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).getHoverName().getString();
                return "campo achado=" + b.hasGoals() + " time do jogador=" + b.teamOf(pl) + " camisa=" + camisa
                        + " placar " + b.scoreA() + "x" + b.scoreB() + " bola parada=" + b.restarting();
            });
            System.out.println("[BoomboxTest] várzea: " + varzea);
            look(ctx, server, new Vec3(100.5, -44, 33.5), 0f, 50f);
            ctx.waitTicks(60);
            ctx.takeScreenshot("varzea");
            ctx.waitTicks(120);
            // bola pela lateral: tem que virar lateral (bola parada) do outro time
            String lateral = server.computeOnServer(s -> {
                var b = s.overworld().getEntities(ModEntities.BALL, e -> true).get(0);
                b.forcePlay();
                Vec3 out = b.fieldPoint(10, 12);
                b.setPos(out.x, b.getY(), out.z);
                return "";
            });
            ctx.waitTicks(3);
            String lat2 = server.computeOnServer(s -> {
                var b = s.overworld().getEntities(ModEntities.BALL, e -> true).get(0);
                return lateral + " depois de sair: tipo=" + b.restartKind() + " time=" + b.restartTeam();
            });
            System.out.println("[BoomboxTest] várzea lateral: " + lat2);
            // gol: bola dentro do gol do vermelho (gol 1) → ponto do azul
            ctx.waitTicks(80);
            String gol = server.computeOnServer(s -> {
                var b = s.overworld().getEntities(ModEntities.BALL, e -> true).get(0);
                int antes = b.scoreA();
                Vec3 g = b.goal(1);
                b.forcePlay();
                b.setPos(g.x, g.y + 0.1, g.z);
                return "azul antes=" + antes;
            });
            ctx.waitTicks(5);
            String gol2 = server.computeOnServer(s -> {
                var b = s.overworld().getEntities(ModEntities.BALL, e -> true).get(0);
                return gol + " depois=" + b.scoreA() + " (bola parada=" + b.restarting() + ")";
            });
            System.out.println("[BoomboxTest] várzea gol: " + gol2);
            // jogador chuta
            ctx.waitTicks(200);
            look(ctx, server, new Vec3(96.5, -60, 52.5), -90f, 15f);
            ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
            ctx.waitTicks(30);
            ctx.takeScreenshot("varzea_jogando");
            ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
            look(ctx, server, new Vec3(112.5, -59, 52.5), -90f, 10f);
            ctx.waitTicks(20);
            ctx.takeScreenshot("varzea_gol");
            // copos: dá alguns e põe na prateleira
            server.runCommand("setblock 59 -59 -10 resenhacraft:cup_shelf[facing=north]");
            String copos = server.computeOnServer(s -> {
                var pl = s.getPlayerList().getPlayers().get(0);
                int n = 0;
                for (int i = 0; i < 5; i++) {
                    com.boombox.bar.Cups.give(pl, i);
                    if (s.overworld().getBlockEntity(new BlockPos(59, -59, -10)) instanceof com.boombox.bar.CupShelfBlockEntity be
                            && be.put(new net.minecraft.world.item.ItemStack(com.boombox.bar.BarBlocks.CUPS[i]))) n++;
                }
                return n + " copos na prateleira";
            });
            System.out.println("[BoomboxTest] copos: " + copos);
            look(ctx, server, new Vec3(59.5, -58.4, -12.2), 0f, 10f);
            ctx.waitTicks(20);
            ctx.takeScreenshot("copos");
            server.runCommand("time set midnight");

            // =============================================================== 3.4
            // ---- petiscos na mesa
            server.runCommand("setblock 64 -60 -10 resenhacraft:plastic_table[facing=north]");
            server.runCommand("fill 63 -61 -12 69 -61 -8 minecraft:stone");
            String petiscos = server.computeOnServer(s -> {
                if (!(s.overworld().getBlockEntity(new BlockPos(64, -60, -10)) instanceof com.boombox.bar.PlasticTableBlockEntity t)) return "sem mesa";
                t.put(new net.minecraft.world.item.ItemStack(com.boombox.bar.Blocks34.FRITAS));
                t.put(new net.minecraft.world.item.ItemStack(com.boombox.ModBlocks.BEER));
                t.put(new net.minecraft.world.item.ItemStack(com.boombox.ModBlocks.BEER));
                return "mesa com " + t.items.stream().filter(i -> !i.isEmpty()).count() + " coisas";
            });
            server.runCommand("setblock 66 -60 -10 resenhacraft:plastic_table[facing=north]");
            server.computeOnServer(s -> s.overworld().getBlockEntity(new BlockPos(66, -60, -10)) instanceof com.boombox.bar.PlasticTableBlockEntity t
                    && t.put(new net.minecraft.world.item.ItemStack(com.boombox.bar.Blocks34.CALABRESA)));
            server.runCommand("setblock 68 -60 -10 resenhacraft:plastic_table[facing=north]");
            server.computeOnServer(s -> s.overworld().getBlockEntity(new BlockPos(68, -60, -10)) instanceof com.boombox.bar.PlasticTableBlockEntity t
                    && t.put(new net.minecraft.world.item.ItemStack(com.boombox.bar.Blocks34.FRANGO)));
            System.out.println("[BoomboxTest] petiscos: " + petiscos);
            server.runCommand("time set noon");
            look(ctx, server, new Vec3(66.5, -58.2, -12.6), 0f, 35f);
            ctx.waitTicks(20);
            ctx.takeScreenshot("petiscos");

            // ---- neon personalizado e pôster
            server.runCommand("fill 72 -60 -8 78 -57 -8 minecraft:dark_oak_planks");
            server.runCommand("setblock 73 -59 -9 resenhacraft:neon_sign[facing=north]");
            server.runCommand("setblock 77 -59 -9 resenhacraft:neon_sign[facing=north]");
            server.runOnServer(s -> {
                if (s.overworld().getBlockEntity(new BlockPos(73, -59, -9)) instanceof com.boombox.bar.NeonSignBlockEntity be) be.set("BAR DO ZÉ", 0, false);
                if (s.overworld().getBlockEntity(new BlockPos(77, -59, -9)) instanceof com.boombox.bar.NeonSignBlockEntity be) be.set("ABERTO", com.boombox.bar.NeonSignBlockEntity.RAINBOW, true);
            });
            server.runCommand("summon minecraft:painting 75 -59 -9 {variant:\"resenhacraft:poster_luau\",facing:2b}");
            long posters = server.computeOnServer(s -> (long) s.overworld().getEntitiesOfClass(net.minecraft.world.entity.decoration.painting.Painting.class,
                    new net.minecraft.world.phys.AABB(70, -62, -12, 80, -55, -6)).size());
            System.out.println("[BoomboxTest] neon e pôster: pôsteres=" + posters);
            server.runCommand("time set midnight");
            look(ctx, server, new Vec3(75.5, -58.6, -14.5), 0f, 5f);
            ctx.waitTicks(20);
            ctx.takeScreenshot("neon");

            // ---- área VIP: corda barra quem não está na lista; com a pulseira no nome, passa
            String vip = server.computeOnServer(s -> {
                var pl = s.getPlayerList().getPlayers().get(0);
                pl.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                BlockPos rope = new BlockPos(HX + 25, HY + 1, HZ + 19);
                var st = s.overworld().getBlockState(rope);
                boolean blocked = !st.getCollisionShape(s.overworld(), rope, net.minecraft.world.phys.shapes.CollisionContext.of(pl)).isEmpty();
                pl.getInventory().add(com.boombox.bar.Vip.braceletFor("Outro"));
                boolean other = !st.getCollisionShape(s.overworld(), rope, net.minecraft.world.phys.shapes.CollisionContext.of(pl)).isEmpty();
                pl.getInventory().add(com.boombox.bar.Vip.braceletFor(pl.getName().getString()));
                boolean mine = st.getCollisionShape(s.overworld(), rope, net.minecraft.world.phys.shapes.CollisionContext.of(pl)).isEmpty();
                pl.getInventory().clearContent();
                pl.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                return "corda=" + st.getBlock().getName().getString() + " sem pulseira barra=" + blocked + " pulseira de outro barra=" + other + " com a minha passa=" + mine;
            });
            System.out.println("[BoomboxTest] área VIP: " + vip);
            look(ctx, server, new Vec3(HX + 21.5, HY + 6.5, HZ + 25.5), -130f, 32f);
            ctx.waitTicks(30);
            ctx.takeScreenshot("area_vip");

            // ---- baile à fantasia (dia 2 do ciclo, de noite): aldeões fantasiados e DJ Leo na pista
            server.runCommand("time set 61000");
            ctx.waitTicks(140);
            String baile = server.computeOnServer(s -> {
                var dj = s.overworld().getEntities(ModEntities.DJ_LEO, e -> e.position().x > HX && e.position().x < HX + 34 && Math.abs(e.position().z - HZ) < 30);
                if (dj.isEmpty()) return "sem DJ";
                return "fantasia hoje=" + com.boombox.bar.Fantasia.tonight(s.overworld()) + " DJ na festa=" + dj.get(0).partying()
                        + " DJ em x=" + String.format(Locale.ROOT, "%.1f", dj.get(0).getX() - HX);
            });
            System.out.println("[BoomboxTest] baile à fantasia: " + baile);
            look(ctx, server, new Vec3(HX + 6.5, HY + 3.5, HZ + 7.5), -90f, 15f);
            ctx.waitTicks(30);
            ctx.takeScreenshot("baile_fantasia");

            // ---- luau (lua cheia, dia 0 do ciclo, de noite) na barraca de praia
            server.runCommand("time set 14000");
            ctx.waitTicks(200);
            String luau = server.computeOnServer(s -> {
                var fire = s.overworld().getBlockState(new BlockPos(-38, -60, 35));
                var torch = s.overworld().getBlockState(new BlockPos(-39, -60, 33));
                long roda = s.overworld().getEntitiesOfClass(com.boombox.entity.Raver.class, new net.minecraft.world.phys.AABB(-46, -62, 29, -30, -56, 41),
                        r -> r.position().distanceTo(new Vec3(-37.5, -60, 35.5)) < 4).size();
                return "noite de luau=" + com.boombox.entity.RaverRoles.luauNight(s.overworld()) + " fogueira=" + fire + " tocha=" + torch + " na roda=" + roda;
            });
            System.out.println("[BoomboxTest] luau: " + luau);
            look(ctx, server, new Vec3(-31.5, -57, 40.5), 130f, 25f);
            ctx.waitTicks(30);
            ctx.takeScreenshot("luau");

            // ---- vôlei de praia
            server.runCommand("time set noon");
            server.runCommand("place template resenhacraft:volei_praia -40 -61 60");
            ctx.waitTicks(60);
            server.runOnServer(s -> {
                var bs = s.overworld().getEntities(ModEntities.VOLLEYBALL, e -> true);
                if (!bs.isEmpty()) bs.get(0).setup(s.getPlayerList().getPlayers().get(0), com.boombox.entity.Sports.AMISTOSO, "", 0);
            });
            look(ctx, server, new Vec3(-29.5, -55, 80.5), 160f, 30f);
            ctx.waitTicks(400);
            String volei = server.computeOnServer(s -> {
                var bs = s.overworld().getEntities(ModEntities.VOLLEYBALL, e -> true);
                if (bs.isEmpty()) return "sem bola";
                var b = bs.get(0);
                return "quadra=" + b.hasCourt() + " placar Sol " + b.score(0) + " x " + b.score(1) + " Mar, sacando=" + b.serving();
            });
            System.out.println("[BoomboxTest] vôlei: " + volei);
            ctx.takeScreenshot("volei");
            ctx.waitTicks(600);
            String volei2 = server.computeOnServer(s -> {
                var b = s.overworld().getEntities(ModEntities.VOLLEYBALL, e -> true).get(0);
                return "placar depois de 30 s: Sol " + b.score(0) + " x " + b.score(1) + " Mar";
            });
            System.out.println("[BoomboxTest] vôlei: " + volei2);

            // ---- casa com piscina e boia de flamingo
            server.runCommand("place template resenhacraft:casa_piscina -40 -61 90");
            ctx.waitTicks(60);
            String piscina = server.computeOnServer(s -> {
                var floats = s.overworld().getEntities(ModEntities.POOL_FLOAT, e -> true);
                if (floats.isEmpty()) return "sem boia";
                var pl = s.getPlayerList().getPlayers().get(0);
                var f = floats.get(0);
                f.interact(pl, net.minecraft.world.InteractionHand.MAIN_HAND, f.position());
                return floats.size() + " boias, y da boia=" + String.format(Locale.ROOT, "%.2f", f.getY()) + " montou=" + (pl.getVehicle() == f);
            });
            System.out.println("[BoomboxTest] piscina: " + piscina);
            server.runOnServer(s -> s.getPlayerList().getPlayers().get(0).stopRiding());
            look(ctx, server, new Vec3(-43.5, -55, 84.5), -40f, 30f);
            ctx.waitTicks(40);
            ctx.takeScreenshot("piscina");

            // ---- futebol: partida com relógio, campeonato e times
            String fut = server.computeOnServer(s -> {
                var bs = s.overworld().getEntities(ModEntities.BALL, e -> true);
                if (bs.isEmpty()) return "sem bola";
                var b = bs.get(0);
                return b.teamName(0) + " " + b.scoreA() + " x " + b.scoreB() + " " + b.teamName(1) + " — " + b.minute();
            });
            System.out.println("[BoomboxTest] futebol 3.4: " + fut);
            server.runCommand("time set noon");
            look(ctx, server, new Vec3(100.5, -48, 33.5), 0f, 50f);
            ctx.waitTicks(300);
            String fut2 = server.computeOnServer(s -> {
                var b = s.overworld().getEntities(ModEntities.BALL, e -> true).get(0);
                return b.teamName(0) + " " + b.scoreA() + " x " + b.scoreB() + " " + b.teamName(1) + " — " + b.minute() + " parada=" + b.restarting();
            });
            System.out.println("[BoomboxTest] futebol 3.4 (15 s depois): " + fut2);
            ctx.takeScreenshot("futebol34");

            // ---- torneio de sinuca: inscrição com o Seu Zé
            String torneio = server.computeOnServer(s -> {
                var pl = s.getPlayerList().getPlayers().get(0);
                for (var seu : s.overworld().getEntities(ModEntities.SEU_ZE, e -> true)) {
                    pl.teleportTo(seu.getX() + 1, seu.getY(), seu.getZ());
                    seu.order(pl, 0, 3);
                    for (BlockPos q : BlockPos.betweenClosed(seu.blockPosition().offset(-14, -3, -14), seu.blockPosition().offset(14, 3, 14))) {
                        if (s.overworld().getBlockEntity(q) instanceof com.boombox.bar.SinucaBlockEntity t && t.tournamentRunning()) {
                            return "torneio de " + String.join(",", t.tourHumans) + " fase=" + t.tourStage + " adversário=" + t.botName;
                        }
                    }
                }
                return "sem torneio";
            });
            System.out.println("[BoomboxTest] torneio: " + torneio);
            server.runCommand("time set midnight");

            // ---- vilas de todos os tipos: cada uma deve ter um DJ Leo
            String[] types = {"plains", "desert", "savanna", "snowy", "taiga", "plains"};
            for (int i = 0; i < types.length; i++) {
                int cz = 400 + i * 300;
                server.runCommand("forceload add -100 " + (cz - 100) + " 100 " + (cz + 100));
                ctx.waitTicks(30);
                server.runCommand("place structure minecraft:village_" + types[i] + " 0 -60 " + cz);
                ctx.waitTicks(40);
                final int zc = cz;
                List<Vec3> leos = server.computeOnServer(s -> s.overworld()
                        .getEntities(ModEntities.DJ_LEO, e -> Math.abs(e.position().z - zc) < 150).stream()
                        .map(DjLeo::position).toList());
                long bars = server.computeOnServer(s -> (long) s.overworld()
                        .getEntities(ModEntities.RAVER, e -> e.atBar() && Math.abs(e.position().z - zc) < 150).size());
                System.out.println("[BoomboxTest] vila " + types[i] + ": " + leos.size() + " DJ Leo, " + bars + " fregueses de bar " + leos);
                long musicos = server.computeOnServer(s -> (long) s.overworld()
                        .getEntities(ModEntities.RAVER, e -> e.instrument() > 0 && Math.abs(e.position().z - zc) < 150).size());
                long praia = server.computeOnServer(s -> {
                    long n = 0;
                    for (BlockPos q : BlockPos.betweenClosed(-100, -64, zc - 100, 100, -40, zc + 100)) {
                        if (s.overworld().getBlockState(q).is(com.boombox.bar.BarBlocks.PARASOL)) n++;
                    }
                    return n;
                });
                System.out.println("[BoomboxTest] vila " + types[i] + ": músicos do pagode=" + musicos + " guarda-sóis=" + praia);
                String novas = server.computeOnServer(s -> {
                    int st = 0, gols = 0, redes = 0, neons = 0, cordas = 0;
                    for (BlockPos q : BlockPos.betweenClosed(-100, -64, zc - 100, 100, -40, zc + 100)) {
                        var b = s.overworld().getBlockState(q);
                        if (b.is(com.boombox.bar.BarBlocks.STALL)) st++;
                        if (b.is(com.boombox.bar.BarBlocks.GOAL)) gols++;
                        if (b.is(com.boombox.bar.Blocks34.VOLLEY_NET)) redes++;
                        if (b.is(com.boombox.bar.Blocks34.NEON_SIGN)) neons++;
                        if (b.is(com.boombox.bar.Blocks34.VELVET_ROPE)) cordas++;
                    }
                    return "barraquinhas=" + st + " blocos de gol=" + gols + " rede de vôlei=" + redes + " neons=" + neons + " cordas VIP=" + cordas;
                });
                System.out.println("[BoomboxTest] vila " + types[i] + ": " + novas);
                long aldeoes = server.computeOnServer(s -> (long) s.overworld().getEntitiesOfClass(net.minecraft.world.entity.npc.villager.Villager.class,
                        new net.minecraft.world.phys.AABB(-150, -70, zc - 150, 150, 0, zc + 150)).size());
                System.out.println("[BoomboxTest] vila " + types[i] + ": aldeões normais=" + aldeoes);
                if (i == 0 && !leos.isEmpty()) {
                    Vec3 p = leos.get(0);
                    server.runCommand("time set noon");
                    look(ctx, server, p.add(-22, 18, -22), -45f, 30f);
                    ctx.waitTicks(100);
                    ctx.waitTicks(40);
                    ctx.takeScreenshot("village_djleo");
                    server.runCommand("time set midnight");
                }
                server.runCommand("forceload remove -100 " + (cz - 100) + " 100 " + (cz + 100));
            }
        } finally {
            http.stop(0);
        }
    }

    private static final double[] ZAG_MAX = {0}, ATA_MIN = {1};

    private static void say(String s) {
        System.out.println("[BoomboxTest] " + s);
    }

    /** 3.6: copa (grupos e mata-mata) no futebol e no vôlei, marcação dos aldeões e torneio de sinuca com o quadro. */
    private static void copa(ClientGameTestContext ctx, TestServerContext server) {
        // ---- 1) a lógica da copa sozinha: 400 copas com resultados sorteados
        String logic = server.computeOnServer(s -> {
            var rnd = net.minecraft.util.RandomSource.create(7);
            int champs = 0, outGroups = 0, bad = 0, maxGames = 0;
            for (int n = 0; n < 400; n++) {
                var c = new com.boombox.entity.Cup(n % 2 == 1);
                c.init(rnd, "Meu Time", 0xF0D020);
                int games = 0;
                while (!c.finished() && games < 10) {
                    int a = rnd.nextInt(4), b = rnd.nextInt(4);
                    if (c.volley) { if (rnd.nextBoolean()) { a = 12; b = rnd.nextInt(10); } else { b = 12; a = rnd.nextInt(10); } }
                    c.playerResult(a, b, rnd.nextInt(2), rnd);
                    games++;
                }
                maxGames = Math.max(maxGames, games);
                if (c.champion() < 0 || c.champion() > 15) bad++;
                if (c.champion() == 0) champs++;
                if (c.out && c.ko[8] != 0 && java.util.Arrays.stream(c.ko, 0, 8).noneMatch(x -> x == 0)) outGroups++;
                var d = com.boombox.entity.Cup.decode(c.encode());
                if (d.champion() != c.champion() || d.stage != c.stage || !d.names[5].equals(c.names[5])) bad++;
            }
            return "copas=400 sem campeão ou erro=" + bad + " seu time campeão=" + champs + " caiu nos grupos=" + outGroups + " máx de jogos=" + maxGames;
        });
        say("copa lógica: " + logic);

        // ---- 2) futebol: campo, marcação e a copa jogada de verdade
        server.runCommand("time set noon");
        server.runCommand("forceload add 70 30 150 90");
        look(ctx, server, new Vec3(110.5, -40, 30.5), 0f, 45f);
        ctx.waitTicks(60);
        server.runCommand("place template resenhacraft:varzea 80 -61 40");
        ctx.waitTicks(60);
        say("copa fut setup: " + server.computeOnServer(s -> {
            var b = s.overworld().getEntities(ModEntities.BALL, e -> true).get(0);
            var pl = s.getPlayerList().getPlayers().get(0);
            b.setup(pl, com.boombox.entity.Sports.CAMPEONATO, "Bonde do Teste", 0xF0D020, 6);
            var c = b.cup();
            return "grupo A: " + c.names[0] + ", " + c.names[1] + ", " + c.names[2] + ", " + c.names[3] + " | jogo: " + b.teamName(0) + " x " + b.teamName(1) + " " + b.info();
        }));
        // a pessoa sai do campo para os aldeões jogarem 5 contra 5 (com o aldeão dela de volta)
        server.runOnServer(s -> {
            var b = s.overworld().getEntities(ModEntities.BALL, e -> true).get(0);
            var pl = s.getPlayerList().getPlayers().get(0);
            pl.teleportTo(b.center().x, b.center().y + 12, b.center().z);
        });
        double[] zag = {0}, crowd = {0, 0}, marked = {0, 0};
        int[] crowdMax = {0};
        for (int i = 0; i < 60; i++) {
            ctx.waitTicks(10);
            server.runOnServer(s -> {
                var b = s.overworld().getEntities(ModEntities.BALL, e -> true).get(0);
                if (b.restarting()) return;
                var rs = s.overworld().getEntities(ModEntities.RAVER, r -> b.teamOf(r) >= 0);
                for (int team = 0; team < 2; team++) {
                    int t = team;
                    long near = rs.stream().filter(r -> b.teamOf(r) == t && r.stall != 1 && r.distanceTo(b) < 3.5).count();
                    crowd[0] += near;
                    crowd[1]++;
                    crowdMax[0] = Math.max(crowdMax[0], (int) near);
                }
                for (var r : rs) {
                    if (r.stall == 12) zag[0] = Math.max(zag[0], b.uFor(b.teamOf(r), r.position()) / b.length());
                }
                // marcação: atacantes do time que ataca têm alguém do outro time a menos de 3 blocos?
                int att = b.lastTeam();
                if (att < 0) return;
                for (var a : rs) {
                    if (b.teamOf(a) != att || a.stall == 1 || a.distanceTo(b) < 3) continue;
                    if (b.uFor(att, a.position()) < b.length() * 0.5) continue;
                    boolean m = rs.stream().anyMatch(d -> b.teamOf(d) == 1 - att && d.stall != 1 && d.distanceTo(a) < 3);
                    marked[0] += m ? 1 : 0;
                    marked[1]++;
                }
            });
        }
        say(String.format(Locale.ROOT, "copa fut IA: zagueiro mais avançado=%.2f do campo | perto da bola (3,5 blocos) por time: média %.2f, máximo %d | atacantes marcados no campo de ataque: %.0f%% (%d casos)",
                zag[0], crowd[0] / Math.max(1, crowd[1]), crowdMax[0], 100 * marked[0] / Math.max(1, marked[1]), (int) marked[1]));
        look(ctx, server, new Vec3(105.5, -42, 76.5), 180f, 45f);
        ctx.waitTicks(20);
        ctx.takeScreenshot("copa_fut_marcacao");
        // grupos: 3 vitórias
        for (int g = 0; g < 3; g++) {
            int gg = g;
            server.runOnServer(s -> s.overworld().getEntities(ModEntities.BALL, e -> true).get(0).testEnd(2 + gg % 2, 1));
            ctx.waitTicks(5);
            say("copa fut rodada " + (g + 1) + ": " + server.computeOnServer(s -> {
                var b = s.overworld().getEntities(ModEntities.BALL, e -> true).get(0);
                var c = b.cup();
                return c.stageName() + " pts=" + c.pts[0] + " fora=" + c.out + " fase do jogo=" + b.phase();
            }));
            if (g == 0) {
                ctx.waitTicks(10);
                ctx.takeScreenshot("copa_tela_grupos");
            }
            server.runOnServer(s -> s.overworld().getEntities(ModEntities.BALL, e -> true).get(0).testSkipAfter());
            ctx.waitTicks(5);
        }
        ctx.takeScreenshot("copa_tela_chave");
        say("copa fut chave: " + server.computeOnServer(s -> {
            var c = s.overworld().getEntities(ModEntities.BALL, e -> true).get(0).cup();
            StringBuilder sb = new StringBuilder();
            for (int k = 0; k < 8; k++) sb.append(c.names[c.ko[k]]).append(k % 2 == 0 ? " x " : " | ");
            return sb + "adversário=" + (c.opponent() < 0 ? "-" : c.names[c.opponent()]);
        }));
        // quartas: empate -> prorrogação, gol de ouro do time A
        server.runOnServer(s -> s.overworld().getEntities(ModEntities.BALL, e -> true).get(0).testEnd(1, 1));
        ctx.waitTicks(5);
        say("copa fut quartas empate: fase do jogo=" + server.computeOnServer(s -> s.overworld().getEntities(ModEntities.BALL, e -> true).get(0).phase() + " "
                + s.overworld().getEntities(ModEntities.BALL, e -> true).get(0).minute()));
        server.runOnServer(s -> {
            var b = s.overworld().getEntities(ModEntities.BALL, e -> true).get(0);
            b.forcePlay();
            Vec3 g = b.goal(1);
            b.setPos(g.x + 2.5, g.y + 0.3, g.z + 1.0);
            b.setDeltaMovement(new Vec3(0.8, 0.02, 0));
        });
        ctx.waitTicks(15);
        say("copa fut gol de ouro: " + server.computeOnServer(s -> {
            var b = s.overworld().getEntities(ModEntities.BALL, e -> true).get(0);
            return "placar " + b.scoreA() + "x" + b.scoreB() + " fase do jogo=" + b.phase() + " copa=" + b.cup().stageName();
        }));
        server.runOnServer(s -> s.overworld().getEntities(ModEntities.BALL, e -> true).get(0).testSkipAfter());
        ctx.waitTicks(5);
        // semi: vitória; final: empate, prorrogação sem gol e pênaltis
        server.runOnServer(s -> s.overworld().getEntities(ModEntities.BALL, e -> true).get(0).testEnd(3, 0));
        ctx.waitTicks(5);
        server.runOnServer(s -> s.overworld().getEntities(ModEntities.BALL, e -> true).get(0).testSkipAfter());
        ctx.waitTicks(5);
        say("copa fut antes da final: " + server.computeOnServer(s -> s.overworld().getEntities(ModEntities.BALL, e -> true).get(0).cup().stageName()
                + " " + s.overworld().getEntities(ModEntities.BALL, e -> true).get(0).teamName(1)));
        server.runOnServer(s -> s.overworld().getEntities(ModEntities.BALL, e -> true).get(0).testEnd(0, 0));
        ctx.waitTicks(5);
        server.runOnServer(s -> s.overworld().getEntities(ModEntities.BALL, e -> true).get(0).testEndExtra());
        ctx.waitTicks(5);
        say("copa fut final: " + server.computeOnServer(s -> {
            var b = s.overworld().getEntities(ModEntities.BALL, e -> true).get(0);
            var c = b.cup();
            var pl = s.getPlayerList().getPlayers().get(0);
            int tacas = pl.getInventory().countItem(com.boombox.bar.Blocks34.TACA_VARZEA.asItem());
            return "copa=" + c.stageName() + " acabou=" + c.finished() + " campeão=" + (c.champion() < 0 ? "?" : c.names[c.champion()]) + " taças no inventário=" + tacas;
        }));
        ctx.waitTicks(10);
        ctx.takeScreenshot("copa_tela_final");
        ctx.runOnClient(mc -> mc.gui.setScreen(null));

        // ---- 3) vôlei: grupos e eliminação nas quartas
        server.runCommand("forceload add -60 40 0 100");
        look(ctx, server, new Vec3(-29.5, -55, 72.5), 160f, 30f);
        ctx.waitTicks(40);
        server.runCommand("place template resenhacraft:volei_praia -40 -61 60");
        ctx.waitTicks(60);
        server.runOnServer(s -> {
            var v = s.overworld().getEntities(ModEntities.VOLLEYBALL, e -> true).get(0);
            var pl = s.getPlayerList().getPlayers().get(0);
            pl.teleportTo(-35.5, -60, 66.5);
            v.setup(pl, com.boombox.entity.Sports.CAMPEONATO, "Areia Teste", 0x8E24AA);
        });
        for (int g = 0; g < 5; g++) {
            int gg = g;
            server.runOnServer(s -> {
                var v = s.overworld().getEntities(ModEntities.VOLLEYBALL, e -> true).get(0);
                if (v.cup() == null || v.cup().finished()) return;
                if (v.cup().knockout()) v.testEnd(6, 12); // perde nas quartas
                else v.testEnd(12, 4 + gg);
            });
            ctx.waitTicks(5);
            say("copa vôlei jogo " + (g + 1) + ": " + server.computeOnServer(s -> {
                var v = s.overworld().getEntities(ModEntities.VOLLEYBALL, e -> true).get(0);
                var c = v.cup();
                return c.stageName() + " pts=" + c.pts[0] + " fora=" + c.out + " campeão=" + (c.champion() < 0 ? "?" : c.names[c.champion()]) + " quadra ativa=" + v.active() + " " + v.info();
            }));
        }
        ctx.takeScreenshot("copa_volei_tela");
        ctx.runOnClient(mc -> mc.gui.setScreen(null));

        // ---- 4) sinuca: chave de 8 e o quadro na parede
        server.runCommand("forceload add 20 30 70 90");
        server.runCommand("place template resenhacraft:ze_bar 30 -61 40");
        ctx.waitTicks(60);
        String sin = server.computeOnServer(s -> {
            var pl = s.getPlayerList().getPlayers().get(0);
            com.boombox.bar.SinucaBlockEntity t = null;
            for (var p : net.minecraft.core.BlockPos.betweenClosed(new net.minecraft.core.BlockPos(20, -64, 30), new net.minecraft.core.BlockPos(70, -50, 90))) {
                if (s.overworld().getBlockEntity(p) instanceof com.boombox.bar.SinucaBlockEntity st) { t = st; break; }
            }
            if (t == null) return "sem mesa";
            pl.teleportTo(t.getBlockPos().getX() + 0.5, t.getBlockPos().getY(), t.getBlockPos().getZ() + 2.5);
            t.startTournament(pl);
            String quadro = "nenhum";
            for (var p : net.minecraft.core.BlockPos.betweenClosed(t.getBlockPos().offset(-10, -3, -10), t.getBlockPos().offset(10, 3, 10))) {
                var st = s.overworld().getBlockState(p);
                if (st.is(com.boombox.bar.Blocks34.BRACKET_BOARD)) { quadro = p.toShortString() + " virado para " + st.getValue(com.boombox.bar.FacingBlock.FACING); BOARD[0] = p.immutable(); BOARD_DIR[0] = st.getValue(com.boombox.bar.FacingBlock.FACING); }
            }
            String q = "quartas: " + String.join(", ", java.util.Arrays.copyOf(t.bracket, 8));
            t.testResult(s.overworld(), true);
            String f1 = " | depois das quartas: fase=" + t.tourStage + " adversário=" + t.botName;
            t.testResult(s.overworld(), true);
            String f2 = " | depois da semi: fase=" + t.tourStage + " adversário=" + t.botName;
            t.testResult(s.overworld(), false);
            String f3 = " | final perdida: torneio rolando=" + t.tournamentRunning() + " campeão=" + t.bracket[14] + " semis=" + String.join(", ", java.util.Arrays.copyOfRange(t.bracket, 8, 14));
            return "quadro=" + quadro + " " + q + f1 + f2 + f3;
        });
        say("copa sinuca: " + sin);
        if (BOARD[0] != null) {
            Vec3 front = Vec3.atCenterOf(BOARD[0]).add(BOARD_DIR[0].getStepX() * 2.6, -0.1, BOARD_DIR[0].getStepZ() * 2.6);
            look(ctx, server, front.subtract(0, 1.62, 0), BOARD_DIR[0].getOpposite().toYRot(), 5f);
            server.runOnServer(s -> s.getPlayerList().getPlayers().forEach(pl -> { pl.getAbilities().flying = true; pl.onUpdateAbilities(); }));
            ctx.waitTicks(30);
            ctx.takeScreenshot("copa_sinuca_quadro");
        }
    }

    /** 3.8: narrador, torcida, Liga dos Amigos, apostas da copa, ranking, desafio de pênaltis e as telas. */
    private static void v38(ClientGameTestContext ctx, TestServerContext server) {
        server.runCommand("time set noon");
        server.runCommand("gamerule spawn_monsters false");
        server.runCommand("forceload add 40 0 170 110");
        look(ctx, server, new Vec3(110.5, -40, 30.5), 0f, 45f);
        ctx.waitTicks(60);
        server.runCommand("place template resenhacraft:varzea 80 -61 40");
        ctx.waitTicks(260); // o organizador e o narrador aparecem
        say("v38 narrador: " + server.computeOnServer(s -> {
            var narr = s.overworld().getEntities(ModEntities.RAVER, r -> r.role() == com.boombox.entity.RaverRoles.NARRADOR);
            if (narr.isEmpty()) return "SEM NARRADOR";
            var n = narr.get(0);
            return "narradores=" + narr.size() + " nome=" + (n.getCustomName() == null ? "?" : n.getCustomName().getString())
                    + " microfone=" + n.getMainHandItem().is(com.boombox.ModBlocks.MICROPHONE);
        }));
        // ---- amistoso: torcida e narração
        server.runOnServer(s -> {
            var pl = s.getPlayerList().getPlayers().get(0);
            pl.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            pl.getInventory().clearContent();
            pl.getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD, 20));
            ball(s).setup(pl, com.boombox.entity.Sports.AMISTOSO, "", 0, 6);
            pl.getAbilities().flying = false;
            pl.onUpdateAbilities();
        });
        ctx.waitTicks(40);
        say("v38 torcida: " + server.computeOnServer(s -> {
            var b = ball(s);
            var fans = s.overworld().getEntities(ModEntities.RAVER, r -> r.role() == com.boombox.entity.RaverRoles.TORCIDA);
            long banners = fans.stream().filter(f -> f.getMainHandItem().getItem().toString().contains("banner")).count();
            long shirtA = fans.stream().filter(f -> (f.getShirt() & 0xFFFFFF) == b.teamColor(0)).count();
            double minOut = 99;
            for (var f : fans) minOut = Math.min(minOut, Math.abs(b.v(f.position())) - b.halfWidth());
            return "torcedores=" + fans.size() + " com bandeira=" + banners + " camisa do time A=" + shirtA
                    + String.format(Locale.ROOT, " (fora do campo, a %.1f blocos da linha)", minOut) + " falas do narrador=" + b.narrator.lines;
        }));
        // foto: torcida na beira do campo
        server.runOnServer(s -> {
            var b = ball(s);
            Vec3 at = b.fieldPoint(b.length() * 0.5, b.halfWidth() + 9);
            var pl = s.getPlayerList().getPlayers().get(0);
            pl.teleportTo(at.x, at.y + 4, at.z);
        });
        server.runOnServer(s -> {
            var b = ball(s);
            Vec3 at = b.fieldPoint(b.length() * 0.5, b.halfWidth() + 9);
            Vec3 c = b.fieldPoint(b.length() * 0.5, 0);
            float yaw = (float) (Math.toDegrees(Math.atan2(c.z - at.z, c.x - at.x)) - 90);
            var pl = s.getPlayerList().getPlayers().get(0);
            pl.teleportTo(s.overworld(), at.x, at.y + 4, at.z, java.util.Set.of(), yaw, 25f, true);
            pl.getAbilities().flying = true;
            pl.onUpdateAbilities();
        });
        ctx.waitTicks(10);
        ctx.takeScreenshot("v38_torcida");
        // gol da pessoa: narrador, sinalizador da torcida e ranking de artilheiros
        server.runOnServer(s -> {
            var b = ball(s);
            var pl = s.getPlayerList().getPlayers().get(0);
            b.forcePlay();
            b.loseOwner();
            Vec3 from = b.teamPoint(0, b.length() - 5, 0);
            Vec3 g = b.goal(1);
            b.setPos(from.x, from.y + 0.3, from.z);
            b.kick(pl, new Vec3(g.x - from.x, 0, g.z - from.z).normalize().scale(1.3).add(0, 0.05, 0));
        });
        ctx.waitTicks(12);
        say("v38 gol: " + server.computeOnServer(s -> {
            var b = ball(s);
            var pl = s.getPlayerList().getPlayers().get(0);
            long flares = s.overworld().getEntities(ModEntities.RAVER, r -> r.role() == com.boombox.entity.RaverRoles.TORCIDA && r.flare > 0).size();
            return "placar " + b.scoreA() + "x" + b.scoreB() + " torcedores com sinalizador=" + flares + " gols no ranking="
                    + com.boombox.WorldStats.get(s).stat(pl.getName().getString(), com.boombox.WorldStats.GOALS) + " falas=" + b.narrator.lines;
        }));
        ctx.takeScreenshot("v38_sinalizador");
        // um pouco de jogo: narração dos lances e a torcida cantando
        server.runOnServer(s -> {
            var pl = s.getPlayerList().getPlayers().get(0);
            var b = ball(s);
            Vec3 at = b.fieldPoint(b.length() * 0.5, -(b.halfWidth() + 6));
            pl.teleportTo(at.x, at.y + 3, at.z);
        });
        ctx.waitTicks(1200);
        say("v38 jogo: " + server.computeOnServer(s -> {
            var b = ball(s);
            return "falas do narrador=" + b.narrator.lines + " cantos da torcida=" + b.chants + " " + b.minute() + " " + b.scoreA() + "x" + b.scoreB();
        }));
        // ---- Liga dos Amigos: os dois têm time, o jogo contra vale pontos
        say("v38 liga: " + server.computeOnServer(s -> {
            var b = ball(s);
            var pl = s.getPlayerList().getPlayers().get(0);
            var rival = net.fabricmc.fabric.api.entity.FakePlayer.get(s.overworld(), new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "Rival"));
            var ws = com.boombox.WorldStats.get(s);
            ws.setTeam(pl, "Bonde do Teste", 0xF0D020);
            ws.setTeam(rival, "Rival FC", 0x8E24AA);
            b.setup(rival, com.boombox.entity.Sports.CONTRA, "", 0, 4);
            return "vale para a liga=" + b.leagueGameRunning() + " times: " + b.teamName(0) + " x " + b.teamName(1) + " placar " + b.scoreA() + "x" + b.scoreB();
        }));
        server.runOnServer(s -> ball(s).testEnd(2, 1));
        ctx.waitTicks(5);
        say("v38 tabela da liga: " + server.computeOnServer(s -> {
            StringBuilder sb = new StringBuilder();
            for (var t : com.boombox.WorldStats.get(s).table()) sb.append(t.name).append(" P=").append(t.points()).append(" J=").append(t.j)
                    .append(" GP=").append(t.gp).append(" GC=").append(t.gc).append("; ");
            return sb.toString();
        }));
        server.runOnServer(s -> com.boombox.server.Features38.openLeague(s.getPlayerList().getPlayers().get(0)));
        ctx.waitTicks(10);
        ctx.takeScreenshot("v38_tela_liga");
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(420); // acabou o amistoso: volta a pelada
        // ---- copa com apostas: a pessoa aposta no próprio time, o amigo no outro
        say("v38 apostas: " + server.computeOnServer(s -> {
            var b = ball(s);
            var pl = s.getPlayerList().getPlayers().get(0);
            b.setup(pl, com.boombox.entity.Sports.CAMPEONATO, "Bonde do Teste", 0xF0D020, 6);
            var amigo = net.fabricmc.fabric.api.entity.FakePlayer.get(s.overworld(), new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "Apostador"));
            amigo.getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD, 10));
            int antes = com.boombox.WorldStats.countEmeralds(pl);
            b.placeBet(pl, 0, 3);
            b.placeBet(amigo, 1, 5);
            b.placeBet(pl, 1, 2); // não pode trocar de lado
            return "aberta=" + b.betsOpen() + " esmeraldas da pessoa " + antes + "->" + com.boombox.WorldStats.countEmeralds(pl)
                    + " do amigo 10->" + com.boombox.WorldStats.countEmeralds(amigo) + " dados=" + b.betData(pl).replace('\t', '|');
        }));
        server.runOnServer(s -> com.boombox.server.Features38.send(s.getPlayerList().getPlayers().get(0), com.boombox.server.Features38.UI_BET,
                "0\t" + ball(s).betData(s.getPlayerList().getPlayers().get(0))));
        ctx.waitTicks(10);
        ctx.takeScreenshot("v38_tela_apostas");
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        server.runOnServer(s -> ball(s).testEnd(2, 0));
        ctx.waitTicks(5);
        say("v38 apostas depois: " + server.computeOnServer(s -> {
            var pl = s.getPlayerList().getPlayers().get(0);
            return "esmeraldas da pessoa=" + com.boombox.WorldStats.countEmeralds(pl) + " (apostou 3, o pote era 8)";
        }));
        ctx.waitTicks(420);
        // desiste da copa
        server.runOnServer(s -> ball(s).leave(s.getPlayerList().getPlayers().get(0)));
        ctx.waitTicks(20);
        // ---- ranking: quadro na parede
        server.runCommand("fill 60 -60 60 66 -56 60 minecraft:stone_bricks");
        server.runOnServer(s -> {
            var ws = com.boombox.WorldStats.get(s);
            ws.add("Zezinho", com.boombox.WorldStats.SINUCA, 3);
            ws.add("Mariazinha", com.boombox.WorldStats.CUPS, 2);
            ws.add("Mariazinha", com.boombox.WorldStats.GOALS, 7);
            ws.add("Tonhão", com.boombox.WorldStats.GOALS, 4);
            com.boombox.bar.RankingBoardBlock.hangNear(s.overworld(), new BlockPos(63, -61, 58));
        });
        ctx.waitTicks(120);
        say("v38 quadro: " + server.computeOnServer(s -> {
            for (BlockPos p : BlockPos.betweenClosed(new BlockPos(55, -62, 50), new BlockPos(72, -54, 66))) {
                if (s.overworld().getBlockEntity(p) instanceof com.boombox.bar.RankingBoardBlock.Entity be) return "em " + p.toShortString() + " dados=" + be.data.replace('\n', '/').replace('\t', ',');
            }
            return "SEM QUADRO";
        }));
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        look(ctx, server, new Vec3(63.5, -60.0, 56.6), 0f, 0f);
        ctx.waitTicks(15);
        ctx.runOnClient(mc -> { mc.gui.setScreen(null); if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
        ctx.waitTicks(3);
        ctx.takeScreenshot("v38_quadro_ranking");
        ctx.runOnClient(mc -> { if (mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
        server.runOnServer(s -> com.boombox.server.Features38.openRanking(s.getPlayerList().getPlayers().get(0)));
        ctx.waitTicks(10);
        ctx.takeScreenshot("v38_tela_ranking");
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        // ---- desafio de pênaltis com o Seu Zé
        server.runOnServer(s -> {
            var pl = s.getPlayerList().getPlayers().get(0);
            pl.getAbilities().flying = false;
            pl.onUpdateAbilities();
            var ze = ModEntities.SEU_ZE.create(s.overworld(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            ze.snapTo(70.5, -61, 30.5, 0, 0);
            s.overworld().addFreshEntity(ze);
            pl.teleportTo(71.5, -61, 31.5);
        });
        ctx.waitTicks(5);
        say("v38 desafio: " + server.computeOnServer(s -> {
            var pl = s.getPlayerList().getPlayers().get(0);
            var ze = (com.boombox.entity.SeuZe) s.overworld().getEntities(ModEntities.SEU_ZE, e -> true).get(0);
            int antes = com.boombox.WorldStats.countEmeralds(pl);
            ze.order(pl, 3, 4);
            return "esmeraldas " + antes + "->" + com.boombox.WorldStats.countEmeralds(pl) + " desafio=" + ball(s).challengeRunning() + " " + ball(s).challengeInfo();
        }));
        ctx.waitTicks(10);
        ctx.takeScreenshot("v38_seta");
        server.runOnServer(s -> {
            var b = ball(s);
            Vec3 at = b.fieldPoint(b.length() - 9, 0);
            s.getPlayerList().getPlayers().get(0).teleportTo(at.x, at.y + 0.2, at.z);
        });
        int[] meus = {0};
        for (int k = 0; k < 10; k++) {
            int kk = k;
            // espera a bola ficar na marca
            for (int w = 0; w < 30; w++) {
                ctx.waitTicks(10);
                boolean ready = server.computeOnServer(s -> ball(s).challengeState() == 1 && ball(s).challengeRound() == kk);
                if (ready) break;
            }
            if (k < 5) {
                // a pessoa bate: chega na bola e chuta num canto (às vezes fraco no meio, para o goleiro pegar)
                ctx.waitTicks(20);
                server.runOnServer(s -> {
                    var b = ball(s);
                    var pl = s.getPlayerList().getPlayers().get(0);
                    Vec3 spot = b.challengeSpot();
                    Vec3 g = b.goal(1);
                    Vec3 dir = new Vec3(g.x - spot.x, 0, g.z - spot.z).normalize();
                    Vec3 side = new Vec3(-dir.z, 0, dir.x);
                    Vec3 aim = kk % 2 == 0 ? g.add(side.scale(1.2)) : g;
                    Vec3 stand = spot.subtract(dir.scale(0.8));
                    float yaw = (float) (Math.toDegrees(Math.atan2(aim.z - spot.z, aim.x - spot.x)) - 90);
                    pl.teleportTo(s.overworld(), stand.x, b.getY(), stand.z, java.util.Set.of(), yaw, 0f, true);
                    b.playerAction(pl, com.boombox.entity.Sports.FUT_SHOOT, kk % 2 == 0 ? 0.35f : 0.1f);
                });
            } else {
                // a pessoa no gol: pula na direção da bola quando ela vem
                for (int w = 0; w < 140; w += 2) {
                    ctx.waitTicks(2);
                    boolean dove = server.computeOnServer(s -> {
                        var b = ball(s);
                        if (b.challengeState() != 2) return false;
                        var pl = s.getPlayerList().getPlayers().get(0);
                        if (kk % 2 == 1) return true; // nessas não pula
                        Vec3 v = b.getDeltaMovement();
                        Vec3 to = new Vec3(b.getX() + v.x * 6 - pl.getX(), 0, b.getZ() + v.z * 6 - pl.getZ());
                        float yaw = (float) (Math.toDegrees(Math.atan2(to.z, to.x)) - 90);
                        pl.setYRot(yaw);
                        pl.setXRot(0);
                        b.playerAction(pl, com.boombox.entity.Sports.GK_DIVE);
                        return true;
                    });
                    if (dove) break;
                }
            }
            ctx.waitTicks(60);
            say("v38 cobrança " + (k + 1) + ": " + server.computeOnServer(s -> ball(s).challengeInfo()));
            if (k == 2) ctx.takeScreenshot("v38_penalti_batendo");
            if (k == 6) ctx.takeScreenshot("v38_penalti_no_gol");
        }
        ctx.waitTicks(80);
        say("v38 desafio fim: " + server.computeOnServer(s -> {
            var pl = s.getPlayerList().getPlayers().get(0);
            return "desafio=" + ball(s).challengeRunning() + " modo=" + ball(s).mode() + " esmeraldas=" + com.boombox.WorldStats.countEmeralds(pl) + " " + ball(s).info();
        }));
    }

    /** 3.8: mapa da vila num mundo normal: lugares da vila mais perto e a tela, com a seta. */
    private void mapa(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(st -> st.setSeed("3720")).create()) {
            TestServerContext server = sp.getServer();
            server.runCommand("gamerule spawn_monsters false");
            server.runCommand("time set noon");
            server.runCommand("tp @p -1290 150 330");
            server.runCommand("effect give @p slow_falling 60");
            ctx.waitTicks(200);
            String r = server.computeOnServer(s -> {
                var pl = s.getPlayerList().getPlayers().get(0);
                var places = com.boombox.server.Features38.villagePlaces(s.overworld(), pl.blockPosition());
                if (places == null) return "SEM VILA";
                StringBuilder sb = new StringBuilder();
                for (String[] p : places) sb.append(p[0]).append(" (").append(p[1]).append(",").append(p[2]).append(") ");
                pl.getInventory().add(new net.minecraft.world.item.ItemStack(com.boombox.bar.Blocks34.MAPA_VILA));
                com.boombox.server.Features38.openMap(pl);
                return sb.toString();
            });
            System.out.println("[BoomboxTest] mapa: " + r);
            ctx.waitTicks(20);
            ctx.takeScreenshot("v38_tela_mapa");
            ctx.runOnClient(mc -> {
                if (mc.gui.screen() != null) mc.gui.setScreen(null);
                com.boombox.client.Client38.navigate("Campo de futebol", -1301, 330);
            });
            ctx.waitTicks(10);
            ctx.takeScreenshot("v38_seta_mapa");
            System.out.println("[BoomboxTest] mapa seta: " + ctx.computeOnClient(mc -> com.boombox.client.Client38.navLine(mc)));
        }
    }

    private static com.boombox.entity.Ball ball(net.minecraft.server.MinecraftServer s) {
        return s.overworld().getEntities(ModEntities.BALL, e -> true).get(0);
    }

    /** 3.7: saída depois do gol, barreira na falta, jogador contra jogador (futebol, vôlei, sinuca) e tela da sinuca. */
    private static void v37(ClientGameTestContext ctx, TestServerContext server) {
        server.runCommand("time set noon");
        server.runCommand("forceload add 70 30 150 90");
        look(ctx, server, new Vec3(110.5, -40, 30.5), 0f, 45f);
        ctx.waitTicks(60);
        server.runCommand("place template resenhacraft:varzea 80 -61 40");
        ctx.waitTicks(60);
        server.runOnServer(s -> {
            var pl = s.getPlayerList().getPlayers().get(0);
            ball(s).setup(pl, com.boombox.entity.Sports.AMISTOSO, "", 0, 6);
            pl.getAbilities().flying = false;
            pl.onUpdateAbilities();
        });
        ctx.waitTicks(20);
        // ---- jogador contra jogador no futebol
        say("v37 fut contra: " + server.computeOnServer(s -> {
            var b = ball(s);
            var amigo = net.fabricmc.fabric.api.entity.FakePlayer.get(s.overworld(), new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "Rival"));
            int antes = b.benchedCount();
            b.setup(amigo, com.boombox.entity.Sports.CONTRA, "", 0, 0);
            long goleirosB = s.overworld().getEntities(ModEntities.RAVER, r -> r.role() == com.boombox.entity.RaverRoles.TEAM_B && r.stall == 1 && b.isBenched(r)).size();
            return "time do rival=" + b.teamOf(amigo) + " (1 = adversário) banco " + antes + "->" + b.benchedCount() + " goleiro do time B no banco=" + goleirosB;
        }));
        // ---- gol do time A: o time A fica no seu campo até o B dar a saída
        server.runOnServer(s -> {
            var b = ball(s);
            b.forcePlay();
            Vec3 g = b.goal(1);
            b.setPos(g.x + 2.5, g.y + 0.3, g.z + 1.0);
            b.setDeltaMovement(new Vec3(0.8, 0.02, 0));
        });
        ctx.waitTicks(15);
        say("v37 gol: " + server.computeOnServer(s -> {
            var b = ball(s);
            var pl = s.getPlayerList().getPlayers().get(0);
            Vec3 other = b.teamPoint(0, b.length() * 0.75, 0);
            pl.teleportTo(other.x, other.y + 0.5, other.z); // tenta ficar no campo do adversário
            return "placar " + b.scoreA() + "x" + b.scoreB() + " trava (time que marcou)=" + b.kickoffLock();
        }));
        ctx.waitTicks(10);
        say("v37 trava: " + server.computeOnServer(s -> {
            var b = ball(s);
            var pl = s.getPlayerList().getPlayers().get(0);
            return String.format(Locale.ROOT, "pessoa do time A voltou para u=%.2f do campo (meio = 0.50)", b.uFor(0, pl.position()) / b.length());
        }));
        int[] lockedUntil = {-1};
        for (int i = 0; i < 20; i++) {
            ctx.waitTicks(10);
            int ii = i;
            server.runOnServer(s -> { if (ball(s).kickoffLock() < 0 && lockedUntil[0] < 0) lockedUntil[0] = ii; });
        }
        say("v37 saída: " + server.computeOnServer(s -> {
            var b = ball(s);
            return "trava depois da saída=" + b.kickoffLock() + " (liberou em ~" + (lockedUntil[0] * 10) + " tiques) último a tocar=time " + b.lastTeam();
        }));
        // ---- barreira: tamanho conforme a distância do gol
        StringBuilder walls = new StringBuilder();
        double[] fr = {0.3, 0.55, 0.68, 0.82};
        for (double f : fr) {
            server.runOnServer(s -> {
                var b = ball(s);
                b.forcePlay();
                Vec3 p = b.teamPoint(0, b.length() * f, 2.0);
                b.setPos(p.x, p.y, p.z);
                b.setDeltaMovement(Vec3.ZERO);
                b.foul(0);
            });
            ctx.waitTicks(2);
            walls.append((String) server.computeOnServer(s -> {
                var b = ball(s);
                return String.format(Locale.ROOT, "%.2f do campo (%.0f blocos do gol): barreira=%d; ", f, b.restartSpot().distanceTo(b.goal(1)), b.wallCount());
            }));
        }
        say("v37 barreira: " + walls);
        ctx.waitTicks(55);
        say("v37 barreira no lugar: " + server.computeOnServer(s -> {
            var b = ball(s);
            StringBuilder sb = new StringBuilder();
            for (var r : s.overworld().getEntities(ModEntities.RAVER, r -> b.wallIndex(r) >= 0)) {
                sb.append(String.format(Locale.ROOT, "%.1f ", r.position().distanceTo(b.wallSpot(b.wallIndex(r)))));
            }
            return "distância de cada um até o lugar dele na barreira: " + sb;
        }));
        double[] cam = server.computeOnServer(s -> {
            var b = ball(s);
            Vec3 at = b.restartSpot();
            Vec3 g = b.goal(1);
            Vec3 back = at.subtract(new Vec3(g.x - at.x, 0, g.z - at.z).normalize().scale(4)).add(0, 1.2, 0);
            return new double[]{back.x, back.y, back.z, Math.toDegrees(Math.atan2(-(g.x - at.x), g.z - at.z))};
        });
        look(ctx, server, new Vec3(cam[0], cam[1], cam[2]), (float) cam[3], 12f);
        ctx.waitTicks(10);
        ctx.takeScreenshot("v37_barreira");
        // cobranças perto do gol: barreira, gol ou fora
        int[] res = {0, 0, 0};
        for (int k = 0; k < 10; k++) {
            int kk = k;
            int[] before = new int[2];
            server.runOnServer(s -> {
                var b = ball(s);
                var pl = s.getPlayerList().getPlayers().get(0);
                pl.teleportTo(b.center().x, b.center().y + 20, b.center().z);
                b.forcePlay();
                Vec3 p = b.teamPoint(0, b.length() - 10, (kk % 3 - 1) * 2.5);
                b.setPos(p.x, p.y, p.z);
                b.setDeltaMovement(Vec3.ZERO);
                b.foul(0);
                before[0] = b.scoreA();
            });
            int hitsBefore = server.computeOnServer(s -> ball(s).wallHits);
            ctx.waitTicks(170);
            int after = server.computeOnServer(s -> ball(s).scoreA());
            int hits = server.computeOnServer(s -> ball(s).wallHits) - hitsBefore;
            if (after > before[0]) res[0]++;
            else if (hits > 0) res[1]++;
            else res[2]++;
        }
        say("v37 cobranças com barreira de 3 (10 faltas): gols=" + res[0] + " na barreira=" + res[1] + " por cima, fora ou goleiro=" + res[2]);
        // ---- 3.7.1: chute com mais força sobe mais
        StringBuilder chutes = new StringBuilder();
        for (float pw : new float[]{0.25f, 0.5f, 0.75f, 1f}) {
            chutes.append((String) server.computeOnServer(s -> {
                var b = ball(s);
                var pl = s.getPlayerList().getPlayers().get(0);
                b.forcePlay();
                b.loseOwner();
                pl.getAbilities().flying = false;
                pl.onUpdateAbilities();
                Vec3 at = b.teamPoint(0, b.length() * 0.6, 0);
                pl.teleportTo(at.x, at.y, at.z);
                pl.setYRot(b.goal(1).x > at.x ? -90f : 90f);
                pl.setXRot(0f);
                b.setPos(at.x, at.y, at.z);
                b.setDeltaMovement(Vec3.ZERO);
                b.playerAction(pl, com.boombox.entity.Sports.FUT_SHOOT, pw);
                Vec3 v = b.getDeltaMovement();
                return String.format(Locale.ROOT, "força %.2f: velocidade %.2f, subida %.2f; ", pw, v.horizontalDistance(), v.y);
            }));
            ctx.waitTicks(15);
        }
        say("v371 chutes: " + chutes);
        // ---- 3.7.1: bola do goleiro: o adversário sai da área
        say("v371 goleiro: " + server.computeOnServer(s -> {
            var b = ball(s);
            var pl = s.getPlayerList().getPlayers().get(0);
            b.forcePlay();
            var gk = s.overworld().getEntities(ModEntities.RAVER, r -> r.role() == com.boombox.entity.RaverRoles.TEAM_B && r.stall == 1).get(0);
            b.catchBall(gk);
            Vec3 in = b.fieldPoint(b.length() - 3, 1);
            pl.teleportTo(in.x, in.y, in.z);
            return "área protegida=" + b.protectedGoal() + " (1 = gol do time B)";
        }));
        ctx.waitTicks(4);
        say("v371 goleiro depois: " + server.computeOnServer(s -> {
            var b = ball(s);
            var pl = s.getPlayerList().getPlayers().get(0);
            return "pessoa do time A dentro da área=" + b.inBox(1, pl.position());
        }));
        ctx.waitTicks(30);
        say("v371 aldeões do time A na área do goleiro: " + server.computeOnServer(s -> {
            var b = ball(s);
            return s.overworld().getEntities(ModEntities.RAVER, r -> b.teamOf(r) == 0 && b.inBox(1, r.position())).size() + " (goleiro ainda com a bola=" + (b.keeperHold() != null) + ")";
        }));
        // ---- 3.7.1: lateral: o adversário fica a 4 blocos
        say("v371 lateral: " + server.computeOnServer(s -> {
            var b = ball(s);
            var pl = s.getPlayerList().getPlayers().get(0);
            b.forcePlay();
            Vec3 spot = b.fieldPoint(b.length() * 0.5, b.halfWidth() - 0.4);
            b.setRestart(s.overworld(), com.boombox.entity.Ball.THROW_IN, 1, spot, false);
            pl.teleportTo(spot.x + 1, spot.y, spot.z);
            return "lateral do time B";
        }));
        ctx.waitTicks(4);
        say("v371 lateral depois: " + server.computeOnServer(s -> {
            var b = ball(s);
            var pl = s.getPlayerList().getPlayers().get(0);
            return String.format(Locale.ROOT, "pessoa do time A a %.1f blocos da bola", Math.hypot(pl.getX() - b.restartSpot().x, pl.getZ() - b.restartSpot().z));
        }));
        ctx.waitTicks(40);
        say("v371 lateral aldeões: " + server.computeOnServer(s -> {
            var b = ball(s);
            double min = 99;
            for (var r : s.overworld().getEntities(ModEntities.RAVER, r -> b.teamOf(r) == 0)) min = Math.min(min, r.position().distanceTo(b.restartSpot()));
            return String.format(Locale.ROOT, "aldeão do time A mais perto da cobrança: %.1f blocos (parada=%d)", min, b.restartKind());
        }));
        // ---- vôlei: contra o amigo
        server.runCommand("forceload add -60 40 0 100");
        look(ctx, server, new Vec3(-29.5, -55, 72.5), 160f, 30f);
        ctx.waitTicks(40);
        server.runCommand("place template resenhacraft:volei_praia -40 -61 60");
        ctx.waitTicks(60);
        say("v37 vôlei contra: " + server.computeOnServer(s -> {
            var v = s.overworld().getEntities(ModEntities.VOLLEYBALL, e -> true).get(0);
            var pl = s.getPlayerList().getPlayers().get(0);
            pl.teleportTo(-35.5, -60, 66.5);
            v.setup(pl, com.boombox.entity.Sports.AMISTOSO, "", 0);
            var rival = net.fabricmc.fabric.api.entity.FakePlayer.get(s.overworld(), new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "Rival"));
            v.setup(rival, com.boombox.entity.Sports.CONTRA, "", 0);
            long ladoB = s.overworld().getEntities(ModEntities.RAVER, r -> v.sideOf(r) == 1).size();
            long ladoA = s.overworld().getEntities(ModEntities.RAVER, r -> v.sideOf(r) == 0).size();
            return "lado do rival=" + v.sideOf(rival) + " aldeões do lado dele=" + ladoB + " do seu lado=" + ladoA + " pessoas=" + v.humanCount();
        }));
        // ---- sinuca: duas pessoas na chave, jogador contra jogador na semi
        server.runCommand("forceload add 20 30 70 90");
        server.runCommand("place template resenhacraft:ze_bar 30 -61 40");
        ctx.waitTicks(60);
        say("v37 sinuca: " + server.computeOnServer(s -> {
            var pl = s.getPlayerList().getPlayers().get(0);
            com.boombox.bar.SinucaBlockEntity t = null;
            for (var p : net.minecraft.core.BlockPos.betweenClosed(new net.minecraft.core.BlockPos(20, -64, 30), new net.minecraft.core.BlockPos(70, -50, 90))) {
                if (s.overworld().getBlockEntity(p) instanceof com.boombox.bar.SinucaBlockEntity st) { t = st; break; }
            }
            if (t == null) return "sem mesa";
            pl.teleportTo(t.getBlockPos().getX() + 0.5, t.getBlockPos().getY(), t.getBlockPos().getZ() + 2.5);
            var rival = net.fabricmc.fabric.api.entity.FakePlayer.get(s.overworld(), new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "Rival"));
            t.startTournament(pl);
            boolean entrou = t.startTournament(rival);
            String q = "rival entrou=" + entrou + " quartas: " + String.join(", ", java.util.Arrays.copyOf(t.bracket, 8));
            String m1 = " | mesa 1: " + t.tableLabel();
            t.testResult(s.overworld(), true);
            String m2 = " | mesa 2: " + t.tableLabel();
            t.testResult(s.overworld(), true);
            String m3 = " | mesa 3 (" + com.boombox.bar.SinucaBlockEntity.stageName(t.tourStage) + "): " + t.tableLabel() + " contra aldeão=" + t.againstBot;
            t.testResult(s.overworld(), false);
            String m4 = " | mesa 4 (" + com.boombox.bar.SinucaBlockEntity.stageName(t.tourStage) + "): " + t.tableLabel();
            t.testResult(s.overworld(), true);
            String fim = " | rolando=" + t.tournamentRunning() + " campeão=" + t.bracket[14];
            t.sendBracket(pl);
            return q + m1 + m2 + m3 + m4 + fim;
        }));
        ctx.waitTicks(20);
        ctx.takeScreenshot("v37_sinuca_tela");
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        // tecla da tabela (J) perto da mesa: abre a mesma tela
        server.runOnServer(s -> com.boombox.entity.Sports.openTable(s.getPlayerList().getPlayers().get(0), s.overworld()));
        ctx.waitTicks(10);
        say("v37 tecla J: tela aberta=" + ctx.computeOnClient(mc -> mc.gui.screen() == null ? "nenhuma" : mc.gui.screen().getClass().getSimpleName()));
    }

    private static Vec3 ball0(TestServerContext server) {
        return server.computeOnServer(s -> ball(s).position());
    }

    private static final net.minecraft.core.BlockPos[] BOARD = {null};
    private static final net.minecraft.core.Direction[] BOARD_DIR = {null};

    // =====================================================================  3.9
    private static com.boombox.entity.Ball ballNear(net.minecraft.server.MinecraftServer s, Vec3 at, double r, java.util.function.Predicate<com.boombox.entity.Ball> f) {
        var l = s.overworld().getEntities(ModEntities.BALL, e -> e.position().distanceTo(at) < r && f.test(e));
        l.sort((a, b) -> Double.compare(a.position().distanceTo(at), b.position().distanceTo(at)));
        return l.isEmpty() ? null : l.get(0);
    }

    /** Chuta a bola (como a pessoa) para um ponto, com uma curva baixa. */
    private static void shootAt(com.boombox.entity.Ball b, net.minecraft.server.level.ServerPlayer pl, Vec3 target) {
        Vec3 from = b.position();
        double dx = target.x - from.x, dz = target.z - from.z, d = Math.hypot(dx, dz);
        double sp = 1.35;
        double t = d / (sp * 0.97);
        double vy = ((target.y - from.y) + 0.5 * 0.045 * t * t) / t;
        b.kick(pl, new Vec3(dx / d * sp, vy, dz / d * sp));
    }

    /** 3.9 (mundo plano): estádios, treino de cobrança, VAR, gol de placa, craque e pelada na rua. */
    private static String sv(TestServerContext server, java.util.function.Function<net.minecraft.server.MinecraftServer, String> f) {
        return server.computeOnServer(f::apply);
    }

    /** Acha um terreno que serve perto do centro da vila (para um terreno de "lot" blocos). */
    private static BlockPos lotNear(net.minecraft.server.level.ServerLevel sl, BlockPos c, int lot, int r0) {
        for (int r = r0; r <= 150; r += 9) {
            for (int a = 0; a < 20; a++) {
                int x = c.getX() + (int) (Math.cos(a * Math.PI / 10) * r), z = c.getZ() + (int) (Math.sin(a * Math.PI / 10) * r);
                if (!sl.isLoaded(new BlockPos(x, 64, z))) continue;
                int y = sl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                BlockPos p = new BlockPos(x, y, z);
                if (com.boombox.village.Casas.check(sl, p, lot) == null) return p;
            }
        }
        return null;
    }

    /** 4.0: casa própria refeita (obra com materiais, construir sozinho, vila que cresce), TV e controle remoto. */
    private void v40(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(st -> st.setSeed("3720")).create()) {
            TestServerContext server = sp.getServer();
            server.runCommand("gamerule spawn_monsters false");
            server.runCommand("gamemode creative @a");
            server.runCommand("time set 6000");
            server.runCommand("gamerule advance_time false");
            String v = sv(server, s -> {
                var sl = s.overworld();
                var hit = sl.getChunkSource().getGenerator().findNearestMapStructure(sl,
                        sl.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE).getOrThrow(net.minecraft.tags.StructureTags.VILLAGE),
                        new BlockPos(0, 64, 0), 40, false);
                return hit == null ? null : hit.getFirst().getX() + " " + hit.getFirst().getZ();
            });
            int vx = Integer.parseInt(v.split(" ")[0]), vz = Integer.parseInt(v.split(" ")[1]);
            server.runCommand(String.format(Locale.ROOT, "tp @a %d 140 %d", vx, vz));
            ctx.waitTicks(200);
            sv(server, s -> {
                var sl = s.overworld();
                var pl = s.getPlayerList().getPlayers().get(0);
                var info = com.boombox.village.Villages.nearest(sl, pl.blockPosition());
                pl.teleportTo(info.center().getX() + 0.5, sl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, info.center().getX(), info.center().getZ()) + 1, info.center().getZ() + 0.5);
                return "";
            });
            ctx.waitTicks(250);
            // ---- imagens do catálogo
            System.out.println("[BoomboxTest] v40 imagens: " + sv(server, s -> {
                StringBuilder sb = new StringBuilder();
                for (var p : com.boombox.village.Plantas.all(s.overworld())) {
                    if (p.local) continue;
                    long t0 = System.nanoTime();
                    int n = com.boombox.village.Plantas.preview(p).length;
                    sb.append(p.id).append('=').append(n).append("b/").append((System.nanoTime() - t0) / 1_000_000).append("ms ");
                }
                return sb.toString();
            }));
            // ---- obra do pedreiro (sobrevivência): paga, terreno, falta material, põe material, fica pronta
            String r1 = sv(server, s -> {
                var sl = s.overworld();
                var pl = s.getPlayerList().getPlayers().get(0);
                pl.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                pl.getAbilities().mayfly = true; pl.getAbilities().flying = true; pl.onUpdateAbilities();
                pl.getInventory().clearContent();
                var pla = com.boombox.village.Plantas.get(sl, "kogtyv_persa_pequena_1");
                pl.getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD, pla.price));
                com.boombox.village.Casas.buy(pl, "kogtyv_persa_pequena_1\t0");
                var info = com.boombox.village.Villages.nearest(sl, pl.blockPosition());
                BlockPos c = lotNear(sl, info.center(), pla.lot, 30);
                if (c == null) return "nenhum terreno";
                pl.teleportTo(sl, c.getX() + 0.5, c.getY() + 3, c.getZ() + pla.lot / 2 + 4.5, java.util.Set.of(), 180f, 30f, true);
                pl.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, findPlanta(pl));
                BlockPos click = new BlockPos(c.getX(), c.getY() - 1, c.getZ() + pla.lot / 2);
                com.boombox.village.Casas.useOn(pl, click);
                com.boombox.village.Casas.useOn(pl, click);
                return "terreno " + c.toShortString() + " esmeraldas sobrando=" + com.boombox.WorldStats.countEmeralds(pl) + " obras: " + com.boombox.village.Casas.obrasInfo(s);
            });
            System.out.println("[BoomboxTest] v40 obra: " + r1);
            ctx.waitTicks(300);
            System.out.println("[BoomboxTest] v40 obra sem material: " + sv(server, s -> com.boombox.village.Casas.obrasInfo(s)));
            // põe a lista inteira no depósito (aos poucos, o barril tem 27 lugares)
            for (int round = 0; round < 12; round++) {
                String st = sv(server, s -> {
                    var sl = s.overworld();
                    var o = com.boombox.village.Casas.get(s).obras().stream().filter(x -> x.mode() == 0 && !x.done()).findFirst().orElse(null);
                    if (o == null) return "pronta";
                    var pla = com.boombox.village.Plantas.get(sl, o.plantaId());
                    if (!(sl.getBlockEntity(o.deposit()) instanceof net.minecraft.world.Container dep)) return "sem depósito em " + o.deposit();
                    // o que falta daqui para a frente
                    java.util.Map<net.minecraft.world.item.Item, Integer> need = new java.util.LinkedHashMap<>();
                    for (int i = o.progress(); i < pla.blocks.size(); i++) {
                        var it = com.boombox.village.Plantas.material(pla.blocks.get(i).state());
                        if (it != net.minecraft.world.item.Items.AIR) need.merge(it, com.boombox.village.Plantas.count(pla.blocks.get(i).state()), Integer::sum);
                    }
                    int slot = 0;
                    for (int i = 0; i < dep.getContainerSize(); i++) dep.setItem(i, net.minecraft.world.item.ItemStack.EMPTY);
                    for (var e : need.entrySet()) {
                        int n = e.getValue();
                        while (n > 0 && slot < dep.getContainerSize()) {
                            int k = Math.min(n, e.getKey().getDefaultMaxStackSize());
                            dep.setItem(slot++, new net.minecraft.world.item.ItemStack(e.getKey(), k));
                            n -= k;
                        }
                    }
                    return "bloco " + o.progress() + "/" + pla.total + " faltam " + need.size() + " tipos";
                });
                System.out.println("[BoomboxTest] v40 depósito " + round + ": " + st);
                if (st.equals("pronta")) break;
                ctx.waitTicks(200);
            }
            System.out.println("[BoomboxTest] v40 obra fim: " + sv(server, s -> com.boombox.village.Casas.obrasInfo(s)));
            ctx.takeScreenshot("v40_obra_pronta");
            // ---- construir sozinho
            String r2 = sv(server, s -> {
                var sl = s.overworld();
                var pl = s.getPlayerList().getPlayers().get(0);
                pl.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                var pla = com.boombox.village.Plantas.get(sl, "kogtyv_persa_pequena_2");
                com.boombox.village.Casas.buy(pl, "kogtyv_persa_pequena_2\t1");
                var info = com.boombox.village.Villages.nearest(sl, pl.blockPosition());
                BlockPos c = lotNear(sl, info.center(), pla.lot, 40);
                if (c == null) return "nenhum terreno";
                pl.teleportTo(sl, c.getX() + 0.5, c.getY() + 3, c.getZ() + pla.lot / 2 + 4.5, java.util.Set.of(), 180f, 30f, true);
                pl.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, findPlanta(pl));
                var fp0 = com.boombox.village.Casas.footprint(pla, BlockPos.ZERO, net.minecraft.core.Direction.SOUTH);
                BlockPos click = new BlockPos(c.getX(), c.getY() - 1, c.getZ() + fp0.getZSpan() / 2 + 1);
                BlockPos cc = click.relative(net.minecraft.core.Direction.NORTH, fp0.getZSpan() / 2 + 1).above();
                String why = com.boombox.village.Casas.check(sl, com.boombox.village.Casas.footprint(pla, cc, net.minecraft.core.Direction.SOUTH), false);
                com.boombox.village.Casas.useOn(pl, click);
                com.boombox.village.Casas.useOn(pl, click);
                return "terreno " + c.toShortString() + " check=" + why + " dir=" + pl.getDirection() + " " + com.boombox.village.Casas.obrasInfo(s);
            });
            System.out.println("[BoomboxTest] v40 sozinho: " + r2);
            ctx.waitTicks(120);
            ctx.takeScreenshot("v40_guias");
            for (int k = 0; k < 40; k++) {
                // "a pessoa" põe os blocos da camada atual (no lugar certo)
                String st = sv(server, s -> {
                    var sl = s.overworld();
                    var o = com.boombox.village.Casas.get(s).obras().stream().filter(x -> x.mode() == 1).findFirst().orElse(null);
                    if (o == null) return "sem obra";
                    if (o.done()) return "pronta";
                    var pla = com.boombox.village.Plantas.get(sl, o.plantaId());
                    if (o.phase() == 0) return "limpando";
                    int guides = com.boombox.village.Casas.guideCount(o);
                    int layer = pla.blocks.get(Math.min(o.progress(), pla.blocks.size() - 1)).pos().getY();
                    var stg = new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings().setRotation(net.minecraft.world.level.block.Rotation.values()[o.rot()]);
                    int placed = 0;
                    for (var info : pla.blocks) {
                        if (info.pos().getY() != layer) continue;
                        if (com.boombox.village.Plantas.material(info.state()) == net.minecraft.world.item.Items.AIR) continue;
                        BlockPos at = o.origin().offset(net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.calculateRelativePosition(stg, info.pos()));
                        sl.setBlock(at, info.state().rotate(net.minecraft.world.level.block.Rotation.values()[o.rot()]), 2);
                        placed++;
                    }
                    return "camada " + layer + " guias=" + guides + " pus " + placed + " progresso " + o.progress() + "/" + pla.total;
                });
                if (k < 4 || k % 5 == 0 || st.equals("pronta")) System.out.println("[BoomboxTest] v40 sozinho " + k + ": " + st);
                if (st.equals("pronta")) break;
                ctx.waitTicks(25);
            }
            // ---- vila que cresce (um "dia" de 200 tiques no teste)
            String g0 = sv(server, s -> {
                com.boombox.village.Casas.growEvery = 200;
                var sl = s.overworld();
                var pl = s.getPlayerList().getPlayers().get(0);
                var info = com.boombox.village.Villages.nearest(sl, pl.blockPosition());
                pl.teleportTo(info.center().getX() + 0.5, sl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, info.center().getX(), info.center().getZ()) + 1, info.center().getZ() + 0.5);
                return "aldeões=" + sl.getEntitiesOfClass(net.minecraft.world.entity.npc.villager.Villager.class, new net.minecraft.world.phys.AABB(info.center()).inflate(96, 40, 96)).size();
            });
            ctx.waitTicks(1400);
            System.out.println("[BoomboxTest] v40 vila cresce: antes " + g0 + " depois " + sv(server, s -> {
                var sl = s.overworld();
                var pl = s.getPlayerList().getPlayers().get(0);
                var info = com.boombox.village.Villages.nearest(sl, pl.blockPosition());
                return "aldeões=" + sl.getEntitiesOfClass(net.minecraft.world.entity.npc.villager.Villager.class, new net.minecraft.world.phys.AABB(info.center()).inflate(96, 40, 96)).size()
                        + " casas da vila=" + com.boombox.village.Casas.grown(s, info.id()) + " obras: " + com.boombox.village.Casas.obrasInfo(s);
            }));
            // ---- TV e controle remoto
            String tv = sv(server, s -> {
                var sl = s.overworld();
                var pl = s.getPlayerList().getPlayers().get(0);
                BlockPos base = pl.blockPosition().offset(6, 0, 0);
                BlockPos tvp = base, spk = base.offset(4, 0, 0);
                sl.setBlock(tvp, com.boombox.ModBlocks.BLOCKS.get(com.boombox.SpeakerType.TV_MEDIUM).defaultBlockState(), 3);
                sl.setBlock(spk, com.boombox.ModBlocks.BLOCKS.get(com.boombox.SpeakerType.PARTY_SMALL).defaultBlockState(), 3);
                var remote = new net.minecraft.world.item.ItemStack(com.boombox.bar.Blocks40.CONTROLE);
                pl.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, remote);
                var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(tvp), net.minecraft.core.Direction.UP, tvp, false);
                remote.useOn(new net.minecraft.world.item.context.UseOnContext(pl, net.minecraft.world.InteractionHand.MAIN_HAND, hit));
                var paired = com.boombox.bar.Blocks40.ControleItem.paired(pl.getMainHandItem());
                boolean linked = com.boombox.server.ServerBoomboxManager.linkPair(sl, tvp, spk, pl.getUUID());
                return "pareado=" + tvp.equals(paired) + " ligada=" + linked + " controle de longe=" + com.boombox.bar.Blocks40.remoteFor(pl, tvp);
            });
            System.out.println("[BoomboxTest] v40 TV: " + tv);
        }
    }

    /** 3.10: o caminho todo numa vila de verdade: pedreiro, compra da planta, terreno, obra e casa pronta. */
    private void obra310(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(st -> st.setSeed("3720")).create()) {
            TestServerContext server = sp.getServer();
            server.runCommand("gamerule spawn_monsters false");
            server.runCommand("gamemode creative @a");
            server.runCommand("time set 6000");
            server.runCommand("gamerule advance_time false");
            String v = server.computeOnServer(s -> {
                var sl = s.overworld();
                var hit = sl.getChunkSource().getGenerator().findNearestMapStructure(sl,
                        sl.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE).getOrThrow(net.minecraft.tags.StructureTags.VILLAGE),
                        new BlockPos(0, 64, 0), 40, false);
                return hit == null ? null : hit.getFirst().getX() + " " + hit.getFirst().getZ();
            });
            System.out.println("[BoomboxTest] obra vila em " + v);
            if (v == null) return;
            int vx = Integer.parseInt(v.split(" ")[0]), vz = Integer.parseInt(v.split(" ")[1]);
            server.runCommand(String.format(Locale.ROOT, "tp @a %d 140 %d", vx, vz));
            ctx.waitTicks(300);
            // o pedreiro aparece sozinho (a pessoa está dentro da vila)
            server.computeOnServer(s -> {
                var sl = s.overworld();
                var pl = s.getPlayerList().getPlayers().get(0);
                var info = com.boombox.village.Villages.nearest(sl, pl.blockPosition());
                if (info != null) pl.teleportTo(info.center().getX() + 0.5, sl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, info.center().getX(), info.center().getZ()) + 1, info.center().getZ() + 0.5);
                return 1;
            });
            ctx.waitTicks(300);
            String ped = server.computeOnServer(s -> {
                var sl = s.overworld();
                var pl = s.getPlayerList().getPlayers().get(0);
                var info = com.boombox.village.Villages.nearest(sl, pl.blockPosition());
                if (info == null) return "sem vila";
                int auto = sl.getEntitiesOfClass(com.boombox.entity.Raver.class, pl.getBoundingBox().inflate(150), x -> x.role() == com.boombox.entity.RaverRoles.PEDREIRO).size();
                var r = com.boombox.village.Casas.ensurePedreiro(sl, info);
                if (r != null) return "pedreiros que apareceram sozinhos=" + auto + " | " + r.getName().getString() + " em " + r.blockPosition().toShortString() + " vila " + info.name();
                return "sem pedreiro: pessoa em " + pl.blockPosition().toShortString() + " centro " + info.center().toShortString() + " carregado=" + sl.isLoaded(info.center()) + " sozinhos=" + auto;
            });
            System.out.println("[BoomboxTest] obra " + ped);
            ctx.waitTicks(100);
            // compra (sem esmeralda: não deixa), depois com esmeralda
            String buy = server.computeOnServer(s -> {
                var pl = s.getPlayerList().getPlayers().get(0);
                pl.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                pl.getAbilities().mayfly = true;
                pl.getAbilities().flying = true;
                pl.onUpdateAbilities();
                pl.getInventory().clearContent();
                com.boombox.village.Casas.buy(pl, "kogtyv_persa_media_1");
                int before = countPlantas(pl);
                pl.getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD, 40));
                com.boombox.village.Casas.buy(pl, "kogtyv_persa_media_1");
                return "sem dinheiro plantas=" + before + " | pagou: plantas=" + countPlantas(pl) + " esmeraldas sobrando=" + com.boombox.WorldStats.countEmeralds(pl);
            });
            System.out.println("[BoomboxTest] obra compra: " + buy);
            // acha um terreno que serve perto da vila e marca (dois cliques)
            String lot = server.computeOnServer(s -> {
                var sl = s.overworld();
                var pl = s.getPlayerList().getPlayers().get(0);
                var info = com.boombox.village.Villages.nearest(sl, pl.blockPosition());
                java.util.Map<String, Integer> why = new java.util.TreeMap<>();
                for (int r = 30; r <= 130; r += 10) {
                    for (int a = 0; a < 16; a++) {
                        int x = info.center().getX() + (int) (Math.cos(a * Math.PI / 8) * r), z = info.center().getZ() + (int) (Math.sin(a * Math.PI / 8) * r);
                        if (!sl.isLoaded(new BlockPos(x, 64, z))) continue;
                        int y = sl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                        BlockPos c = new BlockPos(x, y, z);
                        String w = com.boombox.village.Casas.check(sl, c, 21);
                        if (w != null) { why.merge(w.substring(0, Math.min(30, w.length())), 1, Integer::sum); continue; }
                        // a pessoa fica ao sul do terreno, olhando para o norte; clica no chão na beira do terreno
                        pl.teleportTo(sl, x + 0.5, y + 3, z + 14.5, java.util.Set.of(), 180f, 30f, true);
                        BlockPos click = new BlockPos(x, y - 1, z + 10);
                        pl.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, findPlanta(pl));
                        var r1 = com.boombox.village.Casas.useOn(pl, click);
                        var r2 = com.boombox.village.Casas.useOn(pl, click);
                        return "terreno em " + c.toShortString() + " cliques " + r1 + "/" + r2 + " obras: " + com.boombox.village.Casas.obrasInfo(s) + " plantas=" + countPlantas(pl);
                    }
                }
                return "nenhum terreno serviu: " + why;
            });
            System.out.println("[BoomboxTest] obra terreno: " + lot);
            ctx.waitTicks(200);
            System.out.println("[BoomboxTest] obra andando: " + server.computeOnServer(s -> com.boombox.village.Casas.obrasInfo(s)));
            ctx.takeScreenshot("obra_andando");
            server.computeOnServer(s -> {
                com.boombox.village.Casas.hurry(s);
                return 1;
            });
            ctx.waitTicks(80);
            System.out.println("[BoomboxTest] obra fim: " + server.computeOnServer(s -> com.boombox.village.Casas.obrasInfo(s)
                    + " conquista=" + s.getPlayerList().getPlayers().get(0).getAdvancements().getOrStartProgress(s.getAdvancements().get(com.boombox.BoomboxMod.id("casa_propria"))).isDone()));
            ctx.takeScreenshot("obra_pronta");
        }
    }

    private static int countPlantas(net.minecraft.server.level.ServerPlayer pl) {
        int n = 0;
        for (int i = 0; i < pl.getInventory().getContainerSize(); i++) if (com.boombox.village.Casas.plantaModel(pl.getInventory().getItem(i)) != null) n += pl.getInventory().getItem(i).getCount();
        return n;
    }

    private static net.minecraft.world.item.ItemStack findPlanta(net.minecraft.server.level.ServerPlayer pl) {
        for (int i = 0; i < pl.getInventory().getContainerSize(); i++) {
            var it = pl.getInventory().getItem(i);
            if (com.boombox.village.Casas.plantaModel(it) != null) {
                pl.getInventory().setItem(i, net.minecraft.world.item.ItemStack.EMPTY);
                return it;
            }
        }
        return net.minecraft.world.item.ItemStack.EMPTY;
    }

    /** Base natural: casa levantada (aterro) e casa encaixada (corte) num mundo normal; chão com as camadas do lugar. */
    private static void natural(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(st -> st.setSeed("3720")).create()) {
            TestServerContext server = sp.getServer();
            server.runCommand("gamerule spawn_monsters false");
            server.runCommand("time set noon");
            server.runCommand("weather clear");
            server.runCommand("gamemode creative @a");
            ctx.runOnClient(mc -> mc.options.renderDistance().set(12));
            // acha dois lugares em terra firme (sem água num raio de 24), longe da vila do teste
            int[][] spots = new int[2][];
            int[] from = {-690, -510};
            for (int n = 0; n < 2; n++) {
                server.runCommand("tp @a " + from[0] + " 130 " + from[1]);
                ctx.waitTicks(140);
                final int[] f0 = from.clone();
                final int[] prev = n == 0 ? null : spots[0];
                final int nn = n;
                int[] got = server.computeOnServer(s -> {
                    var sl = s.overworld();
                    for (int r = 0; r < 150; r += 8) {
                        for (int a2 = 0; a2 < Math.max(1, r / 2); a2++) {
                            double ang = a2 * 2 * Math.PI / Math.max(1, r / 2);
                            int x = f0[0] + (int) (Math.cos(ang) * r), z = f0[1] + (int) (Math.sin(ang) * r);
                            if (prev != null && Math.abs(prev[0] - x) + Math.abs(prev[1] - z) < 80) continue;
                            boolean dry = true;
                            int lo = 999, hi = -999;
                            for (int dx = -24; dx <= 24 && dry; dx += 4) for (int dz = -24; dz <= 36 && dry; dz += 4) {
                                if (!sl.isLoaded(new BlockPos(x + dx, 64, z + dz))) { dry = false; break; }
                                int y = sl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x + dx, z + dz);
                                if (!sl.getFluidState(new BlockPos(x + dx, y - 1, z + dz)).isEmpty()) dry = false;
                                lo = Math.min(lo, y); hi = Math.max(hi, y);
                            }
                            if (!dry || hi - lo > 16) continue;
                            int cy = sl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                            if (com.boombox.village.Casas.check(sl, new BlockPos(x, cy, z), 40) != null) continue;
                            return new int[]{x, z, nn == 0 ? 7 : -6};
                        }
                    }
                    return null;
                });
                if (got == null) { System.out.println("[BoomboxTest] natural: sem lugar " + n); return; }
                spots[n] = got;
                from = new int[]{got[0] + 110, got[1]};
            }
            System.out.println("[BoomboxTest] natural lugares: " + java.util.Arrays.deepToString(spots));
            String[] ids = {"kogtyv_persa_media_1", "kogtyv_casa_de_esquina_1"};
            for (int i = 0; i < 2; i++) {
                int sx = spots[i][0], sz = spots[i][1], up = spots[i][2];
                String id = ids[i];
                server.runCommand("tp @a " + sx + " 120 " + (sz + 30));
                ctx.waitTicks(100);
                String r = server.computeOnServer(s -> {
                    var sl = s.overworld();
                    var pl = s.getPlayerList().getPlayers().get(0);
                    int gy = sl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, sx, sz + 12);
                    BlockPos click;
                    if (up > 0) {
                        // pilar: clica no alto dele -> a casa fica 'up' blocos acima do chão
                        for (int y = gy; y < gy + up; y++) sl.setBlock(new BlockPos(sx, y, sz + 12), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
                        click = new BlockPos(sx, gy + up - 1, sz + 12);
                    } else {
                        // buraco: clica no fundo -> a casa fica encaixada abaixo do chão
                        for (int y = gy + up; y < gy; y++) sl.setBlock(new BlockPos(sx, y, sz + 12), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                        click = new BlockPos(sx, gy + up - 1, sz + 12);
                    }
                    com.boombox.village.Casas.buy(pl, id + "\t0");
                    pl.teleportTo(sl, sx + 0.5, click.getY() + 2, sz + 16.5, java.util.Set.of(), 180f, 30f, true);
                    pl.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, findPlanta(pl));
                    com.boombox.village.Casas.useOn(pl, click);
                    com.boombox.village.Casas.useOn(pl, click);
                    return "chão=" + gy + " clique=" + click.getY() + " obras: " + com.boombox.village.Casas.obrasInfo(s);
                });
                System.out.println("[BoomboxTest] natural " + id + ": " + r);
            }
            for (int k = 0; k < 12; k++) {
                ctx.waitTicks(200);
                String st = server.computeOnServer(s -> com.boombox.village.Casas.obrasInfo(s));
                if (!st.contains("fase")) break;
            }
            System.out.println("[BoomboxTest] natural fim: " + server.computeOnServer(s -> com.boombox.village.Casas.obrasInfo(s)));
            // camadas que ele usou e um corte para ver o que tem embaixo
            String layers = server.computeOnServer(s -> {
                var sl = s.overworld();
                StringBuilder sb = new StringBuilder();
                for (var o : com.boombox.village.Casas.get(s).obras()) {
                    sb.append(o.plantaId()).append(": ");
                    BlockPos c = o.origin();
                    int x = c.getX() - 3, z = c.getZ() - 3;
                    int top = sl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                    for (int y = top - 1; y > top - 14; y--) sb.append(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(sl.getBlockState(new BlockPos(x, y, z)).getBlock()).getPath()).append(',');
                    sb.append(" | ");
                }
                return sb.toString();
            });
            System.out.println("[BoomboxTest] natural camadas: " + layers);
            for (int i = 0; i < 2; i++) {
                int sx = spots[i][0], sz = spots[i][1];
                look(ctx, server, new Vec3(sx - 28.5, 100, sz + 40.5), 215f, 28f);
                ctx.waitTicks(60);
                server.computeOnServer(s -> {
                    var pl = s.getPlayerList().getPlayers().get(0);
                    int y = s.overworld().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, sx, sz);
                    pl.teleportTo(s.overworld(), sx - 26.5, y + 16, sz + 34.5, java.util.Set.of(), 215f, 25f, true);
                    return 1;
                });
                ctx.waitTicks(60);
                ctx.takeScreenshot("natural_" + ids[i]);
            }
        }
    }

    /** Livro de Casas (taxa do pedreiro pelo livro, sem taxa falando com ele) e o ovo do pedreiro. */
    private static void livro(ClientGameTestContext ctx, TestServerContext server) {
        server.runCommand("gamemode survival @a");
        server.runCommand("tp @a 0 -59 0");
        ctx.waitTicks(40);
        String r = server.computeOnServer(s -> {
            var sl = s.overworld();
            var pl = s.getPlayerList().getPlayers().get(0);
            var planta = com.boombox.village.Plantas.get(sl, "kogtyv_persa_media_1");
            StringBuilder sb = new StringBuilder("preço=" + planta.price + " taxa=" + com.boombox.village.Casas.fee(planta));
            pl.getInventory().clearContent();
            pl.getInventory().setItem(5, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD, 64));
            pl.getInventory().setItem(6, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD, 64));
            pl.getInventory().setItem(7, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD, 64));
            // pelo livro
            pl.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(com.boombox.village.CasaItems.LIVRO_CASAS));
            pl.getMainHandItem().use(sl, pl, net.minecraft.world.InteractionHand.MAIN_HAND);
            int e0 = com.boombox.WorldStats.countEmeralds(pl);
            com.boombox.village.Casas.buy(pl, "kogtyv_persa_media_1	0");
            int e1 = com.boombox.WorldStats.countEmeralds(pl);
            sb.append(" | livro pedreiro pagou=").append(e0 - e1);
            com.boombox.village.Casas.buy(pl, "kogtyv_persa_media_1	1");
            int e2 = com.boombox.WorldStats.countEmeralds(pl);
            sb.append(" livro eu-construo pagou=").append(e1 - e2);
            // falando com o pedreiro
            com.boombox.village.Casas.open(pl);
            com.boombox.village.Casas.buy(pl, "kogtyv_persa_media_1	0");
            int e3 = com.boombox.WorldStats.countEmeralds(pl);
            sb.append(" | direto pedreiro pagou=").append(e2 - e3);
            // ovo
            var egg = new net.minecraft.world.item.ItemStack(com.boombox.village.CasaItems.PEDREIRO_EGG);
            pl.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, egg);
            var hit = new net.minecraft.world.phys.BlockHitResult(new Vec3(3.5, -60, 3.5), net.minecraft.core.Direction.UP, new BlockPos(3, -61, 3), false);
            egg.useOn(new net.minecraft.world.item.context.UseOnContext(pl, net.minecraft.world.InteractionHand.MAIN_HAND, hit));
            int peds = sl.getEntitiesOfClass(com.boombox.entity.Raver.class, new net.minecraft.world.phys.AABB(new BlockPos(3, -60, 3)).inflate(3),
                    rv -> rv.role() == com.boombox.entity.RaverRoles.PEDREIRO).size();
            sb.append(" | ovo: pedreiros=").append(peds).append(" ovo gasto=").append(pl.getMainHandItem().isEmpty());
            return sb.toString();
        });
        System.out.println("[BoomboxTest] livro: " + r);
        look(ctx, server, new Vec3(3.5, -59, 7.5), 180f, 10f);
        ctx.waitTicks(30);
        ctx.takeScreenshot("ovo_pedreiro");
        ctx.runOnClient(mc -> {
            mc.player.getInventory().setItem(0, new net.minecraft.world.item.ItemStack(com.boombox.village.CasaItems.LIVRO_CASAS));
            mc.player.getInventory().setItem(1, new net.minecraft.world.item.ItemStack(com.boombox.village.CasaItems.PEDREIRO_EGG));
        });
        ctx.waitTicks(10);
        ctx.takeScreenshot("itens_livro_ovo");
    }

    /** Fotos dos cômodos que o pedreiro mobiliou (casas que vieram vazias ou com cômodos vazios). */
    private static void intShots(ClientGameTestContext ctx, TestServerContext server) {
        server.runCommand("gamemode spectator @a");
        server.runCommand("time set noon");
        server.runCommand("effect give @a night_vision infinite 0 true");
        java.util.List<String> ids = server.computeOnServer(s -> {
            java.util.List<String> l = new java.util.ArrayList<>();
            for (var pl : com.boombox.village.Plantas.all(s.overworld())) if (pl.furnishedPieces > 0 && !pl.spots.isEmpty() && pl.sx * pl.sz < 5000) l.add(pl.id);
            return l;
        });
        System.out.println("[BoomboxTest] intshots casas: " + ids);
        int shot = 0;
        for (int h = 0; h < ids.size() && shot < 27; h++) {
            String id = ids.get(h);
            int bx = h * 120;
            server.runCommand("tp @a " + bx + " -40 0");
            ctx.waitTicks(60);
            java.util.List<double[]> views = server.computeOnServer(s -> {
                var sl = s.overworld();
                var pl = com.boombox.village.Plantas.get(sl, id);
                var box = com.boombox.village.Casas.testBuild(sl, id, new BlockPos(bx, -60, 0), net.minecraft.core.Direction.SOUTH);
                java.util.List<double[]> v = new java.util.ArrayList<>();
                BlockPos origin = new BlockPos(box.minX(), box.minY(), box.minZ());
                for (Object[] sp : pl.spots) {
                    BlockPos tp = origin.offset((BlockPos) sp[0]);
                    var front = (net.minecraft.core.Direction) sp[1];
                    BlockPos eye = tp.relative(front, 3);
                    float yaw = front.getOpposite().toYRot();
                    v.add(new double[]{eye.getX() + 0.5, eye.getY() + 0.6, eye.getZ() + 0.5, yaw});
                }
                return v;
            });
            for (int k = 0; k < views.size() && k < 4; k++) {
                double[] vw = views.get(k);
                look(ctx, server, new Vec3(vw[0], vw[1], vw[2]), (float) vw[3], 22f);
                ctx.waitTicks(25);
                ctx.takeScreenshot("int_" + h + "_" + k + "_" + id.replaceAll("[^a-zA-Z0-9]", "").substring(0, Math.min(14, id.replaceAll("[^a-zA-Z0-9]", "").length())));
                shot++;
            }
        }
    }

    /** Estudo: que blocos as casas baixadas usam por dentro (perto do chão dos cômodos) e em que vizinhança. */
    private static void refInterior(ClientGameTestContext ctx, TestServerContext server) {
        String rep = server.computeOnServer(s -> {
            java.util.Map<String, Integer> all = new java.util.TreeMap<>();
            java.util.Map<String, Integer> pairs = new java.util.HashMap<>();
            StringBuilder sb = new StringBuilder();
            for (var pl : com.boombox.village.Plantas.all(s.overworld())) {
                if (!pl.local) continue;
                java.util.Map<Long, net.minecraft.world.level.block.state.BlockState> occ = new java.util.HashMap<>();
                for (var i : pl.blocks) occ.put(i.pos().asLong(), i.state());
                java.util.Map<String, Integer> mine = new java.util.HashMap<>();
                for (var i : pl.blocks) {
                    var st = i.state();
                    if (st.isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO) && !st.hasBlockEntity()) continue;
                    // dentro de casa: tem telhado em cima (até 8) e chão firme até 3 abaixo
                    boolean roof = false, floor = false;
                    for (int k = 1; k <= 8 && !roof; k++) roof = occ.containsKey(i.pos().above(k).asLong());
                    for (int k = 1; k <= 3 && !floor; k++) {
                        var b = occ.get(i.pos().below(k).asLong());
                        floor = b != null && b.isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
                    }
                    if (!roof || !floor) continue;
                    String n = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(st.getBlock()).getPath()
                            .replaceAll("^(oak|spruce|birch|jungle|acacia|dark_oak|mangrove|cherry|bamboo|crimson|warped|pale_oak|stone|cobblestone|stone_brick|quartz|smooth_quartz|sandstone|brick|deepslate_tile|polished_andesite|polished_deepslate|blackstone|mud_brick|polished_blackstone|nether_brick|smooth_stone|granite|diorite|andesite|mossy_cobblestone|prismarine|end_stone_brick|cut_copper|tuff|polished_tuff|tuff_brick|resin_brick|white|orange|magenta|light_blue|yellow|lime|pink|gray|light_gray|cyan|purple|blue|brown|green|red|black)_", "*_");
                    if (n.contains("door") && !n.contains("trapdoor")) continue;
                    if (n.contains("glass") || n.contains("pane") || n.endsWith("_wall") || n.equals("ladder") || n.contains("vine") || n.contains("leaves")) continue;
                    String key = n;
                    if (st.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.HALF)) key += "[" + st.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HALF) + "]";
                    if (st.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.SLAB_TYPE)) key += "[" + st.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.SLAB_TYPE) + "]";
                    if (st.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN)) key += st.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN) ? "[open]" : "";
                    mine.merge(key, 1, Integer::sum);
                    all.merge(key, 1, Integer::sum);
                    // o que fica em cima / ao lado (para entender a montagem: mesa = cerca + placa, poltrona = escada + alçapão...)
                    var up = occ.get(i.pos().above().asLong());
                    if (up != null) {
                        String u = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(up.getBlock()).getPath().replaceAll("^[a-z]+_(?=(stairs|slab|trapdoor|fence|pressure_plate|button|sign|hanging_sign|planks)$)", "*_");
                        pairs.merge(n.replaceAll("\\[.*", "") + " + em cima " + u, 1, Integer::sum);
                    }
                }
                sb.append(String.format("%n  %s: %s", pl.name, mine.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(14).map(e -> e.getKey() + "=" + e.getValue()).toList()));
            }
            sb.append("\n  TOTAL: ").append(all.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(70).map(e -> e.getKey() + "=" + e.getValue()).toList());
            sb.append("\n  EMPILHADOS: ").append(pairs.entrySet().stream().filter(e -> !e.getKey().contains("+ em cima air")).sorted((x, y) -> y.getValue() - x.getValue()).limit(60).map(e -> e.getKey() + "=" + e.getValue()).toList());
            return sb.toString();
        });
        System.out.println("[BoomboxTest] refint:" + rep);
    }

    /** Revisão: o que cada casa tem por dentro (camas, sofá, TV, mesa, baús...) e quantos móveis o pedreiro pôs. */
    private static void interior(ClientGameTestContext ctx, TestServerContext server) {
        String rep = server.computeOnServer(s -> {
            StringBuilder sb = new StringBuilder();
            for (var pl : com.boombox.village.Plantas.all(s.overworld())) {
                int beds = 0, sofa = 0, tv = 0, mesa = 0, cadeira = 0, chest = 0, cozinha = 0, luz = 0, tapete = 0, outros = 0;
                for (var i : pl.blocks) {
                    var b = i.state().getBlock();
                    String n = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b).toString();
                    if (b instanceof net.minecraft.world.level.block.BedBlock) beds++;
                    else if (n.contains("sofa")) sofa++;
                    else if (n.contains(":tv_") || n.contains("painel_tv") || n.contains("old_tv")) tv++;
                    else if (n.contains("mesa") || n.contains("table") && !n.contains("crafting")) mesa++;
                    else if (n.contains("cadeira") || n.contains("chair") || n.contains("stair") && false) cadeira++;
                    else if (n.contains("chest") || n.contains("barrel")) chest++;
                    else if (n.contains("crafting") || n.contains("furnace") || n.contains("smoker") || n.contains("cauldron")) cozinha++;
                    else if (n.contains("lantern") || n.contains("lamp") || n.contains("torch") || n.contains("candle")) luz++;
                    else if (n.contains("carpet")) tapete++;
                    else if (n.contains("bookshelf") || n.startsWith("minecraft:potted") || n.contains("painting") || n.contains("lectern")) outros++;
                }
                sb.append(String.format("%n  preço=%-4d %-48s interior=%-2d camas=%d sofa=%d tv=%d mesa=%d cadeira=%d bau=%d cozinha=%d luz=%d tapete=%d outros=%d  (%dx%dx%d)",
                        pl.price, pl.id, pl.interior ? 1 : 0, beds / 2, sofa, tv, mesa, cadeira, chest, cozinha, luz, tapete, outros, pl.sx, pl.sy, pl.sz));
            }
            return sb.toString();
        });
        System.out.println("[BoomboxTest] interior:" + rep);
    }

    /** TV com vídeo: a imagem aparece na tela sem o equalizador por cima. */
    private static void tvVideo(ClientGameTestContext ctx, TestServerContext server) {
        server.runCommand("gamemode creative @a");
        server.runCommand("time set 18000");
        server.runCommand("tp @a 0 -59 4");
        ctx.waitTicks(60);
        String yt = "https://www.youtube.com/watch?v=jNQXAC9IVRw";
        server.runOnServer(s -> {
            var sl = s.overworld();
            var tv = com.boombox.ModBlocks.BLOCKS.get(com.boombox.SpeakerType.TV_LARGE).defaultBlockState().setValue(com.boombox.BoomboxBlock.FACING, net.minecraft.core.Direction.SOUTH);
            sl.setBlock(new BlockPos(0, -60, 0), tv, 3);
            if (sl.getBlockEntity(new BlockPos(0, -60, 0)) instanceof BoomboxBlockEntity be)
                be.setSong(SongData.EMPTY.withSong(yt, "Me at the zoo", 19, System.currentTimeMillis() + 3000));
        });
        look(ctx, server, new Vec3(0.5, -59.2, 3.2), 180f, 8f);
        int vt = -1;
        try {
            vt = ctx.waitFor((Minecraft mc) -> com.boombox.client.VideoManager.anyFrame(), 20 * 90);
        } catch (AssertionError e) {
            System.out.println("[BoomboxTest] tvvideo: o YouTube não respondeu a tempo");
        }
        System.out.println("[BoomboxTest] tvvideo: vídeo depois de " + vt + " ticks");
        ctx.waitTicks(80);
        ctx.takeScreenshot("tv_video");
    }

    /** 4.1: casa em cima da água (chão + ponte) e no morro (o pedreiro corta). */
    private static void v41(ClientGameTestContext ctx, TestServerContext server) {
        server.runCommand("gamemode creative @a");
        server.runCommand("time set 6000");
        server.runCommand("tp @a 500 -50 40");
        ctx.waitTicks(100);
        // lago 70 x 70 (fundo 3) com margem ao sul; morro de pedra em 700,0
        server.computeOnServer(s -> {
            var sl = s.overworld();
            var water = net.minecraft.world.level.block.Blocks.WATER.defaultBlockState();
            var stone = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
            for (int x = 465; x <= 535; x++) for (int z = -35; z <= 20; z++) for (int y = -63; y <= -61; y++) sl.setBlock(new BlockPos(x, y, z), water, 2);
            for (int x = 670; x <= 730; x++) for (int z = -30; z <= 30; z++) {
                int hgt = Math.max(0, 22 - (int) Math.hypot(x - 700, z) / 1);
                hgt = Math.max(0, 22 - (int) (Math.hypot(x - 700, z) * 0.7));
                for (int y = -60; y < -60 + hgt; y++) sl.setBlock(new BlockPos(x, y, z), stone, 2);
                if (hgt > 0) sl.setBlock(new BlockPos(x, -60 + hgt, z), net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState(), 2);
            }
            return 1;
        });
        ctx.waitTicks(20);
        String w = server.computeOnServer(s -> {
            var sl = s.overworld();
            var pl = s.getPlayerList().getPlayers().get(0);
            com.boombox.village.Casas.buy(pl, "kogtyv_persa_media_1\t0");
            int y = sl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 500, -5);
            pl.teleportTo(sl, 500.5, y + 2, 10.5, java.util.Set.of(), 180f, 30f, true);
            String c = "agua y=" + y + " check=" + com.boombox.village.Casas.check(sl, new BlockPos(500, y, -5), 21) + " kind=" + com.boombox.village.Casas.siteKind(sl, new BlockPos(500, y, -5), 21);
            BlockPos click = new BlockPos(500, y - 1, 5);
            pl.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, findPlanta(pl));
            var r1 = com.boombox.village.Casas.useOn(pl, click);
            var r2 = com.boombox.village.Casas.useOn(pl, click);
            return c + " cliques " + r1 + "/" + r2 + " obras: " + com.boombox.village.Casas.obrasInfo(s);
        });
        System.out.println("[BoomboxTest] v41 " + w);
        ctx.waitTicks(1200);
        System.out.println("[BoomboxTest] v41 agua depois: " + server.computeOnServer(s -> com.boombox.village.Casas.obrasInfo(s)));
        look(ctx, server, new Vec3(470.5, -45, 30.5), 215f, 25f);
        ctx.waitTicks(40);
        ctx.takeScreenshot("v41_agua");
        look(ctx, server, new Vec3(500.5, -55, 28.5), 180f, 12f);
        ctx.waitTicks(30);
        ctx.takeScreenshot("v41_ponte");
        // morro
        server.runCommand("tp @a 700 -30 40");
        ctx.waitTicks(60);
        String m = server.computeOnServer(s -> {
            var sl = s.overworld();
            var pl = s.getPlayerList().getPlayers().get(0);
            com.boombox.village.Casas.buy(pl, "kogtyv_casa_de_esquina_1\t0");
            // clica num bloco da encosta (z = 24); o chão da casa tem que ficar nessa altura
            int y = sl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 700, 24);
            pl.teleportTo(sl, 700.5, y + 2, 26.5, java.util.Set.of(), 180f, 30f, true);
            BlockPos click = new BlockPos(700, y - 1, 24);
            pl.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, findPlanta(pl));
            String ids = "";
            var r1 = com.boombox.village.Casas.useOn(pl, click);
            var r2 = com.boombox.village.Casas.useOn(pl, click);
            return "morro clique y=" + (y - 1) + " (chão esperado " + y + ") topo=" + sl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 700, 0) + " cliques " + r1 + "/" + r2 + " obras: " + com.boombox.village.Casas.obrasInfo(s);
        });
        System.out.println("[BoomboxTest] v41 " + m);
        ctx.waitTicks(1200);
        System.out.println("[BoomboxTest] v41 morro depois: " + server.computeOnServer(s -> com.boombox.village.Casas.obrasInfo(s)
                + " topo agora=" + s.overworld().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 703, 3)));
        look(ctx, server, new Vec3(672.5, -35, 45.5), 215f, 25f);
        ctx.waitTicks(40);
        ctx.takeScreenshot("v41_morro");
    }

    /** 4.0: móveis novos, TVs, painel de TV, tela do catálogo e o interior das casas. */
    private static void moveis40(ClientGameTestContext ctx, TestServerContext server) {
        server.runCommand("gamemode creative @a");
        server.runCommand("time set 6000");
        server.runCommand("tp @a 0 -59 0");
        ctx.waitTicks(60);
        server.computeOnServer(s -> {
            var sl = s.overworld();
            var B40 = com.boombox.bar.Blocks40.class;
            int y = -60;
            // parede ao fundo (z = -6) com painéis 4 x 3 e a sala
            for (int x = -8; x <= 8; x++) for (int yy = y; yy < y + 6; yy++) sl.setBlock(new BlockPos(x, yy, -6), net.minecraft.world.level.block.Blocks.QUARTZ_BLOCK.defaultBlockState(), 3);
            for (int x = -6; x <= -3; x++) for (int yy = y + 1; yy <= y + 3; yy++)
                sl.setBlock(new BlockPos(x, yy, -5), com.boombox.bar.Blocks40.PAINEL_TV.defaultBlockState().setValue(com.boombox.bar.FacingBlock.FACING, net.minecraft.core.Direction.SOUTH), 3);
            var tvS = com.boombox.ModBlocks.BLOCKS.get(com.boombox.SpeakerType.TV_SMALL).defaultBlockState().setValue(com.boombox.BoomboxBlock.FACING, net.minecraft.core.Direction.SOUTH);
            var tvM = com.boombox.ModBlocks.BLOCKS.get(com.boombox.SpeakerType.TV_MEDIUM).defaultBlockState().setValue(com.boombox.BoomboxBlock.FACING, net.minecraft.core.Direction.SOUTH);
            var tvL = com.boombox.ModBlocks.BLOCKS.get(com.boombox.SpeakerType.TV_LARGE).defaultBlockState().setValue(com.boombox.BoomboxBlock.FACING, net.minecraft.core.Direction.SOUTH);
            sl.setBlock(new BlockPos(0, y, -4), tvS, 3);
            sl.setBlock(new BlockPos(3, y, -4), tvM, 3);
            sl.setBlock(new BlockPos(7, y, -4), tvL, 3);
            // sofás (fileira de 3 e um sozinho) olhando para as TVs
            for (int x = -1; x <= 1; x++) sl.setBlock(new BlockPos(x, y, 1), com.boombox.bar.Blocks40.SOFAS[0].defaultBlockState().setValue(com.boombox.bar.FacingBlock.FACING, net.minecraft.core.Direction.NORTH), 3);
            sl.setBlock(new BlockPos(4, y, 1), com.boombox.bar.Blocks40.SOFAS[3].defaultBlockState().setValue(com.boombox.bar.FacingBlock.FACING, net.minecraft.core.Direction.NORTH), 3);
            sl.setBlock(new BlockPos(5, y, 1), com.boombox.bar.Blocks40.SOFAS[3].defaultBlockState().setValue(com.boombox.bar.FacingBlock.FACING, net.minecraft.core.Direction.NORTH), 3);
            // mesa de jantar com cadeiras
            sl.setBlock(new BlockPos(-5, y, 2), com.boombox.bar.Blocks40.MESA_JANTAR.defaultBlockState(), 3);
            sl.setBlock(new BlockPos(-4, y, 2), com.boombox.bar.Blocks40.MESA_JANTAR.defaultBlockState(), 3);
            sl.setBlock(new BlockPos(-5, y, 1), com.boombox.bar.Blocks40.CADEIRA_JANTAR.defaultBlockState().setValue(com.boombox.bar.FacingBlock.FACING, net.minecraft.core.Direction.SOUTH), 3);
            sl.setBlock(new BlockPos(-4, y, 1), com.boombox.bar.Blocks40.CADEIRA_JANTAR.defaultBlockState().setValue(com.boombox.bar.FacingBlock.FACING, net.minecraft.core.Direction.SOUTH), 3);
            sl.setBlock(new BlockPos(-5, y, 3), com.boombox.bar.Blocks40.CADEIRA_JANTAR_BRANCA.defaultBlockState().setValue(com.boombox.bar.FacingBlock.FACING, net.minecraft.core.Direction.NORTH), 3);
            sl.setBlock(new BlockPos(-4, y, 3), com.boombox.bar.Blocks40.CADEIRA_JANTAR_BRANCA.defaultBlockState().setValue(com.boombox.bar.FacingBlock.FACING, net.minecraft.core.Direction.NORTH), 3);
            String parts = "";
            for (int x = -1; x <= 1; x++) parts += sl.getBlockState(new BlockPos(x, y, 1)).getValue(com.boombox.bar.Blocks40.PART) + " ";
            System.out.println("[BoomboxTest] moveis sofá: " + parts + "| " + sl.getBlockState(new BlockPos(4, y, 1)).getValue(com.boombox.bar.Blocks40.PART) + " " + sl.getBlockState(new BlockPos(5, y, 1)).getValue(com.boombox.bar.Blocks40.PART));
            return 1;
        });
        look(ctx, server, new Vec3(0.5, -57.5, 7.5), 180f, 15f);
        ctx.waitTicks(40);
        ctx.takeScreenshot("moveis_sala");
        look(ctx, server, new Vec3(-6.5, -58.5, 6.5), 200f, 25f);
        ctx.waitTicks(20);
        ctx.takeScreenshot("moveis_jantar");
        // tela do catálogo (abre no cliente com os dados que o servidor mandaria)
        String data = server.computeOnServer(s -> {
            var sl = s.overworld();
            StringBuilder sb = new StringBuilder("120\t0\n");
            for (var pl : com.boombox.village.Plantas.all(sl)) {
                sb.append(pl.id).append('\t').append(pl.name).append('\t').append(pl.style).append('\t').append(pl.credit).append('\t').append(pl.lot).append('\t')
                        .append(pl.price).append('\t').append(com.boombox.village.Casas.selfPrice(pl)).append('\t').append(pl.total).append('\t').append(pl.sx + " x " + pl.sz)
                        .append('\t').append(com.boombox.village.Plantas.materialsText(pl, 6)).append('\t').append(pl.about).append('\n');
            }
            return sb.toString();
        });
        String prev = server.computeOnServer(s -> "mansao\t" + java.util.Base64.getEncoder().encodeToString(com.boombox.village.Plantas.preview(com.boombox.village.Plantas.get(s.overworld(), "kogtyv_casarao_europeu_1"))));
        ctx.runOnClient(mc -> {
            mc.gui.setScreen(new com.boombox.client.CasasScreen(data));
            com.boombox.client.CasasScreen.preview(prev);
        });
        ctx.waitTicks(20);
        ctx.takeScreenshot("catalogo");
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        // interiores: mansão e casa moderna por dentro
        server.runCommand("tp @a 200 -40 200");
        ctx.waitTicks(80);
        server.computeOnServer(s -> {
            com.boombox.village.Casas.testBuild(s.overworld(), "kogtyv_sobrado_europeu_1", new BlockPos(200, -60, 200), net.minecraft.core.Direction.SOUTH);
            com.boombox.village.Casas.testBuild(s.overworld(), "kogtyv_casarao_europeu_1", new BlockPos(260, -60, 200), net.minecraft.core.Direction.SOUTH);
            return 1;
        });
        look(ctx, server, new Vec3(200 - 7.5, -58, 200 + 1.5), 250f, 12f);
        ctx.waitTicks(40);
        ctx.takeScreenshot("dentro_moderna");
        look(ctx, server, new Vec3(260 - 4.5, -58, 200 + 4), 100f, 12f);
        ctx.waitTicks(30);
        ctx.takeScreenshot("dentro_mansao");
        // casa do litematic que veio vazia e foi mobiliada (se tiver a pasta)
        String furn = server.computeOnServer(s -> {
            var sl = s.overworld();
            StringBuilder sb = new StringBuilder();
            for (var pl : com.boombox.village.Plantas.all(sl)) {
                if (!pl.local || !pl.about.contains("mobiliou")) continue;
                int beds = 0, sofas = 0, tvs = 0, mesas = 0, kitchen = 0;
                for (var i : pl.blocks) {
                    String n = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(i.state().getBlock()).getPath();
                    if (n.endsWith("_bed")) beds++;
                    if (n.startsWith("sofa_")) sofas++;
                    if (n.startsWith("tv_")) tvs++;
                    if (n.startsWith("mesa_jantar")) mesas++;
                    if (n.equals("smoker")) kitchen++;
                }
                sb.append(pl.name).append(" (camas ").append(beds / 2).append(", sofás ").append(sofas).append(", TVs ").append(tvs).append(", mesas ").append(mesas).append(", cozinhas ").append(kitchen).append("); ");
            }
            return sb.toString();
        });
        System.out.println("[BoomboxTest] moveis mobiliadas pelo pedreiro: " + furn);
        server.runCommand("tp @a 330 -40 200");
        ctx.waitTicks(80);
        // câmera dentro da sala mobiliada da House 3 (olhando o sofá)
        String cam = server.computeOnServer(s -> {
            var sl = s.overworld();
            var h3 = com.boombox.village.Plantas.all(sl).stream().filter(pl -> pl.id.contains("House-3")).findFirst().orElse(null);
            if (h3 == null) return "";
            var box = com.boombox.village.Casas.testBuild(sl, h3.id, new BlockPos(330, -60, 200), net.minecraft.core.Direction.SOUTH);
            for (var i : h3.blocks) {
                String n = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(i.state().getBlock()).getPath();
                if (!n.startsWith("sofa_")) continue;
                var f = i.state().getValue(com.boombox.bar.FacingBlock.FACING);
                BlockPos w = new BlockPos(box.minX(), box.minY(), box.minZ()).offset(i.pos());
                BlockPos eye = w.relative(f, 3);
                float yaw = f.getOpposite().toYRot();
                return eye.getX() + 0.5 + " " + (eye.getY() + 1.2) + " " + (eye.getZ() + 0.5) + " " + yaw;
            }
            return "";
        });
        String[] cf = cam.isEmpty() ? new String[]{"330", "-56", "200", "180"} : cam.split(" ");
        look(ctx, server, new Vec3(Double.parseDouble(cf[0]), Double.parseDouble(cf[1]), Double.parseDouble(cf[2])), Float.parseFloat(cf[3]), 10f);
        ctx.waitTicks(30);
        ctx.takeScreenshot("house3_mobiliada");
    }

    /** 3.10: todas as casas do catálogo, uma do lado da outra, e fotos de cada uma. */
    private static void casas310(ClientGameTestContext ctx, TestServerContext server) {
        server.runCommand("gamemode creative @a");
        server.runCommand("time set 6000");
        var list = server.computeOnServer(s -> com.boombox.village.Plantas.all(s.overworld()).stream().map(p -> p.id + "\t" + p.lot).toList());
        String only = System.getenv("BOOMBOX_CASAS_SO");
        int k = 0;
        for (String line : list) {
            String id = line.split("\t")[0];
            int lot = Integer.parseInt(line.split("\t")[1]);
            if (only != null && !id.contains(only)) continue;
            if (lot > 90) { System.out.println("[BoomboxTest] casas " + id + ": grande demais para a foto (" + lot + ")"); continue; }
            int x = (k % 4) * 100, z = 300 + (k / 4) * 100;
            k++;
            server.runCommand(String.format(Locale.ROOT, "tp @a %d -30 %d", x, z + 30));
            ctx.waitTicks(80);
            String r = server.computeOnServer(s -> {
                var sl = s.overworld();
                var p = com.boombox.village.Plantas.get(sl, id);
                var box = com.boombox.village.Casas.testBuild(sl, id, new BlockPos(x, -60, z), net.minecraft.core.Direction.SOUTH);
                if (box == null) return id + ": FALHOU";
                return id + " (" + p.name + "): " + p.sx + "x" + p.sz + "x" + p.sy + " piso y=" + p.floorY + " blocos=" + p.total + " terreno=" + p.lot + " preço=" + p.price
                        + " sozinho=" + com.boombox.village.Casas.selfPrice(p) + " materiais: " + com.boombox.village.Plantas.materialsText(p, 5);
            });
            System.out.println("[BoomboxTest] casas " + r);
            look(ctx, server, new Vec3(x + 0.5 + lot * 0.3, -60 + lot * 0.55, z + lot * 1.0), 165f, 30f);
            ctx.waitTicks(40);
            ctx.takeScreenshot("casa_" + id.replace("local/", "local_").replaceAll("[^a-zA-Z0-9_]", "_"));
        }
    }

    /** 3.10: mascote, bandeirão, cartões (amarelo, segundo amarelo, pessoa expulsa) e disputa de pênaltis de verdade. */
    private static void v310(ClientGameTestContext ctx, TestServerContext server) {
        server.runCommand("gamemode creative @a");
        server.runCommand("time set 6000");
        server.runCommand("tp @a 46 -20 230");
        ctx.waitTicks(120);
        server.runCommand("place template resenhacraft:estadio_2 0 -61 200");
        ctx.waitTicks(140);
        Vec3 c = new Vec3(46.5, -60, 232.5);
        server.computeOnServer(s -> {
            var pl = s.getPlayerList().getPlayers().get(0);
            var b = ballNear(s, c, 50, x -> x.stadium);
            pl.teleportTo(b.center().x, b.center().y, b.center().z);
            b.setup(pl, com.boombox.entity.Sports.AMISTOSO, "", 0, 6);
            return 1;
        });
        ctx.waitTicks(60);
        System.out.println("[BoomboxTest] v310 começo: " + server.computeOnServer(s -> {
            var b = ballNear(s, c, 50, x -> x.stadium);
            return "mascotes=" + b.mascotInfo(s.overworld()) + " bandeirão=" + b.flagBlocks() + " blocos";
        }));
        look(ctx, server, c.add(0, 9, -12), 0f, 25f);
        ctx.waitTicks(30);
        ctx.takeScreenshot("v310_bandeirao_mascote");
        look(ctx, server, c.add(-12, 6, 18), 160f, 30f);
        ctx.waitTicks(20);
        ctx.takeScreenshot("v310_mascote");
        ctx.waitTicks(260);
        System.out.println("[BoomboxTest] v310 depois: bandeirão=" + server.computeOnServer(s -> ballNear(s, c, 50, x -> x.stadium).flagBlocks()) + " blocos");

        // ---- cartões: um aldeão do time A leva dois amarelos (vermelho) e sai; a pessoa também é expulsa
        com.boombox.entity.Ball.forceCard = true;
        String cards = server.computeOnServer(s -> {
            var b = ballNear(s, c, 50, x -> x.stadium);
            var pl = s.getPlayerList().getPlayers().get(0);
            var mates = s.overworld().getEntities(ModEntities.RAVER, x -> b.teamOf(x) == 0 && x.stall != 1);
            var off = mates.get(0);
            off.addTag("v310_expulso");
            int before = s.overworld().getEntities(ModEntities.RAVER, x -> b.teamOf(x) == 0).size();
            StringBuilder sb = new StringBuilder("time A em campo antes=" + before);
            for (int i = 0; i < 2; i++) {
                b.forcePlay();
                b.foul(1, null, off, 0);
                sb.append(" | falta ").append(i + 1).append(": ").append(b.cardsInfo());
            }
            sb.append(" | aldeão expulso fora do time=").append(b.teamOf(off) < 0);
            sb.append(" | time A em campo depois=").append(s.overworld().getEntities(ModEntities.RAVER, x -> b.teamOf(x) == 0).size());
            for (int i = 0; i < 2; i++) {
                b.forcePlay();
                b.foul(1, null, pl, 1);
            }
            sb.append(" | pessoa expulsa=").append(b.isSentOff(pl)).append(" time da pessoa=").append(b.teamOf(pl)).append(" ").append(b.cardsInfo());
            return sb.toString();
        });
        System.out.println("[BoomboxTest] v310 cartões: " + cards);
        com.boombox.entity.Ball.forceCard = false;
        ctx.waitTicks(200);
        System.out.println("[BoomboxTest] v310 expulso saiu do campo: " + server.computeOnServer(s -> {
            var b = ballNear(s, c, 50, x -> x.stadium);
            var off = s.overworld().getEntities(ModEntities.RAVER, x -> x.entityTags().contains("v310_expulso"));
            if (off.isEmpty()) return "sumiu";
            var r = off.get(0);
            return String.format(Locale.ROOT, "v=%.1f (meia largura %.0f) fora=%s", b.v(r.position()), b.halfWidth(), Math.abs(b.v(r.position())) > b.halfWidth());
        }));

        // ---- disputa de pênaltis de verdade
        server.computeOnServer(s -> {
            ballNear(s, c, 50, x -> x.stadium).testShootout();
            return 1;
        });
        boolean shot = false;
        for (int k = 0; k < 60; k++) {
            ctx.waitTicks(100);
            String r = server.computeOnServer(s -> {
                var b = ballNear(s, c, 50, x -> x.stadium);
                return b.shootoutInfo() + " | " + b.mascotInfo(s.overworld()) + " | " + b.info();
            });
            System.out.println("[BoomboxTest] v310 pênaltis: " + r);
            if (!shot && r.contains("+")) {
                look(ctx, server, c.add(20, 5, 0), 90f, 15f);
                ctx.waitTicks(10);
                ctx.takeScreenshot("v310_penaltis");
                shot = true;
            }
            if (r.contains("fase=3")) break;
        }
        System.out.println("[BoomboxTest] v310 fim: " + server.computeOnServer(s -> {
            var b = ballNear(s, c, 50, x -> x.stadium);
            return b.shootoutInfo() + " | placar " + b.info();
        }));
    }

    private static void v39(ClientGameTestContext ctx, TestServerContext server) {
        System.out.println("[BoomboxTest] v39 tempo: meio tempo=" + com.boombox.entity.Ball.HALF + " ticks, intervalo=" + com.boombox.entity.Ball.BREAK);
        server.runCommand("gamemode creative @a");
        int[][] at = {{0, 200}, {100, 200}, {0, 290}, {100, 290}};
        server.runCommand("time set 6000");
        server.runCommand("tp @a 95 -20 290");
        ctx.waitTicks(120);
        for (int i = 0; i < 4; i++) {
            server.runCommand("place template resenhacraft:estadio_" + (i + 1) + " " + at[i][0] + " -61 " + at[i][1]);
        }
        ctx.waitTicks(140);
        String st = server.computeOnServer(s -> {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 4; i++) {
                var b = ballNear(s, new Vec3(at[i][0] + 46.5, -60, at[i][1] + 32.5), 50, x -> true);
                sb.append("estádio ").append(i + 1).append(": ").append(b == null ? "sem bola" : "bola estádio=" + b.stadium + " gols=" + b.hasGoals()
                        + String.format(Locale.ROOT, " comprimento=%.0f largura=%.0f", b.length(), b.halfWidth() * 2)).append("; ");
            }
            return sb.toString();
        });
        System.out.println("[BoomboxTest] v39 estádios: " + st);
        for (int i = 0; i < 4; i++) {
            look(ctx, server, new Vec3(at[i][0] + 46.5, -61 + 46, at[i][1] - 16), 0f, 42f);
            ctx.waitTicks(40);
            ctx.takeScreenshot("estadio_" + (i + 1));
        }
        // túnel e vestiário do estádio 1
        look(ctx, server, new Vec3(at[0][0] + 46.5, -61 + 3, at[0][1] + 70), 180f, 12f);
        ctx.waitTicks(30);
        ctx.takeScreenshot("estadio_vestiario");

        // ---- 3.9.1: estádio da 3.9.0 (buraco do túnel no muro): a bola fecha com portão
        server.runCommand("tp @a 232 -40 230");
        ctx.waitTicks(80);
        server.runCommand("place template resenhacraft:estadio_antigo_teste 200 -61 200");
        ctx.waitTicks(100);
        String tun = server.computeOnServer(s -> {
            var b = ballNear(s, new Vec3(232.5, -60, 223.5), 40, x -> x.hasGoals());
            if (b == null) return "sem bola no estádio antigo";
            int gates = 0;
            for (var bp : BlockPos.betweenClosed(new BlockPos(225, -60, 237), new BlockPos(240, -60, 241))) {
                if (s.overworld().getBlockState(bp).is(net.minecraft.world.level.block.Blocks.SPRUCE_FENCE_GATE)) gates++;
            }
            return "fechados=" + b.tunnelsClosed + " portões no muro=" + gates + String.format(Locale.ROOT, " campo %.0f x %.0f", b.length(), b.halfWidth() * 2);
        });
        System.out.println("[BoomboxTest] v39 túnel do estádio antigo: " + tun);
        server.runCommand("tp @a 95 -20 290");
        ctx.waitTicks(60);

        // ---- 3.9.1: pelada dos aldeões no estádio 3: torcida na arquibancada e ninguém preso fora do campo
        Vec3 c3 = new Vec3(at[2][0] + 46.5, -60, at[2][1] + 32.5);
        int presos = 0, fora = 0;
        for (int k = 0; k < 12; k++) {
            ctx.waitTicks(100);
            String r = server.computeOnServer(s -> {
                var b = ballNear(s, c3, 50, x -> x.stadium && x.hasGoals());
                if (b == null) return "0 0 0 sem-bola " + s.overworld().getEntities(ModEntities.BALL, x -> x.position().distanceTo(c3) < 200).stream().map(x -> String.format(Locale.ROOT, "(%.0f,%.0f,%.0f gols=%s est=%s)", x.getX(), x.getY(), x.getZ(), x.hasGoals(), x.stadium)).toList();
                int fans = s.overworld().getEntities(ModEntities.RAVER, x -> x.role() == com.boombox.entity.RaverRoles.TORCIDA && x.position().distanceTo(c3) < 70).size();
                int out = 0;
                for (var r0 : s.overworld().getEntities(ModEntities.RAVER, x -> b.teamOf(x) >= 0 && x.position().distanceTo(c3) < 70)) {
                    if (Math.abs(b.v(r0.position())) > b.halfWidth() + 2.6 || b.u(r0.position()) < -3 || b.u(r0.position()) > b.length() + 3) {
                        out++;
                        System.out.println("[BoomboxTest] v39 fora: time=" + b.teamOf(r0) + " numero=" + r0.stall + String.format(Locale.ROOT, " u=%.1f v=%.1f y=%.1f", b.u(r0.position()), b.v(r0.position()), r0.getY() - b.center().y));
                    }
                }
                boolean ballOut = Math.abs(b.v(b.position())) > b.halfWidth() + 2.6;
                return fans + " " + out + " " + (ballOut ? 1 : 0) + " " + b.info() + String.format(Locale.ROOT, " bola u=%.0f v=%.0f", b.u(b.position()), b.v(b.position()));
            });
            String[] f = r.split(" ");
            presos += Integer.parseInt(f[1]);
            fora += Integer.parseInt(f[2]);
            if (k % 4 == 0) System.out.println("[BoomboxTest] v39 pelada no estádio: torcida=" + f[0] + " jogadores fora do campo=" + f[1] + " bola fora do muro=" + f[2] + " " + r.substring(r.indexOf(' ', r.indexOf(' ', r.indexOf(' ') + 1) + 1) + 1));
        }
        System.out.println("[BoomboxTest] v39 pelada no estádio fim: jogadores fora do campo (somando 12 olhadas)=" + presos + " bola fora do muro=" + fora);
        look(ctx, server, new Vec3(at[2][0] + 46.5, -61 + 10, at[2][1] - 4), 0f, 20f);
        ctx.waitTicks(30);
        ctx.takeScreenshot("estadio_torcida");

        // ---- treino de cobrança no estádio 1
        server.computeOnServer(s -> {
            var pl = s.getPlayerList().getPlayers().get(0);
            pl.getAbilities().flying = false;
            pl.onUpdateAbilities();
            var b = ballNear(s, new Vec3(at[0][0] + 46.5, -60, at[0][1] + 32.5), 50, x -> x.stadium);
            b.startTraining(s.overworld(), pl);
            return 1;
        });
        for (int k = 0; k < 10; k++) {
            ctx.waitTicks(45);
            final int kk = k;
            String r = server.computeOnServer(s -> {
                var pl = s.getPlayerList().getPlayers().get(0);
                var b = ballNear(s, new Vec3(at[0][0] + 46.5, -60, at[0][1] + 32.5), 50, x -> x.stadium);
                if (b.trainingState() != 1) return "esperando " + b.trainingInfo();
                int tgt = kk % 3 == 2 ? (b.trainingTarget() + 1) % 4 : b.trainingTarget(); // de vez em quando mira no canto errado
                shootAt(b, pl, b.targetPoint(tgt));
                return "chutou no alvo " + tgt + " (aceso " + b.trainingTarget() + ")";
            });
            ctx.waitTicks(60);
            String after = server.computeOnServer(s -> ballNear(s, new Vec3(at[0][0] + 46.5, -60, at[0][1] + 32.5), 50, x -> x.stadium).trainingInfo());
            System.out.println("[BoomboxTest] v39 treino " + (k + 1) + ": " + r + " -> " + after);
            if (k == 1) {
                look(ctx, server, new Vec3(at[0][0] + 50, -61 + 4, at[0][1] + 32.5), -90f, 8f);
                ctx.waitTicks(4);
                ctx.takeScreenshot("treino_alvos");
            }
        }
        ctx.waitTicks(80);
        System.out.println("[BoomboxTest] v39 treino fim: pontos=" + server.computeOnServer(s -> ballNear(s, new Vec3(at[0][0] + 46.5, -60, at[0][1] + 32.5), 50, x -> x.stadium).lastTraining)
                + " modo=" + server.computeOnServer(s -> ballNear(s, new Vec3(at[0][0] + 46.5, -60, at[0][1] + 32.5), 50, x -> x.stadium).mode()));

        // ---- amistoso no estádio 2: VAR (confirma), gol de placa, VAR (anula) e craque
        Vec3 c2 = new Vec3(at[1][0] + 46.5, -60, at[1][1] + 32.5);
        server.computeOnServer(s -> {
            var pl = s.getPlayerList().getPlayers().get(0);
            var b = ballNear(s, c2, 50, x -> x.stadium);
            pl.teleportTo(b.center().x, b.center().y, b.center().z);
            b.setup(pl, com.boombox.entity.Sports.AMISTOSO, "", 0, 6);
            b.varChance = 1f;
            b.varGoodChance = 1f;
            return 1;
        });
        ctx.waitTicks(120);
        for (int g = 0; g < 2; g++) {
            final boolean good = g == 0;
            server.computeOnServer(s -> {
                var pl = s.getPlayerList().getPlayers().get(0);
                var b = ballNear(s, c2, 50, x -> x.stadium);
                b.varGoodChance = good ? 1f : 0f;
                // o goleiro do outro time sai do gol (o teste é do VAR e do gol de placa, não da defesa)
                for (var r : s.overworld().getEntities(ModEntities.RAVER, x -> b.teamOf(x) == 1)) r.teleportTo(b.center().x - 15, b.center().y, b.center().z + 30);
                b.forcePlay();
                b.loseOwner();
                Vec3 from = b.teamPoint(0, b.length() - 24, 1);
                pl.teleportTo(from.x, from.y, from.z);
                b.setPos(from.x, from.y + 0.1, from.z);
                b.setDeltaMovement(Vec3.ZERO);
                shootAt(b, pl, b.goal(1).add(0, 0.6, 0));
                return 1;
            });
            for (int q = 0; q < 4; q++) {
                ctx.waitTicks(10);
                System.out.println("[BoomboxTest] v39 bola: " + server.computeOnServer(s -> {
                    var b = ballNear(s, c2, 50, x -> x.stadium);
                    return String.format(Locale.ROOT, "u=%.1f v=%.1f h=%.1f vel=%.2f", b.u(b.position()), b.v(b.position()), b.getY() - b.center().y, b.getDeltaMovement().length());
                }));
            }
            String var = server.computeOnServer(s -> {
                var b = ballNear(s, c2, 50, x -> x.stadium);
                return "placar " + b.scoreA() + "x" + b.scoreB() + " info=" + b.info();
            });
            System.out.println("[BoomboxTest] v39 VAR " + (good ? "(vale)" : "(anula)") + " durante: " + var);
            if (good) {
                look(ctx, server, c2.add(0, 14, -30), 0f, 25f);
                ctx.waitTicks(2);
                ctx.takeScreenshot("var");
            }
            ctx.waitTicks(130);
            String after = server.computeOnServer(s -> {
                var b = ballNear(s, c2, 50, x -> x.stadium);
                return "placar " + b.scoreA() + "x" + b.scoreB() + " placas=" + b.golsDePlaca + " craque=" + b.craqueInfo();
            });
            System.out.println("[BoomboxTest] v39 VAR " + (good ? "(vale)" : "(anula)") + " depois: " + after);
        }
        // placa do gol de placa
        String placa = server.computeOnServer(s -> {
            var b = ballNear(s, c2, 50, x -> x.stadium);
            for (int k = 0; k < 10; k++) {
                Vec3 p = b.fieldPoint(6 + k * 4, -(b.halfWidth() + 1.0));
                var bp = BlockPos.containing(p.x, b.center().y + 0.1, p.z);
                if (s.overworld().getBlockEntity(bp) instanceof net.minecraft.world.level.block.entity.SignBlockEntity sg) {
                    StringBuilder t = new StringBuilder();
                    for (var m : sg.getText(net.minecraft.world.level.block.entity.SignTextSlot.FRONT).getMessages(false)) t.append(m.getString()).append(" | ");
                    return "placa em " + bp.toShortString() + ": " + t;
                }
            }
            return "sem placa";
        });
        System.out.println("[BoomboxTest] v39 gol de placa: " + placa);
        Vec3 pl2 = server.computeOnServer(s -> {
            var b = ballNear(s, c2, 50, x -> x.stadium);
            return b.fieldPoint(6, -(b.halfWidth() + 1.0));
        });
        server.computeOnServer(s -> {
            var b = ballNear(s, c2, 50, x -> x.stadium);
            Vec3 eye = b.fieldPoint(6, -(b.halfWidth() - 2.0));
            var pl = s.getPlayerList().getPlayers().get(0);
            float yaw = (float) (Math.toDegrees(Math.atan2(pl2.z - eye.z, pl2.x - eye.x)) - 90);
            pl.teleportTo(s.overworld(), eye.x, eye.y + 0.2, eye.z, java.util.Set.of(), yaw, 15f, true);
            return 1;
        });
        ctx.waitTicks(20);
        ctx.takeScreenshot("gol_de_placa");
        // fim do jogo: craque
        server.computeOnServer(s -> {
            ballNear(s, c2, 50, x -> x.stadium).testEnd(1, 0);
            return 1;
        });
        ctx.waitTicks(120);
        String medal = server.computeOnServer(s -> {
            var pl = s.getPlayerList().getPlayers().get(0);
            int n = 0;
            for (int i = 0; i < pl.getInventory().getContainerSize(); i++) if (pl.getInventory().getItem(i).is(com.boombox.bar.Blocks39.MEDALHA_CRAQUE)) n++;
            return "medalhas=" + n;
        });
        System.out.println("[BoomboxTest] v39 craque: " + medal);
        server.computeOnServer(s -> {
            ballNear(s, c2, 50, x -> x.stadium).testSkipAfter();
            return 1;
        });
        ctx.waitTicks(20);

        // ---- pelada na rua (rua de caminho de terra feita na mão)
        server.runCommand("tp @a 309 -60 12");
        ctx.waitTicks(80);
        server.runCommand("fill 300 -61 0 318 -61 2 minecraft:dirt_path");
        server.runCommand("fill 300 -60 0 318 -55 2 minecraft:air");
        server.runCommand("time set 6000");
        ctx.waitTicks(5);
        String pel = server.computeOnServer(s -> {
            var g = com.boombox.server.StreetPelada.start(s.overworld(), new BlockPos(309, -60, 12));
            return g == null ? "não achou rua" : "crianças=" + g.kids.size() + " chinelos=" + g.chinelos.size();
        });
        System.out.println("[BoomboxTest] v39 pelada: " + pel);
        ctx.waitTicks(300);
        look(ctx, server, new Vec3(309, -57, 9), 180f, 30f);
        ctx.waitTicks(10);
        ctx.takeScreenshot("pelada_rua");
        String jogo = server.computeOnServer(s -> {
            var gs = com.boombox.server.StreetPelada.games();
            if (gs.isEmpty()) return "acabou";
            var g = gs.get(0);
            var pl = s.getPlayerList().getPlayers().get(0);
            var b = (com.boombox.entity.Ball) s.overworld().getEntity(g.ball);
            pl.teleportTo(b.getX() - 1, b.getY(), b.getZ());
            com.boombox.server.StreetPelada.playerKick(pl, b);
            return com.boombox.server.StreetPelada.info(g) + " humanos=" + g.humans + " escala=" + ((com.boombox.entity.Raver) s.overworld().getEntity(g.kids.get(0))).getScale();
        });
        System.out.println("[BoomboxTest] v39 pelada depois: " + jogo);
        ctx.waitTicks(300);
        String fim = server.computeOnServer(s -> {
            var gs = com.boombox.server.StreetPelada.games();
            if (gs.isEmpty()) return "acabou sozinha";
            var g = gs.get(0);
            String sc = com.boombox.server.StreetPelada.info(g);
            com.boombox.server.StreetPelada.end(g);
            int left = 0;
            for (var c : g.chinelos) if (s.overworld().getBlockState(c).is(com.boombox.bar.Blocks39.CHINELO)) left++;
            return sc + " chinelos que ficaram=" + left + " jogos=" + com.boombox.server.StreetPelada.games().size();
        });
        System.out.println("[BoomboxTest] v39 pelada fim: " + fim);
    }

    /** 3.9 (mundo normal): estádio nas vilas, clássico, final da várzea no estádio e Copa das Vilas. */
    /** 3.9.2: estádio inteiro montado (mesmo fora dos 8 chunks do começo da vila) e sem neve no gramado. */
    private static String stadiumScan(net.minecraft.server.level.ServerLevel sl, java.util.List<long[]> far) {
        java.util.Set<Long> seen = new java.util.HashSet<>();
        int villages = 0, stadiums = 0, out = 0;
        for (int gx = -3; gx <= 3; gx++) for (int gz = -3; gz <= 3; gz++) {
            var hit = sl.getChunkSource().getGenerator().findNearestMapStructure(sl,
                    sl.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE).getOrThrow(net.minecraft.tags.StructureTags.VILLAGE),
                    new BlockPos(gx * 1500, 64, gz * 1500), 20, false);
            if (hit == null) continue;
            BlockPos p = hit.getFirst();
            if (!seen.add(net.minecraft.world.level.ChunkPos.containing(p).pack())) continue;
            var chunk = sl.getChunk(p.getX() >> 4, p.getZ() >> 4, net.minecraft.world.level.chunk.status.ChunkStatus.STRUCTURE_STARTS);
            for (var stt : chunk.getAllStarts().values()) {
                if (!stt.isValid()) continue;
                villages++;
                var sc = stt.getChunkPos();
                for (var pc : stt.getPieces()) {
                    if (!(pc instanceof net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece pe) || !pe.getElement().toString().contains("resenhacraft:estadio")) continue;
                    stadiums++;
                    var b = pc.getBoundingBox();
                    int d = Math.max(Math.max(sc.x() - (b.minX() >> 4), (b.maxX() >> 4) - sc.x()), Math.max(sc.z() - (b.minZ() >> 4), (b.maxZ() >> 4) - sc.z()));
                    if (d > 8) {
                        out++;
                        far.add(new long[]{pe.getPosition().getX(), pe.getPosition().getY(), pe.getPosition().getZ(), pe.getRotation().ordinal(), d});
                    }
                }
            }
        }
        return "vilas=" + villages + " estádios=" + stadiums + " passando dos 8 chunks=" + out;
    }

    /** Conta o gramado do estádio (molde: x 9..84, z 10..55, y 0): quantos blocos são do campo e quantos não. */
    private static String pitchCount(net.minecraft.server.level.ServerLevel sl, long[] f) {
        BlockPos origin = new BlockPos((int) f[0], (int) f[1], (int) f[2]);
        var rot = net.minecraft.world.level.block.Rotation.values()[(int) f[3]];
        int ok = 0, bad = 0, snow = 0, trees = 0;
        java.util.Map<String, Integer> other = new java.util.TreeMap<>();
        for (int x = 9; x <= 84; x++) for (int z = 10; z <= 55; z++) {
            BlockPos q = origin.offset(net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.transform(new BlockPos(x, 0, z), net.minecraft.world.level.block.Mirror.NONE, rot, BlockPos.ZERO));
            String n = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(sl.getBlockState(q).getBlock()).getPath();
            if (n.contains("concrete") || n.contains("terracotta") || n.equals("moss_block") || n.contains("red_") || n.contains("spruce") || n.contains("quartz") || n.contains("stone")) ok++;
            else { bad++; other.merge(n + "@" + (q.getX() >> 4) + "," + (q.getZ() >> 4) + "/y" + q.getY() + "/" + net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(sl.getBlockState(q.below()).getBlock()).getPath(), 1, Integer::sum); }
            for (int dy = 1; dy <= 12; dy++) {
                var st = sl.getBlockState(q.above(dy));
                if (st.is(net.minecraft.world.level.block.Blocks.SNOW)) snow++;
                if (st.is(net.minecraft.tags.BlockTags.LEAVES) || (st.is(net.minecraft.tags.BlockTags.LOGS) && !st.getBlock().toString().contains("stripped"))) trees++;
            }
        }
        return "gramado ok=" + ok + " errado=" + bad + " " + other + " neve=" + snow + " árvore=" + trees;
    }

    private void v392(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(st -> st.setSeed("3720")).create()) {
            TestServerContext server = sp.getServer();
            server.runCommand("gamerule spawn_monsters false");
            server.runCommand("gamemode creative @a");
            server.runCommand("time set 6000");
            server.runCommand("gamerule advance_time false");
            java.util.List<long[]> far = new java.util.ArrayList<>();
            String r = server.computeOnServer(s -> stadiumScan(s.overworld(), far));
            System.out.println("[BoomboxTest] v392 " + r);
            for (int i = 0; i < Math.min(2, far.size()); i++) {
                long[] f = far.get(i);
                server.runCommand(String.format(Locale.ROOT, "tp @a %d 160 %d 0 90", f[0] + 40, f[2] + 30));
                ctx.waitTicks(500);
                String c = server.computeOnServer(s -> pitchCount(s.overworld(), f) + " montados=" + com.boombox.village.StadiumRepair.repaired);
                System.out.println("[BoomboxTest] v392 estádio longe " + i + " (" + f[4] + " chunks): " + c);
                ctx.takeScreenshot("v392_longe_" + i);
            }
            // neve no gramado: põe neve em volta da bola de um estádio e espera a bola tirar
            if (!far.isEmpty()) {
                String sn = server.computeOnServer(s -> {
                    var sl = s.overworld();
                    var balls = sl.getEntitiesOfClass(com.boombox.entity.Ball.class, new net.minecraft.world.phys.AABB(new BlockPos((int) far.get(Math.min(1, far.size() - 1))[0], 60, (int) far.get(Math.min(1, far.size() - 1))[2])).inflate(150, 60, 150), b -> b.stadium && b.hasGoals());
                    if (balls.isEmpty()) return "sem bola";
                    var b = balls.get(0);
                    int put = 0;
                    BlockPos c0 = BlockPos.containing(b.center());
                    for (int dx = -10; dx <= 10; dx++) for (int dz = -10; dz <= 10; dz++) {
                        BlockPos q = c0.offset(dx, 0, dz);
                        if (sl.getBlockState(q).isAir()) { sl.setBlock(q, net.minecraft.world.level.block.Blocks.SNOW.defaultBlockState(), 3); put++; }
                    }
                    return "neve posta=" + put;
                });
                System.out.println("[BoomboxTest] v392 " + sn);
                ctx.waitTicks(260);
                String after = server.computeOnServer(s -> pitchCount(s.overworld(), far.get(Math.min(1, far.size() - 1))));
                System.out.println("[BoomboxTest] v392 depois da neve: " + after);
            }
        }
    }

    private void vilas39(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(st -> st.setSeed("3720")).create()) {
            TestServerContext server = sp.getServer();
            server.runCommand("gamerule spawn_monsters false");
            server.runCommand("gamemode creative @a");
            server.runCommand("time set 6000");
            server.runCommand("gamerule advance_time false");
            String r = server.computeOnServer(s -> {
                var sl = s.overworld();
                java.util.Set<Long> seen = new java.util.HashSet<>();
                int villages = 0, stadiums = 0;
                int[] styles = new int[4];
                StringBuilder first = new StringBuilder();
                for (int gx = -3; gx <= 3; gx++) for (int gz = -3; gz <= 3; gz++) {
                    var hit = sl.getChunkSource().getGenerator().findNearestMapStructure(sl,
                            sl.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE).getOrThrow(net.minecraft.tags.StructureTags.VILLAGE),
                            new BlockPos(gx * 1500, 64, gz * 1500), 20, false);
                    if (hit == null) continue;
                    BlockPos p = hit.getFirst();
                    if (!seen.add(net.minecraft.world.level.ChunkPos.containing(p).pack())) continue;
                    var chunk = sl.getChunk(p.getX() >> 4, p.getZ() >> 4, net.minecraft.world.level.chunk.status.ChunkStatus.STRUCTURE_STARTS);
                    for (var stt : chunk.getAllStarts().values()) {
                        if (!stt.isValid()) continue;
                        villages++;
                        var in = com.boombox.village.Villages.info(stt);
                        if (in.stadium() != null) {
                            stadiums++;
                            styles[com.boombox.village.Villages.stadiumStyle(in.id())]++;
                            if (first.length() < 400) first.append(in.name()).append(" (").append(in.team()).append(", ").append(in.stadiumName()).append(") ");
                        }
                    }
                }
                return "vilas=" + villages + " com estádio=" + stadiums + " estilos=" + java.util.Arrays.toString(styles) + " ex.: " + first;
            });
            System.out.println("[BoomboxTest] vilas39 estádios: " + r);
            // vila mais perto do começo com campo e estádio
            String home = server.computeOnServer(s -> {
                var sl = s.overworld();
                var hit = sl.getChunkSource().getGenerator().findNearestMapStructure(sl,
                        sl.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE).getOrThrow(net.minecraft.tags.StructureTags.VILLAGE),
                        new BlockPos(-1248, 64, 320), 30, false);
                for (int tries = 0; tries < 12 && hit != null; tries++) {
                    var chunk = sl.getChunk(hit.getFirst().getX() >> 4, hit.getFirst().getZ() >> 4, net.minecraft.world.level.chunk.status.ChunkStatus.STRUCTURE_STARTS);
                    for (var stt : chunk.getAllStarts().values()) {
                        if (!stt.isValid()) continue;
                        var in = com.boombox.village.Villages.info(stt);
                        if (in.stadium() != null && in.varzea() != null) {
                            return in.varzea().getX() + " " + in.varzea().getZ() + " " + in.stadium().getX() + " " + in.stadium().getZ() + " " + in.name() + " / " + in.team() + " / " + in.stadiumName();
                        }
                    }
                    hit = sl.getChunkSource().getGenerator().findNearestMapStructure(sl,
                            sl.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE).getOrThrow(net.minecraft.tags.StructureTags.VILLAGE),
                            new BlockPos(-1248 + (tries + 1) * 900, 64, 320 + (tries % 3) * 700), 30, false);
                }
                return null;
            });
            System.out.println("[BoomboxTest] vilas39 vila: " + home);
            if (home == null) return;
            String[] h = home.split(" ");
            Vec3 varzea = new Vec3(Integer.parseInt(h[0]) + 0.5, 80, Integer.parseInt(h[1]) + 0.5);
            Vec3 stadiumPos = new Vec3(Integer.parseInt(h[2]) + 0.5, 80, Integer.parseInt(h[3]) + 0.5);
            server.runCommand(String.format(Locale.ROOT, "tp @a %.1f 150 %.1f", stadiumPos.x, stadiumPos.z));
            ctx.waitTicks(300);
            look(ctx, server, server.computeOnServer(s -> {
                var b = ballNear(s, stadiumPos, 60, x -> x.stadium);
                return b == null ? stadiumPos.add(0, 40, -40) : b.center().add(0, 30, -40);
            }), 0f, 35f);
            ctx.waitTicks(80);
            ctx.takeScreenshot("vila_estadio");
            server.runCommand(String.format(Locale.ROOT, "tp @a %.1f 150 %.1f", varzea.x, varzea.z));
            ctx.waitTicks(300);
            // ---- clássico
            String cl = server.computeOnServer(s -> {
                var pl = s.getPlayerList().getPlayers().get(0);
                var b = ballNear(s, varzea, 60, x -> !x.stadium && x.hasGoals());
                if (b == null) return "sem bola na várzea";
                pl.teleportTo(b.center().x, b.center().y, b.center().z);
                b.setup(pl, com.boombox.entity.Sports.CLASSICO, "", 0, 6);
                return "primeira vez: clássico=" + b.classicoRunning();
            });
            System.out.println("[BoomboxTest] vilas39 clássico: " + cl);
            ctx.waitTicks(100);
            cl = server.computeOnServer(s -> {
                var pl = s.getPlayerList().getPlayers().get(0);
                var b = ballNear(s, varzea, 60, x -> !x.stadium && x.hasGoals());
                b.setup(pl, com.boombox.entity.Sports.CLASSICO, "", 0, 6);
                return "segunda vez: clássico=" + b.classicoRunning() + " " + b.teamName(0) + " x " + b.teamName(1);
            });
            System.out.println("[BoomboxTest] vilas39 clássico: " + cl);
            ctx.waitTicks(60);
            String res = server.computeOnServer(s -> {
                var b = ballNear(s, varzea, 60, x -> !x.stadium && x.hasGoals());
                b.testEnd(2, 1);
                return "ok";
            });
            ctx.waitTicks(20);
            res = server.computeOnServer(s -> {
                var b = ballNear(s, varzea, 60, x -> !x.stadium && x.hasGoals());
                var in = com.boombox.village.Villages.at(s.overworld(), b.blockPosition());
                var rv = com.boombox.server.CopaVilas.knownRival(in.id());
                int[] rec = rv == null ? null : com.boombox.server.CopaVilas.get(s).rivalryOf(in.id(), rv.id());
                b.testSkipAfter();
                return in.name() + " x " + (rv == null ? "?" : rv.name()) + " retrospecto=" + (rec == null ? "nada" : java.util.Arrays.toString(rec));
            });
            System.out.println("[BoomboxTest] vilas39 clássico fim: " + res);
            ctx.waitTicks(30);
            // ---- copa da várzea até a final (a final vai para o estádio)
            server.computeOnServer(s -> {
                var pl = s.getPlayerList().getPlayers().get(0);
                var b = ballNear(s, varzea, 60, x -> !x.stadium && x.hasGoals());
                b.setup(pl, com.boombox.entity.Sports.CAMPEONATO, "Bonde da Vila", 0xF0D020, 6);
                return 1;
            });
            for (int g = 0; g < 8; g++) {
                ctx.waitTicks(30);
                String st = server.computeOnServer(s -> {
                    var b = ballNear(s, varzea, 60, x -> !x.stadium && x.hasGoals());
                    String info = b.info();
                    b.testEnd(3, 0);
                    return info;
                });
                ctx.waitTicks(15);
                String after = server.computeOnServer(s -> {
                    var b = ballNear(s, varzea, 60, x -> !x.stadium && x.hasGoals());
                    b.testSkipAfter();
                    return "marcados=" + com.boombox.server.CopaVilas.get(s).bookings().size();
                });
                System.out.println("[BoomboxTest] vilas39 copa da várzea " + g + ": " + st + " -> " + after);
                ctx.waitTicks(15);
                if (!after.endsWith("=0")) break;
            }
            // vai para o estádio
            server.runCommand(String.format(Locale.ROOT, "tp @a %.1f 150 %.1f", stadiumPos.x, stadiumPos.z));
            ctx.waitTicks(200);
            String fin = server.computeOnServer(s -> {
                var pl = s.getPlayerList().getPlayers().get(0);
                var b = ballNear(s, stadiumPos, 60, x -> x.stadium);
                if (b == null) return "sem bola no estádio";
                pl.teleportTo(b.center().x, b.center().y + 0.5, b.center().z);
                return "ok";
            });
            ctx.waitTicks(100);
            fin = server.computeOnServer(s -> {
                var b = ballNear(s, stadiumPos, 60, x -> x.stadium);
                return "final no estádio: marcado=" + b.bookedRunning() + " " + b.teamName(0) + " x " + b.teamName(1) + " " + b.info() + " estádio=" + b.stadiumName;
            });
            System.out.println("[BoomboxTest] vilas39 " + fin);
            ctx.waitTicks(80);
            look(ctx, server, server.computeOnServer(s -> ballNear(s, stadiumPos, 60, x -> x.stadium).center().add(0, 14, -26)), 0f, 25f);
            ctx.waitTicks(40);
            ctx.takeScreenshot("final_estadio");
            server.computeOnServer(s -> {
                ballNear(s, stadiumPos, 60, x -> x.stadium).testEnd(2, 1);
                return 1;
            });
            ctx.waitTicks(200);
            String q = server.computeOnServer(s -> {
                var pl = s.getPlayerList().getPlayers().get(0);
                int tacas = 0;
                for (int i = 0; i < pl.getInventory().getContainerSize(); i++) if (pl.getInventory().getItem(i).is(com.boombox.bar.Blocks34.TACA_VARZEA.asItem())) tacas++;
                var bs = com.boombox.server.CopaVilas.get(s).bookings();
                ballNear(s, stadiumPos, 60, x -> x.stadium).testSkipAfter();
                return "taças=" + tacas + " marcados=" + bs.size() + (bs.isEmpty() ? "" : " próximo: " + bs.get(0).cup.stageName() + " no " + bs.get(0).venueName + " (" + bs.get(0).villageName + ")");
            });
            System.out.println("[BoomboxTest] vilas39 campeão da várzea: " + q);
            // ---- Copa das Vilas: cada fase no estádio sorteado
            for (int stage = 0; stage < 3; stage++) {
                String go = server.computeOnServer(s -> {
                    var bs = com.boombox.server.CopaVilas.get(s).bookings();
                    if (bs.isEmpty()) return null;
                    var b = bs.get(0);
                    return b.venue.getX() + " " + b.venue.getZ() + " " + b.cup.stageName() + " | " + b.cup.names[0] + " x " + b.cup.names[b.cup.opponent()]
                            + " | " + b.venueName + " (" + b.villageName + ") clássico=" + b.classico;
                });
                System.out.println("[BoomboxTest] vilas39 vilas fase " + stage + ": " + go);
                if (go == null) break;
                String[] v = go.split(" ");
                Vec3 venue = new Vec3(Integer.parseInt(v[0]) + 0.5, 80, Integer.parseInt(v[1]) + 0.5);
                server.runCommand(String.format(Locale.ROOT, "tp @a %.1f 150 %.1f", venue.x, venue.z));
                ctx.waitTicks(300);
                String got = server.computeOnServer(s -> {
                    var pl = s.getPlayerList().getPlayers().get(0);
                    var b = ballNear(s, venue, 60, x -> x.hasGoals());
                    if (b == null) return "sem bola no lugar";
                    pl.teleportTo(b.center().x, b.center().y + 0.5, b.center().z);
                    return "ok";
                });
                ctx.waitTicks(100);
                got = server.computeOnServer(s -> {
                    var b = ballNear(s, venue, 60, x -> x.hasGoals());
                    if (b == null) return "sem bola";
                    return "marcado=" + b.bookedRunning() + " " + b.teamName(0) + " x " + b.teamName(1) + " " + b.info();
                });
                System.out.println("[BoomboxTest] vilas39 vilas jogo " + stage + ": " + got);
                if (stage == 0) {
                    look(ctx, server, server.computeOnServer(s -> ballNear(s, venue, 60, x -> x.hasGoals()).center().add(0, 14, -26)), 0f, 25f);
                    ctx.waitTicks(40);
                    ctx.takeScreenshot("copa_vilas");
                }
                server.computeOnServer(s -> {
                    var b = ballNear(s, venue, 60, x -> x.hasGoals());
                    if (b != null) b.testEnd(2, 0);
                    return 1;
                });
                ctx.waitTicks(40);
                server.computeOnServer(s -> {
                    var b = ballNear(s, venue, 60, x -> x.hasGoals());
                    if (b != null) b.testSkipAfter();
                    return 1;
                });
                ctx.waitTicks(20);
            }
            String end = server.computeOnServer(s -> {
                var pl = s.getPlayerList().getPlayers().get(0);
                int vilas = 0;
                for (int i = 0; i < pl.getInventory().getContainerSize(); i++) {
                    var it = pl.getInventory().getItem(i);
                    if (it.is(com.boombox.bar.Blocks34.TACA_VARZEA.asItem()) && it.getHoverName().getString().contains("Vilas")) vilas++;
                }
                return "taça das vilas=" + vilas + " marcados=" + com.boombox.server.CopaVilas.get(s).bookings().size();
            });
            System.out.println("[BoomboxTest] vilas39 fim: " + end);
        }
    }

    /** 3.8.1: segurança do camarote na frente da corda VIP; baladas antigas mudam sozinhas. */
    private static void vip381(ClientGameTestContext ctx, TestServerContext server) {
        server.runCommand("place template resenhacraft:djleo_house " + HX + " " + HY + " " + HZ);
        server.runCommand("gamemode creative @a");
        ctx.waitTicks(60);
        String novo = server.computeOnServer(s -> {
            var l = s.overworld();
            StringBuilder sb = new StringBuilder();
            for (var b : l.getEntities(ModEntities.BOUNCER, e -> true))
                sb.append(String.format(Locale.ROOT, "(%.1f, %.1f yaw %.0f %s) ", b.getX() - HX, b.getZ() - HZ, b.getYRot(), String.valueOf(b.getCustomName() == null ? "-" : b.getCustomName().getString())));
            int ropes = 0;
            for (int x = 0; x < 33; x++) for (int z = 0; z < 24; z++)
                if (l.getBlockState(new net.minecraft.core.BlockPos(HX + x, HY + 1, HZ + z)).is(com.boombox.bar.Blocks34.VELVET_ROPE)) ropes++;
            return sb + "cordas=" + ropes;
        });
        System.out.println("[BoomboxTest] vip novo: " + novo);
        server.runCommand("time set 14000");
        look(ctx, server, new Vec3(HX + 13.5, HY + 2.6, HZ + 12.0), 90f, 12f);
        ctx.waitTicks(60);
        ctx.takeScreenshot("vip_corda");
        look(ctx, server, new Vec3(HX + 5.0, HY + 6.2, HZ + 12.8), 165f, 28f);
        ctx.waitTicks(30);
        ctx.takeScreenshot("vip_banheira");
        look(ctx, server, new Vec3(HX + 9.5, HY + 2.2, HZ + 13.0), 100f, 8f);
        ctx.waitTicks(30);
        ctx.takeScreenshot("vip_escada");
        // balada antiga: segurança no pé da escada, sem as cordas
        server.runCommand("kill @e[type=resenhacraft:bouncer,name=\"Segurança do Camarote\",x=" + (HX + 7) + ",y=" + (HY + 1) + ",z=" + (HZ + 11) + ",distance=..2]");
        server.runCommand("fill " + HX + " " + (HY + 1) + " " + HZ + " " + (HX + 8) + " " + (HY + 1) + " " + (HZ + 14) + " air replace resenhacraft:velvet_rope");
        server.runCommand(String.format(Locale.ROOT, "summon resenhacraft:bouncer %.1f %d %.1f {VipOnly:1b,Rotation:[180f,0f]}", HX + 7.5, HY + 1, HZ + 7.5));
        ctx.waitTicks(20);
        String velho = server.computeOnServer(s -> {
            var l = s.overworld();
            StringBuilder sb = new StringBuilder();
            for (var b : l.getEntities(ModEntities.BOUNCER, e -> e.getX() < HX + 12 && e.getX() > HX + 3))
                sb.append(String.format(Locale.ROOT, "(%.1f, %.1f yaw %.0f) ", b.getX() - HX, b.getZ() - HZ, b.getYRot()));
            int ropes = 0;
            for (int x = 0; x < 12; x++) for (int z = 0; z < 16; z++)
                if (l.getBlockState(new net.minecraft.core.BlockPos(HX + x, HY + 1, HZ + z)).is(com.boombox.bar.Blocks34.VELVET_ROPE)) ropes++;
            return sb + "cordas do camarote=" + ropes;
        });
        System.out.println("[BoomboxTest] vip antigo mudou: " + velho);
        // sem pulseira: a corda do pé da escada barra
        server.runCommand("clear @a resenhacraft:vip_bracelet");
        server.runCommand("gamemode survival @a");
        server.runCommand(String.format(Locale.ROOT, "tp @a %.1f %d %.1f 90 0", HX + 8.5, HY + 1, HZ + 12.5));
        ctx.waitTicks(10);
        server.runOnServer(s -> s.getPlayerList().getPlayers().get(0).setDeltaMovement(-0.6, 0, 0));
        ctx.waitTicks(30);
        double zSem = server.computeOnServer(s -> s.getPlayerList().getPlayers().get(0).getX() - HX);
        System.out.println("[BoomboxTest] vip corda: sem pulseira parou em x=" + String.format(Locale.ROOT, "%.2f", zSem) + " (corda em x=6)");
        server.runCommand("gamemode creative @a");
    }

    private static void look(ClientGameTestContext ctx, TestServerContext server, Vec3 at, float yaw, float pitch) {
        server.runCommand(String.format(Locale.ROOT, "tp @a %.2f %.2f %.2f %.1f %.1f", at.x, at.y, at.z, yaw, pitch));
        server.runOnServer(s -> s.getPlayerList().getPlayers().forEach(pl -> {
            pl.getAbilities().flying = true; // não cai durante a foto
            pl.onUpdateAbilities();
        }));
        ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        ctx.waitTicks(5);
    }

    /** Servidor HTTP local com uma batida eletrônica (bumbo forte a 125 BPM, baixo e chimbal) em WAV. */
    private static HttpServer startBeatServer() {
        try {
            byte[] wav = beatWav(120);
            HttpServer http = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            http.createContext("/batida.wav", ex -> {
                ex.getResponseHeaders().add("Content-Type", "audio/wav");
                ex.sendResponseHeaders(200, wav.length);
                try (var out = ex.getResponseBody()) {
                    out.write(wav);
                }
            });
            http.start();
            return http;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static byte[] beatWav(int seconds) {
        int rate = 44100, n = rate * seconds;
        ByteBuffer pcm = ByteBuffer.allocate(n * 2).order(ByteOrder.LITTLE_ENDIAN);
        double beat = 60.0 / 125.0;
        java.util.Random rnd = new java.util.Random(1);
        double phase = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) rate;
            double tb = t % beat;                                   // tempo desde o último bumbo
            double f = 45 + 110 * Math.exp(-tb * 30);               // bumbo: queda de frequência
            phase += 2 * Math.PI * f / rate;
            double kick = Math.sin(phase) * Math.exp(-tb * 7);
            double off = (t + beat / 2) % beat;                     // contratempo
            double hat = (rnd.nextDouble() * 2 - 1) * Math.exp(-off * 60) * 0.25;
            double bass = Math.sin(2 * Math.PI * 55 * t) * 0.3 * (off < beat * 0.45 ? 1 : 0.2);
            double v = Math.max(-1, Math.min(1, kick * 0.8 + hat + bass));
            pcm.putShort((short) (v * 30000));
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteBuffer h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        h.put("RIFF".getBytes()).putInt(36 + n * 2).put("WAVE".getBytes()).put("fmt ".getBytes())
                .putInt(16).putShort((short) 1).putShort((short) 1).putInt(rate).putInt(rate * 2)
                .putShort((short) 2).putShort((short) 16).put("data".getBytes()).putInt(n * 2);
        out.writeBytes(h.array());
        out.writeBytes(pcm.array());
        return out.toByteArray();
    }
}
