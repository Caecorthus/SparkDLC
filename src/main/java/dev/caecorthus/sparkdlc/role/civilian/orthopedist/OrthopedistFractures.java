package dev.caecorthus.sparkdlc.role.civilian.orthopedist;

import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.condition.BodyConditions;
import dev.caecorthus.sparkdlc.role.killer.hunter.HunterPlayerComponent;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * The fractures the Orthopedist's skill sees and heals. With health mode on (the body pool covers the target, owner
 * 2026-12-01) they are the target's fractured limbs (arms, legs and feet), since a trap then fractures a leg and its
 * foot instead of adding a layer;
 * otherwise they are its Hunter fracture layers, as before. A destroyed limb that is not fractured is no fracture.
 * 骨科大夫技能所见并治疗的骨折。血量模式开启时（部位血量池覆盖该目标，所有者 2026-12-01）为目标骨折的肢体（手臂、腿与脚），
 * 因为此时捕兽夹折断一条腿及其同侧的脚而不是添加骨折层；否则照旧为猎人骨折层。未骨折的损毁肢体不算骨折。
 */
public final class OrthopedistFractures {
    /** Every limb that can fracture, feet included (2026-12-01). / 所有能骨折的肢体，包括脚（2026-12-01）。 */
    private static final BodyPart[] LIMBS = {
            BodyPart.LEFT_LEG, BodyPart.RIGHT_LEG, BodyPart.LEFT_FOOT, BodyPart.RIGHT_FOOT, BodyPart.LEFT_ARM,
            BodyPart.RIGHT_ARM
    };

    private OrthopedistFractures() {
    }

    /** How many fractures the skill can heal on {@code target}. / {@code target} 身上技能可治疗的骨折数。 */
    public static int count(ServerPlayerEntity target) {
        if (!BodyDamageService.applies(target)) {
            return HunterPlayerComponent.KEY.get(target).getFractureLayers();
        }
        int fractured = 0;
        for (BodyPart limb : LIMBS) {
            if (BodyConditions.isFractured(target, limb)) {
                fractured++;
            }
        }
        return fractured;
    }

    /**
     * Heals one fracture of {@code target}: with health mode on one fractured limb (legs, then feet, then arms, left
     * before right, {@link BodyConditions#healOneFracture}), otherwise one Hunter fracture layer. Returns whether one
     * healed.
     * 治愈 {@code target} 的一处骨折：血量模式开启时治愈一条骨折的肢体（先腿、再脚、后臂，先左后右，
     * {@link BodyConditions#healOneFracture}），否则治愈一层猎人骨折。返回是否治愈了一处。
     */
    public static boolean healOne(ServerPlayerEntity target) {
        if (BodyDamageService.applies(target)) {
            return BodyConditions.healOneFracture(target) != null;
        }
        return HunterPlayerComponent.KEY.get(target).healOneFractureLayer();
    }
}
