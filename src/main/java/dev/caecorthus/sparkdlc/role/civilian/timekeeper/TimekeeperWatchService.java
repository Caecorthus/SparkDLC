package dev.caecorthus.sparkdlc.role.civilian.timekeeper;

import dev.caecorthus.sparkdlc.SparkDlcDataComponents;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.replay.role.RoleKitReplayFormatters;
import dev.caecorthus.sparkdlc.cooldown.api.ForcedCooldowns;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.caecorthus.sparkdlc.role.civilian.demonhunter.DemonHunterSniffPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartyAnimalSkillComponent;
import dev.caecorthus.sparkdlc.role.neutral.vulture.VultureSuperCursePlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.noisemaker.NoisemakerGlowUserComponent;
import dev.caecorthus.sparkdlc.role.civilian.professor.ProfessorSerumUserComponent;
import dev.caecorthus.sparkdlc.role.civilian.reporter.ReporterCommunicationComponent;
import dev.caecorthus.sparkdlc.role.civilian.spiritualist.SpiritPossessionPlayerComponent;
import dev.caecorthus.sparkdlc.role.neutral.taotie.TaotieHeadPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerService;
import dev.caecorthus.sparkdlc.role.civilian.athlete.AthleteComponent;
import dev.caecorthus.sparkdlc.role.civilian.noa.NoaComponent;
import dev.caecorthus.sparkdlc.role.civilian.planner.PlannerComponent;
import dev.caecorthus.sparkdlc.mixin.cooldown.ItemCooldownManagerAccessor;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.minecraft.entity.player.ItemCooldownManager;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.text.Style;
import net.minecraft.text.TextColor;
import net.minecraft.server.world.ServerWorld;
import org.agmas.noellesroles.AbilityPlayerComponent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.assassin.AssassinPlayerComponent;
import org.agmas.noellesroles.taotie.TaotiePlayerComponent;

import java.util.ArrayList;
import java.util.List;

/**
 * 计时员怀表的服务端逻辑。
 *
 * <p>所有权限、金币和冷却判断都在这里完成。客户端只负责发送模式切换包，
 * 因此即使客户端伪造模式序号，也无法绕过存活、金币或怀表自身冷却验证。</p>
 *
 * <p>Owner 2026-11-30: use never reads the role. Whoever holds the watch can switch its mode and use it; the coin
 * cost, the two cooldowns ({@link TimekeeperWatchComponent}, a component every player has) and the target rule are
 * unchanged. The death reward below is the Timekeeper's own economy and stays with the role.
 * owner 2026-11-30：使用从不读取身份。谁持有怀表谁就能切换模式并使用；金币花费、两个冷却（{@link TimekeeperWatchComponent}，
 * 每名玩家都有的组件）与目标规则不变。下方的死亡奖励是计时员自己的经济，仍只属于该身份。</p>
 */
public final class TimekeeperWatchService {
    private static boolean registered;

    private TimekeeperWatchService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // Wathe 的 AFTER 事件只在死亡实际完成后触发，正好对应“变为非存活玩家”。
        KillPlayer.AFTER.register((victim, killer, deathReason) -> rewardAliveTimekeepers(victim));
    }

    public static void switchMode(ServerPlayerEntity player, int modeOrdinal) {
        if (!isUsableHolder(player)) {
            return;
        }

        ItemStack stack = player.getMainHandStack();
        if (!stack.isOf(SparkDlcItems.dyingWatch())) {
            return;
        }

        TimekeeperWatchMode mode = TimekeeperWatchMode.fromOrdinal(modeOrdinal);
        setMode(stack, mode);
        sendActionbar(player, Text.translatable("message.sparkdlc.dying_watch.mode_changed", mode.text()));
    }

    public static boolean tryUse(net.minecraft.entity.player.PlayerEntity user, ItemStack stack, TimekeeperWatchMode mode) {
        if (!(user instanceof ServerPlayerEntity player)
                || !isUsableHolder(player)
                || !stack.isOf(SparkDlcItems.dyingWatch())) {
            return false;
        }

        TimekeeperWatchComponent watch = TimekeeperWatchComponent.KEY.get(player);
        boolean itemRefresh = mode == TimekeeperWatchMode.ITEM_REFRESH;
        if (watch.isOnCooldown(itemRefresh)) {
            int ticks = itemRefresh
                    ? watch.getItemRefreshCooldownTicks()
                    : watch.getAbilityRefreshCooldownTicks();
            sendActionbar(player, Text.translatable(
                    "message.sparkdlc.dying_watch.cooldown",
                    (ticks + 19) / 20
            ));
            return false;
        }

        int cost = itemRefresh
                ? TimekeeperConstants.ITEM_REFRESH_COST_COINS
                : TimekeeperConstants.ABILITY_REFRESH_COST_COINS;
        PlayerShopComponent shop = PlayerShopComponent.KEY.get(player);
        if (shop.getBalance() < cost) {
            sendActionbar(player, Text.translatable("message.sparkdlc.dying_watch.not_enough_money", cost));
            return false;
        }

        if (itemRefresh) {
            // 物品刷新也作用于怀表使用者自己；怀表自身的 40 秒计时由独立组件维护，不会被这里误清除。
            clearItemCooldowns(player);
        }

        refreshAndNotifyOthers(player, itemRefresh);

        shop.addToBalance(-cost);
        watch.startCooldown(itemRefresh);
        sendActionbar(player, Text.translatable("message.sparkdlc.dying_watch.used", cost));
        if (player.getServerWorld() instanceof ServerWorld serverWorld) {
            net.minecraft.nbt.NbtCompound extra = new net.minecraft.nbt.NbtCompound();
            extra.putString("mode", itemRefresh ? "item_refresh" : "ability_refresh");
            GameRecordManager.recordGlobalEvent(
                    serverWorld,
                    RoleKitReplayFormatters.TIMEKEEPER_WATCH_USED,
                    player,
                    extra
            );
        }
        return true;
    }

    /**
     * A running round and a living participant; the holder's role (and the Coroner's disguise) is never read
     * (owner 2026-11-30: use never reads the role).
     * 对局进行中且为存活的参与者；从不读取持有者的身份（也不读取验尸官的伪装）（owner 2026-11-30：使用从不读取身份）。
     */
    private static boolean isUsableHolder(ServerPlayerEntity player) {
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getServerWorld());
        return game.isRunning()
                && GameFunctions.isPlayerPlayingAndAlive(player);
    }

    private static void setMode(ItemStack stack, TimekeeperWatchMode mode) {
        stack.set(SparkDlcDataComponents.TIMEKEEPER_WATCH_MODE, mode.ordinal());
    }

    /**
     * The holder gets the receipt. Everyone else in this world hears either their refresh or an anonymous notice,
     * including the dead. / 使用者收到扣费提示。同一世界的其他玩家（含死者）只收到自己的刷新提示或匿名公告之一。
     */
    private static void refreshAndNotifyOthers(ServerPlayerEntity holder, boolean itemRefresh) {
        GameWorldComponent game = GameWorldComponent.KEY.get(holder.getServerWorld());
        boolean reverse = SparkTraitsApi.hasActiveTrait(holder, TraitIds.IMPOSTOR);
        Text announcement = Text.translatable(itemRefresh
                ? "message.sparkdlc.dying_watch.item_announced"
                : "message.sparkdlc.dying_watch.ability_announced");

        for (ServerPlayerEntity target : holder.getServerWorld().getPlayers()) {
            if (target.getUuid().equals(holder.getUuid())) {
                continue;
            }
            if (!receivesRefresh(game, target, reverse)) {
                sendActionbar(target, announcement);
            } else if (itemRefresh) {
                clearItemCooldowns(target);
                sendActionbar(target, Text.translatable("message.sparkdlc.dying_watch.item_refreshed"));
            } else {
                clearAbilityCooldowns(target);
                sendActionbar(target, Text.translatable("message.sparkdlc.dying_watch.ability_refreshed"));
            }
        }
    }

    /**
     * Impostor reverses the usual civilian targets to non-Conscience killers and other Impostors.
     * 普通计时员刷新有效好人；如果计时员拥有 impostor，则目标反转为非善良杀手和其它 impostor 好人。
     */
    private static boolean receivesRefresh(GameWorldComponent game, ServerPlayerEntity target, boolean reverse) {
        if (!GameFunctions.isPlayerPlayingAndAlive(target)) {
            return false;
        }
        Role role = game.getRole(target);
        return role != null && (reverse ? isReverseTarget(role, target) : isNormalTarget(role, target));
    }

    /**
     * Normal-mode target: original civilians and Conscience killers are refreshed, Impostor civilians are not.
     * Kept apart from the general effective-side queries so the priority other roles rely on stays untouched.
     * 计时员普通模式的目标判断：原始好人和善良杀手可以被刷新，内鬼好人不能被刷新。
     * 该规则独立于通用“有效阵营”判断，避免改动其它职业已经依赖的优先级。
     */
    private static boolean isNormalTarget(Role role, ServerPlayerEntity target) {
        return !SparkTraitsApi.hasActiveTrait(target, TraitIds.IMPOSTOR)
                && (role.isInnocent() || SparkTraitsApi.hasActiveTrait(target, TraitIds.CONSCIENCE));
    }

    /** Reversed targets of a Timekeeper who holds Impostor: killers without Conscience and the other Impostor civilians.
     *  计时员拥有 impostor 时的反转目标：非善良杀手和其它内鬼好人。 */
    private static boolean isReverseTarget(Role role, ServerPlayerEntity target) {
        return !SparkTraitsApi.hasActiveTrait(target, TraitIds.CONSCIENCE)
                && (role.canUseKiller() || SparkTraitsApi.hasActiveTrait(target, TraitIds.IMPOSTOR));
    }

    private static void clearItemCooldowns(ServerPlayerEntity player) {
        ItemCooldownManager cooldownManager = player.getItemCooldownManager();
        List<Item> coolingItems = new ArrayList<>(
                ((ItemCooldownManagerAccessor) (Object) cooldownManager).sparkdlc$getEntries().keySet()
        );
        for (Item item : coolingItems) {
            // Serves the user and every target. Natural cooldowns (including owner timers released by remove hooks)
            // clear; penalties forced through {@code ForcedCooldowns} keep running.
            // 同时用于使用者自己与所有目标。清除自然冷却（含 remove 钩子释放的所属功能计时）；经 {@code ForcedCooldowns}
            // 强制施加的惩罚继续生效。
            ForcedCooldowns.clearItemKeepingForced(player, item);
        }
    }

    private static void clearAbilityCooldowns(ServerPlayerEntity player) {
        // Spark 版 NoellesRoles 的绝大多数主动技能共用这个组件。
        AbilityPlayerComponent.KEY.get(player).setCooldown(0);
        // 刺客和饕餮有独立于通用组件的技能冷却，必须额外清除。
        AssassinPlayerComponent.KEY.get(player).setCooldown(0);
        TaotiePlayerComponent.KEY.get(player).setSwallowCooldown(0);

        // 以下是职业套件自己增加的专属技能冷却，只清倒计时，不清追踪/标记等业务状态。
        NoisemakerGlowUserComponent.KEY.get(player).setCooldownTicks(0);
        ProfessorSerumUserComponent.KEY.get(player).setCooldownTicks(0);
        ReporterCommunicationComponent.KEY.get(player).setCooldownTicks(0);
        DemonHunterSniffPlayerComponent.KEY.get(player).clearSniffCooldown();
        VultureSuperCursePlayerComponent.KEY.get(player).clearCooldown();
        PartyAnimalSkillComponent.KEY.get(player).clearCooldown();
        TaotieHeadPlayerComponent.KEY.get(player).setCooldownTicks(0);
        SpiritPossessionPlayerComponent.KEY.get(player).setCooldownTicks(0);

        // Civilian skills that keep a bare ready tick in their own component and run no window of their own: setting
        // it to 0 makes the skill ready now (the opening cooldown included), like the counters above. Their
        // forced-cooldown stores (cooldown.provider.RoleForcedCooldowns) only ever move the tick later, so they cannot
        // serve a refresh. / 在自身组件里只保存就绪刻、且没有自身持续窗口的好人技能：置 0 即立刻就绪（含开局冷却），与上面的
        // 计数一致。它们的强制冷却存储（cooldown.provider.RoleForcedCooldowns）只会把就绪刻推后，无法用于刷新。
        PlannerComponent.KEY.get(player).setSkillReadyTick(0L);
        AthleteComponent.KEY.get(player).setDashReadyTick(0L);
        NoaComponent.KEY.get(player).setPaintReadyTick(0L);
        // The Conductor's door control (2026-12-09); a control already running is world state and keeps running.
        // 列车长的车门控制（2026-12-09）；已经在进行的控制是世界状态，照常跑完。
        dev.caecorthus.sparkdlc.role.civilian.conductor.ConductorComponent.KEY.get(player).setReadyTick(0L);
    }

    private static void rewardAliveTimekeepers(ServerPlayerEntity victim) {
        GameWorldComponent game = GameWorldComponent.KEY.get(victim.getServerWorld());
        for (ServerPlayerEntity player : victim.getServerWorld().getPlayers()) {
            if (player.getUuid().equals(victim.getUuid())
                    || !GameFunctions.isPlayerPlayingAndAlive(player)
                    || (!game.isRole(player, Noellesroles.TIMEKEEPER)
                    && !CoronerService.hasTimekeeperDisguise(player))) {
                continue;
            }
            PlayerShopComponent.KEY.get(player).addToBalance(TimekeeperConstants.DEATH_REWARD_COINS);
        }
    }

    public static void sendActionbar(ServerPlayerEntity player, Text text) {
        player.sendMessage(text.copy().setStyle(Style.EMPTY.withColor(TextColor.fromRgb(TimekeeperConstants.ROLE_COLOR))), true);
    }
}
