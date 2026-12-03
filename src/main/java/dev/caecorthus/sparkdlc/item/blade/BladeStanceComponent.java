package dev.caecorthus.sparkdlc.item.blade;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.util.ExactItemCooldowns;
import net.minecraft.entity.player.ItemCooldownManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;

/**
 * Stable CCA contract {@code sparkdlc:blade_stance} (NEVER_COPY, never saved): the raised stance of a sharpened blade
 * ({@link BladeRules}). {@link #ticksLeft} is how long the stance still lasts, 0 when the player is not in it.
 *
 * <p>The server is the authority. Each server tick it starts the stance when it sees a blade's charge complete (the
 * blade in the hand the mechanic reads, {@link BladeStance#bladeHand}, main or off, has been in use for its profile's
 * windup; once per item use, never while a stance runs, never for a
 * holder who is always ready, and only with the body-health system on for a player who wields the blade in the
 * round, by default one Wathe counts as playing and alive, {@link BladeProfile#mayWield}), counts a running stance down, and ends it when the time is up or the holder no longer keeps it
 * ({@link BladeRules#keepsStance}). A holder who sharpens the weapon at once has it raised by the press of the use
 * key instead, with no item use at all ({@link BladeStance#sharpenAtOnce}). A release of the use key that reaches the server up to two ticks before its own
 * count is full raises the stance as well ({@link #released}): the client counts the charge on its own clock. So does a stab that
 * arrives while such a charge is still held ({@link #stabbed}): the client stabs from the tick its own count is full. The item use itself is left alone: the client may go on holding the use key or
 * let go, the stance does not care. {@link BladeStance#end} ends it from outside (an interrupted item use, a lock), and
 * {@link BladeStance#endAfterAKill} for a blow that costs what a kill costs (only the stance's own stab spares the
 * stance's price).</p>
 *
 * <p><b>Three stabs, and what a stance costs</b> (owner, 2026-12-03). A stance allows
 * {@link BladeRules#STABS_PER_STANCE} accepted stabs ({@link #countStab}, from {@code BladeStrike.accepts}); the
 * server tick after the last one ends it. A stance that ends by anything but a blow that costs a kill (its time
 * running out, its last stab, a lock, a swap, a cancelled use) leaves a cooldown on the item it was raised with,
 * priced by {@link BladeRules#stanceCooldownTicks} from its stabs and the weapon's kill cooldown for the holder
 * ({@link BladeProfile#killCooldownTicks}): 10 s after no stab, 33 % of the kill cooldown per stab. It never shortens
 * a cooldown already running, and nothing is left for a holder who no longer wields the blade in the round or with
 * the body-health system off. A blow that costs a kill leaves only the weapon's own kill cost.</p>
 *
 * <p>Sync: one VarInt, the ticks left, to the owner and to every player tracking them (others see the raised blade),
 * sent when the stance starts, when it ends and every 20 ticks in between. A client counts down between two syncs
 * but never below 1: only the server ends a stance. {@link #syncsApplied} counts the packets a client has applied, so
 * that client code which shows a stance ahead of its first packet knows when the server has answered.</p>
 *
 * 稳定 CCA 契约 {@code sparkdlc:blade_stance}（NEVER_COPY，从不存盘）：磨好的刀的举刀架势（{@link BladeRules}）。
 * {@link #ticksLeft} 为架势剩余的时长，玩家不在架势中时为 0。
 *
 * <p>服务端为权威。每个服务端刻，它在看到某把刀的蓄力完成时开始架势（机制读取的那只手——{@link BladeStance#bladeHand}，主手或
 * 副手——中的刀已持续使用达到其配置的前摇；每次使用只生效
 * 一次，架势进行中不生效，对随时可刺的持有者不生效，并且只在部位血量系统开启、玩家在对局中持用这把刀时生效——默认即被 Wathe 认定在局中存活，{@link BladeProfile#mayWield}），对进行中的
 * 架势倒计时，并在时间耗尽或持有者不再满足保持条件时结束它（{@link BladeRules#keepsStance}）。能立刻磨好武器的持有者则由按下
 * 使用键直接举起架势，完全不经过物品使用（{@link BladeStance#sharpenAtOnce}）。松开使用键的操作若在服务端自身计数
 * 满之前至多两刻到达，同样会举起架势（{@link #released}）：客户端按自己的时钟计蓄力。仍按着这样一次蓄力时到达的刺击也是如此
 * （{@link #stabbed}）：客户端从自己的计数计满的那一刻起就会刺出。物品使用本身不受干预：客户端可以
 * 继续按住使用键，也可以松开，架势与此无关。{@link BladeStance#end} 用于从外部结束它（物品使用被打断、锁定），
 * {@link BladeStance#endAfterAKill} 用于付出击杀代价的一击（只有架势自己的一刺免去架势的价格）。</p>
 *
 * <p><b>三刺，以及架势的代价</b>（所有者，2026-12-03）。一次架势允许 {@link BladeRules#STABS_PER_STANCE} 次被接受的刺击
 * （{@link #countStab}，由 {@code BladeStrike.accepts} 调用）；最后一刺之后的那个服务端刻结束架势。以“付出击杀代价的一击”之外的
 * 任何方式结束的架势（时间耗尽、最后一刺、锁定、换手、物品使用被取消）会在举起它时所用的物品上留下冷却，按
 * {@link BladeRules#stanceCooldownTicks} 由刺击次数与该持有者用这把武器的击杀冷却（{@link BladeProfile#killCooldownTicks}）
 * 计价：一刺未出 10 秒，每刺 33% 的击杀冷却。它从不缩短已在进行的冷却；持有者不再在对局中持用这把刀，或部位血量系统已关闭时，
 * 不留下任何冷却。付出击杀代价的一击只留下武器自身的击杀代价。</p>
 *
 * <p>同步：一个 VarInt，即剩余刻数，发给本人以及所有正在追踪该玩家的玩家（其他人能看到举起的刀），在架势开始、结束时以及
 * 其间每 20 刻发送一次。客户端在两次同步之间自行倒计时，但不会低于 1：只有服务端能结束架势。{@link #syncsApplied} 统计客户端
 * 已应用的同步包数量，使“先于首个同步包显示架势”的客户端代码能够得知服务端已经作答。</p>
 */
public final class BladeStanceComponent implements AutoSyncedComponent, ServerTickingComponent, ClientTickingComponent {
    public static final ComponentKey<BladeStanceComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("blade_stance"),
            BladeStanceComponent.class
    );

    private static final int SYNC_INTERVAL_TICKS = 20;
    /** No stance lasts longer on a client, whatever a packet says. / 无论数据包内容如何，客户端上的架势都不会超过这个时长。 */
    private static final int MAX_SYNCED_TICKS = 20 * 60 * 10;

    private final PlayerEntity player;
    private int ticksLeft;
    /** Server only: the weapon the stance was raised with. / 仅服务端：举起架势时所用的武器。 */
    private @Nullable BladeProfile raised;
    /**
     * Server only: the hand the stance was raised in. Not synced: a client derives it from the stacks
     * ({@link BladeStance#bladeHand}), since the server ends a stance whose hand is no longer that one.
     * 仅服务端：举起架势的那只手。不同步：客户端由物品堆推得（{@link BladeStance#bladeHand}），因为一旦那只手不再是机制读取的手，
     * 服务端就会结束架势。
     */
    private Hand hand = Hand.MAIN_HAND;
    /** Server only: the hotbar slot a main-hand stance was raised from. / 仅服务端：主手架势举起时所在的快捷栏格。 */
    private int slot = -1;
    /**
     * Server only: a copy of the stack the stance was raised with; its item carries the cooldown the stance's end
     * leaves, and its weapon prices it ({@link BladeProfile#killCooldownTicks}).
     * 仅服务端：举起架势时所用物品堆的副本；架势结束时留下的冷却记在其物品上，并按其武器计价
     * （{@link BladeProfile#killCooldownTicks}）。
     */
    private ItemStack raisedStack = ItemStack.EMPTY;
    /** Server only: the stabs accepted in the running stance. / 仅服务端：进行中的架势已接受的刺击次数。 */
    private int stabs;
    /**
     * Server only: how long the blade in the hand the mechanic reads had been in use at the last server tick, -1 when
     * none was. A smaller value than last time is a new item use. / 仅服务端：上一个服务端刻时机制所读那只手中的刀已持续使用的
     * 刻数，没有在使用时为 -1。数值比上次小即表示开始了一次新的使用。
     */
    private int lastUseTicks = -1;
    /** Server only: the current item use already raised (or met) a stance. / 仅服务端：当前这次物品使用已经举起过（或遇到过）架势。 */
    private boolean chargeSpent;
    /** Server only: a stab was accepted since the last server tick. / 仅服务端：自上一个服务端刻以来已接受过一次刺击。 */
    private boolean struck;
    /** Client only: how many sync packets were applied. / 仅客户端：已应用的同步包数量。 */
    private int syncsApplied;

    public BladeStanceComponent(PlayerEntity player) {
        this.player = player;
    }

    public int ticksLeft() {
        return ticksLeft;
    }

    public boolean isActive() {
        return ticksLeft > 0;
    }

    /**
     * Client only: how many sync packets this component has applied since it was created; it changes whenever the
     * server says anything about the stance, also when what it says is what the client already shows.
     * 仅客户端：该组件自创建以来已应用的同步包数量；只要服务端就架势发来任何消息它就会变化，即使内容与客户端当前显示的相同。
     */
    public int syncsApplied() {
        return syncsApplied;
    }

    /**
     * Server only: whether the stance runs and was raised with {@code profile} in {@code hand}.
     * 仅服务端：架势是否正在进行，且是用 {@code hand} 中的 {@code profile} 举起的。
     */
    boolean isRaisedWith(BladeProfile profile, Hand hand) {
        return ticksLeft > 0 && raised == profile && this.hand == hand;
    }

    /**
     * Server only: raises the stance of {@code profile} in {@code hand}, from the selected hotbar slot for the main
     * hand. Does not ask whether a stance may start; its callers do ({@link #serverTick}, {@link #released},
     * {@link BladeStance#sharpenAtOnce}).
     * 仅服务端：在 {@code hand} 中举起 {@code profile} 的架势；主手时记下当前选中的快捷栏格。不判断架势能否开始；那是调用方的职责
     * （{@link #serverTick}、{@link #released}、{@link BladeStance#sharpenAtOnce}）。
     */
    void start(BladeProfile profile, Hand hand) {
        ticksLeft = profile.stanceTicks();
        raised = profile;
        raisedStack = player.getStackInHand(hand).copy();
        stabs = 0;
        this.hand = hand;
        slot = hand == Hand.MAIN_HAND ? player.getInventory().selectedSlot : -1;
        KEY.sync(player);
    }

    /**
     * Server only: ends the stance at once; nothing when there is none. {@code byAKill}: a blow that costs what a
     * kill costs ended it, and the weapon pays that cost itself; otherwise the stance leaves its own cooldown (see the
     * class comment).
     * 仅服务端：立即结束架势；不在架势中时不做任何事。{@code byAKill}：由付出击杀代价的一击结束，该代价由武器自己支付；否则架势
     * 留下它自己的冷却（见类注释）。
     */
    void end(boolean byAKill) {
        if (ticksLeft == 0) {
            return;
        }
        ticksLeft = 0;
        lowered(byAKill);
    }

    /**
     * Server only: ends the stance after a blow of {@code profile} that costs what a kill costs. It is the stance's
     * own kill, paid by the weapon alone, only when {@code ownStab} (a stab its holder aimed, not a replay) and the
     * stance was raised with that weapon; a kill with anything else (a Kunai in the other hand, a replayed blow) lowers
     * the stance at the stance's own price.
     * 仅服务端：在 {@code profile} 的一次付出击杀代价的一击之后结束架势。只有当 {@code ownStab}（持有者亲手瞄准的一刺，而非回放）且
     * 架势正是用这把武器举起时，才算架势自己的击杀、只由武器支付；用其他任何东西完成的击杀（另一只手的苦无、回放的一击）按架势
     * 自己的价格放下架势。
     */
    void endAfterAKill(BladeProfile profile, boolean ownStab) {
        end(ownStab && raised == profile);
    }

    /**
     * Server only: whether the running stance allows another stab ({@link BladeRules#hasStabsLeft}).
     * 仅服务端：进行中的架势是否还允许再刺一次（{@link BladeRules#hasStabsLeft}）。
     */
    boolean hasStabsLeft() {
        return BladeRules.hasStabsLeft(stabs);
    }

    /** Server only: one more stab of the running stance was accepted. / 仅服务端：进行中的架势又接受了一刺。 */
    void countStab() {
        stabs++;
    }

    /** The stance is down ({@code ticksLeft} already 0): clears it, syncs, and prices it. / 架势已放下（{@code ticksLeft} 已为 0）：清空、同步并计价。 */
    private void lowered(boolean byAKill) {
        BladeProfile profile = raised;
        ItemStack blade = raisedStack;
        int stabsTaken = stabs;
        raised = null;
        raisedStack = ItemStack.EMPTY;
        stabs = 0;
        hand = Hand.MAIN_HAND;
        slot = -1;
        KEY.sync(player);
        if (!byAKill) {
            leaveCooldown(profile, blade, stabsTaken);
        }
    }

    /**
     * The cooldown a stance leaves on {@code item} when it ends by anything but a blow that costs a kill
     * ({@link BladeRules#stanceCooldownTicks}). None for a holder who no longer wields the blade in the round (dead,
     * out of the round) or with the body-health system off, and it never shortens a cooldown already running (a
     * shorter one, a parry's floor say, is raised to it).
     * 架势以“付出击杀代价的一击”以外的方式结束时在 {@code item} 上留下的冷却（{@link BladeRules#stanceCooldownTicks}）。持有者已不在
     * 对局中持用这把刀（死亡、离开对局）或部位血量系统已关闭时不留下冷却；它从不缩短已在进行的冷却（更短的冷却，例如格挡的下限，
     * 会被提高到它）。
     */
    private void leaveCooldown(@Nullable BladeProfile profile, ItemStack blade, int stabsTaken) {
        if (!(player instanceof ServerPlayerEntity holder) || profile == null || blade.isEmpty()
                || !HealthModeComponent.isEnabled(holder.getWorld()) || !profile.mayWield(holder)) {
            return;
        }
        Item item = blade.getItem();
        ItemCooldownManager cooldowns = holder.getItemCooldownManager();
        int ticks = BladeRules.stanceCooldownTicks(stabsTaken, profile.killCooldownTicks(holder, blade));
        if (ticks <= 0) {
            return;
        }
        int running = ExactItemCooldowns.remainingTicks(cooldowns, item);
        if (running <= 0) {
            // Through vanilla's set, as a kill's cooldown is, so the same duration hooks apply.
            // 与击杀的冷却一样经由原版 set 写入，因此同样的时长钩子照常生效。
            cooldowns.set(item, ticks);
        } else if (running < ticks) {
            // A shorter cooldown is running (a parry's floor, say): lengthened in place, so its entry, and any forced
            // part tracked on it, stays. / 正在进行的冷却更短（例如格挡的下限）：原地延长，其条目及其上记录的强制部分得以保留。
            ExactItemCooldowns.raiseInPlace(holder, item, ticks);
        }
    }

    /**
     * Server only: takes this server tick's one stab. False when a stab was already accepted since the last tick.
     * 仅服务端：占用本服务端刻唯一的一次刺击。自上一刻以来已接受过刺击时返回 false。
     */
    boolean takeStrike() {
        if (struck) {
            return false;
        }
        struck = true;
        return true;
    }

    boolean struckThisTick() {
        return struck;
    }

    @Override
    public void serverTick() {
        struck = false;
        if (!(player instanceof ServerPlayerEntity holder)) {
            return;
        }
        // Only a use in the hand the mechanic reads charges: with a blade in each hand that is the main hand.
        // 只有机制读取的那只手中的使用才算蓄力：两只手都持刀时即主手。
        Hand bladeHand = BladeStance.bladeHand(holder);
        ItemStack used = holder.isUsingItem() && holder.getActiveHand() == bladeHand
                ? holder.getActiveItem() : ItemStack.EMPTY;
        BladeProfile usedBlade = BladeProfiles.of(used);
        int useTicks = usedBlade == null ? -1 : holder.getItemUseTime();
        if (useTicks < 0 || useTicks < lastUseTicks) {
            // No blade in use, or a use younger than the one seen last tick: a new charge may raise a stance again.
            // 没有在使用刀，或这次使用比上一刻看到的更“年轻”：新的蓄力可以再次举起架势。
            chargeSpent = false;
        }
        lastUseTicks = useTicks;
        boolean sharpened = usedBlade != null
                && BladeRules.sharpened(useTicks, usedBlade.windupTicks(holder, used));
        if (ticksLeft > 0) {
            if (sharpened) {
                // A charge that completes under a running stance raises nothing later either.
                // 在架势进行期间完成的蓄力，之后同样不会再举起架势。
                chargeSpent = true;
            }
            // Over when the holder no longer keeps it, or spent once its last stab was accepted (since the last tick).
            // 持有者不再满足保持条件时结束；其最后一刺（自上一刻以来）被接受后即用尽。
            if (!keeps(holder) || !hasStabsLeft()) {
                end(false);
                return;
            }
            ticksLeft = BladeRules.tickDown(ticksLeft);
            if (ticksLeft == 0) {
                lowered(false);
            } else if (ticksLeft % SYNC_INTERVAL_TICKS == 0) {
                KEY.sync(player);
            }
            return;
        }
        if (usedBlade != null && BladeRules.raises(sharpened, chargeSpent, false, usedBlade.alwaysReady(holder))
                && BladeStance.maySharpen(holder, usedBlade)) {
            chargeSpent = true;
            start(usedBlade, bladeHand);
        }
    }

    /**
     * Server only, called right before an ordinary release of the use key ends the item use
     * ({@code LivingEntity.stopUsingItem}): a charge the server counts as complete at a release
     * ({@link BladeRules#sharpenedAtRelease}) raises the stance now, under the same conditions as in the tick.
     * 仅服务端，在正常松开使用键结束物品使用之前调用（{@code LivingEntity.stopUsingItem}）：服务端在松手时判定为已完成的蓄力
     * （{@link BladeRules#sharpenedAtRelease}）此刻举起架势，条件与服务端刻中相同。
     */
    void released() {
        if (!(player instanceof ServerPlayerEntity holder) || !holder.isUsingItem()
                || holder.getActiveHand() != BladeStance.bladeHand(holder)) {
            return;
        }
        ItemStack used = holder.getActiveItem();
        BladeProfile usedBlade = BladeProfiles.of(used);
        if (usedBlade == null) {
            return;
        }
        boolean sharpened = BladeRules.sharpenedAtRelease(holder.getItemUseTime(),
                usedBlade.windupTicks(holder, used));
        if (BladeRules.raises(sharpened, chargeSpent, ticksLeft > 0, usedBlade.alwaysReady(holder))
                && BladeStance.maySharpen(holder, usedBlade)) {
            chargeSpent = true;
            start(usedBlade, holder.getActiveHand());
        }
    }

    /**
     * Server only, called when a stab with {@code profile} from {@code hand} arrives while no stance runs
     * ({@link BladeStrike#accepts}). A client stabs from the tick its own count of a held charge is full, while this
     * component ticks before the player does and so raises the stance one tick after the server's count is: that
     * stab can be here first. It stands for the release it would have followed: a charge of that blade, in that hand,
     * that would be complete at a release raises the stance now ({@link #released}, the same tolerance and the same
     * conditions). Any other stab finds everything as it was.
     * 仅服务端，在没有架势时收到用 {@code hand} 中的 {@code profile} 刺出的一刺时调用（{@link BladeStrike#accepts}）。客户端从
     * 自己对按住的蓄力计满的那一刻起就会刺出，而本组件先于玩家执行刻，因此要在服务端计数满之后再过一刻才举起架势：那一刺可能
     * 先到。它代表它本应跟随的那次松手：那只手中那把刀的蓄力若在松手时算完成，则此刻举起架势（{@link #released}，同样的宽限
     * 与条件）。其他任何刺击都不会改变任何状态。
     */
    void stabbed(BladeProfile profile, Hand hand) {
        if (ticksLeft == 0 && player.isUsingItem() && player.getActiveHand() == hand
                && profile.matches(player.getActiveItem())) {
            released();
        }
    }

    private boolean keeps(ServerPlayerEntity holder) {
        ItemStack held = holder.getStackInHand(hand);
        // The stance belongs to its hand, not to one stack: a swap that moves the blade to the other hand ends it, and
        // so does a blade put into the main hand over an off-hand stance (the main hand wins, BladeStance.bladeHand).
        // 架势属于它的那只手，而不是某一个物品堆：换手把刀移到另一只手会结束它；副手架势期间主手拿起一把刀同样会结束它
        // （主手优先，BladeStance.bladeHand）。
        return BladeRules.keepsStance(
                HealthModeComponent.isEnabled(holder.getWorld()),
                raised != null && raised.mayWield(holder),
                raised != null && raised.matches(held) && BladeStance.bladeHand(holder) == hand,
                hand == Hand.OFF_HAND || holder.getInventory().selectedSlot == slot,
                holder.getItemCooldownManager().isCoolingDown(held.getItem()));
    }

    @Override
    public void clientTick() {
        if (ticksLeft > 1) {
            ticksLeft--;
        }
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        buf.writeVarInt(ticksLeft);
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        ticksLeft = Math.max(0, Math.min(MAX_SYNCED_TICKS, buf.readVarInt()));
        syncsApplied++;
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        // Never saved: a stance does not survive a relog. / 从不存盘：架势不会在重新登录后保留。
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
    }
}
