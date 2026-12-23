package dev.caecorthus.sparkdlc.client.skill;

import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.client.hooks.AbilityKeyBridge;
import dev.caecorthus.sparkdlc.client.render.WraithClientState;
import dev.caecorthus.sparkdlc.client.role.civilian.athlete.AthleteDashClient;
import dev.caecorthus.sparkdlc.client.role.civilian.barbarian.BarbarianClientModule;
import dev.caecorthus.sparkdlc.client.role.civilian.blind.kit.BlindKitClientWiring;
import dev.caecorthus.sparkdlc.client.role.civilian.conductor.ConductorClientModule;
import dev.caecorthus.sparkdlc.client.role.civilian.decreemage.DecreeMageClientModule;
import dev.caecorthus.sparkdlc.client.role.civilian.discoverer.DiscovererClientModule;
import dev.caecorthus.sparkdlc.client.role.civilian.emma.EmmaClientModule;
import dev.caecorthus.sparkdlc.client.role.civilian.hanna.HannaClient;
import dev.caecorthus.sparkdlc.client.role.civilian.jotaro.JotaroClientModule;
import dev.caecorthus.sparkdlc.client.role.civilian.judge.JudgeClientModule;
import dev.caecorthus.sparkdlc.client.role.civilian.junker.JunkerClientModule;
import dev.caecorthus.sparkdlc.client.role.civilian.knight.KnightDuelClient;
import dev.caecorthus.sparkdlc.client.role.civilian.maidsakuya.MaidSakuyaClientModule;
import dev.caecorthus.sparkdlc.client.role.civilian.medium.MediumClientModule;
import dev.caecorthus.sparkdlc.client.role.civilian.medium.MediumVoteClient;
import dev.caecorthus.sparkdlc.client.role.civilian.noa.NoaPaintClient;
import dev.caecorthus.sparkdlc.client.role.civilian.planner.PlannerClient;
import dev.caecorthus.sparkdlc.client.role.civilian.priest.PriestClientModule;
import dev.caecorthus.sparkdlc.client.role.civilian.prophet.ProphetClientModule;
import dev.caecorthus.sparkdlc.client.role.civilian.savior.SaviorClient;
import dev.caecorthus.sparkdlc.client.role.civilian.sherry.SherryClient;
import dev.caecorthus.sparkdlc.client.role.civilian.tomatohead.TomatoHeadClientModule;
import dev.caecorthus.sparkdlc.client.role.civilian.xiake.XiaKeClient;
import dev.caecorthus.sparkdlc.client.role.jiahao.sniper.SniperClientModule;
import dev.caecorthus.sparkdlc.client.role.jiahao.sphinxhao.SphinxHaoClient;
import dev.caecorthus.sparkdlc.client.role.killer.commander.CommanderClient;
import dev.caecorthus.sparkdlc.client.role.killer.dio.DioClientModule;
import dev.caecorthus.sparkdlc.client.role.killer.dominator.DominatorClientModule;
import dev.caecorthus.sparkdlc.client.role.killer.hiro.HiroClientModule;
import dev.caecorthus.sparkdlc.client.role.killer.magician.MagicianKeyRepeatGuard;
import dev.caecorthus.sparkdlc.client.role.killer.natsume.NatsumeClientModule;
import dev.caecorthus.sparkdlc.client.role.killer.saboteur.SaboteurClientAbilityRules;
import dev.caecorthus.sparkdlc.client.role.killer.sackghost.SackGhostClientModule;
import dev.caecorthus.sparkdlc.client.role.killer.specter.SpecterClientModule;
import dev.caecorthus.sparkdlc.client.role.neutral.criminalreasoner.CriminalReasonerClientModule;
import dev.caecorthus.sparkdlc.client.role.neutral.dualfaced.DualFacedClient;
import dev.caecorthus.sparkdlc.client.role.neutral.ferryman.FerrymanClient;
import dev.caecorthus.sparkdlc.client.role.neutral.fiend.FiendDashClient;
import dev.caecorthus.sparkdlc.client.role.neutral.koko.KokoClient;
import dev.caecorthus.sparkdlc.client.role.neutral.rivalblades.RivalBladesSkillKeys;
import dev.caecorthus.sparkdlc.client.role.neutral.stowaway.StowawaySkillsClient;
import dev.caecorthus.sparkdlc.client.role.witch.curser.CurserClientHooks;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesRoleIds;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.net.UseWitchSkillC2SPacket;
import dev.caecorthus.sparkdlc.role.civilian.guardianangel.UseGuardianAngelSkillC2SPacket;
import dev.caecorthus.sparkdlc.role.civilian.orthopedist.UseOrthopedistSkillC2SPacket;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorRules;
import dev.caecorthus.sparkdlc.role.civilian.xiake.XiaKe;
import dev.caecorthus.sparkdlc.role.killer.commander.CommanderRole;
import dev.caecorthus.sparkdlc.role.killer.magician.UseMagicianAbilityC2SPacket;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeRules;
import dev.caecorthus.sparkdlc.role.killer.saboteur.UseSaboteurSkillC2SPacket;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterRules;
import dev.caecorthus.sparkdlc.role.killer.witchmaiden.WitchMaidenRules;
import dev.caecorthus.sparkdlc.role.neutral.fiend.FiendParticipation;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.function.Consumer;

import static java.util.Map.entry;

/**
 * Routes NoellesRoles' shared Role Skill 1 key. The first owner consumes the press even if its action is blocked.
 * 分发 NoellesRoles 的共享职业技能 1 键。第一个认领者消耗这次按下，即使其动作被拦截也不再向下分发。
 */
public final class PrimaryAbilityController {
    private static final Map<Identifier, Consumer<MinecraftClient>> RAW_ACTIONS = rawActions();

    private PrimaryAbilityController() {
    }

    /**
     * On confirmed servers, observe releases every tick but consume at most one queued press, only when connected.
     * 在已确认的服务器上每刻观察松键，仅在已连接时从队列中取出至多一次按下。
     */
    public static void tick(MinecraftClient client) {
        MagicianKeyRepeatGuard.observe(AbilityKeyBridge.isHeld());
        if (client.player == null || client.getNetworkHandler() == null || !AbilityKeyBridge.wasPressed()) {
            return;
        }
        Consumer<MinecraftClient> action = actionForPress(client);
        if (action != null) {
            action.accept(client);
        }
    }

    private static @Nullable Consumer<MinecraftClient> actionForPress(MinecraftClient client) {
        Role role = GameWorldComponent.KEY.get(client.player.getWorld()).getRole(client.player);
        if (MediumVoteClient.ownsAbilityKey(client)) {
            // Ahead of every role branch: during a live Medium vote window (a 通灵 question or 幽灵的加护) a
            // dead round member's press opens that window's vote screen, whatever role they held (the dead
            // have no other use for the key). The server re-checks every vote.
            // 位于所有职业分支之前：通灵师投票窗口（通灵提问或幽灵的加护）进行期间，本局死者的按下打开该窗口的
            // 投票界面，无论其原职业为何（死者的技能键别无他用）。每一票都由服务端重新校验。
            return MediumVoteClient::onAbilityKey;
        }
        if (KnightDuelClient.ownsAbilityKey(client.player, role)) {
            // Before role skills: either duelist's press does nothing (any role, owner 2026-10-30; the server also
            // drops their G-skill payloads), and a Knight's press opens the duel target panel.
            // 职业技能之前判定：任一决斗者的按下无效（任何职业，所有者 2026-10-30；服务端也会丢弃其 G 键技能包），
            // 骑士的按下打开决斗目标面板。
            return KnightDuelClient::onAbilityKey;
        }
        if (RivalBladesSkillKeys.ownsAbilityKey(client.player)) {
            // By the duel row, not the role: a duellist dodges, a winner (a Killer now included) uses 「角争」.
            // 按决斗行而非职业：决斗者闪避，胜者（包括已成为杀手者）使用「角争」。
            return c -> RivalBladesSkillKeys.onAbilityKey(c.player);
        }

        Consumer<MinecraftClient> action = actionForRole(client, role);
        if (action != null) {
            return action;
        }
        if (!WitchMaidenRules.isWitchMaiden(role) && WitchPlayerComponent.KEY.get(client.player).hasSkill()) {
            return PrimaryAbilityController::useWitchSkill;
        }
        return null;
    }

    /**
     * An exact binding consumes the press, even when its action sends nothing. Roles which may yield the key
     * to a witch skill stay out of the table. Only the Orthopedist accepts an acting Black Raven; neither has
     * a raw binding. Dual-Faced ownership covers two forms and stays with the role.
     * 真实职业绑定认领按键后，即使没有发包也不会继续分发。可能让出按键给魔女技能的职业不入表。
     * 只有骨科大夫接受黑羽鸦的扮演身份，两者都不在表内。双面人有两种形态可用此键，由职业自身判定。
     */
    private static @Nullable Consumer<MinecraftClient> actionForRole(MinecraftClient client, @Nullable Role role) {
        Consumer<MinecraftClient> action = role == null ? null : RAW_ACTIONS.get(role.identifier());
        if (action != null) {
            return action;
        }
        if (DualFacedClient.ownsKey(role)) {
            return ignored -> DualFacedClient.press();
        }
        if (ProphetClientModule.ownsAbilityKey(client.player, role)) {
            // Prophecy opens its own session instead of sending the generic skill packet.
            // 预言打开自有会话，而不是发送通用技能包。
            return ProphetClientModule::requestProphecy;
        }
        if (GameWorldComponent.KEY.get(client.player.getWorld())
                .isRole(client.player, SparkDlcRoles.orthopedist())) {
            // Widened by the Black Raven acting overlay; getRole stays raw. / 黑羽鸦扮演覆盖层会放宽此判定；getRole 仍为真实身份。
            return PrimaryAbilityController::useOrthopedistSkill;
        }
        if (FiendParticipation.isMomentFiend(client.player)) {
            // Real role plus the synced moment owner; Dash exists only during the moment. The server decides use.
            // 真实职业加同步的时刻拥有者；疾驰只在时刻中存在，是否生效由服务端决定。
            return FiendDashClient::onAbilityKey;
        }
        if (FerrymanClient.isLocalFerryman(client) || FerrymanClient.isActiveLocalSaint(client.player)) {
            // Same request for both raw roles; the server decides the cost and the effect on the attacker.
            // 卡戎与圣徒按真实职业发送同一请求，消耗及对攻击者的效果由服务端判定。
            return FerrymanClient::onAbilityKey;
        }
        if (PriestClientModule.ownsAbilityKey(client, role)) {
            // The chant screen again (2026-12-09, the shared ability key), real role only (getRole stays
            // raw) and only while the lines are being typed; in every other phase the press falls through.
            // Nothing is sent: the screen sends each typed line and the server checks it.
            // 重新打开咏诵界面（2026-12-09，共享技能键），仅真实职业（getRole 始终是真实身份），且仅在逐句打台词期间；其他阶段
            // 这次按下继续向下判定。不发送任何请求：界面发送每一句打出的台词，由服务端校验。
            return PriestClientModule::onAbilityKey;
        }
        return null;
    }

    // Exact ids are disjoint. Duplicate bindings fail at construction rather than hiding a role behind another.
    // 精确 id 互斥。重复绑定在建表时即报错，避免一个职业的处理器遮住另一个。
    private static Map<Identifier, Consumer<MinecraftClient>> rawActions() {
        return Map.ofEntries(
                entry(SparkDlcRoles.MAGICIAN_ID, PrimaryAbilityController::advanceMagician),
                entry(SparkDlcRoles.STOWAWAY_ID, c -> StowawaySkillsClient.press(c, false)),
                entry(XiaKe.ID, ignored -> XiaKeClient.request()),
                entry(SparkDlcRoles.JUDGE_ID, JudgeClientModule::requestSelection),
                // Real role only; the module drops a dead, spectating or swallowed Reasoner's press. The key opens
                // his own reasoning menu. / 仅限真实职业；死亡、旁观或被吞下的推理学家的按键由模块丢弃。该键打开推理菜单。
                entry(SparkDlcRoles.CRIMINAL_REASONER_ID, CriminalReasonerClientModule::requestSelection),
                // Real role only; a dead or swallowed Ragpicker's press is dropped here, not sent as a witch skill.
                // 仅限真实职业；死亡或被吞下的拾荒者的按键在此被丢弃，不会作为魔女技能发送。
                entry(SparkDlcRoles.RAGPICKER_ID, JunkerClientModule::onAbilityKey),
                entry(SparkDlcRoles.EMMA_ID, c -> EmmaClientModule.use(c.player)),
                entry(SparkDlcRoles.SABOTEUR_ID, PrimaryAbilityController::useSaboteurSkill),
                entry(SparkDlcRoles.DOMINATOR_ID, DominatorClientModule::onAbilityKey),
                entry(SpecterRules.ROLE_ID, SpecterClientModule::onAbilityKey),
                entry(SparkDlcRoles.NIKAIDO_HIRO_ID, HiroClientModule::onAbilityKey),
                entry(SparkDlcRoles.CURSER_ID, PrimaryAbilityController::useCurse),
                entry(SparkDlcRoles.GUARDIAN_ANGEL_ID, PrimaryAbilityController::useGuardianAngelSkill),
                entry(SaviorRules.ROLE_ID, SaviorClient::onAbilityKey),
                // Sakuya requests time stop (2026-12-08); the server checks the cooldown, current stop and locks.
                // The Magic Apprentice's wand already owns this key through ApprenticeWandAbilityKeyMixin.
                // 咲夜请求时停（2026-12-08），服务端检查冷却、当前时停与行动锁。魔法学徒的法杖已通过
                // ApprenticeWandAbilityKeyMixin 占用此键。
                entry(SparkDlcRoles.MAID_SAKUYA_ID, MaidSakuyaClientModule::onAbilityKey),
                // Real role only (the Blind is never a disguise target). / 仅真实职业（盲人不可被伪装）。
                entry(SparkDlcRoles.BLIND_ID, BlindKitClientWiring::onAbilityKey),
                // Real role only (the Athlete is never a disguise target); the server decides use.
                // 仅真实职业（运动员不可被伪装）；是否生效由服务端决定。
                entry(SparkDlcRoles.ATHLETE_ID, AthleteDashClient::onAbilityKey),
                // Night Vision (PR #12): the server owns light, cooldown and lock checks. No witch skill to displace.
                // 夜视（PR #12）：服务端检查亮度、冷却与行动锁；探索者没有魔女技能，不会占用其他技能的按键。
                entry(SparkDlcRoles.DISCOVERER_ID, DiscovererClientModule::onAbilityKey),
                // 嘉豪病毒, real role only (getRole stays raw): an empty request; the synced cooldown only trims
                // obviously refused presses (with a local hint), the server decides use.
                // 嘉豪病毒，仅真实职业（getRole 始终是真实身份）：空请求；同步的冷却只过滤明显被拒的按键（并给出本地提示），
                // 是否生效由服务端决定。
                entry(SparkDlcRoles.SPHINX_HAO_ID, SphinxHaoClient::onAbilityKey),
                // Natsume (PR #194): hypnosis on the player under the crosshair.
                // 夏目安安（PR #194）：催眠准星下的玩家。
                entry(NatsumeRules.ROLE_ID, NatsumeClientModule::onAbilityKey),
                entry(CommanderRole.ID, ignored -> CommanderClient.requestMenu()),
                // Real role only (getRole stays raw, so a Black Raven acting as Noa keeps its own key); the server
                // decides use. / 仅真实职业（getRole 始终是真实身份，扮演诺亚的黑羽鸦保留自己的按键）；是否生效由服务端决定。
                entry(SparkDlcRoles.NOA_ID, NoaPaintClient::onAbilityKey),
                // 规划大师 recommendation, real role only (getRole stays raw, so a Black Raven acting as the planner
                // keeps its own key): sends the aimed player's UUID, or her own; the server decides use.
                // 规划大师的推荐，仅真实职业（getRole 始终是真实身份，扮演规划大师的黑羽鸦保留自己的按键）：发送准星下
                // 玩家的 UUID，没有目标时为她自己的；是否生效由服务端决定。
                entry(SparkDlcRoles.PLANNER_MASTER_ID, PlannerClient::onAbilityKey),
                entry(SparkDlcRoles.MEDIUM_ID, MediumClientModule::onAbilityKey),
                // Go live (the shared ability key), real role only (getRole stays raw): empty request, the server
                // decides use. / 开播（共享技能键），仅真实职业（getRole 始终是真实身份）：空请求，是否生效由服务端决定。
                entry(SparkDlcRoles.KOKO_ID, KokoClient::onAbilityKey),
                // Real role only (getRole stays raw, so a Black Raven acting as Hanna keeps its own key); the server
                // decides use. / 仅真实职业（getRole 始终是真实身份，扮演汉娜的黑羽鸦保留自己的按键）；是否生效由服务端决定。
                entry(SparkDlcRoles.HANNA_ID, HannaClient::onAbilityKey),
                // 推演 (the shared ability key), real role only: empty request, the server checks the corpse,
                // cooldown and coins and answers with the candidate panel.
                // 推演（共享技能键），仅限真实职业：空请求，服务端检查尸体、冷却与金币后以候选面板应答。
                entry(SparkDlcRoles.SHERRY_ID, SherryClient::onAbilityKey),
                // The Sack Ghost's draw (the shared ability key), real role only: empty request, the server
                // checks the cooldown and the art cap.
                // 布袋鬼的抽取（共享技能键），仅限真实职业：空请求，冷却与诡物上限由服务端检查。
                entry(SparkDlcRoles.SACK_GHOST_ID, SackGhostClientModule::onAbilityKey),
                // Smoke Breath (2026-12-09, the shared ability key), real role only (getRole stays raw): an empty
                // request; the server owns the cooldown, the coins and every lock.
                // 烟雾吐息（2026-12-09，共享技能键），仅真实职业（getRole 始终是真实身份）：空请求；冷却、金币与所有锁都在服务端。
                entry(SparkDlcRoles.BARBARIAN_ID, BarbarianClientModule::onAbilityKey),
                // 变成西红柿 (2026-12-09, the shared ability key), real role only (getRole stays raw): an empty
                // request; the server owns the cooldown, the coins and every lock.
                // 变成西红柿（2026-12-09，共享技能键），仅真实职业（getRole 始终是真实身份）：空请求；冷却、金币与所有锁都在服务端。
                entry(SparkDlcRoles.TOMATO_HEAD_ID, TomatoHeadClientModule::onAbilityKey),
                // Jotaro's Role Skill 1 (2026-12-09, the shared ability key), real role only (getRole stays raw);
                // the server decides use. / 承太郎的职业技能一（2026-12-09，共享技能键），仅真实职业（getRole 始终是
                // 真实身份）；是否生效由服务端决定。
                entry(SparkDlcRoles.JOTARO_ID, JotaroClientModule::onAbilityKey),
                // Dio's Role Skill 1 (2026-12-09, the shared ability key), real role only (getRole stays raw); the
                // server decides use. / 迪奥的职业技能一（2026-12-09，共享技能键），仅真实职业（getRole 始终是真实身份）；
                // 是否生效由服务端决定。
                entry(SparkDlcRoles.DIO_ID, DioClientModule::onAbilityKey),
                // The Conductor's door control (owner 2026-12-09), real role only: the shared key asks to force
                // every door open (Role Skill 2 asks to shut them). NoellesRoles gives its Conductor no use of
                // this key. / 列车长的车门控制（所有者 2026-12-09），仅真实职业：共享技能键请求强行打开所有门（职业技能 2
                // 请求关上）。NoellesRoles 没有给列车长的这个键安排任何用途。
                entry(NoellesRoleIds.CONDUCTOR, ConductorClientModule::onAbilityKey),
                // 颁布律令 (2026-12-09, the shared ability key), real role only (getRole stays raw): opens the word
                // list and sends nothing; confirming a word there sends the cast, which the server decides.
                // 颁布律令（2026-12-09，共享技能键），仅真实职业（getRole 始终是真实身份）：打开词库，不发送任何东西；在其中确认词语
                // 才发送施放请求，由服务端判定。
                entry(SparkDlcRoles.DECREE_MAGE_ID, DecreeMageClientModule::onAbilityKey),
                entry(SparkDlcRoles.SNIPER_ID, PrimaryAbilityController::toggleSniperProne)
        );
    }

    private static void advanceMagician(MinecraftClient ignored) {
        // Real role only; the server re-checks the role and every skill lock before advancing the stage.
        // Key-repeat presses while the key stays held are dropped (one stage step per physical press).
        // 仅限真实职业；服务端会再次检查职业与所有技能锁后才推进阶段。按住不放时的重复按下被丢弃（每次物理按键只推进一步）。
        if (MagicianKeyRepeatGuard.accept() && ClientPlayNetworking.canSend(UseMagicianAbilityC2SPacket.ID)) {
            ClientPlayNetworking.send(new UseMagicianAbilityC2SPacket(UseMagicianAbilityC2SPacket.ADVANCE));
        }
    }

    private static void useSaboteurSkill(MinecraftClient client) {
        if (SaboteurClientAbilityRules.shouldSend(true, true, WraithClientState.isPromoted(client.player),
                ClientPlayNetworking.canSend(UseSaboteurSkillC2SPacket.ID))) {
            ClientPlayNetworking.send(new UseSaboteurSkillC2SPacket());
        }
    }

    private static void useCurse(MinecraftClient client) {
        if (CurserClientHooks.canUse(client.player)) {
            CurserClientHooks.use();
        }
    }

    private static void useGuardianAngelSkill(MinecraftClient ignored) {
        ClientPlayNetworking.send(new UseGuardianAngelSkillC2SPacket());
    }

    private static void useOrthopedistSkill(MinecraftClient ignored) {
        ClientPlayNetworking.send(new UseOrthopedistSkillC2SPacket());
    }

    private static void toggleSniperProne(MinecraftClient client) {
        // Lying prone and standing up (owner 2026-12-16, the shared ability key), real role only (getRole
        // stays raw): an empty request; the server owns every lock. The toggle has no cooldown, so key-repeat
        // presses while the key stays held are dropped by the guard the Magician's stage key uses (one
        // toggle per physical press).
        // 趴下与站起（所有者 2026-12-16，共享技能键），仅真实职业（getRole 始终是真实身份）：空请求；所有锁都在服务端。
        // 该切换没有冷却，因此按住不放时的重复按下由魔术师阶段键所用的同一守卫丢弃（每次物理按键只切换一次）。
        if (MagicianKeyRepeatGuard.accept()) {
            SniperClientModule.onAbilityKey(client);
        }
    }

    private static void useWitchSkill(MinecraftClient ignored) {
        ClientPlayNetworking.send(new UseWitchSkillC2SPacket());
    }
}
