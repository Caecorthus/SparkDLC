package dev.caecorthus.sparkdlc.role.killer.natsume;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/**
 * Pure 夏目安安 shop plan over the exact plain Wathe {@code KillerShopBuilder} entry ids (no substring matching, so
 * trait rows, other features' rows and other mods' rows are never touched by accident). Seven native rows are removed
 * and the poison vial is repriced to 25 coins; every other row keeps its exact price, stock, cooldown and callback.
 * Removing {@code grenade} also removes the M67: {@code M67ShopService} appends it after all listeners only while a
 * grenade row is still sellable (owner: the M67 is not kept). {@code blackout} is dead content (the sabotage shop
 * filter strips it globally and the other killer role shops filter it too), removed here explicitly. The rewrite
 * depends only on the ids, because Wathe builds the list on both sides and resolves a purchase by index.
 * Her own Mischief row (捣蛋鬼, {@code NatsumeMischiefService.addShopEntry}) is appended after the rewrite; its
 * constants and its pure aiming rule are here too.
 * 夏目安安商店的纯规划，只匹配 Wathe {@code KillerShopBuilder} 的精确原生商品 id（不做子串匹配，因此绝不会误伤词条、
 * 其他功能或其他模组的条目）。移除七个原生条目，并把毒药瓶改价为 25 金币；其余条目保持原有价格、库存、冷却与回调。
 * 移除 {@code grenade} 也会移除 M67：{@code M67ShopService} 只在手雷条目仍可购买时才在所有监听器之后追加它（所有者：
 * 不保留 M67）。{@code blackout} 是失效内容（破坏商店过滤器全局移除，其他杀手职业商店也会过滤），此处显式移除。改写只取决于
 * id，因为 Wathe 在两端构建列表并按下标解析购买。
 * 她自己的捣蛋鬼条目（{@code NatsumeMischiefService.addShopEntry}）在改写之后追加；其常量与纯瞄准规则也在此处。
 */
public final class NatsumeShopRules {
    /** Plain Wathe ids 夏目安安 never sells. / 夏目安安从不出售的 Wathe 原生 id。 */
    static final Set<String> REMOVED_ENTRY_IDS = Set.of(
            "grenade",
            "psycho_mode",
            "scorpion",
            "note",
            "crowbar",
            "firecracker",
            "blackout"
    );
    /** Wathe's poison vial row. / Wathe 的毒药瓶条目。 */
    static final String POISON_VIAL_ENTRY_ID = "poison_vial";
    /** Owner price for her poison vial. / 所有者定下的毒药瓶价格。 */
    static final int POISON_VIAL_PRICE = 25;

    // ---- Mischief (捣蛋鬼, owner 2026-12-04): her own shop item, appended after every Wathe row ----
    // ---- 捣蛋鬼（所有者 2026-12-04）：她自己的商店物品，追加在所有 Wathe 条目之后 ----

    /**
     * Shop row id, item id, entity id, death reason and faction action of the Mischief pencil: one id for all of them.
     * 捣蛋鬼的商店条目 id、物品 id、实体 id、死因与阵营动作：全部使用同一个 id。
     */
    public static final Identifier MISCHIEF_ID = SparkDLC.id("mischief_pencil");
    /** Shop row id as Wathe stores it (a plain string). / Wathe 保存的商店条目 id（纯字符串）。 */
    public static final String MISCHIEF_ENTRY_ID = MISCHIEF_ID.getPath();
    /** Price; no stock limit, no cooldown. / 价格；不限库存，没有冷却。 */
    public static final int MISCHIEF_PRICE = 15;
    /** How far from the tip it strikes (to the target's body centre). / 从笔尖起的攻击距离（到目标身体中心）。 */
    public static final double MISCHIEF_RANGE = 15.0D;
    /** Half-angle of its cone around the tip direction (a 90° cone). / 以笔尖方向为轴的锥形半角（90° 锥形）。 */
    public static final double MISCHIEF_HALF_ANGLE_DEGREES = 45.0D;
    /** Slowness on a struck player: 2 s. / 被刺玩家的缓慢：2 秒。 */
    public static final int MISCHIEF_SLOWNESS_TICKS = 40;
    /** Slowness II. / 缓慢 II。 */
    public static final int MISCHIEF_SLOWNESS_AMPLIFIER = 1;
    /** Knockback strength away from the pencil (vanilla melee is 0.4). / 远离铅笔方向的击退强度（原版近战为 0.4）。 */
    public static final double MISCHIEF_KNOCKBACK = 0.4D;
    /** Body points on the struck part, no armour (health mode). / 被刺部位扣除的部位点数，不计护甲（血量模式）。 */
    public static final int MISCHIEF_PART_DAMAGE = 5;
    /** Timed Pain on a struck player: 5 s (health mode). / 被刺玩家的定时疼痛：5 秒（血量模式）。 */
    public static final int MISCHIEF_PAIN_TICKS = 100;
    /** Guaranteed bleeding on the struck part: minor (tier 1). / 被刺部位必定造成的出血：小流血（1 级）。 */
    public static final int MISCHIEF_MIN_BLEEDING_TIER = 1;

    private NatsumeShopRules() {
    }

    /** Whether the row with this id is removed. / 该 id 的条目是否被移除。 */
    static boolean removes(@Nullable String entryId) {
        return entryId != null && REMOVED_ENTRY_IDS.contains(entryId);
    }

    /**
     * The price this row should have, or {@code price} unchanged: only the poison vial is repriced.
     * 该条目应有的价格；只有毒药瓶改价，其余原样返回 {@code price}。
     */
    static int priceFor(@Nullable String entryId, int price) {
        return POISON_VIAL_ENTRY_ID.equals(entryId) ? POISON_VIAL_PRICE : price;
    }

    /**
     * Pure cone rule: whether {@code toTarget} lies within {@link #MISCHIEF_HALF_ANGLE_DEGREES} of {@code tipDirection}
     * and no farther than {@link #MISCHIEF_RANGE}. A zero-length {@code toTarget} (the target at the tip) counts.
     * 纯锥形规则：{@code toTarget} 是否位于 {@code tipDirection} 的 {@link #MISCHIEF_HALF_ANGLE_DEGREES} 以内且不超过
     * {@link #MISCHIEF_RANGE}。长度为零的 {@code toTarget}（目标就在笔尖处）也算。
     */
    public static boolean mischiefReaches(double tipX, double tipY, double tipZ, double toX, double toY, double toZ) {
        double lengthSquared = toX * toX + toY * toY + toZ * toZ;
        if (!(lengthSquared <= MISCHIEF_RANGE * MISCHIEF_RANGE)) {
            return false;
        }
        if (lengthSquared == 0.0D) {
            return true;
        }
        double tipLength = Math.sqrt(tipX * tipX + tipY * tipY + tipZ * tipZ);
        if (!(tipLength > 0.0D)) {
            return false;
        }
        double cosine = (tipX * toX + tipY * toY + tipZ * toZ) / (tipLength * Math.sqrt(lengthSquared));
        return cosine >= Math.cos(Math.toRadians(MISCHIEF_HALF_ANGLE_DEGREES)) - 1.0E-9D;
    }
}
