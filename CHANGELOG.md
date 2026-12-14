# Changelog

## 1.0.0

- Initial release of the modular Mod Compat addon for NeoForge 1.21.1.
- Hide Swivel's Orbit Camera crosshair while Spatial GUI is actively displaying a 3D screen.
- Make Interactic Renewed's dropped-item tooltip and pickup raycast follow the Swivel orbit-camera direction.
- When right-clicking a targeted dropped item, aim the player directly at that item and synchronize the rotation before Interactic sends its pickup request.
- Guard Veil 4.3.2's OpenGL debug-group stack against unmatched pops while Spatial GUI is active or closing, preventing the reported GL_STACK_UNDERFLOW without changing Sable rendering or physics.
- Hide Dynamic Surroundings 0.4.9's Configure Sounds and Attributions buttons from the Music & Sounds screen while keeping its Done button and sound features intact.
- Hide Sable 2.0.6's Sub-Level Settings button while keeping Sable and sub-level functionality enabled.
- Synchronize Diegesis player-body animations with EMF by pausing the player's CEM animation only while a station animation is active, then resuming it afterward. This keeps Deck the Fir's puppet animation working with EMF player models.
- Keep all target mods optional and all compatibility hooks client-side.
- Add a self-bootstrapping Windows Gradle launcher (gradlew.bat clean build).
