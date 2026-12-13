/*
 * Derived from StarRailExpress RivalBladeFx and RivalBladesRole (playOpeningCinematic) at commit
 * 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.neutral.rivalblades;

import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent.Duellist;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.net.RivalBladesCombatFxS2CPayload;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.net.RivalBladesFxS2CPayload;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/**
 * Server senders of the Rival Blades presentation: the opening cue, the victory and fireworks, and the screen-level
 * hit / hurt / shield-break / parry feedback. Every effect is drawn by the client ({@code client.role.neutral.rivalblades});
 * this class only decides who receives which {@link RivalBladesFxS2CPayload} or {@link RivalBladesCombatFxS2CPayload},
 * plays the few world sounds and particles StarRailExpress played on the server, and keeps duellists tracked map-wide
 * ({@link #tracksMapWide}). Nothing here changes a rule of the duel.
 *
 * <p>The opening cinematic is client-driven: SparkDLC has no server camera payload (StarRailExpress sent an
 * {@code AdvancedCameraPayload}), so {@link #introCue} sends one {@code EVENT_INTRO_CUE} that carries the rival
 * ({@code actor} = the rival's UUID, {@code origin} = its eye, {@code dir} = its horizontal facing; the receiver itself
 * when it has no rival), {@code strength} = start tick (0) and {@code arg} = the length ({@link RivalBladesRules#INTRO_TICKS});
 * the client builds the camera path from that and the receiver's own eye, and reads which of the two is 红刃 from the
 * synced {@link RivalDuelWorldComponent}, so call it after the pair's rows are put and synced.</p>
 *
 * 对立双刃表现层的服务端发送器：开场提示、胜利与礼花，以及屏幕级的命中 / 受伤 / 破盾 / 格挡反馈。所有效果都由客户端绘制
 * （{@code client.role.neutral.rivalblades}）；本类只决定谁收到哪个 {@link RivalBladesFxS2CPayload} 或
 * {@link RivalBladesCombatFxS2CPayload}，播放 StarRailExpress 在服务端播放的少量世界音效与粒子，并让决斗者在全图范围内被追踪
 * （{@link #tracksMapWide}）。这里不改变任何决斗规则。
 *
 * <p>开场运镜由客户端驱动：SparkDLC 没有服务端镜头数据包（StarRailExpress 发送 {@code AdvancedCameraPayload}），因此
 * {@link #introCue} 只发送一次 {@code EVENT_INTRO_CUE}，携带宿敌（{@code actor} 为宿敌 UUID，{@code origin} 为其眼睛位置，
 * {@code dir} 为其水平朝向；没有宿敌时为接收者自己），{@code strength} 为起始刻（0），{@code arg} 为时长
 * （{@link RivalBladesRules#INTRO_TICKS}）；客户端据此与接收者自己的眼睛位置构建镜头路径，并从同步的
 * {@link RivalDuelWorldComponent} 读取两人中谁是红刃，因此要在配对行写入并同步之后调用。</p>
 */
public final class RivalBladesPresentation {
    /** Combat effects and hit feedback reach players this close (StarRailExpress). / 战斗特效与命中反馈的广播半径。 */
    public static final double BROADCAST_RANGE = 64.0;
    private static final double BROADCAST_RANGE_SQ = BROADCAST_RANGE * BROADCAST_RANGE;

    private RivalBladesPresentation() {
    }

    // ---- Opening / 开场 ----

    /**
     * The opening cinematic of one duellist (call once for each of the pair, at the round start, after the rows are
     * synced): the intro cue to {@code self}, its velocity zeroed (its client freezes its own input for the cue's
     * length), a heavy slash flourish in its side colour for the players around and StarRailExpress's two sounds to
     * itself. Also re-evaluates entity tracking of {@code self} at once, so every player starts tracking it map-wide.
     * 一名决斗者的开场运镜（在开局、配对行同步之后，对两人各调用一次）：向 {@code self} 发送开场提示、清零其速度（其客户端在提示时长内
     * 冻结自身输入）、为周围玩家播放一次阵营色的重斩特效，并向其本人播放 StarRailExpress 的两个音效。同时立即重新评估
     * {@code self} 的实体追踪，使所有玩家开始在全图范围内追踪它。
     */
    public static void introCue(ServerPlayerEntity self, @Nullable ServerPlayerEntity rival) {
        ServerPlayerEntity other = rival != null && rival != self && rival.getWorld() == self.getWorld() ? rival : self;
        ServerPlayNetworking.send(self, new RivalBladesFxS2CPayload(RivalBladesFxS2CPayload.EVENT_INTRO_CUE,
                other.getUuid(), other.getEyePos(), horizontalForward(other), 0.0F, RivalBladesRules.INTRO_TICKS));
        self.setVelocity(Vec3d.ZERO);
        self.velocityModified = true;
        int color = RivalBladesRules.sideColor(RivalDuelWorldComponent.side(self), true);
        combatFx(self, RivalBladesCombatFxS2CPayload.FX_HEAVY, color, self.getEyePos(), self.getRotationVector(), 0.0F);
        self.playSoundToPlayer(SoundEvents.ENTITY_WITHER_SPAWN, SoundCategory.PLAYERS, 0.55F, 1.35F);
        self.playSoundToPlayer(SoundEvents.BLOCK_BEACON_ACTIVATE, SoundCategory.PLAYERS, 0.60F, 1.45F);
        refreshTracking(self);
    }

    // ---- Victory / 胜利 ----

    /**
     * The duel is won: soul burst where the loser fell, a ring of fireworks and a totem burst at the winner, three
     * MASTER sounds everyone near hears, and {@code EVENT_VICTORY} (dir = winner position, arg = {@code winnerColor})
     * plus {@code EVENT_WINNER_FIREWORK} to every player of the world. {@code loserPos} null: the rival vanished.
     * 决斗分出胜负：败者倒下处爆出灵魂粒子，胜者身边一圈礼花与图腾粒子，附近所有人都能听到的三个 MASTER 音效，并向本世界每名玩家
     * 发送 {@code EVENT_VICTORY}（dir 为胜者位置，arg 为 {@code winnerColor}）与 {@code EVENT_WINNER_FIREWORK}。
     * {@code loserPos} 为 null 表示宿敌已消失。
     */
    public static void victory(ServerWorld world, ServerPlayerEntity winner, @Nullable Vec3d loserPos, int winnerColor) {
        Vec3d fallen = loserPos == null ? winner.getPos() : loserPos;
        if (loserPos != null) {
            world.spawnParticles(ParticleTypes.SOUL, fallen.x, fallen.y + 0.9, fallen.z, 48, 0.45, 0.9, 0.45, 0.045);
            world.spawnParticles(ParticleTypes.LARGE_SMOKE, fallen.x, fallen.y + 0.8, fallen.z, 28, 0.5, 0.8, 0.5,
                    0.02);
            world.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, fallen.x, fallen.y + 0.9, fallen.z, 32, 0.35, 0.75,
                    0.35, 0.03);
        }
        Vec3d up = winner.getPos().add(0.0, 2.0, 0.0);
        int steps = 18;
        for (int i = 0; i < steps; i++) {
            double angle = Math.PI * 2.0 * i / steps;
            double radius = 1.35;
            world.spawnParticles(ParticleTypes.FIREWORK, up.x + Math.cos(angle) * radius, up.y + 0.15,
                    up.z + Math.sin(angle) * radius, 3, 0.1, 0.25, 0.1, 0.06);
            world.spawnParticles(ParticleTypes.END_ROD, up.x + Math.cos(angle) * radius * 0.6, up.y + 0.9,
                    up.z + Math.sin(angle) * radius * 0.6, 1, 0.02, 0.35, 0.02, 0.02);
        }
        world.spawnParticles(ParticleTypes.FLAME, winner.getX(), winner.getY() + 0.2, winner.getZ(), 36, 0.5, 0.15,
                0.5, 0.02);
        world.spawnParticles(ParticleTypes.TOTEM_OF_UNDYING, winner.getX(), winner.getY() + 1.2, winner.getZ(), 40,
                0.6, 0.9, 0.6, 0.12);
        world.playSound(null, winner.getX(), winner.getY() + 1.0, winner.getZ(),
                SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.MASTER, 1.6F, 0.85F);
        world.playSound(null, winner.getX(), winner.getY() + 1.0, winner.getZ(),
                SoundEvents.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, SoundCategory.MASTER, 1.2F, 1.0F);
        world.playSound(null, winner.getX(), winner.getY() + 1.0, winner.getZ(),
                SoundEvents.ENTITY_WITHER_SPAWN, SoundCategory.MASTER, 0.55F, 1.25F);

        RivalBladesFxS2CPayload victory = new RivalBladesFxS2CPayload(RivalBladesFxS2CPayload.EVENT_VICTORY,
                winner.getUuid(), fallen.add(0.0, 1.0, 0.0), winner.getPos().add(0.0, 1.6, 0.0), 1.0F, winnerColor);
        for (ServerPlayerEntity viewer : world.getPlayers()) {
            ServerPlayNetworking.send(viewer, victory);
        }
        winnerFirework(world, winner);
    }

    /**
     * The client firework ring and totem column at the winner, for every player of the world.
     * 在胜者处为本世界每名玩家绘制客户端礼花环与图腾光柱。
     */
    public static void winnerFirework(ServerWorld world, ServerPlayerEntity winner) {
        RivalBladesFxS2CPayload fireworks = new RivalBladesFxS2CPayload(
                RivalBladesFxS2CPayload.EVENT_WINNER_FIREWORK, winner.getUuid(),
                winner.getPos().add(0.0, 1.0, 0.0), Vec3d.ZERO, 1.0F, 0);
        for (ServerPlayerEntity viewer : world.getPlayers()) {
            ServerPlayNetworking.send(viewer, fireworks);
        }
    }

    // ---- Combat feedback / 战斗反馈 ----

    /**
     * A landed blow: {@code EVENT_HIT} to the attacker and {@code EVENT_HURT} (or {@code EVENT_SHIELD_BREAK}) to the
     * victim; nobody else's screen shakes. {@code strength} 0..1.5.
     * 一次命中：向攻击者发送 {@code EVENT_HIT}，向受害者发送 {@code EVENT_HURT}（或 {@code EVENT_SHIELD_BREAK}）；其他人不会震屏。
     */
    public static void hit(ServerPlayerEntity attacker, ServerPlayerEntity victim, float strength,
                           boolean shieldBroken) {
        Vec3d at = victim.getPos().add(0.0, 1.0, 0.0);
        ServerPlayNetworking.send(attacker, new RivalBladesFxS2CPayload(RivalBladesFxS2CPayload.EVENT_HIT,
                attacker.getUuid(), at, Vec3d.ZERO, strength, 0));
        ServerPlayNetworking.send(victim, new RivalBladesFxS2CPayload(shieldBroken
                ? RivalBladesFxS2CPayload.EVENT_SHIELD_BREAK : RivalBladesFxS2CPayload.EVENT_HURT,
                attacker.getUuid(), at, Vec3d.ZERO, strength, 0));
    }

    /**
     * A shield of {@code victim} broke with no blow to show for it (a fall, the drain, a saver): {@code EVENT_SHIELD_BREAK}
     * to the victim only, {@code actor} = the victim. / {@code victim} 的护盾碎了但没有可展示的一击（坠车、脱战、保命）：只向
     * 受害者发送 {@code EVENT_SHIELD_BREAK}，{@code actor} 为受害者本人。
     */
    public static void shieldBreak(ServerPlayerEntity victim, float strength) {
        ServerPlayNetworking.send(victim, new RivalBladesFxS2CPayload(RivalBladesFxS2CPayload.EVENT_SHIELD_BREAK,
                victim.getUuid(), victim.getPos().add(0.0, 1.0, 0.0), Vec3d.ZERO, strength, 0));
    }

    /**
     * A successful parry: {@code EVENT_PARRY} to {@code receiver} only (its own shake and spark ring at {@code origin}).
     * 格挡成功：只向 {@code receiver} 发送 {@code EVENT_PARRY}（它自己的震屏与 {@code origin} 处的火花环）。
     */
    public static void parryTo(ServerPlayerEntity receiver, Vec3d origin, float strength) {
        ServerPlayNetworking.send(receiver, new RivalBladesFxS2CPayload(RivalBladesFxS2CPayload.EVENT_PARRY,
                receiver.getUuid(), origin, Vec3d.ZERO, strength, 0));
    }

    /**
     * One combat effect of {@code actor} for every player within {@link #BROADCAST_RANGE} of {@code origin} (the actor
     * included): slash particles, the actor's swing / roll, a shake of {@code shake} for those within 8 blocks.
     * {@code actor} 的一次战斗特效，发给 {@code origin} 周围 {@link #BROADCAST_RANGE} 格内的每名玩家（包括 actor 本人）：刀光粒子、
     * actor 的挥刀 / 翻滚，8 格内的玩家会受到强度为 {@code shake} 的震屏。
     */
    public static void combatFx(ServerPlayerEntity actor, int fxType, int color, Vec3d origin, Vec3d dir,
                                float shake) {
        RivalBladesCombatFxS2CPayload payload = new RivalBladesCombatFxS2CPayload(actor.getUuid(), fxType,
                color & 0xFFFFFF, origin, dir, shake);
        for (ServerPlayerEntity viewer : actor.getServerWorld().getPlayers()) {
            if (viewer.squaredDistanceTo(origin) <= BROADCAST_RANGE_SQ) {
                ServerPlayNetworking.send(viewer, payload);
            }
        }
    }

    // ---- Map-wide tracking / 全图追踪 ----

    /**
     * Whether {@code viewer} keeps tracking {@code duellist} whatever the distance, so the duellist's outline shows map
     * wide (the owner's "全图发光"): the duellist glows (DUELING), plays and lives, and Wathe's
     * {@code canBeSpectated} rule lets the viewer see it. Read by {@code RivalDuelTrackingMixin} for every tracker
     * re-evaluation, so the first check is the cheap table lookup.
     * {@code viewer} 是否无论距离都追踪 {@code duellist}，使决斗者的描边全图可见（所有者原文“全图发光”）：决斗者正在发光（决斗中）、
     * 在场且存活，且 Wathe 的 {@code canBeSpectated} 规则允许观察者看到它。由 {@code RivalDuelTrackingMixin}
     * 在每次追踪重新评估时读取，因此第一步是开销很小的查表。
     */
    public static boolean tracksMapWide(ServerPlayerEntity duellist, ServerPlayerEntity viewer) {
        Duellist row = RivalDuelWorldComponent.entry(duellist);
        return row != null && glows(row) && viewer != duellist && viewer.getWorld() == duellist.getWorld()
                && GameFunctions.isPlayerPlayingAndAlive(duellist) && duellist.canBeSpectated(viewer);
    }

    /**
     * A row whose player glows: DUELING only. A finished duel clears the winner's outline (owner 2026-12-12); the cloak
     * stays on. Shared with the client outline.
     * 其玩家处于发光状态的行：仅限决斗中。决斗结束即清除胜者的描边（所有者 2026-12-12）；战袍仍然披着。与客户端描边共用。
     */
    public static boolean glows(Duellist row) {
        return row.dueling();
    }

    /**
     * Re-evaluates who tracks {@code duellist} now (vanilla does so only when someone changes chunk section).
     * 立即重新评估谁在追踪 {@code duellist}（原版只在有人跨越区块段时才这样做）。
     */
    public static void refreshTracking(ServerPlayerEntity duellist) {
        duellist.getServerWorld().getChunkManager().updatePosition(duellist);
    }

    private static Vec3d horizontalForward(ServerPlayerEntity player) {
        Vec3d look = player.getRotationVector();
        Vec3d flat = new Vec3d(look.x, 0.0, look.z);
        return flat.lengthSquared() < 1.0E-4 ? new Vec3d(0.0, 0.0, 1.0) : flat.normalize();
    }
}
