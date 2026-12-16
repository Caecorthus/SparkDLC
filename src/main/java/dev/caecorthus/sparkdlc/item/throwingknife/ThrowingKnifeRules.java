/*
 * Derived from StarRailExpress ThrowingKnife and ModPacketsReciever at commit
 * 398b503c46e278a11b310343c47264121cebacea (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.item.throwingknife;

import dev.caecorthus.sparkdlc.item.blade.BladeRules;
import dev.caecorthus.sparkdlc.role.civilian.saint.SaintPlayerState;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.RoundParticipants;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;

/**
 * The Throwing Knife's throw: its numbers and its one "may throw" rule, both sides (the client asks it before it lets
 * the drop key through, the server before every throw). Only the drop key throws (owner 2026-12-11); the use key is
 * the Wathe knife's ({@code ThrowingKnifeItem}). The rule reads the stack, the round state, the trait weapon lock and
 * the Hellfire's hold on the knife, never the holder's role (items are never bound to a role, owner 2026-12-01).
 * 飞刀投掷的数值与唯一的“能否投掷”规则，两端通用（客户端在放行丢弃键之前询问，服务端在每次投掷之前询问）。只有丢弃键投掷
 * （所有者 2026-12-11）；使用键是 Wathe 小刀的（{@code ThrowingKnifeItem}）。规则只读取物品、
 * 对局状态、词条武器锁与业火对飞刀的锁定，从不读取持有者的职业（物品永远不绑定角色，所有者 2026-12-01）。
 */
public final class ThrowingKnifeRules {
    /** StarRailExpress {@code shootFromRotation(..., 1.3f, 1.0f)}. / StarRailExpress 的出手速度与散布。 */
    public static final float SPEED = 1.3F;
    public static final float DIVERGENCE = 1.0F;
    /**
     * Health mode: what a thrown knife lands on the part its flight enters, 1.5 times a Wathe knife stab
     * ({@link BladeRules#KNIFE_STAB_DAMAGE}, owner 2026-12-11: "伤害是正常匕首 x1.5"); 8.5 (the shuriken's) before.
     * Classic mode kills outright. A stab with the knife in hand is a Wathe knife stab ({@code WatheKnife.PROFILE}).
     * 血量模式：投出的飞刀对其飞行轨迹进入的部位造成的伤害，为 Wathe 小刀刺击（{@link BladeRules#KNIFE_STAB_DAMAGE}）的 1.5 倍
     * （所有者 2026-12-11：“伤害是正常匕首 x1.5”）；此前为 8.5（与手里剑相同）。原模式直接击杀。手持飞刀刺击即 Wathe 小刀的刺击
     * （{@code WatheKnife.PROFILE}）。
     */
    public static final float THROW_DAMAGE_MULTIPLIER = 1.5F;
    public static final float DAMAGE = BladeRules.KNIFE_STAB_DAMAGE * THROW_DAMAGE_MULTIPLIER;
    /** A knife in the air or in a wall is gone after 8 s, as in StarRailExpress. / 飞行中或插在墙上的飞刀 8 秒后消失，与 StarRailExpress 一致。 */
    public static final int LIFETIME_TICKS = 8 * 20;

    /**
     * Who may throw: alive, connected, playing, survival or adventure, in an ACTIVE round, not an active Wraith. No
     * role gate. / 谁能投掷：存活、在线、在局、生存或冒险模式、ACTIVE 对局、非激活冤魂。不检查职业。
     */
    public static final RoundParticipants.Profile THROWER = RoundParticipants.LIVING_SURVIVOR.then(
            RoundParticipants.Gate.STATUS_ACTIVE, RoundParticipants.Gate.NOT_ACTIVE_WRAITH);

    private ThrowingKnifeRules() {
    }

    public static boolean isKnife(ItemStack stack) {
        return stack != null && stack.getItem() instanceof ThrowingKnifeItem;
    }

    /**
     * Both sides: {@code player} may throw {@code stack} now (a knife, the thrower profile, no trait weapon lock, not
     * held by Hellfire).
     * 两端：{@code player} 此刻能否投出 {@code stack}（是飞刀、满足投掷者档案、无词条武器锁、未被业火锁住）。
     */
    public static boolean mayThrow(PlayerEntity player, ItemStack stack) {
        return isKnife(stack) && THROWER.test(player) && !SparkTraitsApi.blocksWeaponAction(player, stack)
                && !heldByHellfire(player, stack);
    }

    /**
     * Hellfire locks what its bearer carries by keeping every item on cooldown, and a throw, being no use, never asks
     * the cooldown. So the knife stays in the hand while its holder burns and the knife is cooling down (owner
     * 2026-12-16: "迪奥击杀圣徒后不应该能丢出飞刀"); whoever burns, a status of the holder and no role. The knife's own
     * stab or stance cooldown alone never stops a throw, and a knife an admin took off cooldown during the Hellfire
     * ({@code /sparkdlc clearCooldown}, which the Hellfire then leaves alone) is thrown again.
     * 业火通过让携带的每件物品保持冷却来锁住承受者，而投掷不是“使用”，从不询问冷却。因此持有者正被业火灼烧且飞刀在冷却中时，
     * 飞刀留在手里（所有者 2026-12-16：“迪奥击杀圣徒后不应该能丢出飞刀”）；谁被灼烧都一样，这是持有者身上的状态，与职业无关。
     * 仅有飞刀自身的刺击或架势冷却绝不阻止投掷；业火期间被管理员清除冷却的飞刀（{@code /sparkdlc clearCooldown}，此后业火不再
     * 覆盖它）可以再次投出。
     */
    private static boolean heldByHellfire(PlayerEntity player, ItemStack stack) {
        return SaintPlayerState.isBurning(player) && player.getItemCooldownManager().isCoolingDown(stack.getItem());
    }
}
