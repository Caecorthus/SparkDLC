/*
 * Derived from StarRailExpress NRCombatEvents (the JOJO gun cooldown) and NRDeathEvents (the JOJO revolver drop) at
 * commit 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.jotaro;

import dev.caecorthus.sparkdlc.item.pistol.Pistols;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.index.tag.WatheItemTags;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Jotaro's two passives. Both belong to the role, not to an item: the guns themselves fire for whoever holds them.
 *
 * <p><b>Gun cooldown ×2</b> (owner 2026-12-09: "被动：枪的冷却增加一倍"): one
 * {@code SparkTraitsApi.registerItemCooldownModifier} (the Commander's pattern), asked for every ordinary cooldown write
 * on the server. A write for a Jotaro, in an ACTIVE round, on a gun (Wathe's {@code wathe:guns} tag or the mod's
 * {@code sparkdlc:pistols} tag) is doubled. The round-start gun lock is written while the round is STARTING and keeps
 * its length; exact writes are never asked. The client sees the longer sweep through vanilla's own cooldown sync.</p>
 *
 * <p><b>Revolver on death</b> (owner 2026-12-09: "死亡后掉落左轮手枪"): a {@code KillPlayer.AFTER} observer (the Blade of
 * Justice holder's shape): one Wathe revolver dropped at a Jotaro whose death was committed, as Wathe's own death loop
 * drops. It comes on top of any gun he carried, which Wathe's loop drops by its own rule (StarRailExpress: one, plus
 * one per carried gun).</p>
 *
 * 承太郎的两项被动。两者都属于职业而非物品：枪本身谁拿着谁都能开。
 *
 * <p><b>枪械冷却 ×2</b>（所有者 2026-12-09：“被动：枪的冷却增加一倍”）：一条 {@code SparkTraitsApi.registerItemCooldownModifier}
 * （指挥官的写法），服务端每次普通冷却写入都会询问。ACTIVE 回合中为承太郎写入的枪械（Wathe 的 {@code wathe:guns} 标签或本模组的
 * {@code sparkdlc:pistols} 标签）冷却翻倍。开局的枪械锁定在回合为 STARTING 时写入，保持原时长；精确写入从不询问。客户端经原版自身的
 * 冷却同步看到更长的冷却。</p>
 *
 * <p><b>死亡掉落左轮</b>（所有者 2026-12-09：“死亡后掉落左轮手枪”）：{@code KillPlayer.AFTER} 观察者（正义之刃持有者的写法）：
 * 在死亡已成立的承太郎处掉落一把 Wathe 左轮，掉落方式与 Wathe 自身的死亡循环相同。它在他随身携带的枪之外另算，那些枪由 Wathe 的
 * 循环按其自身规则掉落（StarRailExpress：一把，外加每把随身的枪各一把）。</p>
 */
public final class JotaroPassiveService {
    private static boolean registered;

    private JotaroPassiveService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        SparkTraitsApi.registerItemCooldownModifier(JotaroPassiveService::gunCooldown);
        KillPlayer.AFTER.register((victim, killer, reason) -> afterKill(victim));
    }

    /** The modifier body; public for the Commander-style method reference only. / 修正主体。 */
    public static int gunCooldown(ServerPlayerEntity player, Item item, int ticks) {
        if (player == null || item == null || ticks <= 0) {
            return ticks;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        // Role first: every other player's write leaves here. / 先判职业：其他玩家的写入在此返回。
        if (!JotaroRules.isJotaro(game.getRole(player))) {
            return ticks;
        }
        return JotaroRules.gunCooldown(true, game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                isGun(item), ticks);
    }

    /** Wathe's guns and every handgun of the mod. / Wathe 的枪以及本模组的所有手枪。 */
    static boolean isGun(Item item) {
        ItemStack stack = item.getDefaultStack();
        return stack.isIn(WatheItemTags.GUNS) || Pistols.isPistol(stack);
    }

    static void afterKill(ServerPlayerEntity victim) {
        if (victim == null) {
            return;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(victim.getWorld());
        if (JotaroRules.dropsRevolver(JotaroRules.isJotaro(game.getRole(victim)),
                game.isPlayerDead(victim.getUuid()), SparkTraitsApi.isLastStandDeathIntercepted(victim))) {
            victim.dropItem(new ItemStack(WatheItems.REVOLVER), true, false);
        }
    }
}
