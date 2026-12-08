package dev.ziyyhhk.forgive;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import dev.ziyyhhk.forgive.common.ModSounds;
import dev.ziyyhhk.forgive.common.RemoveBadFeaturesModifier;
import net.minecraftforge.common.world.BiomeModifier;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.slf4j.Logger;

@Mod(Forgive.MODID)
public class Forgive {
    public static final String MODID = "forgive";
    public static final Logger LOGGER = LogUtils.getLogger();

    // Custom biome modifier serializer (see RemoveBadFeaturesModifier).
    // Registered as forgive:remove_bad_features, referenced by
    // data/forgive/forge/biome_modifier/remove_bad_features.json
    public static final DeferredRegister<Codec<? extends BiomeModifier>> BIOME_SERIALIZERS =
            DeferredRegister.create(ForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS, MODID);
    public static final RegistryObject<Codec<? extends BiomeModifier>> REMOVE_BAD_FEATURES =
            BIOME_SERIALIZERS.register("remove_bad_features", () -> RemoveBadFeaturesModifier.CODEC);

    public Forgive() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        ModSounds.SOUNDS.register(modBus);
        BIOME_SERIALIZERS.register(modBus);
        LOGGER.info("[Forgive] loaded. do not look directly at it.");
    }
}
