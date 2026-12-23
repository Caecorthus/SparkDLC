package dev.caecorthus.sparkdlc.role.witch.grandwitch;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.network.RegistryByteBuf;

/**
 * Task progress for the permanent sword and the old temporary window that still loads from saves.
 * 永久仪式剑的任务进度，以及仍会从旧存档载入的临时窗口。
 */
public final class CeremonialSwordState {
    private int tasks;
    private int ticks;
    private int slot = -1;

    public int tasks() {
        return tasks;
    }

    public boolean unlocked() {
        return GrandWitchRules.isCeremonialSwordUnlocked(tasks);
    }

    public boolean recordTask() {
        int next = GrandWitchRules.clampCeremonialSwordTaskProgress(tasks + 1);
        if (tasks == next) {
            return false;
        }
        tasks = next;
        return true;
    }

    public int ticks() {
        return ticks;
    }

    public int slot() {
        return slot;
    }

    public boolean isEmpty() {
        return tasks == 0 && ticks == 0 && slot < 0;
    }

    /** Retiring the old window must not relock the reward. / 清理旧窗口不能重新锁定奖励。 */
    public boolean clearWindow() {
        boolean changed = ticks != 0 || slot >= 0;
        ticks = 0;
        slot = -1;
        return changed;
    }

    public void clear() {
        clearWindow();
        tasks = 0;
    }

    public void writeNbt(NbtCompound tag) {
        if (ticks > 0) {
            tag.putInt("CeremonialSwordTicks", ticks);
            tag.putInt("CeremonialSwordSlot", slot);
        }
        if (tasks > 0) {
            tag.putInt("GrandWitchCeremonialSwordTasks", tasks);
        }
    }

    public void readNbt(NbtCompound tag) {
        ticks = Math.max(0, tag.getInt("CeremonialSwordTicks"));
        slot = ticks > 0 && tag.contains("CeremonialSwordSlot", NbtElement.NUMBER_TYPE)
                ? Math.max(0, tag.getInt("CeremonialSwordSlot")) : -1;
        tasks = GrandWitchRules.clampCeremonialSwordTaskProgress(tag.getInt("GrandWitchCeremonialSwordTasks"));
    }

    public void writeSync(RegistryByteBuf buf, boolean visible) {
        buf.writeVarInt(visible ? ticks : 0);
        buf.writeVarInt(visible ? tasks : 0);
    }

    public void readSync(RegistryByteBuf buf) {
        ticks = Math.max(0, buf.readVarInt());
        if (ticks == 0) {
            slot = -1;
        }
        tasks = GrandWitchRules.clampCeremonialSwordTaskProgress(buf.readVarInt());
    }
}
