package dev.ziyyhhk.forgive.client;

import dev.ziyyhhk.forgive.Forgive;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWVidMode;

/**
 * Phase 2 event: force a small windowed window for 60 seconds. Trying to go
 * fullscreen/maximise during the event is undone. The window follows the
 * look direction continuously (smoothed yaw/pitch, velocity-clamped).
 *
 * Linux/XWayland mouse physics: while the mouse is grabbed, moving the OS
 * window by D shifts client coordinates by -D, so the next cursor-pos
 * callback reports delta = realMovement - D: a fake camera turn. The mixin
 * subtracts the window displacement from MouseHandler's stored origin
 * before the delta is computed. Displacement is tracked from the exact
 * moves requested here (XMoveWindow is applied synchronously by X11 /
 * XWayland: verified instant on Cutefish), so there are ZERO X roundtrips
 * in the mouse path; a cheap glfwGetWindowPos resync every 2s catches any
 * external/unexpected move. Earlier builds measured glfwGetWindowPos per
 * mouse event (XTranslateCoordinates roundtrip, 500+/s) which stalled the
 * render thread and dropped FPS to single digits.
 *
 * Raw mode: with GLFW_RAW_MOUSE_MOTION on, deltas come from XI2 raw device
 * events. On XWayland GLFW's every-poll cursor-recenter warps leak into
 * that raw stream as huge fake deltas and spin the camera, so during this
 * event raw input is forced OFF (option saved, set false, mouse regrabbed)
 * and restored afterwards. The non-raw MotionNotify path then cancels
 * window moves cleanly.
 */
public final class WindowShrinkEvent {
    private static final long DURATION_MS = 60_000L;
    private static final long SETTLE_MS = 150L;
    private static final int TARGET_W = 854;
    private static final int TARGET_H = 480;
    private static final long ENFORCE_MS = 250L;
    private static final long MOVE_MS = 16L;
    private static final long RESYNC_MS = 2_000L;

    private static final int[] POS = new int[2];
    private static final int[] DIM = new int[2];

    private static boolean pending = false;
    private static boolean active = false;
    private static boolean sizeAdopted = false;
    private static long pendingUntilMs = 0L;
    private static long startMs = 0L;
    private static long lastEnforceMs = 0L;
    private static long lastMoveMs = 0L;
    private static long lastResyncMs = 0L;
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
    private static boolean changedRawOption = false;
    private static boolean prevRawOption = true;
    private static int pendingShiftX = 0;
    private static int pendingShiftY = 0;
    private static final int[] ZERO_SHIFT = new int[]{0, 0};
    private static double diagObsX = 0.0;
    private static double diagObsY = 0.0;
    private static int diagEvents = 0;
    private static int diagDispX = 0;
    private static int diagDispY = 0;
    private static int diagLastX = Integer.MIN_VALUE;
    private static int diagLastY = Integer.MIN_VALUE;
    private static long lastDiagMs = 0L;

    private WindowShrinkEvent() {
    }

    public static void stop() {
        pending = false;
        active = false;
        pendingShiftX = 0;
        pendingShiftY = 0;
        restoreRawOption();
    }

    private static void applyNonRawForEvent(Minecraft mc) {
        if (mc == null || mc.options == null || mc.options.rawMouseInput() == null) {
            return;
        }
        prevRawOption = mc.options.rawMouseInput().get();
        if (!prevRawOption) {
            return;
        }
        mc.options.rawMouseInput().set(false);
        changedRawOption = true;
        regrab(mc);
        // Direct GLFW off: do not trust option-callback timing.
        GLFW.glfwSetInputMode(mc.getWindow().getWindow(), GLFW.GLFW_RAW_MOUSE_MOTION, GLFW.GLFW_FALSE);
    }

    private static void restoreRawOption() {
        if (!changedRawOption) {
            return;
        }
        changedRawOption = false;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.options == null || mc.options.rawMouseInput() == null) {
            return;
        }
        mc.options.rawMouseInput().set(prevRawOption);
        regrab(mc);
        if (mc.getWindow() != null) {
            GLFW.glfwSetInputMode(mc.getWindow().getWindow(), GLFW.GLFW_RAW_MOUSE_MOTION,
                    prevRawOption ? GLFW.GLFW_TRUE : GLFW.GLFW_FALSE);
        }
    }

    private static void regrab(Minecraft mc) {
        if (mc.player == null || mc.screen != null || mc.mouseHandler == null) {
            return;
        }
        mc.mouseHandler.releaseMouse();
        mc.mouseHandler.grabMouse();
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
            pendingShiftX = 0;
            pendingShiftY = 0;
            restoreRawOption();
            return;
        }
        // While a menu/chat is open the cursor is absolute; drop any queued
        // correction so it cannot leak into gameplay after grabMouse().
        if (mc.mouseHandler != null && !mc.mouseHandler.isMouseGrabbed()) {
            pendingShiftX = 0;
            pendingShiftY = 0;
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
            double a = Math.min(1.0, dt * 0.02);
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
        targetX = 0.0;
        targetY = 0.0; // static window: zero displacement => zero fake delta, camera cannot lock
        double k = 1.0 - Math.exp(-dt / 140.0);
        curX += (targetX - curX) * k;
        curY += (targetY - curY) * k;

        if (now - lastDiagMs >= 2000L) {
            lastDiagMs = now;
            GLFW.glfwGetWindowPos(handle, POS, DIM);
            float dyawD = mc.player != null ? mc.player.getYRot() : 0.0f;
            float dpitchD = mc.player != null ? mc.player.getXRot() : 0.0f;
            Forgive.LOGGER.info("[SHRINKDBG] raw={} req=({},{}) act=({},{}) disp=({},{}) obs=({},{}) ev={} yaw={} pitch={}",
                    GLFW.glfwGetInputMode(handle, GLFW.GLFW_RAW_MOUSE_MOTION),
                    lastSetX, lastSetY, POS[0], DIM[0],
                    diagDispX, diagDispY, (int) diagObsX, (int) diagObsY, diagEvents,
                    dyawD, dpitchD);
            diagObsX = 0.0; diagObsY = 0.0; diagEvents = 0; diagDispX = 0; diagDispY = 0;
        }
        if (now - lastMoveMs < MOVE_MS) {
            return;
        }
        int x = clamp(baseX + (int) Math.round(curX), 0, Math.max(0, screenW - winW));
        int y = clamp(baseY + (int) Math.round(curY), 0, Math.max(0, screenH - winH));
        if (Math.abs(x - lastSetX) + Math.abs(y - lastSetY) >= 2) {
            moveWindowCompensated(handle, x, y);
            pendingShiftX += x - lastSetX;
            pendingShiftY += y - lastSetY;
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
        GLFW.glfwGetWindowSize(handle, DIM, POS);
        int w = DIM[0];
        int h = POS[0];
        if (!sizeAdopted) {
            if (w >= 16 && h >= 16) {
                winW = w;
                winH = h;
                baseX = clamp(baseX, 0, Math.max(0, screenW - winW));
                baseY = clamp(baseY, 0, Math.max(0, screenH - winH));
                sizeAdopted = true;
            }
            return;
        }
        if (Math.abs(w - winW) > 8 || Math.abs(h - winH) > 8) {
            GLFW.glfwSetWindowSize(handle, winW, winH);
        }
    }

    private static void activate() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return;
        }
        applyNonRawForEvent(mc);
        GLFWVidMode mode = GLFW.glfwGetVideoMode(GLFW.glfwGetPrimaryMonitor());
        if (mode == null) {
            return;
        }
        screenW = mode.width();
        screenH = mode.height();
        long handle = mc.getWindow().getWindow();
        winW = Math.min(TARGET_W, screenW);
        winH = Math.min(TARGET_H, screenH);
        GLFW.glfwSetWindowSize(handle, winW, winH);
        baseX = Math.max(0, (screenW - winW) / 2);
        baseY = Math.max(0, (screenH - winH) / 2);
        GLFW.glfwGetWindowPos(handle, POS, DIM);
        pendingShiftX = baseX - POS[0];
        pendingShiftY = baseY - DIM[0];
        moveWindowCompensated(handle, baseX, baseY);
        lastSetX = baseX;
        lastSetY = baseY;
        // No camera correction queued: grabbed cursor is recentered by GLFW
        // in client coords, so window moves produce no fake delta.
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
        lastResyncMs = startMs;
        lastDiagMs = startMs;
        diagObsX = 0.0; diagObsY = 0.0; diagEvents = 0; diagDispX = 0; diagDispY = 0;
        diagLastX = baseX; diagLastY = baseY;
        active = true;
    }

    /**
     * Called at the head of MouseHandler.onMove. Returns the accumulated OS
     * window displacement (requested moves since the last mouse event) that
     * the mixin subtracts from MouseHandler's stored origin so the computed
     * delta is pure real mouse movement. No X11 calls happen here.
     */
    public static int[] consumeWindowShift() {
        if (!active) {
            pendingShiftX = 0;
            pendingShiftY = 0;
            return ZERO_SHIFT;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getWindow() == null || mc.mouseHandler == null
                || !mc.mouseHandler.isMouseGrabbed()) {
            pendingShiftX = 0;
            pendingShiftY = 0;
            return ZERO_SHIFT;
        }
        if (GLFW.glfwGetInputMode(mc.getWindow().getWindow(), GLFW.GLFW_RAW_MOUSE_MOTION) == GLFW.GLFW_TRUE) {
            pendingShiftX = 0;
            pendingShiftY = 0;
            return ZERO_SHIFT;
        }
        if (pendingShiftX == 0 && pendingShiftY == 0) {
            return ZERO_SHIFT;
        }
        int[] out = new int[]{pendingShiftX, pendingShiftY};
        pendingShiftX = 0;
        pendingShiftY = 0;
        return out;
    }

    /**
     * Move the OS window without injecting a fake mouse delta. GLFW 3.3.1
     * X11 disabled-cursor mode never recenters per motion: the physical
     * cursor keeps its root position when the window moves, so the next
     * MotionNotify reports client delta = realMovement - windowDelta, and
     * the camera gets pushed back toward the follow anchor (pitch locks
     * level). Warping the cursor by the same client offset right after the
     * move cancels that: GLFW tags its own warp (warpCursorPos) and
     * reports no motion for it, and the following real motion is measured
     * from the restored client position. Target clamped inside the window
     * so XWayland never clamps the warp into a mismatched event.
     */
    public static void moveWindowCompensated(long handle, int x, int y) {
        if (diagLastX != Integer.MIN_VALUE) {
            diagDispX += x - diagLastX;
            diagDispY += y - diagLastY;
        }
        diagLastX = x;
        diagLastY = y;
        GLFW.glfwSetWindowPos(handle, x, y);
    }

    public static void diagOnMove(double obsDx, double obsDy) {
        diagObsX += obsDx;
        diagObsY += obsDy;
        diagEvents++;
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
