package dev.caecorthus.sparkdlc.health.medical;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.health.BodyPart;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * C2S {@code sparkdlc:medical_treat}: with a medical item on the cursor in the inventory, the player clicked body part
 * {@link #part()} ({@link BodyPart#ordinal()}, a VarInt) of the 装备 portrait. It carries no item: the server reads the
 * cursor stack and checks everything again ({@link MedicalSessions#start}). Locked like {@code m16a4_reload} in
 * {@code config/payload-policy/actions.tsv} (denied under safe time, stun, Seeker, rift and daze, as the hand use of
 * the same item is).
 *
 * <p><b>What the client may predict.</b> No S2C packet answers it (the kind of a running session is synced to
 * everyone as {@link MedicalUseComponent}, for the treating pose and the use slowdown; it says nothing of a refusal or
 * of the progress, but its coming and going is what starts and ends the progress the owner's client shows). An instant kind acts at once (or is refused with an
 * action-bar reason). A timed kind runs {@code kind.useTicks()} server ticks from the tick the payload arrives, then
 * applies (checked again; a refusal is said); a medkit makes its first step {@link MedicalRules#MEDKIT_STEP_TICKS}
 * ticks after it arrives and one every {@code MEDKIT_STEP_TICKS} after that, until the treatment is over (nothing left
 * to treat, nothing it can pay for, or the kit used up). A second payload replaces the running session (a timed use
 * starts again from zero), and a payload with a medical item on the cursor also ends, silently, a medical item use the
 * player still runs in the hand; a hand use of a medical item ends the session the same way (one treatment per player). The server cancels the session, spending nothing more, at the end of the first server tick
 * in which any of these holds: the cursor stack is not the same stack instance as when the session started (put down,
 * swapped, merged into a slot, or the screen closed, which returns the cursor item), or it is empty, or its item
 * changed; the player's open screen handler changed; health mode is off; the player is no longer playing and alive in a
 * running round; the player is a spectator; the player left; a lock that cancels an item use (a stun, a daze, a
 * freeze, …; {@link MedicalSessions#interrupt}) hit the player, which the client cannot see; or, for a surgery kit only, the
 * player moved ({@link MedicalUse#interruptSurgery}: farther than {@link MedicalRules#SURGERY_STILL_DISTANCE} from where
 * the surgery started, or a jump), which the server decides. A check that fails at the start (the same as
 * {@link MedicalRules#check}, plus the item cooling down) starts no session. Every change to the cursor stack is sent
 * back at once (a {@code ScreenHandler#sendContentUpdates}).</p>
 *
 * C2S {@code sparkdlc:medical_treat}：玩家在背包中把医疗物品拿在光标上，点击了装备肖像的身体部位 {@link #part()}
 * （{@link BodyPart#ordinal()}，VarInt）。它不携带物品：服务端读取光标物品堆并重新判定一切（{@link MedicalSessions#start}）。在
 * {@code config/payload-policy/actions.tsv} 中与 {@code m16a4_reload} 同样锁定（安全时间、眩晕、搜寻者、裂隙与饕餮眩晕下拒绝，
 * 与同一物品的手持使用一致）。
 *
 * <p><b>客户端可以预测什么。</b>没有 S2C 数据包回应它（进行中会话的种类会以 {@link MedicalUseComponent} 同步给所有人，用于治疗姿势与
 * 使用减速；它不表示拒绝，也不表示进度，但本人客户端显示的进度正是随它的出现与消失而开始与结束）。即时种类立即生效（或在动作栏说明拒绝原因）。计时种类自数据包到达的那一刻起
 * 经过 {@code kind.useTicks()} 个服务端刻后生效（重新判定；拒绝会说明）；急救包在到达后 {@link MedicalRules#MEDKIT_STEP_TICKS} 刻
 * 做第一步，之后每 {@code MEDKIT_STEP_TICKS} 刻一步，直到治疗结束（无可治疗、付不起任何治疗或急救包用尽）。第二个数据包会替换进行中
 * 的会话（计时使用从零重新开始）；光标上有医疗物品的数据包还会静默结束玩家手中仍在进行的医疗物品使用，手持使用医疗物品同样会结束
 * 会话（每名玩家同时只有一次治疗）。在任一下列条件成立的第一个服务端刻结束时，服务端取消会话，不再消耗任何东西：光标物品堆与会话开始
 * 时不是同一个实例（被放下、交换、并入槽位，或界面被关闭——关闭会归还光标物品），或已为空，或其物品变了；玩家打开的界面处理器变了；
 * 血量模式关闭；玩家不再在进行中的对局里在局且存活；玩家是旁观者；玩家离开；取消物品使用的锁定（眩晕、饕餮眩晕、定身……；
 * {@link MedicalSessions#interrupt}）作用于玩家，客户端看不到这一点；或者仅对手术包而言，玩家移动了
 * （{@link MedicalUse#interruptSurgery}：离手术开始处超过 {@link MedicalRules#SURGERY_STILL_DISTANCE}，或跳跃），由服务端判定。
 * 开始时判定失败（与 {@link MedicalRules#check} 相同，
 * 另加物品冷却中）则不开始会话。光标物品堆的每次变化都会立即发回（{@code ScreenHandler#sendContentUpdates}）。</p>
 */
public record MedicalTreatC2SPayload(int part) implements CustomPayload {
    public static final Id<MedicalTreatC2SPayload> ID = new Id<>(SparkDLC.id("medical_treat"));
    public static final PacketCodec<RegistryByteBuf, MedicalTreatC2SPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT, MedicalTreatC2SPayload::part,
            MedicalTreatC2SPayload::new);

    /** The payload for {@code part}. / {@code part} 的数据包。 */
    public static MedicalTreatC2SPayload of(BodyPart part) {
        return new MedicalTreatC2SPayload(part.ordinal());
    }

    /** The clicked part, or null for an ordinal out of range. / 被点击的部位；序号越界时为 null。 */
    public @Nullable BodyPart bodyPart() {
        BodyPart[] parts = BodyPart.values();
        return part >= 0 && part < parts.length ? parts[part] : null;
    }

    /** The server receiver. / 服务端接收器。 */
    public static void receive(MedicalTreatC2SPayload payload, ServerPlayerEntity player) {
        BodyPart part = payload.bodyPart();
        if (part != null) {
            MedicalSessions.start(player, part);
        }
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
