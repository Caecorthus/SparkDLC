package dev.caecorthus.sparkdlc.role.killer.commander;

import dev.caecorthus.sparkdlc.item.m67.M67ShopService;
import dev.caecorthus.sparkdlc.item.staticrope.StaticRopeService;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.event.BuildShopEntries;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.util.ShopEntry;
import net.minecraft.item.Item;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.Set;

/**
 * The Commander's shop and weapon timing. The shop keeps only knife, lockpick, revolver (200) and body bag (50); as the
 * last living killer it also offers Wathe's grenade and psycho mode, appended so earlier purchase indices stay valid.
 * The last killer's revolver cooldowns are 30% shorter, and in psycho (Wathe's own timer, shield and music, but no bat)
 * revolver and knife cooldowns are at most 5 s.
 * 指挥官的商店与武器时序。商店只保留匕首、撬锁器、左轮（200）与尸袋（50）；成为最后存活的杀手时追加 Wathe 的手雷与疯魔模式，
 * 追加在末尾以保持原有购买索引有效。最后杀手的左轮冷却缩短 30%；疯魔期间（沿用 Wathe 的计时、护盾与音乐，但不发球棒）左轮与
 * 匕首冷却最多 5 秒。
 */
public final class CommanderShop {
    public static final int PSYCHO_WEAPON_COOLDOWN = 5 * 20;
    private static final Set<String> NORMAL_ENTRIES = Set.of("knife", "lockpick", "revolver", "body_bag");
    private static final Set<String> LAST_KILLER_ENTRIES = Set.of("grenade", "psycho_mode");

    private CommanderShop() {}

    static void register() {
        // The M67 is appended after every shop listener, so the Commander opts out through its hook; he keeps only
        // Wathe's grenade. / M67 在所有商店监听器之后追加，指挥官因此通过其钩子退出；他只保留 Wathe 的手雷。
        M67ShopService.registerExclusion(CommanderRole::isCommander);
        // The static rope deployer (every killer) sits before the last-killer rows, so every index stays put when they
        // appear. / 包芯静力绳放置器（所有杀手）排在最后杀手条目之前，它们出现时所有下标保持不变。
        StaticRopeService.registerLateRows(CommanderRole::isCommander, LAST_KILLER_ENTRIES);
        // Last-killer revolver cut and psycho cap, on ordinary cooldown writes only (exact writes keep their length).
        // 最后杀手的左轮缩短与疯魔上限，只作用于普通冷却写入（精确写入保持原时长）。
        SparkTraitsApi.registerItemCooldownModifier(CommanderShop::weaponCooldown);
        BuildShopEntries.EVENT.register((player, context) -> {
            if (!CommanderRole.isCommander(player)) return;
            boolean unlocked = CommanderRole.lastKillerUnlocked(player);
            var entries = context.getEntries();
            var unlockedEntries = unlocked ? entries.stream()
                    .filter(entry -> LAST_KILLER_ENTRIES.contains(entry.id())).toList() : java.util.List.<ShopEntry>of();
            entries.removeIf(entry -> !NORMAL_ENTRIES.contains(entry.id()));
            entries.replaceAll(entry -> switch (entry.id()) {
                case "revolver" -> withPrice(entry, 200);
                case "body_bag" -> withPrice(entry, 50);
                default -> entry;
            });
            if (entries.stream().noneMatch(entry -> "body_bag".equals(entry.id()))) {
                context.addEntry(new ShopEntry.Builder("body_bag", WatheItems.BODY_BAG.getDefaultStack(),
                        50, ShopEntry.Type.TOOL).build());
            }
            // Keep existing purchase indices stable when the last-killer entries appear.
            // 解锁最后杀手的商品时，保留原有商品购买索引。
            entries.addAll(unlockedEntries);
        });
    }

    private static ShopEntry withPrice(ShopEntry entry, int price) {
        return new ShopEntry.Builder(entry.id(), entry.displayStack(), price, entry.type())
                .actualStack(entry.getActualStack()).stock(entry.maxStock()).cooldown(entry.cooldownTicks())
                .initialCooldown(entry.initialCooldownTicks()).onBuy(entry::onBuy).build();
    }

    // Preserve exact locks and use Wathe's stock psycho timer and armour. Called for ordinary (non-exact) cooldown
    // writes only; psycho caps, it never lengthens a shorter cooldown.
    // 精确写入的锁定时长保持原值；疯魔计时和护盾沿用 Wathe。仅对普通（非精确）冷却写入调用；疯魔只设上限，绝不延长更短的冷却。
    public static int weaponCooldown(ServerPlayerEntity player, Item item, int ticks) {
        if (player == null || !CommanderRole.lastKillerUnlocked(player)
                || !CommanderRole.isCommander(player) || !CommanderRole.active(player) || ticks <= 0) return ticks;
        if (PlayerPsychoComponent.KEY.get(player).getPsychoTicks() > 0
                && (item == WatheItems.REVOLVER || item == WatheItems.KNIFE)) return Math.min(ticks, PSYCHO_WEAPON_COOLDOWN);
        return item == WatheItems.REVOLVER ? ticks * 7 / 10 : ticks;
    }

    public static boolean mayStartPsycho(ServerPlayerEntity player) {
        return CommanderRole.lastKillerUnlocked(player) && CommanderRole.active(player)
                && PlayerPsychoComponent.KEY.get(player).getPsychoTicks() <= 0;
    }

    public static void refreshPsychoCooldowns(ServerPlayerEntity player) {
        player.getItemCooldownManager().remove(WatheItems.REVOLVER);
        player.getItemCooldownManager().remove(WatheItems.KNIFE);
        player.getItemCooldownManager().remove(WatheItems.GRENADE);
    }
}
