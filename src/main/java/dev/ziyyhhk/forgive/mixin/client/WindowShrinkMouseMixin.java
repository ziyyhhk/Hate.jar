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
 * shift by -D and the next onMove delta reads (real - D). Subtracting the
 * measured D from the stored last cursor position before the delta is
 * computed makes the reported delta exactly the real movement. During the
 * event raw input is forced off (see WindowShrinkEvent), so this
 * MotionNotify path is the one that runs; measurement is throttled inside
 * WindowShrinkEvent to avoid per-event X11 roundtrips.
 */
@Mixin(MouseHandler.class)
public abstract class WindowShrinkMouseMixin {
    @Shadow private double xpos;
    @Shadow private double ypos;

    @Inject(method = "onMove", at = @At("HEAD"))
    private void forgive$reoriginAfterWindowMove(long window, double x, double y, CallbackInfo ci) {
        int[] shift = WindowShrinkEvent.consumeMeasuredShift();
        if (shift[0] != 0) {
            xpos -= shift[0];
        }
        if (shift[1] != 0) {
            ypos -= shift[1];
        }
    }
}
