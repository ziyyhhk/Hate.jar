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
 * window by D shifts client coordinates by -D, so the next cursor-pos
 * callback reports delta = realMovement - D: a fake camera turn. Cancelling
 * the *requested* displacement (Fix18) fails when the WM applies moves
 * asynchronously/animated/rounded: the queue is consumed at the wrong time
 * and every mismatch lands as a camera kick. Exact fix: the mixin asks for
 * the *measured* window displacement since the previous mouse event
 * (glfwGetWindowPos diff) and subtracts it from MouseHandler's stored
 * origin before the delta is computed. WM animation, rounding and timing
 * all cancel out; the camera only ever sees real mouse movement.
 *
 * Raw-input exception (verified in GLFW 3.3 x11_window.c): with
 * GLFW_RAW_MOUSE_MOTION on, MotionNotify is suppressed and deltas come
 * from XI2 raw device events. On XWayland (Wayland sessions) GLFW's
 * every-poll cursor-recenter warps leak into that raw stream as huge
 * fake deltas (~window-centre offset, observed +885x+556 hands-off in
 * SHRINKDBG logs) and spin the camera. So during this event raw input is
 * forced OFF (option saved, set false, mouse regrabbed), restoring it
 * afterwards. The MotionNotify path suppresses GLFW's own warps
 * correctly, and the measured-displacement correction above cancels
 * window-move artifacts there. Non-raw delta handling is mode-exact:
 * correction applies only while the mouse is grabbed and raw is off.
 *
 * Wayland sessions (XDG_SESSION_TYPE=wayland / WAYLAND_DISPLAY set; game
 * runs via XWayland under the Cutefish compositor): the compositor owns
 * window placement and ignores XWayland client move requests - verified
 * frame-by-frame: window frame pixel-identical for 14s while sway
 * requested ±100px moves. The requests only churn pointer/configure
 * events (stutter, FPS loss, camera drift) with zero visual motion.
 * Wayland protocol has no client absolute positioning, so on Wayland
 * this event makes NO size/position calls: forced non-raw input (clean
 * camera) + fullscreen-undo only. Sway is impossible there by design.
 */
public final class WindowShrinkEvent {
    private static final long DURATION_MS = 60_000L;
    private static final long SETTLE_MS = 150L;
    private static final int TARGET_W = 854;
    private static final int TARGET_H = 480;
    private static final long ENFORCE_MS = 250L;
    private static final long MOVE_MS = 16L;
    private static final boolean WAYLAND_SESSION =
            "wayland".equalsIgnoreCase(System.getenv("XDG_SESSION_TYPE"))
                    || System.getenv("WAYLAND_DISPLAY") != null;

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
    private static boolean rawMotion = false;
    private static boolean changedRawOption = false;
    private static boolean prevRawOption = true;
    private static int pendingShiftX = 0;
    private static int pendingShiftY = 0;
    private static long lastMeasureMs = 0L;
    private static boolean needsSeed = true;
    private static int lastWinPosX = Integer.MIN_VALUE;
    private static int lastWinPosY = Integer.MIN_VALUE;
    private static final int[] ZERO_SHIFT = new int[]{0, 0};

    private WindowShrinkEvent() {
    }

    public static void stop() {
        pending = false;
        active = false;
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
            restoreRawOption();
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
            double maxStep = 700.0 * dt / 1000.0;
            curX += clampD(targetX - curX, -maxStep, maxStep);
            curY += clampD(targetY - curY, -maxStep, maxStep);
        }

        if (WAYLAND_SESSION) {
            return;
        }
        if (now - lastMoveMs < MOVE_MS) {
            return;
        }
        int x = clamp(baseX + (int) Math.round(curX), 0, Math.max(0, screenW - winW));
        int y = clamp(baseY + (int) Math.round(curY), 0, Math.max(0, screenH - winH));
        if (Math.abs(x - lastSetX) + Math.abs(y - lastSetY) >= 2) {
            int dx = x - lastSetX;
            int dy = y - lastSetY;
            GLFW.glfwSetWindowPos(handle, x, y);
            lastSetX = x;
            lastSetY = y;
            lastMoveMs = now;
        }
    }

    private static void enforce(Minecraft mc, long handle) {
        rawMotion = GLFW.glfwGetInputMode(handle, GLFW.GLFW_RAW_MOUSE_MOTION) == GLFW.GLFW_TRUE;
        if (GLFW.glfwGetWindowAttrib(handle, GLFW.GLFW_ICONIFIED) == GLFW.GLFW_TRUE) {
            GLFW.glfwRestoreWindow(handle);
            return;
        }
        if (mc.getWindow().isFullscreen()) {
            mc.getWindow().toggleFullScreen();
            if (!WAYLAND_SESSION) {
                GLFW.glfwSetWindowSize(handle, winW, winH);
            }
            return;
        }
        if (WAYLAND_SESSION) {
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
        applyNonRawForEvent(mc);
        GLFWVidMode mode = GLFW.glfwGetVideoMode(GLFW.glfwGetPrimaryMonitor());
        if (mode == null) {
            return;
        }
        screenW = mode.width();
        screenH = mode.height();
        long handle = mc.getWindow().getWindow();
        if (WAYLAND_SESSION) {
            GLFW.glfwGetWindowSize(handle, SIZE, POS2);
            winW = SIZE[0];
            winH = SIZE[1];
            baseX = 0;
            baseY = 0;
            lastSetX = 0;
            lastSetY = 0;
        } else {
            winW = Math.min(TARGET_W, screenW);
            winH = Math.min(TARGET_H, screenH);
            GLFW.glfwGetWindowPos(handle, POS2, SIZE);
            GLFW.glfwGetWindowSize(handle, SIZE, POS2);
            GLFW.glfwSetWindowSize(handle, winW, winH);
            baseX = Math.max(0, (screenW - winW) / 2);
            baseY = Math.max(0, (screenH - winH) / 2);
            GLFW.glfwSetWindowPos(handle, baseX, baseY);
            lastSetX = baseX;
            lastSetY = baseY;
        }
        GLFW.glfwGetWindowPos(handle, WINPOS, POS2);
        lastWinPosX = WINPOS[0];
        lastWinPosY = POS2[0];
        pendingShiftX = 0;
        pendingShiftY = 0;
        lastMeasureMs = Util.getMillis();
        needsSeed = false;
        rawMotion = GLFW.glfwGetInputMode(handle, GLFW.GLFW_RAW_MOUSE_MOTION) == GLFW.GLFW_TRUE;
        dev.ziyyhhk.forgive.Forgive.LOGGER.info("[SHRINKDBG] activate rawMotion={} winPos={}x{} size={}x{} sens={} grabbed={}",
                rawMotion, WINPOS[0], POS2[0], winW, winH,
                mc.options.sensitivity().get(),
                mc.mouseHandler != null && mc.mouseHandler.isMouseGrabbed());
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

    private static final int[] WINPOS = new int[2];

    /**
     * Called once per MouseHandler.onMove (mixin HEAD). Returns the actual
     * OS window displacement since the previous mouse event. The mixin
     * subtracts it from the stored cursor origin so the computed delta is
     * pure real mouse movement. Self-calibrating: immune to WM animation,
     * rounding, decoration offsets and callback timing.
     */
    public static int[] consumeMeasuredShift() {
        if (!active || rawMotion || WAYLAND_SESSION) {
            return ZERO_SHIFT;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getWindow() == null || mc.mouseHandler == null) {
            return ZERO_SHIFT;
        }
        if (!mc.mouseHandler.isMouseGrabbed()) {
            pendingShiftX = 0;
            pendingShiftY = 0;
            needsSeed = true;
            return ZERO_SHIFT;
        }
        long now = Util.getMillis();
        long handle = mc.getWindow().getWindow();
        if (needsSeed) {
            GLFW.glfwGetWindowPos(handle, WINPOS, POS2);
            lastWinPosX = WINPOS[0];
            lastWinPosY = POS2[0];
            lastMeasureMs = now;
            needsSeed = false;
            return ZERO_SHIFT;
        }
        // Throttle the X11/XWayland roundtrip: at most ~31 measures/sec.
        // Per-event queries (500+/s) stall the main thread and tank FPS.
        if (now - lastMeasureMs >= 32L) {
            GLFW.glfwGetWindowPos(handle, WINPOS, POS2);
            pendingShiftX += WINPOS[0] - lastWinPosX;
            pendingShiftY += POS2[0] - lastWinPosY;
            lastWinPosX = WINPOS[0];
            lastWinPosY = POS2[0];
            lastMeasureMs = now;
        }
        if (pendingShiftX == 0 && pendingShiftY == 0) {
            return ZERO_SHIFT;
        }
        int[] out = new int[]{pendingShiftX, pendingShiftY};
        pendingShiftX = 0;
        pendingShiftY = 0;
        return out;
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
