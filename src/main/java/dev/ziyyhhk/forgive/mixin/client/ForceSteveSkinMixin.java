package dev.ziyyhhk.forgive.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Force the local player to render with the classic wide Steve skin
 * (textures/entity/player/wide/steve.png) instead of their profile skin.
 */
@Mixin(AbstractClientPlayer.class)
public abstract class ForceSteveSkinMixin {
    private static final ResourceLocation FORGIVE_STEVE =
            new ResourceLocation("minecraft", "textures/entity/player/wide/steve.png");

    @Inject(method = "getSkinTextureLocation", at = @At("HEAD"), cancellable = true)
    private void forgive$forceSteveTexture(CallbackInfoReturnable<ResourceLocation> cir) {
        AbstractClientPlayer self = (AbstractClientPlayer) (Object) this;
        if (Minecraft.getInstance().player == self) {
            cir.setReturnValue(FORGIVE_STEVE);
        }
    }

    @Inject(method = "getModelName", at = @At("HEAD"), cancellable = true)
    private void forgive$forceSteveModel(CallbackInfoReturnable<String> cir) {
        AbstractClientPlayer self = (AbstractClientPlayer) (Object) this;
        if (Minecraft.getInstance().player == self) {
            cir.setReturnValue("default");
        }
    }
}
