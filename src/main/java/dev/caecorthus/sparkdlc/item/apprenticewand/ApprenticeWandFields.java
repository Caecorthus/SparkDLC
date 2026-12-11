/*
 * Derived from StarRailExpress MagicApprenticeRoleData at commit
 * 9912b45c7dd76bc62b0a7f3bda3f95d993d2e484 (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.item.apprenticewand;

import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.item.InnocentKillPunishment;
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
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The live Fire and Ice fields of the Apprentice Wand, one list per world, ticked at the end of each world tick. A
 * field lasts {@link ApprenticeWandRules#FIELD_TICKS} and touches every living role holder inside it except its
 * caster, as far as the faction core lets the caster (when the caster is no longer a living participant, only the
 * participant rules apply, the Deep Dark Zone precedent). Fire: harmless visible fire through
 * {@link PotionShellBurn} and a per-field count of each player's ticks inside; the count reaching
 * {@link ApprenticeWandRules#FIRE_FIELD_KILL_TICKS} is an attack. Ice: Slowness III kept up while inside. Every field
 * goes when the round is no longer ACTIVE, when Wathe finalizes it, and when the server stops. Server only, never
 * saved. Adapted from StarRailExpress's {@code MagicApprenticeRoleData#tickFields}.
 * 见习法杖存活中的火焰域与冰雪域，每个世界一张列表，在每个世界刻末推进。领域持续 {@link ApprenticeWandRules#FIELD_TICKS}，作用于
 * 其中除施法者外的每个存活职业持有者，前提是阵营核心允许施法者影响对方（施法者已不再是存活参与者时只按参与者规则，沿用深暗领域
 * 先例）。火焰：经 {@link PotionShellBurn} 的无伤可见火焰，并按领域统计每名玩家在其中的刻数；达到
 * {@link ApprenticeWandRules#FIRE_FIELD_KILL_TICKS} 即为一次攻击。冰雪：在其中时保持缓慢 III。对局不再是 ACTIVE、Wathe 收尾或服务器
 * 停止时清除所有领域。仅服务端，从不存盘。改编自 StarRailExpress 的 {@code MagicApprenticeRoleData#tickFields}。
 */
public final class ApprenticeWandFields {
    private static final Map<RegistryKey<World>, List<Field>> FIELDS = new HashMap<>();
    private static boolean registered;

    private ApprenticeWandFields() {
    }

    /** One live field. / 一个存活中的领域。 */
    private static final class Field {
        final UUID caster;
        final boolean fire;
        final Vec3d base;
        int remaining = ApprenticeWandRules.FIELD_TICKS;
        final Map<UUID, Integer> burning = new HashMap<>();

        Field(UUID caster, boolean fire, Vec3d base) {
            this.caster = caster;
            this.fire = fire;
            this.base = base;
        }
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ServerTickEvents.END_WORLD_TICK.register(ApprenticeWandFields::tick);
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> FIELDS.remove(world.getRegistryKey()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> FIELDS.clear());
    }

    /** Opens a field based at {@code base}. / 在 {@code base} 处开启一个领域。 */
    static void open(ServerWorld world, ServerPlayerEntity caster, boolean fire, Vec3d base) {
        FIELDS.computeIfAbsent(world.getRegistryKey(), key -> new ArrayList<>())
                .add(new Field(caster.getUuid(), fire, base));
    }

    private static void tick(ServerWorld world) {
        List<Field> fields = FIELDS.get(world.getRegistryKey());
        if (fields == null || fields.isEmpty()) {
            return;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE) {
            FIELDS.remove(world.getRegistryKey());
            return;
        }
        // A kill inside may end the round and clear the map: work on a copy. / 场内击杀可能结束对局并清空映射：在副本上处理。
        for (Field field : List.copyOf(fields)) {
            tickField(world, game, field);
            field.remaining--;
        }
        List<Field> current = FIELDS.get(world.getRegistryKey());
        if (current != null) {
            current.removeIf(field -> field.remaining <= 0);
            if (current.isEmpty()) {
                FIELDS.remove(world.getRegistryKey());
            }
        }
    }

    private static void tickField(ServerWorld world, GameWorldComponent game, Field field) {
        if (world.getTime() % ApprenticeWandSpellRules.FIELD_PARTICLE_INTERVAL == 0L) {
            world.spawnParticles(field.fire ? ParticleTypes.FLAME : ParticleTypes.SNOWFLAKE,
                    field.base.x, field.base.y + 1.0D, field.base.z, 8,
                    ApprenticeWandRules.FIELD_RADIUS * 0.6D, 0.8D, ApprenticeWandRules.FIELD_RADIUS * 0.6D, 0.01D);
        }
        ServerPlayerEntity actor = null;
        boolean actorResolved = false;
        Identifier actionId = ApprenticeWandSpellRules.actionId(field.fire ? WandSpell.FIRE_FIELD : WandSpell.ICE_FIELD);
        for (ServerPlayerEntity player : List.copyOf(world.getPlayers())) {
            // Cheap shape test first; eligibility only for players actually inside. / 先做廉价的形状判断，只对场内玩家判资格。
            if (player.getUuid().equals(field.caster)
                    || !ApprenticeWandSpellRules.inField(field.base.x, field.base.y, field.base.z,
                    player.getX(), player.getY(), player.getZ())) {
                continue;
            }
            if (!actorResolved) {
                actor = livingCaster(world, field.caster);
                actorResolved = true;
            }
            if (!mayAffect(actor, player, game, actionId)) {
                continue;
            }
            if (field.fire) {
                burn(world, field, player, actor);
                // A burn that killed may have cost the caster's own life (小脑): the next player in the field is
                // judged, and struck, with the caster as it is then, never with a dead one.
                // 烧死人可能让施法者自己也丧命（小脑）：场内的下一名玩家按那时的施法者判定与出手，绝不用已死的施法者。
                actorResolved = false;
            } else {
                chill(player, actor);
            }
        }
    }

    /**
     * The ray spells' target rule ({@link ApprenticeWandCasting#isTarget}: faction veto, Last Escape, Vendetta
     * isolation) for a living caster. With the caster gone there is no actor for the faction veto, but Last Escape and
     * Vendetta isolation still hold (no pair can exist with an absent caster).
     * 存活施法者时沿用射线法术的目标规则（{@link ApprenticeWandCasting#isTarget}：阵营否决、绝处逢生、复仇者隔离）。施法者不在时
     * 没有可供阵营否决的行为人，但绝处逢生与复仇者隔离仍然生效（施法者不在场就不可能成对）。
     */
    private static boolean mayAffect(@Nullable ServerPlayerEntity actor, ServerPlayerEntity player,
                                     GameWorldComponent game, Identifier actionId) {
        if (actor != null) {
            return ApprenticeWandCasting.isTarget(actor, player, game, actionId);
        }
        return RoundParticipants.ROLE_HOLDER.test(player, game)
                && !SparkTraitsApi.isLastEscapeActive(player)
                && M1903A4Rules.vendettaAllows(false, VendettaInteractionService.isActiveVendetta(player), false);
    }

    private static void burn(ServerWorld world, Field field, ServerPlayerEntity player,
                             @Nullable ServerPlayerEntity actor) {
        PotionShellBurn.ignite(player, ApprenticeWandSpellRules.FIRE_FIELD_IGNITE_TICKS);
        int inside = field.burning.merge(player.getUuid(), 1, Integer::sum);
        if (ApprenticeWandSpellRules.fireFieldKills(inside)) {
            field.burning.remove(player.getUuid());
            strike(world, field.caster, player, actor);
        }
    }

    /**
     * The burn's kill, an attack through {@code Attacks.strike} (2026-12-03, mode parity). OUTRIGHT in both damage modes
     * (owner 2026-12-08: "a player whose burning time reaches 5 s dies"); its pool damage is the owner's to set later
     * (then drop {@code outright()} and land that value here). Only a living, playing caster is the killer: a dead
     * caster (often an active Wraith, whom the faction core forbids touching the living) would cancel the kill
     * (BlackRavenMarkRuntime); the responsible UUID keeps the credit for the Judge. That living caster, when of the
     * civilian side, dies of {@code wathe:shot_innocent} for a victim of the civilian side
     * ({@link InnocentKillPunishment}, StarRailExpress's 小脑); a kill without a killer punishes nobody.
     * 燃烧的击杀，经 {@code Attacks.strike} 的一次攻击（2026-12-03，模式互通）。两种伤害模式下都是<b>直接击杀</b>（所有者
     * 2026-12-08：“燃烧满 5 秒的玩家死亡”）；其血量池伤害有待所有者给出（届时去掉 {@code outright()} 并在此落下该数值）。只有存活且
     * 在局内的施法者才作为凶手：已死的施法者（常为活跃冤魂，阵营核心禁止其接触活人）会让击杀被取消（见 BlackRavenMarkRuntime）；
     * 责任 UUID 仍为法官保留归属。这名存活的施法者若属平民一方，烧死平民一方的受害者时死于 {@code wathe:shot_innocent}
     * （{@link InnocentKillPunishment}，即 StarRailExpress 的小脑）；没有凶手的击杀不惩罚任何人。
     */
    private static void strike(ServerWorld world, UUID casterUuid, ServerPlayerEntity victim,
                               @Nullable ServerPlayerEntity killer) {
        Identifier reason = SparkDlcDeathReasons.APPRENTICE_FIRE_FIELD;
        BodyHit hit = BodyHit.of(victim, killer == null ? world.getDamageSources().generic()
                                : world.getDamageSources().create(DamageTypes.PLAYER_ATTACK, null, killer),
                        killer, reason)
                .onEachPart(new float[BodyPart.values().length])
                .outright()
                .whenVictimDies(InnocentKillPunishment.before(killer, victim))
                .build();
        JudgeKillAttribution.runWith(world, casterUuid,
                () -> Attacks.strike(hit, () -> GameFunctions.killPlayer(victim, true, killer, reason)));
    }

    private static void chill(ServerPlayerEntity player, @Nullable ServerPlayerEntity actor) {
        StatusEffectInstance current = player.getStatusEffect(StatusEffects.SLOWNESS);
        if (current != null && current.getAmplifier() >= ApprenticeWandRules.ICE_FIELD_SLOWNESS_AMPLIFIER
                && current.getDuration() > ApprenticeWandRules.ICE_FIELD_SLOW_TICKS - 10) {
            return;
        }
        // The caster is the effect's source, so the Wraith safety net can tell who cast it. / 施法者作为效果来源，冤魂兜底规则据此判断。
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, ApprenticeWandRules.ICE_FIELD_SLOW_TICKS,
                ApprenticeWandRules.ICE_FIELD_SLOWNESS_AMPLIFIER, false, true, true), actor);
    }

    private static @Nullable ServerPlayerEntity livingCaster(ServerWorld world, UUID casterUuid) {
        ServerPlayerEntity online = world.getServer() == null ? null
                : world.getServer().getPlayerManager().getPlayer(casterUuid);
        return online != null && GameFunctions.isPlayerPlayingAndAlive(online) ? online : null;
    }
}
