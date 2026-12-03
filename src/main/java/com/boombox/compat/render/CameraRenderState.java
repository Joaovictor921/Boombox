package com.boombox.compat.render;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** Imita o CameraRenderState do 26.3 com os dados da câmera atual. */
public class CameraRenderState {
    public BlockPos blockPos = BlockPos.ZERO;
    public Vec3 pos = Vec3.ZERO;
    public float xRot, yRot;
    public boolean initialized;
    public boolean isFirstPerson;
    public Quaternionf orientation = new Quaternionf();

    public static CameraRenderState current() {
        CameraRenderState s = new CameraRenderState();
        Camera cam = Minecraft.getInstance().gameRenderer.getMainCamera();
        if (cam != null && cam.isInitialized()) {
            s.initialized = true;
            s.pos = cam.getPosition();
            s.blockPos = cam.getBlockPosition();
            s.xRot = cam.getXRot();
            s.yRot = cam.getYRot();
            s.orientation = new Quaternionf(cam.rotation());
            s.isFirstPerson = !cam.isDetached();
        }
        return s;
    }
}
