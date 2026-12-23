package dev.caecorthus.sparkdlc.component;

import dev.caecorthus.sparkdlc.skill.WitchForcedSkillState;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.util.Identifier;

final class WitchPlayerNbtCodec {
    private WitchPlayerNbtCodec() {
    }

    static void write(WitchPlayerComponent component, NbtCompound tag) {
        if (component.activeSkillId != null) {
            tag.putString("ActiveSkill", component.activeSkillId.toString());
        }
        WitchForcedSkillState.writeToNbt(tag, component.forcedSkillId);
        if (component.cooldownTicks > 0) {
            tag.putInt("CooldownTicks", component.cooldownTicks);
        }
        if (component.manaEnabled) {
            tag.putBoolean("ManaEnabled", true);
            tag.putInt("Mana", component.mana);
            if (component.manaRegenerationTicks > 0) {
                tag.putInt("ManaRegenerationTicks", component.manaRegenerationTicks);
            }
        }
        // All segments share the original flat tag. / 各段沿用同一个扁平标签。
        component.sword.writeNbt(tag);
        component.apprentice.writeNbt(tag);
        if (component.deferredCooldownTicks > 0) {
            tag.putInt("DeferredCooldownTicks", component.deferredCooldownTicks);
        }
        component.chase.writeNbt(tag);
        component.deathRay.writeNbt(tag);
        component.getSaintState().writeNbt(tag);
        component.parry.writeNbt(tag);
    }

    static void read(WitchPlayerComponent component, NbtCompound tag) {
        component.activeSkillId = tag.contains("ActiveSkill", NbtElement.STRING_TYPE)
                ? Identifier.tryParse(tag.getString("ActiveSkill"))
                : null;
        component.forcedSkillId = WitchForcedSkillState.readFromNbt(tag);
        component.cooldownTicks = tag.contains("CooldownTicks", NbtElement.NUMBER_TYPE)
                ? Math.max(0, tag.getInt("CooldownTicks"))
                : 0;
        component.manaEnabled = tag.getBoolean("ManaEnabled");
        component.mana = component.manaEnabled && tag.contains("Mana", NbtElement.NUMBER_TYPE)
                ? Math.max(0, tag.getInt("Mana"))
                : 0;
        component.manaRegenerationTicks = component.manaEnabled
                && tag.contains("ManaRegenerationTicks", NbtElement.NUMBER_TYPE)
                ? Math.max(0, tag.getInt("ManaRegenerationTicks"))
                : 0;
        component.sword.readNbt(tag);
        component.apprentice.readNbt(tag);
        component.deferredCooldownTicks = tag.contains("DeferredCooldownTicks", NbtElement.NUMBER_TYPE)
                ? Math.max(0, tag.getInt("DeferredCooldownTicks"))
                : 0;
        component.chase.readNbt(tag);
        component.deathRay.readNbt(tag);
        component.getSaintState().readNbt(tag);
        component.parry.readNbt(tag);
    }
}
