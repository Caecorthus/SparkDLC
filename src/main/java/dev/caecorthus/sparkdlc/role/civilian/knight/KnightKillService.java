package dev.caecorthus.sparkdlc.role.civilian.knight;

import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.index.WatheDataComponentTypes;
import dev.doctor4t.wathe.index.WatheItems;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Knight push-off and derringer wrong-target rules; "good" is always
 * {@link KnightRules#isGoodForKnight}.
 * <ul>
 *   <li>Push-off: a train-fall kill credited to the Knight whose victim is good kills the Knight with Wathe's
 *   {@code shot_innocent} ("小脑" in zh_cn).</li>
 *   <li>Reload: killing a good player, with any weapon, never refills a derringer.</li>
 *   <li>Derringer: shooting a good player with it costs the whole sanity bar (100 points); a revolver misfire keeps
 *   only Wathe's own punishment.</li>
 * </ul>
 * 骑士推下车规则与德林加误杀规则；“好人”一律以 {@link KnightRules#isGoodForKnight} 判断。
 * <ul>
 *   <li>推下车：记在骑士名下的坠车击杀若受害者是好人，骑士死于 Wathe 的 {@code shot_innocent}（中文显示为“小脑”）。</li>
 *   <li>装填：以任何武器击杀好人都不会补充德林加。</li>
 *   <li>德林加：用它击中好人扣除整条理智（100 点）；左轮误杀只保留 Wathe 自身的惩罚。</li>
 * </ul>
 */
public final class KnightKillService {
    private static boolean registered;

    private KnightKillService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        KillPlayer.AFTER.register(KnightKillService::afterKill);
    }

    static void afterKill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier deathReason) {
        if (killer == null) {
            return;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(killer.getWorld());
        if (!KnightRules.isKnight(game.getRole(killer))) {
            return;
        }
        // AFTER runs once the victim is dead; the traits' death snapshot keeps Impostor/Conscience readable.
        // AFTER 在受害者死亡后执行；词条的死亡快照使内鬼/善良词条仍可读取。
        boolean good = KnightRules.isGoodForKnight(victim, game);
        if (good && GameConstants.DeathReasons.FELL_OUT_OF_TRAIN.equals(deathReason)) {
            // Non-forced, like Wathe's own SHOT_INNOCENT kill. / 非强制击杀，与 Wathe 自身的 SHOT_INNOCENT 一致。
            GameFunctions.killPlayer(killer, true, null, GameConstants.DeathReasons.SHOT_INNOCENT);
        }
    }

    /**
     * Seam for {@code KnightDerringerReloadMixin}: whether Wathe's kill reload skips every derringer of
     * {@code killer}, i.e. a Knight killed a good player with any weapon. Read inside {@code killPlayer} after
     * {@code markPlayerDead}, which keeps the raw role, and before KillPlayer.AFTER clears the victim's traits.
     * Self-kills keep Wathe's reload.
     * {@code KnightDerringerReloadMixin} 的接缝：Wathe 的击杀装填是否跳过 {@code killer} 的所有德林加，即骑士以任何武器击杀了
     * 好人。在 {@code killPlayer} 内 {@code markPlayerDead} 之后读取（原始职业不变），且早于 KillPlayer.AFTER 清除
     * 受害者的词条。自杀保留 Wathe 的装填。
     */
    public static boolean blocksKillReload(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer) {
        if (killer == null || killer == victim) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(killer.getWorld());
        return KnightRules.isKnight(game.getRole(killer)) && KnightRules.isGoodForKnight(victim, game);
    }

    /**
     * Whether a gun shot is a Knight's derringer shot at a good player. {@code weapon} is Wathe's {@code mainHandStack}
     * of the shot; call it before the target kill, while the victim is alive.
     * 该枪击是否为骑士用德林加射击好人。{@code weapon} 为 Wathe 本次射击的 {@code mainHandStack}；须在目标击杀之前、
     * 受害者仍存活时调用。
     */
    public static boolean isWrongDerringerShot(ServerPlayerEntity shooter, ServerPlayerEntity victim, ItemStack weapon) {
        if (!weapon.isOf(WatheItems.DERRINGER)) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(shooter.getWorld());
        return KnightRules.isKnight(game.getRole(shooter)) && KnightRules.isGoodForKnight(victim, game);
    }

    /**
     * Declares on a Wathe gun shot ({@code mixin.trait.GunShootPayloadMixin}) the sanity cost of a wrong derringer shot
     * ({@link #isWrongDerringerShot}, asked before the kill while the victim is alive): the whole sanity bar, paid only
     * when the victim really died of the shot, at once or, on the pool, at the later bleed-out of the wound it left
     * (2026-12-03, mode parity: the attack carries it there by itself, owner ruling 5). A Knight no longer playing and
     * alive by then has no sanity left to lose.
     * 在 Wathe 枪击（{@code mixin.trait.GunShootPayloadMixin}）上声明德林加误射（{@link #isWrongDerringerShot}，在击杀之前、受害者仍
     * 存活时询问）的理智代价：整条理智，只在受害者确实因这一枪而死时支付，当场或在血量池上于其留下的伤口之后的流血致死时
     * （2026-12-03，模式互通：攻击会自行把它带过去，所有者裁决 5）。届时已不在局中存活的骑士没有理智可失。
     */
    public static void declareWrongDerringerShot(BodyHit.Builder shot, ServerPlayerEntity shooter,
                                                 ServerPlayerEntity victim, ItemStack weapon) {
        if (!isWrongDerringerShot(shooter, victim, weapon)) {
            return;
        }
        shot.whenVictimDies(() -> {
            if (!GameFunctions.isPlayerPlayingAndAlive(shooter)) {
                return;
            }
            PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(shooter);
            // Wathe clamps mood to -1..1 itself; never floor at 0, or a low-sanity Knight would gain sanity.
            // Wathe 自行把理智限制在 -1..1；不得以 0 为下限，否则低理智骑士反而会回理智。
            mood.setMood(mood.getMood() - KnightRules.WRONG_KILL_MOOD_COST);
        });
    }

    /**
     * After the target kill of a wrong derringer shot: a derringer the shot spent stays spent even if something inside
     * the kill call refilled it (the traits' fake-death replenish for Depression / Last Stand victims), so a fake death
     * keeps no bullet and looks like a real good kill. The sanity cost is the shot's attack's
     * ({@link #declareWrongDerringerShot}).
     * 德林加误射的目标击杀之后执行：本次射击已用掉的德林加保持已使用，即使击杀调用内部将其补充（词条对抑郁/背水一战受害者的假死
     * 补弹），使假死不返还子弹、与真实误杀无异。理智代价属于这一枪的攻击（{@link #declareWrongDerringerShot}）。
     */
    public static void keepDerringerSpent(ItemStack derringer, boolean spentBeforeKill) {
        if (spentBeforeKill && !Boolean.TRUE.equals(derringer.get(WatheDataComponentTypes.USED))) {
            derringer.set(WatheDataComponentTypes.USED, true);
        }
    }
}
