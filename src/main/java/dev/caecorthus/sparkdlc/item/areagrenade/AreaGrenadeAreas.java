/*
 * Derived from StarRailExpress ServerGrenadeAreaManager at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd
 * (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.item.areagrenade;

import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.item.m1903a4.M1903A4Rules;
import dev.caecorthus.sparkdlc.role.civilian.judge.JudgeKillAttribution;
import dev.caecorthus.sparkdlc.role.civilian.vendetta.VendettaInteractionService;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.shell.effect.PotionShellBurn;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.RoundParticipants;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The live ground areas of the Slime and Incendiary Grenades, one list per world, ticked at the end of each world tick
 * ({@link #tick}). Server only, never saved; every area goes when the round is no longer ACTIVE, at Wathe's round
 * finalize and at server stop. While the world's tick manager does not tick (a time stop, an admin's
 * {@code /tick freeze}) the areas stand still with the world's entities: they neither age nor act.
 *
 * <p><b>Who is touched.</b> Every living role holder inside ({@link AreaGrenadeRules#inArea}) except the thrower, who is
 * never touched by his own area (StarRailExpress spared a duelling Rival Blade's own area; here it holds for every
 * thrower and both kinds). With the thrower alive and playing, the faction core is asked through
 * {@code SparkFactionApi.allowsPlayerAction(thrower, target, kind.actionId())} (a registered
 * {@code PlayerAffectPolicy}, e.g. one keeping a duellist's items on his rival, applies on its own), then Last Escape and
 * Vendetta isolation, as the Apprentice Wand's fields ask. A thrower who died but is still online is still the actor
 * the faction veto is asked about (so a policy such as the duel isolation keeps holding), but nobody is the killer.
 * With the thrower gone from the server there is no actor for the veto: only the participant rules, Last Escape and
 * Vendetta isolation apply (the thrower's UUID keeps the Judge's credit either way). {@link #closeAreasOf} takes a
 * thrower's areas away early (a Rival Blades duel ending).</p>
 *
 * <p><b>Slime.</b> Every {@link AreaGrenadeRules#SLIME_INTERVAL_TICKS} ticks: Slowness III and {@code sparkdlc:slimed}
 * (no jumping), each for {@link AreaGrenadeRules#SLIME_EFFECT_TICKS}, the thrower as their source.</p>
 *
 * <p><b>Incendiary.</b> Each tick inside: harmless visible fire ({@link PotionShellBurn}) and one more tick on the
 * player's count of ticks inside this area without leaving (leaving resets it). The burn is one attack through
 * {@code Attacks.strike}, {@code sparkdlc:incendiary_grenade}, credited to the thrower; {@code Attacks.landsOnPool} is
 * the one gate between its two landings. On the body-health pool every {@link AreaGrenadeRules#FIRE_BURN_INTERVAL_TICKS}
 * ticks inside lands {@link AreaGrenadeRules#burnPoints} unarmoured on every part (a full base pool dies on the 8th, at
 * 2 s); in classic mode the count reaching {@link AreaGrenadeRules#FIRE_LETHAL_TICKS} is the kill, and the count starts
 * again whatever came of it (a voided kill is tried again 2 s later), as in StarRailExpress.</p>
 *
 * 粘液弹与燃烧弹存活中的地面区域，每个世界一张列表，在每个世界刻末推进（{@link #tick}）。仅服务端，从不存盘；对局不再是
 * ACTIVE、Wathe 收尾或服务器停止时清除所有区域。世界的刻管理器不推进时（时停、管理员的 {@code /tick freeze}），区域与世界里的实体
 * 一起静止：既不老化也不起作用。
 *
 * <p><b>作用于谁。</b>区域内（{@link AreaGrenadeRules#inArea}）除投掷者外的每个存活职业持有者；投掷者永远不受自己区域的影响
 * （StarRailExpress 只对决斗中的对立双刃免除其自身区域；这里对每个投掷者、两种手雷都成立）。投掷者存活且在局时，经
 * {@code SparkFactionApi.allowsPlayerAction(投掷者, 目标, kind.actionId())} 询问阵营核心（已注册的 {@code PlayerAffectPolicy}，
 * 例如让决斗者的道具只作用于其宿敌的规则，会自动生效），再查绝处逢生与复仇者隔离，与见习法杖的领域一致。投掷者已死但仍在线时，
 * 阵营否决仍以他为行为人询问（决斗隔离这类策略因此继续有效），但无人作为凶手。投掷者已离开服务器时没有
 * 可供阵营否决的行为人：只适用参与者规则、绝处逢生与复仇者隔离（两种情况下投掷者的 UUID 都为法官保留归属）。
 * {@link #closeAreasOf} 可提前移除某投掷者的区域（对立双刃决斗结束时）。</p>
 *
 * <p><b>粘液。</b>每 {@link AreaGrenadeRules#SLIME_INTERVAL_TICKS} 刻：缓慢 III 与 {@code sparkdlc:slimed}（无法跳跃），各
 * {@link AreaGrenadeRules#SLIME_EFFECT_TICKS} 刻，来源为投掷者。</p>
 *
 * <p><b>燃烧。</b>在区域内的每一刻：无伤的可见火焰（{@link PotionShellBurn}），并为该玩家在本区域内不离开的刻数加一（离开即清零）。
 * 灼烧是经 {@code Attacks.strike} 的一次攻击，死因 {@code sparkdlc:incendiary_grenade}，记在投掷者名下；{@code Attacks.landsOnPool}
 * 是其两种落点之间唯一的关口。在部位血量池上，区域内每 {@link AreaGrenadeRules#FIRE_BURN_INTERVAL_TICKS} 刻对每个部位落下不经护甲的
 * {@link AreaGrenadeRules#burnPoints}（满额基础血量池在第 8 次、即 2 秒时死亡）；原模式下计数达到
 * {@link AreaGrenadeRules#FIRE_LETHAL_TICKS} 即为击杀，且无论结果如何计数都从头开始（被判无效的击杀 2 秒后再试），与
 * StarRailExpress 一致。</p>
 */
public final class AreaGrenadeAreas {
    private static final Map<RegistryKey<World>, List<Area>> AREAS = new HashMap<>();
    private static boolean registered;

    private AreaGrenadeAreas() {
    }

    /** One live area. / 一个存活中的区域。 */
    private static final class Area {
        final AreaGrenadeKind kind;
        final Vec3d centre;
        final @Nullable UUID thrower;
        int age;
        /** Incendiary: ticks each player has stood inside without leaving. / 燃烧：每名玩家不离开地站在区域内的刻数。 */
        final Map<UUID, Integer> standing = new HashMap<>();

        Area(AreaGrenadeKind kind, Vec3d centre, @Nullable UUID thrower) {
            this.kind = kind;
            this.centre = centre;
            this.thrower = thrower;
        }
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ServerTickEvents.END_WORLD_TICK.register(AreaGrenadeAreas::tick);
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> AREAS.remove(world.getRegistryKey()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> AREAS.clear());
    }

    /**
     * Opens an area of {@code kind} landed at {@code centre}, thrown by {@code thrower} (null: nobody).
     * 在 {@code centre} 打开一个由 {@code thrower} 投出（null：无人）的 {@code kind} 区域。
     */
    public static void open(ServerWorld world, AreaGrenadeKind kind, Vec3d centre, @Nullable UUID thrower) {
        AREAS.computeIfAbsent(world.getRegistryKey(), key -> new ArrayList<>()).add(new Area(kind, centre, thrower));
    }

    /**
     * One step of every area of {@code world}: the end-of-world-tick listener ({@link #register}).
     * 推进 {@code world} 中每个区域一步：即世界刻末监听器（{@link #register}）。
     */
    public static void tick(ServerWorld world) {
        List<Area> areas = AREAS.get(world.getRegistryKey());
        if (areas == null || areas.isEmpty() || !world.getTickManager().shouldTick()) {
            return;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE) {
            AREAS.remove(world.getRegistryKey());
            return;
        }
        // A kill inside may end the round and clear the map: work on a copy. / 区域内的击杀可能结束对局并清空映射：在副本上处理。
        for (Area area : List.copyOf(areas)) {
            tickArea(world, game, area);
            area.age++;
        }
        List<Area> current = AREAS.get(world.getRegistryKey());
        if (current != null) {
            current.removeIf(area -> area.age >= area.kind.areaTicks());
            if (current.isEmpty()) {
                AREAS.remove(world.getRegistryKey());
            }
        }
    }

    private static void tickArea(ServerWorld world, GameWorldComponent game, Area area) {
        if (area.age % AreaGrenadeRules.PARTICLE_INTERVAL_TICKS == 0) {
            particles(world, area);
        }
        boolean slimeNow = area.kind == AreaGrenadeKind.SLIME && AreaGrenadeRules.slimeTick(area.age);
        if (area.kind == AreaGrenadeKind.SLIME && !slimeNow) {
            return;
        }
        ServerPlayerEntity actor = null;
        ServerPlayerEntity vetoActor = null;
        boolean actorResolved = false;
        Set<UUID> inside = new HashSet<>();
        for (ServerPlayerEntity player : List.copyOf(world.getPlayers())) {
            // Cheap shape test first; eligibility only for players actually inside. / 先做廉价的形状判断，只对区域内的玩家判资格。
            if (player.getUuid().equals(area.thrower) || !AreaGrenadeRules.inArea(area.centre.x, area.centre.y,
                    area.centre.z, area.kind.radius(), player.getX(), player.getY(), player.getZ())) {
                continue;
            }
            if (!actorResolved) {
                vetoActor = onlineThrower(world, area.thrower);
                actor = vetoActor != null && GameFunctions.isPlayerPlayingAndAlive(vetoActor) ? vetoActor : null;
                actorResolved = true;
            }
            if (!mayAffect(vetoActor, player, game, area.kind.actionId())) {
                continue;
            }
            if (area.kind == AreaGrenadeKind.SLIME) {
                slime(player, actor);
            } else {
                inside.add(player.getUuid());
                burn(world, area, player, actor);
            }
        }
        if (area.kind == AreaGrenadeKind.INCENDIARY) {
            // Whoever left (or may no longer be touched) starts again from nothing. / 离开（或不再可被影响）的人从零开始。
            area.standing.keySet().retainAll(inside);
        }
    }

    /**
     * The target rule of an area: a living role holder; with the thrower online (living or dead), the faction core's guarded check for the
     * kind's action, Last Escape and Vendetta isolation (the Apprentice Wand's {@code isTarget}); without one, the same
     * minus the faction veto (no actor to ask about).
     * 区域的目标规则：存活的职业持有者；投掷者在线（存活或已死）时，再加上阵营核心对该种类行为的受守卫检查、绝处逢生与复仇者隔离（同见习法杖的
     * {@code isTarget}）；投掷者不在时，除阵营否决外（没有可询问的行为人）其余相同。
     */
    private static boolean mayAffect(@Nullable ServerPlayerEntity actor, ServerPlayerEntity target,
                                     GameWorldComponent game, Identifier actionId) {
        if (!RoundParticipants.ROLE_HOLDER.test(target, game) || SparkTraitsApi.isLastEscapeActive(target)) {
            return false;
        }
        if (actor == null) {
            return M1903A4Rules.vendettaAllows(false, VendettaInteractionService.isActiveVendetta(target), false);
        }
        return SparkFactionApi.allowsPlayerAction(actor, target, actionId)
                && M1903A4Rules.vendettaAllows(VendettaInteractionService.isActiveVendetta(actor),
                VendettaInteractionService.isActiveVendetta(target),
                VendettaInteractionService.isExactPair(actor, target));
    }

    private static void slime(ServerPlayerEntity player, @Nullable ServerPlayerEntity actor) {
        // The thrower is the effects' source, so the Wraith safety net can tell who threw it.
        // 投掷者作为效果来源，冤魂兜底规则据此判断是谁投的。
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, AreaGrenadeRules.SLIME_EFFECT_TICKS,
                AreaGrenadeRules.SLIME_SLOWNESS_AMPLIFIER, false, false, true), actor);
        player.addStatusEffect(new StatusEffectInstance(AreaGrenadeEffects.slimed(),
                AreaGrenadeRules.SLIME_EFFECT_TICKS, 0, false, false, false), actor);
    }

    private static void burn(ServerWorld world, Area area, ServerPlayerEntity player,
                             @Nullable ServerPlayerEntity actor) {
        PotionShellBurn.ignite(player, AreaGrenadeRules.FIRE_IGNITE_TICKS);
        int standing = area.standing.merge(player.getUuid(), 1, Integer::sum);
        Identifier reason = SparkDlcDeathReasons.INCENDIARY_GRENADE;
        if (Attacks.landsOnPool(player, actor, reason)) {
            if (AreaGrenadeRules.burnTick(standing)) {
                AttackOutcome outcome = strike(world, area, player, actor, AreaGrenadeRules.burnPoints(standing));
                if (outcome.victimDied(player)) {
                    area.standing.remove(player.getUuid());
                }
            }
        } else if (AreaGrenadeRules.lethalStand(standing)) {
            area.standing.remove(player.getUuid());
            strike(world, area, player, actor, AreaGrenadeRules.burnPoints(AreaGrenadeRules.FIRE_LETHAL_TICKS));
        }
    }

    /**
     * The burn as one attack (the class comment): {@code points} unarmoured on each part where the pool takes it, the
     * kill call of {@code sparkdlc:incendiary_grenade} where it does not. Only a living, playing thrower is the killer;
     * the thrower's UUID keeps the Judge's credit either way.
     * 灼烧作为一次攻击（见类注释）：血量池承受时对每个部位落下不经护甲的 {@code points}，否则为
     * {@code sparkdlc:incendiary_grenade} 的击杀调用。只有存活且在局的投掷者才是凶手；无论哪种情况，投掷者的 UUID 都为法官保留归属。
     */
    private static AttackOutcome strike(ServerWorld world, Area area, ServerPlayerEntity victim,
                                        @Nullable ServerPlayerEntity killer, int[] points) {
        Identifier reason = SparkDlcDeathReasons.INCENDIARY_GRENADE;
        DamageSource source = killer == null ? world.getDamageSources().generic()
                : world.getDamageSources().create(DamageTypes.PLAYER_ATTACK, null, killer);
        BodyHit hit = BodyHit.of(victim, source, killer, reason)
                .unarmoredOnEachPart(points)
                .from(area.centre)
                .build();
        Runnable kill = () -> GameFunctions.killPlayer(victim, true, killer, reason);
        if (area.thrower == null) {
            return Attacks.strike(hit, kill);
        }
        AttackOutcome[] outcome = {AttackOutcome.VOIDED};
        JudgeKillAttribution.runWith(world, area.thrower, () -> outcome[0] = Attacks.strike(hit, kill));
        return outcome[0];
    }

    private static void particles(ServerWorld world, Area area) {
        Vec3d c = area.centre;
        double spread = area.kind.radius() * 0.5D;
        if (area.kind == AreaGrenadeKind.SLIME) {
            world.spawnParticles(ParticleTypes.ITEM_SLIME, c.x, c.y + 0.1D, c.z, 6, spread, 0.1D, spread, 0.01D);
        } else {
            world.spawnParticles(ParticleTypes.FLAME, c.x, c.y + 0.25D, c.z, 6, spread, 0.25D, spread, 0.02D);
            world.spawnParticles(ParticleTypes.LAVA, c.x, c.y + 0.25D, c.z, 3, spread, 0.25D, spread, 0.0D);
        }
    }

    private static @Nullable ServerPlayerEntity onlineThrower(ServerWorld world, @Nullable UUID thrower) {
        if (thrower == null || world.getServer() == null) {
            return null;
        }
        return world.getServer().getPlayerManager().getPlayer(thrower);
    }

    /**
     * Server: removes every live area {@code thrower} threw in {@code world} (a Rival Blades duel ending: what a
     * duellist threw at his rival must not go on to touch anyone else). / 服务端：移除 {@code thrower} 在 {@code world}
     * 中投出的所有存活区域（对立双刃决斗结束时：决斗者投向宿敌的东西不能继续影响其他人）。
     */
    public static void closeAreasOf(ServerWorld world, UUID thrower) {
        List<Area> areas = AREAS.get(world.getRegistryKey());
        if (areas != null && areas.removeIf(area -> thrower.equals(area.thrower)) && areas.isEmpty()) {
            AREAS.remove(world.getRegistryKey());
        }
    }
}
