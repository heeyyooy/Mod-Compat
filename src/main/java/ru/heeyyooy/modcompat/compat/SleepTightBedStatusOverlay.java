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
 * Replaces Sleep Tight's bed icon with a compact bed-progress indicator on Ji AFK Cinematic's
 * lower letterbox bar. The original Sleep Tight tooltip is retained and moved to this indicator.
 *
 * Both mods remain optional: their APIs are accessed reflectively and no new dependency is added.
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
    private static volatile int mouseX;
    private static volatile int mouseY;

    private SleepTightBedStatusOverlay() {
    }

    /** Updates the screen-space mouse position before Sleep Tight draws its bed tooltip. */
    public static void updateMousePosition(int x, int y) {
        mouseX = x;
        mouseY = y;
    }

    /**
     * Draws the localized progress label and familiarity bar when the cinematic sleep letterbox
     * is visible. The panel is centered at the bottom, immediately above the chat input.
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
        Component label = Component.translatable(
                "gui.modcompat.bed_progress", status.familiarityPercent() + "%");

        int screenWidth = graphics.guiWidth();
        int screenHeight = graphics.guiHeight();
        int textWidth = font.width(label);
        int textLeft = (screenWidth - textWidth) / 2;

        // Keep the label close to the chat input, but leave a clear gap below the progress line.
        int labelY = screenHeight - 31;
        int barWidth = Math.min(110, Math.max(48, screenWidth - 24));
        int barLeft = (screenWidth - barWidth) / 2;
        int barTop = labelY + 11;
        int barBottom = barTop + 2;
        int barRight = barLeft + barWidth;

        Bounds bounds = new Bounds(
                Math.min(textLeft, barLeft) - 4,
                labelY - 2,
                Math.max(textLeft + textWidth, barRight) + 4,
                barBottom + 3);
        replacementBounds = bounds;

        boolean hovered = bounds.contains(mouseX, mouseY);
        int textColor = hovered ? 0xFFF0F2F5 : 0x80F0F2F5;
        int trackColor = hovered ? 0xAA4A515B : 0x554A515B;
        int progressColor = hovered ? 0xFFE2B85D : 0x88E2B85D;

        graphics.drawString(font, label, textLeft, labelY, textColor, true);
        graphics.fill(barLeft, barTop, barRight, barBottom, trackColor);

        int progressWidth = Math.round(barWidth * status.familiarity());
        if (progressWidth > 0) {
            graphics.fill(barLeft, barTop, barLeft + progressWidth, barBottom, progressColor);
        }

        return true;
    }

    /** True when a replacement panel was drawn earlier in the current screen render. */
    public static boolean hasReplacementBounds() {
        return replacementBounds != null;
    }

    /** Checks whether the mouse is over the replacement status panel. */
    public static boolean isMouseOverReplacement(int x, int y) {
        Bounds bounds = replacementBounds;
        return bounds != null && bounds.contains(x, y);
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
