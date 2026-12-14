# Mod Compat

Client-side compatibility addon for **Minecraft 1.21.1 / NeoForge 21.1.x**.

## Integrations

- **Swivel + Spatial GUI** — hides the Orbit Camera crosshair in 3D interfaces.
- **Swivel + Interactic Renewed** — fixes aiming and one-click pickup of dropped items with Orbit Camera.
- **Veil 4.3.2 + Spatial GUI** — guards against unmatched OpenGL debug-group pops during 3D screen rendering.
- **Dynamic Surroundings 0.4.9** — hides the `Configure Sounds` and `Attributions` buttons from the vanilla Music & Sounds settings screen without disabling the mod or changing its sound features.
- **Sable 2.0.6** — hides the `Sub-Level Settings...` button from the vanilla Options screen without disabling Sable or its sub-level functionality.

### Veil / Spatial GUI workaround

Veil 4.3.2 mirrors Minecraft's render-profiler push/pop calls to OpenGL debug-group operations. An unmatched glPopDebugGroup() produces GL_STACK_UNDERFLOW. Mod Compat tracks Veil debug groups on the GL render thread and suppresses a pop only when no matching tracked push exists while Spatial GUI is active or closing.

This is a diagnostics-only workaround: it does not disable Spatial GUI, change Sable's sub-level rendering, hide blocks, or pause physics and world simulation.

### Dynamic Surroundings sound settings

Dynamic Surroundings 0.4.9 adds its `Configure Sounds` and `Attributions` buttons as children of the sound screen's footer layout. Mod Compat skips adding only those two buttons. The vanilla `Done` button and Dynamic Surroundings' sound features remain available.

### Sable sub-level settings button

Sable 2.0.6 adds a `Sub-Level Settings...` button to the vanilla Options screen when an integrated server is available. Mod Compat skips registering the button identified by Sable's `options.sable_menu` translation key. Sable itself, sub-levels, and server settings remain enabled.

### Diegesis / EMF player animation compatibility

**Diegesis 1.0.0-beta.27 + Deck the Fir 1.0.0 + EMF** — keeps EMF's custom player model and texture, but pauses its per-player CEM animation while Diegesis is actively animating that player's body at a station. This prevents EMF animation from overwriting the pose used by Deck the Fir and other Diegesis-based stations. EMF animations resume when the player leaves the station.

The same frame-level bridge applies to active Diegesis body animations used by Hands-On Furniture and Hands-On Delight. It is client-side and uses EMF's public pause/resume API; if that API is unavailable, the integration stays inactive rather than disabling EMF or the resource pack.

## Supported versions

- Minecraft: 1.21.1
- NeoForge: 21.1.x
- Swivel: 1.2.0+mc1.21-1.21.1
- Interactic Renewed: 0.2.3+1.21.1
- Spatial GUI: 1.12.0-hotfix+1.21.1
- Veil: 4.3.2 (also bundled inside Sable 2.0.6)
- Dynamic Surroundings: 0.4.9 (NeoForge)
- Sable: 2.0.6 (NeoForge)
- Diegesis: 1.0.0-beta.27 (NeoForge)
- Deck the Fir: 1.0.0 (NeoForge)
- Hands-On Furniture: 1.4.0
- Hands-On Delight: 1.10.0
- EMF: a build exposing `EMFAnimationApi.pauseAllCustomAnimationsForEntity` and `resumeAllCustomAnimationsForEntity`

## Installation

Place Mod-Compat-NeoForge-1.21.1-1.0.0.jar in your client's mods folder. Install only the original mods whose integrations you need.

## Build

Requires **Java 21**. Run on Windows:

~~~powershell
gradlew.bat clean build
~~~

Output: build/libs/Mod-Compat-NeoForge-1.21.1-1.0.0.jar

## License

MIT.

---

# Mod Compat (Русский)

Клиентский аддон совместимости для **Minecraft 1.21.1 / NeoForge 21.1.x**.

## Интеграции

- **Swivel + Spatial GUI** — скрывает прицел Orbit Camera в 3D-интерфейсах.
- **Swivel + Interactic Renewed** — исправляет наведение и подбор выброшенных предметов одним нажатием ПКМ при использовании Orbit Camera.
- **Veil 4.3.2 + Spatial GUI** — защищает стек OpenGL debug-групп от лишнего pop во время отрисовки 3D-интерфейса.
- **Dynamic Surroundings 0.4.9** — скрывает кнопки `Configure Sounds` и `Attributions` в меню «Музыка и звуки», не отключая сам мод и его звуковые функции.
- **Sable 2.0.6** — скрывает кнопку `Sub-Level Settings...` в главном меню настроек, не отключая Sable и функциональность подуровней.

### Обходной путь для Veil / Spatial GUI

Veil 4.3.2 сопоставляет вызовы push/pop игрового профайлера с операциями OpenGL debug-групп. Лишний glPopDebugGroup() вызывает GL_STACK_UNDERFLOW. Mod Compat отслеживает debug-группы Veil на потоке рендеринга и блокирует pop только тогда, когда для него нет соответствующего отслеженного push и Spatial GUI открыт или закрывается.

Это исправление затрагивает только диагностический стек OpenGL: Spatial GUI остаётся включённым, отрисовка подуровней Sable не отключается, блоки не скрываются, физика и симуляция мира продолжают работать.

### Настройки звука Dynamic Surroundings

Dynamic Surroundings 0.4.9 добавляет кнопки `Configure Sounds` и `Attributions` как дочерние элементы нижнего блока меню звука. Mod Compat пропускает добавление только этих двух кнопок. Штатная кнопка «Готово» и звуковые функции Dynamic Surroundings остаются доступными.

### Кнопка настроек подуровней Sable

Sable 2.0.6 добавляет кнопку `Sub-Level Settings...` в главное меню настроек, когда доступен интегрированный сервер. Mod Compat пропускает регистрацию кнопки с ключом перевода `options.sable_menu`. Сам Sable, подуровни и серверные настройки продолжают работать.

### Совместимость анимаций игроков Diegesis / EMF

**Diegesis 1.0.0-beta.27 + Deck the Fir 1.0.0 + EMF** — сохраняет кастомную модель и текстуру игрока EMF, но временно приостанавливает CEM-анимацию конкретного игрока, пока Diegesis управляет его позой у станции. Это не позволяет анимации EMF перезаписывать движения персонажа при украшении ёлки Deck the Fir и взаимодействии с другими станциями на Diegesis. После выхода из станции анимации EMF возобновляются.

Та же синхронизация применяется к активным анимациям тела Diegesis, используемым Hands-On Furniture и Hands-On Delight. Исправление работает на клиенте через публичный API EMF для паузы и возобновления анимаций. Если нужного API в установленной версии EMF нет, интеграция просто не включается и не отключает EMF или ресурспак.

## Поддерживаемые версии

- Minecraft: 1.21.1
- NeoForge: 21.1.x
- Swivel: 1.2.0+mc1.21-1.21.1
- Interactic Renewed: 0.2.3+1.21.1
- Spatial GUI: 1.12.0-hotfix+1.21.1
- Veil: 4.3.2 (также поставляется внутри Sable 2.0.6)
- Dynamic Surroundings: 0.4.9 (NeoForge)
- Sable: 2.0.6 (NeoForge)
- Diegesis: 1.0.0-beta.27 (NeoForge)
- Deck the Fir: 1.0.0 (NeoForge)
- Hands-On Furniture: 1.4.0
- Hands-On Delight: 1.10.0
- EMF: сборка с API `EMFAnimationApi.pauseAllCustomAnimationsForEntity` и `resumeAllCustomAnimationsForEntity`

## Установка

Помести Mod-Compat-NeoForge-1.21.1-1.0.0.jar в папку mods клиента. Устанавливай только те исходные моды, интеграции с которыми тебе нужны.

## Сборка

Требуется **Java 21**. В Windows выполни:

~~~powershell
gradlew.bat clean build
~~~

Готовый файл: build/libs/Mod-Compat-NeoForge-1.21.1-1.0.0.jar

## Лицензия

MIT.
