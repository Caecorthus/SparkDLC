package dev.caecorthus.sparkdlc.role.civilian.noa;

import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Noa's two {@code KillPlayer.AFTER} rules, server only:
 * <ul>
 *   <li>Knife innocent kill: a Noa who kills a good player (SparkFactionApi effective faction CIVILIAN) with Wathe's
 *   knife dies with Wathe's own SHOT_INNOCENT ("小脑", owner 2026-11-04), exactly like the Recruit. Skipped only for a
 *   confirmed Impostor-trait holder. Her revolver keeps Wathe's own innocent-shot punishment.</li>
 *   <li>Big dog portrait: anyone except a Noa who kills within {@link NoaRules#DOG_RADIUS} of a player carrying the
 *   portrait (any inventory slot or the off hand) is slowed IV and blinded for 5 s. The carrier's role is never read
 *   (owner 2026-12-01: a standalone item is never bound to a role): the carrier must be a living participant, or the
 *   victim at the moment of dying, and never the killer (nobody's own dog turns on them). A Noa who kills is immune,
 *   whoever carries the portrait (owner 2026-11-04, a rule about the killer); a Vigilante is not.</li>
 * </ul>
 * 诺亚的两条 {@code KillPlayer.AFTER} 规则，仅服务端：
 * 用刀误杀：诺亚用 Wathe 的刀杀死好人（SparkFactionApi 有效阵营为 CIVILIAN）时，以 Wathe 自身的 SHOT_INNOCENT 处死
 * （“小脑”，所有者 2026-11-04），与新兵完全一致；只在确认持有内鬼词条时跳过。左轮仍按 Wathe 自身的误杀惩罚。
 * 大狗画像：有玩家携带画像（任意背包格或副手）时，除诺亚以外任何在其 {@link NoaRules#DOG_RADIUS} 格内杀人的人都会被缓慢 IV
 * 并失明 5 秒。从不读取携带者的职业（所有者 2026-12-01：单独作为物品的东西永远不绑定角色）：携带者须是存活的参与者，或正是
 * 在这一刻死去的受害者本人，且绝不是凶手自己（没有人会被自己的大狗盯上）。杀人的诺亚免疫，不论画像在谁身上
 * （所有者 2026-11-04，这是针对凶手的规则）；义警不免疫。
 */
final class NoaKillWatch {
    /** SparkFactionApi skill id for the dog's punishment. / 大狗惩罚的 SparkFactionApi 技能 id。 */
    static final Identifier DOG_SKILL_ID = SparkDLC.id("noa_dog");

    private NoaKillWatch() {
    }

    static void afterKill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier deathReason) {
        if (killer == null || killer == victim) {
            return;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(killer.getServerWorld());
        if (NoaRules.isNoa(game.getRole(killer))) {
            punishKnifeInnocentKill(victim, killer, deathReason, game);
            return;
        }
        if (game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE) {
            watchWithDog(victim, killer, game);
        }
    }

    private static void punishKnifeInnocentKill(ServerPlayerEntity victim, ServerPlayerEntity noa,
                                                Identifier deathReason, GameWorldComponent game) {
        // Judged by the weapon of the death cause: a victim who bleeds out of Noa's knife wound is the knife's kill
        // (owner 2026-12-02). / 按死因的武器评判：因诺亚的刀伤流血而死的受害者算作这把刀的击杀（所有者 2026-12-02）。
        if (!GameConstants.DeathReasons.KNIFE.equals(DeathCause.of(victim, deathReason).weapon())
                || !FactionIds.CIVILIAN.equals(SparkFactionApi.resolveEffectiveFaction(victim, game))
                || SparkTraitsApi.hasActiveTrait(noa, TraitIds.IMPOSTOR)
                || !GameFunctions.isPlayerPlayingAndAlive(noa)) {
            return;
        }
        // Non-forced, exactly Wathe's own SHOT_INNOCENT kill ("小脑" in zh_cn). / 非强制，即 Wathe 自身的
        // SHOT_INNOCENT 击杀（中文 lang 中显示为“小脑”）。
        GameFunctions.killPlayer(noa, true, null, GameConstants.DeathReasons.SHOT_INNOCENT);
    }

    private static void watchWithDog(ServerPlayerEntity victim, ServerPlayerEntity killer, GameWorldComponent game) {
        double radiusSquared = NoaRules.DOG_RADIUS * NoaRules.DOG_RADIUS;
        for (ServerPlayerEntity carrier : killer.getServerWorld().getPlayers()) {
            if (carrier == killer
                    || !(carrier == victim || GameFunctions.isPlayerPlayingAndAlive(carrier) && !carrier.isSpectator())
                    || carrier.squaredDistanceTo(killer) > radiusSquared
                    || !carriesPortrait(carrier)
                    || !SparkFactionApi.canAffectPlayer(carrier, killer, DOG_SKILL_ID, game)) {
                continue;
            }
            punish(carrier, killer);
            return;
        }
    }

    private static void punish(ServerPlayerEntity carrier, ServerPlayerEntity killer) {
        killer.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, NoaRules.DOG_PUNISH_TICKS, 3,
                false, false, true));
        killer.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, NoaRules.DOG_PUNISH_TICKS, 0,
                false, false, true));
        ServerWorld world = killer.getServerWorld();
        world.playSound(null, killer.getX(), killer.getY(), killer.getZ(), SoundEvents.ENTITY_WOLF_GROWL,
                SoundCategory.PLAYERS, 1.0F, 1.0F);
        killer.sendMessage(Text.translatable("message.sparkdlc.noa.dog.punished").formatted(Formatting.RED), true);
        carrier.sendMessage(Text.translatable("message.sparkdlc.noa.dog.locked", killer.getDisplayName())
                .formatted(Formatting.GOLD), true);
        NoaReplay.recordDogWatch(carrier, killer);
    }

    /** Main inventory (hotbar included) or the off hand. / 主背包（含快捷栏）或副手。 */
    static boolean carriesPortrait(PlayerEntity player) {
        PlayerInventory inventory = player.getInventory();
        for (ItemStack stack : inventory.main) {
            if (isPortrait(stack)) {
                return true;
            }
        }
        for (ItemStack stack : inventory.offHand) {
            if (isPortrait(stack)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isPortrait(ItemStack stack) {
        return !stack.isEmpty() && NoaRules.DOG_PORTRAIT_ITEM_ID.equals(Registries.ITEM.getId(stack.getItem()));
    }
}
