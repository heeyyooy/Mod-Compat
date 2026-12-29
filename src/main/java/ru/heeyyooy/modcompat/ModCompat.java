package ru.heeyyooy.modcompat;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;
import ru.heeyyooy.modcompat.compat.AfkFishingCinematicState;
import ru.heeyyooy.modcompat.compat.DragonFlightState;
import ru.heeyyooy.modcompat.compat.InteracticAutoPickupSceneCompat;
import ru.heeyyooy.modcompat.compat.InteracticPickupInputBridge;
import ru.heeyyooy.modcompat.compat.MountedCombatStatePayload;
import ru.heeyyooy.modcompat.compat.PunchyPickupBridge;
import ru.heeyyooy.modcompat.compat.RpgSeriesEmfAnimationCompat;
import ru.heeyyooy.modcompat.compat.SwivelAimBridge;

@Mod(value = ModCompat.MOD_ID, dist = Dist.CLIENT)
public final class ModCompat {
    public static final String MOD_ID = "modcompat";
    private static final Logger LOGGER = LogUtils.getLogger();

    public ModCompat(IEventBus modEventBus) {
        LOGGER.info("[Mod Compat] Loaded. Swivel: {}, Spell Engine: {}, Interactic: {}, Punchy: {}, Spatial GUI: {}, Book of Dragons: {}, FAUNA Engine: {}",
                ModList.get().isLoaded("swivel"),
                ModList.get().isLoaded("spell_engine"),
                ModList.get().isLoaded("interactic"),
                ModList.get().isLoaded("punchy"),
                ModList.get().isLoaded("spatial_gui"),
                ModList.get().isLoaded("bookofdragons"),
                ModList.get().isLoaded("faunaengine"));

        PunchyPickupBridge.register();
        modEventBus.addListener(MountedCombatStatePayload::register);
        RpgSeriesEmfAnimationCompat.register();

        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Pre event) -> {
            SwivelAimBridge.captureMountedCombatInput();
        });

        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> {
            DragonFlightState.isRidingDragon();
            InteracticPickupInputBridge.tick(Minecraft.getInstance());
            InteracticAutoPickupSceneCompat.tick(AfkFishingCinematicState.isActive());
        });
    }
}
