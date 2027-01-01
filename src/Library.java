package app.swipeup;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import java.time.*;
import java.io.*;
import java.security.*;
import java.util.*;
import static android.provider.MediaStore.MediaColumns.*;

class Library {
    Uri uri;
    String key, mime, month, name, path, digest;
    long date, bytes, modified, generation;
    boolean video, inFolder, duplicate, stored, missing;

    static final boolean MODERN = Build.VERSION.SDK_INT>=30;
    static String folder(boolean video){ return video ? "Movies/Swipeup/" : "Pictures/Swipeup/"; }
    static boolean destination(String path){
        return folder(false).equalsIgnoreCase(path) || folder(true).equalsIgnoreCase(path);
    }
    static final class Catalog {
        final List<Library> items = new ArrayList<>();
        final Map<Uri,Library> rows=new LinkedHashMap<>();
        final Set<String> stored = new HashSet<>();
        final Set<Long> uncertain = new HashSet<>();
    }

    static boolean readable(Context c,boolean video){
        String permission=Build.VERSION.SDK_INT>=33
            ?(video?android.Manifest.permission.READ_MEDIA_VIDEO:android.Manifest.permission.READ_MEDIA_IMAGES)
            :android.Manifest.permission.READ_EXTERNAL_STORAGE;
        return c.checkSelfPermission(permission)==android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    private static Uri volumeUri(boolean video,String volume,long id){
        return ContentUris.withAppendedId(video?MediaStore.Video.Media.getContentUri(volume)
                :MediaStore.Images.Media.getContentUri(volume),id);
    }

    // Never share mutable duplicate flags between the background scan and the UI.
    private Library metadata(){
        Library x=new Library();
        x.uri=uri;x.key=key;x.mime=mime;x.month=month;x.name=name;x.path=path;
        x.date=date;x.bytes=bytes;x.modified=modified;x.generation=generation;
        x.video=video;x.inFolder=inFolder;
        return x;
    }

    static Catalog scan(Context context,SharedPreferences prefs){
        return scan(context,prefs,null);
    }

    // Reconcile IDs on Android 11+ to detect removals and revoked grants, then
    // query full metadata only for rows whose MediaStore generation changed.
    static Catalog scan(Context context,SharedPreferences prefs,Catalog prior){
        Catalog catalog=new Catalog();
        ContentResolver r=context.getContentResolver();
        String filter=IS_PENDING+"=0 AND "+SIZE+">0"+(MODERN?" AND "+IS_TRASHED+"=0":"");
        for(boolean video:new boolean[]{false,true}){
            Uri base=video?MediaStore.Video.Media.EXTERNAL_CONTENT_URI:MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
            try{
                if(!MODERN||prior==null){
                    readRows(r,base,video,filter,catalog);
                    continue;
                }
                Set<Long> changed=new LinkedHashSet<>();
                try(Cursor ids=r.query(base,new String[]{_ID,VOLUME_NAME,GENERATION_MODIFIED},filter,null,null)){
                    if(ids==null)throw new IllegalStateException("MediaStore unavailable");
                    while(ids.moveToNext()){
                        long id=ids.getLong(0);
                        Uri uri=volumeUri(video,ids.getString(1),id);
                        Library old=prior.rows.get(uri);
                        if(old!=null&&old.generation==ids.getLong(2))catalog.rows.put(uri,old.metadata());
                        else changed.add(id);
                    }
                }
                List<String> batch=new ArrayList<>();
                for(Long id:changed){
                    batch.add(id.toString());
                    if(batch.size()==400){
                        readRows(r,base,video,filter+" AND "+_ID+" IN ("+String.join(",",batch)+")",catalog);
                        batch.clear();
                    }
                }
                if(!batch.isEmpty())readRows(r,base,video,filter+" AND "+_ID+" IN ("+String.join(",",batch)+")",catalog);
            }catch(SecurityException denied){
                catalog.rows.values().removeIf(x->x.video==video);
            }
        }
        Map<Long,List<Library>> sizes=new HashMap<>();
        for(Library x:catalog.rows.values()){
            sizes.computeIfAbsent(x.bytes,k->new ArrayList<>()).add(x);
            if(!x.inFolder)catalog.items.add(x);
        }
        // A unique size cannot have an exact duplicate. Hash only collision groups.
        SharedPreferences cache=context.getSharedPreferences("fingerprints",0);
        SharedPreferences.Editor writes=cache.edit();
        for(List<Library> group:sizes.values()){
            if(group.size()<2)continue;
            Map<String,Library> best=new HashMap<>();
            for(Library x:group){
                String stamp=x.key+"@"+x.generation;
                String digest=cache.getString(stamp,null);
                if(digest==null){
                    try{
                        digest=stream(r,x.uri,null);
                        writes.putString(stamp,digest);
                    }catch(Exception unavailable){
                        if(x.inFolder)catalog.uncertain.add(x.bytes);
                        continue;
                    }
                }
                x.digest=digest;
                if(x.inFolder)catalog.stored.add(digest);
                Library old=best.get(digest);
                if(old==null || x.priority(prefs)>old.priority(prefs)
                        || (x.priority(prefs)==old.priority(prefs)&&x.key.compareTo(old.key)<0)){
                    if(old!=null)old.duplicate=true;
                    best.put(digest,x);
                }else x.duplicate=true;
            }
        }
        boolean images=readable(context,false),videos=readable(context,true);
        for(Library x:catalog.items){
            x.stored=x.digest!=null && catalog.stored.contains(x.digest);
            x.missing=prefs.getInt(x.key,0)==Review.EXPORTED && !x.stored
                && (x.video?videos:images) && !catalog.uncertain.contains(x.bytes)
                && (sizes.get(x.bytes).size()==1||x.digest!=null);
        }
        writes.apply();
        catalog.items.sort((a,b)->{
            int order=Long.compare(b.date,a.date);
            return order!=0?order:a.key.compareTo(b.key);
        });
        return catalog;
    }
    private static void readRows(ContentResolver resolver,Uri base,boolean video,String filter,Catalog catalog){
        String[] columns={_ID,MIME_TYPE,DATE_TAKEN,DATE_ADDED,DATE_MODIFIED,SIZE,RELATIVE_PATH,
                          DISPLAY_NAME,VOLUME_NAME,MODERN?GENERATION_MODIFIED:DATE_ADDED};
        try(Cursor rows=resolver.query(base,columns,filter,null,null)){
            if(rows==null)throw new IllegalStateException("MediaStore unavailable");
            while(rows.moveToNext()){
                Library x=new Library();
                long id=rows.getLong(0);
                x.uri=volumeUri(video,rows.getString(8),id);
                x.video=video;
                x.generation=rows.getLong(9);
                x.mime=rows.getString(1);
                x.date=rows.getLong(2);
                if(x.date<=0)x.date=rows.getLong(3)*1000;
                x.month=YearMonth.from(Instant.ofEpochMilli(x.date).atZone(ZoneId.systemDefault())).toString();
                x.modified=rows.getLong(4);
                x.bytes=rows.getLong(5);
                x.path=rows.getString(6);
                x.name=rows.getString(7);
                x.inFolder=destination(x.path);
                x.key=ContentUris.withAppendedId(base,id)+"-"+x.modified+"-"+x.bytes;
                catalog.rows.put(x.uri,x);
            }
        }
    }
    private int priority(SharedPreferences prefs){
        return Review.priority(inFolder,prefs.getInt(key,0));
    }

    // Reject stale media IDs and items that changed after the user saw them.
    boolean unchanged(ContentResolver r){
        String[] cols={SIZE,DATE_MODIFIED,RELATIVE_PATH,DISPLAY_NAME,MODERN?GENERATION_MODIFIED:DATE_ADDED};
        try(Cursor row=r.query(uri,cols,null,null,null)){
            return row!=null && row.moveToFirst() && row.getLong(0)==bytes && row.getLong(1)==modified
                && Objects.equals(path,row.getString(2)) && !destination(row.getString(2))
                && Objects.equals(name,row.getString(3)) && generation==row.getLong(4);
        }catch(RuntimeException e){return false;}
    }
    // Only keep a receipt for the exact MediaStore row that we sent to Trash.
    // Android changes its name and generation when trashing a file. A restore,
    // edit or second trash operation invalidates the receipt.
    long trashGeneration(ContentResolver r,boolean trashed,long added){
        if(!MODERN)return -1;
        android.os.Bundle args=new android.os.Bundle();
        args.putInt(MediaStore.QUERY_ARG_MATCH_TRASHED,MediaStore.MATCH_INCLUDE);
        String[] cols={IS_TRASHED,GENERATION_ADDED,GENERATION_MODIFIED,SIZE,IS_PENDING};
        try(Cursor c=r.query(uri,cols,args,null)){
            if(c==null||!c.moveToFirst()||c.getInt(0)!=(trashed?1:0)
                    ||c.getLong(3)!=bytes||c.getInt(4)!=0)return -1;
            if(!trashed)return c.getLong(2)==generation?c.getLong(1):-1;
            return added>=0&&c.getLong(1)==added?c.getLong(2):-1;
        }catch(RuntimeException inaccessible){return -1;}
    }

    static String stream(ContentResolver r, Uri uri, OutputStream out) throws Exception {
        MessageDigest hash = MessageDigest.getInstance("SHA-256");
        try (InputStream in = r.openInputStream(uri)) {
            byte[] buf = new byte[131072];
            int n;
            while ((n=in.read(buf)) != -1) {
                hash.update(buf,0,n);
                if (out!=null) out.write(buf,0,n);
            }
        }
        StringBuilder name = new StringBuilder();
        for (byte b : hash.digest()) name.append(String.format(Locale.ROOT,"%02x",b & 255));
        return name.toString();
    }

    Uri copy(ContentResolver r,String hash,boolean verify) throws Exception {
        Uri base = video ? MediaStore.Video.Media.getContentUri("external_primary")
                         : MediaStore.Images.Media.getContentUri("external_primary");
        String ext=android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mime);
        if(ext==null)throw new IOException("Unsupported format");
        ContentValues values=new ContentValues();
        values.put(DISPLAY_NAME,hash+"."+ext);
        values.put(MIME_TYPE,mime);
        values.put(RELATIVE_PATH,folder(video));
        values.put(IS_PENDING,1);
        Uri dest=Objects.requireNonNull(r.insert(base,values));
        try{
            try(OutputStream out=Objects.requireNonNull(r.openOutputStream(dest))){
                if(!hash.equals(stream(r,uri,out)))throw new IOException("File changed");
            }
            if(verify && !hash.equals(stream(r,dest,null)))throw new IOException("Copy verification failed");
            values.clear();
            values.put(IS_PENDING,0);
            if(r.update(dest,values,null,null)!=1)throw new IOException();
            return dest;
        }catch(Exception e){
            // Only discard this unfinished output, never the source.
            r.delete(dest,null,null);
            throw e;
        }
    }

    boolean safeToRemoveOriginal(ContentResolver r, Uri dest, String hash){
        if(video || inFolder || dest==null || dest.equals(uri) || !unchanged(r))return false;
        String[] cols={RELATIVE_PATH,IS_PENDING,SIZE,MODERN?IS_TRASHED:IS_PENDING};
        try(Cursor row=r.query(dest,cols,null,null,null)){
            return row!=null && row.moveToFirst() && folder(false).equalsIgnoreCase(row.getString(0))
                && row.getInt(1)==0 && row.getLong(2)==bytes && row.getInt(3)==0
                && hash.equals(stream(r,dest,null)) && hash.equals(stream(r,uri,null)) && unchanged(r);
        }catch(Exception unavailable){return false;}
    }

    void move(ContentResolver r) throws IOException {
        ContentValues values=new ContentValues();
        values.put(RELATIVE_PATH,folder(video));
        if(r.update(uri,values,null,null)!=1)throw new IOException("Move failed");
        try(Cursor row=r.query(uri,new String[]{RELATIVE_PATH},null,null,null)){
            if(row==null || !row.moveToFirst() || !folder(video).equalsIgnoreCase(row.getString(0)))
                throw new IOException("Could not verify move");
        }
    }
}
