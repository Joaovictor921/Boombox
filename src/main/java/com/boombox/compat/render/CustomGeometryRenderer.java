package com.boombox.compat.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

@FunctionalInterface
public interface CustomGeometryRenderer {
    void render(PoseStack.Pose pose, VertexConsumer buffer);
}
