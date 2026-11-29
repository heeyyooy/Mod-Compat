# Mod Compat

Client-side compatibility addon for **Minecraft 1.21.1 / NeoForge 21.1.x**.

## Integrations

- **Swivel + Spatial GUI** — hides the Orbit Camera crosshair in 3D interfaces.
- **Swivel + Interactic Renewed** — fixes aiming and one-click pickup of dropped items with Orbit Camera.
- **Sable + Spatial GUI** — avoids their conflicting sub-level render passes while a Spatial GUI screen is open or closing.

### Sable / Spatial GUI workaround

When Spatial GUI is active, Mod Compat skips Sable's custom sub-level section, single-block and block-entity render passes. This is a client-side rendering workaround; it does not pause Sable physics or world simulation.

**Visible trade-off:** Sable sub-levels and their attached block entities may temporarily disappear while a Spatial GUI screen is open or its close animation is playing. Ordinary world rendering and the Spatial GUI screen remain enabled.

## Supported versions

- Minecraft: `1.21.1`
- NeoForge: `21.1.x`
- Swivel: `1.2.0+mc1.21-1.21.1`
- Interactic Renewed: `0.2.3+1.21.1`
- Spatial GUI: `1.12.0-hotfix+1.21.1`
- Sable: `2.0.6`

## Installation

Place `Mod-Compat-NeoForge-1.21.1-1.1.0.jar` in your client's `mods` folder. Install only the original mods whose integrations you need.

## Build

Requires **Java 21**. Run on Windows:

```powershell
.\gradlew.bat clean build
```

Output: `build/libs/Mod-Compat-NeoForge-1.21.1-1.1.0.jar`

## License

MIT.

---

# Mod Compat (Русский)

Клиентский аддон совместимости для **Minecraft 1.21.1 / NeoForge 21.1.x**.

## Интеграции

- **Swivel + Spatial GUI** — скрывает прицел Orbit Camera в 3D-интерфейсах.
- **Swivel + Interactic Renewed** — исправляет наведение и подбор выброшенных предметов одним нажатием ПКМ при использовании Orbit Camera.
- **Sable + Spatial GUI** — обходит конфликт их проходов отрисовки подуровней, пока открыт 3D-интерфейс Spatial GUI или проигрывается анимация его закрытия.

### Обходной путь для Sable / Spatial GUI

Пока Spatial GUI активен, Mod Compat пропускает пользовательские проходы Sable для отрисовки секций подуровней, одиночных блоков и block entities. Это клиентский обходной путь на уровне графики: физика Sable и симуляция мира не приостанавливаются.

**Видимый компромисс:** подуровни Sable и привязанные к ним block entities могут временно исчезать, пока открыт интерфейс Spatial GUI или проигрывается анимация закрытия. Обычная отрисовка мира и сам интерфейс Spatial GUI остаются включёнными.

## Поддерживаемые версии

- Minecraft: `1.21.1`
- NeoForge: `21.1.x`
- Swivel: `1.2.0+mc1.21-1.21.1`
- Interactic Renewed: `0.2.3+1.21.1`
- Spatial GUI: `1.12.0-hotfix+1.21.1`
- Sable: `2.0.6`

## Установка

Помести `Mod-Compat-NeoForge-1.21.1-1.1.0.jar` в папку `mods` клиента. Устанавливай только те исходные моды, интеграции с которыми тебе нужны.

## Сборка

Требуется **Java 21**. В Windows выполни:

```powershell
.\gradlew.bat clean build
```

Готовый файл: `build/libs/Mod-Compat-NeoForge-1.21.1-1.1.0.jar`

## Лицензия

MIT.
