package dev.caecorthus.sparkdlc.role;

/**
 * The shop discount of the 【联动-残月】 killers (owner 2026-12-11: "残月-联动所有杀手商店里物品价格 -30%（除了静力绳）",
 * then "如果是 wathe 原价那就保持 wathe 原价"): a price that a crossover killer's own shop sets is 30% lower; a row that
 * sells at the price every killer pays stays at it. So the discount is applied where a crossover shop sets a price of
 * its own: Dio's two rows, the Sack Ghost's lockpick, and the Cat Necromancer's and the Cat Killer's lockpick. Remilia
 * and Remilia's Servant sell Wathe's rows at Wathe's prices and are not discounted, and neither are the rows the mod
 * appends to every killer shop (the M67, the static rope deployer) or a trait's row. The discount changes the price a
 * row is listed at, so the broken-engine 20% ({@code sabotage.EngineEconomy}) and then Charisma apply on top.
 * 【联动-残月】杀手的商店折扣（所有者 2026-12-11：“残月-联动所有杀手商店里物品价格 -30%（除了静力绳）”，随后补充“如果是 wathe
 * 原价那就保持 wathe 原价”）：联动杀手自己的商店所定的价格低 30%；按所有杀手都付的价格出售的条目保持原价。因此折扣作用在联动
 * 商店自定价格的地方：迪奥的两个条目、布袋鬼的开锁器、猫娘召唤师与猫娘杀手的开锁器。蕾米莉亚与大小姐的仆从按 Wathe 价格出售
 * Wathe 的条目，不打折；本模组追加到每个杀手商店的条目（M67、包芯静力绳放置器）与词条追加的条目也不打折。折扣改的是条目的上架价，
 * 因此动力损毁的 8 折（{@code sabotage.EngineEconomy}）与之后的魅力照常叠加在其上。
 */
public final class CrossoverKillerShopDiscount {
    /** Percent taken off a crossover killer's own price. / 从联动杀手自定价格中减去的百分比。 */
    public static final int DISCOUNT_PERCENT = 30;

    private CrossoverKillerShopDiscount() {
    }

    /**
     * The listed price after the discount: {@code p - p * 30 / 100}, which is 0.7p rounded up, the broken-engine
     * discount's own rounding (75 → 53, 95 → 67, 120 → 84); 0 stays 0 and prices under 4 do not change.
     * 折扣后的上架价：{@code p - p * 30 / 100}，即 0.7p 向上取整，与动力损毁折扣的取整方式相同（75 → 53、95 → 67、120 → 84）；
     * 0 仍是 0，低于 4 的价格不变。
     */
    public static int discountedPrice(int price) {
        return price <= 0 ? price : price - price * DISCOUNT_PERCENT / 100;
    }
}
