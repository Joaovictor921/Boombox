package com.boombox.client.render;

import com.boombox.ModBlocks;
import com.boombox.SpeakerSettings;
import com.boombox.SpeakerType;
import com.boombox.client.ClientBoomboxManager;
import com.boombox.compat.render.SubmitNodeCollector;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

/**
 * Desenha o item da boombox / caixa de festa / TV (inventário, primeira pessoa, no chão) com o mesmo modelo 3D animado.
 * No 1.21.1 é um BlockEntityWithoutLevelRenderer ligado pelo IClientItemExtensions (o modelo do item tem parent
 * builtin/entity e as posições de "display").
 */
public class BoomboxItemRenderer extends BlockEntityWithoutLevelRenderer {
    private static BoomboxItemRenderer instance;

    public BoomboxItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    public static void registerExtensions(RegisterClientExtensionsEvent e) {
        IClientItemExtensions ext = new IClientItemExtensions() {
            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (instance == null) instance = new BoomboxItemRenderer();
                return instance;
            }
        };
        for (var item : ModBlocks.ITEMS.values()) e.registerItem(ext, item);
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        SpeakerType type = stack.getItem() instanceof BlockItem bi && bi.getBlock() instanceof com.boombox.BoomboxBlock b ? b.type() : SpeakerType.BOOMBOX;
        float[] levels = new float[2];
        ClientBoomboxManager.levelsForSong(stack.get(ModBlocks.SONG), levels);
        SpeakerRendering.submit(type, poseStack, new SubmitNodeCollector(buffers), light, overlay, levels[0], levels[1],
                stack.getOrDefault(ModBlocks.SETTINGS, SpeakerSettings.DEFAULT));
    }
}
