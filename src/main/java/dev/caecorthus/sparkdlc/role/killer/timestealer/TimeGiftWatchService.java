package dev.caecorthus.sparkdlc.role.killer.timestealer;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.ExactItemCooldowns;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.TypedActionResult;

/**
 * Server-side Gift Watch use flow (owner decision 2026-10-05), the Clock's flow without its Seeker seam: gates, the
 * same 7-block ray, the gift, its own authoritative {@code GiftReadyAt} cooldown, feedback and replay. CONSUME on a
 * committed gift, FAIL otherwise, never SUCCESS (a success would broadcast an arm swing). A refusal costs nothing and
 * shows one generic owner-only line; the cooldown is written only after {@link TimeGiftRuntime#give} committed.
 * Aimed at a player whose time is being stolen, the use cancels that theft instead of starting a gift (owner
 * 2026-12-14, "赠时怀表现在对被窃时的玩家使用可以取消这次窃时"; {@link TimeTheftRuntime#cancel}): one use, one effect,
 * with the same 45 s cooldown, an owner-only line of its own and a replay line flagged {@link #REPLAY_CANCEL_KEY}.
 * 服务端赠时怀表使用流程（所有者决定 2026-10-05），即去掉搜寻者接缝的时钟流程：判定、同样的 7 格射线、赠时、独立的权威
 * {@code GiftReadyAt} 冷却、反馈与回放。成功赠时返回 CONSUME，其余返回 FAIL，绝不返回 SUCCESS（SUCCESS 会广播挥手动作）。
 * 被拒绝不付出任何代价，只显示一条仅所有者可见的通用提示；只有在 {@link TimeGiftRuntime#give} 提交之后才写入冷却。
 * 对准时间正被窃取的玩家时，这次使用改为取消该窃时而不开始赠时（所有者 2026-12-14，“赠时怀表现在对被窃时的玩家使用可以
 * 取消这次窃时”；{@link TimeTheftRuntime#cancel}）：一次使用只有一种效果，冷却同为 45 秒，有自己的仅所有者可见提示，
 * 回放记录带 {@link #REPLAY_CANCEL_KEY} 标记。
 */
public final class TimeGiftWatchService {
    static final String GIFTED_KEY = "message.sparkdlc.time_stealer.gifted";
    static final String NO_TARGET_KEY = "message.sparkdlc.time_stealer.gift_no_target";
    static final String CANCELLED_KEY = "message.sparkdlc.time_stealer.gift_cancelled_theft";
    /**
     * Replay payload flag of a Gift Watch use that cancelled a theft (a byte, 1); absent on a gift and on every record
     * written before 2026-12-14.
     * 取消了窃时的赠时怀表使用在回放载荷中的标记（byte，1）；赠时记录与 2026-12-14 之前的所有记录都没有它。
     */
    static final String REPLAY_CANCEL_KEY = "cancel";

    private TimeGiftWatchService() {
    }

    public static TypedActionResult<ItemStack> use(ServerPlayerEntity user, ItemStack stack) {
        if (user == null || user.getWorld().isClient()) {
            return TypedActionResult.consume(stack);
        }
        TimeStealerPlayerComponent state = TimeStealerPlayerComponent.KEY.get(user);
        if (!TimeStealerTargeting.canUseGift(user, stack)) {
            restoreDisplayedCooldown(user, stack, state);
            return refuse(user, stack);
        }
        // Players the giver may not affect are filtered before the nearest pick, so they are transparent. A player under
        // a theft is a target even while being gifted: the watch cancels the theft on him.
        // 赠予者无法影响的玩家在选取最近者之前就被过滤，因此对射线透明。正被窃时的玩家即使在受赠中也是目标：怀表会取消他身上的窃时。
        ServerPlayerEntity target = ClockGeometry.findTarget(user, TimeStealerRules.CLOCK_RANGE,
                user.getServerWorld().getPlayers(), candidate -> TimeStealerTargeting.canCancelTheft(user, candidate)
                        || TimeStealerTargeting.canGift(user, candidate));
        if (target == null) {
            return refuse(user, stack);
        }
        boolean cancel = TimeStealerTargeting.canCancelTheft(user, target);
        if (cancel ? !TimeTheftRuntime.cancel(target) : !TimeGiftRuntime.give(target, user)) {
            return refuse(user, stack);
        }

        // Committed: only now is the cooldown written. / 已提交：此时才写入冷却。
        state.setGiftReadyAt(user.getWorld().getTime() + TimeStealerRules.GIFT_COOLDOWN_TICKS);
        showCooldown(user, stack.getItem(), TimeStealerRules.GIFT_COOLDOWN_TICKS);
        user.sendMessage(Text.translatable(cancel ? CANCELLED_KEY : GIFTED_KEY), true);
        NbtCompound replay = new NbtCompound();
        if (cancel) {
            replay.putBoolean(REPLAY_CANCEL_KEY, true);
        }
        GameRecordManager.recordItemUse(user, TimeStealerRules.GIFT_WATCH_ID, target, replay);
        return TypedActionResult.consume(stack);
    }

    /** No cooldown, one generic owner-only line. / 不写冷却，只给一条仅所有者可见的通用提示。 */
    private static TypedActionResult<ItemStack> refuse(ServerPlayerEntity user, ItemStack stack) {
        user.sendMessage(Text.translatable(NO_TARGET_KEY), true);
        return TypedActionResult.fail(stack);
    }

    /**
     * Same repair as the Clock's: reaching here inside {@code GiftReadyAt} means the display was shortened elsewhere,
     * so a refusal due to the deadline alone rewrites the display to the authoritative remaining ticks.
     * 与时钟相同的修复：在 {@code GiftReadyAt} 之前到达这里说明显示冷却已被其他机制缩短，因此仅由截止 tick 造成的拒绝
     * 会把显示冷却重写为权威剩余值。
     */
    private static void restoreDisplayedCooldown(ServerPlayerEntity user, ItemStack stack,
                                                 TimeStealerPlayerComponent state) {
        Item watch = stack.getItem();
        long remaining = state.giftReadyAt() - user.getWorld().getTime();
        if (remaining <= 0L || user.getItemCooldownManager().isCoolingDown(watch)
                || !TimeStealerTargeting.canUseGiftWhenReady(user, stack)) {
            return;
        }
        showCooldown(user, watch, (int) Math.min(Integer.MAX_VALUE, remaining));
    }

    /**
     * Holder's per-tick upkeep, as for the Clock: the slot never shows less than {@code GiftReadyAt}, exact writes only.
     * 持有者每 tick 维护，与时钟相同：栏位显示绝不少于 {@code GiftReadyAt}，仅用精确写入。
     */
    static void keepDisplayedCooldown(ServerPlayerEntity user) {
        Item watch = SparkDlcItems.timeStealerGiftWatch();
        long remaining = TimeStealerPlayerComponent.KEY.get(user).giftReadyAt() - user.getWorld().getTime();
        if (TimeStealerRules.clockDisplayLags(remaining, ExactItemCooldowns.remainingTicks(user, watch))) {
            SparkTraitsApi.setExactItemCooldownRemaining(user, watch, (int) Math.min(Integer.MAX_VALUE, remaining));
        }
    }

    /**
     * The trait API's exact write, which performs the vanilla set itself.
     * 词条 API 的精确写入，由它自行完成原版写入。
     */
    static void showCooldown(ServerPlayerEntity user, Item watch, int ticks) {
        SparkTraitsApi.setExactItemCooldownRemaining(user, watch, ticks);
    }
}
