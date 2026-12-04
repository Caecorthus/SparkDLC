package dev.caecorthus.sparkdlc.navigation;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.item.sparekey.SpareKeyItem;
import dev.caecorthus.sparkdlc.item.sparekey.SpareKeyRules;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * One player's exact budget of limited door openings for route planning, captured once per query from the public
 * inventory. A closed key-locked room door costs one Spare Key point or one Key Fish; a closed train door costs three
 * points of a single key or one fish. Free openings (hand use, a matching room key, the master keys, role abilities)
 * never draw on this budget at all, and nothing here performs an interaction or changes an item.
 * 一名玩家受限开门能力的精确预算，供路线规划使用，每次查询时从公开背包捕获一次。关着的上锁房门消耗 1 点备用钥匙或
 * 一条钥匙鱼；关着的列车门消耗同一把钥匙的 3 点或一条鱼。免费开门方式（徒手、匹配的房间钥匙、万能钥匙、职业能力）
 * 完全不消耗此预算。这里从不执行交互，也不改动任何物品。
 *
 * <p>Feasibility of spending {@code rooms} room entries and {@code trains} train entries: fish pay for train doors
 * first (they are the expensive ones) and the rest cover room doors — {@code t' = max(0, trains - fish)} and
 * {@code r' = max(0, rooms - max(0, fish - trains))} openings remain for the keys. Each key can only ever open
 * {@code floor(points / 3)} train doors no matter what else it pays for, so the train total is capped by their sum T;
 * the point total caps everything at {@code 3 * t' + r' <= P}. Both constraints together are exact for any mix the
 * real doors can ask for in one plan. / 花费 rooms 次房门与 trains 次列车门进入是否可行：鱼先付列车门（最贵的那种），
 * 剩余的鱼付房门——钥匙还需承担 t' = max(0, trains - fish) 次列车与 r' = max(0, rooms - max(0, fish - trains)) 次房门。
 * 每把钥匙无论还付了什么，最多开 floor(点数 / 3) 次列车门，因此列车门总量受它们之和 T 约束；总点数约束
 * 3 * t' + r' <= P。两条合起来对一次规划里真实门会要求的任意组合都是精确的。</p>
 */
public final class NavigationKeyBudget {
    /** The budget of someone carrying nothing relevant: nothing limited can ever be afforded. / 不带任何相关物品者的预算：任何受限开门都负担不起。 */
    public static final NavigationKeyBudget EMPTY = new NavigationKeyBudget(0, 0, 0);

    private final int points;
    private final int trainCapable;
    private final int fish;

    private NavigationKeyBudget(int points, int trainCapable, int fish) {
        this.points = points;
        this.trainCapable = trainCapable;
        this.fish = fish;
    }

    /**
     * Reads the player's inventory: every Spare Key contributes its remaining points to P and
     * {@code floor(points / 3)} train openings to T; every carried Key Fish counts once. The round matters to the
     * doors, not to the purse: the same points and fish pay whenever they may legally be spent, so this stays valid
     * as the round state changes.
     * 读取玩家背包：每把备用钥匙把剩余点数计入 P，并把 floor(点数 / 3) 次列车开门计入 T；每条钥匙鱼计一次。对局状态约束的是门，
     * 而不是钱包：只要能够合法花费，点数与鱼就是这么多，因此对局状态变化不会让这份预算失效。
     */
    public static NavigationKeyBudget of(ServerPlayerEntity player) {
        int points = 0;
        int trainCapable = 0;
        int fish = 0;
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            if (stack.isOf(SparkDlcItems.spareKey())) {
                int remaining = SpareKeyItem.remaining(stack);
                points += remaining;
                trainCapable += remaining / SpareKeyRules.TRAIN_DOOR_COST;
            } else if (stack.isOf(SparkDlcItems.keyFish())) {
                fish += stack.getCount();
            }
        }
        if (points == 0 && fish == 0) {
            return EMPTY;
        }
        return new NavigationKeyBudget(points, trainCapable, fish);
    }

    /**
     * Whether {@code rooms} room-door entries and {@code trains} train-door entries can all be paid for.
     * Monotone in both arguments: a subset of a feasible plan is always feasible.
     * rooms 次房门与 trains 次列车门进入是否全部付得起。对两个参数都单调：可行计划的任何子集都可行。
     */
    public boolean canAfford(int rooms, int trains) {
        int trainsOnKeys = Math.max(0, trains - fish);
        int roomsOnKeys = Math.max(0, rooms - Math.max(0, fish - trains));
        return trainsOnKeys <= trainCapable
                && SpareKeyRules.TRAIN_DOOR_COST * trainsOnKeys + roomsOnKeys <= points;
    }

    public int points() {
        return points;
    }

    public int trainCapable() {
        return trainCapable;
    }

    public int fish() {
        return fish;
    }

    /**
     * Folds this budget into the navigation context fingerprint: every change of the carried keys or fish reroutes
     * the player. Per-key points are folded individually, because distribution decides train openings.
     * 把本预算并入导航上下文指纹：钥匙或鱼的任何变化都会让玩家重新寻路。逐把钥匙折叠点数，因为分布决定列车开门次数。
     */
    static long fingerprint(ServerPlayerEntity player) {
        long bits = 0L;
        int fish = 0;
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            if (stack.isOf(SparkDlcItems.spareKey())) {
                bits = bits * 31L + SpareKeyItem.remaining(stack);
            } else if (stack.isOf(SparkDlcItems.keyFish())) {
                fish += stack.getCount();
            }
        }
        return bits * 0x9E3779B97F4A7C15L + fish * 0xC2B2AE3D27D4EB4FL;
    }
}
