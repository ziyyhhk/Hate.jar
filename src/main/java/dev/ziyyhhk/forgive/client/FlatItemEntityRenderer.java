package dev.ziyyhhk.forgive.client;

import org.joml.Matrix4f;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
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
import net.minecraft.world.item.ItemStack;

/**
 * Classic item-pickup look: one flat, camera-facing sprite instead of a
 * rotating 3D model. The item's particle/icon sprite is reused so no extra
 * textures or shaders are required.
 */
public final class FlatItemEntityRenderer extends EntityRenderer<ItemEntity> {
    public FlatItemEntityRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(ItemEntity entity, float entityYaw, float partialTicks,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        ItemStack stack = entity.getItem();
        if (stack.isEmpty()) {
            return;
        }

        ItemRenderer itemRenderer = Minecraft.getInstance().getItemRenderer();
        BakedModel model = itemRenderer.getModel(stack, entity.level(), null, 0);
        TextureAtlasSprite sprite = model.getParticleIcon();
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
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityCutoutNoCull(sprite.atlasLocation()));

        drawVertex(consumer, matrix, -size, -size,
                sprite.getU0(), sprite.getV1(), packedLight);
        drawVertex(consumer, matrix, -size, size,
                sprite.getU0(), sprite.getV0(), packedLight);
        drawVertex(consumer, matrix, size, size,
                sprite.getU1(), sprite.getV0(), packedLight);
        drawVertex(consumer, matrix, size, -size,
                sprite.getU1(), sprite.getV1(), packedLight);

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
                .uv2(LightTexture.block(light), LightTexture.sky(light))
                .normal(0.0F, 0.0F, 1.0F)
                .endVertex();
    }
}