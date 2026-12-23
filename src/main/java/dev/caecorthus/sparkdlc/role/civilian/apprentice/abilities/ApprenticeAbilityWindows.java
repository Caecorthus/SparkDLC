package dev.caecorthus.sparkdlc.role.civilian.apprentice.abilities;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.network.RegistryByteBuf;

/**
 * One player's Apprentice Witch windows. The shared player component owns the deferred cooldown and decides when
 * to sync; the cooldown travels with the snapshot only so the tick rules can decide when it should start.
 * 单个玩家的预备魔女技能窗口。共享玩家组件持有延后冷却并决定何时同步；快照携带冷却值仅供计时规则判断何时开始冷却。
 */
public final class ApprenticeAbilityWindows {
    private int mightyForceTicks;
    private int swiftStepTicks;
    private int murderSenseTicks;
    private int healingTicks;
    private int healingPulseTicks;
    private int clairvoyanceSelfTicks;
    private int clairvoyanceOthersTicks;

    public int murderSenseTicks() {
        return murderSenseTicks;
    }

    public int clairvoyanceOthersTicks() {
        return clairvoyanceOthersTicks;
    }

    public int effectiveWindowTicks() {
        return ApprenticeAbilityWindowRules.effectiveWindowTicks(
                mightyForceTicks, swiftStepTicks, murderSenseTicks, healingTicks,
                clairvoyanceSelfTicks, clairvoyanceOthersTicks
        );
    }

    public boolean hasMightyForce() {
        return mightyForceTicks > 0;
    }

    /**
     * Self-glow still needs ticking after the effect ends. Healing pulse progress alone does not.
     * 技能效果结束后，自身发光仍需计时；仅剩治疗脉冲进度时则不需要。
     */
    public boolean hasWindow() {
        return hasMightyForce()
                || swiftStepTicks > 0
                || murderSenseTicks > 0
                || healingTicks > 0
                || clairvoyanceSelfTicks > 0
                || clairvoyanceOthersTicks > 0;
    }

    public boolean isEmpty() {
        return mightyForceTicks == 0
                && swiftStepTicks == 0
                && murderSenseTicks == 0
                && healingTicks == 0
                && healingPulseTicks == 0
                && clairvoyanceSelfTicks == 0
                && clairvoyanceOthersTicks == 0;
    }

    public void clear() {
        mightyForceTicks = 0;
        swiftStepTicks = 0;
        murderSenseTicks = 0;
        healingTicks = 0;
        healingPulseTicks = 0;
        clairvoyanceSelfTicks = 0;
        clairvoyanceOthersTicks = 0;
    }

    public ApprenticeAbilityWindowRules.WindowState snapshot(int deferredCooldownTicks) {
        return new ApprenticeAbilityWindowRules.WindowState(
                mightyForceTicks, swiftStepTicks, murderSenseTicks, healingTicks, healingPulseTicks,
                clairvoyanceSelfTicks, clairvoyanceOthersTicks, deferredCooldownTicks
        );
    }

    public void apply(ApprenticeAbilityWindowRules.WindowState state) {
        mightyForceTicks = state.mightyForceTicks();
        swiftStepTicks = state.swiftStepTicks();
        murderSenseTicks = state.murderSenseTicks();
        healingTicks = state.healingTicks();
        healingPulseTicks = state.healingPulseTicks();
        clairvoyanceSelfTicks = state.clairvoyanceSelfTicks();
        clairvoyanceOthersTicks = state.clairvoyanceOthersTicks();
    }

    public boolean beginMightyForce(int durationTicks) {
        int normalizedDuration = Math.max(0, durationTicks);
        if (mightyForceTicks == normalizedDuration) {
            return false;
        }
        mightyForceTicks = normalizedDuration;
        return true;
    }

    public boolean clearMightyForce() {
        return beginMightyForce(0);
    }

    public boolean beginSwiftStep(int durationTicks) {
        int normalizedDuration = Math.max(0, durationTicks);
        if (swiftStepTicks == normalizedDuration) {
            return false;
        }
        swiftStepTicks = normalizedDuration;
        return true;
    }

    public boolean beginMurderSense(int durationTicks) {
        int normalizedDuration = Math.max(0, durationTicks);
        if (murderSenseTicks == normalizedDuration) {
            return false;
        }
        murderSenseTicks = normalizedDuration;
        return true;
    }

    public boolean beginHealingAura(int durationTicks) {
        int normalizedDuration = Math.max(0, durationTicks);
        if (healingTicks == normalizedDuration && healingPulseTicks == 0) {
            return false;
        }
        healingTicks = normalizedDuration;
        healingPulseTicks = 0;
        return true;
    }

    public boolean beginClairvoyance(int selfTicks, int othersTicks) {
        int normalizedSelfTicks = Math.max(0, selfTicks);
        int normalizedOthersTicks = Math.max(0, othersTicks);
        if (clairvoyanceSelfTicks == normalizedSelfTicks && clairvoyanceOthersTicks == normalizedOthersTicks) {
            return false;
        }
        clairvoyanceSelfTicks = normalizedSelfTicks;
        clairvoyanceOthersTicks = normalizedOthersTicks;
        return true;
    }

    /**
     * The shared player's flat NBT keys include pulse progress only while the aura lasts.
     * 共享玩家组件沿用平铺的 NBT 键，仅在治疗光环持续期间保存脉冲进度。
     */
    public void writeNbt(NbtCompound tag) {
        if (mightyForceTicks > 0) {
            tag.putInt("MightyForceTicks", mightyForceTicks);
        }
        if (swiftStepTicks > 0) {
            tag.putInt("SwiftStepTicks", swiftStepTicks);
        }
        if (murderSenseTicks > 0) {
            tag.putInt("MurderSenseTicks", murderSenseTicks);
        }
        if (healingTicks > 0) {
            tag.putInt("HealingTicks", healingTicks);
            if (healingPulseTicks > 0) {
                tag.putInt("HealingPulseTicks", healingPulseTicks);
            }
        }
        if (clairvoyanceSelfTicks > 0) {
            tag.putInt("ClairvoyanceSelfTicks", clairvoyanceSelfTicks);
        }
        if (clairvoyanceOthersTicks > 0) {
            tag.putInt("ClairvoyanceOthersTicks", clairvoyanceOthersTicks);
        }
    }

    public void readNbt(NbtCompound tag) {
        mightyForceTicks = readTicks(tag, "MightyForceTicks");
        swiftStepTicks = readTicks(tag, "SwiftStepTicks");
        murderSenseTicks = readTicks(tag, "MurderSenseTicks");
        healingTicks = readTicks(tag, "HealingTicks");
        healingPulseTicks = healingTicks > 0 ? readTicks(tag, "HealingPulseTicks") : 0;
        clairvoyanceSelfTicks = readTicks(tag, "ClairvoyanceSelfTicks");
        clairvoyanceOthersTicks = readTicks(tag, "ClairvoyanceOthersTicks");
    }

    /**
     * Six owner-only VarInts immediately precede the shared deferred cooldown. Pulse progress stays server-side.
     * 共享延后冷却之前的六个 VarInt 仅本人可见，治疗脉冲进度只留在服务端。
     */
    public void writeSync(RegistryByteBuf buf, boolean ownerVisible) {
        buf.writeVarInt(ownerVisible ? mightyForceTicks : 0);
        buf.writeVarInt(ownerVisible ? swiftStepTicks : 0);
        buf.writeVarInt(ownerVisible ? murderSenseTicks : 0);
        buf.writeVarInt(ownerVisible ? healingTicks : 0);
        buf.writeVarInt(ownerVisible ? clairvoyanceSelfTicks : 0);
        buf.writeVarInt(ownerVisible ? clairvoyanceOthersTicks : 0);
    }

    public void readSync(RegistryByteBuf buf) {
        mightyForceTicks = Math.max(0, buf.readVarInt());
        swiftStepTicks = Math.max(0, buf.readVarInt());
        murderSenseTicks = Math.max(0, buf.readVarInt());
        healingTicks = Math.max(0, buf.readVarInt());
        healingPulseTicks = 0;
        clairvoyanceSelfTicks = Math.max(0, buf.readVarInt());
        clairvoyanceOthersTicks = Math.max(0, buf.readVarInt());
    }

    private static int readTicks(NbtCompound tag, String key) {
        return tag.contains(key, NbtElement.NUMBER_TYPE) ? Math.max(0, tag.getInt(key)) : 0;
    }
}
