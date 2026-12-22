package dev.caecorthus.sparkdlc.round.mapreset.slime;

import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import java.io.ByteArrayInputStream;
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
import java.util.Optional;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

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
    public static void validate(SlimeTemplateStore.Archive archive, NbtCompound metadata) throws IOException {
        validate(archive, metadata, null);
    }

    /** Only an installed template can have a local draft pinned to the same publication. */
    static void validate(SlimeTemplateStore.Archive archive, NbtCompound metadata,
                         @Nullable SlimeTemplateStore installed) throws IOException {
        SlimeMapEdits.DraftFile draft = null;
        var rows = metadata.getList("SharedAssets", NbtElement.COMPOUND_TYPE);
        int index = 0;
        for (var asset : descriptors(metadata)) {
            var row = rows.getCompound(index++);
            if (!archive.has(asset.entry())) throw new IOException("Missing map asset: " + asset.target());
            boolean art = asset.kind().equals("map_art");
            if (art && !asset.target().equals(metadata.getCompound("AssetPaths").getString(asset.entry())))
                throw new IOException("Map art has no instance-data binding: " + asset.target());
            var bytes = archive.read(asset.entry());
            if (matches(asset, bytes)) continue;
            // Older editors saved fresh map pixels with the import-time digest. Require independent proof
            // from the rebased local draft. A recheck changes only the probe, never the template or draft.
            // 旧版发布会沿用导入时的摘要。仅信任同版草稿里逐字节一致的地图画，复查不改磁盘文件。
            if (!art || installed == null) throw mismatch(asset);
            if (draft == null) {
                Path file = SlimeMapEdits.draftPath(installed, archive.mapId());
                if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) throw mismatch(asset);
                draft = SlimeMapEdits.readDraft(file, archive.mapId());
                if (draft == null || !archive.revision().equals(draft.baseRevision())) throw mismatch(asset);
            }
            var saved = draft.mutations().get(asset.entry());
            if (saved == null || !java.util.Arrays.equals(bytes, saved.orElse(null))) throw mismatch(asset);
            updateMapArt(row, bytes);
        }
        if (draft != null) descriptors(metadata); // Recheck the size budget after replacing stale lengths.
    }

    /** Update only map art actually written by the editor, keeping the original provenance fields. */
    static void refreshEditedMapArt(NbtCompound metadata, Map<String, Optional<byte[]>> changes) throws IOException {
        for (var value : metadata.getList("SharedAssets", NbtElement.COMPOUND_TYPE)) {
            var row = (NbtCompound) value;
            if (!"map_art".equals(row.getString("kind"))) continue;
            var change = changes.get(row.getString("archiveEntry"));
            if (change != null && change.isPresent()) updateMapArt(row, change.get());
        }
    }

    private static void updateMapArt(NbtCompound row, byte[] bytes) throws IOException {
        if (bytes.length > MAX_ASSET) throw new IOException("Map art exceeds the per-file byte budget");
        var state = NbtIo.readCompressed(new ByteArrayInputStream(bytes), NbtSizeTracker.of(MAX_ASSET));
        if (state.getCompound("data").getByteArray("colors").length != 128 * 128)
            throw new IOException("Invalid map pixels: " + row.getString("targetRelativePath"));
        row.putLong("size", bytes.length);
        row.putString("sha256", digest(bytes));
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
        var bytes = owner.archive().read(selected.entry());
        if (!matches(selected, bytes)) throw mismatch(selected);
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
    private static String digest(byte[] bytes) {
        try { return HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes)); }
        catch (java.security.NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }

    private static boolean matches(Asset asset, byte[] bytes) {
        return bytes.length == asset.size() && digest(bytes).equals(asset.digest());
    }

    private static IOException mismatch(Asset asset) {
        return new IOException("Map asset hash/length mismatch: " + asset.target());
    }
}
