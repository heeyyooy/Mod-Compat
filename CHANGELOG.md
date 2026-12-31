# Changelog

## Unreleased

- Fix Miner's Delight 1.4.5 loot modifiers: use NeoForge's current `can_item_perform_ability` condition for the pickaxe-only infested-block drop, and replace the nonexistent `minersdelight:baked_bat_wing` with `minersdelight:smoked_bat_wing`. Preserve the original 35%/50% rolls, the burning-bat and no-knife checks, and the Fortune bonus.
- Fix My Nether's Delight 1.10.4.1 Bastion Treasure and Hoglin Stable loot modifiers by renaming the serializer field `lootTable` to `table`; the original loot-table targets and conditions are unchanged.

- Fix Thaumaturge 1.2.1 + TooManyRecipeViewers 0.9.4 / EMI: intercept `JeiSearchIndex.filterOf` before Thaumaturge attempts to load its own Mixin accessor class directly. A dedicated JEI `IngredientFilterApi` accessor bridge preserves aspect-search reindexing after discovery and avoids `IllegalClassLoadError`. JEI and Thaumaturge remain optional; the JEI dependency is compile-only.

- Fix Carved Wood 1.9.8 + Every Compat + Moonlight 3.9.12 palette generation: resize shared palette masks to each target texture's frame dimensions, and safely expand a one-color mask palette before Carved Wood's inner-palette generation. This covers Unbound log bundles and Thaumaturge's 32×32 Greatwood top without changing source textures.
- Repair the malformed Mowzie's Mobs 1.8.2 Molang expressions in `elokosa:attack_single` and `umvuthi:supernova` before GeckoLib parses them. Normalize only the misplaced `easeInOutSine` token when GeckoLib reads it as a vector coordinate; valid easing fields are preserved.

- Fix Goety 3.2.4 + EMF plushie model churn: reuse the baked `goety:plushie#main` model layer across block and item renders, scoped to the current `EntityModelSet` so resource reloads receive a fresh model.
- Make IDAS 1.13.7's four BYG / Biomes O' Plenty biome tag entries optional. Missing biome mods no longer invalidate the IDAS tags; installed biome mods are still included.

- Make Integrated API 1.9.1 mob-spawner entries optional when their namespace belongs to an absent optional mod (currently Ice and Fire and Ars Nouveau). Integrated API then drops only those unresolved entries; all other mobs and weights in the spawner list are retained.


- Fix EMF 3.3.17 + Sodium 0.8.15 vertex-writer discovery: use Sodium's actual `VertexBufferWriter` return type for `tryOf`, then resolve the fallback `sodium$push` method. Keep the Mixin fieldless so no uninitialized static state is merged into EMF's target class.
- Skip Sable 2.0.7 physics definitions only when their block or tag selector is absent from the active registry. Optional Sable Physics Compat definitions remain available and apply normally as soon as the referenced mod content is installed.
- Replace the zero-element `minecraft:south` template pool with a weighted `minecraft:empty_pool_element`. The pool is valid and non-empty for Lithostitched, while the Crazy Chambers vault jigsaws still place no additional room.

- Repair LNE Wizards' Terra, Aqua and Wind smithing-upgrade recipes. Replace the malformed `neoforge:and.conditions` field with the documented top-level `neoforge:conditions` list; keep the original ingredients/results and require LNE Wizards, Loot & Explore, Spell Engine and Elemental Wizards before resolving the optional item IDs.
- Normalize Integrated API 1.9.1's legacy uppercase `mapIcon` values with `Locale.ROOT` before `ResourceLocation.tryParse` in both villager and wandering-trader map registration paths. This maps values such as `BANNER_YELLOW` to the registered lowercase ID `banner_yellow`.

- Fix Luki's Crazy Chambers 1.0.3 + Lithostitched 1.8.1 worldgen references: add the missing root `melee_spawner` pool, a dedicated Breeze spawner pool, and an empty `minecraft:south` pool for non-connecting vault jigsaws whose name/target are both `minecraft:empty`.
- Normalize Zeta `TrackedSpawnConfig.classification` to `EntityType.getCategory()` after construction. This corrects Quark 4.1-491 Stoneling, Toretoise and Foxhound registrations that were added to biome spawn lists as MONSTER despite being registered as CREATURE.
- Fix EMF 3.3.17's Sodium 0.8.15 vertex-writer fallback: when `tryOf` exists with `sodium$push`, redirect the legacy fallback lookup from `push` to the namespaced Sodium method. Other Sodium APIs are left unchanged.

- Add a full Dynamic Surroundings 0.4.9 + Ecliptic Seasons 0.15.6.2 seasonal-provider adapter. Replace Dynamic Surroundings' Serene Seasons/Vanilla provider with an `ISeasonalInformation` proxy backed by Ecliptic's public API for current season and phase, translated season name, position-based seasonal temperature, seasonal precipitation type, active local rain/snow and precipitation height. Keep the original Dynamic Surroundings provider selection unchanged when Ecliptic Seasons is absent; remove the previous vanilla-precipitation crash workaround.
- Repair Sable Physics Compat 1.3.0 data for Sable 2.0.7: fix the malformed optional bouncy tag, split the 13 Aeronautics floating-block definitions into valid single-object resources, and correct Copycats+'s Catwalk physics selector to its backing `copycats:copycat_board` block.
- Disable only obsolete Jaden's Nether Expansion 2.4.1 recipe/advancement resources that reference unregistered item IDs; leave all other recipes and content intact.
- Disable Ender's Delight's malformed legacy Chorus Pie slicing recipe while retaining its valid canonical cutting recipe.

- Update optional dependency metadata to accept Sable 2.0.7 and newer, and Veil 4.6.0 and newer. Keep the existing client-side compatibility hooks and Mod Compat version unchanged.

- Fix Player Extension X eye animations and FAUNA rider pose together while riding Book of Dragons dragons. Ignore only FAUNA Engine's `ForeignModels` pause predicate for the local player. Before EMF evaluates CEM, copy the six live rider-pose transforms from the FAUNA-modified `PlayerModel` into EMF's separate `EMFModelPartVanilla` copies; after CEM, restore those transforms on the EMF parts that are actually rendered. `player_face.jpm` remains animated because its eye, pupil, eyelid and blink children are not among the six restored parts. All other EMF pause conditions remain active.

- Fix the BetterGrassify Reforged 1.8.8 + Ecliptic Seasons 0.15.6.2 grass-block snow conflict. Read BetterGrassify's real configuration and use its own `SpriteCalculator` to obtain the vanilla snow-layer top sprite used by Better Snow. Add UV-remapped copies of Ecliptic's horizontal snowy-grass faces, retextured with that sprite and offset outward by 1/128 block. The original Ecliptic side faces and top snow remain intact underneath; the compatibility no longer depends on BetterGrassify's real-neighbor ghost-layer predicate. No block states are changed.

- Coordinate Spell Engine's `RELEASE` PlayerAnimator layer with EMF through EMF's pause-condition API. Pause a player's CEM animation only while a release/weapon-skill animation is active (including RPG Series Swift Strikes and Cleave), then resume automatically after the animation blend-out. EMF, ETF and Spell Engine remain optional.

- Replace the food-specific pickup path with one unified manual-pickup transaction. Every targeted Interactic pickup starts the same Punchy interaction clip immediately, regardless of which item was in the hand when RMB was pressed or which item was just dropped.
- Keep the matching item-entity ID and physical RMB-press ID until the server confirms that exact item was collected by the local player. Releasing RMB no longer discards an in-flight pickup acknowledgement, and a later click cannot inherit the earlier press.
- Start food or drink use only when both independent events have occurred: the exact targeted pickup was confirmed by the server, and Punchy reported the pickup clip's normal `finish` phase. A replaced or stopped clip never triggers eating.
- After both events, re-check the live main-hand stack on each client tick while the same physical RMB press remains held. This absorbs hotbar-scroll ordering without a fixed delay: invoke the normal client game-mode item-use path on the first tick where the current item is food or drink; Punchy sees the real item-use action without a duplicate synthetic use moment.
- Keep automatic proximity pickup animation-free. The server packet is only an acknowledgement for a prior local raycast and never starts an animation by itself.
- Remove the old conditional food/non-food animation split and the private Minecraft.startUseItem invoker; resumed food use goes through MultiPlayerGameMode.useItem so Interactic cannot misread it as another dropped-item pickup.

## 1.0.6

- Replace the Punchy pickup callback from `PunchyApi.attack(true, false)` with `PunchyApi.use(true)`. A successful Interactic pickup now asks Punchy! to play the normal main-hand use/interaction animation, matching a right-click interaction such as pressing a button, instead of a combat swing.
- Keep the callback tied to the server-confirmed pickup of the local player; failed pickups and items collected by other players still do not trigger it.


## 1.0.5

- Add Interactic Renewed 0.2.3+1.21.1 + Punchy! 3.2b compatibility. When the client receives the server-confirmed item-pickup packet for the local player, call Punchy's public `PunchyApi.use(true)` so the normal main-hand use/interaction animation plays instead of a combat swing. This covers successful Interactic right-click pickups and automatic pickups, and does not animate failed pickup attempts or pickups by other players.
- Keep Punchy optional and access its API reflectively, so Mod Compat still loads normally without Punchy installed.


## 1.0.4

- Replace the inventory-only Spatial GUI workaround with one global screen policy: while the local player rides a FAUNA / Book of Dragons mount, `SpatialGUIClient.shouldHookScreen` returns false for every screen, including EMI, QuestLog and third-party interfaces.
- Keep HUD, hotbar and crosshair visible while mounted; allow already-open screens to render in vanilla 2D and suppress Spatial GUI close animations until dismount.
- Preserve the user's saved Spatial GUI and Swivel settings; normal behavior resumes after dismount.


## 1.0.3

- Fix Swivel 1.2.0 Orbit Camera suppression at its actual activation gate: force `SwivelRuntime.wanted(Minecraft)` to return false while the local player rides a FAUNA mount. Swivel's `updateState()` then deactivates its `OrbitCamera` instance.
- Preserve the user's saved `SwivelConfig.enabled` setting. Orbit Camera resumes according to that setting after dismount.
- Keep the existing Spatial GUI player-inventory 2D workaround unchanged.


## 1.0.2

- Apply the Book of Dragons / FAUNA Engine compatibility whenever the local player is riding a `FaunaBase` mount, not only while `isFlying()` is true. Orbit Camera is bypassed and the player inventory stays in vanilla 2D both while mounted on the ground and during flight.
- Detect FAUNA mounts by walking the vehicle's superclass chain, avoiding reflective method invocation and tolerating subclasses.
- Log when the local player mounts or dismounts a detected FAUNA entity so the runtime compatibility path can be verified in `latest.log`.


## 1.0.1

- Temporarily suppress Swivel's active Orbit Camera state while the local player is riding a flying Book of Dragons / FAUNA Engine mount. The saved Swivel setting is not changed, and normal camera behavior resumes when flight ends or the player dismounts.
- Keep player and creative inventory screens out of Spatial GUI while riding a flying FAUNA mount, leaving the vanilla 2D inventory available and other Spatial GUI screens untouched.
- Detect FAUNA Engine's `FaunaBase.isFlying()` API reflectively, keeping Book of Dragons and FAUNA Engine optional.
- Make the Windows Gradle bootstrap compatible with Windows PowerShell 5.1 by extracting the distribution through the two-argument .NET ZipFile API instead of Expand-Archive.


## 1.0.0

- Initial release of the modular Mod Compat addon for NeoForge 1.21.1.
- Hide Swivel's Orbit Camera crosshair while Spatial GUI is actively displaying a 3D screen.
- Make Interactic Renewed's dropped-item tooltip and pickup raycast follow the Swivel orbit-camera direction.
- When right-clicking a targeted dropped item, aim the player directly at that item and synchronize the rotation before Interactic sends its pickup request.
- Guard Veil 4.3.2's OpenGL debug-group stack against unmatched pops while Spatial GUI is active or closing, preventing the reported GL_STACK_UNDERFLOW without changing Sable rendering or physics.
- Hide Dynamic Surroundings 0.4.9's Configure Sounds and Attributions buttons from the Music & Sounds screen while keeping its Done button and sound features intact.
- Hide Sable 2.0.6's Sub-Level Settings button while keeping Sable and sub-level functionality enabled.
- For the tested Diegesis 1.0.0-beta.27 + Deck the Fir 1.0.0 combination, preserve Diegesis station-puppet control when an EMF player model is present; pause only that player's EMF CEM animation while a visible Diegesis body animation is active, then resume it afterward.
- Synchronize visible Diegesis body animations used by Hands-On Furniture 1.4.0 and Hands-On Delight 1.10.0 with EMF's per-player CEM animation.
- Keep all target mods optional and all compatibility hooks client-side.
- Add Swivel + Spell Engine compatibility for RPG Series: refresh spell targets from the Orbit Camera direction; continuously rotate the local player model and synchronize its aim to the server while a spell key is held; stop the lock on key release or spell cooldown; align normal entity attacks and sword swings to the Orbit Camera crosshair.
- Build locally and in GitHub Actions on Windows with PowerShell using `./gradlew.bat clean build`. The self-bootstrapping launcher downloads Gradle 9.2.1 when it is not already installed in its local Gradle directory.
