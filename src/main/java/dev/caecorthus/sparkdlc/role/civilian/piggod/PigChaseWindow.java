package dev.caecorthus.sparkdlc.role.civilian.piggod;

import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.network.RegistryByteBuf;

/**
 * One player's freeze and chase. The shared skill component owns the deferred cooldown and decides when to sync.
 * 单个玩家的定身与追杀窗口。延后冷却和同步时机由共享技能组件管理。
 */
public final class PigChaseWindow {
    private final PigChaseMusic music = new PigChaseMusic();
    private int freezeTicks;
    private int queuedTicks;
    private int chaseTicks;
    private double freezeX;
    private double freezeY;
    private double freezeZ;
    private boolean ownsPsycho;

    public PigChaseWindow() {
    }

    public boolean hasWindow() {
        return isFreezing() || isQueued() || isChasing();
    }

    /** Owned psycho still needs cleanup after the last tick. / 最后一刻结束后，追杀自身开启的疯魔仍需清理。 */
    public boolean isEmpty() {
        return freezeTicks == 0 && queuedTicks == 0 && chaseTicks == 0 && !ownsPsycho;
    }

    public boolean isFreezing() {
        return freezeTicks > 0;
    }

    public boolean isChasing() {
        return chaseTicks > 0;
    }

    public int effectiveWindowTicks() {
        return freezeTicks + queuedTicks + chaseTicks;
    }

    /** Server-only listeners, never saved or synced. / 仅服务端维护的听众，不保存也不同步。 */
    public PigChaseMusic music() {
        return music;
    }

    /** The runtime stops music and owned psycho first. / 运行时先停止音乐并清理追杀自身开启的疯魔。 */
    public void clear() {
        freezeTicks = 0;
        queuedTicks = 0;
        chaseTicks = 0;
        ownsPsycho = false;
    }

    /** Keeps the shared component's snapshot API. / 保留共享组件的快照接口。 */
    public WitchPlayerComponent.PigChaseState snapshot() {
        return new WitchPlayerComponent.PigChaseState(
                freezeTicks, queuedTicks, chaseTicks, freezeX, freezeY, freezeZ, ownsPsycho);
    }

    public void apply(WitchPlayerComponent.PigChaseState state) {
        freezeTicks = state.freezeTicks();
        queuedTicks = state.queuedTicks();
        chaseTicks = state.chaseTicks();
        freezeX = state.freezeX();
        freezeY = state.freezeY();
        freezeZ = state.freezeZ();
        ownsPsycho = state.ownsPsycho();
    }

    /** The queued duration and position are saved only during a freeze. / 仅在定身期间保存待启动时长与定身坐标。 */
    public void writeNbt(NbtCompound tag) {
        if (isFreezing()) {
            tag.putInt("PigChaseFreezeTicks", freezeTicks);
            tag.putInt("PigChaseQueuedTicks", queuedTicks);
            tag.putDouble("PigChaseFreezeX", freezeX);
            tag.putDouble("PigChaseFreezeY", freezeY);
            tag.putDouble("PigChaseFreezeZ", freezeZ);
        }
        if (isChasing()) {
            tag.putInt("PigChaseTicks", chaseTicks);
            tag.putBoolean("PigChaseOwnsPsycho", ownsPsycho);
        }
    }

    public void readNbt(NbtCompound tag) {
        freezeTicks = tag.contains("PigChaseFreezeTicks", NbtElement.NUMBER_TYPE)
                ? Math.max(0, tag.getInt("PigChaseFreezeTicks"))
                : 0;
        queuedTicks = tag.contains("PigChaseQueuedTicks", NbtElement.NUMBER_TYPE)
                ? Math.max(0, tag.getInt("PigChaseQueuedTicks"))
                : 0;
        chaseTicks = tag.contains("PigChaseTicks", NbtElement.NUMBER_TYPE)
                ? Math.max(0, tag.getInt("PigChaseTicks"))
                : 0;
        freezeX = tag.contains("PigChaseFreezeX", NbtElement.NUMBER_TYPE) ? tag.getDouble("PigChaseFreezeX") : 0.0D;
        freezeY = tag.contains("PigChaseFreezeY", NbtElement.NUMBER_TYPE) ? tag.getDouble("PigChaseFreezeY") : 0.0D;
        freezeZ = tag.contains("PigChaseFreezeZ", NbtElement.NUMBER_TYPE) ? tag.getDouble("PigChaseFreezeZ") : 0.0D;
        ownsPsycho = isChasing() && tag.getBoolean("PigChaseOwnsPsycho");
    }

    /** Three VarInts even for observers; only the owner sees the timers. / 旁观者也占三个 VarInt，仅本人可见计时。 */
    public void writeSync(RegistryByteBuf buf, boolean ownerVisible) {
        buf.writeVarInt(ownerVisible ? freezeTicks : 0);
        buf.writeVarInt(ownerVisible ? queuedTicks : 0);
        buf.writeVarInt(ownerVisible ? chaseTicks : 0);
    }

    public void readSync(RegistryByteBuf buf) {
        freezeTicks = Math.max(0, buf.readVarInt());
        queuedTicks = Math.max(0, buf.readVarInt());
        chaseTicks = Math.max(0, buf.readVarInt());
        ownsPsycho = false;
    }

    void begin(int freezeTicks, int chaseTicks, double x, double y, double z) {
        this.freezeTicks = Math.max(0, freezeTicks);
        queuedTicks = Math.max(0, chaseTicks);
        this.chaseTicks = 0;
        freezeX = x;
        freezeY = y;
        freezeZ = z;
        ownsPsycho = false;
    }

    double freezeX() {
        return freezeX;
    }

    double freezeY() {
        return freezeY;
    }

    double freezeZ() {
        return freezeZ;
    }

    int decrementFreezeTicks() {
        return --freezeTicks;
    }

    boolean isQueued() {
        return queuedTicks > 0;
    }

    int startQueuedChase() {
        chaseTicks = queuedTicks;
        queuedTicks = 0;
        return chaseTicks;
    }

    void cancelChase() {
        chaseTicks = 0;
    }

    int decrementChaseTicks() {
        return --chaseTicks;
    }

    boolean ownsPsycho() {
        return ownsPsycho;
    }

    void setOwnsPsycho(boolean ownsPsycho) {
        this.ownsPsycho = ownsPsycho;
    }
}
