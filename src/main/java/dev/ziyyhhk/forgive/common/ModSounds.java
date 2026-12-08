package dev.ziyyhhk.forgive.common;

import dev.ziyyhhk.forgive.Forgive;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Original synthesized sounds (see tools/generate_sounds.py).
 * No Mojang / C418 audio is redistributed by this mod.
 */
public class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, Forgive.MODID);

    public static final RegistryObject<SoundEvent> OLD_AMBIENCE = SOUNDS.register("old_ambience",
            () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(Forgive.MODID, "old_ambience")));
    public static final RegistryObject<SoundEvent> OLD_MUSIC_BOX = SOUNDS.register("old_music_box",
            () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(Forgive.MODID, "old_music_box")));
    public static final RegistryObject<SoundEvent> ERROR_BLIP = SOUNDS.register("error_blip",
            () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(Forgive.MODID, "error_blip")));
}
