# Mod Compat

Client-side compatibility addon for **Minecraft 1.21.1 / NeoForge 21.1.x**.

## Integrations

- **Swivel + Spatial GUI** — hides the Orbit Camera crosshair in 3D interfaces.
- **Book of Dragons 1.4.2 + FAUNA Engine 1.3 + Swivel + Spatial GUI** — disables Orbit Camera and bypasses Spatial GUI for every screen while riding a FAUNA mount. Inventories, EMI recipe pages, QuestLog and other mod screens all stay in normal 2D.
- **Swivel + Interactic Renewed** — fixes aiming and one-click pickup of dropped items with Orbit Camera.
- **Swivel + Spell Engine (RPG Series)** — while a spell key is held, continuously turns the player model and sends the current Orbit Camera aim to the server. Movement keys remain usable in any direction without turning the model away; the lock ends on key release or spell cooldown. Normal sword attacks also align to the Orbit Camera immediately before the hit.
- **Interactic Renewed 0.2.3 + Punchy! 3.2b** — plays Punchy's normal first-person main-hand use/interaction animation after the server confirms an item pickup, including Interactic right-click pickup and automatic pickup.
- **Veil 4.3.2 + Spatial GUI** — guards against unmatched OpenGL debug-group pops during 3D screen rendering.
- **Dynamic Surroundings 0.4.9** — hides the `Configure Sounds` and `Attributions` buttons from the vanilla Music & Sounds settings screen without disabling the mod or changing its sound features.
- **Sable 2.0.6** — hides the `Sub-Level Settings...` button from the vanilla Options screen without disabling Sable or its sub-level functionality.
- **Diegesis + Deck the Fir + Hands-On + EMF** — keeps EMF player models and textures while coordinating per-player CEM animations with active Diegesis body poses.
- **BetterGrassify 1.8.8 + Snappy Blocks 0.0.82** — keeps Snappy's full grass-block mining and break animations while preventing BetterGrassify's side texture from flickering. BetterGrassify uses the real neighbouring block states for its grass-side sprite calculation; Snappy's exposed-face rendering and animation remain enabled.

### Book of Dragons / FAUNA Engine flight compatibility

Whenever the local player is riding a Book of Dragons / FAUNA Engine `FaunaBase` mount — both while standing on the ground and while flying — Mod Compat forces Swivel's internal `SwivelRuntime.wanted(Minecraft)` check to return false. Swivel's own `updateState()` then deactivates its `OrbitCamera` instance. The saved `SwivelConfig.enabled` setting is not changed; after dismount, the original setting takes effect again and Orbit Camera can reactivate normally.

While the player is mounted, Spatial GUI is bypassed globally: its screen-hook check returns false for every screen, not just inventories. This keeps vanilla inventories, EMI recipe pages, QuestLog and interfaces from any other mod in the normal 2D GUI. The renderer also lets an already-open screen return to vanilla rendering and suppresses Spatial GUI's close animation while mounted. Spatial GUI's saved settings are not changed; its normal behavior resumes after dismount. Both dragon mods are optional; Mod Compat identifies FAUNA mounts by their class hierarchy without linking against FAUNA classes. Mount/dismount and suppression diagnostics are written to `latest.log`.

### Interactic Renewed / Punchy pickup animation

Interactic handles item pickup through its own server request and a vanilla `swingHand()` call. That vanilla swing is not the interaction input Punchy uses for its use animation. Mod Compat watches Minecraft's server-confirmed item-pickup packet and calls `PunchyApi.use(true)` only when the collector is the local player. Punchy treats this as a main-hand use-key press, so the interaction/use animation plays rather than the attack swing. The currently held item's normal Punchy main-hand use clip is therefore played only after a successful pickup; failed attempts and items collected by other players do not trigger it. This also covers automatic pickup while walking over items. Punchy remains optional, and its API is resolved reflectively.

### Swivel / Spell Engine (RPG Series) spell targeting

Spell Engine refreshes its current target while timed, charged and channeled skills are active. Mod Compat makes each target refresh use the Orbit Camera direction, then continuously rotates the local player model and synchronizes the camera yaw/pitch with the server while the corresponding spell key is held. WASD movement does not turn the model away from the crosshair, including backward and sideways movement. The lock ends when the key is released or the spell enters cooldown. Normal entity attacks are also aligned to the Orbit Camera immediately before the hit, so sword swings use the crosshair direction. The integration uses the shared Spell Engine target pipeline and does not require class-specific RPG Series hooks; Swivel and Spell Engine remain optional.

### BetterGrassify / Snappy Blocks mining compatibility

BetterGrassify chooses the grass-block side sprite by inspecting neighbouring block states. While Snappy Blocks animates a moving copy, its temporary world view reports air around that copy so newly exposed faces can render. That temporary air was also being seen by BetterGrassify's sprite-selection code, causing the side grass overlay to flicker or change. When both mods are loaded, Mod Compat gives only BetterGrassify's grass-side calculation the real neighbouring block states. Snappy's temporary view still controls face exposure and culling, and its complete mining pulse, block-break animation, particles and crack overlay remain enabled. Both mods remain optional.

### Veil / Spatial GUI workaround

Veil 4.3.2 mirrors Minecraft's render-profiler push/pop calls to OpenGL debug-group operations. An unmatched glPopDebugGroup() produces GL_STACK_UNDERFLOW. Mod Compat tracks Veil debug groups on the GL render thread and suppresses a pop only when no matching tracked push exists while Spatial GUI is active or closing.

This is a diagnostics-only workaround: it does not disable Spatial GUI, change Sable's sub-level rendering, hide blocks, or pause physics and world simulation.

### Dynamic Surroundings sound settings

Dynamic Surroundings 0.4.9 adds its `Configure Sounds` and `Attributions` buttons as children of the sound screen's footer layout. Mod Compat skips adding only those two buttons. The vanilla `Done` button and Dynamic Surroundings' sound features remain available.

### Sable sub-level settings button

Sable 2.0.6 adds a `Sub-Level Settings...` button to the vanilla Options screen when an integrated server is available. Mod Compat skips registering the button identified by Sable's `options.sable_menu` translation key. Sable itself, sub-levels, and server settings remain enabled.

### Diegesis / Deck the Fir / Hands-On / EMF player animation compatibility

Tested with **Diegesis 1.0.0-beta.27**, **Deck the Fir 1.0.0**, **Hands-On Furniture 1.4.0**, **Hands-On Delight 1.10.0**, and **EMF 3.3.12** on NeoForge 1.21.1.

When Diegesis has a visible player-body animation, Mod Compat pauses only that player's EMF CEM animation and resumes it when the Diegesis body animation is no longer active. EMF's custom player model and texture remain available.

For Deck the Fir, Mod Compat also adjusts Diegesis' EMF player-model ownership check so that EMF's player model detection does not make the Diegesis station puppet give up control of the player's pose. This adjustment is enabled only when Diegesis, Deck the Fir, and the required EMF animation API are all present; Diegesis' other animation-compatibility checks are preserved.

The frame-level synchronization also covers visible Diegesis body animations triggered by Hands-On Furniture and Hands-On Delight. The integration is client-side and uses EMF's pause/resume API. If the required API is unavailable, the Diegesis/EMF integration remains inactive rather than disabling EMF or the resource pack.

## Supported versions

- Minecraft: 1.21.1
- NeoForge: 21.1.x
- Swivel: 1.2.0+mc1.21-1.21.1
- Spell Engine: 1.10.x (NeoForge 1.21.1; RPG Series)
- Interactic Renewed: 0.2.3+1.21.1
- Punchy!: 3.2b (NeoForge 1.21.1)
- Spatial GUI: 1.13.2+1.21.1 (NeoForge)
- Book of Dragons: 1.4.2 (NeoForge 1.21.1)
- FAUNA Engine: 1.3 (NeoForge 1.21.1)
- Veil: 4.3.2 (also bundled inside Sable 2.0.6)
- Dynamic Surroundings: 0.4.9 (NeoForge)
- Sable: 2.0.6 (NeoForge)
- Diegesis: 1.0.0-beta.27 (NeoForge)
- Deck the Fir: 1.0.0 (NeoForge)
- Framework: 0.13.11 (NeoForge; present in the tested Hands-On setup)
- Hands-On Furniture: 1.4.0 (NeoForge)
- Hands-On Delight: 1.10.0 (NeoForge)
- Entity Model Features (EMF): 3.3.12 (NeoForge 1.21.1; must expose `EMFAnimationApi.pauseAllCustomAnimationsForEntity` and `resumeAllCustomAnimationsForEntity`)
- Entity Texture Features (ETF): 7.2.7 (NeoForge 1.21.1; present in the tested EMF setup)
- BetterGrassify: 1.8.8 (NeoForge 1.21.1)
- Snappy Blocks: 0.0.82 (NeoForge 1.21.1)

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

- **Swivel + Spatial GUI** — скрывает прицел Orbit Camera в 3D-интерфейсах.
- **Book of Dragons 1.4.2 + FAUNA Engine 1.3 + Swivel + Spatial GUI** — отключает Orbit Camera и полностью исключает Spatial GUI при езде на драконе. Инвентарь, рецепты EMI, QuestLog и любые другие интерфейсы открываются в обычном 2D.
- **Swivel + Interactic Renewed** — исправляет наведение и подбор выброшенных предметов одним нажатием ПКМ при использовании Orbit Camera.
- **Swivel + Spell Engine (RPG Series)** — пока клавиша навыка удерживается, непрерывно разворачивает модель персонажа в сторону прицела Orbit Camera и передаёт это направление серверу. WASD не разворачивает модель в сторону движения: можно идти назад или вбок, продолжая смотреть в прицел. Фиксация прекращается при отпускании клавиши или перезарядке навыка. Обычные удары мечом также предварительно выравниваются по прицелу Orbit Camera.
- **Interactic Renewed 0.2.3 + Punchy! 3.2b** — запускает штатную анимацию взаимодействия основной рукой Punchy (как при нажатии ПКМ на кнопку) после подтверждённого сервером подбора: как при подборе через ПКМ, так и при автоматическом подборе.
- **Veil 4.3.2 + Spatial GUI** — защищает стек OpenGL debug-групп от лишнего pop во время отрисовки 3D-интерфейса.
- **Dynamic Surroundings 0.4.9** — скрывает кнопки `Configure Sounds` и `Attributions` в меню «Музыка и звуки», не отключая сам мод и его звуковые функции.
- **Sable 2.0.6** — скрывает кнопку `Sub-Level Settings...` в главном меню настроек, не отключая Sable и функциональность подуровней.
- **Diegesis + Deck the Fir + Hands-On + EMF** — сохраняет модели и текстуры игроков EMF и синхронизирует CEM-анимации с активными позами тела Diegesis.
- **BetterGrassify 1.8.8 + Snappy Blocks 0.0.82** — сохраняет полную анимацию добычи и разрушения дёрна от Snappy Blocks, устраняя мерцание боковой текстуры BetterGrassify. Для выбора боковой текстуры BetterGrassify получает реальные состояния соседних блоков; анимация и отрисовка открывающихся граней Snappy Blocks остаются включёнными.

### Совместимость Book of Dragons / FAUNA Engine во время полёта

Когда игрок сидит верхом на существе Book of Dragons / FAUNA Engine — как на земле, так и во время полёта — Mod Compat принудительно возвращает `false` из внутренней проверки Swivel `SwivelRuntime.wanted(Minecraft)`. После этого собственный метод `updateState()` в Swivel деактивирует экземпляр `OrbitCamera`. Сохранённая настройка `SwivelConfig.enabled` не меняется. После схода с дракона исходная настройка снова начинает действовать, и Orbit Camera автоматически может включиться.

Пока игрок верхом, Spatial GUI полностью пропускается: проверка перехвата возвращает `false` для любого экрана, а не только для инвентаря. Поэтому ванильный инвентарь, страницы рецептов EMI, QuestLog и интерфейсы любых других модов остаются в стандартном 2D-интерфейсе. Если экран был открыт в 3D до посадки, Spatial GUI возвращает его к обычной отрисовке и отключает анимацию закрытия на время езды. Сохранённые настройки Spatial GUI не меняются; после схода его обычная работа восстанавливается. Book of Dragons и FAUNA Engine остаются необязательными зависимостями: Mod Compat определяет езду по иерархии классов FAUNA, без прямой зависимости от её API. Посадка, сход и срабатывание перехватов записываются в `latest.log`.

### Анимация подбора Interactic Renewed / Punchy

Interactic выполняет подбор через собственный серверный запрос и вызов ванильного `swingHand()`. Он не запускает нужную анимацию взаимодействия Punchy. Mod Compat отслеживает пакет подтверждённого сервером подбора и вызывает `PunchyApi.use(true)` только тогда, когда предмет подобрал локальный игрок. Punchy воспринимает это как нажатие ПКМ основной рукой и воспроизводит анимацию взаимодействия — такую же по типу, как при нажатии на кнопку, а не боевой удар. Неудачные попытки и подбор предметов другими игроками анимацию не запускают. Исправление также работает при автоматическом подборе во время ходьбы. Punchy остаётся необязательной зависимостью, а его API вызывается через reflection.

### Наведение заклинаний Swivel / Spell Engine (RPG Series)

Spell Engine обновляет цель во время выполнения навыков с зарядкой, поддержкой и обычным временем применения. Mod Compat направляет поиск цели по Orbit Camera и непрерывно разворачивает модель игрока по текущему направлению камеры, пока удерживается клавиша навыка. Поворот синхронизируется с сервером на каждом клиентском тике. WASD не разворачивает модель от прицела: можно двигаться назад и вбок, продолжая смотреть в перекрестие. Фиксация заканчивается при отпускании клавиши или переходе навыка в перезарядку. Обычная атака по существу также предварительно разворачивает игрока по Orbit Camera, поэтому удар мечом использует направление прицела. Интеграция использует общую систему Spell Engine и не требует отдельных хуков для классов RPG Series. Swivel и Spell Engine остаются необязательными зависимостями.

### Совместимость BetterGrassify / Snappy Blocks при добыче

BetterGrassify выбирает текстуру боковой грани дёрна, проверяя состояния соседних блоков. Во время анимации Snappy Blocks временное представление мира сообщает, что вокруг движущейся копии находится воздух, чтобы открывшиеся грани могли отрисовываться. Эти временные состояния ошибочно использовались и при выборе текстуры BetterGrassify, из-за чего боковое травяное наложение мерцало или менялось. При наличии обоих модов Mod Compat передаёт реальные состояния соседних блоков только в расчёт боковой текстуры BetterGrassify. Временное представление Snappy Blocks по-прежнему управляет открытыми гранями и их отсечением. Полная анимация импульса добычи, разрушения блока, частицы и текстура трещин Snappy Blocks сохраняются. Оба мода остаются необязательными.

### Обходной путь для Veil / Spatial GUI

Veil 4.3.2 сопоставляет вызовы push/pop игрового профайлера с операциями OpenGL debug-групп. Лишний glPopDebugGroup() вызывает GL_STACK_UNDERFLOW. Mod Compat отслеживает debug-группы Veil на потоке рендеринга и блокирует pop только тогда, когда для него нет соответствующего отслеженного push и Spatial GUI открыт или закрывается.

Это исправление затрагивает только диагностический стек OpenGL: Spatial GUI остаётся включённым, отрисовка подуровней Sable не отключается, блоки не скрываются, физика и симуляция мира продолжают работать.

### Настройки звука Dynamic Surroundings

Dynamic Surroundings 0.4.9 добавляет кнопки `Configure Sounds` и `Attributions` как дочерние элементы нижнего блока меню звука. Mod Compat пропускает добавление только этих двух кнопок. Штатная кнопка «Готово» и звуковые функции Dynamic Surroundings остаются доступными.

### Кнопка настроек подуровней Sable

Sable 2.0.6 добавляет кнопку `Sub-Level Settings...` в главное меню настроек, когда доступен интегрированный сервер. Mod Compat пропускает регистрацию кнопки с ключом перевода `options.sable_menu`. Сам Sable, подуровни и серверные настройки продолжают работать.

### Совместимость анимаций Diegesis / Deck the Fir / Hands-On / EMF

Проверено на **Diegesis 1.0.0-beta.27**, **Deck the Fir 1.0.0**, **Hands-On Furniture 1.4.0**, **Hands-On Delight 1.10.0** и **EMF 3.3.12** в NeoForge 1.21.1.

Когда у Diegesis активна видимая анимация тела игрока, Mod Compat приостанавливает только CEM-анимацию этого игрока в EMF. Когда анимация тела Diegesis завершается, анимация EMF возобновляется. Кастомная модель и текстура игрока EMF остаются доступными.

Для Deck the Fir Mod Compat также изменяет проверку владения моделью игрока в Diegesis: наличие модели игрока EMF больше не заставляет станционную куклу Diegesis уступать управление позой персонажа. Это изменение включается только при наличии Diegesis, Deck the Fir и необходимого API анимаций EMF. Остальные проверки совместимости анимаций Diegesis сохраняются.

Покадровая синхронизация также охватывает видимые анимации тела Diegesis, которые запускают Hands-On Furniture и Hands-On Delight. Исправление работает на клиенте через API EMF для приостановки и возобновления анимаций. Если необходимого API нет, интеграция Diegesis/EMF не включается и не отключает EMF или ресурспак.

## Поддерживаемые версии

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
- Entity Model Features (EMF): 3.3.12 (NeoForge 1.21.1; необходимы методы API `EMFAnimationApi.pauseAllCustomAnimationsForEntity` и `resumeAllCustomAnimationsForEntity`)
- Entity Texture Features (ETF): 7.2.7 (NeoForge 1.21.1; установлен в проверенной сборке с EMF)
- BetterGrassify: 1.8.8 (NeoForge 1.21.1)
- Snappy Blocks: 0.0.82 (NeoForge 1.21.1)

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
