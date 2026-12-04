package dev.caecorthus.sparkdlc.role.civilian.orthopedist;

/**
 * Pure tuning and decisions of the Exoskeleton (owner 2026-11-28): the Orthopedist's shop item. Since the owner's
 * 2026-12-04 change ("外骨骼改为腿部装备。穿戴一次即可获得全部效果") it is leg equipment: worn in the legs slot it gives its
 * whole effect at once, the effect the former two fitted layers gave together (three times the base maximum stamina),
 * and a wearer's fractures run down twice as fast. No Minecraft runtime here, so the item, the component and the
 * Hunter's injury tick share one set of numbers.
 * 外骨骼（所有者 2026-11-28）的纯数值与判定：骨科大夫商店出售的道具。所有者 2026-12-04 改动（"外骨骼改为腿部装备。穿戴一次
 * 即可获得全部效果"）后它是腿部装备：穿在腿部槽即一次获得全部效果，即以前两层合起来的效果（三倍基础体力上限），穿戴者的
 * 骨折以两倍速度消退。这里不依赖 Minecraft 运行时，物品、组件与猎人的伤势计时共用同一组数值。
 */
public final class ExoskeletonRules {
    /** Bare shop-entry id, like the mod's other role shops. / 不带命名空间的商店条目 id，与本模组其他职业商店一致。 */
    public static final String SHOP_ENTRY_ID = "orthopedist_exoskeleton";
    public static final int PRICE = 75;
    /** Reach for putting it on another player; same as the Cologne. / 给其他玩家穿上的距离；与古龙水相同。 */
    public static final double FIT_RANGE_BLOCKS = 3.0D;
    /**
     * Leg armour (owner 2026-12-04, "耐久为 100，护甲为 3 点"): vanilla armour in the legs slot, no toughness, and a
     * durability that only body damage wears ({@code health.WornOnlyByBodyDamage}).
     * 腿部护甲（所有者 2026-12-04，"耐久为 100，护甲为 3 点"）：腿部槽的原版护甲，无韧性；耐久只由部位伤害损耗
     * （{@code health.WornOnlyByBodyDamage}）。
     */
    public static final float ARMOR = 3.0F;
    public static final int DURABILITY = 100;
    /**
     * Share of the base maximum stamina the worn Exoskeleton adds: 2 = three times the base, what two layers gave
     * before 2026-12-04.
     * 穿着外骨骼时增加的基础体力上限比例：2 = 基础值的三倍，即 2026-12-04 之前两层的效果。
     */
    public static final double STAMINA_BONUS = 2.0D;
    /**
     * Ticks a wearer's fracture layer loses per server tick: a 60 s layer lasts 30 s, and layers gained before it was
     * put on run down at this speed from then on.
     * 穿戴者的每层骨折每个服务端刻减少的刻数：60 秒的一层只持续 30 秒，穿上之前已有的骨折此后也按此速度消退。
     */
    public static final int WEARER_FRACTURE_TICK_STEP = 2;

    private ExoskeletonRules() {
    }

    /**
     * Whether a worn Exoskeleton takes effect: only on a living player of a running round. A dead player turned
     * spectator may still have it in the legs slot (Wathe's kill does not empty the inventory; its reset does),
     * and an admin's {@code /give} can put it on anyone outside a round; neither gets the effect.
     * 穿着的外骨骼是否生效：仅对进行中对局里的存活玩家生效。死后转为旁观者的玩家腿部槽里可能还留着它（Wathe 的击杀不清空背包，
     * 重置才清空），管理员 {@code /give} 也能让对局之外的人穿上；两者都不生效。
     */
    public static boolean takesEffect(boolean playingAndAlive, boolean worn) {
        return worn && playingAndAlive;
    }

    /**
     * Amount of the one stamina modifier ({@code ADD_MULTIPLIED_BASE}); 0 means no modifier.
     * 唯一体力修饰符的数值（{@code ADD_MULTIPLIED_BASE}）；0 表示不加修饰符。
     */
    public static double staminaBonus(boolean inEffect) {
        return inEffect ? STAMINA_BONUS : 0.0D;
    }

    /**
     * Fracture ticks taken off per server tick. Only the Hunter's fracture layers run down by time; with health mode on
     * a trap fractures a limb instead (body conditions, which no time heals), so this speed-up is inert there.
     * 每个服务端刻扣除的骨折刻数。只有猎人的骨折层会随时间消退；血量模式开启时捕兽夹改为让肢体骨折（伤病状态，不会随时间痊愈），
     * 因此这一加速在那里不起作用。
     */
    public static int fractureTickStep(boolean inEffect) {
        return inEffect ? WEARER_FRACTURE_TICK_STEP : 1;
    }

    /**
     * Server verdict of putting the held Exoskeleton on another player, in the order the messages are chosen. Any
     * holder may do it, so no role is asked. Wearing it oneself is vanilla's equip swap and needs no verdict.
     * 把手中的外骨骼给其他玩家穿上的服务端判定，顺序即提示的选择顺序。任何持有者都能这样做，因此不问职业。自己穿上走原版的
     * 穿戴交换，不经过这里。
     */
    public static FitResult fitResult(
            boolean userActive,
            boolean targetActive,
            double squaredDistance,
            boolean hasLineOfSight,
            boolean targetWearsExoskeleton,
            boolean targetLegsFree
    ) {
        if (!userActive || !targetActive) {
            return FitResult.UNAVAILABLE;
        }
        if (!(hasLineOfSight && squaredDistance <= FIT_RANGE_BLOCKS * FIT_RANGE_BLOCKS)) {
            return FitResult.OUT_OF_RANGE;
        }
        if (targetWearsExoskeleton) {
            return FitResult.ALREADY_WORN;
        }
        if (!targetLegsFree) {
            return FitResult.LEGS_TAKEN;
        }
        return FitResult.FIT;
    }

    public enum FitResult {
        FIT,
        UNAVAILABLE,
        OUT_OF_RANGE,
        /** The target already wears one. / 目标已经穿着一件。 */
        ALREADY_WORN,
        /** The target's legs slot holds something else; it is never taken off them. / 目标腿部槽有其他物品；不会替其脱下。 */
        LEGS_TAKEN
    }
}
