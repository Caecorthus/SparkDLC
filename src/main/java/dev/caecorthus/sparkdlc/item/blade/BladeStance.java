package dev.caecorthus.sparkdlc.item.blade;

import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import org.jetbrains.annotations.Nullable;

/**
 * The raised stance of a sharpened blade, as other code asks about it and ends it; the state and its server tick are
 * {@link BladeStanceComponent}. Names no weapon and no role.
 *
 * <p>What raises a stance: the server tick of the component, when it sees a charge complete; a release of the use
 * key that completes one ({@link #released}); and, for a holder who sharpens the weapon at once
 * ({@link BladeProfile#sharpensInstantly}), the press of the use key itself ({@link #sharpenAtOnce}).</p>
 *
 * <p>What ends a stance, besides its own tick (time up, the blade no longer in the main hand or in its slot, the
 * blade cooling down, the holder dead or out of the round, the body-health system switched off):</p>
 * <ul>
 * <li>a lethal blow, from {@link BladeStrike};</li>
 * <li>an item use that is cancelled instead of released or finished: {@code mixin.item.blade.LivingEntityBladeStanceMixin}
 * calls {@link #end} from {@code LivingEntity.clearActiveItem} unless vanilla is ending the use in the ordinary way
 * ({@code stopUsingItem}, {@code consumeItem}). That is the path every stun, feign, session and parry already takes
 * to lower a raised knife without a release, and a hotbar or hand swap takes it too;</li>
 * <li>the few lock sites that clear an item use only while one runs call {@link #end} themselves, because a stance
 * outlives the use that raised it.</li>
 * </ul>
 *
 * 磨好的刀的举刀架势——供其他代码查询与结束；状态及其服务端刻在 {@link BladeStanceComponent}。不涉及任何武器或职业。
 *
 * <p>举起架势的途径：组件的服务端刻看到蓄力完成时；松开使用键使蓄力完成时（{@link #released}）；以及对能立刻磨好武器的持有者
 * （{@link BladeProfile#sharpensInstantly}）而言，按下使用键本身（{@link #sharpenAtOnce}）。</p>
 *
 * <p>除自身的刻（时间耗尽、刀不再位于主手或原快捷栏格、刀进入冷却、持有者死亡或离开对局、部位血量系统被关闭）之外，结束架势的还有：</p>
 * <ul>
 * <li>致命一击，由 {@link BladeStrike} 触发；</li>
 * <li>被取消（而非松手或用完）的物品使用：{@code mixin.item.blade.LivingEntityBladeStanceMixin} 在
 * {@code LivingEntity.clearActiveItem} 处调用 {@link #end}，除非是原版在以正常方式结束使用（{@code stopUsingItem}、
 * {@code consumeItem}）。所有眩晕、假死、会话与格挡本来就走这条路径来放下举起的刀而不触发松手，切换快捷栏或换手同样如此；</li>
 * <li>少数只在物品使用进行时才清除它的锁定点会自行调用 {@link #end}，因为架势比举起它的那次使用活得更久。</li>
 * </ul>
 */
public final class BladeStance {
    private static boolean registered;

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
            return blocksUse(player, hand) ? TypedActionResult.fail(stack) : TypedActionResult.pass(stack);
        });
    }

    /** Both sides: whether {@code player} is in the stance. / 两端通用：{@code player} 是否处于架势中。 */
    public static boolean isActive(@Nullable PlayerEntity player) {
        return player != null && BladeStanceComponent.KEY.get(player).isActive();
    }

    /** Both sides: the stance ticks {@code player} has left, 0 when not in it. / 两端通用：{@code player} 剩余的架势刻数，不在架势中时为 0。 */
    public static int ticksLeft(@Nullable PlayerEntity player) {
        return player == null ? 0 : BladeStanceComponent.KEY.get(player).ticksLeft();
    }

    /**
     * Server only: ends the stance of {@code player} at once; nothing when there is none.
     * 仅服务端：立即结束 {@code player} 的架势；不在架势中时不做任何事。
     */
    public static void end(@Nullable PlayerEntity player) {
        if (player instanceof ServerPlayerEntity) {
            BladeStanceComponent.KEY.get(player).end();
        }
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
     * Both sides: whether the use key is refused because the main-hand blade is already raised. A holder for whom
     * holding the blade raised is a state of its own ({@link BladeProfile#raisesInStance}) may use it again; the
     * stance is not restarted by that.
     * 两端通用：是否因主手的刀已经举起而拒绝使用键。对于保持举起本身就是一种状态的持有者（{@link BladeProfile#raisesInStance}），
     * 仍可再次使用；架势不会因此重新开始。
     */
    public static boolean blocksUse(PlayerEntity player, Hand hand) {
        if (hand != Hand.MAIN_HAND || !isActive(player)) {
            return false;
        }
        ItemStack stack = player.getMainHandStack();
        BladeProfile profile = BladeProfiles.of(stack);
        return profile != null && !profile.raisesInStance(player, stack);
    }

    /**
     * Both sides: whether {@code holder} may raise a stance at all, that is whether the blade mechanic exists for
     * that holder: the body-health system is on and Wathe counts the holder as playing and alive. The server asks
     * before it raises one; a client asks to know whether the holder's blade follows the new flow (sharpen, then
     * stab with the attack key) or today's. This is the default wielder rule ({@link BladeProfile#playingAndAlive});
     * for a given weapon ask {@link #maySharpen(PlayerEntity, BladeProfile)}.
     * 两端通用：{@code holder} 是否可以举起架势，即刀刃机制对该持有者是否存在：部位血量系统开启，且 Wathe 认定该持有者在局中存活。
     * 服务端在举起架势之前询问；客户端据此判断该持有者的刀走新流程（先磨刀，再用攻击键刺出）还是现有流程。这是默认的持用规则
     * （{@link BladeProfile#playingAndAlive}）；针对某把武器请询问 {@link #maySharpen(PlayerEntity, BladeProfile)}。
     */
    public static boolean maySharpen(@Nullable PlayerEntity holder) {
        return holder != null && holder.getWorld() != null && HealthModeComponent.isEnabled(holder.getWorld())
                && BladeProfile.playingAndAlive(holder);
    }

    /**
     * Both sides: {@link #maySharpen(PlayerEntity)} for the weapon of {@code profile}, whose own rule says who wields
     * it in the round ({@link BladeProfile#mayWield}; the Vendetta knife's holder is recorded dead by Wathe).
     * 两端通用：针对 {@code profile} 这把武器的 {@link #maySharpen(PlayerEntity)}，由其自身规则说明谁在对局中持用它
     * （{@link BladeProfile#mayWield}；复仇刀的持有者被 Wathe 记为死亡）。
     */
    public static boolean maySharpen(@Nullable PlayerEntity holder, BladeProfile profile) {
        return holder != null && holder.getWorld() != null && HealthModeComponent.isEnabled(holder.getWorld())
                && profile.mayWield(holder);
    }

    /**
     * Both sides, and nothing is changed: whether a press of the use key with {@code hand} right now is the instant
     * sharpening of the main-hand blade ({@link BladeRules#sharpensAtOnce}): the holder sharpens that weapon at once
     * ({@link BladeProfile#sharpensInstantly}), may raise a stance, is not in one, the blade is not cooling down and
     * the traits do not block the holder's weapon action.
     * 两端通用，且不改动任何状态：此刻用 {@code hand} 按下使用键是否就是主手刀刃的“立刻磨好”（{@link BladeRules#sharpensAtOnce}）：
     * 持有者能立刻磨好该武器（{@link BladeProfile#sharpensInstantly}）、可以举起架势、当前不在架势中、刀不在冷却中，并且词条没有
     * 禁用该持有者的武器动作。
     */
    public static boolean sharpensAtOnce(@Nullable PlayerEntity holder, Hand hand) {
        // The cheap switch first: with health mode off nothing else is read. / 先看开销小的开关：血量模式关闭时不再读取别的状态。
        if (hand != Hand.MAIN_HAND || holder == null || holder.getWorld() == null
                || !HealthModeComponent.isEnabled(holder.getWorld())) {
            return false;
        }
        ItemStack stack = holder.getMainHandStack();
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
            BladeProfile profile = BladeProfiles.of(holder.getMainHandStack());
            if (profile != null) {
                BladeStanceComponent.KEY.get(holder).start(profile);
            }
        }
        return true;
    }
}
