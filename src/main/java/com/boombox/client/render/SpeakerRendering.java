package com.boombox.client.render;

import com.boombox.SpeakerSettings;
import com.boombox.SpeakerType;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;

/** Escolhe o modelo certo para cada tipo de caixa. */
public final class SpeakerRendering {
    private SpeakerRendering() {}

    public static void submit(SpeakerType type, PoseStack poseStack, SubmitNodeCollector collector,
                              int light, int overlay, float bass, float treble) {
        submit(type, poseStack, collector, light, overlay, bass, treble, 0f, SpeakerSettings.DEFAULT);
    }

    public static void submit(SpeakerType type, PoseStack poseStack, SubmitNodeCollector collector,
                              int light, int overlay, float bass, float treble, SpeakerSettings settings) {
        submit(type, poseStack, collector, light, overlay, bass, treble, 0f, settings);
    }

    public static void submit(SpeakerType type, PoseStack poseStack, SubmitNodeCollector collector,
                              int light, int overlay, float bass, float treble, float wheelAngle,
                              SpeakerSettings settings) {
        submit(type, poseStack, collector, light, overlay, bass, treble, wheelAngle, settings, false);
    }

    /** hasVideo: a TV está mostrando vídeo (sem equalizador na tela). */
    public static void submit(SpeakerType type, PoseStack poseStack, SubmitNodeCollector collector,
                              int light, int overlay, float bass, float treble, float wheelAngle,
                              SpeakerSettings settings, boolean hasVideo) {
        SpeakerSettings st = settings == null ? SpeakerSettings.DEFAULT : settings;
        if (type.isTv()) {
            collector.submitCustomGeometry(poseStack, PartyGeometry.RENDER_TYPE,
                    (pose, vc) -> TvGeometry.draw(type, pose, vc, light, overlay, bass, treble, st, hasVideo));
        } else if (type.isParty()) {
            collector.submitCustomGeometry(poseStack, PartyGeometry.RENDER_TYPE,
                    (pose, vc) -> PartyGeometry.draw(type, pose, vc, light, overlay, bass, treble, wheelAngle, st));
        } else {
            collector.submitCustomGeometry(poseStack, BoomboxGeometry.RENDER_TYPE,
                    (pose, vc) -> BoomboxGeometry.draw(pose, vc, light, overlay, bass, treble));
        }
    }

    public static float[][] extents(SpeakerType type) {
        if (type.isTv()) return TvGeometry.extents(type);
        return type.isParty() ? PartyGeometry.extents(type) : BoomboxGeometry.EXTENTS;
    }
}
