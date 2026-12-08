# Hate.jar

An original Minecraft **1.20.1 Forge** ARG-horror mod. Built slowly, on purpose:
unease first, answers much later (if ever).

> Inspired by the pacing and atmosphere of modern slow-burn horror mods
> (*wonderland.jar*, *outln.frombelowland*, *untitled.log*) — all code, names
> and entities in this project are original. The old-style textures and
> sounds are the **Golden Days** pack by PoeticRainbow (old textures by
> Mojang), bundled with credit — see `golden-days-credits.txt`.

## Download (no local Gradle needed)

1. Open the **Actions** tab → latest successful **Build Hate.jar** run.
2. Download the **`Hate`** artifact → you get `Hate.jar`.
   (Or grab the ready-made jar from the Releases page.)
3. Drop it in your `mods/` folder (Forge 1.20.1, Java 17). Done.

Every push builds automatically on GitHub Actions. You never need `gradlew`
on your own PC.

## Phase 1 (this build) — "the world remembers being older"

- **Real old textures — everything.** The bundled **Golden Days** pack
  (by PoeticRainbow, pack_format 15 = 1.20.1) ships inside the mod:
  2,000+ block/item/gui/entity textures, models and blockstates, so the
  whole game (blocks, items, GUI, entity skins) looks old, not just terrain.
  Golden Days is designed to sit over Programmer Art; any texture it doesn't
  cover falls back to vanilla, and enabling the built-in Programmer Art pack
  fills those gaps with old-style art too (user packs override mod textures,
  so Programmer Art would win where both exist — still old either way).
  All bed textures are forced to the pack's **red** bed texture.
- **Thicker fog** in the Overworld (linear fog now ends at 20 blocks).
- **F3 refuses.** Pressing F3 (or F3+B) shows a fake OpenGL error in chat,
  plays a corrupted blip, and the debug overlay/hitboxes are forcibly cleared.
- **F5 refuses.** Third-person camera is forced back to first person with the
  same fake error.
- **Old sounds — everything.** Golden Days' old sound set ships too:
  its `sounds.json` remaps hundreds of events to alpha-era files
  (hurt → old `hit`, steps/digs per material, doors, chests, splashes…).
  Hate additionally remaps the events the pack left modern — explosions
  and generic explode → old `explode1-4`, arrow shoot → old `bow`,
  arrow hit/hit_ground → old `bowhit1-4`, TNT primed → old `ignite`,
  cow/skeleton/slime → their old mob sounds — and synthesizes the few
  files the pack references but doesn't ship (`random/pop`, `random/click`,
  `random/glass1-3`, thunder). Music falls back to the vanilla catalog
  (the classic C418 calm/menu tracks are the old songs), plus Hate's own
  synthesized ambience/music-box that drifts in occasionally
  (`tools/generate_sounds.py`).
- **World generation, quietly wrong:**
  - Copper ore never generates.
  - Iron, gold and copper ore drop the **ore block itself** (old-style), and
    smelting/blasting that block turns it into an ingot almost instantly
    (20 ticks / 10 ticks). Coal, redstone, lapis, diamond and emerald keep
    their vanilla drops so progression still works.
  - Flowers never generate.
  - Tall grass and short-grass patches never generate (bone meal still
    works; sparse custom patches are a Phase 2 datapack task).
    Implemented as a **code** Forge biome modifier
    (`RemoveBadFeaturesModifier`, datapack type
    `forgive:remove_bad_features`) that pattern-matches the actual placed
    feature holders of each biome at load time — it references no feature
    IDs in JSON. (v0.2.0 crashed the Create World screen with
    "Unbound values in registry … placed_feature" because its datapack
    biome modifiers listed guessed feature IDs that don't exist in
    1.20.1; fixed in v0.3.0. The mod contains no files under
    `data/minecraft/worldgen/` and no mixins.)
- **Every bed is a red bed.** Placed beds are recoloured red on the server
  (both halves), and all bed textures shipped in the jar are red, so even the
  crafting/inventory preview is red.

### Known Phase 1 limits

- Texture/model overrides rely on Forge mod-resource priority (above vanilla,
  below user packs). A built-in resource pack is the Phase 2 fallback if a
  loader/version misbehaves.
- Grass/flower changes apply to newly generated chunks; they are feature
  removals, not count reductions, until Phase 2.

## Roadmap (slow on purpose)

Research notes from the three reference wikis shaped this plan — slow-burn
"1 in X" randomness, day-gated escalation tiers, fake rendering errors,
dense fog, frozen staring animals, structures that shouldn't exist, and
old/alpha presentation.

- **Phase 2 — Atmosphere:** sparse grass/flower datapacks, fake chunk/texture
  errors, animals that freeze and stare, distant unseen mining sounds,
  music suppression.
- **Phase 3 — Phenomena:** per-world random "grace period" (days), harmless
  props (signs that lose words, a bell that isn't there in the morning),
  one-at-a-time events with cooldowns.
- **Phase 4 — It:** first original entity (watcher first, friendly never),
  confessional choices (apologize / accuse / stay silent) tracked per world.
- **Phase 5 — Elsewhere:** first dimension reachable only after Phase 4,
  multiple endings gated behind earlier choices.

## Building locally (optional — CI does this for you)

Requires JDK 17. `./gradlew build` → `build/libs/Hate-1.20.1-*.jar`.

Textures/sounds come from the bundled Golden Days pack (see
`golden-days-credits.txt` for its credits) — there is no texture generator.
`python tools/generate_sounds.py` (Python 3 + ffmpeg) only regenerates
Hate's own three custom sounds (ambience, music box, error blip).

## License

MIT. Not affiliated with Mojang, Microsoft, or any mod mentioned above.
