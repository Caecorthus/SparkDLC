package dev.caecorthus.sparkdlc.role.civilian.usec;

import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyHitOutcome;
import dev.caecorthus.sparkdlc.health.condition.BodyConditions;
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
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/**
 * The lethal half of a match hit: the kill and the hit punishment (Q8 and owner O1 2026-10-07, revolver parity with
 * Wathe's revolver receiver). Factions are pre-shot effective-faction snapshots
 * ({@code SparkFactionApi#resolveEffectiveFaction}). Wathe's {@code ShouldPunishGunShooter} event is asked for every
 * player hit, before the kill, as Wathe's own gun receiver does
 * (listeners read the victim's live role and traits, which a death may clear). The punishment is decided on the hit,
 * whether or not the victim dies, and runs four ticks later, Wathe's own delay: a listener's custom punishment as is;
 * otherwise, only while the shooter still carries a USEC rifle (Wathe: still carries a gun), the rifle is confiscated,
 * sanity drops to 0, gun pickup is prevented, and {@code KILL_SHOOTER} also kills the shooter. The kill itself is
 * Wathe's ordinary {@code killPlayer(victim, true, shooter, wathe:gun_shot)} in {@link #kill}, the single AXMC kill
 * site, run once inside the round's shield-pierce budget (O3), so only shield layers can be pierced and every other
 * protection hooked there (Fiend, Ninja parry, Last Stand, Depression, Judge denial,
 * {@code PlayerAffectPolicy} vetoes) applies unchanged.
 *
 * <p>Health mode (owner 2026-11-30), where the body-health pool covers the victim and the round did not reach it
 * through a Raven Form crow: the round is a hit of {@link UsecAmmoType#bodyDamage()} on the body part its path
 * strikes, piercing as many shield layers as the round's budget ({@code BodyHit.Builder#piercing}), landed inside
 * that same {@link UsecShieldPierce} scope, so the Democracy Shield prices it by round and the parry and the
 * Otherworld shield stop it, each in its own rule ({@link #land}); the kill above runs only if the hit leaves the pool
 * lethal. The punishment is still decided before the hit, but is scheduled only when the victim really died of it
 * ({@code BodyHitOutcome#victimDied}): a wound, an absorbed or a voided hit costs the shooter nothing.</p>
 *
 * 对局命中的致命部分：击杀与命中惩罚（Q8 与所有者 O1 2026-10-07，与 Wathe 左轮接收器一致）。
 * 阵营取射击前的有效阵营快照（{@code SparkFactionApi#resolveEffectiveFaction}）。
 * 与 Wathe 自身的开枪接收器一样，每次命中玩家都在击杀之前询问 Wathe
 * {@code ShouldPunishGunShooter} 事件（监听器读取受害者的实时职业与词条，死亡可能会清除它们）。惩罚在命中时即作判定，
 * 与受害者是否死亡无关，并在四刻后执行（Wathe 自身的延迟）：监听器的自定义惩罚原样执行；否则仅当射手仍携带 USEC 步枪时
 * （Wathe：仍携带枪械），没收步枪、理智清零、禁止拾枪，{@code KILL_SHOOTER} 还会处死射手。击杀本身是 {@link #kill} 中
 * Wathe 普通的 {@code killPlayer(victim, true, shooter, wathe:gun_shot)}，即 AXMC 唯一的击杀点，在本发子弹的穿盾预算内
 * 执行一次（O3），因此只有护盾层可被击穿，挂在其上的其他所有保护（魔人、忍者格挡、背水一战、抑郁、法官禁杀、
 * {@code PlayerAffectPolicy} 否决）照常生效。
 *
 * <p>血量模式（所有者 2026-11-30），部位血量池覆盖受害者、且这一发不是经由化鸦乌鸦命中时：这一发是对其弹道击中的身体部位
 * 造成 {@link UsecAmmoType#bodyDamage()} 的一击，按本发子弹的预算击穿护盾层（{@code BodyHit.Builder#piercing}），并在同一个
 * {@link UsecShieldPierce} 作用域内落下，使民主盾牌按弹种定价、忍者格挡与里世界护盾各在其规则中挡下它（{@link #land}）；
 * 只有这一击让血量池进入致死状态，上述击杀才会执行。惩罚仍在这一击之前判定，但只有受害者真的因它而死
 * （{@code BodyHitOutcome#victimDied}）才会安排执行：造成伤势、被吸收或被判无效的一击不让射手付出任何代价。</p>
 */
final class UsecFirePunishment {
    /** Wathe's own gun receiver waits this long before punishing. / Wathe 自身开枪接收器执行惩罚前的延迟。 */
    static final int PUNISHMENT_DELAY_TICKS = 4;
    static final String CONFISCATED_MESSAGE_KEY = "message.sparkdlc.usec.rifle_confiscated";

    private UsecFirePunishment() {
    }

    /**
     * Decides the hit punishment, schedules it, then kills {@code victim} with the rifle. In health mode
     * (see the class comment) the round lands on the part {@code path} strikes at {@code distance}, where it entered
     * the victim, and the punishment is scheduled after it, only when the victim died of it; {@code outright} (the
     * victim is a crow's owner) keeps the kill and the punishment as they were.
     * 判定命中惩罚并安排执行，随后用步枪击杀 {@code victim}。血量模式下（见类注释），这一发落在 {@code path} 于
     * {@code distance} 处（子弹进入受害者之处）击中的部位，惩罚在其之后、且只在受害者因它而死时才安排；{@code outright}
     * （受害者是乌鸦的主人）时击杀与惩罚保持原样。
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
        // A Saint's round stays the outright kill, off the pool: her mixin roots and makes the victim glow
        // (GunBodyShot.poolApplies). / 圣徒的一发保持为直接击杀、不进入血量池：由她的 mixin 禁锢受害者并使其发光
        // （GunBodyShot.poolApplies）。
        if (outright || !GunBodyShot.poolApplies(victim, shooter, GameConstants.DeathReasons.GUN, false)) {
            schedule(shooter, victim, game, punishment, eventResult);
            kill(shooter, victim, ammo);
            return;
        }
        // Owner 2026-11-30: a friendly-fire punishment follows a death only. / 所有者 2026-11-30：误伤惩罚只跟随死亡。
        // Owner 2026-12-02: a victim the round only wounded and who bleeds out of it costs the same, at that death
        // (the punishment still does nothing for a shooter who carries no rifle any more).
        // 所有者 2026-12-02：只被这一发打伤、之后因它流血而死的受害者，在那次死亡时让射手付出同样的代价（对已不再携带步枪的
        // 射手，惩罚仍然什么都不做）。
        if (punishment == UsecFireRules.Punishment.NONE) {
            land(shooter, victim, ammo, path, distance);
            return;
        }
        BodyConditions.whenVictimDies(land(shooter, victim, ammo, path, distance), shooter, victim,
                () -> schedule(shooter, victim, game, punishment, eventResult));
    }

    /**
     * Where an AXMC round kills a player outright (O3): with health mode off, for a victim outside the body-health
     * pool, and for a Raven Form crow's owner. ONE ordinary {@code killPlayer} with {@code wathe:gun_shot}, run
     * inside the round's shield-pierce budget ({@link UsecShieldPierce}: FMJ 2, AP 5, +1 on a Heavy Artillery trait
     * shot, asked here before the kill because a death clears traits). The kill is never repeated, so every
     * non-shield protection runs exactly once. Inside the pool the round is {@link #land} instead, whose kill is this
     * same {@code killPlayer}.
     * AXMC 子弹直接击杀玩家的位置（O3）：血量模式关闭时、受害者不在部位血量池内时，以及化鸦乌鸦的主人。在本发子弹的穿盾预算内
     * （{@link UsecShieldPierce}：FMJ 2、AP 5，重炮手词条射击再 +1，在此于击杀之前询问，因为死亡会清除词条）执行一次普通的
     * {@code wathe:gun_shot} {@code killPlayer}。击杀从不重复，因此每个非护盾保护都只执行一次。血量池内这一发改为
     * {@link #land}，其击杀就是这同一个 {@code killPlayer}。
     */
    static void kill(ServerPlayerEntity shooter, ServerPlayerEntity victim, UsecAmmoType ammo) {
        int budget = UsecShieldPierce.budget(ammo, SparkTraitsApi.isHeavyArtilleryGunShot(shooter, victim));
        UsecShieldPierce.run(shooter.getUuid(), victim.getUuid(), ammo, budget,
                () -> GameFunctions.killPlayer(victim, true, shooter, GameConstants.DeathReasons.GUN));
    }

    /**
     * The round as a hit on the body-health pool: {@link UsecAmmoType#bodyDamage()} on the part struck by the
     * straight ray along the path where it entered the victim ({@link UsecRules#BODY_RAY_LEAD} before that point,
     * {@link UsecRules#BODY_RAY_LENGTH} long, rewound for the shooter as the pick was), through the armour over it,
     * coming from the shooter's eyes (the path bends only downwards, so its bearing is the eyes' bearing), piercing
     * the round's budget, Heavy Artillery's +1 included. The hit is landed inside the round's {@link UsecShieldPierce}
     * scope, around the whole landing and not only the kill: the shields are asked inside it, and the Democracy
     * Shield prices the round and the Otherworld shield recognises the AXMC by that scope. The kill is {@link #kill}'s
     * {@code killPlayer} with the same objects; inside the scope of the answered shields their kill hooks spend no
     * layer again.
     * 作为部位血量池上一击的这一发：对沿弹道、在子弹进入受害者之处的直射线（在该点之前 {@link UsecRules#BODY_RAY_LEAD} 处起始、
     * 长 {@link UsecRules#BODY_RAY_LENGTH}，与选取目标时一样按射手回溯）击中的部位造成 {@link UsecAmmoType#bodyDamage()}，
     * 经其上的护甲，来自射手的眼睛（弹道只会向下弯曲，因此其方位就是眼睛的方位），按本发子弹的预算击穿护盾（含重炮手的 +1）。
     * 这一击在本发子弹的 {@link UsecShieldPierce} 作用域内落下，作用域包住整个落下过程而不仅是击杀：护盾在其中被询问，民主盾牌
     * 依据该作用域为弹种定价，里世界护盾依据它认出 AXMC。击杀即 {@link #kill} 中使用同一组对象的 {@code killPlayer}；在已作答
     * 护盾的作用域内，它们的击杀钩子不会再消耗任何一层。
     */
    static BodyHitOutcome land(ServerPlayerEntity shooter, ServerPlayerEntity victim, UsecAmmoType ammo,
                               UsecShotPath path, double distance) {
        int budget = UsecShieldPierce.budget(ammo, SparkTraitsApi.isHeavyArtilleryGunShot(shooter, victim));
        ServerWorld world = shooter.getServerWorld();
        Vec3d eyes = shooter.getEyePos();
        double back = Math.max(0.0, distance - UsecRules.BODY_RAY_LEAD);
        Vec3d start = path.pointAt(back);
        Vec3d direction = path.pointAt(back + 2.0 * UsecRules.BODY_RAY_LEAD).subtract(start);
        if (direction.lengthSquared() < 1.0e-8) {
            direction = shooter.getRotationVec(1.0F);
        }
        Vec3d end = start.add(direction.normalize().multiply(UsecRules.BODY_RAY_LENGTH));
        BodyHit hit = BodyHit
                .of(victim, world.getDamageSources().playerAttack(shooter), shooter, GameConstants.DeathReasons.GUN)
                .onRay(shooter, start, end, ammo.bodyDamage())
                .from(eyes)
                .piercing(budget)
                .onLanding(() -> world.sendEntityDamage(victim, world.getDamageSources().generic()))
                .build();
        BodyHitOutcome[] outcome = {BodyHitOutcome.VOIDED};
        UsecShieldPierce.run(shooter.getUuid(), victim.getUuid(), ammo, budget,
                () -> outcome[0] = BodyDamageService.land(hit,
                        () -> GameFunctions.killPlayer(victim, true, shooter, GameConstants.DeathReasons.GUN)));
        return outcome[0];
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
