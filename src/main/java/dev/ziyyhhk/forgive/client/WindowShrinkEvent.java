package dev.ziyyhhk.forgive.client;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWVidMode;

/**
 * Phase 2 event: force a small windowed window for 60 seconds. Trying to go
 * fullscreen/maximise during the event is undone. The window sways with the
 * player's view (eased, clamped on-screen).
 * Linux note: never fight the window manager per-frame. The real size is
 * adopted once after activation (Linux WMs adjust for decorations), size /
 * fullscreen enforcement runs at most 4x/sec with tolerance, and position
 * updates are deadbanded + throttled. Per-frame glfwSetWindowSize/Pos on
 * Linux makes the WM reconfigure constantly and can feed mouse-delta
 * spikes back into the camera, shaking/rotating the view by itself.
 */
public final class WindowShrinkEvent {
    private static final long DURATION_MS = 60_000L;
    private static final long SETTLE_MS = 150L;
    private static final int TARGET_W = 854;
    private static final int TARGET_H = 480;
    private static final long ENFORCE_MS = 250L;
    private static final long MOVE_MS = 50L;

    private static final int[] SIZE = new int[2];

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
    private static float lastRawYaw = 0.0f;
    private static float lastRawPitch = 0.0f;
    private static long stillMs = 0L;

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
            if (now - lastMoveMs < 120L) {
                // Artifact-blind window: yaw/pitch changes just after we move
                // the window are cursor-warp fakes from the WM move, not the
                // player. Resync and discard them so they can never feed the
                // sway target (that loop shook the camera by itself).
                lastRawYaw = yaw;
                lastRawPitch = pitch;
                smoothYaw = yaw;
                smoothPitch = pitch;
                stillMs = 0L;
            } else {
                if (dt > 0) {
                    double yawRate = Math.abs(clampAngle(yaw - lastRawYaw, 180.0)) * 1000.0 / dt;
                    double pitchRate = Math.abs(clampAngle(pitch - lastRawPitch, 180.0)) * 1000.0 / dt;
                    if (Math.max(yawRate, pitchRate) < 45.0) {
                        stillMs += dt;
                    } else {
                        stillMs = 0L;
                    }
                }
                lastRawYaw = yaw;
                lastRawPitch = pitch;
                double a = Math.min(1.0, dt * 0.004);
                smoothYaw += clampAngle(yaw - smoothYaw, 180.0) * a;
                smoothPitch += clampAngle(pitch - smoothPitch, 180.0) * a;
            }
            double dyaw = deadband(clampAngle(smoothYaw - startYaw, 75.0), 4.0);
            double dpitch = deadband(clampAngle(smoothPitch - startPitch, 60.0), 4.0);
            double travelX = Math.max(0, (screenW - winW) / 2);
            double travelY = Math.max(0, (screenH - winH) / 2);
            targetX = Math.sin(Math.toRadians(dyaw)) * travelX * 0.35;
            targetY = Math.sin(Math.toRadians(dpitch)) * travelY * 0.35;
        }
        long remaining = DURATION_MS - elapsed;
        if (remaining < 1000L) {
            double f = remaining / 1000.0;
            targetX *= f;
            targetY *= f;
        }
        // Move only once the view has settled. On Linux, moving the window
        // mid-turn shifts it relative to the warped cursor, injecting fake
        // mouse deltas that shake the camera in a feedback loop.
        if (stillMs >= 250L) {
            double maxStep = 120.0 * dt / 1000.0;
            curX += clampD(targetX - curX, -maxStep, maxStep);
            curY += clampD(targetY - curY, -maxStep, maxStep);
        }

        if (now - lastMoveMs < MOVE_MS) {
            return;
        }
        int x = clamp(baseX + (int) Math.round(curX / 4.0) * 4, 0, Math.max(0, screenW - winW));
        int y = clamp(baseY + (int) Math.round(curY / 4.0) * 4, 0, Math.max(0, screenH - winH));
        if (Math.abs(x - lastSetX) + Math.abs(y - lastSetY) >= 6) {
            GLFW.glfwSetWindowPos(handle, x, y);
            lastSetX = x;
            lastSetY = y;
            lastMoveMs = now;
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

    private static final int[] POS2 = new int[2];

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
        sizeAdopted = false;
        if (mc.player != null) {
            startYaw = mc.player.getYRot();
            startPitch = mc.player.getXRot();
            smoothYaw = lastRawYaw = startYaw;
            smoothPitch = lastRawPitch = startPitch;
            stillMs = 0L;
        }
        startMs = Util.getMillis();
        lastUpdateMs = startMs;
        lastEnforceMs = startMs;
        lastMoveMs = startMs;
        active = true;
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
