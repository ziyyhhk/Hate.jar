package dev.ziyyhhk.forgive.mixin.client;

import dev.ziyyhhk.forgive.client.WindowShrinkEvent;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.InjectionPoint;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Diagnostic observer (Fix28): records the delta MouseHandler is about to
 * see on every onMove (x - xpos) so WindowShrinkEvent can log observed
 * mouse delta vs requested window displacement vs live raw-mode flag.
 * Makes no correction on its own.
 */
@Mixin(MouseHandler.class)
public abstract class WindowShrinkMouseMixin {
    @Shadow private double xpos;
    @Shadow private double ypos;

    @Inject(method = "onMove", at = @At("HEAD"))
    private void forgive$diagOnMove(long window, double x, double y, CallbackInfo ci) {
        WindowShrinkEvent.diagOnMove(x - this.xpos, y - this.ypos);
    }
}
