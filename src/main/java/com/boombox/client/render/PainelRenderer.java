package com.boombox.client.render;

import com.boombox.bar.Blocks40;
import com.boombox.bar.FacingBlock;
import com.boombox.client.ClientBoomboxManager;
import com.boombox.client.VideoManager;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 4.0: painel de TV. Painéis juntos (na mesma parede, virados para o mesmo lado) formam um retângulo, e cada painel
 * mostra o seu pedaço do vídeo: dá para montar a TV do tamanho que quiser, como um telão de blocos. O vídeo é o da
 * TV ou caixa tocando mais perto (até 32 blocos).
 */
public class PainelRenderer implements BlockEntityRenderer<Blocks40.PainelBlockEntity, PainelRenderer.State> {
    public static class State extends BlockEntityRenderState {
        public Direction facing = Direction.NORTH;
        public Identifier video;
        /** Pedaço da imagem que este painel mostra. */
        public float u0, u1, v0, v1;
    }

    public PainelRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(Blocks40.PainelBlockEntity be, State s, float partialTick, Vec3 cameraPos, ModelFeatureRenderer.CrumblingOverlay crumbling) {
        BlockEntityRenderer.super.extractRenderState(be, s, partialTick, cameraPos, crumbling);
        var bs = be.getBlockState();
        s.facing = bs.hasProperty(FacingBlock.FACING) ? bs.getValue(FacingBlock.FACING) : Direction.NORTH;
        s.video = null;
        Level level = be.getLevel();
        if (level == null) return;
        // retângulo de painéis: para a direita de quem olha (sentido anti-horário de facing) e para cima
        Direction right = s.facing.getCounterClockWise();
        BlockPos p = be.getBlockPos();
        int left = 0, below = 0;
        while (left < 32 && same(level, p.relative(right.getOpposite(), left + 1), s.facing)) left++;
        while (below < 32 && same(level, p.below(below + 1), s.facing)) below++;
        BlockPos corner = p.relative(right.getOpposite(), left).below(below);
        int w = 1, h = 1;
        while (w < 64 && same(level, corner.relative(right, w), s.facing)) w++;
        while (h < 64 && same(level, corner.above(h), s.facing)) h++;
        Vec3 center = Vec3.atCenterOf(corner).add(right.getStepX() * (w - 1) / 2.0, (h - 1) / 2.0, right.getStepZ() * (w - 1) / 2.0);
        if (cameraPos.distanceToSqr(center) > 96 * 96) return;
        ClientBoomboxManager.State near = ClientBoomboxManager.playingNear(Minecraft.getInstance(), center, 32);
        if (near == null) return;
        s.video = VideoManager.frameFor(near);
        // a imagem ocupa o retângulo inteiro (se ele não for 16:9, a imagem estica)
        s.u0 = left / (float) w;
        s.u1 = (left + 1) / (float) w;
        s.v1 = 1f - below / (float) h;
        s.v0 = 1f - (below + 1) / (float) h;
    }

    private static boolean same(Level level, BlockPos p, Direction f) {
        var st = level.getBlockState(p);
        return st.is(Blocks40.PAINEL_TV) && st.getValue(FacingBlock.FACING) == f;
    }

    @Override
    public void submit(State s, PoseStack ps, SubmitNodeCollector collector, CameraRenderState camera) {
        if (s.video == null) return;
        ps.pushPose();
        ps.translate(0.5f, 0f, 0.5f);
        ps.rotateDegrees(Axis.YP, 180f - s.facing.toYRot());
        ps.translate(-0.5f, 0f, -0.5f);
        // o painel fica encostado na parede de trás (z de 14 a 16), a tela para -Z
        TvGeometry.quad(s.video, ps, collector, 0f, 0f, 1f, 1f, 13.9f / 16f, s.u0, s.u1, s.v0, s.v1);
        ps.popPose();
    }
}
