package dev.caecorthus.sparkdlc.item.bat;

import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.MeleeAttackDamage;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianRecordedAction;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianServerHooks;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.index.WatheSounds;
import net.fabricmc.fabric.api.item.v1.DefaultItemComponentEvents;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;

/**
 * The Wathe bat as one attack of the attack core (owner's damage sheet, 2026-11-30; one entry point, 2026-12-03). Wathe's
 * own {@code PlayerEntity.attack} wrapper kills the victim of a fully charged bat swing outright ({@code killPlayer(victim,
 * true, attacker, DeathReasons.BAT)}, then its hit sound and the attack-charge reset) and never reaches vanilla's attack,
 * so the swing is taken over just around that wrapper ({@code mixin.item.bat.PlayerEntityBatBodyHitMixin}, and the
 * Silencer's own quiet branch, which kills where Wathe would) and struck through {@code Attacks.strike}
 * ({@link #strike}), with Wathe's very kill call as its kill. In classic mode that is the kill, as Wathe made it. On
 * the pool the swing is one hit of the bat's attack damage ({@link #HIT_DAMAGE}, carried by the bat as its attribute,
 * {@link #register}, and read from the swung stack) on the part the attacker's look strikes, through the armour over
 * it, landed directly like a knife stab (no hurt cooldown read or started), killing only for a lethal pool. A hit that
 * lands shows the vanilla hurt and knocks the victim back as any vanilla hit with an attacker does
 * ({@link #KNOCKBACK}); a voided or absorbed one shows nothing. Wathe's hit sound and charge reset follow every
 * swing, as before. The uncharged click is not this: in a round Wathe refuses it on a player for anyone not in
 * creative (no {@code AllowPlayerPunching} listener answers yes for the bat); only a creative attacker's click
 * reaches vanilla's attack, as the bat's attack damage scaled by the attack charge ({@link #register}). For every
 * non-player target (a Raven Form crow, a Partygoer, a puppet, a drone: each answered by its own hook before this) the
 * bat is what it was. The bat has no friendly-fire rule and nothing of its own that waits for a kill. A recording
 * Magician's swing is recorded as {@code BAT_HIT} at the swing, whatever becomes of it, because Wathe's kill call, its
 * only anchor before, runs for a lethal pool only on the pool ({@link #isLandingASwing}).
 *
 * 作为攻击核心一次攻击的 Wathe 球棒（所有者伤害表，2026-11-30；唯一入口，2026-12-03）。Wathe 自己的 {@code PlayerEntity.attack}
 * 包装会直接击杀满蓄力球棒挥击的受害者（{@code killPlayer(victim, true, attacker, DeathReasons.BAT)}，随后是命中音与攻击蓄力
 * 重置），并且从不进入原版攻击，因此这一挥在紧贴该包装的外层被接管（{@code mixin.item.bat.PlayerEntityBatBodyHitMixin}，以及静语者
 * 在 Wathe 本会击杀之处自行击杀的静音分支），经 {@code Attacks.strike} 打出（{@link #strike}），以 Wathe 的同一个击杀调用作为击杀。
 * 原模式下这就是击杀，与 Wathe 所做的一致。在血量池上，这一挥是一次球棒攻击伤害的受击（{@link #HIT_DAMAGE}，作为属性由球棒携带，
 * {@link #register}，并从挥出的物品堆读取），落在攻击者视线击中的部位，经过
 * 其上的护甲，像小刀刺击一样直接落下（不读取也不开始受击冷却），只有血量池致死时才击杀。落下的受击表现原版
 * 受击，并像任何带攻击者的原版受击一样击退受害者（{@link #KNOCKBACK}）；被判无效或被吸收的受击不作任何表现。Wathe 的命中音与
 * 蓄力重置照旧跟随每一次挥击。未蓄满的点击不在此列：对局中 Wathe 拒绝非创造模式玩家用它攻击玩家（没有任何 {@code AllowPlayerPunching} 监听器对球棒
 * 回答是）；只有创造模式攻击者的点击会进入原版攻击，数值为球棒的攻击伤害按攻击蓄力缩放（{@link #register}）。所有非玩家目标
 * （化鸦乌鸦、派对客、皮套、无人机：各自的钩子在此之前作答）时，球棒与以往完全一致。球棒没有误伤规则，也没有任何只在击杀后才
 * 发生的效果。录制中魔术师的挥击在挥出时即录制为 {@code BAT_HIT}，无论其结局如何，因为原先唯一的锚点 Wathe 击杀调用在血量池上
 * 只在致死时执行（{@link #isLandingASwing}）。
 */
public final class WatheBat {
    /**
     * A fully charged bat hit, vanilla points (owner's damage sheet, 2026-11-30: {@code bat.hit = 10}, 100 body
     * points): the bat's attack-damage attribute ({@link #register}), which the hit reads from the stack.
     * 满蓄力球棒的一击，原版点数（所有者伤害表，2026-11-30：{@code bat.hit = 10}，即 100 部位点）：即球棒的攻击伤害属性
     * （{@link #register}），这一击从物品堆读取它。
     */
    public static final float HIT_DAMAGE = 10.0F;
    /**
     * The knockback of a landed hit: what {@code LivingEntity.damage} gives any hit with an attacker.
     * 落下的受击的击退：{@code LivingEntity.damage} 给予任何带攻击者受击的击退。
     */
    public static final float KNOCKBACK = 0.4F;
    /** Wathe's charge test of a bat swing. / Wathe 对球棒挥击的蓄力判定。 */
    private static final float CHARGE_BASE = 0.5F;
    /** See {@link #isLandingASwing}. / 见 {@link #isLandingASwing}。 */
    private static final ThreadLocal<Boolean> LANDING = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private static boolean registered;

    private WatheBat() {
    }

    /**
     * Registered once from {@code SparkDLC#onInitialize}: Wathe's bat carries {@link #HIT_DAMAGE} as its main-hand
     * attack damage, added to its default components (Fabric's {@code DefaultItemComponentEvents.MODIFY}) in place of
     * Wathe's wooden-axe damage modifier, its -3 attack speed kept. Vanilla's own attack reads it too (owner
     * 2026-12-01): wherever an uncharged click reaches vanilla (a creative attacker, or a non-player target), it is
     * the bat's 10 scaled by the attack charge.
     * 由 {@code SparkDLC#onInitialize} 注册一次：Wathe 球棒以主手攻击伤害携带 {@link #HIT_DAMAGE}，通过 Fabric 的
     * {@code DefaultItemComponentEvents.MODIFY} 加入其默认组件，取代 Wathe 的木斧伤害修饰，保留其 -3 攻速。原版自身攻击同样读取它
     * （所有者 2026-12-01）：未蓄满点击凡进入原版之处（创造模式攻击者，或非玩家目标），都是球棒的 10 按攻击蓄力缩放。
     */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        DefaultItemComponentEvents.MODIFY.register(context -> context.modify(WatheItems.BAT, components ->
                components.add(DataComponentTypes.ATTRIBUTE_MODIFIERS, MeleeAttackDamage.withAttackDamage(
                        components.getOrDefault(DataComponentTypes.ATTRIBUTE_MODIFIERS,
                                AttributeModifiersComponent.DEFAULT), HIT_DAMAGE))));
    }

    /**
     * Whether {@code attacker} swings a fully charged bat: Wathe's own test of its bat kill (main-hand bat, attack
     * charge full at a 0.5 base). / {@code attacker} 是否挥出满蓄力的球棒：即 Wathe 自身对球棒击杀的判定（主手球棒，以 0.5 为基准
     * 的攻击蓄力已满）。
     */
    public static boolean isFullChargeSwing(PlayerEntity attacker) {
        return attacker.getMainHandStack().isOf(WatheItems.BAT) && attacker.getAttackCooldownProgress(CHARGE_BASE) >= 1.0F;
    }

    /**
     * A fully charged swing of {@code attacker} at {@code victim}, one attack struck through {@code Attacks.strike} with
     * {@code kill} (Wathe's {@code killPlayer(victim, true, attacker, DeathReasons.BAT)}) as its kill: the kill itself
     * in classic mode, the hit of the class comment on the pool, killing only for a lethal pool. Answers what became of
     * it. The caller plays its sound and resets the charge itself, as it did after the kill.
     * {@code attacker} 对 {@code victim} 的一次满蓄力挥击：经 {@code Attacks.strike} 打出的一次攻击，以 {@code kill}（Wathe 的
     * {@code killPlayer(victim, true, attacker, DeathReasons.BAT)}）作为击杀：原模式下即击杀本身，在血量池上为类注释所述的受击，只有
     * 血量池致死时才击杀。返回它的结局。调用方像击杀之后那样自行播放音效并重置蓄力。
     */
    public static AttackOutcome strike(ServerPlayerEntity attacker, ServerPlayerEntity victim, Runnable kill) {
        // A recording Magician's accepted swing: Wathe's kill call was its only anchor, and on the pool that call runs
        // only for a lethal pool, so the swing is recorded here, whatever becomes of it, as every such swing was.
        // 录制中魔术师被接受的一挥：Wathe 的击杀调用原是它唯一的锚点，而在血量池上该调用只在致死时执行，因此在这里录制这一挥，
        // 无论其结局如何，与以往每一次这样的挥击一致。
        MagicianServerHooks.record(attacker, MagicianRecordedAction.Type.BAT_HIT);
        ServerWorld world = victim.getServerWorld();
        boolean outer = LANDING.get();
        LANDING.set(Boolean.TRUE);
        try {
            return Attacks.strike(BodyHit
                    .of(victim, world.getDamageSources().playerAttack(attacker), attacker,
                            GameConstants.DeathReasons.BAT)
                    .onLook(attacker, MeleeAttackDamage.of(attacker.getMainHandStack()))
                    .onLanding(() -> {
                        world.sendEntityDamage(victim, world.getDamageSources().generic());
                        victim.takeKnockback(KNOCKBACK, attacker.getX() - victim.getX(),
                                attacker.getZ() - victim.getZ());
                        // A server player's own client hears of the push only through this flag.
                        // 服务端玩家自己的客户端只有通过这个标记才会得知被推动。
                        victim.velocityModified = true;
                    })
                    .build(), kill);
        } finally {
            LANDING.set(outer);
        }
    }

    /**
     * Whether a fully charged swing is being struck on this thread right now ({@link #strike}): the Magician's
     * recording already took that swing as {@code BAT_HIT}, so its record at Wathe's bat kill skips the kill the swing
     * runs inside it ({@code mixin.role.killer.magician.MagicianRecordBatKillMixin}).
     * 此刻本线程是否正有一次满蓄力挥击在出手（{@link #strike}）：魔术师的录制已把这一挥记为 {@code BAT_HIT}，因此它在 Wathe
     * 球棒击杀处的录制会跳过这一挥在其中执行的击杀（{@code mixin.role.killer.magician.MagicianRecordBatKillMixin}）。
     */
    public static boolean isLandingASwing() {
        return LANDING.get();
    }

    /**
     * Wathe's bat hit sound, as its wrapper plays it after a fully charged swing: at the victim's eyes, to everyone,
     * the attacker included (Wathe passes no excluded player). / Wathe 的球棒命中音，与其包装在满蓄力挥击之后播放的一致：在受害者
     * 眼部，所有人都能听到，攻击者也不例外（Wathe 不排除任何玩家）。
     */
    public static void playHitSound(ServerPlayerEntity attacker, ServerPlayerEntity victim) {
        attacker.getServerWorld().playSound(null, victim.getX(), victim.getEyeY(), victim.getZ(),
                WatheSounds.ITEM_BAT_HIT, SoundCategory.PLAYERS, 3.0F, 1.0F);
    }
}
