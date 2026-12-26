package app.swipeup;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.MediaStore;
import java.time.*;
import java.io.*;
import java.security.*;
import java.util.*;
import static android.provider.MediaStore.MediaColumns.*;

class Library {
    Uri uri;
    String key, mime, month;
    long date, bytes;
    boolean video;
    static List<Library> scan(Context c) {
        List<Library> items = new ArrayList<>();
        for (boolean v : new boolean[]{false,true}) {
            Uri base = v ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI : MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
            try (Cursor rows = c.getContentResolver().query(base,
                new String[]{_ID,MIME_TYPE,DATE_TAKEN,DATE_ADDED,DATE_MODIFIED,SIZE,RELATIVE_PATH},
                IS_PENDING+"=0 AND "+SIZE+">0",null,null)) {
                while (rows != null && rows.moveToNext()) {
                    String path = rows.getString(6);
                    if ("Pictures/Swipeup/".equalsIgnoreCase(path) || "Movies/Swipeup/".equalsIgnoreCase(path)) continue;
                    Library x = new Library();
                    x.uri = ContentUris.withAppendedId(base,rows.getLong(0));
                    x.video = v;
                    x.mime = rows.getString(1);
                    x.date = rows.getLong(2);
                    x.bytes = rows.getLong(5);
                    if (x.date <= 0) x.date = rows.getLong(3)*1000;
                    x.month = YearMonth.from(Instant.ofEpochMilli(x.date).atZone(ZoneId.systemDefault())).toString();
                    x.key = x.uri+"-"+rows.getLong(4)+"-"+rows.getLong(5);
                    items.add(x);
                }
            } catch (SecurityException ignored) { /* Partial media permission */ }
        }
        items.sort((a,b)->Long.compare(b.date,a.date));
        return items;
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

    synchronized static boolean export(ContentResolver r, SharedPreferences prefs, Library x) throws Exception {
        String digest = stream(r,x.uri,null);
        String receipt = "copy-"+digest;
        String path = x.video ? "Movies/Swipeup/" : "Pictures/Swipeup/";
        Uri base = x.video ? MediaStore.Video.Media.getContentUri("external_primary")
                           : MediaStore.Images.Media.getContentUri("external_primary");
        boolean copied = false;
        if (!prefs.contains(receipt)) {
            String ext = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(x.mime);
            if (ext == null) throw new IOException("Unsupported format");
            String name = digest+"."+ext;
            try (Cursor rows = r.query(base,new String[]{_ID},RELATIVE_PATH+"=? AND "+DISPLAY_NAME+"=? AND "+IS_PENDING+"=0",new String[]{path,name},null)) {
                if (rows==null) throw new IOException();
                if (!rows.moveToFirst()) {
                    ContentValues values = new ContentValues();
                    values.put(DISPLAY_NAME,name);
                    values.put(MIME_TYPE,x.mime);
                    values.put(RELATIVE_PATH,path);
                    values.put(IS_PENDING,1);
                    Uri dest = Objects.requireNonNull(r.insert(base,values));
                    try {
                        try (OutputStream out = Objects.requireNonNull(r.openOutputStream(dest))) {
                            if (!digest.equals(stream(r,x.uri,out))) throw new IOException("File changed");
                        }
                        values.clear();
                        values.put(IS_PENDING,0);
                        if (r.update(dest,values,null,null)!=1) throw new IOException();
                        copied = true;
                    } catch (Exception e) {
                        // Only this newly created, unpublished output can be discarded.
                        r.delete(dest,null,null);
                        throw e;
                    }
                }
            }
        }
        SharedPreferences.Editor edit = prefs.edit().putBoolean(receipt,true).putInt(x.key,3);
        if (x.key.equals(prefs.getString("last",""))) edit.remove("last");
        edit.commit();
        return copied;
    }
}
