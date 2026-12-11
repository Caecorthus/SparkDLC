package dev.caecorthus.sparkdlc.role.civilian.magicapprentice;

import dev.caecorthus.sparkdlc.item.apprenticewand.ApprenticeWandState;
import dev.caecorthus.sparkdlc.item.apprenticewand.ApprenticeWands;
import dev.caecorthus.sparkdlc.item.apprenticewand.WandSpell;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitShopEntries;
import dev.caecorthus.sparkdlc.util.ShopStacks;
import dev.doctor4t.wathe.api.event.BuildShopEntries;
import dev.doctor4t.wathe.api.event.ShopPurchase;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.util.ShopEntry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The Magic Apprentice's spell shop (StarRailExpress sold the spells in the role's shop; owner 2026-12-08: paid in
 * coins at its prices). On both sides the role's shop is replaced with the five entries of
 * {@link MagicApprenticeShopRules}, each through the Charisma trait's discount; trait entries (the Impostor revolver)
 * are kept across the rebuild. An entry sells no item: its {@code onBuy} unlocks the spell on the buyer's wand
 * ({@link MagicApprenticeShopRules#targetWand}) and returns false, so Wathe charges nothing, when there is no wand or
 * that wand already knows the spell. A deny-only {@code ShopPurchase.BEFORE} explains those refusals and never allows.
 * The spells belong to the wand, so a wand that changes hands keeps what it learned.
 * 魔法学徒的法术商店（StarRailExpress 在该职业商店中出售法术；所有者 2026-12-08：按其价格用金币购买）。在两端把该职业的商店
 * 替换为 {@link MagicApprenticeShopRules} 的五个条目，每个都经过魅力词条折扣；重建时保留词条条目（内鬼左轮）。条目不出售物品：
 * 其 {@code onBuy} 在买家的法杖（{@link MagicApprenticeShopRules#targetWand}）上解锁法术；没有法杖或该法杖已学会该法术时返回
 * false，Wathe 因此不扣钱。只拒绝的 {@code ShopPurchase.BEFORE} 负责说明这些拒绝原因，从不允许。法术属于法杖，因此法杖易手后
 * 仍保留已学会的法术。
 */
public final class MagicApprenticeShopService {
    private static boolean registered;

    private MagicApprenticeShopService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        BuildShopEntries.EVENT.register(MagicApprenticeShopService::buildEntries);
        ShopPurchase.BEFORE.register(MagicApprenticeShopService::beforePurchase);
    }

    /**
     * Role alone decides, never running state: Wathe builds the list on both sides, also while the round is STARTING.
     * 只按职业判定，绝不依赖运行状态：Wathe 在两端构建列表，对局仍处于 STARTING 时也一样。
     */
    private static void buildEntries(PlayerEntity player, BuildShopEntries.ShopContext context) {
        if (!MagicApprenticeRules.isMagicApprentice(GameWorldComponent.KEY.get(player.getWorld()).getRole(player))) {
            return;
        }
        // Trait shop entries (e.g. the Impostor revolver) may already be present; keep them across the rebuild.
        // 词条商店条目（如内鬼左轮）可能已先加入；重建时保留它们。
        List<ShopEntry> preservedTraitEntries = TraitShopEntries.capture(context);
        context.clearEntries();
        for (MagicApprenticeShopRules.EntrySpec spec : MagicApprenticeShopRules.entries()) {
            context.addEntry(SparkTraitsApi.discountShopEntryForCharisma(player, spellEntry(spec)));
        }
        TraitShopEntries.restore(context, preservedTraitEntries);
    }

    private static ShopEntry spellEntry(MagicApprenticeShopRules.EntrySpec spec) {
        // The icon is a display-only stack named after the spell; nothing is handed out.
        // 图标是以法术命名的仅展示物品堆；不发放任何物品。
        ItemStack display = ShopStacks.display(new ItemStack(spec.icon()), spec.nameKey());
        WandSpell spell = spec.spell();
        return new ShopEntry.Builder(spec.id(), display, spec.price(), ShopEntry.Type.TOOL)
                .onBuy(buyer -> buyer instanceof ServerPlayerEntity serverBuyer && learn(serverBuyer, spell))
                .build();
    }

    /**
     * Deny-only: our entries only (everything else returns null untouched), then the readable refusal; never allow.
     * {@code onBuy} stays the authoritative backstop.
     * 只拒绝：只处理本商店条目（其余一律原样返回 null），再给出可读的拒绝原因；从不允许。{@code onBuy} 仍是权威的最后防线。
     */
    private static @Nullable ShopPurchase.PurchaseResult beforePurchase(ServerPlayerEntity player, ShopEntry entry,
                                                                        int index) {
        MagicApprenticeShopRules.EntrySpec spec = MagicApprenticeShopRules.entry(entry.id());
        if (spec == null) {
            return null;
        }
        String denial = denial(player, spec.spell());
        return denial == null ? null : ShopPurchase.PurchaseResult.deny(denial);
    }

    private static @Nullable String denial(PlayerEntity player, WandSpell spell) {
        ItemStack wand = MagicApprenticeShopRules.targetWand(player);
        return MagicApprenticeShopRules.denial(wand != null,
                wand != null && ApprenticeWands.state(wand).isUnlocked(spell));
    }

    /**
     * Server purchase on the server thread: true charges the price, false charges nothing. The spell is unlocked
     * here, before Wathe takes the coins; Wathe has already checked the balance, so a true result is always paid for.
     * 服务端线程上的购买：返回 true 扣费，false 不扣费。法术在这里解锁，先于 Wathe 扣除金币；Wathe 此前已检查余额，因此返回
     * true 的购买一定会被扣费。
     */
    static boolean learn(ServerPlayerEntity buyer, WandSpell spell) {
        ItemStack wand = MagicApprenticeShopRules.targetWand(buyer);
        if (wand == null) {
            return false;
        }
        ApprenticeWandState state = ApprenticeWands.state(wand);
        if (state.isUnlocked(spell)) {
            return false;
        }
        ApprenticeWands.setState(wand, state.unlock(spell));
        buyer.getInventory().markDirty();
        buyer.sendMessage(Text.translatable(MagicApprenticeShopRules.LEARNED_KEY,
                Text.translatable("spell.sparkdlc.apprentice_wand." + spell.key())), true);
        return true;
    }
}
