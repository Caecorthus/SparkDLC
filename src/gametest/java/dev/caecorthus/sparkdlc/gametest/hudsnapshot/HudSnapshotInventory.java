package dev.caecorthus.sparkdlc.gametest.hudsnapshot;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * What an inventory case of {@code ./gradlew runHudSnapshot} puts into the player's inventory before Wathe's in-round
 * inventory screen ({@code LimitedInventoryScreen}) is opened and shot. Staged by hand on the server (no
 * {@code RoleAssigned} listener runs in the fake mapless round), then read back on the client before the screen opens.
 * {@code ./gradlew runHudSnapshot} 的背包用例在打开并拍摄 Wathe 的局内背包界面（{@code LimitedInventoryScreen}）之前，往玩家背包里
 * 放的内容。在服务端手工布置（伪造的无地图对局中不运行任何 {@code RoleAssigned} 监听器），打开界面前再在客户端读回确认。
 *
 * @param slots      stacks by {@code PlayerInventory} index: hotbar 0..8, the shown second row 27..35, armour 36 (feet)
 *                   to 39 (head) / 按 {@code PlayerInventory} 下标的物品：快捷栏 0..8、显示的第二行 27..35、护甲 36（脚）到 39（头）
 * @param headset    the item in the headset slot, or null / 耳机槽中的物品；没有则为 null
 * @param balance    Wathe shop balance / Wathe 商店余额
 * @param witchSkill the active witch skill the owner card reads, or null / 信息卡读取的当前魔女技能；没有则为 null
 * @param hover      where the cursor rests while the screen is shot / 拍摄时光标停留的位置
 * @param extraShop  stand-in shop entries the harness appends to the role's own (through Wathe's
 *                   {@code BuildShopEntries}), to overflow the 商店 panel / 本工具追加在职业自身商品之后的替身商品数（经由
 *                   Wathe 的 {@code BuildShopEntries}），用于让“商店”面板溢出
 * @param roster     stand-in round roster of a Magician case (the Magician first, then fake passengers), to overflow
 *                   the 技能 panel; 0 leaves it empty, as the fake round does / 魔术师用例的替身本局名单（魔术师本人在前，
 *                   其后为虚构乘客），用于让“技能”面板溢出；0 表示保持为空（与伪造对局一致）
 * @param pageTurn   which panel's ▶ arrow is clicked once, through the screen's own mouse handling, before the picture
 *                   / 拍摄前通过界面自身的鼠标处理点击一次哪个面板的 ▶ 箭头
 * @param cursor     the item put on the client's cursor once the screen is open (the server's cursor stays empty), or
 *                   null / 界面打开后放到客户端光标上的物品（服务端光标保持为空）；没有则为 null
 * @param press      whether the screen's own mouse handling gets one left click at the hover spot before the picture,
 *                   which is shot one settle time later / 拍摄前是否通过界面自身的鼠标处理在悬停位置左键点击一次；点击后再
 *                   等待一个稳定时间才拍摄
 */
record HudSnapshotInventory(List<Stack> slots, @Nullable Stack headset, int balance, @Nullable Identifier witchSkill,
        Hover hover, int extraShop, int roster, PageTurn pageTurn, @Nullable Supplier<Item> cursor, boolean press) {

    /**
     * Where the cursor is put; NONE parks it at the top edge, away from every widget; HELMET is the worn helmet's armour
     * slot, BACKPACK the first backpack slot (27), BODY the chest of the 装备 panel's portrait, LEFT_LEG that portrait's
     * left leg, LEFT_FOOT and RIGHT_FOOT its feet.
     * 光标位置；NONE 停在顶边，远离所有控件；HELMET 为所戴头盔的护甲槽，BACKPACK 为第一个背包格（27），BODY 为“装备”面板正面像的
     * 胸部，LEFT_LEG 为该正面像的左腿，LEFT_FOOT 与 RIGHT_FOOT 为其双脚。
     */
    enum Hover { NONE, HELMET, BACKPACK, BODY, LEFT_LEG, LEFT_FOOT, RIGHT_FOOT }

    /** No click, or the next-page arrow of the 商店 / 技能 panel. / 不点击，或“商店”/“技能”面板的下一页箭头。 */
    enum PageTurn { NONE, SHOP, ACTION }

    /**
     * One stack. The item is looked up when the case is applied: SparkDLC's role-kit items are registered by the mod
     * initializer, after this class may be loaded.
     * 一个物品堆。物品在应用用例时才查找：SparkDLC 的职业套件物品由模组初始化器注册，可能晚于本类加载。
     *
     * @param damage durability already used / 已消耗的耐久
     */
    record Stack(int index, Supplier<Item> item, int count, int damage) {
        ItemStack create() {
            ItemStack stack = new ItemStack(item.get(), count);
            if (damage > 0 && stack.isDamageable()) {
                stack.setDamage(damage);
            }
            return stack;
        }

        /** The client copy matches when item, count and damage are the same. / 客户端副本的物品、数量与耐久一致即匹配。 */
        boolean matches(ItemStack stack) {
            return stack.isOf(item.get()) && stack.getCount() == count
                    && (!stack.isDamageable() || stack.getDamage() == damage);
        }

        String describe() {
            return index + "=" + item.get() + "x" + count + (damage > 0 ? " damage " + damage : "");
        }
    }

    static Builder builder() {
        return new Builder();
    }

    HudSnapshotInventory withHover(Hover where) {
        return new HudSnapshotInventory(slots, headset, balance, witchSkill, where, extraShop, roster, pageTurn, cursor,
                press);
    }

    HudSnapshotInventory withPageTurn(PageTurn which) {
        return new HudSnapshotInventory(slots, headset, balance, witchSkill, hover, extraShop, roster, which, cursor,
                press);
    }

    /** The same inventory with {@code item} on the cursor. / 光标上放着 {@code item} 的同一背包。 */
    HudSnapshotInventory withCursor(Supplier<Item> item) {
        return new HudSnapshotInventory(slots, headset, balance, witchSkill, hover, extraShop, roster, pageTurn, item,
                press);
    }

    /** The same inventory, clicked once at the hover spot. / 在悬停位置点击一次的同一背包。 */
    HudSnapshotInventory withPress() {
        return new HudSnapshotInventory(slots, headset, balance, witchSkill, hover, extraShop, roster, pageTurn, cursor,
                true);
    }

    static final class Builder {
        private final List<Stack> slots = new ArrayList<>();
        private Stack headset;
        private int balance;
        private Identifier witchSkill;
        private int extraShop;
        private int roster;

        Builder slot(int index, Supplier<Item> item) {
            return slot(index, item, 1, 0);
        }

        Builder slot(int index, Supplier<Item> item, int count, int damage) {
            slots.add(new Stack(index, item, count, damage));
            return this;
        }

        Builder headset(Supplier<Item> item) {
            headset = new Stack(-1, item, 1, 0);
            return this;
        }

        Builder balance(int value) {
            balance = value;
            return this;
        }

        Builder witchSkill(Identifier skill) {
            witchSkill = skill;
            return this;
        }

        Builder extraShop(int entries) {
            extraShop = entries;
            return this;
        }

        Builder roster(int players) {
            roster = players;
            return this;
        }

        HudSnapshotInventory build() {
            return new HudSnapshotInventory(List.copyOf(slots), headset, balance, witchSkill, Hover.NONE, extraShop,
                    roster, PageTurn.NONE, null, false);
        }
    }
}
