package dev.caecorthus.sparkdlc.role.killer.sackghost;

import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.gamemode.rainvillage.RainVillageRoundComponent;
import dev.caecorthus.sparkdlc.health.BodyDamageRules;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.vitality.VitalityService;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPlaybackEntity;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * A weapon hit on the body a Sack Ghost left behind when it opened its realm. The body is a held Magician puppet, so
 * every weapon that can end a Magician's puppet reaches it; the hit is then that weapon's own attack on the body's
 * owner, who may be far away: the weapon's reason and attacker are kept, it lands as the kill it always was in both
 * damage modes ({@code outright}), and it pierces nothing unless the weapon is true damage
 * ({@link SackGhostTrueDamage}). Shields, the other immunities and the death-savers answer it like any kill; only the
 * ghost-form immunity ({@link SackGhostProtection}) lets it pass, because it knows the attack came through the body
 * ({@link #striking}). A ghost whose life is one number ({@code health.vitality}, the Rain-Prayer Village) is not
 * killed outright: the hit takes points from that life, and vanilla damage on the body ({@link #damage}) reaches it too.
 * 布袋鬼开启里世界时留下的本体受到武器命中。本体是一具被持有的魔术师皮套，因此凡能结束魔术师皮套的武器都能打到它；这次命中随后成为
 * 该武器对本体主人（可能远在别处）的攻击：保留武器自己的死因与攻击者，在两种伤害模式下都按一贯的击杀落下（{@code outright}），
 * 除非武器是真实伤害（{@link SackGhostTrueDamage}），否则不穿透任何护盾。护盾、其他免疫与保命效果像对待任何击杀一样作答；只有
 * 鬼形态免疫（{@link SackGhostProtection}）放行，因为它知道这次攻击是经由本体而来（{@link #striking}）。
 * 生命为单一数值的布袋鬼（{@code health.vitality}，祈雨村）不会被直接击杀：命中从这条生命中扣除点数，本体受到的原版伤害
 * （{@link #damage}）同样会传到它身上。
 */
public final class SackGhostBodyHits {
    /** Owners whose body is being struck right now (server thread), with the nesting depth. / 本体此刻正被攻击的主人及嵌套深度。 */
    private static final Map<UUID, Integer> STRIKING = new HashMap<>();
    private static final Set<BodyPart> EVERY_PART = Collections.unmodifiableSet(EnumSet.allOf(BodyPart.class));

    private SackGhostBodyHits() {
    }

    /**
     * Whether an attack on {@code owner} that is being answered right now came through its lying body.
     * 此刻正在作答的、对 {@code owner} 的攻击是否经由其躺卧的本体而来。
     */
    public static boolean striking(@Nullable PlayerEntity owner) {
        return owner != null && !STRIKING.isEmpty() && STRIKING.containsKey(owner.getUuid());
    }

    /**
     * Strikes {@code owner} through its body with the weapon's own reason. Returns whether the weapon hit: false (a
     * miss, the weapon keeps its cost) when the attacker is the owner or of its side, or when every protection
     * voided the attack.
     * 以武器自己的死因经由本体攻击 {@code owner}。返回武器是否命中：攻击者是主人本人或同一方，或攻击被各项保护判为无效时为
     * false（按未命中处理，武器不付代价）。
     */
    static boolean strike(ServerPlayerEntity owner, @Nullable ServerPlayerEntity attacker, Identifier reason) {
        if (!legalAttacker(owner, attacker) || !GameFunctions.isPlayerPlayingAndAlive(owner)) {
            return false;
        }
        DamageSource source = attacker == null ? owner.getDamageSources().generic()
                : owner.getDamageSources().playerAttack(attacker);
        // The weapon has already hit the body: nothing is left to aim at a part, so the attack carries no pool damage
        // and lands as the kill (the Raven Form crow's precedent); a life that is one number pays fixed points.
        // 武器已经命中本体：没有可瞄准的部位，因此这次攻击不带血量池伤害，按击杀落下（沿用化鸦乌鸦的先例）；单一数值的生命则
        // 扣除固定点数。
        BodyHit.Builder hit = BodyHit.of(owner, source, attacker, reason)
                .piercing(SackGhostTrueDamage.pierces(reason) ? Integer.MAX_VALUE : 0);
        if (VitalityService.active(owner)) {
            hit.unarmored(EVERY_PART, SackGhostRules.BODY_HIT_POINTS);
        } else {
            hit.onEachPart(new float[BodyPart.values().length]).outright();
        }
        return land(owner, hit.build()) != AttackOutcome.VOIDED;
    }

    /**
     * Vanilla damage of {@code attacker} on the body of {@code owner}, such as a TACZ bullet: the same points it takes
     * from a player it hits, and only from a ghost whose life is one number; the body ignores it otherwise. Returns
     * whether the hit was taken, as {@link #strike} does.
     * {@code attacker} 对 {@code owner} 本体造成的原版伤害，如 TACZ 子弹：扣除的点数与命中玩家时相同，且只作用于生命为单一数值的
     * 布袋鬼；其他情况下本体无视它。与 {@link #strike} 一样返回这次受击是否被承受。
     */
    static boolean damage(ServerPlayerEntity owner, ServerPlayerEntity attacker, DamageSource source, float amount) {
        if (BodyDamageRules.fromVanilla(amount) <= 0 || !VitalityService.active(owner)
                || !legalAttacker(owner, attacker) || !GameFunctions.isPlayerPlayingAndAlive(owner)) {
            return false;
        }
        // What BodyDamageService makes of a vanilla hit no weapon rule covers. / 与 BodyDamageService 对没有武器规则涉及的原版受击的处理一致。
        return land(owner, BodyHit.of(owner, source, attacker, GameConstants.DeathReasons.VANILLA_DEATH)
                .on(EVERY_PART, amount)
                .from(source.getPosition())
                .withoutWeapon()
                .build()) != AttackOutcome.VOIDED;
    }

    /** Lands {@code hit} on {@code owner} as one that came through its body. / 让 {@code hit} 作为经由本体而来的一击落在 {@code owner} 身上。 */
    private static AttackOutcome land(ServerPlayerEntity owner, BodyHit hit) {
        UUID id = owner.getUuid();
        STRIKING.merge(id, 1, Integer::sum);
        AttackOutcome outcome;
        try {
            outcome = Attacks.strike(hit,
                    () -> GameFunctions.killPlayer(owner, true, hit.killer(), hit.deathReason()));
        } finally {
            STRIKING.computeIfPresent(id, (key, depth) -> depth > 1 ? depth - 1 : null);
        }
        MagicianPlaybackEntity body = SackGhostRealmService.body(owner);
        if (outcome == AttackOutcome.WOUNDED && body != null) {
            // The ghost feels it where it is; whoever struck hears it here. / 布袋鬼在自己所在处感到受击；攻击者在这里听到。
            body.getWorld().playSound(null, body.getX(), body.getY(), body.getZ(), SoundEvents.ENTITY_PLAYER_HURT,
                    SoundCategory.PLAYERS, 1.0F, 1.0F);
        }
        return outcome;
    }

    /**
     * Who may break the body: anyone but its owner and its own side (a teammate's weapon sees a miss): the killers,
     * and in a Rain-Prayer Village round the other Vengeful Souls. An attacker nobody answers for (a blast whose
     * thrower left) is nobody's teammate.
     * 谁能破坏本体：除主人本人与其一方（队友的武器按未命中处理）之外的任何人；主人的一方即杀手，祈雨村对局中则为其他怨魂。无人
     * 负责的攻击（投掷者已离开的爆炸）不是谁的队友。
     */
    static boolean legalAttacker(ServerPlayerEntity owner, @Nullable ServerPlayerEntity attacker) {
        if (attacker == null) {
            return true;
        }
        if (attacker == owner || attacker.getUuid().equals(owner.getUuid())
                || RainVillageRoundComponent.KEY.get(owner.getWorld()).sameSide(owner, attacker)) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(owner.getWorld());
        return !FactionIds.KILLER.equals(SparkFactionApi.resolveEffectiveFaction(attacker, game));
    }
}
