# Changelog

## Unreleased

- Keep the Punchy pickup animation tied to a local Interactic right-click raycast; walking into an item and collecting it automatically never starts the animation.
- For food and drinks, protect the pickup interaction clip above Punchy's normal use layer until it finishes. The server pickup packet is used only to confirm the exact targeted item was collected by the local player; when the pickup clip has also finished and RMB is still held, Mod Compat replays vanilla item use so eating or drinking starts immediately after the pickup animation.
- Keep the held-use lock active while the targeted pickup is pending, then release it for the confirmed food-use transition. A quick release/re-press starts a fresh action.
- Preserve Punchy's normal synthetic use input for non-consumable items.
- Use the pickup packet only as a narrowly matched acknowledgement; it does not trigger pickup animations and cannot cause automatic pickups to animate.

- Add a second targeted guard at PlayerAnimationRegistry.getAnimation: when Spell Engine requests mrpg_lib:burstcrack_cast or mrpg_lib:burstcrack_release, inspect the loaded keyframe data and replace any zero-beginTick clip with a copied animation using beginTick = 1. Log the observed value so the runtime log confirms whether the override was selected or the fallback corrected it.
- Bundle targeted resource overrides for More RPG Library Burstcrack cast and release animations, changing only beginTick from 0 to 1. Spell Engine uses this field as the PlayerAnimator fade-in length, so both Burstcrack phases now use a valid one-tick fade before player-model transforms are evaluated. The optional mrpg_lib dependency orders Mod Compat after More RPG Library so its namespaced animation resources can override the originals; user resource packs remain separate and can still override the files.
- Normalize zero-duration PlayerAnimator fade modifiers to one tick before they evaluate. Spell Engine derives the fade-in duration from an animation's beginTick; both More RPG Library Burstcrack clips (mrpg_lib:burstcrack_cast and mrpg_lib:burstcrack_release) use beginTick = 0. A zero-length fade divides by zero on the first frame and can propagate NaN transforms into EMF/CEM player models. The fix covers both charging and release animations without changing their keyframes.
- Restore EMF's local Forcemaster player CEM part transforms around the resource-pack animation pass, so transient PlayerAnimator transforms cannot remain stored in the shared EMF player model after rendering.

## 1.0.6

- Replace the Punchy pickup callback from PunchyApi.attack(true, false) with PunchyApi.use(true). A successful Interactic pickup now asks Punchy! to play the normal main-hand use/interaction animation, matching a right-click interaction such as pressing a button, instead of a combat swing.
- Keep the callback tied to the server-confirmed pickup of the local player; failed pickups and items collected by other players still do not trigger it.


## 1.0.5

- Add Interactic Renewed 0.2.3+1.21.1 + Punchy! 3.2b compatibility. When the client receives the server-confirmed item-pickup packet for the local player, call Punchy's public PunchyApi.use(true) so the normal main-hand use/interaction animation plays. Failed pickups and items collected by other players do not play an animation.
- Keep Interactic and Punchy optional at runtime. The compatibility mixin is loaded without a hard dependency on either mod.
