package dev.caecorthus.sparkdlc.round.mapreset;

import dev.caecorthus.sparkdlc.round.mapreset.slime.ImportCompatibilityCache;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.server.MinecraftServer;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;

/**
 * The reuse rules of a stored import-compatibility report: a report is reused only for the same content, the same
 * diagnostic version and the same non-empty environment; the restart recovery's cheaper question
 * ({@code sameRules}) answers the same without the content; a report that may not be stamped loses its cache fields;
 * and the environment fingerprint of a real server is provable in a development run and does not depend on the order
 * anything is iterated in. Pure functions only, apart from one recomputation of the memoized fingerprint.
 * 已存导入兼容报告的复用规则：只有内容、诊断版本与非空环境都相同才复用；重启恢复所用的较便宜的判断（{@code sameRules}）在不看
 * 内容的情况下给出同样的答案；不可盖章的报告会失去缓存字段；真实服务器的环境指纹在开发运行中可以证明，且不依赖任何遍历顺序。
 * 除了让缓存的指纹重算一次之外，全部是纯函数。
 */
public final class ImportCompatibilityCacheGameTest implements FabricGameTest {
    private static final String CONTENT = "content-a";
    private static final String ENVIRONMENT = "environment-a";

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void reportIsReusedOnlyForTheSameContentRulesAndEnvironment(TestContext context) {
        NbtCompound stamped = ImportCompatibilityCache.stamp(finishedReport(), CONTENT, ENVIRONMENT);

        context.assertTrue(ImportCompatibilityCache.reusable(stamped, CONTENT, ENVIRONMENT),
                "a finished report is reused for the content and environment it was stamped with");
        context.assertTrue(!ImportCompatibilityCache.reusable(stamped, "content-b", ENVIRONMENT),
                "a changed content identity is a miss");
        context.assertTrue(!ImportCompatibilityCache.reusable(stamped, CONTENT, "environment-b"),
                "a changed environment is a miss");
        context.assertTrue(!ImportCompatibilityCache.reusable(stamped, "", ENVIRONMENT)
                        && !ImportCompatibilityCache.reusable(stamped, null, ENVIRONMENT),
                "an unknown content identity is a miss");
        context.assertTrue(!ImportCompatibilityCache.reusable(stamped, CONTENT, "")
                        && !ImportCompatibilityCache.reusable(stamped, CONTENT, null),
                "an unprovable (empty) environment is a miss");

        NbtCompound oldVersion = stamped.copy();
        oldVersion.putInt(ImportCompatibilityCache.FIELD_DIAGNOSTIC_VERSION,
                ImportCompatibilityCache.DIAGNOSTIC_VERSION - 1);
        context.assertTrue(!ImportCompatibilityCache.reusable(oldVersion, CONTENT, ENVIRONMENT),
                "a report of an older diagnostic version is a miss");

        NbtCompound unfinished = stamped.copy();
        unfinished.putBoolean("checked", false);
        context.assertTrue(!ImportCompatibilityCache.reusable(unfinished, CONTENT, ENVIRONMENT),
                "a report that is not checked is a miss");

        // Written by hand: stamp never stores an empty environment, and reuse must not accept one that got in anyway.
        // 手工写入：stamp 从不存入空环境，即便有空环境混入，复用也不得接受。
        NbtCompound emptyEnvironment = stamped.copy();
        emptyEnvironment.putString(ImportCompatibilityCache.FIELD_ENVIRONMENT, "");
        context.assertTrue(!ImportCompatibilityCache.reusable(emptyEnvironment, CONTENT, ""),
                "a report with an empty environment never matches an empty environment");

        context.assertTrue(!ImportCompatibilityCache.reusable(finishedReport(), CONTENT, ENVIRONMENT),
                "a report that was never stamped is a miss");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void recoveryTrustsOnlyAReportOfTheSameRulesAndEnvironment(TestContext context) {
        NbtCompound stamped = ImportCompatibilityCache.stamp(finishedReport(), CONTENT, ENVIRONMENT);

        context.assertTrue(ImportCompatibilityCache.sameRules(stamped, ENVIRONMENT),
                "a finished report of today's rules and environment may keep its map available");
        context.assertTrue(!ImportCompatibilityCache.sameRules(stamped, "environment-b"),
                "a report made under another environment (a mod added or removed) may not");
        context.assertTrue(!ImportCompatibilityCache.sameRules(stamped, "")
                        && !ImportCompatibilityCache.sameRules(stamped, null),
                "an unprovable environment trusts no report");

        NbtCompound oldVersion = stamped.copy();
        oldVersion.putInt(ImportCompatibilityCache.FIELD_DIAGNOSTIC_VERSION,
                ImportCompatibilityCache.DIAGNOSTIC_VERSION - 1);
        context.assertTrue(!ImportCompatibilityCache.sameRules(oldVersion, ENVIRONMENT),
                "a report of an older diagnostic version may not (the first start after the rules changed)");

        NbtCompound unfinished = stamped.copy();
        unfinished.putBoolean("checked", false);
        context.assertTrue(!ImportCompatibilityCache.sameRules(unfinished, ENVIRONMENT),
                "a report that is not checked may not");

        NbtCompound emptyEnvironment = stamped.copy();
        emptyEnvironment.putString(ImportCompatibilityCache.FIELD_ENVIRONMENT, "");
        context.assertTrue(!ImportCompatibilityCache.sameRules(emptyEnvironment, ""),
                "a report with an empty environment never matches an empty environment");

        NbtCompound noContent = stamped.copy();
        noContent.remove(ImportCompatibilityCache.FIELD_CONTENT_IDENTITY);
        context.assertTrue(!ImportCompatibilityCache.sameRules(noContent, ENVIRONMENT),
                "a report without a content identity can never be reused, so it may not either");

        context.assertTrue(!ImportCompatibilityCache.sameRules(new NbtCompound(), ENVIRONMENT),
                "an empty report may not");
        // Everything reusable is trusted by recovery; the reverse needs the content. / 可复用者必被恢复信任；反之还需内容。
        context.assertTrue(ImportCompatibilityCache.sameRules(stamped, ENVIRONMENT)
                        && !ImportCompatibilityCache.reusable(stamped, "content-b", ENVIRONMENT),
                "the same rules do not prove reuse: the content identity still decides");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void stampAddsTheCacheFieldsOrStripsThem(TestContext context) {
        NbtCompound report = finishedReport();
        NbtCompound before = report.copy();
        NbtCompound stamped = ImportCompatibilityCache.stamp(report, CONTENT, ENVIRONMENT);

        context.assertTrue(report.equals(before), "stamp never changes the report it is given");
        context.assertTrue(CONTENT.equals(stamped.getString(ImportCompatibilityCache.FIELD_CONTENT_IDENTITY))
                        && ENVIRONMENT.equals(stamped.getString(ImportCompatibilityCache.FIELD_ENVIRONMENT))
                        && stamped.getInt(ImportCompatibilityCache.FIELD_DIAGNOSTIC_VERSION)
                        == ImportCompatibilityCache.DIAGNOSTIC_VERSION,
                "a finished report is stamped with the three cache fields, got: " + stamped);
        context.assertTrue(withoutCacheFields(stamped).equals(before),
                "every other key of the report is kept as it was, got: " + stamped);

        // Each of these starts from a report that already carries the fields: they must be removed, not left stale.
        // 以下每一项都从已带有这些字段的报告开始：字段必须被移除，而不是带着过期值留下。
        NbtCompound unfinished = stamped.copy();
        unfinished.putBoolean("checked", false);
        NbtCompound expectedUnfinished = withoutCacheFields(unfinished);
        assertStripped(context, ImportCompatibilityCache.stamp(unfinished, CONTENT, ENVIRONMENT), expectedUnfinished,
                "a report that is not checked");
        assertStripped(context, ImportCompatibilityCache.stamp(stamped, CONTENT, ""), before,
                "an unprovable (empty) environment");
        assertStripped(context, ImportCompatibilityCache.stamp(stamped, "", ENVIRONMENT), before,
                "an empty content identity");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void environmentIsProvableAndStable(TestContext context) {
        MinecraftServer server = context.getWorld().getServer();
        String first = ImportCompatibilityCache.environment(server);
        context.assertTrue(first.matches("[0-9a-f]{64}"),
                "the environment of a development server must be provable (every fingerprinted class, the alias "
                        + "table, Wathe and NoellesRoles are found), got: '" + first + "'");
        context.assertTrue(first.equals(ImportCompatibilityCache.environment(server)),
                "the memoized environment is returned as it is");
        // Recomputed from nothing: the fingerprint may not depend on the iteration order of a registry, a
        // directory listing or a set. 从头重算：指纹不得依赖注册表、目录列表或集合的遍历顺序。
        ImportCompatibilityCache.invalidate(server);
        String recomputed = ImportCompatibilityCache.environment(server);
        context.assertTrue(first.equals(recomputed),
                "a recomputed environment of unchanged registries is the same, got " + first + " then " + recomputed);

        NbtCompound stamped = ImportCompatibilityCache.stamp(finishedReport(), CONTENT, first);
        context.assertTrue(ImportCompatibilityCache.reusable(stamped, CONTENT, recomputed)
                        && ImportCompatibilityCache.sameRules(stamped, recomputed),
                "a report stamped under the real environment is reused under it");
        context.complete();
    }

    private static void assertStripped(TestContext context, NbtCompound result, NbtCompound expected, String what) {
        context.assertTrue(!result.contains(ImportCompatibilityCache.FIELD_CONTENT_IDENTITY)
                        && !result.contains(ImportCompatibilityCache.FIELD_ENVIRONMENT)
                        && !result.contains(ImportCompatibilityCache.FIELD_DIAGNOSTIC_VERSION),
                what + " leaves no cache field behind, got: " + result);
        context.assertTrue(result.equals(expected), what + " keeps every other key, got: " + result);
        context.assertTrue(!ImportCompatibilityCache.reusable(result, CONTENT, ENVIRONMENT)
                        && !ImportCompatibilityCache.sameRules(result, ENVIRONMENT),
                what + " can never be reused");
    }

    private static NbtCompound withoutCacheFields(NbtCompound report) {
        NbtCompound copy = report.copy();
        copy.remove(ImportCompatibilityCache.FIELD_CONTENT_IDENTITY);
        copy.remove(ImportCompatibilityCache.FIELD_ENVIRONMENT);
        copy.remove(ImportCompatibilityCache.FIELD_DIAGNOSTIC_VERSION);
        return copy;
    }

    /** A finished report with keys the cache does not know. / 一份已完成、带有缓存不认识的键的报告。 */
    private static NbtCompound finishedReport() {
        NbtCompound report = new NbtCompound();
        report.putBoolean("checked", true);
        NbtList issues = new NbtList();
        issues.add(NbtString.of("example:missing_block"));
        report.put("issues", issues);
        report.putString("futureField", "kept");
        return report;
    }
}
