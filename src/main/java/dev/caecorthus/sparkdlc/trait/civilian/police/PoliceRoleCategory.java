package dev.caecorthus.sparkdlc.trait.civilian.police;

import dev.caecorthus.sparkdlc.faction.api.PoliceRoles;
import dev.caecorthus.sparkdlc.trait.effective.alignment.EffectiveAlignment;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import net.minecraft.util.Identifier;

/**
 * The traits' police category: an originally innocent role listed in {@link PoliceRoles}.
 * PoliceRoles is the single identity source, so police roles outside the trait feature (the mod's own or an add-on's)
 * opt in by registering there instead of being hard-coded here. The innocence guard keeps
 * non-innocent registrations such as the neutral Corrupt Cop out of police traits.
 * Pure role checks with no world access, so they are safe on both client and server.
 * 天赋的警职类别：在 {@link PoliceRoles} 中登记、且原始阵营为好人的身份。
 * PoliceRoles 是唯一的身份来源，天赋功能之外的警职（本模组自身或附属模组的）在该处注册即可加入，不在此硬编码。
 * 好人校验把中立贪污警察等非好人登记排除在警类天赋之外。
 * 仅做身份判断、不读取世界状态，客户端与服务端均可安全调用。
 */
public final class PoliceRoleCategory {
    // The USEC carries only a sniper rifle, never a revolver; matched by full id because the role used to live in
    // another jar. USEC 只带狙击枪、从不持左轮；按完整身份 ID 匹配，因为该身份曾位于另一个 jar。
    private static final Identifier USEC_ID = Identifier.of("sparkdlc", "usec");
    // The Savior's custom pistol is not a revolver/derringer; Niko must not roll or run for it.
    // 救世主使用自定义手枪而非左轮/德林加；Niko 不得抽取或生效。
    private static final Identifier SAVIOR_ID = Identifier.of("sparkdlc", "savior");
    // The Magic Apprentice's kit is the Apprentice Wand alone: it carries no gun of any kind, so none of the gun police
    // traits can do anything for it. Literal id, like the two above.
    // 魔法学徒的装备只有见习法杖，不带任何枪械，因此枪械警类天赋对它都没有作用。与上面两个一样使用字面量 ID。
    private static final Identifier MAGIC_APPRENTICE_ID = Identifier.of("sparkdlc", "magic_apprentice");
    // Jotaro starts without a gun (owner 2026-12-09: "初始不自带枪"), so, like the Magic Apprentice, he rolls none of the
    // gun police traits; a gun he picks up later fires as it does for anyone without them. Literal id, as above.
    // 承太郎开局不带枪（所有者 2026-12-09：“初始不自带枪”），因此与魔法学徒一样不抽取任何枪械警类天赋；之后捡到的枪与没有这些
    // 天赋的人一样开火。与上面一样使用字面量 ID。
    private static final Identifier JOTARO_ID = Identifier.of("sparkdlc", "jotaro");

    private PoliceRoleCategory() {
    }

    /** Any originally innocent PoliceRoles member; null is never police.
     *  任何原始阵营为好人的 PoliceRoles 成员；null 永不属于警职。 */
    public static boolean isPolice(Role role) {
        return EffectiveAlignment.isOriginalCivilian(role) && PoliceRoles.contains(role);
    }

    /**
     * Police roles that may roll and use Marksman, Fast Reload and Heavy Artillery; Niko narrows this further
     * ({@link #canReceiveNikoTrait}). Veteran starts with a knife, so it keeps its own trait pool, matching
     * the police tablet. The Magic Apprentice carries no gun at all (its wand is no gun), so it rolls none of the
     * four gun traits; like the Savior's Niko exclusion this is about the role only. Jotaro starts without a gun and
     * is left out the same way.
     * 可抽取并使用精确枪手、快速装填与重炮的警职；Niko 在此基础上进一步收窄（见 {@link #canReceiveNikoTrait}）。
     * 老兵开局持刀，因此保留其专属天赋池，与警用平板的排除规则一致。魔法学徒不带任何枪械（法杖不是枪），因此四个枪械天赋都不会
     * 抽到；与救世主的 Niko 排除一样，只针对该身份。承太郎开局不带枪，同样排除。
     */
    public static boolean canReceiveGunPoliceTraits(Role role) {
        return isPolice(role)
                && !WatheRoles.VETERAN.identifier().equals(role.identifier())
                && !MAGIC_APPRENTICE_ID.equals(role.identifier())
                && !JOTARO_ID.equals(role.identifier());
    }

    /**
     * Gun police roles that may roll and use Niko, a revolver/derringer trait. USEC never carries a revolver, so it
     * never rolls Niko but keeps Marksman, Fast Reload and Heavy Artillery (owner decision 2026-10-07). The
     * Savior fires its own pistol instead of a revolver, so it is excluded the same way. The exclusion is about the
     * role only: a Niko holder of another police role who fires a picked-up Savior pistol keeps Niko's range and
     * cooldown on it (owner decision 2026-11-09).
     * 可抽取并使用 Niko（左轮/德林加天赋）的枪械警职。USEC 从不持左轮，因此永不抽到 Niko，
     * 但保留精确枪手、快速装填与重炮（所有者 2026-10-07 决定）。救世主用自己的手枪而非左轮开火，同样排除。
     * 排除的只是该身份：其他警职的 Niko 持有者使用捡到的救世主手枪时，Niko 的射程与冷却照常生效（所有者 2026-11-09 决定）。
     */
    public static boolean canReceiveNikoTrait(Role role) {
        return canReceiveGunPoliceTraits(role)
                && !USEC_ID.equals(role.identifier())
                && !SAVIOR_ID.equals(role.identifier());
    }
}
