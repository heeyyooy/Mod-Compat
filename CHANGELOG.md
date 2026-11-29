# Changelog

## 1.2.0

- Replace the ineffective Sable sub-level render suppression with a targeted Veil 4.3.2 debug-group stack guard.
- Track Veil OpenGL debug-group pushes and pops on the render thread.
- Suppress an unmatched debug-group pop only while Spatial GUI is active or closing.
- Preserve Sable sub-level rendering, block entities, physics, world simulation and Spatial GUI functionality.

## 1.1.0

- Add optional Sable + Spatial GUI compatibility for NeoForge 1.21.1.
- Attempt to skip Sable sub-level section, single-block and block-entity render passes while Spatial GUI is active or closing. This workaround did not resolve the reported GL_STACK_UNDERFLOW and was removed in 1.2.0.

## 1.0.0

- Initial release of the modular Mod Compat addon for NeoForge 1.21.1.
- Hide Swivel's Orbit Camera crosshair while Spatial GUI is actively displaying a 3D screen.
- Make Interactic Renewed's dropped-item tooltip and pickup raycast follow the Swivel orbit-camera direction.
- When right-clicking a targeted dropped item, aim the player directly at that item and synchronize the rotation before Interactic sends its pickup request.
- Keep all target mods optional and all compatibility hooks client-side.
- Add a self-bootstrapping Windows Gradle launcher (gradlew.bat clean build).
