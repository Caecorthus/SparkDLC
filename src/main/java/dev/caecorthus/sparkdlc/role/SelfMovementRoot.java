package dev.caecorthus.sparkdlc.role;

import dev.caecorthus.sparkdlc.health.medical.MedicalUse;
import dev.caecorthus.sparkdlc.role.killer.hunter.HunterPlayerComponent;
import net.minecraft.entity.player.PlayerEntity;

/**
 * "Is this player rooted in place": the one question every skill that moves its own user asks before it moves them
 * (the Athlete's dash, the Grappling Hook's throw, pull and chain). A root takes the player's own movement away and
 * nothing else, so a skill that would carry the body somewhere is refused while one holds; a push from outside
 * (knockback, an explosion, somebody else's pull) is not asked and still moves the player. Two roots exist: the Hunter
 * trap ({@link HunterPlayerComponent#isRooted}) and a surgery kit being applied by either route
 * ({@link MedicalUse#rooted}, health mode). Both are read from synced state, so the answer is the same on both sides.
 * A new root is added here, not at the sites that ask.
 *
 * <p>It is not a lock on acting: a rooted player may still use every skill and item that does not move them, which is
 * why the caster gates that ask {@code NinjaGrappleService#isHeld} (which names the Hunter root for its own reasons)
 * do not ask this.</p>
 *
 * “该玩家是否被定在原地”：凡是会移动使用者自身的技能，在移动之前都问这一个问题（运动员的冲刺，钩爪的投掷、拉拽与铁链）。定身只
 * 拿走玩家自己的移动，别的都不动，因此定身期间会把身体带往别处的技能被拒绝；外力（击退、爆炸、他人的拉拽）不问这个问题，仍会移动
 * 玩家。现有两种定身：猎人捕兽夹（{@link HunterPlayerComponent#isRooted}）与无论以哪种方式正在使用的手术包
 * （{@link MedicalUse#rooted}，血量模式）。两者都读取已同步的状态，因此两端答案一致。新增的定身加在这里，而不是加在提问的各处。
 *
 * <p>它不是行动锁：被定身的玩家仍可使用一切不移动自身的技能与物品，因此询问 {@code NinjaGrappleService#isHeld}（它出于自身原因
 * 列入了猎人定身）的施放者门槛并不询问它。</p>
 */
public final class SelfMovementRoot {
    private SelfMovementRoot() {
    }

    /** Whether {@code player} is rooted (class comment). / {@code player} 是否被定身（见类注释）。 */
    public static boolean isRooted(PlayerEntity player) {
        return HunterPlayerComponent.KEY.get(player).isRooted() || MedicalUse.rooted(player);
    }
}
