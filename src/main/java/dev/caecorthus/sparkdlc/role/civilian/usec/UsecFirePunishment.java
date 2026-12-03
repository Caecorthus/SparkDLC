package dev.caecorthus.sparkdlc.role.civilian.usec;

import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.item.gun.GunBodyShot;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.event.ShouldPunishGunShooter;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.util.Scheduler;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/**
 * The lethal half of a match hit: the kill and the hit punishment (Q8 and owner O1 2026-10-07, revolver parity with
 * Wathe's revolver receiver). Factions are pre-shot effective-faction snapshots
 * ({@code SparkFactionApi#resolveEffectiveFaction}). Wathe's {@code ShouldPunishGunShooter} event is asked for every
 * player hit, before the kill, as Wathe's own gun receiver does
 * (listeners read the victim's live role and traits, which a death may clear). The punishment is decided on the hit
 * and runs four ticks later, Wathe's own delay: a listener's custom punishment as is; otherwise, only while the shooter
 * still carries a USEC rifle (Wathe: still carries a gun), the rifle is confiscated, sanity drops to 0, gun pickup is
 * prevented, and {@code KILL_SHOOTER} also kills the shooter. The round is ONE attack in both modes (2026-12-03, mode
 * parity, {@link #killAndPunish}): the kill is Wathe's ordinary {@code killPlayer(victim, true, shooter, wathe:gun_shot)},
 * the single AXMC kill site, and the round's shield-pierce budget (O3) is the attack's pierce, so only shield layers can
 * be pierced and every other protection (Fiend, Ninja parry, Last Stand, Depression, Judge denial,
 * {@code PlayerAffectPolicy} vetoes) answers it once. The one entry point lands it: where the body-health pool covers
 * the victim (owner 2026-11-30) as a hit of {@link UsecAmmoType#bodyDamage()} on the body part its path strikes, whose
 * kill runs only if the hit leaves the pool lethal; elsewhere, and for a Raven Form crow's owner, as the kill. It is
 * struck inside the round's {@link UsecShieldPierce} scope, which now only names the round (the Democracy Shield prices
 * it) and marks the AXMC (the Otherworld shield, the Two-Faced curtain). The punishment's timing is the attack's: classic
 * pays it with the hit, whether or not the victim dies; the pool only for a real death of the victim, a later bleed-out
 * included: a wound, an absorbed or a voided hit costs the shooter nothing then.
 *
 * 对局命中的致命部分：击杀与命中惩罚（Q8 与所有者 O1 2026-10-07，与 Wathe 左轮接收器一致）。
 * 阵营取射击前的有效阵营快照（{@code SparkFactionApi#resolveEffectiveFaction}）。
 * 与 Wathe 自身的开枪接收器一样，每次命中玩家都在击杀之前询问 Wathe
 * {@code ShouldPunishGunShooter} 事件（监听器读取受害者的实时职业与词条，死亡可能会清除它们）。惩罚在命中时即作判定，
 * 并在四刻后执行（Wathe 自身的延迟）：监听器的自定义惩罚原样执行；否则仅当射手仍携带 USEC 步枪时（Wathe：仍携带枪械），没收步枪、
 * 理智清零、禁止拾枪，{@code KILL_SHOOTER} 还会处死射手。这一发在两种模式下都是<b>一次</b>攻击（2026-12-03，模式互通，
 * {@link #killAndPunish}）：击杀是 Wathe 普通的 {@code killPlayer(victim, true, shooter, wathe:gun_shot)}，即 AXMC 唯一的击杀点，
 * 本发子弹的穿盾预算（O3）就是攻击的穿透，因此只有护盾层可被击穿，其他所有保护（魔人、忍者格挡、背水一战、抑郁、法官禁杀、
 * {@code PlayerAffectPolicy} 否决）只对它作答一次。由唯一的入口让它落下：部位血量池覆盖受害者时（所有者 2026-11-30）是对其弹道击中
 * 的身体部位造成 {@link UsecAmmoType#bodyDamage()} 的一击，只有血量池因此致死才执行击杀；其他情况以及化鸦乌鸦的主人则是该击杀。
 * 它在本发子弹的 {@link UsecShieldPierce} 作用域内出手，该作用域如今只标明弹种（民主盾牌据此定价）并标记 AXMC（里世界护盾、
 * 双面怜人的谢幕）。惩罚的时机由攻击决定：原模式随命中支付，无论受害者是否死亡；血量池只在受害者真正死亡时支付，包括之后的
 * 流血致死：此时造成伤势、被吸收或被判无效的一击不让射手付出任何代价。
 */
final class UsecFirePunishment {
    /** Wathe's own gun receiver waits this long before punishing. / Wathe 自身开枪接收器执行惩罚前的延迟。 */
    static final int PUNISHMENT_DELAY_TICKS = 4;
    static final String CONFISCATED_MESSAGE_KEY = "message.sparkdlc.usec.rifle_confiscated";

    private UsecFirePunishment() {
    }

    /**
     * Decides the hit punishment and strikes {@code victim} with the round: one attack in both modes (2026-12-03, mode
     * parity), whose kill is the AXMC's single ordinary {@code killPlayer(victim, true, shooter, wathe:gun_shot)} and
     * whose pierce is the round's budget, declared on the attack ({@link #round}) instead of kept in a scope of its own.
     * The punishment is the attack's: classic pays it with the hit, whether or not the victim dies; the pool only when
     * the victim died of it, a later bleed-out included (owner 2026-11-30 and 2026-12-02); either way it is scheduled
     * Wathe's four ticks later and does nothing for a shooter who carries no rifle any more. {@code outright} (the
     * victim is a crow's owner) keeps the round the kill it always was, in both modes.
     * 判定命中惩罚并以这一发击中 {@code victim}：两种模式下都是一次攻击（2026-12-03，模式互通），其击杀是 AXMC 唯一的普通
     * {@code killPlayer(victim, true, shooter, wathe:gun_shot)}，其穿透是本发子弹的预算，声明在攻击上（{@link #round}），不再保存在
     * 自己的作用域里。惩罚属于这次攻击：原模式随命中支付，无论受害者是否死亡；血量池只在受害者因它而死时支付，包括之后的流血致死
     * （所有者 2026-11-30 与 2026-12-02）；两种情况都排在 Wathe 的四刻之后，对已不再携带步枪的射手什么都不做。{@code outright}
     * （受害者是乌鸦的主人）使这一发在两种模式下都保持一贯的击杀。
     */
    static void killAndPunish(ServerPlayerEntity shooter, ServerPlayerEntity victim, UsecAmmoType ammo,
                              UsecShotPath path, double distance, boolean outright) {
        GameWorldComponent game = GameWorldComponent.KEY.get(shooter.getWorld());
        boolean innocentShot = UsecFireRules.isInnocentShot(SparkFactionApi.resolveEffectiveFaction(shooter, game),
                SparkFactionApi.resolveEffectiveFaction(victim, game));
        // Wathe asks for every player hit, before the kill; the Judge's revolver-only wrapper never sees this call.
        // Wathe 对每次命中玩家都在击杀前询问；法官只包装左轮接收器内的调用，不会经过这里。
        ShouldPunishGunShooter.PunishResult eventResult =
                ShouldPunishGunShooter.EVENT.invoker().shouldPunish(shooter, victim);
        UsecFireRules.Punishment punishment = UsecFireRules.punishment(innocentShot, shooter.isCreative(),
                eventResult, game.getShootInnocentPunishment());
        BodyHit.Builder round = round(shooter, victim, ammo, path, distance).outright(outright);
        if (punishment != UsecFireRules.Punishment.NONE) {
            round.punishment(() -> schedule(shooter, victim, game, punishment, eventResult));
        }
        BodyHit attack = round.build();
        // The round's scope no longer holds a pierce budget (the attack carries it): it only names the round, which
        // prices the Democracy Shield (SparkRoleApi.piercingShotAmmoId), and marks the AXMC for the Otherworld shield
        // and the Two-Faced curtain, around the whole strike. A Saint's round stays off the pool there and keeps its
        // kill call, which roots and makes the victim glow.
        // 本发子弹的作用域不再持有穿透额度（由攻击携带）：它只标明弹种（为民主盾牌定价，SparkRoleApi.piercingShotAmmoId），并为
        // 里世界护盾与双面怜人的谢幕标记 AXMC，包住整个出手过程。圣徒的一发在那里不进入血量池、保留其击杀调用，由它禁锢受害者并使
        // 其发光。
        UsecShieldPierce.run(shooter.getUuid(), victim.getUuid(), ammo, 0, () -> Attacks.strike(attack,
                () -> GameFunctions.killPlayer(victim, true, shooter, GameConstants.DeathReasons.GUN)));
    }

    /**
     * The round as an attack: {@link UsecAmmoType#bodyDamage()} on the part struck by the straight ray along the path
     * where it entered the victim ({@link UsecRules#BODY_RAY_LEAD} before that point, {@link UsecRules#BODY_RAY_LENGTH}
     * long, rewound for the shooter as the pick was), through the armour over it, coming from the shooter's eyes (the
     * path bends only downwards, so its bearing is the eyes' bearing), piercing the round's budget
     * ({@link UsecShieldPierce#budget}: FMJ 2, AP 5, +1 on a Heavy Artillery trait shot, asked here before the kill
     * because a death clears traits). The budget is spent layer by layer in both modes by the same arithmetic: only
     * shield layers can be pierced, and every other protection (Fiend, Ninja parry, Last Stand, Depression, Judge
     * denial, {@code PlayerAffectPolicy} vetoes) answers it once.
     * 作为一次攻击的这一发：对沿弹道、在子弹进入受害者之处的直射线（在该点之前 {@link UsecRules#BODY_RAY_LEAD} 处起始、长
     * {@link UsecRules#BODY_RAY_LENGTH}，与选取目标时一样按射手回溯）击中的部位造成 {@link UsecAmmoType#bodyDamage()}，经其上的
     * 护甲，来自射手的眼睛（弹道只会向下弯曲，因此其方位就是眼睛的方位），按本发子弹的预算击穿护盾（{@link UsecShieldPierce#budget}：
     * FMJ 2、AP 5，重炮手词条射击再 +1，在此于击杀之前询问，因为死亡会清除词条）。两种模式下都以同一套算术逐层花费该预算：只有护盾层
     * 可被击穿，其他所有保护（魔人、忍者格挡、背水一战、抑郁、法官禁杀、{@code PlayerAffectPolicy} 否决）只对它作答一次。
     */
    static BodyHit.Builder round(ServerPlayerEntity shooter, ServerPlayerEntity victim, UsecAmmoType ammo,
                                 UsecShotPath path, double distance) {
        int budget = UsecShieldPierce.budget(ammo, SparkTraitsApi.isHeavyArtilleryGunShot(shooter, victim));
        Vec3d eyes = shooter.getEyePos();
        double back = Math.max(0.0, distance - UsecRules.BODY_RAY_LEAD);
        Vec3d start = path.pointAt(back);
        Vec3d direction = path.pointAt(back + 2.0 * UsecRules.BODY_RAY_LEAD).subtract(start);
        if (direction.lengthSquared() < 1.0e-8) {
            direction = shooter.getRotationVec(1.0F);
        }
        Vec3d end = start.add(direction.normalize().multiply(UsecRules.BODY_RAY_LENGTH));
        return GunBodyShot.shot(shooter, victim, GameConstants.DeathReasons.GUN)
                .onRay(shooter, start, end, ammo.bodyDamage())
                .from(eyes)
                .piercing(budget);
    }

    private static void schedule(ServerPlayerEntity shooter, ServerPlayerEntity victim, GameWorldComponent game,
                                 UsecFireRules.Punishment punishment,
                                 @Nullable ShouldPunishGunShooter.PunishResult eventResult) {
        switch (punishment) {
            case CUSTOM -> {
                if (eventResult != null) {
                    Scheduler.schedule(() -> {
                        GameRecordManager.recordItemUse(shooter, UsecReplay.RECORD_ID, victim,
                                UsecReplay.punishData(punishment));
                        eventResult.executeCustomPunishment();
                    }, PUNISHMENT_DELAY_TICKS);
                }
            }
            case KILL_SHOOTER, CONFISCATE -> Scheduler.schedule(() -> punish(shooter, victim, game, punishment),
                    PUNISHMENT_DELAY_TICKS);
            default -> {
            }
        }
    }

    /**
     * Wathe's delayed punishment: nothing once the shooter carries no USEC rifle any more (Wathe: no gun left);
     * otherwise the replay line (before the shooter's own death line), the confiscation, sanity 0, the pickup ban and,
     * for {@code KILL_SHOOTER}, the shooter's death.
     * Wathe 的延迟惩罚：射手已不再携带 USEC 步枪时什么都不做（Wathe：已无枪）；否则依次为回放行（排在射手自身死亡行之前）、
     * 没收、理智清零、禁止拾枪，{@code KILL_SHOOTER} 时再处死射手。
     */
    static void punish(ServerPlayerEntity shooter, ServerPlayerEntity victim, GameWorldComponent game,
                       UsecFireRules.Punishment punishment) {
        if (!carriesRifle(shooter)) {
            return;
        }
        GameRecordManager.recordItemUse(shooter, UsecReplay.RECORD_ID, victim, UsecReplay.punishData(punishment));
        if (confiscate(shooter) > 0) {
            shooter.sendMessage(Text.translatable(CONFISCATED_MESSAGE_KEY).withColor(UsecRules.COLOR), true);
        }
        PlayerMoodComponent.KEY.get(shooter).setMood(0);
        game.addToPreventGunPickup(shooter);
        if (punishment == UsecFireRules.Punishment.KILL_SHOOTER && GameFunctions.isPlayerPlayingAndAlive(shooter)
                && GameFunctions.isPlayerAliveAndSurvival(shooter)) {
            GameFunctions.killPlayer(shooter, true, null, GameConstants.DeathReasons.SHOT_INNOCENT);
        }
    }

    /**
     * Wathe's "still carries a gun" guard for the rifle: inventory, offhand, or the cursor (closing Wathe's
     * cursor gap: a rifle parked on the cursor still counts).
     * Wathe“仍携带枪械”检查的步枪版本：背包、副手或光标（补上 Wathe 的光标缺口：放在光标上的步枪同样算携带）。
     */
    static boolean carriesRifle(ServerPlayerEntity shooter) {
        Item rifle = SparkDlcItems.usecRifle();
        return shooter.getInventory().contains(stack -> stack.isOf(rifle))
                || (shooter.currentScreenHandler != null && shooter.currentScreenHandler.getCursorStack().isOf(rifle));
    }

    /**
     * Removes every USEC rifle the shooter carries (inventory, offhand, cursor); loose magazines, rounds and the
     * suppressor stay. Nothing re-grants it this round: the rifle is granted only at role assignment. Returns how many
     * rifles were removed.
     * 移除射手携带的所有 USEC 步枪（背包、副手、光标）；散装弹匣、子弹与消音器保留。本局不会再补发：步枪只在分配职业时发放。
     * 返回移除的步枪数量。
     */
    static int confiscate(ServerPlayerEntity shooter) {
        Item rifle = SparkDlcItems.usecRifle();
        int removed = 0;
        PlayerInventory inventory = shooter.getInventory();
        for (int slot = 0; slot < inventory.size(); slot++) {
            if (inventory.getStack(slot).isOf(rifle)) {
                inventory.setStack(slot, ItemStack.EMPTY);
                removed++;
            }
        }
        if (shooter.currentScreenHandler != null && shooter.currentScreenHandler.getCursorStack().isOf(rifle)) {
            shooter.currentScreenHandler.setCursorStack(ItemStack.EMPTY);
            removed++;
        }
        if (removed > 0) {
            inventory.markDirty();
            shooter.currentScreenHandler.sendContentUpdates();
        }
        return removed;
    }
}
