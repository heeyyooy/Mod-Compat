# Changelog

## Unreleased

- Force EMF to restore the local Forcemaster player's vanilla CEM part transforms before resource-pack animations run and again after the render state is released. This prevents Spell Engine / PlayerAnimator poses, including the two-handed Knuckle attack pose that affects both arms, torso and legs, from remaining in the custom player model after the animation ends.
- Restore both PlayerModel arm and sleeve Y pivots after PlayerAnimator finishes its active clip. Use the correct vanilla baseline for standing (2.0) and crouching (5.2), so one- and two-handed Knuckle attack poses cannot leave a stale arm height after using skills while sneaking. Do not alter the model while PlayerAnimator is still animating.
- Prevent PlayerAnimator from producing NaN transforms when Spell Engine starts a zero-duration fade-in (beginTick = 0), fixing EMF/Fresh Animations player-model disappearance during Forcemaster skills such as Burstcrack.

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
