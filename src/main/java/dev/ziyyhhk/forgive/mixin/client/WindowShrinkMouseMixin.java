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
 * event) at the source, using the *measured* window displacement since the
 * previous mouse event. When the window actually moves by D, client
 * coordinates shift by -D and the next onMove delta reads (real - D).
 * Subtracting the measured D from the stored last cursor position before
 * the delta is computed makes the reported delta exactly the real
 * movement. Measuring (vs queueing the requested move) makes this immune
 * to WM animation, rounding and async timing.
 */
@Mixin(MouseHandler.class)
public abstract class WindowShrinkMouseMixin {
    @Shadow private double xpos;
    @Shadow private double ypos;

    private static long forgive$lastDbgMs = 0L;

    @Inject(method = "onMove", at = @At("HEAD"))
    private void forgive$reoriginAfterWindowMove(long window, double x, double y, CallbackInfo ci) {
        int[] shift = WindowShrinkEvent.consumeMeasuredShift();
        long dbgNow = System.currentTimeMillis();
        if (dbgNow - forgive$lastDbgMs >= 100L) {
            forgive$lastDbgMs = dbgNow;
            dev.ziyyhhk.forgive.Forgive.LOGGER.info("[SHRINKDBG] onMove x={} y={} xpos={} ypos={} delta={}x{} shift={}x{}",
                    String.format("%.1f", x), String.format("%.1f", y),
                    String.format("%.1f", xpos), String.format("%.1f", ypos),
                    String.format("%.1f", x - xpos), String.format("%.1f", y - ypos),
                    shift[0], shift[1]);
        }
        if (shift[0] != 0) {
            xpos -= shift[0];
        }
        if (shift[1] != 0) {
            ypos -= shift[1];
        }
    }
}
