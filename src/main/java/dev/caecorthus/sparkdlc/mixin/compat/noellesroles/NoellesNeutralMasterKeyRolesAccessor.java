package dev.caecorthus.sparkdlc.mixin.compat.noellesroles;

import dev.doctor4t.wathe.api.Role;
import java.util.Set;
import org.agmas.noellesroles.Noellesroles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * External seam (pinned NoellesRoles 1.7.6): read-only access to NoellesRoles' private
 * {@code NEUTRAL_MASTER_KEY_ROLES}, the roles whose neutral master key its own door listener lets open train doors and
 * key-locked room doors (the pinned jar: Vulture, Pathogen, Taotie; later NoellesRoles builds add roles to it). Task
 * navigation reads it so a planned route answers exactly what that listener would, without a copy of the set that
 * drifts when NoellesRoles changes. The field is a NoellesRoles member, hence {@code remap = false}. Server only;
 * never written.
 * 外部接缝（固定 NoellesRoles 1.7.6）：只读访问 NoellesRoles 私有的 {@code NEUTRAL_MASTER_KEY_ROLES}，即其自身开门监听
 * 允许用中立万能钥匙打开列车门与上锁房门的职业（固定 jar 中为秃鹫、病原体、饕餮；之后的 NoellesRoles 版本会往里加职业）。
 * 任务导航读取它，使规划出的路线与该监听的答案完全一致，而不必复制一份会随 NoellesRoles 变化而过时的集合。该字段属于
 * NoellesRoles，因此使用 {@code remap = false}。仅服务端；从不写入。
 */
@Mixin(value = Noellesroles.class, remap = false)
public interface NoellesNeutralMasterKeyRolesAccessor {
    @Accessor(value = "NEUTRAL_MASTER_KEY_ROLES", remap = false)
    static Set<Role> sparkdlc$neutralMasterKeyRoles() {
        throw new AssertionError("mixin accessor");
    }
}
