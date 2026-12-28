package dev.ziyyhhk.forgive.client;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/**
 * Phase 2 event: if the game is fullscreen, drop it to a window, then jerk
 * the OS window around the screen for a few seconds. The window stays
 * windowed afterwards; only the shake stops.
 */
public final class WindowShakeEvent {
    private static final long DURATION_MS = 3200L;
    // Give the window manager a moment to finish the fullscreen -> windowed
    // transition before reading the restored position.
    private static final long SETTLE_MS = 150L;

    private static boolean pending = false;
    private static boolean active = false;
    private static long pendingUntilMs = 0L;
    private static long startMs = 0L;
    private static int baseX = 0;
    private static int baseY = 0;

    private WindowShakeEvent() {
    }

    public static void stop() {
        pending = false;
        active = false;
    }

    public static void start() {
        WindowShrinkEvent.stop();
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return;
        }
        if (mc.getWindow().isFullscreen()) {
            mc.getWindow().toggleFullScreen();
        }
        pending = true;
        active = false;
        pendingUntilMs = Util.getMillis() + SETTLE_MS;
    }

    public static void update() {
        if (pending) {
            if (Util.getMillis() < pendingUntilMs) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            if (mc == null) {
                pending = false;
                return;
            }
            long handle = mc.getWindow().getWindow();
            int[] x = new int[1];
            int[] y = new int[1];
            GLFW.glfwGetWindowPos(handle, x, y);
            baseX = x[0];
            baseY = y[0];
            startMs = Util.getMillis();
            pending = false;
            active = true;
        }
        if (!active) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            active = false;
            return;
        }
        long handle = mc.getWindow().getWindow();
        long elapsed = Util.getMillis() - startMs;
        if (elapsed >= DURATION_MS) {
            active = false;
            WindowShrinkEvent.moveWindowCompensated(handle, baseX, baseY);
            return;
        }
        double t = elapsed / 1000.0;
        // Settle during the last 600 ms instead of snapping back.
        double fade = Math.min(1.0, (DURATION_MS - elapsed) / 600.0);
        double dx = (Math.sin(t * 2.1) * 70.0
                + Math.sin(t * 23.0) * 9.0
                + Math.sin(t * 37.0) * 5.0) * fade;
        double dy = (Math.cos(t * 1.7) * 45.0
                + Math.cos(t * 19.0) * 8.0
                + Math.sin(t * 31.0) * 4.0) * fade;
        WindowShrinkEvent.moveWindowCompensated(handle, baseX + (int) Math.round(dx), baseY + (int) Math.round(dy));
    }
}
