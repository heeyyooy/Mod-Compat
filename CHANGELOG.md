# Changelog

## Unreleased

- Move the Punchy pickup trigger from the generic server pickup packet to the local Interactic input path. It now runs only when the local player presses RMB while Interactic's raycast targets a dropped item; walking into an item and collecting it automatically no longer animates the hand.
- Track the actual RMB release edge so a quick second click starts a fresh action instead of inheriting the previous pickup lock. Keep the one-press lock only while the pickup button is physically held.
- For food and drinks, cancel only the matching Punchy main-hand `use` moment for the pickup click, then play the built-in `interact` clip at authored speed with `CLIP_ACTION` priority, short blending and no protection. The pickup clip can no longer hold back the next eating/drinking animation; a separate immediate RMB press can start eating normally. Preserve Punchy's normal synthetic use input for non-consumables.
- Remove the server-packet animation mixin so automatic pickup events cannot trigger the first-person interaction animation.

- Add a second targeted guard at `PlayerAnimationRegistry.getAnimation`: when Spell Engine requests `mrpg_lib:burstcrack_cast` or `mrpg_lib:burstcrack_release`, inspect the loaded keyframe data and replace any zero-`beginTick` clip with a copied animation using `beginTick = 1`. Log the observed value so the runtime log confirms whether the override was selected or the fallback corrected it.
- Bundle targeted resource overrides for More RPG Library Burstcrack cast and release animations, changing only `beginTick` from `0` to `1`. Spell Engine uses this field as the PlayerAnimator fade-in length, so both Burstcrack phases now use a valid one-tick fade before player-model transforms are evaluated. The optional `mrpg_lib` dependency orders Mod Compat after More RPG Library so its namespaced animation resources can override the originals; user resource packs remain separate and can still override the files.
- Normalize zero-duration PlayerAnimator fade modifiers to one tick before they evaluate. Spell Engine derives the fade-in duration from an animation's `beginTick`; both More RPG Library Burstcrack clips (`mrpg_lib:burstcrack_cast` and `mrpg_lib:burstcrack_release`) use `beginTick = 0`. A zero-length fade divides by zero on the first frame and can propagate NaN transforms into EMF/CEM player models. The fix covers both charging and release animations without changing their keyframes.
- Restore EMF's local Forcemaster player CEM part transforms around the resource-pack animation pass, so transient PlayerAnimator transforms cannot remain stored in the shared EMF player model after rendering.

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
