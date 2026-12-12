package dev.caecorthus.sparkdlc.round.mapreset;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeImportDiagnostics;
import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;

/** Opt-in read-only timings of the exact production semantic checker on two original packages. */
public final class MapImportPerformanceGameTest implements FabricGameTest {
    @GameTest(templateName=EMPTY_STRUCTURE,batchId="import_performance",tickLimit=30000)
    public void realPackagesRetainTheirBytesAndReportSemanticStageTimes(TestContext context){
        String root=System.getProperty("sparkdlc.importBenchmarkSource","");if(root.isBlank()){context.complete();return;}
        var registries=context.getWorld().getRegistryManager();
        final java.util.List<String> maps;
        if(Boolean.getBoolean("sparkdlc.importBenchmarkAll")){
            try(var files=java.nio.file.Files.list(Path.of(root))){
                maps=files.filter(path->path.getFileName().toString().endsWith(".sparkmap"))
                        .map(path->path.getFileName().toString().replaceFirst("\\.sparkmap$","")).sorted().toList();
            }catch(java.io.IOException failure){throw new IllegalStateException(failure);}
            int expected=Integer.getInteger("sparkdlc.importBenchmarkExpectedCount",15);
            context.assertTrue(maps.size()==expected,"the converted bundle archive count differs from the conversion report: "+maps);
        }else maps=java.util.List.of("kongjianzhan","haiyangjidi");
        var done=CompletableFuture.runAsync(()->{
            for(String name:maps){
                try{var path=Path.of(root).resolve(name+".sparkmap");var before=java.nio.file.Files.readAllBytes(path);long start=System.nanoTime();
                    try(var archive=SlimeTemplateStore.openExternal(path)){long opened=System.nanoTime();var report=SlimeImportDiagnostics.inspect(archive,registries);long checked=System.nanoTime();
                        if(!report.getBoolean("checked"))throw new IllegalStateException("The semantic checker did not finish");
                        if(Boolean.getBoolean("sparkdlc.importBenchmarkAll"))SparkDLC.LOGGER.info("IMPORT_BUNDLE_COMPATIBILITY map={} blocking={} report={}",name,report.getBoolean("blocking"),report);
                        SparkDLC.LOGGER.info("IMPORT_SEMANTIC_BENCH map={} openMs={} inspectMs={} entries={} issues={} scanStats={}",name,(opened-start)/1e6,(checked-opened)/1e6,archive.entries().size(),report.getList("issues",10).size(),report.getCompound("scanStats"));
                    }
                    if(!java.util.Arrays.equals(before,java.nio.file.Files.readAllBytes(path)))throw new IllegalStateException("Benchmark changed its original package");
                }catch(Exception failure){throw new IllegalStateException(failure);}
            }
        });
        await(context,done,0);
    }
    private static void await(TestContext context,CompletableFuture<Void> done,int ticks){
        context.assertTrue(ticks<25000,"Semantic import benchmark did not finish");
        context.waitAndRun(1,()->{java.util.concurrent.locks.LockSupport.parkNanos(5_000_000L);if(done.isDone()){done.join();context.complete();}else await(context,done,ticks+1);});
    }
}
