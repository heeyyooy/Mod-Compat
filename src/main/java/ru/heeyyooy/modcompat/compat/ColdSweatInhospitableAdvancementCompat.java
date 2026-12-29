package ru.heeyyooy.modcompat.compat;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

/**
 * Identifies Cold Sweat's Inhospitable advancement notifications without
 * disabling or modifying the advancement itself.
 */
public final class ColdSweatInhospitableAdvancementCompat {
    private static final String ADVANCEMENT_NAMESPACE = "cold_sweat";
    private static final String ADVANCEMENT_PATH = "extreme_temps";
    private static final String ADVANCEMENT_TITLE_KEY =
            "advancements.cold_sweat.extreme_temps.title";

    private ColdSweatInhospitableAdvancementCompat() {
    }

    /**
     * Matches the exact advancement ID used by Cold Sweat's extreme_temps.json.
     */
    public static boolean isInhospitable(AdvancementHolder advancement) {
        if (advancement == null) {
            return false;
        }

        var id = advancement.id();
        return ADVANCEMENT_NAMESPACE.equals(id.getNamespace())
                && ADVANCEMENT_PATH.equals(id.getPath());
    }

    /**
     * Finds the advancement title's translation key inside the nested system
     * chat component created by Minecraft's advancement announcement.
     *
     * Matching the translation key instead of localized text works in every
     * language and does not suppress unrelated chat messages containing the
     * word "Inhospitable".
     */
    public static boolean containsInhospitableTitle(Component component) {
        return containsInhospitableTitle(component, 0);
    }

    private static boolean containsInhospitableTitle(Component component, int depth) {
        if (component == null || depth > 32) {
            return false;
        }

        if (component.getContents() instanceof TranslatableContents translatable) {
            if (ADVANCEMENT_TITLE_KEY.equals(translatable.getKey())) {
                return true;
            }

            for (Object argument : translatable.getArgs()) {
                if (argument instanceof Component nested
                        && containsInhospitableTitle(nested, depth + 1)) {
                    return true;
                }
            }
        }

        for (Component sibling : component.getSiblings()) {
            if (containsInhospitableTitle(sibling, depth + 1)) {
                return true;
            }
        }

        return false;
    }
}
