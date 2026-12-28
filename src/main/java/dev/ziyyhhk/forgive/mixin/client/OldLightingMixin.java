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
 * tint was added in Beta 1.8). Convert the finished lightmap to grayscale
 * each time vanilla uploads it, using perceived luminance (Rec.601) instead
 * of a plain RGB average: averaging darkened warm torch light badly, and
 * keeping "bright" pixels untinted let the warm tint through (which turned
 * full-bright flat items red). Luminance keeps torches at their vanilla
 * perceived brightness, just cold/gray like Beta.
 * The upload is skipped when the converted result is unchanged.
 */
@Mixin(LightTexture.class)
public abstract class OldLightingMixin {
    @Shadow @Final private NativeImage lightPixels;
    @Shadow @Final private DynamicTexture lightTexture;

    private static final int[] FORGIVE_LAST = new int[256];
    private static final int[] FORGIVE_SCRATCH = new int[256];
    private static boolean FORGIVE_LAST_VALID = false;

    @Inject(method = "updateLightTexture", at = @At("TAIL"))
    private void forgive$grayscaleLightmap(float partialTicks, CallbackInfo ci) {
        int w = lightPixels.getWidth();
        int h = lightPixels.getHeight();
        if (w * h != FORGIVE_LAST.length) {
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    lightPixels.setPixelRGBA(x, y, forgive$gray(lightPixels.getPixelRGBA(x, y)));
                }
            }
            FORGIVE_LAST_VALID = false;
            lightTexture.upload();
            return;
        }
        boolean unchanged = FORGIVE_LAST_VALID;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int i = y * w + x;
                int fixed = forgive$gray(lightPixels.getPixelRGBA(x, y));
                FORGIVE_SCRATCH[i] = fixed;
                if (fixed != FORGIVE_LAST[i]) {
                    unchanged = false;
                }
            }
        }
        if (unchanged) {
            return;
        }
        System.arraycopy(FORGIVE_SCRATCH, 0, FORGIVE_LAST, 0, FORGIVE_LAST.length);
        FORGIVE_LAST_VALID = true;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                lightPixels.setPixelRGBA(x, y, FORGIVE_SCRATCH[y * w + x]);
            }
        }
        lightTexture.upload();
    }

    private static int forgive$gray(int p) {
        int r = p & 0xFF;
        int g = (p >>> 8) & 0xFF;
        int b = (p >>> 16) & 0xFF;
        int lum = (299 * r + 587 * g + 114 * b) / 1000;
        return (p & 0xFF000000) | (lum << 16) | (lum << 8) | lum;
    }
}
