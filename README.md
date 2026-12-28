# Hate.jar()

An original Minecraft **1.20.1 Forge** ARG-horror mod. Built slowly, on purpose:
unease first, answers much later (if ever).

> Inspired by the pacing and atmosphere of modern slow-burn horror mods
> (*wonderland.jar*, *outln.frombelowland*, *untitled.log*) — all code, names
> and entities in this project are original. The old-style textures and
> sounds are the **Golden Days** pack by PoeticRainbow (old textures by
> Mojang), bundled with credit — see `golden-days-credits.txt`.

## Download (no local Gradle needed)

1. Open the **Actions** tab → latest successful **Build Hate-1.0.0+mc1.20.1-forge.jar** run.
2. Download the **`Hate`** artifact → you get `Hate-1.0.0+mc1.20.1-forge.jar`.
   (Or grab the ready-made jar from the Releases page.)
3. Drop it in your `mods/` folder (Forge 1.20.1, Java 17). Done.

Every push builds automatically on GitHub Actions. You never need `gradlew`
on your own PC.

## Phase 1 + first Phase 2 event (this build) — "the world remembers being older"

- **Real old textures — everything.** The bundled **Golden Days** pack
  (by PoeticRainbow, pack_format 15 = 1.20.1) ships inside the mod:
  2,000+ block/item/gui/entity textures, models and blockstates, so the
  whole game (blocks, items, GUI, entity skins) looks old, not just terrain.
  Golden Days is an overlay meant to sit over **Programmer Art**, so the
  real Programmer Art pack (Mojang's own 1.20.1 object
  `minecraft/resourcepacks/programmer_art.zip`, 952 files) is merged into
  the jar *under* Golden Days — that layering is what makes wood, grass,
  items and the inventory GUI actually look old instead of half-modern.
  (v0.2.0–0.3.0 shipped Golden Days alone, so anything it only tweaks
  fell through to modern vanilla textures.)
  All bed textures are forced to the pack's **red** bed texture.
- **Fog, 8–64 blocks, lighter gray-blue.** Overworld terrain fog is linear
  from 8 to 64 blocks and keeps a light gray-blue color (the
  `ComputeFogColor` override is restored). The handler tests
  `RenderFog.getMode()` (`FOG_TERRAIN`); v1.0.2 tested `getType()`, which
  is the camera submersion type (NONE/WATER/LAVA), so the event never
  matched and no fog was applied. Embeddium/Rubidium Extra read the same
  `RenderSystem` fog values that the event writes. (v1.0.1 widened this to
  16–96 with vanilla color; that build froze for some users, so v1.0.0-Fix4
  reverts to the working 8–64 range.)
- **F3 refuses.** Pressing F3 (or F3+B) shows a fake OpenGL error in chat
  (styled like a real driver error, no mod name) and the debug
  overlay/hitboxes are forcibly cleared.
- **F5 refuses.** Third-person camera is forced back to first person with the
  same fake error.
- **Settings stay old.** Smooth Lighting is forced off at HIGHEST priority
  every tick and before any settings screen opens, so Sodium/Embeddium's
  toggle cannot stay on. Master and Music volume can be lowered but never
  muted: if either slider reaches 0, the last audible value is restored.
- **Old lightning (Beta 1.7.3-style flash sequence, not grayscale).** The
  bolt model is hidden. A strike flashes 2-4 times, 2 ticks per flash, with
  gaps of up to 9 ticks (Beta 1.7.3 timing).
- **Phase 2 test event — `/hate events window_shake`.** A client-side command
  (works without cheats). If the game is fullscreen it drops to a window,
  then the OS window jerks around the screen for about 3 seconds and stops
  back at its original position. The game stays windowed afterwards.
- **Phase 2 test event — `/hate events window_shrink` (alias `minimize`).** Forces a small 854x480 windowed window for 60 seconds: fullscreen/maximise/resize attempts are immediately undone, and the window sways (eased, on-screen) toward wherever you look — left/right/up/down. After the minute the lock releases.

- **Old sounds — everything.** Golden Days' old sound set ships too:
  its `sounds.json` remaps hundreds of events to alpha-era files
  (hurt → old `hit`, steps/digs per material, doors, chests, splashes…).
  Hate additionally remaps the events the pack left modern — explosions
  and generic explode → old `explode1-4`, arrow shoot → old `bow`,
  arrow hit/hit_ground → old `bowhit1-4`, TNT primed → old `ignite`,
  cow/skeleton/slime → their old mob sounds. Door/trapdoor/fence-gate
  events are un-swapped (the pack listed both open+close sounds on every
  door event, so opening sometimes played the close sound — now `.open`
  plays only `door_open`, `.close` only `door_close`, for every variant).
  **Music is restricted to the classic catalog:** menu = `menu1–4` only,
  in-game = `calm1–3, hal1–4, piano1–3, nuance1–2` only (the pre-1.14
  C418 tracks) — no Pale Garden / 1.21+ tracks, no synthesized songs.
  `music.creative`/`music.nether` no longer pool in `music.game` (that
  caused old and new songs to overlap in rotation), and newer-version
  biome-music events are removed. Files the pack references
  but doesn't ship (`random/pop`, `random/click`, `random/glass1-3`)
  resolve to the real legacy files Mojang still ships in vanilla assets.
  The same restriction applies to every music event (creative, nether,
  end, underwater, dripstone caves, swamp, water), so no modern track
  can leak in through a biome/gamemode-specific music pool.
  **Songs are also much rarer:** after each track the normal gap is
  tripled, with a minimum of 5 minutes and a maximum of 1 hour, so the
  soundtrack never feels constant.
  This mod synthesizes no audio at all.
- **World generation, quietly wrong:**
  - Pillager outposts and woodland mansions never spawn: their structure
    sets (`minecraft:pillager_outposts` and `minecraft:woodland_mansions`)
    are emptied via data overrides (`"structures": []`), so no natural
    placements are made. Other structures (villages, etc.) are untouched.
  - Copper ore never generates.
  - Iron, gold and copper ore drop the **ore block itself** (old-style), and
    smelting/blasting that block turns it into an ingot almost instantly
    (20 ticks / 10 ticks). Coal, redstone, lapis, diamond and emerald keep
    their vanilla drops so progression still works.
  - Flowers never generate.
  - Cherry grove is gone: the code modifier strips all of its vegetal
    features (no cherry trees, petals, flowers, grass) and replaces the
    pink grass/foliage colours with plains colours. (A biome-JSON override
    was tried in v0.5.0 and removed in v1.0.2 — it failed 1.20.1's biome
    codec and crashed registry loading on Create World. The biome *name*
    still exists for `/locate`, but generates as empty green terrain.)
  - The Dark Forest biome is remapped to Plains with a Plains-style JSON
    override (`data/minecraft/worldgen/biome/dark_forest.json`): it uses
    plains features, temperature and colors instead of dark-forest ones.
    Same for the Swamp and Mangrove Swamp biomes (`swamp.json`,
    `mangrove_swamp.json`). Display-name caveat: the biome IDs and their
    names are unchanged, so F3 still shows the old biome name even though
    the terrain is plains.
  - Tall grass and short-grass patches never generate (bone meal still
    works; sparse custom patches are a Phase 2 datapack task).
    Implemented as a **code** Forge biome modifier
    (`RemoveBadFeaturesModifier`, datapack type
    `forgive:remove_bad_features`) that pattern-matches the actual placed
    feature holders of each biome at load time — it references no feature
    IDs in JSON. (v0.2.0 crashed the Create World screen with
    "Unbound values in registry … placed_feature" because its datapack
    biome modifiers listed guessed feature IDs that don't exist in
    1.20.1; fixed in v0.3.0. The tall-grass removal itself is code-only
    (no feature IDs in JSON) and adds no mixins.)
- **Every bed is a red bed.** All bed textures shipped in the jar are red,
  so placed beds and crafting/inventory previews are red. The old server
  block-swap is gone: it touched a live bed's other half and could break
  the bed, and it was unnecessary because the red texture already covers
  every bed colour. Vanilla bed placement is untouched.

### Known Phase 1 limits

- Texture/model overrides rely on Forge mod-resource priority (above vanilla,
  below user packs). A built-in resource pack is the Phase 2 fallback if a
  loader/version misbehaves.
- Grass/flower changes apply to newly generated chunks; they are feature
  removals, not count reductions, until Phase 2.
- **Old-style lighting is not implemented.** A grayscale/torch look was
  attempted, but the Mixin refmap/field mapping failed, so lighting stays
  vanilla. (The lightning change is a flash sequence, not a grayscale
  effect.)
- Particles: explosion (old `explosion_old_*`), crit/enchanted-hit, sweep,
  crying-obsidian drips, `generic_0–7`, `flame`, `heart`, `lava`,
  `splash_0–3`, `angry`, `big_smoke_0–11` all use old textures (the last
  group filled in from the Faithful-Pack Programmer Art extraction for
  1.20.1 — the bundled Mojang zip was missing them). No old file exists
  anywhere for happy-villager/portal particles; nothing is fabricated.
- Entities: texture-only mobs (pig, sheep, chicken, creeper, spider,
  enderman, villager, allay, axolotl, bee, dolphin, silverfish, sniffer,
  strider, turtle, vex, warden, salmon/tropical fish, ravager…) are fully
  old (missing ones filled from the same Faithful-Pack extraction).
  Zombie/skeleton/cow/armor-stand etc. get their old *shapes* from Golden
  Days' OptiFine CEM (`.jem`) models — bundled under
  `assets/minecraft/optifine/` — which vanilla Forge ignores (modern
  shape + old texture) but OptiFine/EMF users will see. Armadillo doesn't
  exist in 1.20.1, so it has no texture here.
- **Item entities:** dropped blocks (`BlockItem`s) keep the vanilla 3D,
  spinning item model; non-block items (food, tools, etc.) render as a
  flat, camera-facing sprite with no spin, reusing the item's icon sprite
  (cached per item; NBT/component stacks resolve per stack). Flat sprites
  render at full light so they aren't dark; 3D block items keep normal
  shaded lighting.
- Disable other resource packs when testing: user packs override mod
  textures/sounds, which can make the game look/sound modern again.

## Roadmap (slow on purpose)

Research notes from the three reference wikis shaped this plan — slow-burn
"1 in X" randomness, day-gated escalation tiers, fake rendering errors,
dense fog, frozen staring animals, structures that shouldn't exist, and
old/alpha presentation.

- **Phase 2 — Atmosphere:** sparse grass/flower datapacks, fake chunk/texture
  errors, animals that freeze and stare, distant unseen mining sounds,
  rarer music. First event done: `window_shake`.
- **Phase 3 — Phenomena:** per-world random "grace period" (days), harmless
  props (signs that lose words, a bell that isn't there in the morning),
  one-at-a-time events with cooldowns.
- **Phase 4 — It:** first original entity (watcher first, friendly never),
  confessional choices (apologize / accuse / stay silent) tracked per world.
- **Phase 5 — Elsewhere:** first dimension reachable only after Phase 4,
  multiple endings gated behind earlier choices.

## Building locally (optional — CI does this for you)

Requires JDK 17. `./gradlew build` → `build/libs/Hate-1.20.1-1.0.0.jar`
(CI renames the download to `Hate-1.0.0+mc1.20.1-forge.jar`).

Textures come from Mojang's Programmer Art pack merged under the bundled
Golden Days pack (see `golden-days-credits.txt` for its credits) — there
are no texture or sound generators in this repo and the mod synthesizes
no audio.

## License

MIT. Not affiliated with Mojang, Microsoft, or any mod mentioned above.
