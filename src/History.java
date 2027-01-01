package app.swipeup;

import android.content.SharedPreferences;

/** Newest first. Each mode has its own stack. v1.6 stored a single key. */
final class History {
    static String get(SharedPreferences p,boolean mode){
        return p.getString(Review.last(mode),"");
    }
    static void save(SharedPreferences.Editor edit,boolean mode,String history){
        if(history.isEmpty())edit.remove(Review.last(mode));
        else edit.putString(Review.last(mode),history);
    }
    static void remove(SharedPreferences p,SharedPreferences.Editor edit,boolean mode,String key){
        save(edit,mode,Review.forget(get(p,mode),key));
    }
    static boolean conflict(SharedPreferences p,String key){
        return Review.conflict(p.getInt(Review.key(key,true),0),p.getInt(key,0));
    }
}
