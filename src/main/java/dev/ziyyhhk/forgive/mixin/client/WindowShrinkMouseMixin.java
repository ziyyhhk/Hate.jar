package dev.ziyyhhk.forgive.mixin.client;

import dev.ziyyhhk.forgive.client.WindowShrinkEvent;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Cancels the fake delta injected by OS window moves. GLFW 3.3.1 X11
 * disabled-cursor mode leaves the physical cursor at its root position
 * when the window moves, so the next motion reports
 * delta = realMovement - windowDelta (XWayland also emits a move-motion
 * event before any warp could compensate). Subtracting the accumulated
 * requested displacement from the stored origin before vanilla computes
 * the delta makes it exactly the real movement, under both compositor
 * behaviors. Raw mode is forced off during the event (direct GLFW call in
 * WindowShrinkEvent), and consumeWindowShift never corrects in raw mode.
 * Also feeds the SHRINKDBG diagnostic counters (pre-correction delta).
 */
@Mixin(MouseHandler.class)
public abstract class WindowShrinkMouseMixin {
    @Shadow private double xpos;
    @Shadow private double ypos;

    @Inject(method = "onMove", at = @At("HEAD"))
    private void forgive$reoriginAfterWindowMove(long window, double x, double y, CallbackInfo ci) {
        WindowShrinkEvent.diagOnMove(x - this.xpos, y - this.ypos);
        int[] shift = WindowShrinkEvent.consumeWindowShift();
        if (shift[0] != 0) {
            xpos -= shift[0];
        }
        if (shift[1] != 0) {
            ypos -= shift[1];
        }
    }
}
