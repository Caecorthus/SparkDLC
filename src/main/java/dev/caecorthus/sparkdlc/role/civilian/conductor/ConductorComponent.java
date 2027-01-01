package dev.caecorthus.sparkdlc.role.civilian.conductor;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.component.OwnerReadyTickComponent;
import net.minecraft.entity.player.PlayerEntity;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;

/**
 * Stable CCA contract {@code sparkdlc:conductor_player} (NEVER_COPY): the absolute world tick at which the Conductor's
 * door control is ready again, synced only to its owner (whose HUD counts it down against the client world clock). NBT
 * keeps it across a mid-round relog. Assignment starts the opening cooldown for a Conductor; other assignments and
 * Wathe's {@code ResetPlayer} clear it. The forced-cooldown
 * store {@code sparkdlc:conductor_door_control} only ever raises it. The running control itself is world state
 * ({@link ConductorDoorControlComponent}).
 * 稳定 CCA 契约 {@code sparkdlc:conductor_player}（NEVER_COPY）：列车长车门控制再次就绪的绝对世界刻，只同步给本人（本人 HUD
 * 依据客户端世界时钟倒数）。NBT 使其在局中重新登录后保留；分配列车长时设定开局冷却，分配其他身份或 Wathe 的
 * {@code ResetPlayer} 会清空它。强制冷却存储
 * {@code sparkdlc:conductor_door_control} 只会把它推后。进行中的控制本身是世界状态（{@link ConductorDoorControlComponent}）。
 */
public final class ConductorComponent extends OwnerReadyTickComponent {
    public static final ComponentKey<ConductorComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("conductor_player"), ConductorComponent.class);
    static final String READY_TICK = "DoorControlReadyTick";

    public ConductorComponent(PlayerEntity player) {
        super(player, KEY, READY_TICK);
    }

    public long readyTick() {
        return deadline();
    }

    /** Ticks until the skill is ready at world time {@code now}; 0 when ready. / 在世界时间 now 时距就绪的刻数，就绪为 0。 */
    public int cooldownRemaining(long now) {
        return remainingTicks(now);
    }

    /** Server only: moves the ready tick and syncs a change. / 仅服务端：设置就绪刻，有变化时同步。 */
    public void setReadyTick(long tick) {
        setDeadline(tick);
    }
}
