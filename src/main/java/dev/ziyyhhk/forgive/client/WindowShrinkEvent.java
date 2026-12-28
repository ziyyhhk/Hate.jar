package dev.ziyyhhk.forgive.client;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWVidMode;

/**
 * Phase 2 event: force a small windowed window (854x480, centred) for
 * 60 seconds. Trying to go fullscreen/maximise or resize during the event
 * is immediately undone. The window sways with the player's view: looking
 * left/right/up/down moves it that way, eased (exponentially damped) and
 * clamped so it never leaves the screen. Afterwards the size/position
 * lock is released; the window stays small and windowed.
 */
public final class WindowShrinkEvent {
    private static final long DURATION_MS = 60_000L;
    private static final long SETTLE_MS = 150L;
    private static final int TARGET_W = 854;
    private static final int TARGET_H = 480;

    private static final int[] SIZE = new int[2];
    private static final int[] POS = new int[2];

    private static boolean pending = false;
    private static boolean active = false;
    private static long pendingUntilMs = 0L;
    private static long startMs = 0L;
    private static long lastMs = 0L;
    private static int baseX = 0;
    private static int baseY = 0;
    private static int winW = TARGET_W;
    private static int winH = TARGET_H;
    private static int screenW = 0;
    private static int screenH = 0;
    private static double curX = 0.0;
    private static double curY = 0.0;
    private static int lastSetX = Integer.MIN_VALUE;
    private static int lastSetY = Integer.MIN_VALUE;
    private static float startYaw = 0.0f;
    private static float startPitch = 0.0f;

    private WindowShrinkEvent() {
    }

    public static void stop() {
        pending = false;
        active = false;
    }

    public static void start() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return;
        }
        WindowShakeEvent.stop();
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
            pending = false;
            activate();
            if (!active) {
                return;
            }
        }
        if (!active) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            active = false;
            return;
        }
        long now = Util.getMillis();
        long elapsed = now - startMs;
        if (elapsed >= DURATION_MS) {
            active = false;
            return;
        }
        long handle = mc.getWindow().getWindow();
        if (GLFW.glfwGetWindowAttrib(handle, GLFW.GLFW_ICONIFIED) == GLFW.GLFW_TRUE) {
            GLFW.glfwRestoreWindow(handle);
        }
        if (mc.getWindow().isFullscreen()) {
            mc.getWindow().toggleFullScreen();
        } else if (GLFW.glfwGetWindowAttrib(handle, GLFW.GLFW_MAXIMIZED) == GLFW.GLFW_TRUE) {
            GLFW.glfwRestoreWindow(handle);
        }
        GLFW.glfwGetWindowSize(handle, SIZE, POS);
        if (SIZE[0] != winW || SIZE[1] != winH) {
            GLFW.glfwSetWindowSize(handle, winW, winH);
        }

        double targetX = 0.0;
        double targetY = 0.0;
        if (mc.player != null) {
            double dyaw = clampAngle(mc.player.getYRot() - startYaw, 75.0);
            double dpitch = clampAngle(mc.player.getXRot() - startPitch, 60.0);
            double travelX = Math.max(0, (screenW - winW) / 2);
            double travelY = Math.max(0, (screenH - winH) / 2);
            targetX = Math.sin(Math.toRadians(dyaw)) * travelX * 0.8;
            targetY = Math.sin(Math.toRadians(dpitch)) * travelY * 0.8;
        }
        // Small idle drift so the motion does not feel mechanical.
        targetX += Math.sin(now / 900.0) * 3.0;
        targetY += Math.cos(now / 1100.0) * 2.0;
        // Ease back to centre during the last second.
        long remaining = DURATION_MS - elapsed;
        if (remaining < 1000L) {
            double f = remaining / 1000.0;
            targetX *= f;
            targetY *= f;
        }
        long dt = Math.min(now - lastMs, 100L);
        lastMs = now;
        double k = 1.0 - Math.exp(-dt * 0.008);
        curX += (targetX - curX) * k;
        curY += (targetY - curY) * k;

        int x = clamp(baseX + (int) Math.round(curX), 0, Math.max(0, screenW - winW));
        int y = clamp(baseY + (int) Math.round(curY), 0, Math.max(0, screenH - winH));
        if (x != lastSetX || y != lastSetY) {
            GLFW.glfwSetWindowPos(handle, x, y);
            lastSetX = x;
            lastSetY = y;
        }
    }

    private static void activate() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return;
        }
        GLFWVidMode mode = GLFW.glfwGetVideoMode(GLFW.glfwGetPrimaryMonitor());
        if (mode == null) {
            return;
        }
        screenW = mode.width();
        screenH = mode.height();
        winW = Math.min(TARGET_W, screenW);
        winH = Math.min(TARGET_H, screenH);
        long handle = mc.getWindow().getWindow();
        GLFW.glfwSetWindowSize(handle, winW, winH);
        baseX = Math.max(0, (screenW - winW) / 2);
        baseY = Math.max(0, (screenH - winH) / 2);
        GLFW.glfwSetWindowPos(handle, baseX, baseY);
        lastSetX = baseX;
        lastSetY = baseY;
        curX = 0.0;
        curY = 0.0;
        if (mc.player != null) {
            startYaw = mc.player.getYRot();
            startPitch = mc.player.getXRot();
        }
        startMs = Util.getMillis();
        lastMs = startMs;
        active = true;
    }

    private static double clampAngle(double deg, double max) {
        double d = deg % 360.0;
        if (d > 180.0) d -= 360.0;
        if (d < -180.0) d += 360.0;
        return Math.max(-max, Math.min(max, d));
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
