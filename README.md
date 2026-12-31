# Mod Compat

Client-side compatibility addon for **Minecraft 1.21.1 / NeoForge 21.1.x**.

## Integrations

- **Miner's Delight 1.4.5** — repairs two broken global loot modifiers without changing their triggers, chance, or Fortune bonus. The infested-block egg drop uses NeoForge's current item-ability condition, and the burning-bat knifeless drop now points to the existing `minersdelight:smoked_bat_wing` item.
- **My Nether's Delight 1.10.4.1** — corrects the `lootTable` field to `table` in the Bastion Treasure and Hoglin Stable chest loot modifiers, restoring the mod's bonus chest loot.

- **Goety 3.2.4 + EMF** — caches the baked plushie model layer per active `EntityModelSet`. Goety re-bakes the same `goety:plushie#main` layer for every block/item render; the shared layer is reused until Minecraft installs a new model set, preserving reload behavior and preventing EMF's repeated-model-creation guard from disabling the model.

- **Carved Wood 1.9.8 + Every Compat + Moonlight 3.9.12** — resize shared 16×16 palette masks to the target texture's frame size before recoloring, including 32×32 wood tops. Safely expand a single-color outer mask palette so Carved Wood can generate the six Unbound log-bundle variants without an out-of-bounds palette lookup.
- **Mowzie's Mobs 1.8.2 + GeckoLib 4.9.3** — repair the malformed `NaN` components in `elokosa:attack_single` and `umvuthi:supernova` before GeckoLib deserializes the animations. A GeckoLib vector component that incorrectly contains the easing identifier `easeInOutSine` is normalized to zero; valid easing metadata remains unchanged.
- **Thaumaturge 1.2.1 + TooManyRecipeViewers 0.9.4 / EMI** — replaces Thaumaturge's invalid direct reference to its own Mixin accessor in `JeiSearchIndex.filterOf` with an accessor-backed bridge. Aspect-search reindexing remains enabled after discovery, without triggering Mixin's `IllegalClassLoadError`; Thaumaturge and JEI/TMRV remain optional.

- **IDAS 1.13.7 + optional BYG / Biomes O' Plenty** — marks only the four optional biome tag entries as `required: false`. When BYG or Biomes O' Plenty is absent, IDAS no longer reports missing biome references; when installed, their biomes still enter the original structure tags.

- **FAUNA Engine / Book of Dragons + EMF + Player Extension X** — ignore only FAUNA's rider-pose pause predicate for the local player while mounted. Before EMF evaluates CEM, copy the six transforms from FAUNA's live `PlayerModel` onto EMF's separate model-part copies; after CEM, restore those transforms on the EMF parts that are actually rendered. The `player_face.jpm` child parts (eyes, pupils, eyelids and blinks) remain animated, while the dragon-rider pose and every other EMF pause condition are preserved.

- **BetterGrassify Reforged 1.8.8 + Ecliptic Seasons 0.15.6.2** — when Ecliptic renders seasonal snow on a grass block, Mod Compat reads BetterGrassify's own Better Snow settings and obtains its side texture through BetterGrassify's `SpriteCalculator`. It adds that sprite as separate outward-facing quads on the horizontal faces of Ecliptic's snowy grass model; the original Ecliptic faces and top snow remain underneath and unchanged. It does not depend on BetterGrassify finding a real neighboring snow block or on its separate ghost-layer renderer. The overlay respects BetterGrassify's Better Grass, Better Snow, grass-block, snowy-grass and `snow`-layer settings. Ecliptic Seasons MultiMod Patch 0.32.2 is optional.
- **Swivel + Spatial GUI** — hides the Orbit Camera crosshair in 3D interfaces.
- **Book of Dragons 1.4.2 + FAUNA Engine 1.3 + Swivel + Spatial GUI** — disables Orbit Camera and bypasses Spatial GUI for every screen while riding a FAUNA mount. Inventories, EMI recipe pages, QuestLog and other mod screens all stay in normal 2D.
- **Swivel + Interactic Renewed** — fixes aiming and one-click pickup of dropped items with Orbit Camera.
- **Swivel + Spell Engine (RPG Series)** — while a spell key is held, continuously turns the player model and sends the current Orbit Camera aim to the server. Movement keys remain usable in any direction without turning the model away; the lock ends on key release or spell cooldown. Normal sword attacks also align to the Orbit Camera immediately before the hit.
- **Swivel + horse riding** — during melee swings, bow/crossbow/trident use and Spell Engine / RPG Series skills, the rider aims independently of the horse. The horse keeps its pre-action heading, while vanilla passenger rotation is temporarily suspended; normal mounted facing returns after the action's release window. Better Combat's mounted hitbox also uses the camera direction. Horseman is optional.
- **Spell Engine + EMF** — pauses the player's EMF custom-model animations while Spell Engine's `RELEASE` animation layer is active. PlayerAnimator can therefore display RPG Series weapon skills such as Swift Strikes and Cleave without the resource-pack arm animation fighting the skill pose; EMF animations resume automatically after the release animation and its fade-out.
- **Interactic Renewed 0.2.3 + Punchy! 3.2b** — plays Punchy's first-person main-hand interaction animation only when the local player presses RMB while aiming at a dropped item. Automatic pickups do not trigger the animation. One pickup press is consumed until the physical button is released, but a quick release and second click is treated as a new action. For food and drinks, Mod Compat plays the built-in `interact` clip as a non-protected action and cancels only the matching Punchy use moment for the pickup click. The clip therefore cannot hold back the next eating/drinking action; the following RMB click can start eating immediately.
- **Veil 4.3.2 + Spatial GUI** — guards against unmatched OpenGL debug-group pops during 3D screen rendering.
- **Dynamic Surroundings 0.4.9 + Ecliptic Seasons 0.15.6.2** — installs an `ISeasonalInformation` provider backed by Ecliptic Seasons' public API. Dynamic Surroundings receives the current season and solar-term phase, localized season label, position-dependent seasonal temperature, seasonal precipitation type, active local rain/snow and precipitation height. The original Dynamic Surroundings provider is preserved when Ecliptic Seasons is absent. Also hides the `Configure Sounds` and `Attributions` buttons without disabling Dynamic Surroundings' sound features.
- **Luki's Crazy Chambers 1.0.3 + Lithostitched 1.8.1** — restores the missing `melee_spawner` and `spawner/breeze_spawner` pools and gives `minecraft:south` a weighted `minecraft:empty_pool_element`. The pool is now a valid non-empty pool while its vault jigsaws still place no extra room. Existing chamber and spawner templates are retained.
- **Quark 4.1-491 + Zeta 1.1-41** — normalizes Zeta's tracked spawn category to each entity type's registered category. This fixes Quark's Stoneling, Toretoise and Foxhound being added to biome spawn lists as monsters even though they are registered as creatures.
- **EMF 3.3.17 + Sodium 0.8.15** — corrects EMF's reflective `tryOf` signature to Sodium's actual `VertexBufferWriter` return type and redirects the fallback writer lookup to `sodium$push`, enabling the Sodium vertex-writer bridge without adding static state to EMF's target class.
- **LNE Wizards 1.3.1 + Loot & Explore + Elemental Wizards** — repairs the three optional smithing-upgrade recipes for the Terra, Aqua and Wind staves. NeoForge now evaluates the intended mod-loaded conditions before resolving the optional items, so recipes work when all required mods are present and are silently skipped otherwise.
- **Integrated API 1.9.1** — skips only mob-spawner entries whose entity belongs to an optional mod that is not installed. Existing entries and weights are preserved; when the referenced mod is present, its entity remains eligible for spawning. Map-trade icon IDs such as `BANNER_YELLOW` are also normalized to lowercase registry IDs.
- **Sable 2.0.6** — hides the `Sub-Level Settings...` button from the vanilla Options screen without disabling Sable or its sub-level functionality.
- **Diegesis + Deck the Fir + Hands-On + EMF** — keeps EMF player models and textures while coordinating per-player CEM animations with active Diegesis body poses.

### Book of Dragons / FAUNA Engine flight compatibility

Whenever the local player is riding a Book of Dragons / FAUNA Engine `FaunaBase` mount — both while standing on the ground and while flying — Mod Compat forces Swivel's internal `SwivelRuntime.wanted(Minecraft)` check to return false. Swivel's own `updateState()` then deactivates its `OrbitCamera` instance. The saved `SwivelConfig.enabled` setting is not changed; after dismount, the original setting takes effect again and Orbit Camera can reactivate normally.

While the player is mounted, Spatial GUI is bypassed globally: its screen-hook check returns false for every screen, not just inventories. This keeps vanilla inventories, EMI recipe pages, QuestLog and interfaces from any other mod in the normal 2D GUI. The renderer also lets an already-open screen return to vanilla rendering and suppresses Spatial GUI's close animation while mounted. Spatial GUI's saved settings are not changed; its normal behavior resumes after dismount. Both dragon mods are optional; Mod Compat identifies FAUNA mounts by their class hierarchy without linking against FAUNA classes. Mount/dismount and suppression diagnostics are written to `latest.log`.

### Interactic Renewed / Punchy pickup animation

The pickup animation is now tied to the local input rather than the generic server pickup packet. At the start of Minecraft's use action, Mod Compat runs the same Interactic dropped-item raycast; only a right-click press that actually points at a dropped item starts the animation. Walking over an item and collecting it automatically no longer triggers a hand animation.

Interactic still sends its original server request and performs the pickup. The press remains consumed while RMB is held, preventing that same hold from falling through into food use. A mouse release is tracked as an explicit input edge, so a quick second click is not mistaken for the first held press.

Food and drinks use Punchy's built-in `interact` clip directly. Mod Compat cancels only the matching Punchy `use` moment for the pickup click, then plays the interaction clip at its authored speed with short blending, `CLIP_ACTION` priority and no protection. This keeps the pickup gesture from becoming an eating animation, while allowing a subsequent RMB click to start Punchy's normal eating/drinking animation immediately. For non-consumables, the existing Punchy main-hand use input is preserved. Punchy remains optional.

### Swivel / Spell Engine (RPG Series) spell targeting

Spell Engine refreshes its current target while timed, charged and channeled skills are active. Mod Compat makes each target refresh use the Orbit Camera direction, then continuously rotates the local player model and synchronizes the camera yaw/pitch with the server while the corresponding spell key is held. WASD movement does not turn the model away from the crosshair, including backward and sideways movement. The lock ends when the key is released or the spell enters cooldown. Normal entity attacks are also aligned to the Orbit Camera immediately before the hit, so sword swings use the crosshair direction. The integration uses the shared Spell Engine target pipeline and does not require class-specific RPG Series hooks; Swivel and Spell Engine remain optional.

### Swivel mounted horse attacks

When a mounted combat action starts, Mod Compat saves the horse's current yaw/pitch and separates the rider's aim from the vehicle's heading. It blocks the horse from taking the temporary Orbit Camera yaw and restores the rider's own body/head yaw immediately after `AbstractHorse.positionRider` copies the horse's body yaw onto the passenger. Melee swings, bow/crossbow/trident use, Spell Engine casts and active RPG Series skill attacks share the same action state; a short release window preserves the pose through the end of the animation. When that window expires, the rider is returned to the horse's heading and vanilla mounted behavior resumes. Better Combat's mounted hitbox uses Orbit Camera direction. Horseman is optional.


### Spell Engine / EMF player-animation coordination

EMF's `registerPauseCondition` API is used to pause CEM animations for a player only while Spell Engine's `releaseAnimation.base` layer is active. This covers RPG Series melee skills that play through the `RELEASE` stack, including Swift Strikes and Cleave. It also applies to the corresponding remote-player animation on other clients. The pause is condition-based rather than a timed delay: normal EMF/resource-pack animation resumes as soon as the PlayerAnimator release layer finishes blending out. EMF, ETF, Spell Engine and PlayerAnimator remain optional; no resource-pack settings or EMF configuration are changed.

### Veil / Spatial GUI workaround

Veil 4.3.2 mirrors Minecraft's render-profiler push/pop calls to OpenGL debug-group operations. An unmatched glPopDebugGroup() produces GL_STACK_UNDERFLOW. Mod Compat tracks Veil debug groups on the GL render thread and suppresses a pop only when no matching tracked push exists while Spatial GUI is active or closing.

This is a diagnostics-only workaround: it does not disable Spatial GUI, change Sable's sub-level rendering, hide blocks, or pause physics and world simulation.

### Dynamic Surroundings / Ecliptic Seasons seasonal provider

When Ecliptic Seasons 0.15.6.2 is loaded, Mod Compat replaces the provider selected by Dynamic Surroundings 0.4.9 (Serene Seasons or Vanilla) with a proxy implementing Dynamic Surroundings' `ISeasonalInformation` interface. It reads the live season and early/mid/late phase from `EclipticSeasonsApi`, uses `EclipticUtil.getTemperatureFloat` for the seasonal temperature at each queried position, and uses the Ecliptic API for seasonal precipitation plus active local rain/snow and its type. This lets Dynamic Surroundings' existing weather and fog systems consume Ecliptic's climate instead of Serene Seasons or vanilla biome values. No Serene Seasons shim is required for this adapter, and there is no hard compile-time dependency on either mod. If Ecliptic Seasons is not installed, the original Dynamic Surroundings provider resolution is used unchanged.

### Dynamic Surroundings sound settings

Dynamic Surroundings 0.4.9 adds its `Configure Sounds` and `Attributions` buttons as children of the sound screen's footer layout. Mod Compat skips adding only those two buttons. The vanilla `Done` button and Dynamic Surroundings' sound features remain available.

### Sable sub-level settings button

Sable 2.0.6 adds a `Sub-Level Settings...` button to the vanilla Options screen when an integrated server is available. Mod Compat skips registering the button identified by Sable's `options.sable_menu` translation key. Sable itself, sub-levels, and server settings remain enabled.

### Diegesis / Deck the Fir / Hands-On / EMF player animation compatibility

Tested with **Diegesis 1.0.0-beta.27**, **Deck the Fir 1.0.0**, **Hands-On Furniture 1.4.0**, **Hands-On Delight 1.10.0**, and **EMF 3.3.12** on NeoForge 1.21.1.

When Diegesis has a visible player-body animation, Mod Compat pauses only that player's EMF CEM animation and resumes it when the Diegesis body animation is no longer active. EMF's custom player model and texture remain available.

For Deck the Fir, Mod Compat also adjusts Diegesis' EMF player-model ownership check so that EMF's player model detection does not make the Diegesis station puppet give up control of the player's pose. This adjustment is enabled only when Diegesis, Deck the Fir, and the required EMF animation API are all present; Diegesis' other animation-compatibility checks are preserved.

The frame-level synchronization also covers visible Diegesis body animations triggered by Hands-On Furniture and Hands-On Delight. The integration is client-side and uses EMF's pause/resume API. If the required API is unavailable, the Diegesis/EMF integration remains inactive rather than disabling EMF or the resource pack.

## Data-pack and recipe compatibility

- **Sable Physics Compat 1.3.0 + Sable 2.0.7** — repairs the optional bouncy-block tag and preserves all 13 Aeronautics floating-block definitions. Unresolved block/tag selectors are skipped until their optional content is registered; definitions automatically apply when their blocks or tags are present.
- **Copycats+ 3.0.11 + Sable** — maps the Catwalk item's physics compatibility entry to its actual backing block, `copycats:copycat_board`, which already has the intended mass and volume.
- **Jaden's Nether Expansion 2.4.1** — disables only six obsolete recipe/advancement resources that reference unregistered item IDs. Other Nether Expansion recipes and content are unchanged.
- **Ender's Delight 1.3.1** — disables the malformed legacy duplicate Chorus Pie slicing recipe; the valid `cutting/chorus_pie.json` recipe remains enabled.
- **Luki's Crazy Chambers 1.0.3 + Lithostitched 1.8.1** — adds the two missing pool definitions referenced by existing jigsaws. Thirty-seven `minecraft:south` placeholders use a weighted `minecraft:empty_pool_element`, so the pool is valid and non-empty but still cannot attach another room because the jigsaw names and targets are both `minecraft:empty`.

## Supported versions

- BetterGrassify Reforged: 1.8.8 (optional)
- Ecliptic Seasons: 0.15.6.2 (optional)
- Ecliptic Seasons MultiMod Patch: 0.32.2 (optional)
- Minecraft: 1.21.1
- NeoForge: 21.1.x
- Thaumaturge: 1.2.1 (optional)
- TooManyRecipeViewers: 0.9.4 (optional)
- Swivel: 1.2.0+mc1.21-1.21.1
- Spell Engine: 1.10.x (NeoForge 1.21.1; RPG Series)
- Interactic Renewed: 0.2.3+1.21.1
- Punchy!: 3.2b (NeoForge 1.21.1)
- Spatial GUI: 1.13.2+1.21.1 (NeoForge)
- Book of Dragons: 1.4.2 (NeoForge 1.21.1)
- FAUNA Engine: 1.3 (NeoForge 1.21.1)
- Veil: 4.3.2 (also bundled inside Sable 2.0.6)
- Dynamic Surroundings: 0.4.9 (NeoForge)
- Luki's Crazy Chambers: 1.0.3 (необязательный)
- Lithostitched: 1.8.1 (необязательный)
- Quark: 4.1-491 (необязательный; через Zeta)
- Zeta: 1.1-41 (необязательный)
- Sodium: 0.8.15 (необязательный)
- LNE Wizards: 1.3.1 (необязательный)
- Integrated API: 1.9.1 (необязательный)
- Luki's Crazy Chambers: 1.0.3 (optional)
- Lithostitched: 1.8.1 (optional)
- Quark: 4.1-491 (optional; via Zeta)
- Zeta: 1.1-41 (optional)
- Sodium: 0.8.15 (optional)
- LNE Wizards: 1.3.1 (optional)
- Integrated API: 1.9.1 (optional)
- Sable: 2.0.6 (NeoForge)
- Diegesis: 1.0.0-beta.27 (NeoForge)
- Deck the Fir: 1.0.0 (NeoForge)
- Framework: 0.13.11 (NeoForge; present in the tested Hands-On setup)
- Hands-On Furniture: 1.4.0 (NeoForge)
- Hands-On Delight: 1.10.0 (NeoForge)
- Entity Model Features (EMF): 3.3.17 (NeoForge 1.21.1; must expose `EMFAnimationApi.pauseAllCustomAnimationsForEntity` and `resumeAllCustomAnimationsForEntity`)
- Entity Texture Features (ETF): 7.2.7 (NeoForge 1.21.1; present in the tested EMF setup)

## Installation

Place Mod-Compat-NeoForge-1.21.1-1.0.0.jar in your client's mods folder. Install only the original mods whose integrations you need.

## Build

Requires **Java 21**. Open **PowerShell** in the repository root (the directory containing `gradlew.bat`) and run:

~~~powershell
./gradlew.bat clean build
~~~

On the first run, the self-bootstrapping batch launcher downloads Gradle 9.2.1. The same PowerShell command is used by the Windows GitHub Actions build.

Output: `build/libs/Mod-Compat-NeoForge-1.21.1-1.0.0.jar`

## License

MIT.

---

# Mod Compat (Русский)

Клиентский аддон совместимости для **Minecraft 1.21.1 / NeoForge 21.1.x**.

## Интеграции

- **Thaumaturge 1.2.1 + TooManyRecipeViewers 0.9.4 / EMI** — исправляется ошибочная прямая загрузка Mixin-accessor внутри `JeiSearchIndex.filterOf`. Собственный accessor-мост сохраняет обновление поиска аспектов после их открытия и предотвращает `IllegalClassLoadError`; Thaumaturge и JEI/TMRV остаются необязательными.

- **FAUNA Engine / Book of Dragons + EMF + Player Extension X** — при езде на драконе обходится только условие паузы FAUNA для локального игрока. Перед обработкой CEM шесть трансформаций копируются из реальной модели `PlayerModel`, уже изменённой FAUNA, в отдельные копии частей модели EMF. После обработки CEM эти значения восстанавливаются непосредственно в частях EMF, которые отображаются на экране. Дочерние элементы `player_face.jpm` (глаза, зрачки, веки и моргание) продолжают анимироваться, а посадочная поза драконьего всадника сохраняется. Остальные условия паузы EMF не затрагиваются.

- **BetterGrassify Reforged 1.8.8 + Ecliptic Seasons 0.15.6.2** — когда Ecliptic отрисовывает сезонный снег на дёрне, Mod Compat считывает настройки BetterGrassify и получает текстуру бокового снега через собственный `SpriteCalculator` мода. Эта текстура добавляется отдельными боковыми полигонами поверх модели Ecliptic; исходные грани Ecliptic и верхний снег остаются на месте. Решение не зависит от поиска реального соседнего снежного блока и отдельного рендерера ghost layer BetterGrassify. Наложение учитывает настройки Better Grass, Better Snow, дёрна, снежных блоков и включённый слой `snow`. Ecliptic Seasons MultiMod Patch 0.32.2 остаётся необязательным.
- **Swivel + Spatial GUI** — скрывает прицел Orbit Camera в 3D-интерфейсах.
- **Book of Dragons 1.4.2 + FAUNA Engine 1.3 + Swivel + Spatial GUI** — отключает Orbit Camera и полностью исключает Spatial GUI при езде на драконе. Инвентарь, рецепты EMI, QuestLog и любые другие интерфейсы открываются в обычном 2D.
- **Swivel + Interactic Renewed** — исправляет наведение и подбор выброшенных предметов одним нажатием ПКМ при использовании Orbit Camera.
- **Swivel + Spell Engine (RPG Series)** — пока клавиша навыка удерживается, непрерывно разворачивает модель персонажа в сторону прицела Orbit Camera и передаёт это направление серверу. WASD не разворачивает модель в сторону движения: можно идти назад или вбок, продолжая смотреть в прицел. Фиксация прекращается при отпускании клавиши или перезарядке навыка. Обычные удары мечом также предварительно выравниваются по прицелу Orbit Camera.
- **Swivel + езда на лошади** — во время ударов, натягивания/выстрела из лука, использования арбалета/трезубца и заклинаний Spell Engine / RPG Series всадник целится независимо от лошади. Лошадь сохраняет прежний курс, а стандартная синхронизация поворота пассажира временно отключается; после завершения действия обычная посадка восстанавливается. Хитбокс Better Combat также использует направление камеры. Horseman необязателен.
- **Interactic Renewed 0.2.3 + Punchy! 3.2b** — запускает анимацию взаимодействия основной рукой Punchy только при нажатии ПКМ, когда прицел наведён на выброшенный предмет. Автоматический подбор при ходьбе больше не запускает анимацию. Нажатие считается занятым до физического отпускания ПКМ, но быстрое отпускание и повторное нажатие считается новым действием. Для еды и напитков запускается встроенный клип Punchy `interact` без защиты от замены: соответствующее событие `use` отменяется только для нажатия подбора, а следующий клик может сразу запустить обычную анимацию поедания или питья.
- **Veil 4.3.2 + Spatial GUI** — защищает стек OpenGL debug-групп от лишнего pop во время отрисовки 3D-интерфейса.
- **Dynamic Surroundings 0.4.9 + Ecliptic Seasons 0.15.6.2** — подключает полноценный сезонный провайдер на базе публичного API Ecliptic Seasons: сезон и фазу, локализованное название, сезонную температуру в каждой позиции, тип осадков и активный дождь/снег. Без Ecliptic Seasons исходный выбор провайдера Dynamic Surroundings сохраняется. Также скрывает кнопки `Configure Sounds` и `Attributions`, не отключая звуковые функции.
- **Luki's Crazy Chambers 1.0.3 + Lithostitched 1.8.1** — восстанавливает отсутствующие пулы `melee_spawner` и `spawner/breeze_spawner`, а в `minecraft:south` добавляет взвешенный `minecraft:empty_pool_element`. Пул перестаёт быть пустым для Lithostitched, но заглушка по-прежнему не присоединяет новую комнату. Существующие шаблоны камер и спавнеров сохраняются.
- **Quark 4.1-491 + Zeta 1.1-41** — приводит категорию спавна в записях Zeta к реальной категории регистрации сущности. Исправляет появление Stoneling, Toretoise и Foxhound в списке монстров, хотя сами сущности зарегистрированы как существа.
- **EMF 3.3.17 + Sodium 0.8.15** — исправляет сигнатуру поиска `tryOf` с фактическим типом результата `VertexBufferWriter` и направляет резервный поиск метода записи в `sodium$push`. Благодаря этому мост Sodium Vertex Writer активируется без изменения классов Sodium.
- **LNE Wizards 1.3.1 + Loot & Explore + Elemental Wizards** — исправляет три условных рецепта улучшения посохов Terra, Aqua и Wind. NeoForge сначала проверяет наличие всех нужных модов и только потом загружает рецепты с их предметами; если зависимостей нет, рецепты пропускаются без ошибок.
- **Integrated API 1.9.1** — нормализует старые названия маркеров карты в верхнем регистре, например `BANNER_YELLOW`, в правильные идентификаторы реестра `banner_yellow` до поиска типа маркера.
- **Sable 2.0.6** — скрывает кнопку `Sub-Level Settings...` в главном меню настроек, не отключая Sable и функциональность подуровней.
- **Diegesis + Deck the Fir + Hands-On + EMF** — сохраняет модели и текстуры игроков EMF и синхронизирует CEM-анимации с активными позами тела Diegesis.

### Совместимость Book of Dragons / FAUNA Engine во время полёта

Когда игрок сидит верхом на существе Book of Dragons / FAUNA Engine — как на земле, так и во время полёта — Mod Compat принудительно возвращает `false` из внутренней проверки Swivel `SwivelRuntime.wanted(Minecraft)`. После этого собственный метод `updateState()` в Swivel деактивирует экземпляр `OrbitCamera`. Сохранённая настройка `SwivelConfig.enabled` не меняется. После схода с дракона исходная настройка снова начинает действовать, и Orbit Camera автоматически может включиться.

Пока игрок верхом, Spatial GUI полностью пропускается: проверка перехвата возвращает `false` для любого экрана, а не только для инвентаря. Поэтому ванильный инвентарь, страницы рецептов EMI, QuestLog и интерфейсы любых других модов остаются в стандартном 2D-интерфейсе. Если экран был открыт в 3D до посадки, Spatial GUI возвращает его к обычной отрисовке и отключает анимацию закрытия на время езды. Сохранённые настройки Spatial GUI не меняются; после схода его обычная работа восстанавливается. Book of Dragons и FAUNA Engine остаются необязательными зависимостями: Mod Compat определяет езду по иерархии классов FAUNA, без прямой зависимости от её API. Посадка, сход и срабатывание перехватов записываются в `latest.log`.

### Анимация подбора Interactic Renewed / Punchy

Анимация теперь запускается не от общего серверного пакета подбора, а от локального ввода. В начале обработки ПКМ Mod Compat выполняет тот же raycast Interactic; клип запускается только тогда, когда луч действительно попадает в выброшенный предмет. Поэтому автоматический подбор при приближении к предмету больше не воспроизводит анимацию руки.

Сам подбор по-прежнему выполняет Interactic: он отправляет исходный серверный запрос и обрабатывает результат. Удержание ПКМ блокируется до отпускания кнопки, чтобы один и тот же зажатый ввод не превращался в использование еды. Отпускание отслеживается непосредственно в обработчике мыши, поэтому быстрое повторное нажатие не блокируется остаточным состоянием предыдущего клика.

Для еды и напитков Mod Compat напрямую запускает встроенный клип Punchy `interact`. Только совпадающее событие `use` от клика подбора отменяется, чтобы этот клик не запускал поедание. Сам клип имеет обычный приоритет действия `CLIP_ACTION`, не защищает себя от замены и плавно смешивается. Поэтому следующий отдельный клик ПКМ сразу может начать стандартную анимацию поедания или питья. Для остальных предметов сохраняется штатный синтетический ввод Punchy основной рукой. Punchy остаётся необязательной зависимостью.

### Наведение заклинаний Swivel / Spell Engine (RPG Series)

Spell Engine обновляет цель во время выполнения навыков с зарядкой, поддержкой и обычным временем применения. Mod Compat направляет поиск цели по Orbit Camera и непрерывно разворачивает модель игрока по текущему направлению камеры, пока удерживается клавиша навыка. Поворот синхронизируется с сервером на каждом клиентском тике. WASD не разворачивает модель от прицела: можно двигаться назад и вбок, продолжая смотреть в перекрестие. Фиксация заканчивается при отпускании клавиши или переходе навыка в перезарядку. Обычная атака по существу также предварительно разворачивает игрока по Orbit Camera, поэтому удар мечом использует направление прицела. Интеграция использует общую систему Spell Engine и не требует отдельных хуков для классов RPG Series. Swivel и Spell Engine остаются необязательными зависимостями.

### Swivel: боковая атака верхом

При начале боевого действия верхом на `AbstractHorse` Mod Compat сохраняет текущие yaw/pitch лошади и отделяет направление прицела всадника от курса транспорта. Временный поворот Orbit Camera не передаётся лошади; после того как `AbstractHorse.positionRider` копирует body yaw лошади в пассажира, Mod Compat возвращает всаднику собственные body/head yaw. Обычные удары, использование лука/арбалета/трезубца, заклинания Spell Engine и активные навыки RPG Series используют одно состояние; короткое окно после отпускания кнопки сохраняет независимую позу до конца анимации. После завершения окна игрок возвращается к направлению лошади, и стандартное поведение верховой езды восстанавливается. Хитбокс Better Combat использует направление Orbit Camera. Horseman необязателен.


### Обходной путь для Veil / Spatial GUI

Veil 4.3.2 сопоставляет вызовы push/pop игрового профайлера с операциями OpenGL debug-групп. Лишний glPopDebugGroup() вызывает GL_STACK_UNDERFLOW. Mod Compat отслеживает debug-группы Veil на потоке рендеринга и блокирует pop только тогда, когда для него нет соответствующего отслеженного push и Spatial GUI открыт или закрывается.

Это исправление затрагивает только диагностический стек OpenGL: Spatial GUI остаётся включённым, отрисовка подуровней Sable не отключается, блоки не скрываются, физика и симуляция мира продолжают работать.

### Dynamic Surroundings / Ecliptic Seasons: сезонный провайдер

Когда установлен Ecliptic Seasons 0.15.6.2, Mod Compat заменяет выбранный Dynamic Surroundings 0.4.9 провайдер Serene Seasons/Vanilla на реализацию его интерфейса `ISeasonalInformation`, которая обращается напрямую к публичному API Ecliptic Seasons. Передаются текущий сезон и фаза (ранняя, средняя или поздняя), локализованное название, сезонная температура биома в конкретной позиции через `EclipticUtil.getTemperatureFloat`, сезонный тип осадков, а также состояние активного локального дождя/снега и его тип. Поэтому существующие системы погоды и тумана Dynamic Surroundings получают климатические данные Ecliptic Seasons, а не значения Serene Seasons или обычного биома. Совместимость не требует Serene Seasons или его API-моста и не добавляет жёсткой зависимости на этапе компиляции. Если Ecliptic Seasons не установлен, Dynamic Surroundings использует исходный механизм выбора провайдера без изменений.

### Настройки звука Dynamic Surroundings

Dynamic Surroundings 0.4.9 добавляет кнопки `Configure Sounds` и `Attributions` как дочерние элементы нижнего блока меню звука. Mod Compat пропускает добавление только этих двух кнопок. Штатная кнопка «Готово» и звуковые функции Dynamic Surroundings остаются доступными.

### Кнопка настроек подуровней Sable

Sable 2.0.6 добавляет кнопку `Sub-Level Settings...` в главное меню настроек, когда доступен интегрированный сервер. Mod Compat пропускает регистрацию кнопки с ключом перевода `options.sable_menu`. Сам Sable, подуровни и серверные настройки продолжают работать.

### Совместимость анимаций Diegesis / Deck the Fir / Hands-On / EMF

Проверено на **Diegesis 1.0.0-beta.27**, **Deck the Fir 1.0.0**, **Hands-On Furniture 1.4.0**, **Hands-On Delight 1.10.0** и **EMF 3.3.12** в NeoForge 1.21.1.

Когда у Diegesis активна видимая анимация тела игрока, Mod Compat приостанавливает только CEM-анимацию этого игрока в EMF. Когда анимация тела Diegesis завершается, анимация EMF возобновляется. Кастомная модель и текстура игрока EMF остаются доступными.

Для Deck the Fir Mod Compat также изменяет проверку владения моделью игрока в Diegesis: наличие модели игрока EMF больше не заставляет станционную куклу Diegesis уступать управление позой персонажа. Это изменение включается только при наличии Diegesis, Deck the Fir и необходимого API анимаций EMF. Остальные проверки совместимости анимаций Diegesis сохраняются.

Покадровая синхронизация также охватывает видимые анимации тела Diegesis, которые запускают Hands-On Furniture и Hands-On Delight. Исправление работает на клиенте через API EMF для приостановки и возобновления анимаций. Если необходимого API нет, интеграция Diegesis/EMF не включается и не отключает EMF или ресурспак.

## Исправления датапаков и рецептов

- **Miner's Delight 1.4.5** — восстановлены два модификатора добычи без изменения условий, шанса выпадения и бонуса Fortune. Для яиц чешуйниц используется актуальное условие NeoForge для способности инструмента, а добыча сожжённого летучего мыша без ножа теперь выдаёт существующий предмет `minersdelight:smoked_bat_wing`.
- **My Nether's Delight 1.10.4.1** — исправлено имя поля `lootTable` на `table` в модификаторах добычи для сундуков сокровищ бастиона и конюшни хоглинов.

- **Sable Physics Compat 1.3.0 + Sable 2.0.7** — исправлен JSON-тег упругих блоков; все 13 настроек плавучести Aeronautics сохранены. Профили с отсутствующими блоками или тегами пропускаются до регистрации соответствующего содержимого и автоматически применяются, когда оно установлено.
- **Copycats+ 3.0.11 + Sable** — запись физики Catwalk теперь указывает на настоящий блок, лежащий в основе предмета: `copycats:copycat_board`. У него уже есть штатные значения массы и объёма.
- **Jaden's Nether Expansion 2.4.1** — отключены только шесть устаревших рецептов/достижений, ссылающихся на незарегистрированные предметы. Остальной контент Nether Expansion не затрагивается.
- **Ender's Delight 1.3.1** — отключён некорректный дублирующий рецепт нарезки Chorus Pie; рабочий рецепт `cutting/chorus_pie.json` оставлен без изменений.
- **Luki's Crazy Chambers 1.0.3 + Lithostitched 1.8.1** — добавлены два отсутствующих пула, на которые ссылаются jigsaw-блоки. Для 37 заглушек `minecraft:south` используется взвешенный `minecraft:empty_pool_element`: сам пул теперь корректно заполнен, но новая комната не присоединяется, поскольку `name` и `target` заглушек равны `minecraft:empty`.

## Поддерживаемые версии

- BetterGrassify Reforged: 1.8.8 (необязательный)
- Ecliptic Seasons: 0.15.6.2 (необязательный)
- Ecliptic Seasons MultiMod Patch: 0.32.2 (необязательный)
- Minecraft: 1.21.1
- NeoForge: 21.1.x
- Swivel: 1.2.0+mc1.21-1.21.1
- Spell Engine: 1.10.x (NeoForge 1.21.1; RPG Series)
- Interactic Renewed: 0.2.3+1.21.1
- Punchy!: 3.2b (NeoForge 1.21.1)
- Spatial GUI: 1.13.2+1.21.1 (NeoForge)
- Book of Dragons: 1.4.2 (NeoForge 1.21.1)
- FAUNA Engine: 1.3 (NeoForge 1.21.1)
- Veil: 4.3.2 (также поставляется внутри Sable 2.0.6)
- Dynamic Surroundings: 0.4.9 (NeoForge)
- Sable: 2.0.6 (NeoForge)
- Diegesis: 1.0.0-beta.27 (NeoForge)
- Deck the Fir: 1.0.0 (NeoForge)
- Framework: 0.13.11 (NeoForge; используется в проверенной сборке Hands-On)
- Hands-On Furniture: 1.4.0 (NeoForge)
- Hands-On Delight: 1.10.0 (NeoForge)
- Entity Model Features (EMF): 3.3.17 (NeoForge 1.21.1; необходимы методы API `EMFAnimationApi.pauseAllCustomAnimationsForEntity` и `resumeAllCustomAnimationsForEntity`)
- Entity Texture Features (ETF): 7.2.7 (NeoForge 1.21.1; установлен в проверенной сборке с EMF)

## Установка

Помести Mod-Compat-NeoForge-1.21.1-1.0.0.jar в папку mods клиента. Устанавливай только те исходные моды, интеграции с которыми тебе нужны.

## Сборка

Требуется **Java 21**. Открой **PowerShell** в корневой папке репозитория (там, где находится `gradlew.bat`) и выполни:

~~~powershell
./gradlew.bat clean build
~~~

При первом запуске самонастраивающийся BAT-файл автоматически скачает Gradle 9.2.1. Та же команда PowerShell используется для сборки в GitHub Actions на Windows.

Готовый файл: `build/libs/Mod-Compat-NeoForge-1.21.1-1.0.0.jar`

## Лицензия

MIT.
