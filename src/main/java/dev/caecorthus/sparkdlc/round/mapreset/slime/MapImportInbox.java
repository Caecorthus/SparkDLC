package dev.caecorthus.sparkdlc.round.mapreset.slime;

import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.util.Identifier;

/** Server-issued file identities for the flat, user-facing import inbox. */
final class MapImportInbox {
    private static final int MAX_FILES=128;
    private static final long STABLE_NANOS=250_000_000L;
    record Stamp(long size,String modified,String key) {
        static Stamp describe(Path path)throws IOException {var a=Files.readAttributes(path,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);return new Stamp(a.size(),a.lastModifiedTime().toString(),String.valueOf(a.fileKey()));}
        static Stamp of(Path path)throws IOException {
            var a=Files.readAttributes(path,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);
            if(!a.isRegularFile()||Files.isSymbolicLink(path))throw new IOException("The inbox input must be a regular file");
            return new Stamp(a.size(),a.lastModifiedTime().toString(),String.valueOf(a.fileKey()));
        }
    }
    record Entry(String token,Path path,Stamp stamp,long observed,Identifier map,String name,String kind,String digest,String state,String message) {
        Entry { name=bounded(name,160); message=bounded(message,512); }
        Entry state(String value,String reason){return new Entry(token,path,stamp,observed,map,name,kind,digest,value,reason==null?"":reason);}
        NbtCompound info(){
            var n=new NbtCompound();n.putString("token",token);n.putString("fileName",path.getFileName().toString());
            n.putString("kind",kind);n.putString("map",map==null?"":map.toString());n.putString("name",name);
            n.putString("state",state);n.putString("message",message);n.putLong("bytes",stamp.size());return n;
        }
    }
    private final ConcurrentHashMap<String,Entry> entries=new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Path,String> paths=new ConcurrentHashMap<>();
    private record Observation(Stamp stamp, long observed) { }
    private final ConcurrentHashMap<Path,Observation> bundles=new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String,NbtCompound> details=new ConcurrentHashMap<>();

    List<Entry> discover(Path root,SlimeTemplateStore store,Set<Identifier> known,List<String> waiting)throws IOException {
        Files.createDirectories(root);if(Files.isSymbolicLink(root))throw new IOException("The inbox must not be a symbolic link");
        List<Path> files;
        try(var stream=Files.list(root)){files=stream.filter(p->p.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".sparkmap")).sorted().limit(MAX_FILES+1).toList();}
        if(files.size()>MAX_FILES)throw new IOException("The inbox contains more than "+MAX_FILES+" map packages");
        var ready=new ArrayList<Entry>();
        for(var path:files){
            Stamp stamp;try{stamp=Stamp.of(path);}catch(IOException bad){failed(path,null,"archive",bad.getMessage());continue;}
            var previous=getPath(path);long now=System.nanoTime();
            if(previous!=null&&previous.stamp().equals(stamp)){
                if(!previous.state().equals("waiting")&&!previous.state().equals("ready"))continue;
                if(now-previous.observed()<STABLE_NANOS){waiting.add(path.getFileName().toString());continue;}
            }else{
                var initial=new Entry(token(path,stamp,""),path,stamp,now,null,path.getFileName().toString(),"archive","","waiting","Waiting for the file copy to finish");
                put(initial);waiting.add(path.getFileName().toString());continue;
            }
            if(SlimeImportValidator.templateCopyIncomplete(path)){waiting.add(path.getFileName().toString());continue;}
            Entry inspected = null;
            try(var archive=SlimeTemplateStore.openExternal(path)){
                var map=Identifier.tryParse(archive.mapId());if(map==null)throw new IOException("Invalid embedded map identity: "+archive.mapId());
                String digest=archive.contentIdentity();if(!stamp.equals(Stamp.of(path))){paths.remove(path);waiting.add(path.getFileName().toString());continue;}
                inspected = new Entry(previous.token(), path, stamp, now, map, map.getPath(), "archive", digest, "ready", "");
                String name=map.getPath();
                if(archive.has(SlimeSourceWorldIO.METADATA_ENTRY)){
                    var metadata=SlimeNbt.decode(archive.read(SlimeSourceWorldIO.METADATA_ENTRY));
                    String authored=metadata.getCompound("MapDefinition").getString("DisplayName");if(!authored.isBlank())name=authored;
                }
                var entry=new Entry(token(path,stamp,""),path,stamp,now,map,name,"archive",digest,"ready","");
                Path installed=store.existingTemplatePath(map.toString());
                if(Files.isRegularFile(installed,LinkOption.NOFOLLOW_LINKS)){
                    boolean same;try(var target=SlimeTemplateStore.openExternal(installed)){same=digest.equals(target.contentIdentity());}
                    entry=entry.state(same?"duplicate":"conflict",same?"This exact package is already installed":"This map ID already has different content; import a separate copy with a new ID");
                }else if(known.contains(map)){entry=entry.state("conflict","This map ID is already registered; choose a new ID for a separate copy");}
                put(entry);if(entry.state().equals("ready"))ready.add(entry);
            } catch (IOException | RuntimeException failure) {
                if (inspected != null) put(inspected.state("failed", message(failure)));
                else failed(path, null, "archive", message(failure));
            }
        }
        entries.forEach((token, entry) -> {
            if (Files.notExists(entry.path(), LinkOption.NOFOLLOW_LINKS)) forget(token);
        });
        return ready;
    }
    List<Entry> discoverBundles(Path root,SlimeTemplateStore store,Set<Identifier> known,List<String> waiting)throws IOException {
        List<Path> files;try(var stream=Files.list(root)){files=stream.filter(p->p.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".zip")).sorted().limit(MAX_FILES+1).toList();}
        if(files.size()>MAX_FILES)throw new IOException("Too many map bundles in the inbox");
        var ready = new ArrayList<Entry>();
        for(var path:files){
            Stamp stamp;try{stamp=Stamp.of(path);}catch(IOException bad){failed(path,null,"bundle",bad.getMessage());continue;}
            long now=System.nanoTime();
            Observation before=bundles.get(path);
            if(before == null || !stamp.equals(before.stamp())){
                removeBundleEntries(path);
                bundles.put(path, new Observation(stamp, now));
                put(new Entry(token(path,stamp,"zip"),path,stamp,now,null,path.getFileName().toString(),"bundle","","waiting","Waiting for the bundle copy to finish"));
                waiting.add(path.getFileName().toString());continue;
            }
            if(now-before.observed()<STABLE_NANOS){waiting.add(path.getFileName().toString());continue;}
            var existing = entries.values().stream().filter(e -> e.path().equals(path) && !e.state().equals("waiting")).toList();
            if (!existing.isEmpty()) {
                for (var entry : existing) {
                    if (!entry.state().equals("ready")) continue;
                    if (known.contains(entry.map()) || Files.exists(store.existingTemplatePath(entry.map().toString()), LinkOption.NOFOLLOW_LINKS)) {
                        put(entry.state("conflict", "The map ID already exists; choose a new ID for an independent copy"));
                    } else ready.add(entry);
                }
                continue;
            }
            try {
                var maps=MapBundleImports.probe(path);String digest=sha(path);
                if(!stamp.equals(Stamp.of(path))){bundles.remove(path, before);waiting.add(path.getFileName().toString());continue;}
                removeBundleEntries(path);
                for(var map:maps){
                    if(entries.size()>=MAX_FILES)throw new IOException("The inbox map catalogue exceeds "+MAX_FILES+" entries");
                    boolean exists=known.contains(map.sourceId())||Files.isRegularFile(store.existingTemplatePath(map.sourceId().toString()));
                    String key=token(path,stamp,map.sourceId().toString());
                    String reason=exists?"The map ID already exists; choose a new ID for an independent copy":String.join("; ",map.dependencies());
                    var entry = new Entry(key,path,stamp,now,map.sourceId(),map.displayName()==null?map.sourceId().getPath():map.displayName(),"bundle",digest,exists?"conflict":"ready",reason);
                    put(entry);
                    var detail=new NbtCompound();detail.putInt("minPlayers",map.minPlayers());detail.putInt("maxPlayers",map.maxPlayers());detail.putLong("uncompressedBytes",map.uncompressedBytes());detail.putInt("regionFiles",map.regionFiles());detail.putBoolean("votingEntryPresent",map.votingEntryPresent());
                    if(map.dimensionTypeId()!=null)detail.putString("dimensionType",map.dimensionTypeId());detail.putBoolean("dimensionTypeInlined",map.dimensionTypeInlined());details.put(key,detail);
                    if (!exists) ready.add(entry);
                }
            }catch(IOException|RuntimeException bad){
                ready.removeIf(entry -> entry.path().equals(path));
                removeBundleEntries(path);
                put(new Entry(token(path,stamp,"zip"),path,stamp,now,null,path.getFileName().toString(),"bundle","","failed",message(bad)));
            }
        }
        return ready;
    }
    void updateToken(String token, String state, String reason) {
        entries.computeIfPresent(token, (key, entry) -> entry.state(state, reason));
    }

    private void removeBundleEntries(Path path) {
        entries.forEach((token, entry) -> {
            if (entry.path().equals(path) && entries.remove(token, entry)) details.remove(token);
        });
    }

    /** Invalidate only the observation that was queued. A newer scan may already own this path. */
    void forget(String token) {
        Entry entry = entries.remove(token);
        if (entry == null) return;
        paths.remove(entry.path(), token);
        details.remove(token);
        if (entry.kind().equals("bundle")) {
            bundles.computeIfPresent(entry.path(), (path, seen) -> seen.stamp().equals(entry.stamp()) ? null : seen);
        }
    }

    Entry require(String token)throws IOException {
        Entry entry=entries.get(token);if(entry==null||!entry.stamp().equals(Stamp.of(entry.path())))throw new IOException("The source file changed; scan the inbox again");return entry;
    }
    private Entry getPath(Path path){String token=paths.get(path);return token==null?null:entries.get(token);}
    void failed(Path path,Identifier map,String kind,String reason){
        try{var stamp=Stamp.describe(path);var old=getPath(path);
            Identifier embedded=old==null?null:old.map();String digest=old==null?"":old.digest();
            if(old!=null && !old.stamp().equals(stamp)){embedded=null;digest="";}
            if(embedded==null)embedded=map;
            put(new Entry(token(path,stamp,""),path,stamp,System.nanoTime(),embedded,old==null?path.getFileName().toString():old.name(),kind,digest,"failed",reason==null?"Import failed":reason));
        }catch(IOException absent){/* A removed input has no actionable record. */}
    }
    NbtList snapshot(java.util.function.Predicate<Identifier> canRestore) {
        var result = new NbtList();
        entries.values().stream().sorted(Comparator.comparing((Entry e) -> e.path().getFileName().toString())
                .thenComparing(e -> e.map() == null ? "" : e.map().toString())).limit(MAX_FILES).forEach(entry -> {
            var tag = entry.info();
            // Offer an explicit import only in the response. A periodic scan must never undo a deletion.
            // 只在回给管理员的列表里提供重导按钮，周期扫描保留删除结果。
            if (entry.map() != null && switch (entry.state()) {
                case "conflict", "duplicate", "imported", "blocked" -> canRestore.test(entry.map());
                default -> false;
            }) {
                tag.putString("state", "ready");
                tag.putString("message", "");
                tag.putBoolean("reimport", true);
            }
            var detail = details.get(entry.token());
            if (detail != null) tag.put("bundle", detail.copy());
            result.add(tag);
        });
        return result;
    }
    void clear(){entries.clear();paths.clear();bundles.clear();details.clear();}
    private void put(Entry e){if(e.kind().equals("bundle")){entries.put(e.token(),e);return;}String old=paths.put(e.path(),e.token());if(old!=null&&!old.equals(e.token()))entries.remove(old);entries.put(e.token(),e);}
    private static String token(Path path,Stamp stamp,String map){return hash((path.toAbsolutePath().normalize()+"|"+stamp+"|"+map).getBytes(java.nio.charset.StandardCharsets.UTF_8));}
    static String sha(Path path)throws IOException{
        try(var in=Files.newInputStream(path)){var digest=MessageDigest.getInstance("SHA-256");var buffer=new byte[65536];int n;while((n=in.read(buffer))>=0)if(n>0)digest.update(buffer,0,n);return HexFormat.of().formatHex(digest.digest());}
        catch(java.security.NoSuchAlgorithmException impossible){throw new AssertionError(impossible);}
    }
    private static String hash(byte[] bytes){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));}catch(java.security.NoSuchAlgorithmException impossible){throw new AssertionError(impossible);}}
    private static String bounded(String value,int limit){return value==null?"":value.length()>limit?value.substring(0,limit):value;}
    private static String message(Throwable failure){return failure.getMessage()==null?failure.getClass().getSimpleName():failure.getMessage();}
}
