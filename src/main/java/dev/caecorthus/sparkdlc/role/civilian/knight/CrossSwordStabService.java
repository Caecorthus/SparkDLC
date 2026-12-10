package dev.caecorthus.sparkdlc.role.civilian.knight;

import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.health.BodyPoolCoverage;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.item.blade.BladeProfile;
import dev.caecorthus.sparkdlc.item.blade.BladeProfiles;
import dev.caecorthus.sparkdlc.item.blade.BladeRules;
import dev.caecorthus.sparkdlc.item.blade.BladeStance;
import dev.caecorthus.sparkdlc.item.blade.BladeStrike;
import net.minecraft.item.Item;
import dev.caecorthus.sparkdlc.net.CrossSwordStabC2SPayload;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.civilian.knight.duel.KnightDuelWorldComponent;
import dev.caecorthus.sparkdlc.util.RoundParticipants;
import dev.caecorthus.sparkdlc.util.ServerDisconnectCleanup;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheSounds;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Hand;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Server authority for the cross sword stab ({@code sparkdlc:cross_sword_stab}). The client only names the entity it
 * aimed at; this class requires a fresh server-side release of a real raise, then re-checks the round, the holder, the
 * held sword, the duel, the target and Wathe's knife distance tolerance before the kill. Payload handlers and the release
 * record run on the server thread only.
 * 十字剑刺击（{@code sparkdlc:cross_sword_stab}）的服务端权威。客户端只报告瞄准的实体；本类要求一次新鲜的、服务端
 * 亲眼见到的举剑松手，再重新校验对局、持有者、手持十字剑、决斗、目标与 Wathe 小刀的距离容差，然后才击杀。数据包处理与松手
 * 记录只在服务端线程运行。
 *
 * <p>Only a duel blow (owner 2026-12-02, "只在双方决斗有效"; the rules are {@link CrossSwordRules}): the stab, and
 * the plain click as a hit on the body-health pool, land only between the two duelists of the active duel
 * ({@link #isDuelBlow}), in either direction and whoever of the two holds the sword. That reads the duel, never the
 * holder's role and never a seat of the duel (owner 2026-12-01, "凡是单独作为物品永远不绑定角色"), so a duel target
 * who holds a sword stabs the Knight with it. A duel blow has no cooldown, answers no trait weapon lock and cannot be
 * parried. Any other blow harms nobody and costs nothing: the stab is refused, and the click is the knife's shove
 * where the pool does not cover the victim and nothing at all where it does ({@link #mayPunch}). The duel itself, its
 * start and its seal stay the Knight's skill.</p>
 *
 * <p>只有决斗一击（所有者 2026-12-02，“只在双方决斗有效”；规则见 {@link CrossSwordRules}）：刺击，以及作为部位血量池受击的
 * 普通左键，只在当前决斗的两名决斗者之间落下（{@link #isDuelBlow}），方向不限，两人中谁持剑都一样。这里读取的是决斗，从不读取
 * 持有者的职业，也不读取决斗中的席位（所有者 2026-12-01，“凡是单独作为物品永远不绑定角色”），因此持剑的决斗目标可以用它刺向
 * 骑士。决斗一击没有冷却，不受词条武器封锁，也不可被格挡。其余的一击不伤害任何人，也不付出任何代价：刺击被拒绝；左键在血量池
 * 不覆盖受害者时是小刀的推击，覆盖时则什么都不发生（{@link #mayPunch}）。决斗本身、它的开始与封印仍是骑士的技能。</p>
 *
 * <p>Body-health mode ({@code item.blade}, owner 2026-11-30): the Cross Sword is a blade ({@link #PROFILE}). Holding
 * it in use for {@link CrossSwordItem#MIN_HOLD_TICKS} raises the stance, for any living holder, in a duel or not; the
 * holder's client then sends the same {@code sparkdlc:cross_sword_stab} from the stance with the attack key instead
 * of from the release, so for a holder who may raise a stance a stab is accepted from the stance
 * ({@code BladeStrike.accepts}) instead of a fresh release. Outside a duel blow the raised sword finds no target: the
 * press is the pure miss of a blade with nobody in reach, and nothing is sent. The duel, faction and Last Escape
 * gates are the same in both modes. A stab at a target the pool covers deals 12
 * ({@code BladeRules.CROSS_SWORD_STAB_DAMAGE}) on the part it strikes, through armour, and Wathe's kill call runs
 * only when that leaves the pool lethal. The plain click is 0.5 and, at a player the pool covers, is let through
 * only as a duel blow ({@link #mayPunch}). The sword has no cooldown and nothing to spend. With health mode off
 * the click is the knife's shove it always was.</p>
 *
 * <p>部位血量模式（{@code item.blade}，所有者 2026-11-30）：十字剑是一把刀刃（{@link #PROFILE}）。持续使用达到
 * {@link CrossSwordItem#MIN_HOLD_TICKS} 即举起架势，任何存活的持有者都可以，无论是否在决斗中；随后持有者的客户端改为在架势中
 * 用攻击键发送同一个 {@code sparkdlc:cross_sword_stab}，而不是在松手时发送，因此对可以举起架势的持有者，一刺凭架势
 * （{@code BladeStrike.accepts}）而非一次新鲜的松手被接受。不构成决斗一击时，举起的剑找不到目标：这次按下就是刀刃在距离内没有人
 * 时的纯粹挥空，不发送任何东西。决斗、阵营与脱险的门槛在两种模式下相同。刺向血量池覆盖的目标的一刺对其击中的部位经护甲造成 12
 * （{@code BladeRules.CROSS_SWORD_STAB_DAMAGE}），只有当血量池因此致死时才执行 Wathe 的击杀调用。普通左键为 0.5，打向血量池
 * 覆盖的玩家时只作为决斗一击放行（{@link #mayPunch}）。十字剑没有冷却，也没有可消耗的东西。血量模式关闭时左键仍是一直以来的
 * 小刀推击。</p>
 */
public final class CrossSwordStabService {
    /**
     * The Cross Sword as a blade; its numbers are in {@code BladeRules} (owner's damage sheet, 2026-11-30).
     * 作为刀刃的十字剑；数值见 {@code BladeRules}（所有者伤害表，2026-11-30）。
     */
    public static final BladeProfile PROFILE = BladeProfile
            .of(stack -> stack.getItem() instanceof CrossSwordItem, GameConstants.DeathReasons.KNIFE)
            .stabDamage(BladeRules.CROSS_SWORD_STAB_DAMAGE)
            .reach(CrossSwordItem.STAB_RANGE)
            .stanceTicks(BladeRules.STANCE_TICKS)
            .sharpenedAfter((holder, stack) -> CrossSwordItem.MIN_HOLD_TICKS)
            .build();

    /**
     * Same 3-block reach as the client pick ({@link CrossSwordItem#STAB_RANGE}) and Wathe's knife receiver; the server
     * position may lag the client's ray.
     * 与客户端选靶（{@link CrossSwordItem#STAB_RANGE}）及 Wathe 小刀接收端相同的 3 格距离；服务端位置可能落后于客户端射线。
     */
    public static final double STAB_TOLERANCE = CrossSwordItem.STAB_RANGE;
    /**
     * The client holds {@link CrossSwordItem#MIN_HOLD_TICKS}; the server's use and release packets may straddle two
     * fewer tick boundaries (same slack as the Swordfish).
     * 客户端需举满 {@link CrossSwordItem#MIN_HOLD_TICKS}；服务端收到的使用与松手包可能少跨过两次 tick 边界（与剑鱼相同的余量）。
     */
    public static final int SERVER_MIN_HOLD_TICKS = CrossSwordItem.MIN_HOLD_TICKS - 2;
    /** The stab payload must follow the release within this many ticks. / 刺击包须在松手后这么多 tick 内到达。 */
    public static final long RELEASE_VALID_TICKS = 5L;

    private static final Map<UUID, Release> RELEASES = new HashMap<>();
    private static boolean registered;

    private CrossSwordStabService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        PayloadTypeRegistry.playC2S().register(CrossSwordStabC2SPayload.ID, CrossSwordStabC2SPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(CrossSwordStabC2SPayload.ID,
                (payload, context) -> stab(context.player(), payload.targetEntityId()));
        ServerDisconnectCleanup.register((player, server) -> RELEASES.remove(player.getUuid()));
        // The sword's blade profile (body-health mode); a list entry, no event listener, so nothing moves.
        // 十字剑的刀刃配置（部位血量模式）；只是登记一项，不注册事件监听器，因此没有任何东西改变位置。
        BladeProfiles.register(PROFILE);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> RELEASES.clear());
    }

    /**
     * Both sides: whether a blow of {@code striker} on {@code victim} is a duel blow ({@link CrossSwordRules#isDuelBlow}),
     * read from the synced duel state; no role and no seat.
     * 两端通用：{@code striker} 对 {@code victim} 的一击是否为决斗一击（{@link CrossSwordRules#isDuelBlow}），读取同步的决斗状态；
     * 不读取职业，也不读取席位。
     */
    public static boolean isDuelBlow(PlayerEntity striker, PlayerEntity victim) {
        KnightDuelWorldComponent duel = KnightDuelWorldComponent.KEY.get(striker.getWorld());
        return CrossSwordRules.isDuelBlow(duel.isDuelist(striker.getUuid()), duel.isDuelist(victim.getUuid()),
                striker == victim);
    }

    /**
     * Both sides: Wathe's {@code AllowPlayerPunching} answer for a Cross Sword in {@code attacker}'s main hand
     * (registered in {@code SparkDlcItems}): whether its left click may hit {@code victim}
     * ({@link CrossSwordRules#clickLands}). Where the body pool covers the victim the click is a 0.5 blow that can
     * kill with Wathe's KNIFE reason, so it is allowed, like the stab, only as a duel blow. Everywhere else the
     * sword keeps the knife's punching contract for every holder: health mode off, a victim outside the round, and
     * Wathe's per-tick self-call ({@code attacker == victim}) that grants the knife's shove knockback. The client
     * asks the same question of the synced health mode and duel, so it predicts no hit the server refuses.
     * 两端通用：Wathe 的 {@code AllowPlayerPunching} 对 {@code attacker} 主手十字剑的回答（在 {@code SparkDlcItems} 中注册）：
     * 其左键能否打中 {@code victim}（{@link CrossSwordRules#clickLands}）。部位血量池覆盖受害者时，左键是一次 0.5 的伤害，可以
     * Wathe 的 KNIFE 死因致死，因此与刺击一样只作为决斗一击放行。其余情况下十字剑对每名持有者都保持与小刀一致的攻击规则：血量
     * 模式关闭、受害者不在对局中，以及 Wathe 每刻以 {@code attacker == victim} 发起、决定小刀推击击退的自询问。客户端依据同步的
     * 血量模式与决斗状态回答同一个问题，因此不会预测出服务端会拒绝的命中。
     */
    public static boolean mayPunch(PlayerEntity attacker, PlayerEntity victim) {
        // The server asks the attack core's gate of the pool; the client asks the pool's coverage, which reads only
        // synced state (the switch, the coverage rules, Wathe's liveness). / 服务端询问攻击核心的血量池关口；客户端询问
        // 血量池的覆盖，它只读取同步状态（开关、覆盖规则、Wathe 的存活判定）。
        boolean poolCoversVictim = victim instanceof ServerPlayerEntity target
                ? Attacks.landsOnPool(target)
                : BodyPoolCoverage.covers(victim);
        return CrossSwordRules.clickLands(attacker == victim, poolCoversVictim, isDuelBlow(attacker, victim));
    }

    /**
     * Called from the server-side {@link CrossSwordItem#onStoppedUsing}; vanilla processes the release action before
     * the client's stab payload on the same connection. Only a main-hand raise that the server itself saw counts.
     * 由服务端的 {@link CrossSwordItem#onStoppedUsing} 调用；同一连接上原版先处理松手动作，再处理客户端的刺击包。
     * 只有服务端亲眼见到的主手举剑才算数。
     */
    static void recordRelease(ServerPlayerEntity player, ItemStack stack, int heldTicks) {
        RELEASES.remove(player.getUuid());
        if (player.getActiveHand() != Hand.MAIN_HAND || player.getActiveItem() != stack
                || player.getMainHandStack() != stack || heldTicks < SERVER_MIN_HOLD_TICKS
                || heldTicks > CrossSwordItem.MAX_USE_TICKS) {
            return;
        }
        RELEASES.put(player.getUuid(), new Release(player.getServerWorld(), player.getServerWorld().getTime(), stack));
    }

    /** Handles {@link CrossSwordStabC2SPayload}; the payload is untrusted. / 处理刺击包；包内容不可信。 */
    static void stab(ServerPlayerEntity player, int targetEntityId) {
        if (player == null) {
            return;
        }
        // Consumed before any check, so a rejected or replayed payload cannot reuse this release.
        // 在任何校验之前消耗，被拒绝或重放的数据包都无法复用这次松手。
        Release release = RELEASES.remove(player.getUuid());
        ServerWorld world = player.getServerWorld();
        // Body-health mode: a holder who may raise a stance stabs from it, which stands for the release (accepted
        // below, after the duel gates), with the sword in whichever hand the blade mechanic reads (owner 2026-12-01:
        // the off hand too). / 部位血量模式：能举起架势的持有者从架势刺出，架势即代表松手（在下方决斗门槛之后接受），剑在刀刃机制
        // 读取的那只手中（所有者 2026-12-01：副手亦可）。
        boolean fromStance = BladeStance.maySharpen(player, PROFILE);
        ItemStack stack = fromStance ? BladeStance.bladeStack(player) : player.getMainHandStack();
        if (!stack.isOf(SparkDlcItems.crossSword())) {
            return;
        }
        if (!fromStance) {
            if (release == null || release.world() != world || release.stack() != stack) {
                return;
            }
            long age = world.getTime() - release.releasedAt();
            if (age < 0 || age > RELEASE_VALID_TICKS) {
                return;
            }
        }
        // Running round, alive, connected, not spectator or creative (Wathe playing-and-alive first). A stunned sender
        // is refused here, like the Swordfish stab. Since 2026-11-13 the payload is also on the stun deny-list, like
        // wathe:knifestab; this check stays as the handler's own guard.
        // 对局进行中、存活、在线、非旁观且非创造（先判 Wathe 在局存活）。与剑鱼刺击相同，被眩晕的发送者在此拒绝。
        // 自 2026-11-13 起该数据包与 wathe:knifestab 一样也在眩晕拦截名单中；此处检查保留为处理器自身的防线。
        if (!RoundParticipants.LIVING_SURVIVOR.test(player)
                || player.getItemCooldownManager().isCoolingDown(stack.getItem())
                || ControlExpertStun.isStunned(player)) {
            return;
        }
        // A registered weapon-action block (the Decree Mage's 禁止使用刀具 / 禁止使用物品) refuses the stab; the rule
        // tells the holder. / 已登记的武器动作封锁（律令法师的“禁止使用刀具 / 物品”）拒绝这一刺；由规则提示持有者。
        if (SparkTraitsApi.refusesWeaponActionByRule(player, stack)) {
            return;
        }
        // Only a duel blow (owner 2026-12-02): the holder and the target are the two duelists of the active duel, in
        // either direction. No role and no seat of the duel is read (owner 2026-12-01), so a third player's sword
        // stabs nobody and a duelist's sword stabs nobody but the other duelist.
        // 只有决斗一击（所有者 2026-12-02）：持有者与目标是当前决斗的两名决斗者，方向不限。不读取职业，也不读取决斗中的席位
        // （所有者 2026-12-01），因此第三人的十字剑刺不中任何人，决斗者的十字剑只刺得中另一名决斗者。
        if (!(world.getEntityById(targetEntityId) instanceof ServerPlayerEntity victim) || victim == player
                || !isDuelBlow(player, victim)
                || !RoundParticipants.LIVING_SURVIVOR.test(victim)
                || victim.distanceTo(player) > STAB_TOLERANCE) {
            return;
        }
        // Same veto as the Swordfish stab, asked with the death reason it kills with. Rift occupants are alive
        // spectators, so LIVING_SURVIVOR above refuses them as sender (since 2026-11-13 the payload, like the
        // Swordfish's, is also on the Rift deny-list) and the Rift player-affect policy refuses them as target.
        // 与剑鱼刺击相同的否决，以实际击杀死因询问。裂隙门内玩家是活着的旁观者，上方 LIVING_SURVIVOR 已拒绝其作为发送者
        // （自 2026-11-13 起该数据包与剑鱼的一样也在裂隙拦截名单中），裂隙的玩家影响策略拒绝其作为目标。
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (!SparkFactionApi.canAffectPlayer(player, victim, GameConstants.DeathReasons.KNIFE, game)
                || SparkTraitsApi.isLastEscapeActive(victim)) {
            return;
        }
        if (fromStance && !BladeStrike.accepts(player, PROFILE)) {
            return;
        }
        world.playSound(null, victim.getX(), victim.getY(), victim.getZ(), WatheSounds.ITEM_KNIFE_STAB,
                SoundCategory.PLAYERS, 1.0F, 1.0F);
        // The kill call is unchanged; where the pool takes the stab it runs only for a blow that leaves the pool lethal
        // (BladeStrike.Stab, one attack in both modes). The sword has no cost to pay either way.
        // 击杀调用保持不变；血量池接下这一刺时，只有使血量池致死的一击才会执行它（BladeStrike.Stab，两种模式下同一次攻击）。
        // 十字剑无论如何都没有代价要付。
        BladeStrike.stab(player, victim, PROFILE)
                .strike(() -> GameFunctions.killPlayer(victim, true, player, GameConstants.DeathReasons.KNIFE));
    }

    private record Release(ServerWorld world, long releasedAt, ItemStack stack) {
    }
}
