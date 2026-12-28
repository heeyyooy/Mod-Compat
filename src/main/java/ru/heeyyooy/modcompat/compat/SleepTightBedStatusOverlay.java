package ru.heeyyooy.modcompat.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * Replaces Sleep Tight's bed icon with a compact bed-status indicator while Ji AFK Cinematic's
 * sleep letterbox is visible. The original Sleep Tight tooltip is retained and moved to this
 * indicator's hit area by SleepTightBedStatusOverlayMixin.
 *
 * Both mods remain optional: their APIs are accessed reflectively and no new compile/runtime
 * dependency is introduced.
 */
public final class SleepTightBedStatusOverlay {
    private static final String JI_LETTERBOX_CLASS =
            "com.ji.afkcinematic.variants.v1_21_1.render.LetterboxRenderer";
    private static final String SLEEP_TIGHT_PLATFORM_CLASS =
            "net.mehvahdjukaar.sleep_tight.STPlatStuff";
    private static final String SLEEP_TIGHT_BED_DATA_CLASS =
            "net.mehvahdjukaar.sleep_tight.core.BedData";

    private static volatile boolean jiLookupAttempted;
    private static Method jiIsVisible;

    private static volatile boolean sleepTightLookupAttempted;
    private static Method getPlayerSleepData;
    private static Method getBedDataIfPresent;
    private static Method getBedLevel;
    private static Method getBedFamiliarity;

    private static volatile Bounds replacementBounds;

    private SleepTightBedStatusOverlay() {
    }

    /**
     * Draws the replacement label and progress bar when the cinematic sleep letterbox is visible.
     *
     * @return true when the original bed icon should be suppressed
     */
    public static boolean renderReplacement(GuiGraphics graphics) {
        if (!isLetterboxVisible()) {
            replacementBounds = null;
            return false;
        }

        BedStatus status = readBedStatus();
        if (status == null) {
            replacementBounds = null;
            return false;
        }

        Minecraft minecraft = Minecraft.getInstance();
        Font font = minecraft.font;
        Component label = Component.translatable("gui.sleep_tight.bed_level", status.level())
                .append(Component.literal(" · "))
                .append(Component.translatable("gui.sleep_tight.familiarity", status.familiarityPercent() + "%"));

        int textWidth = font.width(label);
        int panelWidth = textWidth + 14;
        int panelHeight = 23;
        int screenWidth = graphics.guiWidth();
        int screenHeight = graphics.guiHeight();

        // Ji AFK Cinematic's letterbox bars are exactly 16% of the screen height.
        // Position the status panel just below the top bar, in the visible gameplay area.
        int letterboxHeight = Math.round(screenHeight * 0.16F);
        int left = Math.max(6, screenWidth - panelWidth - 8);
        int top = letterboxHeight + 7;
        int right = Math.min(screenWidth - 6, left + panelWidth);
        int bottom = top + panelHeight;

        graphics.fill(left, top, right, bottom, 0xA80B1018);
        graphics.drawString(font, label, left + 7, top + 4, 0xFFF0F2F5, true);

        int progressLeft = left + 7;
        int progressRight = Math.max(progressLeft + 1, right - 7);
        int progressTop = top + 17;
        int progressBottom = progressTop + 2;
        graphics.fill(progressLeft, progressTop, progressRight, progressBottom, 0xA8414A55);

        int progressWidth = Math.round((progressRight - progressLeft) * status.familiarity());
        if (progressWidth > 0) {
            graphics.fill(progressLeft, progressTop, progressLeft + progressWidth,
                    progressBottom, 0xFFE2B85D);
        }

        replacementBounds = new Bounds(left, top, right, bottom);
        return true;
    }

    /** True when a replacement panel was drawn earlier in the current screen render. */
    public static boolean hasReplacementBounds() {
        return replacementBounds != null;
    }

    /** Checks whether the mouse is over the replacement status panel. */
    public static boolean isMouseOverReplacement(int mouseX, int mouseY) {
        Bounds bounds = replacementBounds;
        return bounds != null && bounds.contains(mouseX, mouseY);
    }

    private static boolean isLetterboxVisible() {
        Method method = jiIsVisible;
        if (method == null) {
            resolveJiMethod();
            method = jiIsVisible;
        }
        if (method == null) {
            return false;
        }

        try {
            return Boolean.TRUE.equals(method.invoke(null));
        } catch (IllegalAccessException | InvocationTargetException exception) {
            return false;
        }
    }

    private static synchronized void resolveJiMethod() {
        if (jiLookupAttempted) {
            return;
        }
        jiLookupAttempted = true;

        try {
            Class<?> letterboxRenderer = Class.forName(JI_LETTERBOX_CLASS, false,
                    SleepTightBedStatusOverlay.class.getClassLoader());
            jiIsVisible = letterboxRenderer.getMethod("isVisible");
        } catch (ReflectiveOperationException | LinkageError ignored) {
            // Ji AFK Cinematic is optional. Keep the unmodified Sleep Tight UI when unavailable.
        }
    }

    private static BedStatus readBedStatus() {
        Minecraft minecraft = Minecraft.getInstance();
        Player player = minecraft.player;
        if (player == null) {
            return null;
        }

        BlockPos sleepingPos = player.getSleepingPos().orElse(null);
        if (sleepingPos == null) {
            return null;
        }

        if (!resolveSleepTightMethods()) {
            return null;
        }

        try {
            Object playerSleepData = getPlayerSleepData.invoke(null, player);
            Level level = player.level();
            Object bedData = getBedDataIfPresent.invoke(null, level, sleepingPos);
            if (playerSleepData == null || bedData == null) {
                return null;
            }

            int bedLevel = ((Number) getBedLevel.invoke(bedData, player)).intValue();
            float familiarity = ((Number) getBedFamiliarity.invoke(playerSleepData, bedData)).floatValue();
            familiarity = Math.max(0.0F, Math.min(1.0F, familiarity));
            int familiarityPercent = Math.round(familiarity * 100.0F);
            return new BedStatus(bedLevel, familiarity, familiarityPercent);
        } catch (IllegalAccessException | InvocationTargetException | ClassCastException exception) {
            return null;
        }
    }

    private static synchronized boolean resolveSleepTightMethods() {
        if (sleepTightLookupAttempted) {
            return getPlayerSleepData != null;
        }
        sleepTightLookupAttempted = true;

        try {
            ClassLoader loader = SleepTightBedStatusOverlay.class.getClassLoader();
            Class<?> platform = Class.forName(SLEEP_TIGHT_PLATFORM_CLASS, false, loader);
            Class<?> bedData = Class.forName(SLEEP_TIGHT_BED_DATA_CLASS, false, loader);
            Class<?> playerSleepData = Class.forName(
                    "net.mehvahdjukaar.sleep_tight.core.PlayerSleepData", false, loader);

            getPlayerSleepData = platform.getMethod("getPlayerSleepData", Player.class);
            getBedDataIfPresent = platform.getMethod("getBedDataIfPresent", Level.class, BlockPos.class);
            getBedLevel = bedData.getMethod("getBedLevel", Player.class);
            getBedFamiliarity = playerSleepData.getMethod("getBedFamiliarity", bedData);
            return true;
        } catch (ReflectiveOperationException | LinkageError ignored) {
            // Sleep Tight is optional; do not alter its UI if its API is unavailable.
            getPlayerSleepData = null;
            return false;
        }
    }

    private record BedStatus(int level, float familiarity, int familiarityPercent) {
    }

    private record Bounds(int left, int top, int right, int bottom) {
        private boolean contains(int x, int y) {
            return x >= left && x < right && y >= top && y < bottom;
        }
    }
}
