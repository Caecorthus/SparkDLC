package dev.caecorthus.sparkdlc.health.ward;

import dev.caecorthus.sparkdlc.util.ServerDisconnectCleanup;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;

/**
 * The ward (灵障; owner 2026-12-13): what other features call to read and change a player's ward
 * ({@link WardComponent}), and the one place the pool's landing takes damage from it. The ward is part of the
 * body-health system, not a protection of the attack core: it has no layers and stops no attack as a whole, it is a
 * second store of body points in front of the body, so it matters only where a hit lands on the pool (in classic mode
 * a kill carries no damage for it to take, as for vanilla Resistance).
 * <ul>
 *     <li>It takes every hit that lands on the pool, whoever or whatever dealt it and whether or not the hit is
 *     offered to shields, after the immunities and the shields have answered and before armour: the points it took
 *     never reach armour (no wear) or a part (no wound). A hit it took whole still counts as landed
 *     ({@code AttackOutcome.WOUNDED}): the victim shows the hit, and the weapon pays what a wound costs.</li>
 *     <li>It does not take the damage of a condition (a bleeding, a strain): that is already inside the body.</li>
 *     <li>It is cleared by Wathe's {@code ResetPlayer} (a round's start and end, the lobby) and by a committed death;
 *     a living participant who disconnects loses it before the player is saved, as Wathe kills a leaver only after
 *     that save.</li>
 * </ul>
 * Nothing grants a ward yet besides {@code /sparkdlc ward}; the owner adds the mechanics later.
 * <p>
 * 灵障（所有者 2026-12-13）：其他功能读取与修改玩家灵障（{@link WardComponent}）时调用的入口，也是血量池落点从中扣除伤害的唯一
 * 位置。灵障属于部位血量系统，而不是攻击核心的一种保护：它没有层数，也不整个挡下任何攻击，只是挡在身体之前的第二份部位伤害点，
 * 因此只在受击落到血量池上时起作用（原模式的击杀不带可供它承受的伤害量，与原版抗性提升相同）。
 * <ul>
 *     <li>它承受落到血量池上的每一次受击，无论由谁或什么造成、也无论该受击是否交给护盾；时机在免疫与护盾作答之后、护甲之前：
 *     它承受的点数不会到达护甲（不损耗）或部位（不留伤口）。被它整个承受的受击仍算作落下（{@code AttackOutcome.WOUNDED}）：
 *     受害者照常表现受击，武器付出的是造成伤势的代价。</li>
 *     <li>它不承受伤病状态造成的伤害（出血、劳损）：那已经在身体之内。</li>
 *     <li>Wathe 的 {@code ResetPlayer}（对局开始与结束、大厅）与已生效的死亡会清空它；存活的参与者断线时，会在玩家存盘之前失去
 *     它，因为 Wathe 对离开者的击杀发生在那次存盘之后。</li>
 * </ul>
 * 目前除 {@code /sparkdlc ward} 之外没有任何东西给予灵障；机制由所有者之后添加。
 */
public final class Wards {
    private static boolean registered;

    private Wards() {
    }

    /** Server start-up: the clears. / 服务端启动：各处清空。 */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ResetPlayer.EVENT.register(Wards::clear);
        KillPlayer.AFTER.register((victim, killer, deathReason) -> clear(victim));
        // Wathe kills a living participant who leaves, but queued: vanilla may have saved the player by then, and the
        // clear above would only reach an entity that is already gone, so the ward would be back on the next login.
        // Wathe 会击杀离开的存活参与者，但那是排队执行的：届时原版可能已经保存了玩家，上面的清空只会落到已不存在的实体上，
        // 灵障会在下次登录时回来。
        ServerDisconnectCleanup.register((player, server) -> {
            if (points(player) > 0 && GameFunctions.isPlayerPlayingAndAlive(player)) {
                clear(player);
            }
        });
    }

    /** Both sides: the ward of {@code player} in body points. / 两端通用：{@code player} 的灵障点数。 */
    public static int points(PlayerEntity player) {
        return WardComponent.KEY.get(player).points();
    }

    /**
     * Server only: sets the ward of {@code player} to {@code points} (below 0 is 0; no upper limit) and returns what
     * is stored. / 仅服务端：把 {@code player} 的灵障设为 {@code points}（小于 0 按 0；没有上限）并返回存入的值。
     */
    public static int set(ServerPlayerEntity player, int points) {
        return WardComponent.KEY.get(player).set(points);
    }

    /**
     * Server only: adds {@code points} to the ward of {@code player} (negative: takes away, never below 0) and
     * returns the new ward. Wards stack without limit.
     * 仅服务端：给 {@code player} 的灵障加上 {@code points}（负数即扣除，不低于 0）并返回新的灵障。灵障可无限叠加。
     */
    public static int grant(ServerPlayerEntity player, int points) {
        WardComponent ward = WardComponent.KEY.get(player);
        return ward.set(WardRules.added(ward.points(), points));
    }

    /** Server only: takes the whole ward of {@code player} away. / 仅服务端：清空 {@code player} 的灵障。 */
    public static void clear(PlayerEntity player) {
        WardComponent.KEY.get(player).set(0);
    }

    /**
     * Server only, for the pool's landing alone ({@code BodyDamageService}): the ward of {@code victim} takes up to
     * {@code incoming} body points of a hit that is landing; returns how many it took (0 without a ward). A ward
     * that took something is heard by everyone around, and one the hit used up is heard breaking.
     * 仅服务端，只供血量池落点使用（{@code BodyDamageService}）：{@code victim} 的灵障从一次正在落下的受击中承受至多
     * {@code incoming} 点；返回实际承受的点数（没有灵障时为 0）。承受了伤害的灵障会被周围所有人听到，被这一击耗尽时则听到破碎声。
     */
    public static int soak(ServerPlayerEntity victim, int incoming) {
        WardComponent ward = WardComponent.KEY.get(victim);
        int soaked = ward.soak(incoming);
        if (soaked > 0) {
            boolean broken = ward.points() == 0;
            victim.getWorld().playSound(null, victim.getX(), victim.getBodyY(0.5), victim.getZ(),
                    broken ? SoundEvents.BLOCK_GLASS_BREAK : SoundEvents.BLOCK_AMETHYST_BLOCK_HIT,
                    SoundCategory.PLAYERS, broken ? 0.8F : 0.6F, broken ? 1.2F : 1.4F);
        }
        return soaked;
    }
}
