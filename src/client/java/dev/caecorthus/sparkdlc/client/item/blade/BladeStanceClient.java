package dev.caecorthus.sparkdlc.client.item.blade;

import dev.caecorthus.sparkdlc.health.BodyPoolCoverage;
import dev.caecorthus.sparkdlc.item.blade.BladeProfile;
import dev.caecorthus.sparkdlc.item.blade.BladeProfiles;
import dev.caecorthus.sparkdlc.item.blade.BladeRules;
import dev.caecorthus.sparkdlc.item.blade.BladeStance;
import dev.caecorthus.sparkdlc.item.blade.BladeStanceComponent;
import dev.caecorthus.sparkdlc.item.blade.BladeTooltips;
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
 * up when the blade leaves the hand it was expected in, that hand is no longer the one the mechanic reads, the blade
 * starts cooling down, or the holder may no longer raise a stance.</p>
 *
 * <p>The third source sends no packet: a charge that completes while the use key is still held is raised by the
 * server's own tick. The client expects that stance on the tick its own count of the charge is first full
 * ({@link BladeClientRules#expectsStanceAtCharge}, once per item use), because vanilla drains the attack presses of
 * an item use and a click in that round trip would otherwise do nothing at all. The stab such a click sends may
 * reach the server before its tick has raised the stance; the server then raises it at the stab, as it would at a
 * release ({@code BladeStanceComponent.stabbed}). A press that finds no target is still a swing and nothing else:
 * during the item use vanilla runs no attack, and after it the press is swallowed ({@link BladeStanceInput}).</p>
 *
 * <p>Hands (owner, 2026-12-01): the raised blade is the one in {@code BladeStance.bladeHand}, the main hand or, when
 * only it holds a blade, the off hand; the synced component carries no hand, because the server ends any stance whose
 * hand is no longer that one, so every client finds the raised hand from the stacks it already sees
 * ({@link #isRaisedIn}, {@link #raisedBlade}).</p>
 *
 * <p>With health mode off nothing is ever raised or expected here ({@link #isRaised} is false, and every source of an
 * expectation asks {@code BladeStance.maySharpen} first).</p>
 *
 * 客户端眼中磨好的刀的举刀架势（{@code item.blade.BladeStance}）：所有客户端使用方（攻击键、使用键、姿势、HUD）所问的问题，以及
 * 其背后唯一的一份客户端状态。
 *
 * <p>对任何玩家，答案都是已同步的组件 {@code sparkdlc:blade_stance}，并受血量模式开关约束。对本地玩家另有一项补充：<b>预期架势</b>。
 * 服务端在处理客户端刚刚发出的数据包时举起架势：蓄力完成后松开使用键，或能立刻磨好的持有者按下使用键。它关于该架势的第一个
 * 数据包要经过一次往返才到达，在此之前刀会放下，攻击点击也只会是普通左键。因此从客户端发出这类数据包的那一刻起，它就把刀视为
 * 已举起，最多持续 {@link BladeClientRules#PREDICTION_TICKS} 刻，并且只持续到服务端就架势作出任何表示为止
 * （{@code BladeStanceComponent.syncsApplied}），以先到者为准；此后只以组件为准。这段时间内发出的刺击会在举起架势的数据包之后到达
 * 服务端；若服务端并未举起架势，它会像任何架势之外的刺击一样被丢弃。当刀离开预期它的那只手、那只手不再是机制读取的手、刀进入
 * 冷却，或持有者不再可以举起架势时，预期同样被放弃。</p>
 *
 * <p>第三个来源不发送任何数据包：仍按着使用键时完成的蓄力，由服务端自身的刻举起架势。客户端在自己的蓄力计数首次计满的那一刻
 * 预期该架势（{@link BladeClientRules#expectsStanceAtCharge}，每次物品使用一次），因为原版会取走物品使用期间的攻击按键，
 * 否则这次往返中的点击什么都不会做。这样的点击所发出的刺击可能先于服务端举起架势的那一刻到达；服务端此时会在刺击到达时举起
 * 架势，与松手时相同（{@code BladeStanceComponent.stabbed}）。找不到目标的按下仍然只是一次挥手：物品使用期间原版不执行攻击，
 * 使用结束后这次按下会被吞掉（{@link BladeStanceInput}）。</p>
 *
 * <p>手（所有者，2026-12-01）：举起的刀是 {@code BladeStance.bladeHand} 中的那把——主手，或只有副手持刀时的副手；同步组件不携带
 * 手，因为一旦架势所在的手不再是那只手，服务端就会结束它，所以每个客户端都能从已经看到的物品堆推得举起的手（{@link #isRaisedIn}、
 * {@link #raisedBlade}）。</p>
 *
 * <p>血量模式关闭时，这里永远不会举起或预期任何架势（{@link #isRaised} 为 false，且预期的每个来源都先询问
 * {@code BladeStance.maySharpen}）。</p>
 */
public final class BladeStanceClient {
    private static boolean registered;

    /** Client ticks the expected stance is still shown for; 0 when none is expected. / 预期架势还要显示的客户端刻数；没有预期时为 0。 */
    private static int expectedTicks;
    /** {@code syncsApplied} of the local player's component when the stance was expected. / 预期架势产生时本地玩家组件的 {@code syncsApplied}。 */
    private static int expectedAtSync;
    private static @Nullable BladeProfile expectedProfile;
    /** The hand the expected stance is raised in. / 预期架势所在的那只手。 */
    private static Hand expectedHand = Hand.MAIN_HAND;
    private static WeakReference<ClientPlayerEntity> expectedFor = new WeakReference<>(null);
    /**
     * Whether the local player's current use of a blade has met a stance, as of the last client tick: the client's
     * copy of the server's "this charge is spent". / 截至上一个客户端刻，本地玩家当前这次对刀的使用是否遇到过架势：服务端
     * “这次蓄力已用掉”在客户端的对应记录。
     */
    private static boolean useMetStance;
    /**
     * How long the local player's blade had been in use at the last client tick, -1 when none was; and whether that
     * use already made the client expect a stance from its completed charge ({@link BladeClientRules#expectsStanceAtCharge}).
     * 上一个客户端刻时本地玩家的刀已持续使用的刻数，没有在使用时为 -1；以及这次使用是否已经让客户端因蓄力完成而预期过架势
     * （{@link BladeClientRules#expectsStanceAtCharge}）。
     */
    private static int lastUseTicks = -1;
    private static boolean chargeExpected;

    private BladeStanceClient() {
    }

    /**
     * Registered once from {@code SparkDLCClient#onInitializeClient}, as its last step: the upkeep of the expected
     * stance on the client tick, its two use-key rules as the last {@code UseItemCallback} listener (after the
     * common {@code BladeStance.blocksUse} one and every lock that fails a use), its reset on disconnect, and how the
     * blades' tooltips read the health-mode switch ({@code BladeTooltips}).
     * 由 {@code SparkDLCClient#onInitializeClient} 在最后一个步骤中注册一次：客户端刻上对预期架势的维护、作为最后一个
     * {@code UseItemCallback} 监听器的两条使用键规则（位于公共端的 {@code BladeStance.blocksUse} 监听器以及所有会让使用失败的锁
     * 之后）、断开连接时的重置，以及各把刀的提示读取血量模式开关的方式（{@code BladeTooltips}）。
     */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ClientTickEvents.END_CLIENT_TICK.register(BladeStanceClient::tick);
        UseItemCallback.EVENT.register(BladeStanceClient::onUse);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(BladeStanceClient::reset));
        // The blades' "how to stab" tooltip line follows health mode for the local player: the synced switch of the
        // client's world, or a coverage rule on synced state (BladeTooltips, BodyPoolCoverage).
        // 各把刀提示中“如何刺出”的一行跟随血量模式对本地玩家是否开启：客户端所在世界已同步的开关，或基于同步状态的覆盖规则
        // （BladeTooltips、BodyPoolCoverage）。
        BladeTooltips.installClientHealthMode(() -> {
            MinecraftClient client = MinecraftClient.getInstance();
            return client.player != null && BodyPoolCoverage.healthModeFor(client.player);
        });
    }

    /**
     * Whether {@code player}'s blade is raised as far as this client shows and acts: the stance of the synced
     * component or, for the local player, the expected stance, and never with health mode off. The caller asks about
     * the hand and stack it draws or uses itself ({@link #isRaisedIn}).
     * 就本客户端的显示与操作而言，{@code player} 的刀是否已举起：已同步组件中的架势，或（对本地玩家）预期架势；血量模式关闭时
     * 永远为否。调用方自行就其绘制或使用的手与物品堆发问（{@link #isRaisedIn}）。
     */
    public static boolean isRaised(@Nullable PlayerEntity player) {
        if (player == null || player.getWorld() == null) {
            return false;
        }
        return BladeClientRules.raised(BodyPoolCoverage.healthModeFor(player),
                BladeStance.isActive(player), isExpected(player));
    }

    /**
     * {@link #isRaised} for {@code shown}, the stack drawn or used in {@code hand}: it is a blade
     * ({@code BladeProfiles}) and {@code hand} is the one the mechanic reads for that player
     * ({@code BladeStance.bladeHand}, from the real stacks; with a blade in each hand only the main hand is ever
     * raised). The cheap stack test comes first, so for every other held item nothing else is read.
     * 针对 {@code hand} 中所绘制或使用的物品堆 {@code shown} 的 {@link #isRaised}：它是刀刃（{@code BladeProfiles}），且
     * {@code hand} 是机制为该玩家读取的那只手（{@code BladeStance.bladeHand}，按真实物品堆；两只手都持刀时只会举起主手）。开销小的
     * 物品判断在前，因此对其他任何手持物都不会再读取别的状态。
     */
    public static boolean isRaisedIn(@Nullable PlayerEntity player, Hand hand, ItemStack shown) {
        return BladeProfiles.of(shown) != null && player != null && BladeStance.bladeHand(player) == hand
                && isRaised(player);
    }

    /**
     * The raised blade of {@code player}, the stack in {@code BladeStance.bladeHand}, or an empty stack when nothing
     * is raised. / {@code player} 举起的刀，即 {@code BladeStance.bladeHand} 中的物品堆；没有举起任何东西时为空物品堆。
     */
    public static ItemStack raisedBlade(@Nullable PlayerEntity player) {
        if (player == null) {
            return ItemStack.EMPTY;
        }
        Hand hand = BladeStance.bladeHand(player);
        ItemStack stack = player.getStackInHand(hand);
        return isRaisedIn(player, hand, stack) ? stack : ItemStack.EMPTY;
    }

    /**
     * How much of the local player's stance is left, 0 to 1, for the gauge; meaningful while {@link #raisedBlade}
     * is not empty. / 本地玩家的架势还剩多少（0 到 1），供仪表使用；仅当 {@link #raisedBlade} 不为空时有意义。
     */
    public static float stanceFill(PlayerEntity player, float partialTick) {
        BladeProfile profile = BladeProfiles.of(BladeStance.bladeStack(player));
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
        // The release of the hand the mechanic reads, main or off (the server's BladeStanceComponent.released asks
        // the same). / 机制读取的那只手（主手或副手）的松手（服务端 BladeStanceComponent.released 问的也是这个）。
        if (releasing != player || !player.isUsingItem() || player.getActiveHand() != BladeStance.bladeHand(player)) {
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
            expect(player, profile, player.getActiveHand());
        }
    }

    /**
     * The last {@code UseItemCallback} listener, for the local player only (the integrated server fires the same
     * event on its own thread; that is answered with a pass before any client state is read). While a stance is
     * only expected, a blade's use key is refused as {@code BladeStance.blocksUse} will refuse it. Otherwise a
     * press that is an instant sharpening ({@code BladeStance.sharpensAtOnce}) is where the server raises the stance,
     * so the client expects it from here; the press itself passes on to the weapon's {@code use}.
     * 最后一个 {@code UseItemCallback} 监听器，只针对本地玩家（集成服务端会在自己的线程上触发同一事件；对它在读取任何客户端状态
     * 之前即以 pass 作答）。架势仅为预期时，刀的使用键被拒绝，与之后 {@code BladeStance.blocksUse} 的拒绝一致。否则，属于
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
            return BladeClientRules.refusesUse(true, profile != null,
                    profile != null && profile.alwaysReady(player),
                    profile != null && profile.raisesInStance(player, stack))
                    ? TypedActionResult.fail(stack) : TypedActionResult.pass(stack);
        }
        if (BladeStance.sharpensAtOnce(player, hand)) {
            BladeProfile profile = BladeProfiles.of(stack);
            if (profile != null) {
                expect(player, profile, hand);
            }
        }
        return TypedActionResult.pass(stack);
    }

    private static void expect(ClientPlayerEntity player, BladeProfile profile, Hand hand) {
        expectedTicks = BladeClientRules.PREDICTION_TICKS;
        expectedAtSync = BladeStanceComponent.KEY.get(player).syncsApplied();
        expectedProfile = profile;
        expectedHand = hand;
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
            ItemStack held = player.getStackInHand(expectedHand);
            if (expectedTicks == 0 || !isExpected(player) || expectedProfile == null || !expectedProfile.matches(held)
                    || BladeStance.bladeHand(player) != expectedHand
                    || player.getItemCooldownManager().isCoolingDown(held.getItem())
                    || !BladeStance.maySharpen(player, expectedProfile)) {
                forgetExpectation();
            }
        }
        ItemStack used = player.isUsingItem() && player.getActiveHand() == BladeStance.bladeHand(player)
                ? player.getActiveItem() : ItemStack.EMPTY;
        BladeProfile usedBlade = BladeProfiles.of(used);
        boolean usesBlade = usedBlade != null;
        useMetStance = usesBlade && (useMetStance || BladeStance.isActive(player));
        int useTicks = usesBlade ? player.getItemUseTime() : -1;
        if (useTicks < 0 || useTicks < lastUseTicks) {
            // No blade in use, or a use younger than the one seen last tick: a new charge (the server's
            // BladeStanceComponent.serverTick asks the same). / 没有在使用刀，或这次使用比上一刻看到的更“年轻”：一次新的蓄力
            // （服务端 BladeStanceComponent.serverTick 问的也是这个）。
            chargeExpected = false;
        }
        lastUseTicks = useTicks;
        // The charge completes while the use key is still held: the server raises the stance in its own tick, so the
        // client expects it from this tick on and the next attack press already stabs (the server takes such a stab
        // as the release it stands for, BladeStanceComponent.stabbed).
        // 蓄力在仍按着使用键时完成：服务端在自身的刻中举起架势，因此客户端从这一刻起预期它，下一次攻击按键就已经刺出（服务端把
        // 这样的一刺当作它所代表的松手，BladeStanceComponent.stabbed）。
        if (usesBlade && BladeClientRules.expectsStanceAtCharge(
                chargeExpected,
                BladeStance.maySharpen(player, usedBlade),
                BladeStance.isActive(player),
                useMetStance,
                BladeRules.sharpened(useTicks, usedBlade.windupTicks(player, used)),
                usedBlade.alwaysReady(player))) {
            chargeExpected = true;
            expect(player, usedBlade, player.getActiveHand());
        }
    }

    private static void forgetExpectation() {
        expectedTicks = 0;
        expectedProfile = null;
        expectedHand = Hand.MAIN_HAND;
        expectedFor = new WeakReference<>(null);
    }

    private static void reset() {
        forgetExpectation();
        useMetStance = false;
        lastUseTicks = -1;
        chargeExpected = false;
    }
}
