package dev.ziyyhhk.forgive.client;

import dev.ziyyhhk.forgive.Forgive;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.MusicManager;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.Level;
import org.joml.Matrix4f;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

/**
 * Client-side behaviour:
 * <ul>
 *   <li>F3 (debug screen, incl. F3+B hitboxes) refuses to open — a fake
 *       OpenGL error appears in chat instead.</li>
 *   <li>F5 (third-person camera) refuses — camera is forced back to
 *       first person and the same fake error appears.</li>
 *   <li>Fog in the Overworld is much thicker (terrain ends at 35).</li>
 *   <li>Lightning is old-style: a blocky white bolt plus a brief screen
 *       flash (see ClientModEvents + lightningFlash below).</li>
 *   <li>Smooth Lighting is forced off, and master/music volume can never
 *       be muted.</li>
 *   <li>Phase 2 events are triggered with /hate events &lt;name&gt;.</li>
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
    private static float lightningFlash = 0.0f;
    private static int clientTickCount = 0;
    // Cached reflection resolve for the debug overlay (see resetDebugFlags).
    // Resolving getDeclaredFields() scans on Minecraft/Gui every tick was
    // pointless churn; we resolve once and then only touch a few booleans.
    private static Object cachedOverlay = null;
    private static Field[] cachedOverlayFlags = null;
    private static boolean overlayResolved = false;
    private static long lastOverlayResolveMs = 0L;

    private static void fakeError(Minecraft mc, String[] pool) {
        long now = Util.getMillis();
        if (now - lastErrorMs < 3_500L) {
            return;
        }
        lastErrorMs = now;
        String message = pool[errorIndex++ % pool.length];
        if (mc.player != null) {
            mc.player.displayClientMessage(
                    Component.literal(message).withStyle(ChatFormatting.GRAY), false);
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
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return;
        }
        if (event.phase == TickEvent.Phase.END) {
            // These apply in-game and in menus: the options themselves are
            // locked, not just during gameplay.
            lockSmoothLighting(mc);
            lockVolumes(mc);
            slowMusic(mc);
            WindowShakeEvent.update();
        }
        if (mc.player == null || mc.level == null) {
            return;
        }
        if (event.phase == TickEvent.Phase.START) {
            // Clear debug toggles before the tick/renderer can act on an
            // F3 or F3+B press that landed this frame.
            resetDebugFlags(mc);
            return;
        }
        if (event.phase != TickEvent.Phase.END) {
            return;
        }

        // F5 must never stick: force first person if anything changed it.
        if (mc.options.getCameraType() != CameraType.FIRST_PERSON) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            fakeError(mc, CAMERA_ERRORS);
        }

        resetDebugFlags(mc);

        // Old lightning: watch for bolt entities nearby (cheap: every
        // 5th tick, rendered entities only) and flash the screen.
        clientTickCount++;
        if (clientTickCount % 5 == 0) {
            for (Entity entity : mc.level.entitiesForRendering()) {
                if (entity instanceof LightningBolt
                        && entity.distanceToSqr(mc.player) < 1024.0 * 1024.0) {
                    lightningFlash = 0.55f;
                    break;
                }
            }
        }
        if (lightningFlash > 0.01f) {
            lightningFlash *= 0.55f;
        }
    }

    /**
     * Smooth Lighting is forced off: old chunks were flat-shaded. Sodium /
     * Embeddium's toggle reads the vanilla option live, so this also flips
     * their settings UI back to OFF.
     */
    private static void lockSmoothLighting(Minecraft mc) {
        if (mc.options.ambientOcclusion().get()) {
            mc.options.ambientOcclusion().set(false);
            mc.options.save();
        }
    }

    private static double lastMasterVolume = -1.0;
    private static double lastMusicVolume = -1.0;

    /**
     * Master and music volume can be lowered but never muted. If a slider
     * lands on 0, restore the last audible value (or 1.0 if the game was
     * started muted).
     */
    private static void lockVolumes(Minecraft mc) {
        lastMasterVolume = lockVolume(mc, SoundSource.MASTER, lastMasterVolume);
        lastMusicVolume = lockVolume(mc, SoundSource.MUSIC, lastMusicVolume);
    }

    private static double lockVolume(Minecraft mc, SoundSource source, double last) {
        double current = mc.options.getSoundSourceVolume(source);
        if (current > 0.001) {
            return current;
        }
        double restore = last > 0.001 ? last : 1.0;
        mc.options.getSoundSourceOptionInstance(source).set(restore);
        mc.options.save();
        return restore;
    }

    private static Field musicDelayField = null;
    private static Field musicInstanceField = null;
    private static boolean musicReflectionResolved = false;
    private static boolean lastMusicPlaying = false;

    /**
     * The classic catalog is already occasional, but vanilla still restarts
     * menu music every few seconds and game music every 10-20 minutes.
     * Triple the gap after each song (minimum 5 minutes, maximum 1 hour) so
     * music never feels like a constant soundtrack.
     */
    private static void slowMusic(Minecraft mc) {
        MusicManager manager = mc.getMusicManager();
        if (manager == null) {
            return;
        }
        try {
            if (!musicReflectionResolved) {
                musicReflectionResolved = true;
                for (Field field : MusicManager.class.getDeclaredFields()) {
                    if (Modifier.isStatic(field.getModifiers())) {
                        continue;
                    }
                    if (field.getType() == int.class) {
                        field.setAccessible(true);
                        musicDelayField = field;
                    } else if (SoundInstance.class.isAssignableFrom(field.getType())) {
                        field.setAccessible(true);
                        musicInstanceField = field;
                    }
                }
                if (musicDelayField != null && musicInstanceField != null) {
                    Forgive.LOGGER.info("[Forgive] music delay hook ready (rarer songs)");
                }
            }
            if (musicDelayField == null || musicInstanceField == null) {
                return;
            }
            boolean playing = musicInstanceField.get(manager) != null;
            if (lastMusicPlaying && !playing) {
                int delay = musicDelayField.getInt(manager);
                if (delay > 0 && delay < 1_000_000) {
                    int slower = Math.min(72_000, Math.max(6_000, delay * 3));
                    musicDelayField.setInt(manager, slower);
                }
            }
            lastMusicPlaying = playing;
        } catch (Exception ignored) {
            // Reflection is a bonus layer; vanilla music still works if the
            // field layout changes.
            musicReflectionResolved = false;
            musicDelayField = null;
            musicInstanceField = null;
        }
    }

    // Run before the screen builds its widgets, so a locked option opens
    // showing the locked value instead of flipping after the first tick.
    @SubscribeEvent
    public static void onScreenInitPre(ScreenEvent.Init.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null) {
            lockSmoothLighting(mc);
            lockVolumes(mc);
        }
    }

    /**
     * Old-style night: a dark blue veil drawn before the HUD, so the world
     * gets properly dark at night while the hotbar/chat stay readable.
     * Scaling the lightmap would need a mixin and fights Embeddium; this
     * works with every renderer.
     */
    @SubscribeEvent
    public static void onRenderGuiPre(RenderGuiEvent.Pre event) {
        // Per-frame update so the window motion is smooth; the client tick
        // also calls this as a fallback when the GUI is hidden.
        WindowShakeEvent.update();
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null || mc.player == null) {
            return;
        }
        if (mc.level.dimension() != Level.OVERWORLD) {
            return;
        }
        long time = Math.floorMod(mc.level.getDayTime(), 24000L);
        float night;
        if (time < 12000L) {
            night = 0.0f;
        } else if (time < 13000L) {
            night = (time - 12000L) / 1000.0f;
        } else if (time < 22000L) {
            night = 1.0f;
        } else if (time < 23000L) {
            night = 1.0f - (time - 22000L) / 1000.0f;
        } else {
            night = 0.0f;
        }
        if (night <= 0.01f) {
            return;
        }
        int alpha = (int) (night * 0.42f * 255.0f);
        var gui = event.getGuiGraphics();
        gui.fill(0, 0, gui.guiWidth(), gui.guiHeight(), (alpha << 24) | 0x02040A);
    }

    @SubscribeEvent
    public static void onRenderGuiPost(RenderGuiEvent.Post event) {
        if (lightningFlash < 0.02f) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null || mc.player == null) {
            return;
        }
        var gui = event.getGuiGraphics();
        int alpha = (int) (lightningFlash * 255.0f);
        gui.fill(0, 0, gui.guiWidth(), gui.guiHeight(), (alpha << 24) | 0xFFFFFF);
    }

    /**
     * F3+B toggles flags inside the vanilla DebugScreenOverlay object.
     * Cancelling the GUI overlay hides the text but not the world-space
     * hitboxes, so every tick we quietly clear every boolean flag on
     * that object (found by type name, so no field-name guessing).
     */
    private static void resetDebugFlags(Minecraft mc) {
        try {
            if (!overlayResolved) {
                long now = Util.getMillis();
                if (now - lastOverlayResolveMs < 5_000L) {
                    return;
                }
                lastOverlayResolveMs = now;
                Object[] holders = {mc, mc.gui};
                outer:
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
                            java.util.List<Field> flags = new java.util.ArrayList<>();
                            for (Class<?> oc = overlay.getClass(); oc != null && oc != Object.class; oc = oc.getSuperclass()) {
                                for (Field flag : oc.getDeclaredFields()) {
                                    if (flag.getType() == boolean.class) {
                                        flag.setAccessible(true);
                                        flags.add(flag);
                                    }
                                }
                            }
                            cachedOverlay = overlay;
                            cachedOverlayFlags = flags.toArray(new Field[0]);
                            overlayResolved = true;
                            Forgive.LOGGER.info("[Forgive] debug overlay located, caching {} boolean flags to reset",
                                    cachedOverlayFlags.length);
                            break outer;
                        }
                    }
                }
                if (!overlayResolved) {
                    return;
                }
            }
            if (cachedOverlay != null && cachedOverlayFlags != null) {
                for (Field flag : cachedOverlayFlags) {
                    flag.setBoolean(cachedOverlay, false);
                }
            }
        } catch (Exception ignored) {
            // Reflection is a bonus layer; overlay cancel above is the main one.
            overlayResolved = false;
            cachedOverlay = null;
            cachedOverlayFlags = null;
        }
    }

    // LOWEST so we run after other mods' fog handlers and win. receiveCanceled
    // keeps us alive if another mod cancelled the event first. The mode is
    // FogMode (FOG_SKY/FOG_TERRAIN); getType() is the camera submersion type
    // (NONE/WATER/LAVA), which is why the old string check never matched.
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onRenderFog(ViewportEvent.RenderFog event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null || mc.player == null) {
            return;
        }
        if (mc.level.dimension() != Level.OVERWORLD) {
            return;
        }
        if (event.getMode() != FogRenderer.FogMode.FOG_TERRAIN) {
            return;
        }
        event.setNearPlaneDistance(0.0f);
        event.setFarPlaneDistance(35.0f);
        event.setCanceled(true);
        if (!fogLogged) {
            fogLogged = true;
            Forgive.LOGGER.info("[Forgive] thick fog applied (terrain far plane = 35)");
        }
    }

    /**
     * Old lightning: a solid white, stepped zig-zag instead of the modern
     * thin translucent ribbon. Each segment is a pair of crossed quads
     * with whole-block offsets, so the bolt looks blocky from every angle.
     * The screen flash still comes from onRenderGuiPost.
     */
    @Mod.EventBusSubscriber(modid = Forgive.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static class ClientModEvents {
        @SubscribeEvent
        public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(EntityType.LIGHTNING_BOLT, context ->
                    new EntityRenderer<LightningBolt>(context) {
                        @Override
                        public void render(LightningBolt entity, float yaw, float partial,
                                           PoseStack stack, MultiBufferSource buffer, int light) {
                            RandomSource random = RandomSource.create(entity.seed);
                            float[] xs = new float[9];
                            float[] zs = new float[9];
                            float x = 0.0f;
                            float z = 0.0f;
                            for (int i = 0; i < 9; i++) {
                                xs[i] = x;
                                zs[i] = z;
                                // Whole-block steps: deliberately jagged, never smooth.
                                x += random.nextInt(11) - 5;
                                z += random.nextInt(11) - 5;
                            }

                            VertexConsumer vc = buffer.getBuffer(RenderType.lightning());
                            Matrix4f matrix = stack.last().pose();
                            float width = 1.0f;
                            for (int i = 0; i < 8; i++) {
                                float y0 = i * 16.0f;
                                float y1 = y0 + 16.0f;
                                float x0 = xs[i];
                                float z0 = zs[i];
                                float x1 = xs[i + 1];
                                float z1 = zs[i + 1];
                                // Two crossed ribbons, both windings, so the
                                // bolt stays visible from any camera angle.
                                quad(vc, matrix, x0 - width, y0, z0, x0 + width, y0, z0,
                                        x1 + width, y1, z1, x1 - width, y1, z1);
                                quad(vc, matrix, x0 + width, y0, z0, x0 - width, y0, z0,
                                        x1 - width, y1, z1, x1 + width, y1, z1);
                                quad(vc, matrix, x0, y0, z0 - width, x0, y0, z0 + width,
                                        x1, y1, z1 + width, x1, y1, z1 - width);
                                quad(vc, matrix, x0, y0, z0 + width, x0, y0, z0 - width,
                                        x1, y1, z1 - width, x1, y1, z1 + width);
                            }
                        }

                        private void quad(VertexConsumer vc, Matrix4f matrix,
                                          float ax, float ay, float az,
                                          float bx, float by, float bz,
                                          float cx, float cy, float cz,
                                          float dx, float dy, float dz) {
                            vc.vertex(matrix, ax, ay, az).color(1.0f, 1.0f, 1.0f, 0.9f).endVertex();
                            vc.vertex(matrix, bx, by, bz).color(1.0f, 1.0f, 1.0f, 0.9f).endVertex();
                            vc.vertex(matrix, cx, cy, cz).color(1.0f, 1.0f, 1.0f, 0.9f).endVertex();
                            vc.vertex(matrix, dx, dy, dz).color(1.0f, 1.0f, 1.0f, 0.9f).endVertex();
                        }

                        @Override
                        public net.minecraft.resources.ResourceLocation getTextureLocation(LightningBolt entity) {
                            return TextureAtlas.LOCATION_BLOCKS;
                        }
                    });
        }
    }
}
