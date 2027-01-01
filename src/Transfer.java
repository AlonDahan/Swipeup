package app.swipeup;

import android.app.*;
import android.content.*;
import android.net.Uri;
import java.io.*;
import java.util.*;

/** A portable text file contains only content fingerprints and reversible choices. */
final class Transfer {
    static final int EXPORT=207,IMPORT=208;
    static final String HEADER="Swipeup decisions v1";
    static void pick(Main s,boolean export){
        Intent picker=new Intent(export?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType(export?"text/plain":"*/*");
        if(export)picker.putExtra(Intent.EXTRA_TITLE,"Swipeup-decisions.txt");
        try{s.startActivityForResult(picker,export?EXPORT:IMPORT);}
        catch(ActivityNotFoundException e){s.notice("No document picker available.");}
    }
    static void run(Main s,Uri uri,boolean export){
        s.busy=true;s.showStatus("Checking file contents…");
        List<Library> entries=new ArrayList<>(s.all);
        Main.io.execute(()->{
            try{
                if(export)write(s,uri,entries);else read(s,uri,entries);
            }catch(Exception e){s.runOnUiThread(()->{
                if(!s.isDestroyed()){s.busy=false;s.notice("Could not transfer decisions. Check the file and media access.");s.refresh();}
            });}
        });
    }
    static String fingerprint(Main s,Library item) throws Exception{
        if(!item.unchanged(s.getContentResolver()))throw new IOException();
        String hash=Library.stream(s.getContentResolver(),item.uri,null);
        if(!item.unchanged(s.getContentResolver()))throw new IOException();
        return hash;
    }
    private static void write(Main s,Uri uri,List<Library> entries)throws Exception{
        Map<String,String> decisions=new LinkedHashMap<>();
        Set<Long> wanted=new HashSet<>();
        for(Library x:entries)if(s.prefs.getInt(x.key,0)!=0||s.prefs.getInt(Review.key(x.key,true),0)!=0)wanted.add(x.bytes);
        for(Library x:entries){
            if(!wanted.contains(x.bytes))continue;
            int sort=s.prefs.getInt(Review.key(x.key,true),0)==Review.RIGHT?Review.RIGHT:0;
            int backup=s.prefs.getInt(x.key,0);
            if(backup==Review.EXPORTED)backup=0;
            String id=fingerprint(s,x);
            String row=Review.portable(sort,backup)?x.bytes+" "+sort+" "+backup:"";
            if(decisions.containsKey(id))row="";
            decisions.put(id,row);
        }
        int count=0;
        try(BufferedWriter out=new BufferedWriter(new OutputStreamWriter(s.getContentResolver().openOutputStream(uri,"wt"),"UTF-8"))){
            out.write(HEADER);out.newLine();
            for(Map.Entry<String,String> e:decisions.entrySet()){
                if(e.getValue().isEmpty())continue;
                out.write(e.getKey()+" "+e.getValue());out.newLine();count++;
            }
        }
        final int n=count;
        s.runOnUiThread(()->{if(!s.isDestroyed()){s.busy=false;s.notice(n+" matched decisions exported. No deletion marks or media.");s.refresh();}});
    }
    private static void read(Main s,Uri uri,List<Library> entries)throws Exception{
        Map<String,int[]> decisions=new HashMap<>();
        Set<Long> sizes=new HashSet<>();
        try(BufferedReader in=new BufferedReader(new InputStreamReader(s.getContentResolver().openInputStream(uri),"UTF-8"))){
            if(!HEADER.equals(in.readLine()))throw new IOException();
            String line;
            while((line=in.readLine())!=null){
                if(line.length()>100||decisions.size()>=200000)throw new IOException();
                String[] row=line.split(" ");
                if(row.length!=4||!row[0].matches("[0-9a-f]{64}")||decisions.containsKey(row[0]))throw new IOException();
                int sort=Integer.parseInt(row[2]),backup=Integer.parseInt(row[3]);
                if(!Review.portable(sort,backup))throw new IOException();
                sizes.add(Long.parseLong(row[1]));
                decisions.put(row[0],new int[]{sort,backup});
            }
        }
        Map<String,Library> matches=new HashMap<>();
        for(Library x:entries)if(sizes.contains(x.bytes)){
            String id=fingerprint(s,x);
            if(decisions.containsKey(id))matches.put(id,matches.containsKey(id)?null:x);
        }
        Map<String,Integer> changes=new HashMap<>();
        int approvals=0;
        for(Map.Entry<String,Library> e:matches.entrySet()){
            Library x=e.getValue();
            if(x==null)continue;
            int[] values=decisions.get(e.getKey());
            String key=Review.key(x.key,true);
            if(values[0]==Review.RIGHT&&!s.prefs.contains(key))changes.put(key,Review.RIGHT);
            if(values[1]!=0&&!x.stored&&!s.prefs.contains(x.key)&&s.prefs.getInt(key,0)!=Review.LEFT){
                changes.put(x.key,values[1]);
                if(values[1]==Review.RIGHT)approvals++;
            }
        }
        final int n=approvals;
        s.runOnUiThread(()->{
            if(s.isDestroyed())return;
            s.busy=false;s.showStatus("");
            if(changes.isEmpty()){s.notice("No new, uniquely matched decisions.");s.refresh();return;}
            new AlertDialog.Builder(s).setTitle("Restore "+changes.size()+" choices?")
                .setMessage(n+" pending backup approvals. Existing decisions are kept. No files are copied, moved or deleted.")
                .setNegativeButton("Cancel",null).setPositiveButton("Restore",(d,i)->{
                    SharedPreferences.Editor edit=s.prefs.edit();
                    for(Map.Entry<String,Integer> e:changes.entrySet())if(!s.prefs.contains(e.getKey()))edit.putInt(e.getKey(),e.getValue());
                    edit.apply();s.refresh();
                }).show();
        });
    }
}
