package dev.ziyyhhk.forgive.common;

import dev.ziyyhhk.forgive.Forgive;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraftforge.event.world.BiomeLoadingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Phase 1 world generation changes (applied to NEW chunks/worlds):
 * <ul>
 *   <li>Copper ore never generates (the stone stays stone).</li>
 *   <li>Flowers never generate.</li>
 *   <li>Tall grass never generates; short-grass patches are removed everywhere
 *       except plains, where the vanilla patches remain. Phase 2 replaces this
 *       with sparse custom patches.</li>
 * </ul>
 * BiomeLoadingEvent lists mutable {@code List<ResourceKey<ConfiguredFeature<?>>>}
 * per decoration step in 1.20.1, so we match on the feature path prefix.
 */
@Mod.EventBusSubscriber(modid = Forgive.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public class WorldGenTweaks {

    @SubscribeEvent
    public static void onBiomeLoading(BiomeLoadingEvent event) {
        var generation = event.getGeneration();
        String biomePath = event.getName().getPath();

        int beforeOres = generation.getFeatures(GenerationStep.Decoration.UNDERGROUND_ORES).size();
        generation.getFeatures(GenerationStep.Decoration.UNDERGROUND_ORES).removeIf(key -> {
            String path = key.location().getPath();
            return path.equals("ore_copper") || path.startsWith("ore_copper_");
        });
        int removedOres = beforeOres - generation.getFeatures(GenerationStep.Decoration.UNDERGROUND_ORES).size();

        int beforeVeg = generation.getFeatures(GenerationStep.Decoration.VEGETAL_DECORATION).size();
        generation.getFeatures(GenerationStep.Decoration.VEGETAL_DECORATION).removeIf(key -> {
            String path = key.location().getPath();
            if (path.startsWith("flower_") || path.startsWith("patch_flower") || path.equals("wildflowers")) {
                return true;
            }
            if (path.startsWith("patch_") && path.contains("grass")) {
                // Keep short grass in plains only; everything else (incl. tall grass) goes.
                return !(biomePath.contains("plains") && path.equals("patch_grass_plains"));
            }
            return false;
        });
        int removedVeg = beforeVeg - generation.getFeatures(GenerationStep.Decoration.VEGETAL_DECORATION).size();

        if (removedOres > 0 || removedVeg > 0) {
            Forgive.LOGGER.debug("[Forgive] biome {}: removed {} ore + {} vegetation features",
                    biomePath, removedOres, removedVeg);
        }
    }
}
