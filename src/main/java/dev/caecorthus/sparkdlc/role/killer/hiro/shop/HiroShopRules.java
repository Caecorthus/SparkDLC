package dev.caecorthus.sparkdlc.role.killer.hiro.shop;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.item.noose.NooseRules;
import dev.caecorthus.sparkdlc.item.rope.RopeRules;
import dev.doctor4t.wathe.util.ShopEntry;
import java.util.List;
import net.minecraft.util.Identifier;

/**
 * 二阶堂希罗's shop plan (owner spec): a full replacement of the killer shop with exactly six rows, using the
 * Murderous Witch shop's entry ids, types and prices for the four shared rows; the Noose (owner 2026-12-04) follows the
 * Rope. {@code maxStock <= 0} means unlimited.
 * Wathe builds the list on both sides and resolves a purchase by index, so the plan must not depend on side.
 * 二阶堂希罗的商店规划（所有者规格）：完全替换杀手商店，恰好六个条目；四个共有条目沿用杀意魔女商店的条目 id、类型与价格；
 * 套绳（所有者 2026-12-04）排在绳索之后。
 * {@code maxStock <= 0} 表示不限购。Wathe 在两端构建列表并按下标解析购买，因此规划不得依赖运行端。
 */
public final class HiroShopRules {
    private static final Identifier KNIFE_ID = Identifier.of("wathe", "knife");
    private static final Identifier LOCKPICK_ID = Identifier.of("wathe", "lockpick");
    private static final Identifier CROWBAR_ID = Identifier.of("wathe", "crowbar");
    private static final Identifier FIRE_POKER_ID = SparkDLC.id("fire_poker");

    /**
     * Opening cooldown of the rope row (owner 2026-12-08): the rope cannot be bought in the first 45 s of a round.
     * Wathe starts it when the round's shops are built. / 绳索条目的开局冷却（所有者 2026-12-08）：每局开始后 45 秒内无法购买绳索；
     * 由 Wathe 在开局构建商店时开始计时。
     */
    public static final int ROPE_OPENING_COOLDOWN_TICKS = 45 * 20;
    /**
     * Opening cooldown of the noose row (owner 2026-12-12: "二阶堂希罗的两个绳子都应该有开局的45s cd"), the rope's: the noose
     * cannot be bought in the first 45 s of a round either. / 套绳条目的开局冷却（所有者 2026-12-12：“二阶堂希罗的两个绳子都应该有
     * 开局的45s cd”），与绳索相同：每局开始后 45 秒内同样无法购买套绳。
     */
    public static final int NOOSE_OPENING_COOLDOWN_TICKS = ROPE_OPENING_COOLDOWN_TICKS;

    private HiroShopRules() {
    }

    /** The six rows in shop order. / 按商店顺序排列的六个条目。 */
    public static List<PlannedEntry> plannedEntries() {
        return List.of(
                new PlannedEntry("knife", KNIFE_ID, 100, ShopEntry.Type.WEAPON, 1, 0),
                new PlannedEntry("lockpick", LOCKPICK_ID, 50, ShopEntry.Type.TOOL, 1, 0),
                new PlannedEntry("crowbar", CROWBAR_ID, 25, ShopEntry.Type.TOOL, 1, 0),
                new PlannedEntry("fire_poker", FIRE_POKER_ID, 50, ShopEntry.Type.WEAPON, 1, 0),
                // Unlimited: a rope is spent by every successful strangle. / 不限购：每次勒杀成功都会消耗一根绳索。
                new PlannedEntry("rope", RopeRules.ITEM_ID, RopeRules.PRICE, ShopEntry.Type.WEAPON, -1,
                        ROPE_OPENING_COOLDOWN_TICKS),
                // Unlimited: a noose catches once and is gone; at most two hang at once (NooseRules).
                // 不限购：套绳只触发一次即消失；同时最多挂两个（NooseRules）。
                new PlannedEntry("noose", NooseRules.ITEM_ID, NooseRules.PRICE, ShopEntry.Type.TOOL, -1,
                        NOOSE_OPENING_COOLDOWN_TICKS)
        );
    }

    /**
     * One planned row: entry id, item registry id, price, frame type, stock ({@code <= 0}: unlimited) and opening
     * cooldown in ticks ({@code 0}: none). / 一个规划条目：条目 id、物品注册 id、价格、框型、库存（{@code <= 0} 不限购）与开局冷却刻数（{@code 0} 无）。
     */
    public record PlannedEntry(String id, Identifier item, int price, ShopEntry.Type type, int maxStock,
                               int openingCooldownTicks) {
    }
}
