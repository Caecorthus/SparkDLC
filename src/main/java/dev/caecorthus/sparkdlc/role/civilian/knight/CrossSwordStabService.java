package dev.caecorthus.sparkdlc.role.civilian.knight;

import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.item.blade.BladeProfile;
import dev.caecorthus.sparkdlc.item.blade.BladeProfiles;
import dev.caecorthus.sparkdlc.item.blade.BladeRules;
import dev.caecorthus.sparkdlc.item.blade.BladeStance;
import dev.caecorthus.sparkdlc.item.blade.BladeStrike;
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
 * aimed at; this class requires a fresh server-side release of a real raise, then re-checks the round, the Knight, the
 * held sword, the duel target and Wathe's knife distance tolerance before the kill. Payload handlers and the release
 * record run on the server thread only.
 * 十字剑刺击（{@code sparkdlc:cross_sword_stab}）的服务端权威。客户端只报告瞄准的实体；本类要求一次新鲜的、服务端
 * 亲眼见到的举剑松手，再重新校验对局、骑士、手持十字剑、决斗目标与 Wathe 小刀的距离容差，然后才击杀。数据包处理与松手
 * 记录只在服务端线程运行。
 *
 * <p>Body-health mode ({@code item.blade}, owner 2026-11-30): the Cross Sword is a blade ({@link #PROFILE}). Holding
 * it in use for {@link CrossSwordItem#MIN_HOLD_TICKS} raises the stance; the Knight's client then sends the same
 * {@code sparkdlc:cross_sword_stab} from the stance with the attack key instead of from the release, so for a Knight
 * who may raise a stance a stab is accepted from the stance ({@code BladeStrike.accepts}) instead of a fresh
 * release. The duel, faction and Last Escape gates are unchanged (only the Knight of the active duel, only on the
 * duel target). A stab at a target the pool covers deals 12 ({@code BladeRules.CROSS_SWORD_STAB_DAMAGE}) on the part
 * it strikes, through armour, and Wathe's kill call runs only when that leaves the pool lethal. The plain click is
 * 0.5 and, at a player the pool covers, is let through only for the Knight of the active duel on the duel target
 * ({@link #mayPoke}). The sword has no cooldown and nothing to spend. With health mode off every stab and every
 * click is what it was.</p>
 *
 * <p>部位血量模式（{@code item.blade}，所有者 2026-11-30）：十字剑是一把刀刃（{@link #PROFILE}）。持续使用达到
 * {@link CrossSwordItem#MIN_HOLD_TICKS} 即举起架势；随后骑士的客户端改为在架势中用攻击键发送同一个
 * {@code sparkdlc:cross_sword_stab}，而不是在松手时发送，因此对可以举起架势的骑士，一刺凭架势（{@code BladeStrike.accepts}）而非
 * 一次新鲜的松手被接受。决斗、阵营与脱险的门槛不变（只有当前决斗的骑士，只对决斗目标）。刺向血量池覆盖的目标的一刺对其击中的
 * 部位经护甲造成 12（{@code BladeRules.CROSS_SWORD_STAB_DAMAGE}），只有当血量池因此致死时才执行 Wathe 的击杀调用。普通左键为
 * 0.5，打向血量池覆盖的玩家时只放行当前决斗的骑士打向决斗目标（{@link #mayPoke}）。十字剑没有冷却，也没有可消耗的东西。
 * 血量模式关闭时每一刺、每一次左键都与以往相同。</p>
 */
public final class CrossSwordStabService {
    /**
     * The Cross Sword as a blade; its numbers are in {@code BladeRules} (owner's damage sheet, 2026-11-30).
     * 作为刀刃的十字剑；数值见 {@code BladeRules}（所有者伤害表，2026-11-30）。
     */
    public static final BladeProfile PROFILE = BladeProfile
            .of(stack -> stack.getItem() instanceof CrossSwordItem, GameConstants.DeathReasons.KNIFE)
            .damage(BladeRules.CROSS_SWORD_PLAIN_DAMAGE, BladeRules.CROSS_SWORD_STAB_DAMAGE)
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
     * Wathe's {@code AllowPlayerPunching} answer for a Cross Sword in {@code attacker}'s main hand (registered in
     * {@code SparkDlcItems}): whether its left click may hit {@code victim}. Where the body pool covers the victim the
     * click is a 0.5 blow that can kill with Wathe's KNIFE reason, so it is allowed, like the stab, only to the Knight
     * of the active duel on the duel target. Everywhere else the sword keeps the knife's punching contract unchanged:
     * health mode off, a victim outside the pool, a client-side victim, and Wathe's per-tick self-call
     * ({@code attacker == victim}) that grants the knife's shove knockback.
     * Wathe 的 {@code AllowPlayerPunching} 对 {@code attacker} 主手十字剑的回答（在 {@code SparkDlcItems} 中注册）：其左键能否打中
     * {@code victim}。部位血量池覆盖受害者时，左键是一次 0.5 的伤害，可以 Wathe 的 KNIFE 死因致死，因此与刺击一样只放行当前决斗的
     * 骑士打向决斗目标。其余情况下十字剑保持与小刀一致的攻击规则不变：血量模式关闭、受害者不在血量池中、客户端一侧的受害者，以及
     * Wathe 每刻以 {@code attacker == victim} 发起、决定小刀推击击退的自询问。
     */
    public static boolean mayPoke(PlayerEntity attacker, PlayerEntity victim) {
        if (attacker == victim || !(victim instanceof ServerPlayerEntity target) || !BodyDamageService.applies(target)) {
            return true;
        }
        KnightDuelWorldComponent duel = KnightDuelWorldComponent.KEY.get(target.getWorld());
        return duel.isKnight(attacker.getUuid()) && duel.isTarget(target.getUuid());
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
        // Body-health mode: a Knight who may raise a stance stabs from it, which stands for the release (accepted
        // below, after the duel gates), with the sword in whichever hand the blade mechanic reads (owner 2026-12-01:
        // the off hand too). / 部位血量模式：能举起架势的骑士从架势刺出，架势即代表松手（在下方决斗门槛之后接受），剑在刀刃机制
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
        KnightDuelWorldComponent duel = KnightDuelWorldComponent.KEY.get(world);
        // The cross sword only works for the Knight of the active duel. / 十字剑只在当前决斗的骑士手里有效。
        if (!duel.isKnight(player.getUuid())) {
            return;
        }
        if (!(world.getEntityById(targetEntityId) instanceof ServerPlayerEntity victim) || victim == player
                // Only the duelled player can be stabbed. / 只能刺中被决斗者。
                || !duel.isTarget(victim.getUuid())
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
        // The kill call is unchanged; where the pool covers the target it runs only for a blow that leaves the pool
        // lethal (BladeStrike). The sword has no cost to pay either way.
        // 击杀调用保持不变；血量池覆盖目标时，只有使血量池致死的一击才会执行它（BladeStrike）。十字剑无论如何都没有代价要付。
        BladeStrike.strike(player, victim, PROFILE, false,
                () -> GameFunctions.killPlayer(victim, true, player, GameConstants.DeathReasons.KNIFE));
    }

    private record Release(ServerWorld world, long releasedAt, ItemStack stack) {
    }
}
