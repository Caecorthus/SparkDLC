package dev.caecorthus.sparkdlc.role.civilian.fruitvendor;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryDelivery;
import dev.caecorthus.sparkdlc.skill.api.SparkRoleApi;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.caecorthus.sparkdlc.util.ShopStacks;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.BuildShopEntries;
import dev.doctor4t.wathe.api.event.CanSeeMoney;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.TaskComplete;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.util.ShopEntry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The Fruit Vendor's shop, coins and money visibility (numbers: owner 2026-11-28), all server authority. She is a
 * passenger, a Wathe civilian, and every listener here answers only for her exact role:
 * <ul>
 *   <li>Shop, built on both sides from synced state only (the role and the alive flag): the random fruit
 *   ({@link FruitVendorRules#RANDOM_FRUIT_PRICE}, one per {@link FruitVendorRules#RANDOM_FRUIT_COOLDOWN_TICKS} ticks),
 *   the banana, the orange and the enlightenment berry, each passed through the Charisma trait's discount. The random
 *   fruit shows one fixed stack and is rolled on the server at purchase; the other three are real items handed over
 *   by Wathe's default purchase.</li>
 *   <li>Coins, only for a living Fruit Vendor in an ACTIVE round ({@link #canEarn}):
 *   +{@link FruitVendorRules#TASK_MONEY_REWARD} per task for a confirmed non-Impostor (the Impostor trait pays its
 *   holder's task income itself: no double pay), and +{@link FruitVendorRules#KILL_MONEY_REWARD} per kill of another
 *   player credited to her on {@code KillPlayer.AFTER}, which Wathe fires only once the death is final (a cancelled
 *   or fake death never reaches it). No passive income.</li>
 *   <li>{@code CanSeeMoney}: ALLOW for a living Fruit Vendor and DENY otherwise (Planner / Saint precedent).</li>
 * </ul>
 * All coins go through {@code addToBalance}, so income observers (the income record, the Snowball trait, the killer
 * team purse) see ordinary income.
 * 水果贩的商店、金币与金币可见性（数值：所有者 2026-11-28），全部由服务端决定。她是乘客，即 Wathe 平民；此处所有监听器
 * 只对身份恰为水果贩的玩家作答：
 * 商店：两端都只根据已同步的状态（职业与存活标记）构建：随机水果（{@link FruitVendorRules#RANDOM_FRUIT_PRICE}，
 * 每 {@link FruitVendorRules#RANDOM_FRUIT_COOLDOWN_TICKS} 刻限购一次）、香蕉、橙子与启明浆果，均经过魅力词条的折扣。
 * 随机水果只展示一个固定物品堆，购买时由服务端抽取；其余三种是真实物品，由 Wathe 的默认购买交付。
 * 金币：只发给 ACTIVE 回合中存活的水果贩（{@link #canEarn}）：每个任务 +{@link FruitVendorRules#TASK_MONEY_REWARD}，
 * 且须确认不是内鬼（内鬼的任务收入由内鬼词条自行支付：不重复发放）；在 {@code KillPlayer.AFTER} 上每击杀一名其他玩家
 * +{@link FruitVendorRules#KILL_MONEY_REWARD}，Wathe 只在死亡确实成立后才触发该事件（被取消的击杀与假死不会触发）。
 * 无被动收入。
 * {@code CanSeeMoney}：对存活的水果贩 ALLOW，否则 DENY（沿用规划大师与圣徒的先例）。
 * 所有金币都经 {@code addToBalance}，使收入观察者（收入记录、滚雪球词条、杀手团队资金）视其为普通收入。
 */
public final class FruitVendorService {

    private static final List<Item> CRATE_FRUITS = List.of(Items.APPLE, Items.SWEET_BERRIES,
            Items.MELON_SLICE, Items.GLOW_BERRIES);

    private static boolean registered;

    private FruitVendorService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        BuildShopEntries.EVENT.register(FruitVendorService::buildShop);
        CanSeeMoney.EVENT.register(FruitVendorService::canSeeMoney);
        TaskComplete.EVENT.register(FruitVendorService::onTaskComplete);
        KillPlayer.AFTER.register(FruitVendorService::afterKill);
    }

    // ---- Shop ----

    /**
     * Both sides build the shop (the client renders it and buys by index, the server charges for it), so only synced
     * state is read, the role and the alive flag, and the role test must not require a ServerPlayerEntity: otherwise
     * the client sees an empty shelf. Nothing here may differ between two builds of the list: Wathe rebuilds it for
     * the shop screen and again at purchase, so the random fruit is one fixed display stack with a server
     * {@code onBuy}. The Charisma wrapper keeps the id, the cooldown and the {@code onBuy} of the entry it wraps.
     * 商店是双端构建的（客户端渲染并按下标购买，服务端扣钱），因此只读取已同步的状态：职业与存活标记；职业判定不能要求
     * ServerPlayerEntity，否则客户端看到空货架。两次构建的列表必须完全一致：Wathe 在打开商店界面时构建一次、购买时再构建
     * 一次，所以随机水果使用固定的展示物品堆，并由服务端的 {@code onBuy} 决定实际水果。魅力词条的包装保留被包装条目的 id、
     * 冷却与 {@code onBuy}。
     */
    private static void buildShop(PlayerEntity player, BuildShopEntries.ShopContext context) {
        if (player == null || !isFruitVendor(player) || !GameFunctions.isPlayerPlayingAndAlive(player)) {
            return;
        }
        context.addEntry(SparkTraitsApi.discountShopEntryForCharisma(player, new ShopEntry.Builder(
                FruitVendorRules.RANDOM_FRUIT_ENTRY,
                ShopStacks.display(Items.APPLE.getDefaultStack(), FruitVendorRules.RANDOM_FRUIT_NAME_KEY),
                FruitVendorRules.RANDOM_FRUIT_PRICE, ShopEntry.Type.TOOL)
                .cooldown(FruitVendorRules.RANDOM_FRUIT_COOLDOWN_TICKS)
                .onBuy(FruitVendorService::buyRandomFruit).build()));
        context.addEntry(SparkTraitsApi.discountShopEntryForCharisma(player, new ShopEntry.Builder(
                FruitVendorRules.BANANA_ENTRY, new ItemStack(SparkDlcItems.banana()),
                FruitVendorRules.BANANA_PRICE, ShopEntry.Type.TOOL).build()));
        context.addEntry(SparkTraitsApi.discountShopEntryForCharisma(player, new ShopEntry.Builder(
                FruitVendorRules.ORANGE_ENTRY, new ItemStack(SparkDlcItems.orange()),
                FruitVendorRules.ORANGE_PRICE, ShopEntry.Type.TOOL).build()));
        context.addEntry(SparkTraitsApi.discountShopEntryForCharisma(player, new ShopEntry.Builder(
                FruitVendorRules.BERRY_ENTRY, new ItemStack(SparkDlcItems.enlightenmentBerry()),
                FruitVendorRules.BERRY_PRICE, ShopEntry.Type.TOOL).build()));
    }

    /**
     * Server purchase handler (PlayerShopComponent.tryBuy): rolls one of the four fruits and puts it in a free hotbar
     * slot, else the limited inventory's shown second row, as Wathe's default purchase would
     * ({@link LimitedInventoryDelivery#insertInShownSlot}). True charges the price and starts the entry's cooldown;
     * false (no free shown slot) charges nothing and starts no cooldown.
     * 服务端购买处理（PlayerShopComponent.tryBuy）：从四种水果中抽取一种，与 Wathe 的默认购买一样放入空的快捷栏槽位，否则
     * 放入受限物品栏显示的第二行（{@link LimitedInventoryDelivery#insertInShownSlot}）。返回 true 扣费并开始该条目的冷却；
     * 返回 false（显示栏位没有空位）不扣费，也不开始冷却。
     */
    private static boolean buyRandomFruit(PlayerEntity buyer) {
        Item fruit = CRATE_FRUITS.get(buyer.getRandom().nextInt(CRATE_FRUITS.size()));
        return LimitedInventoryDelivery.insertInShownSlot(buyer, fruit.getDefaultStack());
    }

    // ---- Coins ----

    private static void onTaskComplete(ServerPlayerEntity player, PlayerMoodComponent.Task task) {
        if (canEarn(player) && !SparkTraitsApi.hasActiveTrait(player, TraitIds.IMPOSTOR)) {
            PlayerShopComponent.KEY.get(player).addToBalance(FruitVendorRules.TASK_MONEY_REWARD);
        }
    }

    /**
     * Wathe fires AFTER at the end of {@code killPlayer}, once the victim is marked dead: a kill cancelled in BEFORE
     * (a shield, a fake death, a feign) or absorbed by psycho armour never gets here. A death without a killer and
     * her own death pay nothing (the Knight / Ninja kill rewards do the same); {@link #canEarn} drops a kill
     * credited to a dead Fruit Vendor or landing outside an ACTIVE round.
     * Wathe 在 {@code killPlayer} 末尾、受害者已被标记为死亡后才触发 AFTER：在 BEFORE 中被取消的击杀（护盾、假死、诈死）
     * 或被疯魔护甲吸收的击杀不会到达此处。没有击杀者的死亡与她自己的死亡不发奖励（与骑士、忍者的击杀奖励相同）；
     * {@link #canEarn} 排除记在已死亡水果贩名下的击杀，以及不在 ACTIVE 回合中发生的击杀。
     */
    private static void afterKill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer,
                                  Identifier deathReason) {
        if (killer == null || killer.getUuid().equals(victim.getUuid()) || !canEarn(killer)) {
            return;
        }
        PlayerShopComponent.KEY.get(killer).addToBalance(FruitVendorRules.KILL_MONEY_REWARD);
    }

    /**
     * Exactly the Fruit Vendor, ACTIVE round, playing and alive, survival, not a restricted Wraith (the Planner gate).
     * The role is tested first: this runs for every task completion and every kill of every player.
     * 身份恰为水果贩、对局进行中、参与且存活、生存模式、不是受限冤魂（与规划大师相同）。先判断职业：每名玩家的每次任务完成
     * 与每次击杀都会执行到这里。
     */
    static boolean canEarn(@Nullable PlayerEntity player) {
        if (player == null) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        return FruitVendorRules.isFruitVendor(game.getRole(player))
                && game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && GameFunctions.isPlayerPlayingAndAlive(player)
                && !player.isSpectator() && !player.isCreative()
                && !SparkRoleApi.isWraithRestricted(player);
    }

    // ---- Visibility ----

    /**
     * Outside a running game or once dead, the Fruit Vendor answers DENY instead of no answer (Planner / Saint
     * precedent): no answer leaves it to Wathe's fallback ({@code ShopUtils.canAccessShop}), which rebuilds her whole
     * shop list on every HUD frame and shows coins whenever any listener still gives her an entry. Any other role
     * gets no answer here, so its own listeners and Wathe's fallback decide as before.
     * 不在进行中的对局或已死亡时，水果贩返回 DENY 而不是不作答（沿用规划大师与圣徒的先例）：不作答会交给 Wathe 的回退
     * （{@code ShopUtils.canAccessShop}），它在每一帧 HUD 上重新构建她的整个商店列表，且只要仍有监听器给她条目就显示金币。
     * 其他职业在此一律不作答，仍由各自的监听器与 Wathe 的回退照常决定。
     */
    static @Nullable CanSeeMoney.Result moneyVisibility(@Nullable Role role, boolean playingAndAlive) {
        if (!FruitVendorRules.isFruitVendor(role)) {
            return null;
        }
        return playingAndAlive ? CanSeeMoney.Result.ALLOW : CanSeeMoney.Result.DENY;
    }

    private static @Nullable CanSeeMoney.Result canSeeMoney(PlayerEntity player) {
        if (player == null) {
            return null;
        }
        return moneyVisibility(GameWorldComponent.KEY.get(player.getWorld()).getRole(player),
                GameFunctions.isPlayerPlayingAndAlive(player));
    }

    private static boolean isFruitVendor(PlayerEntity player) {
        return FruitVendorRules.isFruitVendor(GameWorldComponent.KEY.get(player.getWorld()).getRole(player));
    }
}
