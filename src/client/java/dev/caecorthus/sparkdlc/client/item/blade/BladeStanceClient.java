package dev.caecorthus.sparkdlc.client.item.blade;

import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.item.blade.BladeProfile;
import dev.caecorthus.sparkdlc.item.blade.BladeProfiles;
import dev.caecorthus.sparkdlc.item.blade.BladeRules;
import dev.caecorthus.sparkdlc.item.blade.BladeStance;
import dev.caecorthus.sparkdlc.item.blade.BladeStanceComponent;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;

/**
 * The raised stance of a sharpened blade as the client sees it ({@code item.blade.BladeStance}): what every client
 * consumer (the attack key, the use key, the poses, the HUD) asks, and the one piece of client state behind it.
 *
 * <p>For any player the answer is the synced component {@code sparkdlc:blade_stance}, under the health-mode switch.
 * For the local player there is one addition, the <b>expected stance</b>. The server raises a stance when it handles
 * a packet the client has just sent: the release of the use key after a complete charge, or the press of the use key
 * by a holder who sharpens at once. Its first packet about that stance arrives a round trip later, and until then the
 * knife would drop and an attack click would be a plain click. So from the moment the client sends such a packet it
 * treats the blade as raised, for at most {@link BladeClientRules#PREDICTION_TICKS} ticks and only until the server
 * says anything about the stance ({@code BladeStanceComponent.syncsApplied}), whichever comes first; from then on
 * only the component counts. A stab sent during that time reaches the server after the packet that raises the stance,
 * and where the server raised none it is dropped like any other stab outside a stance. The expectation is also given
 * up when the blade leaves the main hand, starts cooling down, or the holder may no longer raise a stance.</p>
 *
 * <p>With health mode off nothing is ever raised or expected here ({@link #isRaised} is false, and both sources of an
 * expectation ask {@code BladeStance.maySharpen} first).</p>
 *
 * 客户端眼中磨好的刀的举刀架势（{@code item.blade.BladeStance}）：所有客户端使用方（攻击键、使用键、姿势、HUD）所问的问题，以及
 * 其背后唯一的一份客户端状态。
 *
 * <p>对任何玩家，答案都是已同步的组件 {@code sparkdlc:blade_stance}，并受血量模式开关约束。对本地玩家另有一项补充：<b>预期架势</b>。
 * 服务端在处理客户端刚刚发出的数据包时举起架势：蓄力完成后松开使用键，或能立刻磨好的持有者按下使用键。它关于该架势的第一个
 * 数据包要经过一次往返才到达，在此之前刀会放下，攻击点击也只会是普通左键。因此从客户端发出这类数据包的那一刻起，它就把刀视为
 * 已举起，最多持续 {@link BladeClientRules#PREDICTION_TICKS} 刻，并且只持续到服务端就架势作出任何表示为止
 * （{@code BladeStanceComponent.syncsApplied}），以先到者为准；此后只以组件为准。这段时间内发出的刺击会在举起架势的数据包之后到达
 * 服务端；若服务端并未举起架势，它会像任何架势之外的刺击一样被丢弃。当刀离开主手、进入冷却，或持有者不再可以举起架势时，预期
 * 同样被放弃。</p>
 *
 * <p>血量模式关闭时，这里永远不会举起或预期任何架势（{@link #isRaised} 为 false，且预期的两个来源都先询问
 * {@code BladeStance.maySharpen}）。</p>
 */
public final class BladeStanceClient {
    private static boolean registered;

    /** Client ticks the expected stance is still shown for; 0 when none is expected. / 预期架势还要显示的客户端刻数；没有预期时为 0。 */
    private static int expectedTicks;
    /** {@code syncsApplied} of the local player's component when the stance was expected. / 预期架势产生时本地玩家组件的 {@code syncsApplied}。 */
    private static int expectedAtSync;
    private static @Nullable BladeProfile expectedProfile;
    private static WeakReference<ClientPlayerEntity> expectedFor = new WeakReference<>(null);
    /**
     * Whether the local player's current use of a blade has met a stance, as of the last client tick: the client's
     * copy of the server's "this charge is spent". / 截至上一个客户端刻，本地玩家当前这次对刀的使用是否遇到过架势：服务端
     * “这次蓄力已用掉”在客户端的对应记录。
     */
    private static boolean useMetStance;

    private BladeStanceClient() {
    }

    /**
     * Registered once from {@code SparkDLCClient#onInitializeClient}, as its last step: the upkeep of the expected
     * stance on the client tick, its two use-key rules as the last {@code UseItemCallback} listener (after the
     * common {@code BladeStance.blocksUse} one and every lock that fails a use), and its reset on disconnect.
     * 由 {@code SparkDLCClient#onInitializeClient} 在最后一个步骤中注册一次：客户端刻上对预期架势的维护、作为最后一个
     * {@code UseItemCallback} 监听器的两条使用键规则（位于公共端的 {@code BladeStance.blocksUse} 监听器以及所有会让使用失败的锁
     * 之后），以及断开连接时的重置。
     */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ClientTickEvents.END_CLIENT_TICK.register(BladeStanceClient::tick);
        UseItemCallback.EVENT.register(BladeStanceClient::onUse);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(BladeStanceClient::reset));
    }

    /**
     * Whether {@code player}'s blade is raised as far as this client shows and acts: the stance of the synced
     * component or, for the local player, the expected stance, and never with health mode off. The caller asks about
     * the stack it draws or uses itself ({@link #isRaisedWith}).
     * 就本客户端的显示与操作而言，{@code player} 的刀是否已举起：已同步组件中的架势，或（对本地玩家）预期架势；血量模式关闭时
     * 永远为否。调用方自行就其绘制或使用的物品堆发问（{@link #isRaisedWith}）。
     */
    public static boolean isRaised(@Nullable PlayerEntity player) {
        if (player == null || player.getWorld() == null) {
            return false;
        }
        return BladeClientRules.raised(HealthModeComponent.isEnabled(player.getWorld()),
                BladeStance.isActive(player), isExpected(player));
    }

    /**
     * {@link #isRaised} for a stack that is a blade ({@code BladeProfiles}); the cheap stack test comes first, so for
     * every other held item nothing else is read. / 针对属于刀刃（{@code BladeProfiles}）的物品堆的 {@link #isRaised}；开销小的
     * 物品判断在前，因此对其他任何手持物都不会再读取别的状态。
     */
    public static boolean isRaisedWith(@Nullable PlayerEntity player, ItemStack blade) {
        return BladeProfiles.of(blade) != null && isRaised(player);
    }

    /**
     * How much of the local player's stance is left, 0 to 1, for the gauge; meaningful while {@link #isRaisedWith}
     * holds for the main-hand stack. / 本地玩家的架势还剩多少（0 到 1），供仪表使用；仅当主手物品堆满足 {@link #isRaisedWith} 时
     * 有意义。
     */
    public static float stanceFill(PlayerEntity player, float partialTick) {
        BladeProfile profile = BladeProfiles.of(player.getMainHandStack());
        boolean active = BladeStance.isActive(player);
        return BladeClientRules.stanceFill(BladeStance.ticksLeft(player), partialTick,
                profile == null ? BladeRules.STANCE_TICKS : profile.stanceTicks(), !active);
    }

    /**
     * Called by {@code client.mixin.item.blade.BladeStanceReleaseMixin} right before the release of the use key is
     * sent, while the item use still runs: a release that completes a charge is where the server raises the stance,
     * so the client expects it from here ({@link BladeClientRules#expectsStanceAtRelease}).
     * 由 {@code client.mixin.item.blade.BladeStanceReleaseMixin} 在发送“松开使用键”之前调用，此时物品使用仍在进行：完成蓄力的松手
     * 正是服务端举起架势的时机，因此客户端从这里开始预期它（{@link BladeClientRules#expectsStanceAtRelease}）。
     */
    public static void onRelease(PlayerEntity releasing) {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (releasing != player || !player.isUsingItem() || player.getActiveHand() != Hand.MAIN_HAND) {
            return;
        }
        ItemStack stack = player.getActiveItem();
        BladeProfile profile = BladeProfiles.of(stack);
        if (profile == null) {
            return;
        }
        if (BladeClientRules.expectsStanceAtRelease(
                BladeStance.maySharpen(player, profile),
                BladeStance.isActive(player),
                useMetStance,
                BladeRules.sharpened(player.getItemUseTime(), profile.windupTicks(player, stack)),
                profile.alwaysReady(player))) {
            expect(player, profile);
        }
    }

    /**
     * The last {@code UseItemCallback} listener, for the local player only (the integrated server fires the same
     * event on its own thread; that is answered with a pass before any client state is read). While a stance is
     * only expected, the main-hand use key is refused as {@code BladeStance.blocksUse} will refuse it. Otherwise a
     * press that is an instant sharpening ({@code BladeStance.sharpensAtOnce}) is where the server raises the stance,
     * so the client expects it from here; the press itself passes on to the weapon's {@code use}.
     * 最后一个 {@code UseItemCallback} 监听器，只针对本地玩家（集成服务端会在自己的线程上触发同一事件；对它在读取任何客户端状态
     * 之前即以 pass 作答）。架势仅为预期时，主手的使用键被拒绝，与之后 {@code BladeStance.blocksUse} 的拒绝一致。否则，属于
     * “立刻磨好”的按键（{@code BladeStance.sharpensAtOnce}）正是服务端举起架势的时机，因此客户端从这里开始预期它；按键本身继续
     * 交给武器的 {@code use}。
     */
    private static TypedActionResult<ItemStack> onUse(PlayerEntity user, World world, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (!world.isClient() || user != MinecraftClient.getInstance().player) {
            return TypedActionResult.pass(stack);
        }
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (isExpected(player)) {
            BladeProfile profile = BladeProfiles.of(stack);
            return BladeClientRules.refusesUse(true, hand == Hand.MAIN_HAND, profile != null,
                    profile != null && profile.raisesInStance(player, stack))
                    ? TypedActionResult.fail(stack) : TypedActionResult.pass(stack);
        }
        if (BladeStance.sharpensAtOnce(player, hand)) {
            BladeProfile profile = BladeProfiles.of(stack);
            if (profile != null) {
                expect(player, profile);
            }
        }
        return TypedActionResult.pass(stack);
    }

    private static void expect(ClientPlayerEntity player, BladeProfile profile) {
        expectedTicks = BladeClientRules.PREDICTION_TICKS;
        expectedAtSync = BladeStanceComponent.KEY.get(player).syncsApplied();
        expectedProfile = profile;
        expectedFor = new WeakReference<>(player);
    }

    /** Whether a stance is expected for {@code player} and the server has not spoken since. / 是否正在为 {@code player} 预期架势，且此后服务端尚未表态。 */
    private static boolean isExpected(PlayerEntity player) {
        return expectedTicks > 0 && expectedFor.get() == player
                && BladeStanceComponent.KEY.get(player).syncsApplied() == expectedAtSync;
    }

    private static void tick(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null) {
            reset();
            return;
        }
        if (expectedTicks > 0) {
            expectedTicks--;
            ItemStack held = player.getMainHandStack();
            if (expectedTicks == 0 || !isExpected(player) || expectedProfile == null || !expectedProfile.matches(held)
                    || player.getItemCooldownManager().isCoolingDown(held.getItem())
                    || !BladeStance.maySharpen(player, expectedProfile)) {
                forgetExpectation();
            }
        }
        boolean usesBlade = player.isUsingItem() && player.getActiveHand() == Hand.MAIN_HAND
                && BladeProfiles.of(player.getActiveItem()) != null;
        useMetStance = usesBlade && (useMetStance || BladeStance.isActive(player));
    }

    private static void forgetExpectation() {
        expectedTicks = 0;
        expectedProfile = null;
        expectedFor = new WeakReference<>(null);
    }

    private static void reset() {
        forgetExpectation();
        useMetStance = false;
    }
}
