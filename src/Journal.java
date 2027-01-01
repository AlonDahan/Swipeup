package app.swipeup;

import android.content.*;
import java.util.*;

/** Persist before any side effect. Only a new, confirmed review may retry work. */
final class Journal {
    final SharedPreferences log;
    Journal(Context context){log=context.getSharedPreferences("operation",0);}
    boolean begin(Batch.Action action,List<Library> selection){
        Set<String> keys=new HashSet<>();
        for(Library item:selection)keys.add(item.key);
        return log.edit().clear().putString("action",action.name()).putBoolean("running",true)
            .putStringSet("selected",keys).commit();
    }
    void record(String key,boolean success){
        log.edit().putString("result:"+key,success?"ok":"failed").commit();
    }
    void finish(String summary){
        log.edit().putString("summary",summary).putBoolean("running",false).apply();
    }
    String action(){return log.getString("action","");}
    boolean interrupted(){return log.getBoolean("running",false);}
    Set<String> unfinished(){
        Set<String> keys=new HashSet<>(log.getStringSet("selected",Collections.emptySet()));
        keys.removeIf(key->"ok".equals(log.getString("result:"+key,"")));
        return keys;
    }
    String report(){
        if(action().isEmpty())return "No operations yet.";
        int ok=0,failed=0,unknown=0;
        for(String key:log.getStringSet("selected",Collections.emptySet())){
            String result=log.getString("result:"+key,"");
            if("ok".equals(result))ok++;
            else if("failed".equals(result))failed++;
            else unknown++;
        }
        return action()+" · "+(interrupted()?"Interrupted":log.getString("summary",""))
                +"\n\nCompleted or already present: "+ok+"\nFailed: "+failed
                +"\nUnconfirmed or canceled: "+unknown
                +"\n\nOnly unchanged, accessible pending files can be reviewed again. No automatic retry.";
    }
}
