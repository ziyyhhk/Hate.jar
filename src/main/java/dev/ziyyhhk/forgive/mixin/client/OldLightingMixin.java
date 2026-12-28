package dev.ziyyhhk.forgive.mixin.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Beta 1.3 - 1.7.3 used a grayscale lightmap with no warm torch tint (the
 * tint was added in Beta 1.8). Re-grayscale the finished lightmap each
 * time vanilla uploads it so block light (torches, lava, ...) loses its
 * orange/yellow color and the old cold look comes back.
 */
@Mixin(LightTexture.class)
public abstract class OldLightingMixin {
    @Shadow @Final private NativeImage lightPixels;
    @Shadow @Final private DynamicTexture lightTexture;

    @Inject(method = "updateLightTexture", at = @At("TAIL"))
    private void forgive$grayscaleLightmap(float partialTicks, CallbackInfo ci) {
        int w = lightPixels.getWidth();
        int h = lightPixels.getHeight();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int p = lightPixels.getPixelRGBA(x, y);
                int a = (p >>> 24) & 0xFF;
                int r = p & 0xFF;
                int g = (p >>> 8) & 0xFF;
                int b = (p >>> 16) & 0xFF;
                int gray = (r + g + b) / 3;
                // Keep genuinely bright pixels (torch/lava block light) warm and
                // bright; only desaturate the dimmer ambient/block-light values.
                int fixed = gray >= 200 ? p : (a << 24) | (gray << 16) | (gray << 8) | gray;
                lightPixels.setPixelRGBA(x, y, fixed);
            }
        }
        lightTexture.upload();
    }
}
