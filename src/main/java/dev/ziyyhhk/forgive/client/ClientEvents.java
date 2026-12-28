package dev.ziyyhhk.forgive.client;

import dev.ziyyhhk.forgive.Forgive;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.MusicManager;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterShadersEvent;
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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Client-side behaviour:
 * <ul>
 *   <li>F3 (debug screen, incl. F3+B hitboxes) refuses to open — a fake
 *       OpenGL error appears in chat instead.</li>
 *   <li>F5 (third-person camera) refuses — camera is forced back to
 *       first person and the same fake error appears.</li>
 *   <li>Fog in the Overworld is lighter and ends at 64.</li>
 *   <li>Lightning is hidden and replaced by Beta 1.7.3-style repeated
 *       sky flashes: 2-4 flashes of 2 ticks, with gaps of up to 9 ticks
 *       (see OldLightningFlash). Smooth Lighting is forced off.</li>
 *   <li>Smooth Lighting is forced off at HIGHEST priority, and master/music
 *       volume can never be muted.</li>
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
    private static final OldLightningFlash FLASH_SEQUENCE = new OldLightningFlash(new Random());
    private static final Map<UUID, Long> SEEN_BOLTS = new HashMap<>();
    private static UUID activeBolt;
    private static boolean aoWasEnabled = false;
    private static long lastMusicCheckMs = 0L;
    private static boolean musicHookDisabled = false;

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
            suppressDebug(mc);
            fakeError(mc, DEBUG_ERRORS);
        } else if (event.getKey() == GLFW.GLFW_KEY_F5) {
            suppressDebug(mc);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            fakeError(mc, CAMERA_ERRORS);
        }
    }

    @SubscribeEvent
    public static void hideDebugOverlay(RenderGuiOverlayEvent.Pre event) {
        // VanillaGuiOverlay debug constant name differs across versions
        // (DEBUG / DEBUG_TEXT); match by name instead of guessing the field.
        if (event.getOverlay().toString().toLowerCase().contains("debug")) {
            event.setCanceled(true);
            return;
        }
        // While F3 is held the crosshair overlay must not draw (it would
        // otherwise flash for a tick or two before the debug screen hides it).
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.options.renderDebug
                && event.getOverlay().id().toString().equals("minecraft:crosshair")) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return;
        }
        if (event.phase == TickEvent.Phase.START) {
            suppressDebug(mc);
            return;
        }
        if (event.phase != TickEvent.Phase.END) {
            return;
        }

        // These apply in-game and in menus: the options themselves are
        // locked, not just during gameplay. onClientTickLocks at HIGHEST
        // priority re-asserts them after every other mod's tick handler.
        slowMusic(mc);
        WindowShakeEvent.update();
        WindowShrinkEvent.update();

        suppressDebug(mc);

        // F5 must never stick: force first person if anything changed it.
        if (mc.options.getCameraType() != CameraType.FIRST_PERSON) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            fakeError(mc, CAMERA_ERRORS);
        }

        if (mc.player == null || mc.level == null) {
            activeBolt = null;
            FLASH_SEQUENCE.reset();
            lightningFlash = 0.0f;
            return;
        }

        updateOldLightning(mc);
    }

    /**
     * Re-assert the locked options after every other mod's tick handler so
     * a setting cannot be flipped back on for even one tick. Also runs in
     * menus, where the normal gameplay tick may not do the work.
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onClientTickLocks(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return;
        }
        lockSmoothLighting(mc);
        lockVolumes(mc);
    }

    /**
     * Beta 1.7.3 lightning: when a bolt entity appears near the player,
     * play its 2-4 flashes of 2 ticks. The bolt model itself is hidden by
     * InvisibleLightningRenderer; only the sky/screen flash remains.
     */
    private static void updateOldLightning(Minecraft mc) {
        long now = System.currentTimeMillis();
        if (SEEN_BOLTS.size() > 64) {
            SEEN_BOLTS.entrySet().removeIf(entry -> now - entry.getValue() > 200_000L);
        }

        if (activeBolt != null && !FLASH_SEQUENCE.isActive()) {
            activeBolt = null;
            FLASH_SEQUENCE.reset();
        }

        List<LightningBolt> bolts = mc.level.getEntitiesOfClass(LightningBolt.class,
                mc.player.getBoundingBox().inflate(128.0D));
        for (LightningBolt bolt : bolts) {
                UUID id = bolt.getUUID();
                if (!SEEN_BOLTS.containsKey(id)) {
                    SEEN_BOLTS.put(id, now);
                    if (activeBolt == null) {
                        activeBolt = id;
                        FLASH_SEQUENCE.start();
                    }
                }
        }

        if (activeBolt == null) {
            lightningFlash = 0.0f;
            return;
        }

        boolean present = false;
        for (LightningBolt bolt : bolts) {
            if (bolt.getUUID().equals(activeBolt)) {
                present = true;
                break;
            }
        }
        if (!present) {
            activeBolt = null;
            FLASH_SEQUENCE.reset();
            lightningFlash = 0.0f;
            return;
        }

        lightningFlash = FLASH_SEQUENCE.tick(true) ? 0.8f : lightningFlash * 0.5f;
        if (lightningFlash < 0.02f) {
            lightningFlash = 0.0f;
        }
    }

    /**
     * Smooth Lighting is forced off: old chunks were flat-shaded. Sodium /
     * Embeddium's toggle reads the vanilla option live, so this also flips
     * their settings UI back to OFF.
     */
    private static void lockSmoothLighting(Minecraft mc) {
        boolean ambientOcclusion = mc.options.ambientOcclusion().get();
        if (!ambientOcclusion) {
            aoWasEnabled = false;
            return;
        }
        mc.options.ambientOcclusion().set(false);
        if (!aoWasEnabled) {
            // Save once when we have to override the player, not every tick.
            mc.options.save();
            aoWasEnabled = true;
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

        // Polling MusicManager every tick is unnecessary. Once per second is
        // plenty to notice a song ending and apply the next delay.
        long now = Util.getMillis();
        if (now - lastMusicCheckMs < 1_000L) {
            return;
        }
        lastMusicCheckMs = now;

        try {
            if (!musicReflectionResolved && !musicHookDisabled) {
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
                if (musicDelayField == null || musicInstanceField == null) {
                    musicHookDisabled = true;
                    Forgive.LOGGER.warn("[Forgive] music delay hook unavailable; using vanilla timing");
                    return;
                }
                Forgive.LOGGER.info("[Forgive] music delay hook ready (rarer songs)");
            }
            if (musicHookDisabled) {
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
        } catch (Exception e) {
            // Do not retry broken reflection every tick/second.
            musicHookDisabled = true;
            Forgive.LOGGER.warn("[Forgive] music delay hook failed; disabling", e);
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
        WindowShrinkEvent.update();
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null || mc.player == null) {
            return;
        }
        if (mc.level.dimension() != Level.OVERWORLD) {
            return;
        }
        // A screen-space veil would also dim torch-lit caves/interiors,
        // where the old sky-darkness lightmap never applied. Sky only.
        if (!mc.level.canSeeSky(mc.player.blockPosition())) {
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
        int alpha = (int) (night * 0.40f * 255.0f);
        var gui = event.getGuiGraphics();
        gui.fill(0, 0, gui.guiWidth(), gui.guiHeight(), (alpha << 24) | 0x01020A);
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
     * Hides the debug screen and entity hitboxes without reflection. The
     * public vanilla flags/dispatcher are enough: F3 toggles renderDebug,
     * and F3+B toggles the entity render dispatcher's hitboxes.
     */
    private static void suppressDebug(Minecraft mc) {
        if (mc.options.renderDebug) {
            mc.options.renderDebug = false;
        }
        if (mc.getEntityRenderDispatcher().shouldRenderHitBoxes()) {
            mc.getEntityRenderDispatcher().setRenderHitBoxes(false);
        }
    }

    // Old Minecraft (Beta/1.7.x) air fog: linear, starting at 75% of the
    // render distance and fully opaque at the render distance (old
    // EntityRenderer: setFogStart(far * 0.75F); setFogEnd(far); where
    // far = renderDistanceChunks * 16). Fog COLOR is left to vanilla
    // FogRenderer, which already uses the old formula: biome fog colour
    // (#c0d8ff), day/night darkening, sunrise/sunset orange toward the
    // sun, rain, and blending toward sky colour by render distance. The
    // old constant gray override + fixed 8-64 wall killed all of that.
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
        if (event.getType() != FogType.NONE) {
            return; // keep vanilla water / lava / powder snow fog
        }
        if (mc.player.hasEffect(MobEffects.BLINDNESS) || mc.player.hasEffect(MobEffects.DARKNESS)) {
            return; // keep effect fog intact
        }
        float far = mc.options.getEffectiveRenderDistance() * 16.0f;
        event.setNearPlaneDistance(far * 0.75f);
        event.setFarPlaneDistance(far);
        event.setCanceled(true);
        if (!fogLogged) {
            fogLogged = true;
            Forgive.LOGGER.info("[Forgive] old air fog applied ({}..{} blocks)", far * 0.75f, far);
        }
    }

    /**
     * Beta 1.7.3 lightning was a sky flash, not a rendered bolt model. Hide
     * the vanilla bolt so only the OldLightningFlash sequence is visible.
     */
    @Mod.EventBusSubscriber(modid = Forgive.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static class ClientModEvents {
        @SubscribeEvent
        public static void registerShaders(RegisterShadersEvent event) {
            try {
                event.registerShader(new ShaderInstance(event.getResourceProvider(),
                        new ResourceLocation(Forgive.MODID, "flat_item"),
                        DefaultVertexFormat.POSITION_COLOR_TEX),
                        shader -> FlatItemEntityRenderer.SHADER = shader);
            } catch (Exception e) {
                // Never crash on a bad shader: SHADER stays null and flat
                // items fall back to the vanilla 3D renderer.
                Forgive.LOGGER.warn("[Forgive] flat_item shader unavailable, flat items fall back to 3D", e);
            }
        }

        @SubscribeEvent
        public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(EntityType.ITEM, FlatItemEntityRenderer::new);
            event.registerEntityRenderer(EntityType.LIGHTNING_BOLT, InvisibleLightningRenderer::new);
        }
    }

    public static class InvisibleLightningRenderer extends EntityRenderer<LightningBolt> {
        public InvisibleLightningRenderer(EntityRendererProvider.Context context) {
            super(context);
        }

        @Override
        public void render(LightningBolt entity, float yaw, float partialTick,
                           PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
            // Intentionally invisible: the old effect was the flash itself.
        }

        @Override
        public ResourceLocation getTextureLocation(LightningBolt entity) {
            return TextureAtlas.LOCATION_BLOCKS;
        }
    }
}
