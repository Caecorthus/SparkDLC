package dev.caecorthus.sparkdlc.role.neutral.vulture;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryDelivery;
import dev.caecorthus.sparkdlc.role.neutral.vulture.revolver.StandardRevolverRules;
import dev.caecorthus.sparkdlc.role.neutral.vulture.revolver.StandardRevolverService;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.ShopStacks;
import dev.doctor4t.wathe.api.event.BuildShopEntries;
import dev.doctor4t.wathe.api.event.CanSeeMoney;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.util.ShopEntry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.agmas.noellesroles.ModEffects;
import org.jetbrains.annotations.Nullable;

/**
 * The Vulture's economy, shop and starter gun (owner 2026-12-13, {@link VultureShopRules}).
 * <ul>
 *   <li>Money: shown to a Vulture while alive, hidden once dead ({@code CanSeeMoney}, Pathogen's contract); the only
 *   income is the every-third-body bonus ({@link VultureEatService}); the balance starts at Wathe's 0.</li>
 *   <li>Shop (the exact Vulture role, each entry through the Charisma discount): 制式左轮子弹, 75 coins, loads one round into
 *   the buyer's Standard Revolver (main hand first, up to 6) and charges nothing without one or when full; 一层护盾, 75 coins,
 *   a 30 s purchase cooldown, one more NoellesRoles whiskey shield layer whose stack lasts at least 60 s from now
 *   ({@link VultureShopRules#shieldDuration}).</li>
 *   <li>Starter gun: at round start every living Vulture gets one unloaded Standard Revolver (a shown slot, else the
 *   inventory, else at the feet), unless already carrying one. A mid-round conversion gets none.</li>
 * </ul>
 * 秃鹫的经济、商店与开局枪械（所有者 2026-12-13，{@link VultureShopRules}）。
 * <ul>
 *   <li>金币：秃鹫存活时可见，死亡后隐藏（{@code CanSeeMoney}，沿用病原体的约定）；唯一收入是每吃三具尸体的奖励
 *   （{@link VultureEatService}）；余额从 Wathe 的 0 开始。</li>
 *   <li>商店（仅精确的秃鹫身份，每个条目都经过魅力折扣）：制式左轮子弹，75 金币，不限量，向买家的制式左轮（优先主手）装填一发，
 *   没有左轮时不扣费；一层护盾，75 金币，购买冷却 30 秒，多一层 NoellesRoles 威士忌护盾，整叠持续时间至少为从现在起 60 秒
 *   （{@link VultureShopRules#shieldDuration}）。</li>
 *   <li>开局枪械：开局时每名存活的秃鹫获得一把未装弹的制式左轮（显示栏位，否则物品栏，否则脚下），已带有时不再发放。局中转职
 *   不发放。</li>
 * </ul>
 */
public final class VultureShopService {
    private static boolean registered;

    private VultureShopService() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        CanSeeMoney.EVENT.register(VultureShopService::canSeeMoney);
        BuildShopEntries.EVENT.register(VultureShopService::buildShopEntries);
        GameEvents.ON_FINISH_INITIALIZE.register((world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                grantStarterGuns(serverWorld, game);
            }
        });
    }

    /** Synced role and death facts only, so both sides agree. / 只读取已同步的身份与死亡信息，两端结果一致。 */
    private static @Nullable CanSeeMoney.Result canSeeMoney(@Nullable PlayerEntity player) {
        if (player == null) {
            return null;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        Boolean visible = VultureShopRules.moneyVisible(game.getRole(player), game.isPlayerDead(player.getUuid()));
        if (visible == null) {
            return null;
        }
        return visible ? CanSeeMoney.Result.ALLOW : CanSeeMoney.Result.DENY;
    }

    private static void buildShopEntries(PlayerEntity player, BuildShopEntries.ShopContext context) {
        if (player == null
                || !VultureSkateboardRules.isVulture(GameWorldComponent.KEY.get(player.getWorld()).getRole(player))) {
            return;
        }
        for (String entryId : VultureShopRules.shopEntryIds()) {
            context.addEntry(SparkTraitsApi.discountShopEntryForCharisma(player, entry(entryId)));
        }
    }

    private static ShopEntry entry(String entryId) {
        if (VultureShopRules.SHIELD_ENTRY_ID.equals(entryId)) {
            return new ShopEntry.Builder(
                    VultureShopRules.SHIELD_ENTRY_ID,
                    ShopStacks.display(new ItemStack(Items.SHIELD), "shop.sparkdlc.vulture_shield"),
                    VultureShopRules.SHIELD_PRICE,
                    ShopEntry.Type.TOOL
            ).cooldown(VultureShopRules.SHIELD_COOLDOWN_TICKS)
                    .onBuy(VultureShopService::buyShield)
                    .build();
        }
        return new ShopEntry.Builder(
                VultureShopRules.ROUND_ENTRY_ID,
                ShopStacks.display(SparkDlcItems.standardRevolver().getDefaultStack(), "shop.sparkdlc.vulture_round"),
                VultureShopRules.ROUND_PRICE,
                ShopEntry.Type.WEAPON
        ).onBuy(VultureShopService::buyRound)
                .build();
    }

    /**
     * False (nothing charged) without a Standard Revolver or when every one carried is full.
     * 没有制式左轮或身上每把都已装满时返回 false（不扣费）。
     */
    private static boolean buyRound(PlayerEntity player) {
        StandardRevolverService.LoadResult result = StandardRevolverService.loadRound(player);
        if (result == StandardRevolverService.LoadResult.LOADED) {
            return true;
        }
        Text refusal = result == StandardRevolverService.LoadResult.FULL
                ? Text.translatable("message.sparkdlc.vulture.standard_revolver_full", StandardRevolverRules.MAX_ROUNDS)
                : Text.translatable("message.sparkdlc.vulture.no_standard_revolver");
        player.sendMessage(refusal.copy().formatted(Formatting.RED), true);
        return false;
    }

    /**
     * One more whiskey layer (layers = amplifier + 1), the stack's duration {@code max(remaining, 60 s)}, infinite kept;
     * NoellesRoles' own effect flags. The stack is rebuilt because {@code addStatusEffect} would not lower nor keep a
     * duration as needed.
     * 多一层威士忌护盾（层数 = 等级 + 1），整叠时长为 {@code max(剩余, 60 秒)}，无限保持无限；沿用 NoellesRoles 自身的效果
     * 标志位。由于 {@code addStatusEffect} 无法按需保留时长，因此重建整叠。
     */
    private static boolean buyShield(PlayerEntity player) {
        StatusEffectInstance existing = player.getStatusEffect(ModEffects.WHISKEY_SHIELD);
        int amplifier = existing == null ? 0 : existing.getAmplifier() + 1;
        int duration = VultureShopRules.shieldDuration(existing != null,
                existing == null ? 0 : existing.getDuration());
        if (existing != null) {
            player.removeStatusEffect(ModEffects.WHISKEY_SHIELD);
        }
        player.addStatusEffect(new StatusEffectInstance(
                ModEffects.WHISKEY_SHIELD, duration, amplifier, false, false, true));
        return true;
    }

    private static void grantStarterGuns(ServerWorld world, GameWorldComponent game) {
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (!VultureSkateboardRules.isVulture(game.getRole(player)) || game.isPlayerDead(player.getUuid())
                    || player.isSpectator() || StandardRevolverService.carries(player)) {
                continue;
            }
            ItemStack gun = new ItemStack(SparkDlcItems.standardRevolver());
            PlayerInventory inventory = player.getInventory();
            if (!LimitedInventoryDelivery.insertInShownSlot(player, gun)) {
                inventory.offerOrDrop(gun);
            }
            inventory.markDirty();
            player.currentScreenHandler.sendContentUpdates();
        }
    }
}
