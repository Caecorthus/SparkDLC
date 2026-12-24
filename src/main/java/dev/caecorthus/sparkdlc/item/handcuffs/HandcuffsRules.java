package dev.caecorthus.sparkdlc.item.handcuffs;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.faction.api.PoliceRoles;
import dev.caecorthus.sparkdlc.role.jiahao.insider.InsiderParticipation;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * The numbers and pure decisions of the Handcuffs (手铐, owner 2026-12-16), safe on both sides. Putting cuffs on is an
 * item use and never reads the user's role ({@link #cuffVerdict}); what locks the wearer's hands reads only
 * {@link Handcuffs#isCuffed}. The one place a role is read is {@link #isLawRole}: who is sold the cuffs and who may
 * take them off with an empty hand, both of which belong to the role and not to the item.
 * 手铐（所有者 2026-12-16）的数值与纯判定，两端通用。戴上手铐属于使用物品，从不读取使用者的职业（{@link #cuffVerdict}）；锁住
 * 佩戴者双手的一切只读取 {@link Handcuffs#isCuffed}。唯一读取职业之处是 {@link #isLawRole}：手铐卖给谁、谁能空手取下手铐，这两件事
 * 属于职业而非物品。
 */
public final class HandcuffsRules {
    /** Reach of the cuffs, from the user's eye to the target's body, in blocks (owner 2026-12-16: "3格内"). / 手铐的使用距离：从使用者眼睛到目标身体，单位为格（所有者 2026-12-16）。 */
    public static final double CUFF_RANGE = 3.0D;
    /** Shop entry id of the cuffs in a law role's shop. / 手铐在嘉豪与警职商店中的条目 id。 */
    public static final String SHOP_ENTRY_ID = "sparkdlc_handcuffs";
    /** Base price before Charisma (owner 2026-12-24). / 未计魅力折扣的原价（所有者 2026-12-24）。 */
    public static final int SHOP_PRICE = 125;
    /** A miss, cuffing and taking off share one timer. / 空放、铐住和取下共用一次冷却。 */
    public static final int USE_COOLDOWN_TICKS = 2 * 20;
    public static final int ESCAPE_TICKS = 3 * 20;
    /** Like prying a junction box: repeat every four ticks, allow for network jitter. / 同撬接线箱：每四刻重复一次，容忍网络抖动。 */
    public static final int HOLD_INTERVAL_TICKS = 4;
    public static final int HOLD_TIMEOUT_TICKS = 10;
    public static final int OPENING_COOLDOWN_TICKS = 45 * 20;
    public static final int PURCHASE_COOLDOWN_TICKS = 30 * 20;
    /** {@code SparkFactionApi.canAffectPlayer} action id of putting cuffs on and of taking them off. / 戴上与取下手铐的 canAffectPlayer 行为 id。 */
    public static final Identifier ACTION_ID = SparkDLC.id("handcuffs");

    private HandcuffsRules() {
    }

    public enum CuffVerdict {
        OK,
        /** A refusal that names nothing, so it never tells what the target is. / 不说明原因的拒绝，因此不会透露目标的身份或状态。 */
        UNAVAILABLE,
        OUT_OF_RANGE,
        ALREADY_CUFFED,
        PSYCHO,
        MASKED
    }

    /**
     * One use of the cuffs on a player. The user must be a living participant of an active round, whatever the role;
     * the target a living role holder the user may affect, in reach and in sight, not cuffed yet. Owner 2026-12-16:
     * never a player in psycho mode and never a Dream wearing the Dream mask ("手铐无法对处于疯魔状态的玩家/头戴巨幕面具的
     * 巨幕使用"). The three named refusals are about what every onlooker sees (tied arms, the psycho costume, the
     * mask), so they give nothing away.
     * 对一名玩家使用一次手铐。使用者须为进行中对局里存活的参与者，不论职业；目标须为使用者可以影响的存活职业持有者，在距离与视线
     * 之内，且尚未被铐。所有者 2026-12-16：不能铐处于疯魔状态的玩家，也不能铐戴着巨幕面具的巨幕。三条具名拒绝说的都是旁观者本就
     * 看得见的东西（反绑的双臂、疯魔装束、面具），因此不泄露任何信息。
     */
    public static CuffVerdict cuffVerdict(boolean userReady, boolean targetCanBeAffected,
                                          double eyeToBodySquared, boolean lineOfSight, boolean targetCuffed,
                                          boolean targetInPsychoMode, boolean targetIsMaskedDream) {
        if (!userReady || !targetCanBeAffected) {
            return CuffVerdict.UNAVAILABLE;
        }
        if (eyeToBodySquared > CUFF_RANGE * CUFF_RANGE || !lineOfSight) {
            return CuffVerdict.OUT_OF_RANGE;
        }
        if (targetCuffed) {
            return CuffVerdict.ALREADY_CUFFED;
        }
        if (targetInPsychoMode) {
            return CuffVerdict.PSYCHO;
        }
        if (targetIsMaskedDream) {
            return CuffVerdict.MASKED;
        }
        return CuffVerdict.OK;
    }

    /**
     * 嘉豪/警职 (owner 2026-12-16): every police role and every Team Jiahao role. The one predicate behind the shop
     * row and the empty-hand take-off; it reads the role only, which is synced, so both sides agree (purchases resolve
     * by row index). A role to be left out later is excluded here.
     * 嘉豪/警职（所有者 2026-12-16）：所有警职与所有嘉豪阵营职业。商店条目与空手取下手铐共用的唯一谓词；只读取已同步的职业，因此
     * 两端答案一致（购买按条目下标解析）。日后要排除某个职业，就在这里排除。
     */
    public static boolean isLawRole(@Nullable Role role) {
        return PoliceRoles.contains(role) || InsiderParticipation.isTeamRole(role);
    }

    /**
     * Whether the wearer's own request to select hotbar slot {@code slot} is refused. A request for the slot already
     * selected is not one: a client answers a server-forced selection (the psycho bat, the Serial Killer's pistol, the
     * Barbarian's hand, the Jester's bat) with exactly that packet.
     * 佩戴者自己选择快捷栏槽位 {@code slot} 的请求是否被拒绝。请求当前已选中的槽位不算：客户端正是用这样的数据包回应服务端强制的
     * 选槽（疯魔球棒、连环杀手的手枪、野人的手、小丑的球棒）。
     */
    public static boolean refusesSelect(@Nullable PlayerEntity player, int slot) {
        return player != null && slot != player.getInventory().selectedSlot && Handcuffs.isCuffed(player);
    }

    /**
     * The empty-hand take-off, a role action: a living law-role player whose own hands are free takes the cuffs off a
     * cuffed player in an active round.
     * 空手取下手铐，属于职业动作：进行中的对局里，一名存活且自己双手自由的嘉豪或警职玩家取下被铐玩家的手铐。
     */
    public static boolean mayTakeOff(boolean roundActive, boolean clickerAlive, boolean clickerIsLawRole,
                                     boolean clickerCuffed, boolean targetCuffed) {
        return roundActive && clickerAlive && clickerIsLawRole && !clickerCuffed && targetCuffed;
    }
}
