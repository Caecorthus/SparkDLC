package dev.caecorthus.sparkdlc.item.blade;

import net.minecraft.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The weapons of the blade mechanic, registered at start-up by the feature each belongs to and asked in registration
 * order; the first profile that matches a stack is its profile. Both sides.
 * 刀刃机制的全部武器，由各自所属的功能在启动时登记，并按登记顺序询问；第一个匹配物品堆的配置即其配置。两端通用。
 */
public final class BladeProfiles {
    private static final List<BladeProfile> PROFILES = new CopyOnWriteArrayList<>();

    private BladeProfiles() {
    }

    public static void register(BladeProfile profile) {
        PROFILES.add(Objects.requireNonNull(profile, "profile"));
    }

    /** The profile of {@code stack}, or null when it is no blade. / {@code stack} 的配置；不是刀刃武器时为 null。 */
    public static @Nullable BladeProfile of(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        for (BladeProfile profile : PROFILES) {
            if (profile.matches(stack)) {
                return profile;
            }
        }
        return null;
    }
}
