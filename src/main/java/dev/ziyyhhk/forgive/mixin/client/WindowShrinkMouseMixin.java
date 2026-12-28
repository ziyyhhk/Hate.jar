package dev.ziyyhhk.forgive.mixin.client;

import dev.ziyyhhk.forgive.client.WindowShrinkEvent;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Cancels the fake camera delta injected by OS window moves (window_shrink
 * event) at the source. When the window moves by D, client coordinates
 * shift by -D, so the next onMove delta is (real - D). Subtracting the
 * queued displacement from the stored last cursor position before the
 * delta is computed makes the reported delta exactly the real movement,
 * regardless of sensitivity, smoothing, or raw-input mode.
 */
@Mixin(MouseHandler.class)
public abstract class WindowShrinkMouseMixin {
    @Shadow private double xpos;
    @Shadow private double ypos;

    @Inject(method = "onMove", at = @At("HEAD"))
    private void forgive$reoriginAfterWindowMove(long window, double x, double y, CallbackInfo ci) {
        int dx = WindowShrinkEvent.consumeShiftX();
        int dy = WindowShrinkEvent.consumeShiftY();
        if (dx != 0) {
            xpos -= dx;
        }
        if (dy != 0) {
            ypos -= dy;
        }
    }
}
