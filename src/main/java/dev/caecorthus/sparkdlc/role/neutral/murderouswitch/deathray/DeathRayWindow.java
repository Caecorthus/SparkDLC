package dev.caecorthus.sparkdlc.role.neutral.murderouswitch.deathray;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;

/** Time and shots are independent: the last shot can end the window early. / 时长和次数分别扣减，最后一发可提前结束窗口。 */
public final class DeathRayWindow {
    private int ticks;
    private int charges;

    public int ticks() {
        return ticks;
    }

    public int charges() {
        return charges;
    }

    public boolean active() {
        return ticks > 0 && charges > 0;
    }

    public boolean isEmpty() {
        return ticks == 0 && charges == 0;
    }

    public void begin(int durationTicks, int shots) {
        ticks = Math.max(0, durationTicks);
        charges = ticks > 0 ? Math.max(0, shots) : 0;
    }

    public int decrementTicks() {
        if (ticks > 0) {
            ticks--;
        }
        return ticks;
    }

    public int decrementCharges() {
        if (charges > 0) {
            charges--;
        }
        return charges;
    }

    public void clear() {
        ticks = 0;
        charges = 0;
    }

    public void writeNbt(NbtCompound tag) {
        if (ticks > 0) {
            tag.putInt("DeathRayTicks", ticks);
            tag.putInt("DeathRayCharges", charges);
        }
    }

    public void readNbt(NbtCompound tag) {
        begin(tag.getInt("DeathRayTicks"), tag.getInt("DeathRayCharges"));
    }

    public void writeSync(RegistryByteBuf buf, boolean ownerVisible) {
        buf.writeVarInt(ownerVisible ? ticks : 0);
        buf.writeVarInt(ownerVisible ? charges : 0);
    }

    public void readSync(RegistryByteBuf buf) {
        // Sync mirrors both counters independently; only a save discards charges without time.
        // 同步包分别镜像两个读数；只在读档时丢弃没有剩余时间的次数。
        ticks = Math.max(0, buf.readVarInt());
        charges = Math.max(0, buf.readVarInt());
    }
}
