package dev.ziyyhhk.forgive.client;

import org.joml.Matrix4f;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.util.Mth;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Classic item-pickup look for non-block items: one flat, camera-facing
 * sprite instead of a rotating 3D model. Block items use the vanilla 3D
 * item renderer. The item's particle/icon sprite is reused so no extra
 * textures or shaders are required; sprites are cached per item (stacks
 * with NBT bypass the cache).
 */
public final class FlatItemEntityRenderer extends EntityRenderer<ItemEntity> {
    private static final Map<Item, TextureAtlasSprite> SPRITES = new ConcurrentHashMap<>();
    private final ItemEntityRenderer vanilla;

    public FlatItemEntityRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.vanilla = new ItemEntityRenderer(context);
    }

    @Override
    public void render(ItemEntity entity, float entityYaw, float partialTicks,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        ItemStack stack = entity.getItem();
        if (stack.isEmpty()) {
            return;
        }

        // Blocks stay normal 3D item entities. Food and other non-block
        // items use the flat camera-facing sprite without spinning.
        if (stack.getItem() instanceof BlockItem) {
            vanilla.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
            return;
        }

        ItemRenderer itemRenderer = Minecraft.getInstance().getItemRenderer();
        TextureAtlasSprite sprite;
        if (stack.getTag() != null) {
            // NBT-driven icons (written books, banners, etc.) are resolved
            // per stack instead of being cached by item.
            BakedModel model = itemRenderer.getModel(stack, entity.level(), null, 0);
            sprite = model.getParticleIcon();
        } else {
            Item item = stack.getItem();
            sprite = SPRITES.get(item);
            if (sprite == null) {
                BakedModel model = itemRenderer.getModel(new ItemStack(item), entity.level(), null, 0);
                sprite = model.getParticleIcon();
                if (sprite != null) {
                    SPRITES.put(item, sprite);
                }
            }
        }
        if (sprite == null) {
            return;
        }

        float age = entity.getAge() + partialTicks;
        float hover = Mth.sin((float) (age / 10.0F + entity.getBbHeight())) * 0.1F + 0.1F;

        poseStack.pushPose();
        poseStack.translate(0.0D, hover + 0.25D, 0.0D);
        poseStack.mulPose(Minecraft.getInstance().gameRenderer.getMainCamera().rotation());

        float size = 0.25F;
        Matrix4f matrix = poseStack.last().pose();
        // FULL_BRIGHT samples lightmap texel (15,15); OldLightingMixin makes
        // the whole lightmap neutral grayscale, so this stays untinted white
        // instead of the vanilla warm tint (which turned flat items red).
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityCutoutNoCull(sprite.atlasLocation()));

        drawVertex(consumer, matrix, -size, -size,
                sprite.getU0(), sprite.getV1(), LightTexture.FULL_BRIGHT);
        drawVertex(consumer, matrix, -size, size,
                sprite.getU0(), sprite.getV0(), LightTexture.FULL_BRIGHT);
        drawVertex(consumer, matrix, size, size,
                sprite.getU1(), sprite.getV0(), LightTexture.FULL_BRIGHT);
        drawVertex(consumer, matrix, size, -size,
                sprite.getU1(), sprite.getV1(), LightTexture.FULL_BRIGHT);

        poseStack.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(ItemEntity entity) {
        return new ResourceLocation("minecraft", "textures/entity/item/placeholder");
    }

    private static void drawVertex(VertexConsumer consumer, Matrix4f matrix,
                                  float x, float y, float u, float v, int light) {
        consumer.vertex(matrix, x, y, 0.0F)
                .color(1.0F, 1.0F, 1.0F, 1.0F)
                .uv(u, v)
                .overlayCoords(0)
                .uv2(light)
                .normal(0.0F, 0.0F, 1.0F)
                .endVertex();
    }
}