package com.boombox.compat;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

/** As "coleções de cor" do 26.3 (Blocks.WOOL.pick(cor)) no 1.21.1, pelo nome do bloco: minecraft:&lt;cor&gt;_wool. */
public final class Colors {
    private Colors() {}

    private static Block block(DyeColor c, String suffix) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.withDefaultNamespace(c.getName() + "_" + suffix));
    }

    private static Item item(DyeColor c, String suffix) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.withDefaultNamespace(c.getName() + "_" + suffix));
    }

    public static Block block_WOOL(DyeColor c) { return block(c, "wool"); }
    public static Block block_CARPET(DyeColor c) { return block(c, "carpet"); }
    public static Block block_CONCRETE(DyeColor c) { return block(c, "concrete"); }
    public static Block block_TERRACOTTA(DyeColor c) { return block(c, "terracotta"); }
    public static Block block_STAINED_GLASS(DyeColor c) { return block(c, "stained_glass"); }
    public static Block block_STAINED_GLASS_PANE(DyeColor c) { return block(c, "stained_glass_pane"); }
    public static Block block_BANNER(DyeColor c) { return block(c, "banner"); }
    public static Block block_WALL_BANNER(DyeColor c) { return block(c, "wall_banner"); }
    public static Block block_BED(DyeColor c) { return block(c, "bed"); }
    public static Block block_CANDLE(DyeColor c) { return block(c, "candle"); }
    public static Block block_CONCRETE_POWDER(DyeColor c) { return block(c, "concrete_powder"); }
    public static Block block_GLAZED_TERRACOTTA(DyeColor c) { return block(c, "glazed_terracotta"); }
    public static Block block_SHULKER_BOX(DyeColor c) { return block(c, "shulker_box"); }

    public static Item item_WOOL(DyeColor c) { return item(c, "wool"); }
    public static Item item_CARPET(DyeColor c) { return item(c, "carpet"); }
    public static Item item_BANNER(DyeColor c) { return item(c, "banner"); }
    public static Item item_DYE(DyeColor c) { return item(c, "dye"); }
    public static Item item_BED(DyeColor c) { return item(c, "bed"); }

    /** Cor 0xRRGGBB para o DustParticleOptions do 1.21.1 (que recebe um vetor). */
    public static org.joml.Vector3f dust(int rgb) {
        return net.minecraft.world.phys.Vec3.fromRGB24(rgb).toVector3f();
    }
}
