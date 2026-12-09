package dev.caecorthus.sparkdlc.item.crowbar;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.role.neutral.furandoru.FurandoruRules;
import dev.doctor4t.wathe.index.WatheItems;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import org.jetbrains.annotations.Nullable;

/**
 * Numbers and block rules of Wathe's crowbar as this mod plays it (owner 2026-12-05): every successful use (a door,
 * a vent hatch, a window) starts a {@link #COOLDOWN_TICKS} cooldown instead of Wathe's 10 s, and a window in
 * {@link #BREAKABLE_WINDOWS} can be mined with the crowbar, adventure mode included, as fast as an iron pickaxe digs
 * vanilla glass. Character modifiers stay on top: Conscience keeps its own two minutes and the Fiend Moment its 5 s on
 * doors and vents. Shared by the server and the client, which must agree on who may mine and how fast.
 *
 * <p>The mod has a second crowbar, the Destruction Crowbar ({@link DestructionCrowbarItem}, owner 2026-12-09): the
 * same tool with a {@link #DESTRUCTION_COOLDOWN_TICKS} base. Everything that asks "is this a crowbar" asks
 * {@link #isCrowbar}, and every cooldown write takes its base from {@link #cooldownTicks} and lands on the crowbar
 * that was used ({@link #mainHandCrowbar}), so the two never share a cooldown; the modifiers above apply to both.</p>
 * 本模组下 Wathe 撬棍的数值与方块规则（所有者 2026-12-05）：每次成功使用（门、通风口、窗户）冷却 {@link #COOLDOWN_TICKS}，
 * 取代 Wathe 的 10 秒；{@link #BREAKABLE_WINDOWS} 中的窗户可以用撬棍挖掉（冒险模式下同样可以），速度与铁镐挖原版玻璃一致。
 * 角色修正仍然优先：善良杀手保持其两分钟，魔人时刻在门与通风口上保持 5 秒。服务端与客户端共用，二者对谁能挖、挖多快必须一致。
 *
 * <p>本模组还有第二根撬棍，破坏撬棍（{@link DestructionCrowbarItem}，所有者 2026-12-09）：同样的工具，基础冷却为
 * {@link #DESTRUCTION_COOLDOWN_TICKS}。所有询问“这是不是撬棍”的地方都询问 {@link #isCrowbar}，每次冷却写入都从
 * {@link #cooldownTicks} 取基础值，并写在实际使用的那根撬棍上（{@link #mainHandCrowbar}），因此两者从不共用冷却；上述修正对两者
 * 都生效。</p>
 */
public final class CrowbarRules {
    /** Base cooldown after any successful use. / 任何一次成功使用后的基础冷却。 */
    public static final int COOLDOWN_TICKS = 30 * 20;

    /**
     * Base cooldown of the Destruction Crowbar after any successful use: the Devil's Sister's 10 s (owner text), for
     * whoever holds it. / 破坏撬棍任何一次成功使用后的基础冷却：恶魔之妹的 10 秒（所有者原文），对任何持有者都一样。
     */
    public static final int DESTRUCTION_COOLDOWN_TICKS = FurandoruRules.CROWBAR_COOLDOWN_TICKS;

    /**
     * Windows a crowbar breaks: every vanilla glass block and pane (the conventional {@code c:} tags) and Wathe's
     * window glass. A data tag, so a map pack may add or drop blocks.
     * 撬棍可破坏的窗户：所有原版玻璃方块与玻璃板（通用 {@code c:} 标签）以及 Wathe 的车窗玻璃。数据标签，地图包可增删方块。
     */
    public static final TagKey<Block> BREAKABLE_WINDOWS = TagKey.of(RegistryKeys.BLOCK,
            SparkDLC.id("crowbar_breakable_windows"));

    /**
     * Vanilla's divisor for a block that drops without a tool ({@code AbstractBlock#calcBlockBreakingDelta}); glass
     * needs none. / 无需工具即可掉落的方块在原版中的除数（{@code AbstractBlock#calcBlockBreakingDelta}）；玻璃不需要工具。
     */
    private static final float HARVESTABLE_DIVISOR = 30.0F;

    private CrowbarRules() {
    }

    /**
     * Whether {@code item} is one of the two crowbars: Wathe's or the Destruction Crowbar.
     * {@code item} 是否为两根撬棍之一：Wathe 撬棍或破坏撬棍。
     */
    public static boolean isCrowbar(@Nullable Item item) {
        return item != null && (item == WatheItems.CROWBAR || item instanceof DestructionCrowbarItem);
    }

    public static boolean isCrowbar(@Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && isCrowbar(stack.getItem());
    }

    /**
     * Base cooldown of {@code crowbar} after a successful use, before the character modifiers: the Destruction
     * Crowbar's {@link #DESTRUCTION_COOLDOWN_TICKS}, otherwise {@link #COOLDOWN_TICKS}. Reads the item only.
     * {@code crowbar} 成功使用后的基础冷却（角色修正之前）：破坏撬棍为 {@link #DESTRUCTION_COOLDOWN_TICKS}，否则为
     * {@link #COOLDOWN_TICKS}。只读取物品。
     */
    public static int cooldownTicks(@Nullable Item crowbar) {
        return crowbar instanceof DestructionCrowbarItem ? DESTRUCTION_COOLDOWN_TICKS : COOLDOWN_TICKS;
    }

    /**
     * The crowbar a use through the main hand cools down: the crowbar held there, or Wathe's when the hand holds
     * none (Wathe's vent hatch writes the cooldown by item constant, whatever is held).
     * 经主手的一次使用要冷却的那根撬棍：主手所持的撬棍；主手没有撬棍时为 Wathe 撬棍（Wathe 的通风口按物品常量写冷却，与手持物
     * 无关）。
     */
    public static Item mainHandCrowbar(@Nullable PlayerEntity player) {
        if (player != null) {
            ItemStack held = player.getMainHandStack();
            if (isCrowbar(held)) {
                return held.getItem();
            }
        }
        return WatheItems.CROWBAR;
    }

    public static boolean isBreakableWindow(BlockState state) {
        return state != null && state.isIn(BREAKABLE_WINDOWS);
    }

    /**
     * Whether {@code player} may mine {@code state} as a window with the crowbar now: a living non-spectator holding
     * a crowbar (either one) in the main hand, that crowbar off cooldown, at a window. Asked on both sides.
     * {@code player} 此刻能否用撬棍把 {@code state} 当作窗户挖掉：主手持撬棍（两根之一）、该撬棍不在冷却中、对准窗户的存活非旁观
     * 玩家。两端都会询问。
     */
    public static boolean mayMineWindow(PlayerEntity player, BlockState state) {
        return player != null
                && player.isAlive()
                && !player.isSpectator()
                && isCrowbar(player.getMainHandStack())
                && !player.getItemCooldownManager().isCoolingDown(player.getMainHandStack().getItem())
                && isBreakableWindow(state);
    }

    /**
     * Breaking progress per tick of a window under the crowbar: vanilla's formula for vanilla glass. An iron pickaxe
     * is no faster on glass than any other item (glass is not pickaxe-mineable, so its tool rule gives 1.0, as the
     * crowbar's missing tool component does), so the player's own breaking speed (haste, fatigue, water, airborne)
     * over glass's hardness is exactly what an iron pickaxe would get, whatever the window's own hardness is (Wathe's
     * train glass may be unbreakable on its own).
     * 撬棍挖窗户每刻的破坏进度：原版玻璃的原版公式。铁镐挖玻璃并不比其他物品快（玻璃不属于镐可挖方块，其工具规则给出 1.0，
     * 与撬棍没有工具组件时相同），因此玩家自身的破坏速度（急迫、挖掘疲劳、水中、悬空）除以玻璃的硬度，恰好就是铁镐的速度，
     * 与窗户自身的硬度无关（Wathe 的车窗玻璃本身可能无法破坏）。
     */
    public static float windowBreakingDelta(PlayerEntity player, BlockState window) {
        return player.getBlockBreakingSpeed(window) / Blocks.GLASS.getHardness() / HARVESTABLE_DIVISOR;
    }
}
