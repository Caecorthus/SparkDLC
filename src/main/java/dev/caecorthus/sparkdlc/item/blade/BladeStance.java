package dev.caecorthus.sparkdlc.item.blade;

import dev.caecorthus.sparkdlc.health.BodyPoolCoverage;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import org.jetbrains.annotations.Nullable;

/**
 * The raised stance of a sharpened blade, as other code asks about it and ends it; the state and its server tick are
 * {@link BladeStanceComponent}. Names no weapon and no role.
 *
 * <p>What raises a stance: the server tick of the component, when it sees a charge complete; a release of the use
 * key that completes one ({@link #released}), or a stab that arrives while such a charge is still held
 * ({@code BladeStanceComponent.stabbed}); and, for a holder who sharpens the weapon at once
 * ({@link BladeProfile#sharpensInstantly}), the press of the use key itself ({@link #sharpenAtOnce}).</p>
 *
 * <p><b>Hands</b> (owner, 2026-12-01, "刀规则接入副手"). The mechanic reads one hand, {@link #bladeHand}: the main
 * hand, or the off hand when it holds a blade and the main hand holds none. A blade in the off hand is sharpened,
 * raised, stabs and ends exactly as one in the main hand. With a blade in each hand the main hand wins and the off-hand
 * blade takes no part (no charge, no instant sharpening, no stance of its own). A stance belongs to the hand it was
 * raised in: it ends when its blade leaves that hand (a hand swap included; the stance is a hand's, not one stack's,
 * so a swap between two blades of the same kind leaves such a blade in the raised hand and the stance goes on) or
 * when a blade is put into the main hand over an off-hand stance; a main-hand stance also ends with another hotbar
 * slot, an off-hand one does not. A swap while the blade is in use (a charge, a guard) cancels that use, which ends the stance in any case. The plain
 * click stays the main hand's (a left-click is a vanilla attack, made with the main hand).</p>
 *
 * <p>What ends a stance, besides its own tick (time up, the blade no longer in its hand, in its slot, or no longer the
 * hand the mechanic reads, the blade cooling down, the holder dead or out of the round, the body-health system
 * switched off):</p>
 * <ul>
 * <li>a blow that costs what a kill costs, from {@link BladeStrike} ({@link #endAfterAKill});</li>
 * <li>an item use that is cancelled instead of released or finished: {@code mixin.item.blade.LivingEntityBladeStanceMixin}
 * calls {@link #end} from {@code LivingEntity.clearActiveItem} unless vanilla is ending the use in the ordinary way
 * ({@code stopUsingItem}, {@code consumeItem}) or the clear cancels nothing ({@link #clearCancellingNothing}: vanilla's
 * hotbar packet with no use running). That is the path every stun, feign, session and parry already takes to lower a
 * raised knife without a release, and a hotbar or hand swap during a use takes it too;</li>
 * <li>the few lock sites that clear an item use only while one runs call {@link #end} themselves, because a stance
 * outlives the use that raised it.</li>
 * </ul>
 *
 * <p>Every end but the stance's own kill leaves the stance's own cooldown on the blade (owner, 2026-12-03: 10 s after
 * no stab, 33 % of the kill cooldown per stab; {@link BladeRules#stanceCooldownTicks}), and the stance ends by itself
 * after its {@link BladeRules#STABS_PER_STANCE}th stab.</p>
 *
 * 磨好的刀的举刀架势——供其他代码查询与结束；状态及其服务端刻在 {@link BladeStanceComponent}。不涉及任何武器或职业。
 *
 * <p>举起架势的途径：组件的服务端刻看到蓄力完成时；松开使用键使蓄力完成时（{@link #released}），或仍按着这样一次蓄力时有刺击
 * 到达（{@code BladeStanceComponent.stabbed}）；以及对能立刻磨好武器的持有者
 * （{@link BladeProfile#sharpensInstantly}）而言，按下使用键本身（{@link #sharpenAtOnce}）。</p>
 *
 * <p><b>手</b>（所有者，2026-12-01，“刀规则接入副手”）。机制只读取一只手，即 {@link #bladeHand}：主手；或者副手持刀而主手
 * 不持刀时的副手。副手中的刀与主手中的刀完全一样地磨刀、举起、刺出与结束。两只手都持刀时主手优先，副手的刀不参与（不蓄力、
 * 不立刻磨好、没有自己的架势）。架势属于举起它的那只手：刀离开那只手（包括换手；架势属于手而不是某一个物品堆，
 * 因此两把同类刀互换后举起的那只手中仍有一把这样的刀，架势继续）时，或副手架势期间主手拿起一把刀时，架势结束；主手的架势还会
 * 因切换快捷栏格而结束，副手的不会。刀处于使用中（蓄力、格挡）时换手会取消该次使用，因此无论如何都会结束架势。普通左键仍属于主手（左键是原版攻击，由主手发出）。</p>
 *
 * <p>除自身的刻（时间耗尽、刀不再位于其手中、原快捷栏格，或那只手不再是机制读取的手、刀进入冷却、持有者死亡或离开对局、部位血量
 * 系统被关闭）之外，结束架势的还有：</p>
 * <ul>
 * <li>付出击杀代价的一击，由 {@link BladeStrike} 触发（{@link #endAfterAKill}）；</li>
 * <li>被取消（而非松手或用完）的物品使用：{@code mixin.item.blade.LivingEntityBladeStanceMixin} 在
 * {@code LivingEntity.clearActiveItem} 处调用 {@link #end}，除非是原版在以正常方式结束使用（{@code stopUsingItem}、
 * {@code consumeItem}），或这次清除并未取消任何东西（{@link #clearCancellingNothing}：未在使用物品时原版的快捷栏数据包）。所有眩晕、
 * 假死、会话与格挡本来就走这条路径来放下举起的刀而不触发松手，使用期间切换快捷栏或换手同样如此；</li>
 * <li>少数只在物品使用进行时才清除它的锁定点会自行调用 {@link #end}，因为架势比举起它的那次使用活得更久。</li>
 * </ul>
 *
 * <p>除架势自己的击杀之外，每一种结束都会在刀上留下架势自己的冷却（所有者，2026-12-03：一刺未出 10 秒，每刺 33% 的击杀
 * 冷却；{@link BladeRules#stanceCooldownTicks}）；架势在第 {@link BladeRules#STABS_PER_STANCE} 刺之后自行结束。</p>
 */
public final class BladeStance {
    private static boolean registered;
    /**
     * Set while {@link #askUseGateWithoutTheStance} asks the use gate: the stance's own refusal ({@link #blocksUse})
     * sits that question out. / 在 {@link #askUseGateWithoutTheStance} 询问使用门槛期间置位：架势自身的拒绝
     * （{@link #blocksUse}）不参与这次询问。
     */
    private static final ThreadLocal<Boolean> ASKING_WITHOUT_THE_STANCE = ThreadLocal.withInitial(() -> false);

    private BladeStance() {
    }

    /**
     * Registered once from {@code SparkDLC#onInitialize}, on both sides: while the stance runs, the use key does not
     * start another charge of the raised blade ({@link #blocksUse}).
     * 由 {@code SparkDLC#onInitialize} 注册一次，两端生效：架势进行期间，使用键不会让举起的刀再次开始蓄力（{@link #blocksUse}）。
     */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        UseItemCallback.EVENT.register((player, world, hand) -> {
            ItemStack stack = player.getStackInHand(hand);
            return !ASKING_WITHOUT_THE_STANCE.get() && blocksUse(player, hand)
                    ? TypedActionResult.fail(stack) : TypedActionResult.pass(stack);
        });
    }

    /**
     * Both sides: Fabric's {@link UseItemCallback} answer for {@code hand} of {@code player}, asked by an action that
     * is not a use of the key but must pass every use lock (the Throwing Knife's drop-key throw,
     * {@code item.throwingknife.ThrowingKnifeThrows}). The stance's own refusal is left out: it only keeps the use key
     * from starting another charge of the raised blade, which such an action never does; every other listener answers
     * as usual.
     * 两端通用：Fabric 的 {@link UseItemCallback} 对 {@code player} 的 {@code hand} 给出的答复，供并非按下使用键、却必须通过
     * 每一道使用锁的动作询问（飞刀的丢弃键投掷，{@code item.throwingknife.ThrowingKnifeThrows}）。架势自身的拒绝不计入：它只是
     * 阻止使用键让举起的刀再次开始蓄力，而这类动作从不如此；其余所有监听器照常作答。
     */
    public static ActionResult askUseGateWithoutTheStance(PlayerEntity player, Hand hand) {
        boolean outer = ASKING_WITHOUT_THE_STANCE.get();
        ASKING_WITHOUT_THE_STANCE.set(true);
        try {
            return UseItemCallback.EVENT.invoker().interact(player, player.getWorld(), hand).getResult();
        } finally {
            ASKING_WITHOUT_THE_STANCE.set(outer);
        }
    }

    /** Both sides: whether {@code player} is in the stance. / 两端通用：{@code player} 是否处于架势中。 */
    public static boolean isActive(@Nullable PlayerEntity player) {
        return player != null && BladeStanceComponent.KEY.get(player).isActive();
    }

    /** Both sides: the stance ticks {@code player} has left, 0 when not in it. / 两端通用：{@code player} 剩余的架势刻数，不在架势中时为 0。 */
    public static int ticksLeft(@Nullable PlayerEntity player) {
        return player == null ? 0 : BladeStanceComponent.KEY.get(player).ticksLeft();
    }

    /** An accepted stab also ends the current item use. / 接受一次刺击也会结束当前物品使用。 */
    public static boolean struckThisTick(ServerPlayerEntity holder) {
        return BladeStanceComponent.KEY.get(holder).struckThisTick();
    }

    /**
     * Server only: ends the stance of {@code player} at once, which leaves the stance's cooldown on its blade
     * ({@link BladeRules#stanceCooldownTicks}); nothing when there is none. A blow that costs a kill ends it with
     * {@link #endAfterAKill} instead.
     * 仅服务端：立即结束 {@code player} 的架势，并在其刀上留下架势的冷却（{@link BladeRules#stanceCooldownTicks}）；不在架势中时
     * 不做任何事。付出击杀代价的一击改用 {@link #endAfterAKill} 结束它。
     */
    public static void end(@Nullable PlayerEntity player) {
        if (player instanceof ServerPlayerEntity) {
            BladeStanceComponent.KEY.get(player).end(false);
        }
    }

    /**
     * Server only: ends the stance of {@code player} after a blow of {@code profile} that costs what a kill costs.
     * When that blow is the stance's own stab ({@code ownStab}: aimed by {@code player} now, not a replay, and the
     * stance was raised with {@code profile}) the weapon pays the kill (its cooldown, a counted use) and the stance
     * leaves no cooldown of its own; a kill with anything else lowers the stance at the stance's price, as
     * {@link #end} does. Nothing when there is none.
     * 仅服务端：在 {@code profile} 的一次付出击杀代价的一击之后结束 {@code player} 的架势。若那一击是架势自己的一刺
     * （{@code ownStab}：由 {@code player} 此刻亲手瞄准而非回放，且架势正是用 {@code profile} 举起的），击杀由武器支付（冷却、计次），
     * 架势不再留下自己的冷却；用其他任何东西完成的击杀则按架势的价格放下它，与 {@link #end} 相同。不在架势中时不做任何事。
     */
    public static void endAfterAKill(@Nullable PlayerEntity player, BladeProfile profile, boolean ownStab) {
        if (player instanceof ServerPlayerEntity) {
            BladeStanceComponent.KEY.get(player).endAfterAKill(profile, ownStab);
        }
    }

    /** Server thread only: how many item-use clears that cancel no use are running. / 仅服务端线程：正在执行的、不取消任何使用的清除层数。 */
    private static int clearsCancellingNothing;

    /**
     * Server only: runs {@code clear}, a {@code clearActiveItem()} of a player who is using no item, as one that ends
     * no stance. Vanilla's hotbar packet ({@code ServerPlayNetworkHandler.onUpdateSelectedSlot}) clears the active
     * item on every slot change of a player whose active hand is the main hand, which is every player using nothing;
     * cancelling nothing, that clear must not end an off-hand stance (a main-hand one ends by its own tick, its slot
     * left behind). {@code mixin.item.blade.ServerPlayNetworkHandlerBladeStanceMixin} calls it.
     * 仅服务端：执行 {@code clear}——对一名未在使用任何物品的玩家的 {@code clearActiveItem()}——且不因它结束架势。原版快捷栏数据包
     * （{@code ServerPlayNetworkHandler.onUpdateSelectedSlot}）在活动手为主手的玩家每次切换格子时都会清除活动物品，而这包括所有
     * 未在使用物品的玩家；这样的清除没有取消任何东西，不应结束副手架势（主手架势会因离开原格子由其自身的刻结束）。
     * 由 {@code mixin.item.blade.ServerPlayNetworkHandlerBladeStanceMixin} 调用。
     */
    public static void clearCancellingNothing(Runnable clear) {
        clearsCancellingNothing++;
        try {
            clear.run();
        } finally {
            clearsCancellingNothing--;
        }
    }

    /**
     * Server only: whether a {@link #clearCancellingNothing} clear is running, which
     * {@code mixin.item.blade.LivingEntityBladeStanceMixin} lets pass. / 仅服务端：是否正在执行
     * {@link #clearCancellingNothing} 的清除；{@code mixin.item.blade.LivingEntityBladeStanceMixin} 对它放行。
     */
    public static boolean isClearCancellingNothing() {
        return clearsCancellingNothing > 0;
    }

    /**
     * Server only, called by {@code mixin.item.blade.LivingEntityBladeStanceMixin} right before an ordinary release
     * of the use key ends the item use of {@code holder}: a charge that is complete at a release raises the stance
     * ({@link BladeStanceComponent#released}).
     * 仅服务端，由 {@code mixin.item.blade.LivingEntityBladeStanceMixin} 在正常松开使用键结束 {@code holder} 的物品使用之前调用：
     * 松手时已完成的蓄力会举起架势（{@link BladeStanceComponent#released}）。
     */
    public static void released(ServerPlayerEntity holder) {
        BladeStanceComponent.KEY.get(holder).released();
    }

    /**
     * Both sides: the hand the blade mechanic reads for {@code holder} ({@link BladeRules#wieldsInOffHand}): the off
     * hand when it holds a blade and the main hand holds none, otherwise the main hand. Asked with the real stacks,
     * so the client sees the same hand the server does for any player whose hands it knows.
     * 两端通用：刀刃机制为 {@code holder} 读取的那只手（{@link BladeRules#wieldsInOffHand}）：副手持刀而主手不持刀时为副手，
     * 否则为主手。按真实物品堆判定，因此对任何已知其双手物品的玩家，客户端看到的手与服务端相同。
     */
    public static Hand bladeHand(PlayerEntity holder) {
        return BladeRules.wieldsInOffHand(BladeProfiles.of(holder.getMainHandStack()) != null,
                BladeProfiles.of(holder.getOffHandStack()) != null) ? Hand.OFF_HAND : Hand.MAIN_HAND;
    }

    /** Both sides: the stack in {@link #bladeHand}. / 两端通用：{@link #bladeHand} 中的物品堆。 */
    public static ItemStack bladeStack(PlayerEntity holder) {
        return holder.getStackInHand(bladeHand(holder));
    }

    /**
     * Both sides: whether the use key with {@code hand} is refused because a blade is already raised. While the
     * stance runs no blade starts another charge, in either hand: the raised one would restart nothing, and with a
     * blade in each hand vanilla would fall through to the off-hand blade, which takes no part
     * ({@link #bladeHand}). Not refused: a holder for whom holding the blade raised is a state of its own
     * ({@link BladeProfile#raisesInStance}; the stance is not restarted by that), and a blade that holder stabs with
     * without any stance ({@link BladeProfile#alwaysReady}, the Kunai, whose use key stabs from either hand).
     * 两端通用：是否因刀已经举起而拒绝 {@code hand} 的使用键。架势进行期间，任何一只手中的刀都不会再开始蓄力：举起的那把不会
     * 因此重新开始任何东西，而两只手都持刀时原版会转而尝试副手的刀，后者不参与机制（{@link #bladeHand}）。不拒绝的有：保持举起本身
     * 就是一种状态的持有者（{@link BladeProfile#raisesInStance}；架势不会因此重新开始），以及该持有者不经架势即可刺出的刀
     * （{@link BladeProfile#alwaysReady}，苦无：其使用键可从任一只手刺出）。
     */
    public static boolean blocksUse(PlayerEntity player, Hand hand) {
        if (!isActive(player)) {
            return false;
        }
        ItemStack stack = player.getStackInHand(hand);
        BladeProfile profile = BladeProfiles.of(stack);
        return profile != null && !profile.alwaysReady(player) && !profile.raisesInStance(player, stack);
    }

    /**
     * Both sides: whether {@code holder} may raise a stance at all, that is whether the blade mechanic exists for
     * that holder: the body-health system is on for the holder ({@code health.BodyPoolCoverage#healthModeFor}: the
     * server-wide switch, or a coverage rule that puts the holder on the pool in a classic round) and Wathe counts the
     * holder as playing and alive. The server asks
     * before it raises one; a client asks to know whether the holder's blade follows the new flow (sharpen, then
     * stab with the attack key) or today's. This is the default wielder rule ({@link BladeProfile#playingAndAlive});
     * for a given weapon ask {@link #maySharpen(PlayerEntity, BladeProfile)}.
     * 两端通用：{@code holder} 是否可以举起架势，即刀刃机制对该持有者是否存在：部位血量系统对该持有者开启
     * （{@code health.BodyPoolCoverage#healthModeFor}：全服开关，或在原模式对局中把该持有者放上血量池的覆盖规则），且 Wathe 认定
     * 该持有者在局中存活。
     * 服务端在举起架势之前询问；客户端据此判断该持有者的刀走新流程（先磨刀，再用攻击键刺出）还是现有流程。这是默认的持用规则
     * （{@link BladeProfile#playingAndAlive}）；针对某把武器请询问 {@link #maySharpen(PlayerEntity, BladeProfile)}。
     */
    public static boolean maySharpen(@Nullable PlayerEntity holder) {
        return holder != null && BodyPoolCoverage.healthModeFor(holder) && BladeProfile.playingAndAlive(holder);
    }

    /**
     * Both sides: {@link #maySharpen(PlayerEntity)} for the weapon of {@code profile}, whose own rule says who wields
     * it in the round ({@link BladeProfile#mayWield}; the Vendetta knife's holder is recorded dead by Wathe).
     * 两端通用：针对 {@code profile} 这把武器的 {@link #maySharpen(PlayerEntity)}，由其自身规则说明谁在对局中持用它
     * （{@link BladeProfile#mayWield}；复仇刀的持有者被 Wathe 记为死亡）。
     */
    public static boolean maySharpen(@Nullable PlayerEntity holder, BladeProfile profile) {
        return holder != null && BodyPoolCoverage.healthModeFor(holder) && profile.mayWield(holder);
    }

    /**
     * Both sides, and nothing is changed: whether a press of the use key with {@code hand} right now is the instant
     * sharpening of the blade in that hand ({@link BladeRules#sharpensAtOnce}): {@code hand} is the one the
     * mechanic reads ({@link #bladeHand}; with a blade in each hand only the main hand), the holder sharpens that
     * weapon at once ({@link BladeProfile#sharpensInstantly}), may raise a stance, is not in one, the blade is not
     * cooling down and the traits do not block the holder's weapon action.
     * 两端通用，且不改动任何状态：此刻用 {@code hand} 按下使用键是否就是该手中刀刃的“立刻磨好”（{@link BladeRules#sharpensAtOnce}）：
     * {@code hand} 是机制读取的那只手（{@link #bladeHand}；两只手都持刀时只有主手）、持有者能立刻磨好该武器
     * （{@link BladeProfile#sharpensInstantly}）、可以举起架势、当前不在架势中、刀不在冷却中，并且词条没有禁用该持有者的武器动作。
     */
    public static boolean sharpensAtOnce(@Nullable PlayerEntity holder, Hand hand) {
        // The cheap switch first: with health mode off for the holder nothing else is read. / 先看开销小的开关：血量模式对
        // 持有者关闭时不再读取别的状态。
        if (holder == null || !BodyPoolCoverage.healthModeFor(holder) || hand != bladeHand(holder)) {
            return false;
        }
        ItemStack stack = holder.getStackInHand(hand);
        BladeProfile profile = BladeProfiles.of(stack);
        boolean maySharpen = profile != null && maySharpen(holder, profile);
        return maySharpen && BladeRules.sharpensAtOnce(
                profile.sharpensInstantly(holder),
                maySharpen,
                isActive(holder),
                holder.getItemCooldownManager().isCoolingDown(stack.getItem()),
                SparkTraitsApi.blocksWeaponAction(holder, stack));
    }

    /**
     * Both sides, called by the weapon's own {@code use} before anything else of it runs: when the press is an
     * instant sharpening ({@link #sharpensAtOnce}) the server raises the stance now, for its full length, and the
     * caller ends the use there (no item use starts, no charge, no sound). A client only learns the answer; its
     * stance arrives with the component's sync. False leaves the use to the weapon.
     * 两端通用，由武器自身的 {@code use} 在其余逻辑之前调用：当这次按键属于“立刻磨好”（{@link #sharpensAtOnce}）时，服务端立即举起
     * 完整时长的架势，调用方就此结束这次使用（不开始物品使用、不蓄力、没有音效）。客户端只得到答案；它的架势随组件同步到达。
     * 返回 false 时，这次使用交还给武器自身。
     */
    public static boolean sharpenAtOnce(PlayerEntity holder, Hand hand) {
        if (!sharpensAtOnce(holder, hand)) {
            return false;
        }
        if (holder instanceof ServerPlayerEntity) {
            BladeProfile profile = BladeProfiles.of(holder.getStackInHand(hand));
            if (profile != null) {
                BladeStanceComponent.KEY.get(holder).start(profile, hand);
            }
        }
        return true;
    }
}
