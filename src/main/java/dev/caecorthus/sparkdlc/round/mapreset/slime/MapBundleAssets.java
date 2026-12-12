package dev.caecorthus.sparkdlc.round.mapreset.slime;

import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.util.Identifier;

/** Content-addressed furniture files stay in their native instance, not the persistent lobby. */
public final class MapBundleAssets {
    private static final long MAX_ASSET=16L*1024*1024,MAX_TOTAL=128L*1024*1024;
    private record Asset(String kind,String entry,String target,String digest,long size) {
        String hash(){return target.substring(target.lastIndexOf('/')+1,target.length()-4);}
    }
    private record Owner(Path directory,SlimeTemplateStore.Archive archive,List<Asset> assets) { }
    private static final Map<Path,Owner> OWNERS=new HashMap<>();
    private MapBundleAssets(){ }

    private static List<Asset> descriptors(NbtCompound metadata)throws IOException{
        var list=metadata.getList("SharedAssets",NbtElement.COMPOUND_TYPE);if(list.size()>512)throw new IOException("Too many shared map assets");
        var result=new ArrayList<Asset>();long total=0;var destinations=new java.util.HashSet<String>();
        for(var value:list){var tag=(NbtCompound)value;String kind=tag.getString("kind"),entry=tag.getString("archiveEntry"),target=tag.getString("targetRelativePath"),digest=tag.getString("sha256");long size=tag.getLong("size");
            boolean valid=kind.equals("map_art")&&target.matches("data/map_[0-9]+[.]dat")&&entry.equals("assets/"+target)
                    ||kind.equals("furniture_design")&&target.matches("immersive_furniture/hash/[0-9a-f]{64}[.]nbt")&&entry.equals("shared/"+target);
            if(!valid||!digest.matches("[0-9a-f]{64}")||size<0||size>MAX_ASSET||!destinations.add(target))throw new IOException("Invalid or conflicting shared asset: "+target);
            total+=size;if(total>MAX_TOTAL)throw new IOException("Shared assets exceed the per-map byte budget");result.add(new Asset(kind,entry,target,digest,size));
        }return List.copyOf(result);
    }
    public static void validate(SlimeTemplateStore.Archive archive,NbtCompound metadata)throws IOException{
        for(var asset:descriptors(metadata)){if(!archive.has(asset.entry()))throw new IOException("Missing map asset: "+asset.target());var bytes=archive.read(asset.entry());verify(asset,bytes);
            if(asset.kind().equals("map_art")&&!asset.target().equals(metadata.getCompound("AssetPaths").getString(asset.entry())))throw new IOException("Map art has no instance-data binding: "+asset.target());
        }
    }
    public static synchronized void attach(Path directory,SlimeTemplateStore.Archive archive,NbtCompound metadata)throws IOException{
        Path key=directory.toAbsolutePath().normalize();var assets=descriptors(metadata);
        for(var asset:assets)if(asset.kind().equals("furniture_design"))for(var owner:OWNERS.values())for(var existing:owner.assets())
            if(existing.kind().equals("furniture_design")&&existing.hash().equals(asset.hash())&&!existing.digest().equals(asset.digest()))throw new IOException("Conflicting furniture design hash: "+asset.hash());
        OWNERS.put(key,new Owner(key,archive,assets));
    }
    public static synchronized void detach(Path directory){OWNERS.remove(directory.toAbsolutePath().normalize());}
    public static synchronized boolean hasFurniture(Identifier id){return find(id)!=null;}
    private static Owner find(Identifier id){
        if(id==null||!id.getNamespace().equals("hash")||!id.getPath().matches("[0-9a-f]{64}"))return null;
        for(var owner:OWNERS.values())for(var asset:owner.assets())if(asset.kind().equals("furniture_design")&&asset.hash().equals(id.getPath()))return owner;return null;
    }
    public static synchronized Path furnitureFile(Identifier id)throws IOException{
        var owner=find(id);if(owner==null)return null;Asset selected=owner.assets().stream().filter(a->a.kind().equals("furniture_design")&&a.hash().equals(id.getPath())).findFirst().orElseThrow();
        var bytes=owner.archive().read(selected.entry());verify(selected,bytes);
        Path root=owner.directory().resolve("bundle-assets");Path hashes=root.resolve("furniture-hash");
        if(Files.isSymbolicLink(owner.directory())||Files.isSymbolicLink(root)||Files.isSymbolicLink(hashes))throw new IOException("Unsafe furniture cache directory");
        Files.createDirectories(hashes);Path target=hashes.resolve(id.getPath()+".nbt");
        if(Files.exists(target,LinkOption.NOFOLLOW_LINKS)){
            if(Files.isSymbolicLink(target)||!Files.isRegularFile(target,LinkOption.NOFOLLOW_LINKS)||!selected.digest().equals(MapImportInbox.sha(target)))throw new IOException("Furniture cache content conflict");return target;
        }
        Path temporary=Files.createTempFile(hashes,"design-",".tmp");
        try{Files.write(temporary,bytes);try{Files.move(temporary,target,StandardCopyOption.ATOMIC_MOVE);}catch(java.nio.file.AtomicMoveNotSupportedException noAtomic){Files.move(temporary,target);}}
        finally{Files.deleteIfExists(temporary);}return target;
    }
    private static void verify(Asset asset,byte[] bytes)throws IOException{
        try{String hash=HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));if(bytes.length!=asset.size()||!hash.equals(asset.digest()))throw new IOException("Map asset hash/length mismatch: "+asset.target());}
        catch(java.security.NoSuchAlgorithmException impossible){throw new AssertionError(impossible);}
    }
}
