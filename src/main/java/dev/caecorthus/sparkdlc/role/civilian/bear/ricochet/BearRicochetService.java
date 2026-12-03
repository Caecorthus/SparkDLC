package dev.caecorthus.sparkdlc.role.civilian.bear.ricochet;

import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcSounds;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.role.civilian.bear.BearRules;
import dev.caecorthus.sparkdlc.role.civilian.bear.helmet.RysTHelmetItem;
import dev.caecorthus.sparkdlc.role.civilian.bear.helmet.RysTVisor;
import dev.caecorthus.sparkdlc.role.neutral.ferryman.FerrymanPardonService;
import dev.caecorthus.sparkdlc.util.hitscan.RangedOriginScope;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/**
 * Server authority for the Rys-T ricochet (owner H1-H6, D1-D5), one rule for both damage modes ({@link #answerHit}),
 * asked in classic mode by {@code mixin/bear/RicochetKillPlayerMixin} at HEAD of Wathe's 5-arg {@code killPlayer}
 * through {@code ClassicProtection} (priority 1050: after every
 * no-cost immunity guard, before the Bodyguard's vest, every {@code KillPlayer.BEFORE} listener, psycho armour, Tofana
 * and the Cat, so a deflected hit spends no shield). It acts when the victim is a living round participant WEARING the
 * helmet in the head slot (D1), the killer is someone else, the reason is ranged (D2) and the kill is not forced. One
 * roll per attack source and wearer (H2, owner 2026-11-13: {@link BearRicochetRules.AttackSource}, {@link RicochetMemo}):
 * every further attempt of that source reuses the answer silently; a ricochet cancels the kill only. Whatever the
 * shooter's hit already decided before {@code killPlayer} stays (H6: Wathe's and USEC's innocent-shot punishment and
 * Wathe's mood loss), and kill-time consequences (the Conscience trait, owner Q4 "善良效果直接吃不到") do not fire
 * because no kill happened. The wearer gets the daze payload; everyone near hears the ping and sees sparks; a glass hit
 * leaves a crack (D4). A TR survivor's fallback still lands unless the same shell's one roll deflects it
 * ({@link #deflectsAfterEffect}; owner Q3's own roll, superseded 2026-11-13). In health mode a victim the body-health
 * pool covers is answered per hit instead (the head takes a tenth), and the kill hook leaves such a victim alone.
 * Rys-T 跳弹的服务端权威（所有者 H1-H6，D1-D5），两种伤害模式共用一条规则（{@link #answerHit}），原模式下由
 * {@code mixin/bear/RicochetKillPlayerMixin} 在 Wathe 五参 {@code killPlayer} 的 HEAD 经 {@code ClassicProtection} 询问（优先级 1050：位于所有零代价免疫守卫之后，保镖的防弹衣、所有
 * {@code KillPlayer.BEFORE} 监听、疯魔护甲、托法娜与猫之前，因此被弹开的命中不消耗任何护盾）。仅当受害者是头部槽佩戴着头盔
 * 的存活对局参与者（D1）、击杀者另有其人、死因属远程（D2）且非强制击杀时生效。每个攻击来源对每名佩戴者只掷一次骰（H2，所有者
 * 2026-11-13：{@link BearRicochetRules.AttackSource}、{@link RicochetMemo}）：该来源之后的每次尝试都静默沿用结果；跳弹只取消击杀。
 * 射手命中时在 {@code killPlayer} 之前已经决定的一切保持不变（H6：Wathe 与 USEC 的误伤惩罚、Wathe 的理智扣除），
 * 击杀时才触发的后果（善良词条，所有者 Q4“善良效果直接吃不到”）因未发生击杀而不触发。佩戴者收到眩晕数据包；附近
 * 所有人听到跳弹声并看到火花；命中玻璃时留下裂纹（D4）。TR 幸存者的后备效果照常生效，除非同一发炮弹的那一次掷骰把它弹开
 * （{@link #deflectsAfterEffect}；所有者 Q3 的单独掷骰已于 2026-11-13 被取代）。血量模式下，部位血量池覆盖的受害者改为按受击
 * 作答（头部只承受十分之一），击杀钩子不再处理这样的受害者。
 */
public final class BearRicochetService {
    /**
     * The Rys-T ricochet as a protection (the last shield). Not saved, not on the wire.
     * Rys-T 跳弹作为一项保护（最后一个护盾）。不保存，也不上线路。
     */
    public static final Identifier RICOCHET_PROTECTION = SparkDLC.id("rys_t_ricochet");

    /** The helmet surface sits this far from the eyes toward the shot. / 头盔表面距眼睛（朝来枪方向）的距离。 */
    private static final double HELMET_SURFACE = 0.3;
    private static final RicochetMemo MEMO = new RicochetMemo();

    private BearRicochetService() {
    }

    /**
     * The ricochet's answer to an attack: one rule for both damage modes, which keeps each mode's own documented
     * semantics (owner H1-H6, D1-D5 for the kill; owner 2026-11-30 for the hit). Rolled only by the rules of
     * {@link #eligibleHelmet} (the worn helmet, a ranged reason, someone else's attack) and {@link #settle} (the visor
     * and front rule, one roll per attack source and wearer, the presentation).
     * <ul>
     *     <li>A classic attack ({@code RicochetKillPlayerMixin}, HEAD 1050 through {@code ClassicProtection}: after the
     *     no-cost immunity guards, before the dormant Fiend, the Bodyguard's gear, every {@code KillPlayer.BEFORE}
     *     listener and the psycho armour): a deflection cancels the kill whole and spends nothing, {@code voided}
     *     (nothing happened; no shield took it, so no repeat follows, as the kill-time retries never did); never for a
     *     forced kill, for a victim the body-health pool covers (the hit's rule acted already, and a kill reaching a
     *     covered victim any other way is never deflected whole), nor for the replay of a kill a Charon's pardon held
     *     after this hook let it through (the same attack: the same answer, without a new roll).</li>
     *     <li>A pool hit, asked last of all the shields ({@code SparkDLC#registerProtections}): still a 25 % chance,
     *     rolled only for a hit that strikes the head. When it deflects, the head's share of that hit becomes
     *     {@link BearRules#RICOCHET_HEAD_SHARE} before armour (the helmet's own armour then applies as usual) and every
     *     other part takes its damage whole: {@code scaled}. The dispatcher asks a rule once per hit, so the roll is
     *     made once per hit. The origin: an open {@code RangedOriginScope} decides alone, as for the kill; else the
     *     hit's own origin (a blast passes its centre); else the kill's fallbacks. A blast landed outside any scope
     *     names its source by its centre, so two blasts of one thrower in one tick roll apart. Being last, it is asked
     *     only about a hit no shield has taken.</li>
     * </ul>
     * Rys-T 跳弹对一次攻击的答复：两种伤害模式共用一条规则，各自保留本模式有文档记载的语义（击杀为所有者 H1-H6、D1-D5；受击为所有者
     * 2026-11-30）。只按 {@link #eligibleHelmet}（佩戴的头盔、远程死因、他人的攻击）与 {@link #settle}（面罩与正面规则、每个攻击来源对
     * 每名佩戴者只掷一次骰、表现）的规则掷骰。原模式攻击（{@code RicochetKillPlayerMixin}，HEAD 1050，经 {@code ClassicProtection}：
     * 位于零代价免疫守卫之后，休眠魔人、保镖装备、所有 {@code KillPlayer.BEFORE} 监听与疯魔护甲之前）：弹开即整个取消击杀且不消耗
     * 任何东西，答复 {@code voided}（什么都没发生；没有护盾接下它，因此不会随之重复，击杀时的重试也从未如此）；强制击杀、部位血量池
     * 覆盖的受害者（受击规则已经作用过，以其他方式到达被覆盖受害者的击杀也绝不会被整个弹开）、以及卡戎宽恕扣住、本钩子已放行过的
     * 击杀的重放（同一次攻击：结果相同，不再掷骰）一概不弹开。血量池受击，在所有护盾中最后询问（{@code SparkDLC#registerProtections}）：
     * 仍为 25% 的几率，只在受击击中头部时掷骰；弹开时这一击落在头部的份额在计算护甲之前变为 {@link BearRules#RICOCHET_HEAD_SHARE}
     * （之后照常计算头盔自身的护甲），其余部位全额承受：答复 {@code scaled}。分发器对每次受击只询问规则一次，因此每次受击只掷一次骰。
     * 来源点：打开的 {@code RangedOriginScope} 单独决定，与击杀相同；否则取受击自身的来源（爆炸传入爆心）；否则取击杀的回退值。在任何
     * 作用域之外落下的爆炸以其爆心标识来源，因此同一投掷者在同一刻的两次爆炸分别掷骰。由于排在最后，只有没被任何护盾接下的受击才会
     * 询问它。
     */
    public static ProtectionAnswer answerHit(Attack attack) {
        if (attack.classic()) {
            return deflectsKill(attack) ? ProtectionAnswer.voided() : ProtectionAnswer.pass();
        }
        // Only a pool hit strikes a part. / 只有血量池受击才击中某个部位。
        if (!(attack instanceof BodyHit hit) || !hit.strikes(BodyPart.HEAD)) {
            return ProtectionAnswer.pass();
        }
        ServerPlayerEntity victim = hit.victim();
        ServerPlayerEntity killer = hit.killer();
        Identifier deathReason = hit.deathReason();
        ItemStack helmet = eligibleHelmet(victim, killer, deathReason);
        if (helmet.isEmpty()) {
            return ProtectionAnswer.pass();
        }
        Vec3d blast = RoleKitBlastOrigin.current();
        Object frame = RangedOriginScope.currentSource();
        Vec3d origin = RangedOriginScope.isOpen() || hit.origin() == null
                ? BearRicochetRules.resolveOrigin(deathReason, RangedOriginScope.isOpen(), RangedOriginScope.current(),
                () -> blast, killer == null ? null : killer.getEyePos())
                : hit.origin();
        Vec3d source = blast == null && frame == null && BearRicochetRules.BLAST_REASONS.contains(deathReason)
                ? hit.origin()
                : blast;
        return settle(victim, helmet, killer, frame, source, origin)
                ? BodyPart.HEAD.scaled(BearRules.RICOCHET_HEAD_SHARE)
                : ProtectionAnswer.pass();
    }

    /**
     * The classic half of {@link #answerHit}: whether the Rys-T deflects this classic kill attempt whole. Server thread
     * only. / {@link #answerHit} 的原模式一半：Rys-T 是否把这次原模式击杀尝试整个弹开。仅限服务端线程。
     */
    private static boolean deflectsKill(Attack attack) {
        ServerPlayerEntity victim = attack.victim();
        if (attack.forced() || Attacks.landsOnPool(victim)) {
            return false;
        }
        // A Charon's expired pardon replays, up to 30 ticks later and outside any scope, a kill it held at priority 1200,
        // after this hook let it through: the same attack, so the same answer (not deflected) without a new roll.
        // 摆渡人的宽恕窗口过期后，会在至多 30 刻后、于任何作用域之外重放它在优先级 1200 扣住的击杀，而该击杀已被本钩子放行：
        // 这是同一次攻击，因此不再掷骰，结果相同（未弹开）。
        if (FerrymanPardonService.isReplayingHeldKill()) {
            return false;
        }
        ServerPlayerEntity killer = attack.killer();
        Identifier deathReason = attack.deathReason();
        ItemStack helmet = eligibleHelmet(victim, killer, deathReason);
        if (helmet.isEmpty()) {
            return false;
        }
        Vec3d blast = RoleKitBlastOrigin.current();
        Vec3d origin = BearRicochetRules.resolveOrigin(deathReason, RangedOriginScope.isOpen(),
                RangedOriginScope.current(), () -> blast,
                killer == null ? null : killer.getEyePos());
        return settle(victim, helmet, killer, RangedOriginScope.currentSource(), blast, origin);
    }

    /**
     * The TR blast survivor's 3-second fallback (blindness, slowness, harmless burning) for a worn Rys-T: true when it
     * is deflected and the caller must skip it. Owner Q3 (2026-11-06, "算，而且还能跳") gave it a roll of its own;
     * superseded 2026-11-13 (one source, one roll): the fallback is another attempt of the same shell ({@code shell}, the
     * identity its kill was scoped with), so a shell deflected for the kill also deflects the fallback, silently, one
     * whose roll failed is not rolled again, and a survivor no kill attempt of that shell reached (an earlier guard
     * stopped it) gets the shell's single roll here, from the blast centre {@code origin}. Server thread only.
     * TR 爆炸幸存者的 3 秒后备效果（失明、缓慢、无伤燃烧）对佩戴的 Rys-T 而言：被弹开、调用方须跳过时返回 true。所有者 Q3
     * （2026-11-06，“算，而且还能跳”）曾让它单独掷骰；2026-11-13 被取代（一个来源只掷一次骰）：后备效果是同一发炮弹
     * （{@code shell}，即其击杀所用作用域的身份）的又一次尝试，因此击杀被弹开的炮弹也静默弹开后备效果，掷骰失败的不再重掷，
     * 而该炮弹的击杀尝试未能到达的幸存者（被更早的守卫拦下）在此获得该炮弹唯一的一次掷骰，来源为爆心 {@code origin}。
     * 仅限服务端线程。
     */
    public static boolean deflectsAfterEffect(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer,
                                              Identifier deathReason, @Nullable Vec3d origin, Object shell) {
        ItemStack helmet = eligibleHelmet(victim, killer, deathReason);
        if (helmet.isEmpty()) {
            return false;
        }
        return settle(victim, helmet, killer, shell, RoleKitBlastOrigin.current(), origin);
    }

    /**
     * The one roll of this attack source on this wearer: the memoised answer when the source already rolled (silent:
     * no second ping, crack, sparks or daze), else a fresh roll that is stored and, when it deflects, presented. The
     * first attempt's origin decides the front test and the presentation.
     * 该攻击来源对该佩戴者的唯一一次掷骰：来源已掷过骰时返回记忆的结果（静默：不再有第二次跳弹声、裂纹、火花或眩晕），否则重新
     * 掷骰并保存，弹开时进行表现。由第一次尝试的来源点决定正面判定与表现。
     */
    private static boolean settle(ServerPlayerEntity victim, ItemStack helmet, @Nullable ServerPlayerEntity killer,
                                  @Nullable Object frame, @Nullable Vec3d blast, @Nullable Vec3d origin) {
        long now = victim.getServer().getTicks();
        BearRicochetRules.ShotKey key = new BearRicochetRules.ShotKey(victim.getUuid(), BearRicochetRules.AttackSource.of(
                frame, blast, killer == null ? null : killer.getId(), now));
        Boolean earlier = MEMO.get(key, now);
        if (earlier != null) {
            // Another attempt of the same source (Savior settle retry, Heavy Artillery / Second Strike re-entry, the TR
            // fallback): same answer, no second daze. / 同一来源的又一次尝试（救世主结算重试、重炮 / 二连击重入、TR 后备
            // 效果）：结果相同，不再眩晕第二次。
            return earlier;
        }
        RysTVisor visor = RysTHelmetItem.visor(helmet);
        boolean front = BearRicochetRules.isFront(victim.getHeadYaw(), victim.getX(), victim.getZ(), origin);
        boolean ricochet = BearRicochetRules.ricochets(visor.down(), front, victim.getRandom()::nextFloat);
        MEMO.put(key, ricochet, now);
        if (ricochet) {
            present(victim, helmet, origin, BearRicochetRules.hitsGlass(visor.down(), front));
        }
        return ricochet;
    }

    /**
     * The worn helmet when the Rys-T can act on this hit (D1/D2: a living round participant wearing it in the head
     * slot, a ranged reason, someone else's hit), else empty. / Rys-T 能作用于这次命中时返回所戴头盔（D1/D2：头部槽佩戴着
     * 头盔的存活对局参与者、远程死因、他人的命中），否则为空。
     */
    private static ItemStack eligibleHelmet(@Nullable ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer,
                                            Identifier deathReason) {
        if (victim == null || !BearRicochetRules.isRanged(deathReason)
                || killer != null && killer.getUuid().equals(victim.getUuid())) {
            return ItemStack.EMPTY;
        }
        ItemStack helmet = victim.getEquippedStack(EquipmentSlot.HEAD);
        if (!(helmet.getItem() instanceof RysTHelmetItem)
                || victim.isSpectator()
                || !GameFunctions.isPlayerPlayingAndAlive(victim)
                || victim.getServer() == null) {
            return ItemStack.EMPTY;
        }
        return helmet;
    }

    /** Crack (D4), public ping + sparks, the wearer's daze payload (D5). / 裂纹（D4）、公开声音与火花、佩戴者的眩晕数据包（D5）。 */
    private static void present(ServerPlayerEntity wearer, ItemStack helmet, @Nullable Vec3d origin, boolean glass) {
        ServerWorld world = wearer.getServerWorld();
        Vec3d eye = wearer.getEyePos();
        if (glass) {
            RysTVisorCracks.addCrack(wearer, helmet, RysTVisorCracks.glassPoint(wearer, origin));
        }
        RysTRicochetS2CPayload payload = RysTRicochetS2CPayload.of(eye, origin, glass);
        Vec3d impact = payload.hasDirection()
                ? eye.add(payload.dx() * HELMET_SURFACE, payload.dy() * HELMET_SURFACE, payload.dz() * HELMET_SURFACE)
                : eye.add(0.0, 0.15, 0.0);
        float pitch = 0.95F + wearer.getRandom().nextFloat() * 0.1F;
        world.playSound(null, impact.x, impact.y, impact.z,
                glass ? SparkDlcSounds.BEAR_RYS_T_VISOR_HIT : SparkDlcSounds.BEAR_RYS_T_RICOCHET,
                SoundCategory.PLAYERS, BearRicochetRules.PUBLIC_SOUND_VOLUME, pitch);
        // Sparks for every onlooker, never inside the wearer's own camera (D5: no flash; the daze is theirs).
        // 火花给所有旁观者，从不出现在佩戴者自己的镜头里（D5：没有闪光；佩戴者看到的是眩晕）。
        BlockStateParticleEffect shards = new BlockStateParticleEffect(ParticleTypes.BLOCK, Blocks.GLASS.getDefaultState());
        for (ServerPlayerEntity viewer : world.getPlayers()) {
            if (viewer == wearer) {
                continue;
            }
            world.spawnParticles(viewer, ParticleTypes.CRIT, false, impact.x, impact.y, impact.z, 6, 0.06, 0.06, 0.06,
                    0.35);
            if (glass) {
                world.spawnParticles(viewer, shards, false, impact.x, impact.y, impact.z, 5, 0.05, 0.05, 0.05, 0.1);
            }
        }
        if (ServerPlayNetworking.canSend(wearer, RysTRicochetS2CPayload.ID)) {
            ServerPlayNetworking.send(wearer, payload);
        }
    }
}
