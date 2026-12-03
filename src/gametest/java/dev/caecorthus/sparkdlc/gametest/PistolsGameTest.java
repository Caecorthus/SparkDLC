package dev.caecorthus.sparkdlc.gametest;

import dev.caecorthus.sparkdlc.item.pistol.Pistols;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Which items fire with the left button (owner 2026-12-03, {@code sparkdlc:pistols}): exactly the handguns, and none of
 * the long guns, launchers or the two stun-dart guns, which keep their own input.
 * 哪些物品用左键开火（所有者 2026-12-03，{@code sparkdlc:pistols}）：恰好是各把手枪；长枪、发射器与两把飞镖枪都不在其中，
 * 它们保持各自的输入。
 */
public final class PistolsGameTest implements FabricGameTest {
    private static final Set<String> PISTOLS = Set.of(
            "wathe:revolver",
            "wathe:derringer",
            "noellesroles:demon_hunter_pistol",
            "sparkdlc:serial_pistol",
            "sparkdlc:serial_left_pistol",
            "sparkdlc:bandit_revolver",
            "sparkdlc:savior_pistol",
            "sparkdlc:sphinx_hao_hand_gun",
            "sparkdlc:gun_of_benevolence");

    private static final List<String> NOT_PISTOLS = List.of(
            "sparkdlc:double_barrel_shotgun",
            "sparkdlc:m1903a4",
            "sparkdlc:m16a4",
            "sparkdlc:usec_rifle",
            "sparkdlc:m32a1",
            "sparkdlc:anti_tank_launcher",
            "sparkdlc:taser",
            "sparkdlc:shriek_gun",
            "sparkdlc:ghost_trigger",
            "wathe:knife");

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theTagHoldsExactlyTheHandguns(TestContext test) {
        Set<String> tagged = Registries.ITEM.stream()
                .filter(item -> Pistols.isPistol(new ItemStack(item)))
                .map(item -> Registries.ITEM.getId(item).toString())
                .collect(Collectors.toCollection(TreeSet::new));
        test.assertTrue(tagged.equals(new TreeSet<>(PISTOLS)), "sparkdlc:pistols is " + tagged);
        for (String id : NOT_PISTOLS) {
            Identifier identifier = Identifier.of(id);
            test.assertTrue(Registries.ITEM.containsId(identifier), id + " is registered");
            test.assertFalse(Pistols.isPistol(new ItemStack(Registries.ITEM.get(identifier))), id + " is no pistol");
        }
        test.assertFalse(Pistols.isPistol(ItemStack.EMPTY), "an empty hand holds no pistol");
        test.complete();
    }
}
