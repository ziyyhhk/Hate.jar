package dev.ziyyhhk.forgive.common;

import com.mojang.serialization.Codec;
import dev.ziyyhhk.forgive.Forgive;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraftforge.common.world.BiomeModifier;
import net.minecraftforge.common.world.ModifiableBiomeInfo;

/**
 * Removes copper ore, flower and grass patch features from every biome.
 *
 * <p>This is a <b>code</b> biome modifier (serializer registered in
 * {@link Forgive}), applied via a one-line datapack JSON that contains no
 * feature IDs at all. It pattern-matches the <i>actual bound</i> placed
 * feature holders of each biome at datapack load time.</p>
 *
 * <p>This replaces the v0.2.0 datapack {@code forge:remove_features} JSONs,
 * which listed guessed feature IDs (e.g. {@code ore_copper_small},
 * {@code patch_flower_*}) that do not exist in 1.20.1. Referencing
 * nonexistent placed-feature keys made the dynamic registry loader throw
 * {@code IllegalStateException: Unbound values in registry ... placed_feature}
 * when opening the Create World screen. Never reference feature keys you
 * have not verified against a real 1.20.1 jar/data dump.</p>
 */
public class RemoveBadFeaturesModifier implements BiomeModifier {

    public static final Codec<RemoveBadFeaturesModifier> CODEC =
            Codec.unit(RemoveBadFeaturesModifier::new);

    @Override
    public void modify(Holder<Biome> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        var generation = builder.getGenerationSettings();
        String biomePath = biome.unwrapKey().map(key -> key.location().getPath()).orElse("");
        int removed = 0;
        for (GenerationStep.Decoration step : GenerationStep.Decoration.values()) {
            var features = generation.getFeatures(step);
            int before = features.size();
            if (biomePath.equals("cherry_grove")
                    && step == GenerationStep.Decoration.VEGETAL_DECORATION) {
                // Cherry grove is gone: no cherry trees, no flowers, no grass,
                // no pink petals (the biome name still exists in /locate, but
                // functionally it is an empty hills biome).
                features.clear();
                // Also kill the pink grass/foliage overrides (vanilla cherry
                // grove forces 0xB6DB61) so even player-planted cherry
                // saplings there grow in plains colours.
                builder.getSpecialEffects()
                        .grassColorOverride(0x91BD59)
                        .foliageColorOverride(0x77AB2F);
            } else {
                features.removeIf(holder -> isBad(holder.unwrapKey()
                        .map(key -> key.location().getPath()).orElse("")));
            }
            removed += before - features.size();
        }
        if (removed > 0) {
            Forgive.LOGGER.debug("[Forgive] biome {}: removed {} copper/flower/grass features",
                    biome.unwrapKey().map(k -> k.location().toString()).orElse("?"), removed);
        }
    }

    @Override
    public Codec<? extends BiomeModifier> codec() {
        return CODEC;
    }

    private static boolean isBad(String path) {
        if (path.startsWith("ore_copper")) {
            return true;
        }
        if (path.startsWith("flower_") || path.startsWith("patch_flower") || path.equals("wildflowers")) {
            return true;
        }
        // short grass patches, tall grass, fern patches (patch_tall_grass, patch_large_fern is kept out)
        return path.startsWith("patch_") && path.contains("grass");
    }
}
