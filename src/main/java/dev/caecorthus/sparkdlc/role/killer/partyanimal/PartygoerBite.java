package dev.caecorthus.sparkdlc.role.killer.partyanimal;

import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * One bite of a Partygoer's meal ({@code PartygoerBrain.tickEat}), every {@link PartyAnimalRules#EAT_TICKS_PER_LAYER}
 * ticks. Each bite but the last is one attack of the attack core ({@code Attacks.strike}). Without the body-health pool
 * every bite is Wathe's kill of the prey: an unforced one that a shield layer stops (one layer per bite), and the last
 * bite of the meal a forced one, which is no attack. Where the pool covers the prey (owner,
 * 2026-11-30) a bite that is not the last is a hit of {@link PartyAnimalRules#BITE_DAMAGE} on the whole body, shared
 * by each part's maximum, through armour, from the Partygoer: a shield takes the whole bite as one layer, exactly as
 * it stopped the kill, a bite that finds none wounds, and Wathe's unforced kill of the bite runs only if that leaves
 * the pool lethal. The last bite stays the forced kill on the pool too. The bite's killer is the caller's (credited
 * to the summoner or nobody, {@code PartygoerBrain}), and the kill is the old call with it, so every kill hook sees
 * what it saw. The Partygoer kicking its Taotie to death ({@code PartygoerTaotieService.kickToDeath}) is no bite and
 * stays a forced kill.
 * 派对客一顿饭中的一口（{@code PartygoerBrain.tickEat}），每 {@link PartyAnimalRules#EAT_TICKS_PER_LAYER} 刻一口。除最后一口外，
 * 每一口都是攻击核心的一次攻击（{@code Attacks.strike}）。没有部位血量池时，每一口都是 Wathe 对猎物的击杀：非强制的一口会被一层
 * 护盾挡下（每口一层），一顿饭的最后一口是强制击杀，它不是攻击。血量池覆盖
 * 猎物时（所有者，2026-11-30），非最后一口是一次对全身、按各部位上限分担、经护甲、来自派对客的 {@link PartyAnimalRules#BITE_DAMAGE}
 * 受击：护盾与挡下击杀时一样把整口作为一层接下，遇不到护盾的一口造成伤势，只有血量池因此致死才执行这一口的 Wathe 非强制击杀。
 * 在血量池上，最后一口仍是强制击杀。这一口的凶手由调用方给出（记给召唤者或无人，{@code PartygoerBrain}），击杀就是带着它的原有
 * 调用，因此每个击杀钩子看到的都与以往相同。派对客把饕餮踢死（{@code PartygoerTaotieService.kickToDeath}）不是一口，仍为强制
 * 击杀。
 */
public final class PartygoerBite {
    private static final Set<BodyPart> WHOLE_BODY = Collections.unmodifiableSet(EnumSet.allOf(BodyPart.class));

    private PartygoerBite() {
    }

    /**
     * Bites {@code prey}, carried by {@code body}; {@code killer} answers for the bite (null: nobody) and
     * {@code finalBite} is the last bite of the meal. See the class comment.
     * {@code body} 扛着的 {@code prey} 被咬一口；{@code killer} 为这一口负责（null：无人），{@code finalBite} 表示这是一顿饭的
     * 最后一口。见类注释。
     */
    public static void bite(LivingEntity body, ServerPlayerEntity prey, @Nullable ServerPlayerEntity killer,
                            boolean finalBite) {
        if (finalBite) {
            // The last bite is no attack: the meal's end forces the death, in both modes (Wathe's force flag).
            // 最后一口不是攻击：一顿饭的结束强制死亡，两种模式一致（Wathe 的强制标记）。
            GameFunctions.killPlayer(prey, false, killer, PartyAnimalRules.DEATH_REASON_EATEN, true);
            return;
        }
        // Every other bite is one attack (2026-12-03): Wathe's unforced kill in classic mode, which a shield layer stops;
        // the hit of the class comment on the pool. It owes nothing for a kill.
        // 其余每一口都是一次攻击（2026-12-03）：原模式下为 Wathe 的非强制击杀，会被一层护盾挡下；血量池上为类注释所述的受击。
        // 它不为击杀欠下任何东西。
        ServerWorld world = prey.getServerWorld();
        Attacks.strike(BodyHit
                .of(prey, world.getDamageSources().mobAttack(body), killer, PartyAnimalRules.DEATH_REASON_EATEN)
                .on(WHOLE_BODY, PartyAnimalRules.BITE_DAMAGE)
                .from(body.getEyePos())
                .onLanding(() -> world.sendEntityDamage(prey, world.getDamageSources().generic()))
                .build(), () -> GameFunctions.killPlayer(prey, false, killer, PartyAnimalRules.DEATH_REASON_EATEN,
                false));
    }
}
