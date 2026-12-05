package dev.caecorthus.sparkdlc.health.medical;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;

/**
 * Stable CCA contract {@code sparkdlc:medical_use} (NEVER_COPY, never saved): the kind of the medical use this player
 * runs from the inventory ({@link MedicalSessions}), null when none runs. A use in the hand is not here: it is the
 * vanilla item use, which every client already knows. An inventory use is no item use (the item is on the cursor), so
 * without this nobody but the server would know of it; with it the other clients show the treating pose and the
 * owner's client slows its player as for an item use ({@link MedicalUse}).
 *
 * <p>The server is the authority: {@link MedicalSessions} sets the kind when a session starts and clears it on every
 * path a session ends by, in the same tick. As a second line the component looks each server tick whether its session
 * still exists and clears itself when it does not, so a kind can never outlive its session.</p>
 *
 * <p>Sync: one VarInt, 0 for none or {@code kind.ordinal() + 1}, to the owner and to every player tracking them, sent
 * when it changes (and to a player who starts tracking). A client never changes it by itself.</p>
 *
 * <p><b>The surgery watch</b> (server only, never synced or saved; owner 2026-12-02: moving interrupts a surgery). Each
 * server tick the component looks whether its player is applying a surgery kit by either route
 * ({@link MedicalUse#surgery}). The first tick it sees one it remembers the player's position; on every later tick of
 * that surgery, a position farther from it than {@link MedicalRules#SURGERY_STILL_DISTANCE} ends the surgery
 * ({@link MedicalUse#interruptSurgery}). With no surgery the position is forgotten, so the next one starts from where
 * the player then stands. A player's position on the server is what their client last reported or what the server
 * itself set (a teleport, a vehicle), so a player standing still measures exactly zero, in a moving train too: Wathe's
 * train stands in the world and only its scenery is drawn moving.</p>
 *
 * 稳定 CCA 契约 {@code sparkdlc:medical_use}（NEVER_COPY，从不存盘）：该玩家在背包中进行的医疗使用（{@link MedicalSessions}）的
 * 种类，没有时为 null。手持的使用不在这里：那是原版的物品使用，所有客户端本来就知道。背包中的使用并不是物品使用（物品在光标上），
 * 没有它就只有服务端知道；有了它，其他客户端显示治疗姿势，本人的客户端像物品使用那样让玩家减速（{@link MedicalUse}）。
 *
 * <p>服务端为权威：{@link MedicalSessions} 在会话开始时设置种类，并在会话结束的每一条路径上于同一刻清除。作为第二道保险，组件在每个
 * 服务端刻检查自己的会话是否仍然存在，不存在就自行清除，因此种类绝不会比会话活得更久。</p>
 *
 * <p>同步：一个 VarInt，0 表示没有，否则为 {@code kind.ordinal() + 1}，发给本人以及所有正在追踪该玩家的玩家，在变化时发送（以及
 * 发给开始追踪的玩家）。客户端从不自行修改它。</p>
 *
 * <p><b>手术监视</b>（仅服务端，从不同步也不存盘；所有者 2026-12-02：移动会打断手术）。组件在每个服务端刻检查其玩家是否正以任一方式
 * 使用手术包（{@link MedicalUse#surgery}）。第一次见到时记住玩家的位置；在这场手术此后的每一刻，位置离它超过
 * {@link MedicalRules#SURGERY_STILL_DISTANCE} 就结束手术（{@link MedicalUse#interruptSurgery}）。没有手术时忘记该位置，因此下一场
 * 手术从玩家届时所站之处算起。服务端上的玩家位置要么是其客户端最近上报的，要么是服务端自己设置的（传送、载具），因此站着不动的玩家
 * 测得的位移恰好为零，在行驶的列车上也一样：Wathe 的列车在世界中静止，只有布景被画成在移动。</p>
 */
public final class MedicalUseComponent implements AutoSyncedComponent, ServerTickingComponent {
    public static final ComponentKey<MedicalUseComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("medical_use"),
            MedicalUseComponent.class
    );

    private static final MedicalKind[] KINDS = MedicalKind.values();

    private final PlayerEntity player;
    private @Nullable MedicalKind sessionKind;
    /**
     * Server only: where the player stood when the surgery they are applying was first seen; null with no surgery.
     * 仅服务端：第一次见到玩家正在进行的手术时其所站的位置；没有手术时为 null。
     */
    private @Nullable Vec3d surgerySpot;

    public MedicalUseComponent(PlayerEntity player) {
        this.player = player;
    }

    /**
     * The kind of the running inventory use, or null. / 进行中的背包使用的种类；没有则为 null。
     */
    public @Nullable MedicalKind sessionKind() {
        return sessionKind;
    }

    /**
     * Server only, for {@link MedicalSessions}: the inventory use that now runs ({@code null}: none); synced when it
     * changed.
     * 仅服务端，供 {@link MedicalSessions} 调用：现在进行中的背包使用（{@code null}：没有）；变化时同步。
     */
    void setSessionKind(@Nullable MedicalKind kind) {
        if (sessionKind == kind) {
            return;
        }
        sessionKind = kind;
        KEY.sync(player);
    }

    @Override
    public void serverTick() {
        if (sessionKind != null
                && !(player instanceof ServerPlayerEntity serverPlayer && MedicalSessions.isRunning(serverPlayer))) {
            setSessionKind(null);
        }
        watchSurgery();
    }

    /** One tick of the surgery watch (class comment). / 手术监视的一刻（见类注释）。 */
    private void watchSurgery() {
        if (!(player instanceof ServerPlayerEntity serverPlayer) || MedicalUse.surgery(serverPlayer) == null) {
            surgerySpot = null;
            return;
        }
        Vec3d position = serverPlayer.getPos();
        if (surgerySpot == null) {
            surgerySpot = position;
        } else if (MedicalRules.movedDuringSurgery(surgerySpot.squaredDistanceTo(position))) {
            surgerySpot = null;
            MedicalUse.interruptSurgery(serverPlayer);
        }
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        buf.writeVarInt(sessionKind == null ? 0 : sessionKind.ordinal() + 1);
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        int index = buf.readVarInt() - 1;
        sessionKind = index >= 0 && index < KINDS.length ? KINDS[index] : null;
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        // Never saved: a session does not survive a relog. / 从不存盘：会话不会在重新登录后保留。
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
    }
}
