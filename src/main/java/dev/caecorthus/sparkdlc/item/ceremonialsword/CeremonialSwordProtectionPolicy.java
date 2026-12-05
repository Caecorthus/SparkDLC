package dev.caecorthus.sparkdlc.item.ceremonialsword;

import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Only the accepted sword death bypasses target protection; this is not an attacker eligibility gate.
 * 仅已获准的仪礼剑死因穿透目标保护；此策略不替代攻击者资格判定。
 */
public final class CeremonialSwordProtectionPolicy {
    private static final Identifier DEATH_REASON = Identifier.of("sparkdlc", "ceremonial_blade");

    private CeremonialSwordProtectionPolicy() {
    }

    public static boolean pierces(@Nullable Identifier deathReason) {
        return DEATH_REASON.equals(deathReason);
    }

    public static boolean cancelsDeath(boolean protectionTriggered, @Nullable Identifier deathReason) {
        return protectionTriggered && !pierces(deathReason);
    }
}
