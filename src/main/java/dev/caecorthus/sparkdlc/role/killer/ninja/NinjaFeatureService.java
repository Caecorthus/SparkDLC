package dev.caecorthus.sparkdlc.role.killer.ninja;

import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.Protections;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.item.ceremonialsword.CeremonialSwordProtectionPolicy;
import dev.caecorthus.sparkdlc.item.rope.RopeShieldPolicy;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.item.ninja.NinjaKnifeBlade;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.attack.api.AttackScope;
import dev.caecorthus.sparkdlc.record.AchievementRecords;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorRules;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.cca.WorldBlackoutComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheSounds;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Bridges Ninja parry, dark-kill bounty, and death cleanup (items and any active Grappling Hook) through public Wathe
 * hooks.
 * 通过 Wathe 公共挂钩桥接忍者格挡、黑暗赏金与死亡清理（物品与任何活动钩爪）。
 */
public final class NinjaFeatureService {
    /** The Ninja's parry as a protection (a shield). Not saved, not on the wire. / 忍者格挡作为一项保护（护盾）。不保存，也不上线路。 */
    public static final Identifier PARRY_PROTECTION = SparkDLC.id("ninja_parry");

    private static boolean registered;

    private NinjaFeatureService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        NinjaShopService.register();
        NinjaSecondSkill.registerLifecycle();
        NinjaGrappleService.register();
        // The Kunai's blade profile (body-health mode); a list entry, no event listener, so nothing moves.
        // 苦无的刀刃配置（部位血量模式）；只是登记一项，不注册事件监听器，因此没有任何东西改变位置。
        NinjaKnifeBlade.register();
        KillPlayer.BEFORE.register(NinjaFeatureService::beforeKill);
        KillPlayer.AFTER.register(NinjaFeatureService::afterKill);
        // Whether each pool wound was dealt by a Ninja in the dark, for a later bleed-out; a wound listener, which only
        // records. / 每处血量池伤口是否由身处黑暗的忍者造成，供之后的流血致死使用；一个只做记录的伤口监听器。
        darkWounds = dev.caecorthus.sparkdlc.health.condition.WoundFacts.register(
                hit -> darkNinja(hit.killer()) ? Boolean.TRUE : null);
    }

    public static void assignForRole(ServerPlayerEntity player, Role role) {
        // A (re)assigned role ends any hook still out, whoever holds the item. / 重新分配职业时结束仍在外的钩爪，无论谁持有。
        NinjaGrappleService.discardHook(player);
        NinjaSecondSkill.assign(player, NinjaRules.isNinja(role));
        WitchPlayerComponent component = WitchPlayerComponent.KEY.get(player);
        if (!NinjaRules.isNinja(role)) {
            component.clearNinjaParryWindow();
            return;
        }
        // 忍者开局先锁住苦无 60 秒，直接按物品类型设置即可覆盖不同的发放顺序。
        player.getItemCooldownManager().set(
                SparkDlcItems.ninjaKnife(),
                NinjaRules.NINJA_KNIFE_INITIAL_COOLDOWN_TICKS
        );
        // 忍者开局同样锁住钩爪 90 秒（所有者 2026-10-07）。/ The Grappling Hook is locked for 90 s at round start too.
        player.getItemCooldownManager().set(
                SparkDlcItems.ninjaGrapplingHook(),
                NinjaRules.GRAPPLING_HOOK_INITIAL_COOLDOWN_TICKS
        );
    }

    /**
     * Registers the Ninja's parry on the body-health pool ({@link #answerHit}). Called once, from
     * {@code SparkDLC#registerProtections}, which decides its place in the order.
     * 把忍者的格挡注册到部位血量池上（{@link #answerHit}）。只由 {@code SparkDLC#registerProtections} 调用一次，由它决定其在
     * 顺序中的位置。
     */
    public static void registerHitShield() {
        Protections.registerShield(PARRY_PROTECTION, NinjaFeatureService::answerHit);
    }

    /**
     * The parry's answer to a hit on the body-health pool: inside its window it takes any hit a distinct player
     * answers for, whatever its size (owner 2026-11-30), and is a barrier, so it answers {@code blocked} (no pierce
     * budget gets through a parry, the AXMC's included: at kill time the parry cancels its one {@code killPlayer},
     * {@code UsecShieldPierce}) once {@link #parry} has ended the window; otherwise {@code pass}. Two weapons get
     * through it, as their kills do. The Ceremonial Sword: the parry is spent and the kill goes on
     * ({@code CeremonialSwordProtectionPolicy.afterProtection} in {@link #beforeKill}), so {@code spent}. The Savior's
     * weapons ({@code SaviorRules.isTerminalKill}): the parry cancels one of the up to ten settlements of
     * {@code SaviorRules.settleKill} and the next one finds it gone, so it is a layer that a pierce gets through,
     * {@code absorbed}.
     * 格挡对部位血量池上一次受击的答复：在窗口内，它接下任何一次由另一名玩家负责的受击，无论大小（所有者 2026-11-30），且是一道
     * 屏障，因此在 {@link #parry} 结束窗口后答复 {@code blocked}（任何穿透额度都穿不过格挡，AXMC 的也不例外：击杀时格挡取消它
     * 唯一的一次 {@code killPlayer}，见 {@code UsecShieldPierce}）；否则答复 {@code pass}。有两种武器能穿过它，与其击杀一致。
     * 仪礼剑：格挡被消耗、击杀继续（{@link #beforeKill} 中的 {@code CeremonialSwordProtectionPolicy.afterProtection}），因此答复
     * {@code spent}。救世主的武器（{@code SaviorRules.isTerminalKill}）：格挡取消 {@code SaviorRules.settleKill} 至多十次结算中的
     * 一次，下一次结算时它已不在，因此它是穿透可以穿过的一层，答复 {@code absorbed}。
     */
    public static ProtectionAnswer answerHit(Attack hit) {
        Identifier deathReason = hit.deathReason();
        if (!parry(hit.victim(), hit.killer(), deathReason)) {
            return ProtectionAnswer.pass();
        }
        if (CeremonialSwordProtectionPolicy.pierces(deathReason)) {
            return ProtectionAnswer.spent();
        }
        return SaviorRules.isTerminalKill(deathReason) ? ProtectionAnswer.absorbed() : ProtectionAnswer.blocked();
    }

    private static @Nullable KillPlayer.KillResult beforeKill(
            ServerPlayerEntity victim,
            @Nullable ServerPlayerEntity killer,
            Identifier deathReason
    ) {
        // One ask per hit: the kill of a hit the parry has already answered is not its business.
        // 每次受击只问一次：格挡已作过答的受击，其击杀与格挡无关。
        if (AttackScope.answered(victim, AttackScope.Stage.SHIELDS) || !parry(victim, killer, deathReason)) {
            return null;
        }
        return CeremonialSwordProtectionPolicy.afterProtection(deathReason);
    }

    /**
     * The parry itself, shared by the kill hook and the hit rule: a Ninja inside the parry window, attacked by a real,
     * distinct player for a reason the parry answers ({@link NinjaRules#shouldParryPlayerKill}), ends the window, hears
     * the parry and sees the action-bar line; the achievement is recorded for a blow the parry really stops (not the
     * Ceremonial Sword's). True when it parried. False, with nothing spent, during the Ninja's Last Escape window and
     * for the rope ("不破盾").
     * 格挡本身，由击杀钩子与受击规则共用：处于格挡窗口内的忍者，被一名真实且非自身的玩家以格挡会应对的死因攻击时
     * （{@link NinjaRules#shouldParryPlayerKill}），结束窗口、听到格挡音效并看到动作栏提示；只有格挡确实挡下的一击（不是仪礼剑的）
     * 才记录成就。格挡时返回 true。忍者处于绝境逃生窗口时以及对绳索（「不破盾」）返回 false，不消耗任何东西。
     */
    private static boolean parry(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier deathReason) {
        if (SparkTraitsApi.isLastEscapeActive(victim)) {
            return false;
        }
        // Current forced/admin/scripted call sites pass no killer; only a real, distinct player killer may be parried.
        // 当前强制、管理和脚本死亡调用不传 killer；格挡只接受真实且非自身的玩家击杀者。
        if (killer == null || !GameFunctions.isPlayerPlayingAndAlive(victim)) {
            return false;
        }
        // Rope seam ("不破盾"): the strangle passes the parry without ending its window. / 绳索接缝（「不破盾」）：勒杀穿过格挡且不结束格挡窗口。
        if (RopeShieldPolicy.passesShields(deathReason)) {
            return false;
        }
        GameWorldComponent gameComponent = GameWorldComponent.KEY.get(victim.getServerWorld());
        WitchPlayerComponent component = WitchPlayerComponent.KEY.get(victim);
        boolean selfKill = victim.getUuid().equals(killer.getUuid());
        if (!NinjaRules.shouldParryPlayerKill(
                NinjaRules.isNinja(gameComponent.getRole(victim)),
                component.isNinjaParryActive(),
                selfKill,
                deathReason
        )) {
            return false;
        }

        component.finishNinjaParryWindow();
        victim.playSoundToPlayer(WatheSounds.ITEM_PSYCHO_ARMOUR, SoundCategory.PLAYERS, 1.0F, 0.8F);
        victim.sendMessage(Text.translatable("message.sparkdlc.skill.ninja_parry.blocked"), true);
        // Achievement record W8, only for a blow the parry really stops (the Ceremonial Sword pierces it and kills).
        // 成就记录 W8，仅在格挡确实挡下时写入（仪礼剑会穿透格挡并照常击杀）。
        if (!CeremonialSwordProtectionPolicy.pierces(deathReason)) {
            AchievementRecords.ninjaParry(victim, killer, deathReason);
        }
        return true;
    }

    private static void afterKill(
            ServerPlayerEntity victim,
            @Nullable ServerPlayerEntity killer,
            Identifier deathReason
    ) {
        removeNinjaWeapons(victim);
        NinjaGrappleService.discardHook(victim);
        if (killer == null || victim.getUuid().equals(killer.getUuid())) {
            return;
        }

        if (!darkKill(victim, killer, deathReason)) {
            return;
        }

        PlayerShopComponent.KEY.get(killer).addToBalance(NinjaRules.DARK_KILL_BOUNTY);
        killer.sendMessage(Text.translatable(
                "message.sparkdlc.ninja.bounty",
                NinjaRules.DARK_KILL_BOUNTY
        ), true);
    }

    /** Whether each pool wound was dealt by a Ninja in the dark ({@link #darkNinja}). / 每处血量池伤口是否由身处黑暗的忍者造成。 */
    private static dev.caecorthus.sparkdlc.health.condition.WoundFacts<Boolean> darkWounds;

    /**
     * Whether a kill earns the dark-kill bounty, judged at its attack: for a death at once, the killer is a Ninja in
     * the dark now; for a death that came later than its attack (a bleed-out), the killer was one when the wound was
     * dealt.
     * 一次击杀是否获得黑暗赏金，按其攻击时评判：当场死亡时，击杀者此刻是身处黑暗的忍者；晚于其攻击的死亡（流血致死）时，击杀者在
     * 伤口落下时是。
     */
    private static boolean darkKill(ServerPlayerEntity victim, ServerPlayerEntity killer, Identifier deathReason) {
        var cause = dev.caecorthus.sparkdlc.attack.api.DeathCause.of(victim, deathReason);
        if (!cause.ofCondition()) {
            return darkNinja(killer);
        }
        var wounds = darkWounds;
        return wounds != null && Boolean.TRUE.equals(wounds.atAttack(victim, cause));
    }

    /** Whether {@code player} is a Ninja standing in the dark now. / {@code player} 此刻是否是身处黑暗的忍者。 */
    private static boolean darkNinja(@Nullable ServerPlayerEntity player) {
        if (player == null) {
            return false;
        }
        GameWorldComponent gameComponent = GameWorldComponent.KEY.get(player.getServerWorld());
        if (!NinjaRules.isNinja(gameComponent.getRole(player))) {
            return false;
        }
        int rawBrightness = player.getServerWorld().getBaseLightLevel(player.getBlockPos(), 0);
        boolean blackoutActive = WorldBlackoutComponent.KEY.get(player.getServerWorld()).isBlackoutActive();
        return NinjaRules.isDarkKillLocation(rawBrightness, blackoutActive);
    }

    private static void removeNinjaWeapons(ServerPlayerEntity player) {
        boolean changed = false;
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            if (stack.isOf(SparkDlcItems.ninjaKnife()) || stack.isOf(SparkDlcItems.ninjaShuriken())
                    || stack.isOf(SparkDlcItems.ninjaGrapplingHook())) {
                player.getInventory().setStack(slot, ItemStack.EMPTY);
                changed = true;
            }
        }
        // The personal 2x2 crafting grid is player-owned; external container slots remain untouched.
        // 个人 2x2 合成格属于玩家；外部容器槽位保持不变。
        var personalCraftingInput = player.playerScreenHandler.getCraftingInput();
        for (int slot = 0; slot < personalCraftingInput.size(); slot++) {
            ItemStack stack = personalCraftingInput.getStack(slot);
            if (stack.isOf(SparkDlcItems.ninjaKnife()) || stack.isOf(SparkDlcItems.ninjaShuriken())
                    || stack.isOf(SparkDlcItems.ninjaGrapplingHook())) {
                personalCraftingInput.setStack(slot, ItemStack.EMPTY);
                changed = true;
            }
        }
        ItemStack cursorStack = player.currentScreenHandler.getCursorStack();
        if (cursorStack.isOf(SparkDlcItems.ninjaKnife())
                || cursorStack.isOf(SparkDlcItems.ninjaShuriken())
                || cursorStack.isOf(SparkDlcItems.ninjaGrapplingHook())) {
            player.currentScreenHandler.setCursorStack(ItemStack.EMPTY);
            changed = true;
        }
        if (changed) {
            player.getInventory().markDirty();
        }
    }
}
