package dev.caecorthus.sparkdlc.client.role.killer.dream;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import net.minecraft.client.item.ModelPredicateProviderRegistry;
import net.minecraft.item.Item;
import net.minecraft.util.Identifier;

/** Vanilla’s draw models need one predicate registration per bow. / 每把弓都需单独注册原版拉弓模型谓词。 */
public final class DreamBowModels {
    private DreamBowModels() {}

    public static void register() {
        register(SparkDlcItems.dreamBow());
        register(SparkDlcItems.detectiveBow());
    }

    private static void register(Item bow) {
        ModelPredicateProviderRegistry.register(bow, Identifier.ofVanilla("pulling"),
                (stack, world, user, seed) -> user != null && user.isUsingItem() && user.getActiveItem() == stack ? 1 : 0);
        ModelPredicateProviderRegistry.register(bow, Identifier.ofVanilla("pull"),
                (stack, world, user, seed) -> user == null || user.getActiveItem() != stack
                        ? 0 : (stack.getMaxUseTime(user) - user.getItemUseTimeLeft()) / 20.0F);
    }
}
