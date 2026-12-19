# Changelog

## Unreleased

- Replace the food-specific pickup path with one unified manual-pickup transaction. Every targeted Interactic pickup starts the same Punchy interaction clip immediately, regardless of which item was in the hand when RMB was pressed or which item was just dropped.
- Keep the matching item-entity ID and physical RMB-press ID until the server confirms that exact item was collected by the local player. Releasing RMB no longer discards an in-flight pickup acknowledgement, and a later click cannot inherit the earlier press.
- Start food or drink use only when both independent events have occurred: the exact targeted pickup was confirmed by the server, and Punchy reported the pickup clip's normal `finish` phase. A replaced or stopped clip never triggers eating.
- At the transition, inspect the current main-hand stack rather than the stack present at the original click. If the same physical RMB press is still held and the current item is food or drink, invoke the normal client game-mode item-use path and notify Punchy of the use input.
- Keep automatic proximity pickup animation-free. The server packet is only an acknowledgement for a prior local raycast and never starts an animation by itself.
- Remove the old conditional food/non-food animation split and the private Minecraft.startUseItem invoker; resumed food use goes through MultiPlayerGameMode.useItem so Interactic cannot misread it as another dropped-item pickup.

- Add a second targeted guard at `PlayerAnimationRegistry.getAnimation`: when Spell Engine requests `mrpg_lib:burstcrack_cast` or `mrpg_lib:burstcrack_release`, inspect the loaded keyframe data and replace any zero-`beginTick` clip with a copied animation using `beginTick = 1`. Log the observed value so the runtime log confirms whether the override was selected or the fallback corrected it.
- Bundle targeted resource overrides for More RPG Library Burstcrack cast and release animations, changing only `beginTick` from `0` to `1`. Spell Engine uses this field as the PlayerAnimator fade-in length, so both Burstcrack phases now use a valid one-tick fade before player-model transforms are evaluated. The optional `mrpg_lib` dependency orders Mod Compat after More RPG Library so its namespaced animation resources can override the originals; user resource packs remain separate and can still override the files.
- Normalize zero-duration PlayerAnimator fade modifiers to one tick before they evaluate. Spell Engine derives the fade-in duration from an animation's `beginTick`; both More RPG Library Burstcrack clips (`mrpg_lib:burstcrack_cast` and `mrpg_lib:burstcrack_release`) use `beginTick = 0`. A zero-length fade divides by zero on the first frame and can propagate NaN transforms into EMF/CEM player models. The fix covers both charging and release animations without changing their keyframes.
- Restore EMF's local Forcemaster player CEM part transforms around the resource-pack animation pass, so transient PlayerAnimator transforms cannot remain stored in the shared EMF player model after rendering.

## 1.0.6

- Replace the Punchy pickup callback from `PunchyApi.attack(true, false)` with `PunchyApi.use(true)`. A successful Interactic pickup now asks Punchy! to play the normal main-hand use/interaction animation, matching a right-click interaction such as pressing a button, instead of a combat swing.
- Keep the callback tied to the server-confirmed pickup of the local player; failed pickups and items collected by other players still do not trigger it.


## 1.0.5

- Add Interactic Renewed 0.2.3+1.21.1 + Punchy! 3.2b compatibility. When the client receives the server-confirmed item-pickup packet for the local player, call Punchy's public `PunchyApi.use(true)` so the normal main-hand use/interaction animation plays. Failed pickups and items collected by other players do not play an animation.
- Keep Interactic and Punchy optional at runtime. The compatibility mixin is loaded without a hard dependency on either mod.
