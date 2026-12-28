package dev.ziyyhhk.forgive.client;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWVidMode;

/**
 * Phase 2 event: force a small windowed window for 60 seconds. Trying to go
 * fullscreen/maximise during the event is undone. The window follows the
 * look direction continuously (smoothed yaw/pitch, velocity-clamped).
 *
 * Linux physics: while the mouse is grabbed (relative mode), moving the OS
 * window by D injects a fake camera delta of about -D (cursor stays put,
 * window centre moves). Fighting it with gates/blind windows kills sync;
 * re-centring the cursor does not help (relative mode ignores/warps it
 * back). So instead: move in small steps and counter-rotate the player by
 * the exact amount the move will inject, using MouseHandler's own math
 * (factor = ((sens*0.6)+0.2)^3 * 8 * 0.6 degrees per cursor pixel, before
 * its internal smoothing). Compensation is queued and applied at the next
 * client tick end, after that tick's mouse consumption and before render,
 * so the fake delta and its cancellation land in the same frame.
 */
public final class WindowShrinkEvent {
    private static final long DURATION_MS = 60_000L;
    private static final long SETTLE_MS = 150L;
    private static final int TARGET_W = 854;
    private static final int TARGET_H = 480;
    private static final long ENFORCE_MS = 250L;
    private static final long MOVE_MS = 33L;

    private static final int[] SIZE = new int[2];
    private static final int[] POS2 = new int[2];

    private static boolean pending = false;
    private static boolean active = false;
    private static boolean sizeAdopted = false;
    private static long pendingUntilMs = 0L;
    private static long startMs = 0L;
    private static long lastEnforceMs = 0L;
    private static long lastMoveMs = 0L;
    private static int baseX = 0;
    private static int baseY = 0;
    private static int winW = TARGET_W;
    private static int winH = TARGET_H;
    private static int screenW = 0;
    private static int screenH = 0;
    private static double curX = 0.0;
    private static double curY = 0.0;
    private static long lastUpdateMs = 0L;
    private static int lastSetX = Integer.MIN_VALUE;
    private static int lastSetY = Integer.MIN_VALUE;
    private static float startYaw = 0.0f;
    private static float startPitch = 0.0f;
    private static float smoothYaw = 0.0f;
    private static float smoothPitch = 0.0f;
    private static double pendingYawDeg = 0.0;
    private static double pendingPitchDeg = 0.0;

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

    /** Called at client tick END: apply queued compensation first. */
    public static void updateFromTick() {
        applyPendingCompensation();
        update();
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

        if (now - lastEnforceMs >= ENFORCE_MS) {
            lastEnforceMs = now;
            enforce(mc, handle);
        }

        double targetX = 0.0;
        double targetY = 0.0;
        long dt = Math.min(now - lastUpdateMs, 100L);
        lastUpdateMs = now;
        if (mc.player != null) {
            float yaw = mc.player.getYRot();
            float pitch = mc.player.getXRot();
            double a = Math.min(1.0, dt * 0.008);
            smoothYaw += clampAngle(yaw - smoothYaw, 360.0) * a;
            smoothPitch += clampAngle(pitch - smoothPitch, 360.0) * a;
            double dyaw = deadband(clampAngle(smoothYaw - startYaw, 75.0), 2.5);
            double dpitch = deadband(clampAngle(smoothPitch - startPitch, 60.0), 2.5);
            double travelX = Math.max(0, (screenW - winW) / 2);
            double travelY = Math.max(0, (screenH - winH) / 2);
            targetX = Math.sin(Math.toRadians(dyaw)) * travelX * 0.5;
            targetY = Math.sin(Math.toRadians(dpitch)) * travelY * 0.5;
        }
        long remaining = DURATION_MS - elapsed;
        if (remaining < 1000L) {
            double f = remaining / 1000.0;
            targetX *= f;
            targetY *= f;
        }
        {
            double maxStep = 240.0 * dt / 1000.0;
            curX += clampD(targetX - curX, -maxStep, maxStep);
            curY += clampD(targetY - curY, -maxStep, maxStep);
        }

        if (now - lastMoveMs < MOVE_MS) {
            return;
        }
        int x = clamp(baseX + (int) Math.round(curX / 2.0) * 2, 0, Math.max(0, screenW - winW));
        int y = clamp(baseY + (int) Math.round(curY / 2.0) * 2, 0, Math.max(0, screenH - winH));
        if (Math.abs(x - lastSetX) + Math.abs(y - lastSetY) >= 4) {
            int dx = x - lastSetX;
            int dy = y - lastSetY;
            GLFW.glfwSetWindowPos(handle, x, y);
            lastSetX = x;
            lastSetY = y;
            lastMoveMs = now;
            queueCompensation(mc, dx, dy);
        }
    }

    private static void enforce(Minecraft mc, long handle) {
        if (GLFW.glfwGetWindowAttrib(handle, GLFW.GLFW_ICONIFIED) == GLFW.GLFW_TRUE) {
            GLFW.glfwRestoreWindow(handle);
            return;
        }
        if (mc.getWindow().isFullscreen()) {
            mc.getWindow().toggleFullScreen();
            GLFW.glfwSetWindowSize(handle, winW, winH);
            return;
        }
        if (GLFW.glfwGetWindowAttrib(handle, GLFW.GLFW_MAXIMIZED) == GLFW.GLFW_TRUE) {
            GLFW.glfwRestoreWindow(handle);
            GLFW.glfwSetWindowSize(handle, winW, winH);
            return;
        }
        GLFW.glfwGetWindowSize(handle, SIZE, POS2);
        if (!sizeAdopted) {
            if (SIZE[0] >= 16 && SIZE[1] >= 16) {
                winW = SIZE[0];
                winH = SIZE[1];
                baseX = clamp(baseX, 0, Math.max(0, screenW - winW));
                baseY = clamp(baseY, 0, Math.max(0, screenH - winH));
                sizeAdopted = true;
            }
            return;
        }
        if (Math.abs(SIZE[0] - winW) > 8 || Math.abs(SIZE[1] - winH) > 8) {
            GLFW.glfwSetWindowSize(handle, winW, winH);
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
        GLFW.glfwGetWindowPos(handle, POS2, SIZE);
        int oldX = POS2[0];
        int oldY = SIZE[0];
        GLFW.glfwGetWindowSize(handle, SIZE, POS2);
        int oldW = SIZE[0];
        int oldH = SIZE[1];
        GLFW.glfwSetWindowSize(handle, winW, winH);
        baseX = Math.max(0, (screenW - winW) / 2);
        baseY = Math.max(0, (screenH - winH) / 2);
        GLFW.glfwSetWindowPos(handle, baseX, baseY);
        int centerDx = (baseX + winW / 2) - (oldX + oldW / 2);
        int centerDy = (baseY + winH / 2) - (oldY + oldH / 2);
        queueCompensation(mc, centerDx, centerDy);
        lastSetX = baseX;
        lastSetY = baseY;
        curX = 0.0;
        curY = 0.0;
        sizeAdopted = false;
        if (mc.player != null) {
            startYaw = mc.player.getYRot();
            startPitch = mc.player.getXRot();
            smoothYaw = startYaw;
            smoothPitch = startPitch;
        }
        startMs = Util.getMillis();
        lastUpdateMs = startMs;
        lastEnforceMs = startMs;
        lastMoveMs = startMs;
        active = true;
    }

    /**
     * A window move of (dx,dy) will inject a fake cursor delta of (-dx,-dy)
     * at the next mouse poll. Queue the exact counter-rotation now; it is
     * applied at the next tick end, after that tick's mouse consumption.
     */
    private static void queueCompensation(Minecraft mc, int dx, int dy) {
        if (mc == null || mc.player == null || (dx == 0 && dy == 0)) {
            return;
        }
        double sens = mc.options.sensitivity().get();
        double base = sens * 0.6 + 0.2;
        double k = base * base * base * 8.0 * 0.6;
        pendingYawDeg += dx * k;
        double pitch = dy * k;
        if (mc.options.invertYMouse().get()) {
            pitch = -pitch;
        }
        pendingPitchDeg += pitch;
    }

    private static void applyPendingCompensation() {
        if (pendingYawDeg == 0.0 && pendingPitchDeg == 0.0) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.player != null) {
            mc.player.setYRot(mc.player.getYRot() + (float) pendingYawDeg);
            float p = mc.player.getXRot() + (float) pendingPitchDeg;
            mc.player.setXRot(Math.max(-90.0f, Math.min(90.0f, p)));
        }
        pendingYawDeg = 0.0;
        pendingPitchDeg = 0.0;
    }

    private static double deadband(double v, double d) {
        return Math.abs(v) < d ? 0.0 : v;
    }

    private static double clampAngle(double deg, double max) {
        double d = deg % 360.0;
        if (d > 180.0) d -= 360.0;
        if (d < -180.0) d += 360.0;
        return Math.max(-max, Math.min(max, d));
    }

    private static double clampD(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
