package dev.ziyyhhk.forgive.client;

import dev.ziyyhhk.forgive.Forgive;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.lang.reflect.Field;

/**
 * Client-side Phase 1 behaviour:
 * <ul>
 *   <li>F3 (debug screen, incl. F3+B hitboxes) refuses to open — a fake
 *       OpenGL error appears in chat instead.</li>
 *   <li>F5 (third-person camera) refuses — camera is forced back to
 *       first person and the same fake error appears.</li>
 *   <li>Fog in the Overworld is much thicker.</li>
 * </ul>
 * All sounds/music are the bundled Golden Days old sounds (see
 * assets/minecraft/sounds.json) — this mod synthesizes no audio.
 * Verified against Forge 1.20.1: InputEvent.Key is NOT cancelable there,
 * EntityViewRenderFogEvent does not exist yet (ViewportEvent.RenderFog is
 * the 1.20.1 class), and the debug overlay is a VanillaGuiOverlay.
 */
@Mod.EventBusSubscriber(modid = Forgive.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public class ClientEvents {

    // Deliberately look like real driver errors printed by the client
    // itself — no mod name in the prefix.
    private static final String[] DEBUG_ERRORS = {
            "[OpenGL] Error 1282: invalid operation",
            "GL_INVALID_OPERATION: debug overlay unavailable (0x0502)",
            "[OpenGL] ERROR 1286: render state cannot be queried right now",
            "OpenGL: failed to create debug context"
    };
    private static final String[] CAMERA_ERRORS = {
            "[OpenGL] Error 1282: invalid operation (camera)",
            "GL_INVALID_OPERATION: camera mode rejected (0x0502)",
            "[OpenGL] render queue desynchronised — camera reset"
    };

    private static int errorIndex = 0;
    private static long lastErrorMs = 0L;
    private static boolean fogLogged = false;

    private static void fakeError(Minecraft mc, String[] pool) {
        long now = Util.getMillis();
        if (now - lastErrorMs < 3_500L) {
            return;
        }
        lastErrorMs = now;
        String message = pool[errorIndex++ % pool.length];
        if (mc.player != null) {
            mc.player.displayClientMessage(
                    Component.literal(message).withStyle(ChatFormatting.DARK_RED), false);
        }
        Forgive.LOGGER.warn("[Forgive] refused a debug/camera key: {}", message);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onKey(InputEvent.Key event) {
        if (event.getAction() != GLFW.GLFW_PRESS) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) {
            return;
        }
        if (event.getKey() == GLFW.GLFW_KEY_F3) {
            fakeError(mc, DEBUG_ERRORS);
        } else if (event.getKey() == GLFW.GLFW_KEY_F5) {
            fakeError(mc, CAMERA_ERRORS);
        }
    }

    @SubscribeEvent
    public static void hideDebugOverlay(RenderGuiOverlayEvent.Pre event) {
        // VanillaGuiOverlay debug constant name differs across versions
        // (DEBUG / DEBUG_TEXT); match by name instead of guessing the field.
        if (event.getOverlay().toString().toLowerCase().contains("debug")) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.level == null) {
            return;
        }

        // F5 must never stick: force first person if anything changed it.
        if (mc.options.getCameraType() != CameraType.FIRST_PERSON) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            fakeError(mc, CAMERA_ERRORS);
        }

        resetDebugFlags(mc);
    }

    /**
     * F3+B toggles flags inside the vanilla DebugScreenOverlay object.
     * Cancelling the GUI overlay hides the text but not the world-space
     * hitboxes, so every tick we quietly clear every boolean flag on
     * that object (found by type name, so no field-name guessing).
     */
    private static void resetDebugFlags(Minecraft mc) {
        try {
            Object[] holders = {mc, mc.gui};
            for (Object holder : holders) {
                if (holder == null) {
                    continue;
                }
                for (Class<?> clazz = holder.getClass(); clazz != null && clazz != Object.class; clazz = clazz.getSuperclass()) {
                    for (Field field : clazz.getDeclaredFields()) {
                        if (!field.getType().getSimpleName().equals("DebugScreenOverlay")) {
                            continue;
                        }
                        field.setAccessible(true);
                        Object overlay = field.get(holder);
                        if (overlay == null) {
                            continue;
                        }
                        for (Class<?> oc = overlay.getClass(); oc != null && oc != Object.class; oc = oc.getSuperclass()) {
                            for (Field flag : oc.getDeclaredFields()) {
                                if (flag.getType() == boolean.class) {
                                    flag.setAccessible(true);
                                    flag.setBoolean(overlay, false);
                                }
                            }
                        }
                    }
                }
            }
        } catch (Exception ignored) {
            // Reflection is a bonus layer; overlay cancel above is the main one.
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRenderFog(ViewportEvent.RenderFog event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null || mc.player == null) {
            return;
        }
        if (mc.level.dimension() != Level.OVERWORLD) {
            return;
        }
        if (!event.getType().toString().toLowerCase().contains("terrain")) {
            return;
        }
        event.setNearPlaneDistance(0.0f);
        event.setFarPlaneDistance(20.0f);
        event.setCanceled(true);
        if (!fogLogged) {
            fogLogged = true;
            Forgive.LOGGER.info("[Forgive] thick fog applied (terrain far plane = 20). "
                    + "Note: Sodium/Oculus/Embeddium replace vanilla fog rendering and may ignore this event.");
        }
    }
}
