package dev.caecorthus.sparkdlc.health.vitality;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.health.condition.BodyConditions;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;

/**
 * The vitality (owner 2026-12-15, {@link VitalityComponent}): what a mode calls to give a player a life that is one
 * HP number behind a recovering shield, and the one place the pool's landing takes damage from it.
 * <ul>
 *     <li>The shield takes every point of a hit while it lasts, then the HP does; armour, its wear and the protection
 *     enchantments have no say, and no part is hit. The immunities, the shields of the attack core, Resistance and
 *     the ward have answered by then, as for any hit.</li>
 *     <li>The shield comes back after {@link VitalityRules#SHIELD_DELAY_TICKS} without a hit; the HP never does
 *     (owner: such a player comes back to life instead).</li>
 *     <li>The player has no body conditions (no bleeding, fracture, pain), so nothing for a medical item to treat.</li>
 *     <li>It ends with Wathe's {@code ResetPlayer} and with a committed death; whoever revives the player starts a new
 *     one ({@link #start}).</li>
 * </ul>
 * 单条生命（所有者 2026-12-15，{@link VitalityComponent}）：模式调用这里，让一名玩家的生命变为挡在可恢复护盾之后的单一血量；也是
 * 血量池落点从中扣除伤害的唯一位置。
 * <ul>
 *     <li>护盾尚存时承受受击的每一点，之后才轮到血量；护甲、护甲损耗与保护类附魔都不参与，也不命中任何部位。此时免疫、攻击核心的
 *     护盾、抗性提升与灵障都已像对待任何受击那样作答。</li>
 *     <li>{@link VitalityRules#SHIELD_DELAY_TICKS} 内没有受击后护盾开始恢复；血量永不恢复（所有者：这样的玩家会复活）。</li>
 *     <li>该玩家没有任何伤病状态（不出血、不骨折、不疼痛），因此医疗物品也无可治疗。</li>
 *     <li>随 Wathe 的 {@code ResetPlayer} 与已生效的死亡结束；让玩家复活的一方负责开始新的一条（{@link #start}）。</li>
 * </ul>
 */
public final class VitalityService {
    /** {@link #hpOf} of a player without a vitality. / 没有单条生命的玩家的 {@link #hpOf}。 */
    public static final int NONE = -1;

    private VitalityService() {
    }

    /** Start-up on both sides. / 两端启动时执行。 */
    public static void register() {
        BodyConditions.registerExemption(SparkDLC.id("vitality"), VitalityService::active);
        ResetPlayer.EVENT.register(VitalityService::end);
        KillPlayer.AFTER.register((victim, killer, deathReason) -> end(victim));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                VitalityComponent vitality = VitalityComponent.KEY.get(player);
                if (vitality.active() && GameFunctions.isPlayerPlayingAndAlive(player)) {
                    vitality.recoverShield();
                }
            }
        });
    }

    /** Both sides: whether the life of {@code player} is one number. / 两端通用：{@code player} 的生命是否为单一数值。 */
    public static boolean active(PlayerEntity player) {
        return VitalityComponent.KEY.get(player).active();
    }

    /** Server only: a new, full life with {@code maxHp} and {@code maxShield} body points. / 仅服务端：开始一条新的、满的生命。 */
    public static void start(ServerPlayerEntity player, int maxHp, int maxShield) {
        VitalityComponent.KEY.get(player).fill(maxHp, maxShield);
    }

    /** Server only: back to the nine parts. / 仅服务端：恢复为九个部位。 */
    public static void end(PlayerEntity player) {
        VitalityComponent vitality = VitalityComponent.KEY.get(player);
        if (vitality.active()) {
            vitality.fill(0, 0);
        }
    }

    /** The current HP of {@code player}, {@link #NONE} without a vitality. / {@code player} 当前的血量；没有单条生命时为 {@link #NONE}。 */
    public static int hpOf(PlayerEntity player) {
        VitalityComponent vitality = VitalityComponent.KEY.get(player);
        return vitality.active() ? vitality.hp() : NONE;
    }

    /** Whether a hit of {@code points} would use up the life of {@code player} now. / {@code points} 点的受击此刻是否会耗尽 {@code player} 的生命。 */
    public static boolean wouldKill(PlayerEntity player, int points) {
        VitalityComponent vitality = VitalityComponent.KEY.get(player);
        return vitality.hp() <= points - VitalityRules.soaked(vitality.shield(), points);
    }

    /**
     * Server only, for the pool's landing alone ({@code BodyDamageService}): the life of {@code victim} takes a hit
     * of {@code points}; returns whether it is used up. A shield that broke is heard by everyone around.
     * 仅服务端，只供血量池落点使用（{@code BodyDamageService}）：{@code victim} 的生命承受 {@code points} 点受击；返回是否耗尽。
     * 护盾破碎时周围所有人都能听到。
     */
    public static boolean strike(ServerPlayerEntity victim, int points) {
        VitalityComponent vitality = VitalityComponent.KEY.get(victim);
        boolean shielded = vitality.shield() > 0;
        vitality.take(points);
        if (shielded && vitality.shield() == 0) {
            victim.getWorld().playSound(null, victim.getX(), victim.getBodyY(0.5), victim.getZ(),
                    SoundEvents.ITEM_SHIELD_BREAK, SoundCategory.PLAYERS, 1.0F, 0.7F);
        }
        return vitality.hp() <= 0;
    }

    /**
     * Server only, for the landing's rollback: puts back the HP {@code victim} had before a hit whose kill was taken
     * back, at least 1; the shield stays spent. / 仅服务端，供落点回滚使用：写回 {@code victim} 在击杀被取消的那一击之前的血量，
     * 至少为 1；护盾的消耗保留。
     */
    public static void takeBack(ServerPlayerEntity victim, int hpBefore) {
        VitalityComponent.KEY.get(victim).restoreHp(hpBefore);
    }
}
