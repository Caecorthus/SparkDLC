package dev.caecorthus.sparkdlc.role.killer.bellringer;

import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.Protections;
import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.util.Identifier;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.item.ceremonialsword.CeremonialSwordProtectionPolicy;
import dev.caecorthus.sparkdlc.role.witch.abysslistener.AbyssSuppression;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.ShouldPiercePsychoArmour;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.UUID;

/**
 * The Bell Ringer's buffs beside Echo. Casting Echo starts a 10 s aura: once a second it drains 0.05 sanity from
 * living players within 5 blocks who are not of the killer faction, have real sanity and may be affected by the
 * Echo skill. Every 5 ticks it syncs to each living Bell Ringer the players below 50 sanity (real sanity only), which
 * the client outlines. A confirmed kill of such a low-sanity player pays 50 gold on top of the normal kill money;
 * the second one in a round earns a one-time shield that absorbs one later kill at Wathe's psycho-armour step
 * ({@code GameFunctionsBellRingerShieldMixin}), can be pierced like other shield layers, and does not come back.
 * Kill counts and the shield reset at round start and end. Also registers {@link PlacedBell}.
 * 敲钟人回响之外的增益。施放回响后开启 10 秒光环：每秒对 5 格内、非杀手阵营、拥有真实理智且可被回响技能影响的存活玩家扣除
 * 0.05 理智。每 5 tick 向每名存活的敲钟人同步理智低于 50 的玩家（仅真实理智），客户端为其描边。确认击杀这类低理智玩家时，
 * 在普通击杀金币之外再得 50 金币；同一局第二次这样的击杀获得一次性护盾，在 Wathe 疯魔护甲结算点挡下之后的一次击杀
 * （{@code GameFunctionsBellRingerShieldMixin}），可像其他护盾层一样被击穿，且不会再生。击杀计数与护盾在开局与回合结束时重置。
 * 同时注册 {@link PlacedBell}。
 */
public final class BellRingerBuffs {
    /**
     * The Bell Ringer's earned layer as a protection (a shield). Not saved, not on the wire.
     * 敲钟人获得的护盾层作为一项保护（护盾）。不保存，也不上线路。
     */
    public static final Identifier EARNED_LAYER_PROTECTION = SparkDLC.id("bell_ringer_layer");

    private record Aura(long next, int remaining) {}
    private static final Map<UUID, Aura> AURAS = new HashMap<>();
    private static final Map<UUID, Integer> LOW_SANITY_KILLS = new HashMap<>();
    private static final HashSet<UUID> SHIELDS = new HashSet<>();

    private BellRingerBuffs() {}

    static void register() {
        PlacedBell.register();
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            AURAS.clear();
            LOW_SANITY_KILLS.clear();
            SHIELDS.clear();
        });
        GameEvents.ON_FINISH_INITIALIZE.register((world, game) -> {
            for (var player : world.getPlayers()) {
                LOW_SANITY_KILLS.remove(player.getUuid());
                SHIELDS.remove(player.getUuid());
            }
        });
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            for (var player : world.getPlayers()) {
                AURAS.remove(player.getUuid());
                LOW_SANITY_KILLS.remove(player.getUuid());
                SHIELDS.remove(player.getUuid());
            }
        });
        ServerTickEvents.END_WORLD_TICK.register(BellRingerBuffs::tick);
    }

    static void startAura(ServerPlayerEntity caster) {
        AURAS.put(caster.getUuid(), new Aura(caster.getWorld().getTime() + 20, 10));
    }

    private static void tick(ServerWorld world) {
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE) {
            return;
        }
        long now = world.getTime();
        for (ServerPlayerEntity ringer : world.getPlayers()) {
            Aura aura = AURAS.get(ringer.getUuid());
            if (!GameFunctions.isPlayerPlayingAndAlive(ringer) || !BellRingerRules.isBellRinger(game.getRole(ringer))) {
                AURAS.remove(ringer.getUuid());
                continue;
            }
            if (aura != null && now >= aura.next()) {
                drain(world, ringer.getPos(), 5, 0.05F, ringer, false);
                if (aura.remaining() == 1) AURAS.remove(ringer.getUuid());
                else AURAS.put(ringer.getUuid(), new Aura(now + 20, aura.remaining() - 1));
            }
            if (now % 5 == 0) {
                var low = new HashSet<UUID>();
                for (ServerPlayerEntity target : world.getPlayers()) {
                    if (target != ringer && GameFunctions.isPlayerPlayingAndAlive(target) && lowSanity(target)) {
                        low.add(target.getUuid());
                    }
                }
                BellEchoPlayerComponent.KEY.get(ringer).setLowSanityTargets(low);
            }
        }
    }

    static void drain(ServerWorld world, Vec3d center, double radius, float amount,
                      ServerPlayerEntity source, boolean notify) {
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (player == source || !GameFunctions.isPlayerPlayingAndAlive(player)
                    || player.getPos().squaredDistanceTo(center) > radius * radius
                    || killerFaction(player, game) || !AbyssSuppression.hasRealSanity(player)
                    || source != null && !SparkFactionApi.canAffectPlayer(source, player, BellRingerRules.ECHO_SKILL_ID, game)) {
                continue;
            }
            PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(player);
            mood.setMood(mood.getMood() - amount);
            if (notify) player.sendMessage(net.minecraft.text.Text.translatable("message.sparkdlc.placed_bell.heard"), true);
        }
    }

    static boolean killerFaction(ServerPlayerEntity player, GameWorldComponent game) {
        return FactionIds.KILLER.equals(SparkFactionApi.resolveEffectiveFaction(player, game));
    }

    public static boolean lowSanity(ServerPlayerEntity player) {
        return AbyssSuppression.hasRealSanity(player) && PlayerMoodComponent.KEY.get(player).getMood() < 0.5F;
    }

    public static void reward(ServerPlayerEntity player) {
        PlayerShopComponent.KEY.get(player).addToBalance(50);
        if (LOW_SANITY_KILLS.merge(player.getUuid(), 1, Integer::sum) == 2) {
            SHIELDS.add(player.getUuid());
        }
    }

    public static boolean absorbShield(ServerPlayerEntity victim, ServerPlayerEntity killer,
                                       net.minecraft.util.Identifier reason, boolean force) {
        if (force || !spendShield(victim)) {
            return false;
        }
        return !dev.caecorthus.sparkdlc.role.civilian.usec.UsecShieldPierce.tryPierce(victim, killer, reason);
    }

    /**
     * Registers the earned layer on the body-health pool ({@link #answerHit}). Called once, from
     * {@code SparkDLC#registerProtections}, which decides its place in the order.
     * 把敲钟人获得的护盾层注册到部位血量池上（{@link #answerHit}）。只由 {@code SparkDLC#registerProtections} 调用一次，由它决定其
     * 在顺序中的位置。
     */
    public static void registerHitShield() {
        Protections.registerShield(EARNED_LAYER_PROTECTION, BellRingerBuffs::answerHit);
    }

    /**
     * The earned layer's answer to a hit on the body-health pool, any hit whatever its size (owner 2026-11-30: a shield
     * takes one whole hit): {@code absorbed} once the layer is spent, as its kill hook spends it at Wathe's psycho-armour
     * step ({@code GameFunctionsBellRingerShieldMixin}). A reason that pierces the psycho armour
     * ({@code ShouldPiercePsychoArmour}) and the Ceremonial Sword pass it unspent, as at kill time, where the hook sits
     * behind that same answer. A piercing hit (the AXMC) spends it and goes on through the hit's pierce budget, as
     * {@code UsecShieldPierce.tryPierce} lets the kill go on after spending it.
     * 敲钟人护盾层对部位血量池上一次受击的答复，任何受击，无论大小（所有者 2026-11-30：护盾承受一整次受击）：消耗该层后答复
     * {@code absorbed}，与它的击杀钩子在 Wathe 疯魔护甲结算点消耗它一致（{@code GameFunctionsBellRingerShieldMixin}）。穿透疯魔护甲的
     * 死因（{@code ShouldPiercePsychoArmour}）与仪礼剑不消耗它而直接通过，与击杀时一致——在那里钩子位于同一答复之后。带穿透的受击
     * （AXMC）消耗它后凭这一击的穿透额度继续，与 {@code UsecShieldPierce.tryPierce} 在消耗后让击杀继续一致。
     */
    static ProtectionAnswer answerHit(Attack hit) {
        ServerPlayerEntity victim = hit.victim();
        if (CeremonialSwordProtectionPolicy.pierces(hit.deathReason())
                || ShouldPiercePsychoArmour.EVENT.invoker().pierces(victim, hit.deathReason())) {
            return ProtectionAnswer.pass();
        }
        return spendShield(victim) ? ProtectionAnswer.absorbed() : ProtectionAnswer.pass();
    }

    /**
     * Spends the earned layer of a Bell Ringer with Wathe's psycho-armour sound and answers true; false, spending
     * nothing, without a layer or when the victim is no longer a Bell Ringer.
     * 以 Wathe 疯魔护甲音效消耗敲钟人获得的护盾层并返回 true；没有护盾层或受害者已不是敲钟人时不消耗任何东西，返回 false。
     */
    private static boolean spendShield(ServerPlayerEntity victim) {
        if (!SHIELDS.contains(victim.getUuid())
                || !BellRingerRules.isBellRinger(GameWorldComponent.KEY.get(victim.getWorld()).getRole(victim))) {
            return false;
        }
        SHIELDS.remove(victim.getUuid());
        victim.getWorld().playSound(null, victim.getBlockPos(),
                dev.doctor4t.wathe.index.WatheSounds.ITEM_PSYCHO_ARMOUR,
                net.minecraft.sound.SoundCategory.PLAYERS, 1.0F, 1.0F);
        return true;
    }
}
