package dev.caecorthus.sparkdlc.role.civilian.toxicologist;

import java.util.function.IntPredicate;

/**
 * Pure decisions for Blue Vitriol targets and blue-item delivery. No Minecraft types, so the same answer is computed
 * from synced data on the client (prediction) and on the server (authority).
 * 蓝矾目标与蓝毒道具发放的纯判定。不依赖 Minecraft 类型；客户端（预测）与服务端（权威）用同步数据得出相同结论。
 */
public final class ToxicologistBlueItemRules {
    public static final int NO_SLOT = -1;

    public enum BlockTarget {
        NONE,
        PLATE,
        BED
    }

    public enum StackTarget {
        NONE,
        FOOD,
        CAPSULE
    }

    private ToxicologistBlueItemRules() {
    }

    public static BlockTarget blockTarget(boolean foodPlatter, boolean trimmedBed) {
        if (foodPlatter) {
            return BlockTarget.PLATE;
        }
        return trimmedBed ? BlockTarget.BED : BlockTarget.NONE;
    }

    /**
     * True when Blue Vitriol takes over a block use. A blacklisted block is left to Wathe's own FAIL, and anything
     * else passes so the block's normal interaction (eating from a plate, sleeping) still runs. Owner 2026-11-30: use
     * never reads the role, so the rule has no "is a Toxicologist" input; whoever holds the vitriol can use it.
     * 为 true 时由蓝矾接管方块交互。黑名单方块交给 Wathe 自己返回 FAIL；其余情况放行，保留餐盘取食、睡觉等原交互。
     * owner 2026-11-30：使用从不读取身份，因此本规则没有“是否毒理学家”这一输入；谁持有蓝矾谁就能用。
     */
    public static boolean shouldHandleBlockUse(
            boolean holdingVitriol,
            BlockTarget target,
            boolean interactionBlacklisted,
            boolean playingAndAlive,
            boolean spectator
    ) {
        return holdingVitriol
                && target != BlockTarget.NONE
                && !interactionBlacklisted
                && playingAndAlive
                && !spectator;
    }

    /**
     * Only native Wathe poison can be converted; blue-only or clean stacks are not targets, so the click falls back to
     * vanilla slot handling.
     * 只有 Wathe 原生毒可以转化；只带蓝毒或无毒的物品不是目标，点击会回落到原版格子逻辑。
     */
    public static StackTarget stackTarget(
            boolean foodOrDrink,
            boolean nativePoisoned,
            boolean filledCapsule,
            boolean capsuleContentsNativePoisoned
    ) {
        if (filledCapsule) {
            return capsuleContentsNativePoisoned ? StackTarget.CAPSULE : StackTarget.NONE;
        }
        return foodOrDrink && nativePoisoned ? StackTarget.FOOD : StackTarget.NONE;
    }

    /**
     * Slot for a bought stack among {@code slots}, the shown slots in delivery order (the hotbar, then the limited
     * inventory's second row while it applies): first merge into an equal, non-full stack in any of them, else the
     * first empty one, else {@link #NO_SLOT}. Wathe's default delivery only uses empty slots, which would waste a slot
     * per purchase of a stackable item.
     * 购买物品在 {@code slots}（按交付顺序排列的显示栏位：快捷栏，受限物品栏生效时再加第二行）中放入的格子：优先合并到其中
     * 相同且未满的堆叠，否则放入第一个空格，都没有则返回 NO_SLOT。Wathe 默认只放空格，可堆叠物品每买一次就会多占一格。
     */
    public static int deliverySlot(int[] slots, IntPredicate canMergeInto, IntPredicate isEmpty) {
        for (int slot : slots) {
            if (canMergeInto.test(slot)) {
                return slot;
            }
        }
        for (int slot : slots) {
            if (isEmpty.test(slot)) {
                return slot;
            }
        }
        return NO_SLOT;
    }
}
