package dev.caecorthus.sparkdlc.role.killer.ninja;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;

/** The parry timer only; a successful block and expiry spend the shared cooldown, cancellation does not.
 * 只保存格挡计时；挡下攻击和自然到期会启动共享冷却，取消则不会。 */
public final class NinjaParryWindow {
    private int ticks;

    public int ticks() {
        return ticks;
    }

    public boolean active() {
        return ticks > 0;
    }

    public boolean begin(int durationTicks) {
        int next = Math.max(0, durationTicks);
        if (ticks == next) {
            return false;
        }
        ticks = next;
        return true;
    }

    public int decrement() {
        if (ticks > 0) {
            ticks--;
        }
        return ticks;
    }

    public void clear() {
        ticks = 0;
    }

    public void writeNbt(NbtCompound tag) {
        if (active()) {
            tag.putInt("NinjaParryTicks", ticks);
        }
    }

    public void readNbt(NbtCompound tag) {
        ticks = Math.max(0, tag.getInt("NinjaParryTicks"));
    }

    public void writeSync(RegistryByteBuf buf, boolean ownerVisible) {
        buf.writeVarInt(ownerVisible ? ticks : 0);
    }

    public void readSync(RegistryByteBuf buf) {
        ticks = Math.max(0, buf.readVarInt());
    }
}
