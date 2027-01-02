package app.swipeup;

import android.content.SharedPreferences;
import android.provider.MediaStore;
import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.*;
import java.util.*;

/** Organize goals span months until the next completed deletion batch. */
final class Goals {
    private static final String PHOTOS="goals.photos",TARGET="goals.target",
        REACHED="goals.reached",WINS="goals.wins",ROUND="goals.round",MARK="goals.mark:";
    private static final Random random=new Random();

    // Earlier releases only credited completed removals. Their pending photo
    // choices are still stored by MediaStore key, independent of access/filter.
    static void migrate(SharedPreferences prefs){
        final String migrated="goals.marksCounted";
        if(prefs.getBoolean(migrated,false))return;
        String prefix=Review.key(MediaStore.Images.Media.EXTERNAL_CONTENT_URI+"/",true);
        int pending=0;
        for(Map.Entry<String,?> entry:prefs.getAll().entrySet()){
            if(entry.getKey().startsWith(prefix)&&Integer.valueOf(Review.LEFT).equals(entry.getValue()))pending++;
        }
        SharedPreferences.Editor edit=prefs.edit().putBoolean(migrated,true);
        // Preserve the 1.9 -> 1.9.1 adjustment when upgrading directly.
        if(prefs.getInt(TARGET,0)==20&&prefs.getInt(PHOTOS,0)<20)edit.putInt(TARGET,21);
        adjust(prefs,edit,pending);
        edit.apply();
    }

    // A different month or a batch over the limit can still contain older marks.
    // Undoing one of those should never subtract from the new round. Pre-upgrade
    // marks belong to round zero, so they need no migration or library scan.
    static int markDelta(SharedPreferences prefs,SharedPreferences.Editor edit,Library item,
                         boolean organize,int before,int after){
        int delta=Review.markDelta(organize,item.video,before,after);
        if(delta==0)return 0;
        long round=prefs.getLong(ROUND,0);
        String key=MARK+item.key;
        if(delta>0)edit.putLong(key,round);
        else{
            edit.remove(key);
            if(prefs.getLong(key,0)!=round)return 0;
        }
        return delta;
    }

    static void deleted(SharedPreferences prefs,SharedPreferences.Editor edit,String key,boolean completed){
        edit.remove(MARK+key);
        if(completed){
            edit.putLong(ROUND,prefs.getLong(ROUND,0)+1)
                .remove(PHOTOS).remove(TARGET).remove(REACHED).remove(WINS);
        }
    }

    // Apply once per editor, in the same transaction as the review decisions.
    // Undo affects the total but never revokes prizes or rerolls the next target.
    static void adjust(SharedPreferences prefs,SharedPreferences.Editor edit,int delta){
        if(delta==0)return;
        int old=prefs.getInt(PHOTOS,0);
        int count=(int)Math.max(0,Math.min(Integer.MAX_VALUE,(long)old+delta));
        edit.putInt(PHOTOS,count);
        int goal=prefs.getInt(TARGET,Review.FIRST_GOAL);
        if(goal==20&&old<20)goal=21;
        if(count<goal||delta<0)return;
        // A one-time upgrade can include more than one milestone.
        int reached;
        do{
            reached=goal;
            goal=Review.nextGoal(reached,random);
        }while(goal<=count&&goal>reached);
        edit.putInt(REACHED,reached).putInt(TARGET,goal).putString(WINS,"pending");
    }

    static void update(Main s){
        int count=s.prefs.getInt(PHOTOS,0);
        int target=s.prefs.getInt(TARGET,Review.FIRST_GOAL);
        ImageView cup=s.findViewById(R.id.cup);
        int tier=Review.tier(count);
        if(!Integer.valueOf(tier).equals(cup.getTag())){
            cup.setTag(tier);
            cup.setImageResource(new int[]{R.drawable.bronze,R.drawable.silver,
                R.drawable.trophy,R.drawable.crystal}[tier]);
        }
        TextView label=s.findViewById(R.id.goalCount);
        label.setText(count+" / "+target);
        s.findViewById(R.id.goal).setContentDescription("Photo goals · "+count+" of "+target+" photos marked");
        ProgressBar bar=s.findViewById(R.id.goalBar);
        bar.setMax(target);
        bar.setProgress(count,true);
    }

    static void celebrate(Main s){
        if(!s.resumed||s.isFinishing()||s.isDestroyed()||!s.organize
                ||s.prefs.getString(WINS,"").isEmpty())return;
        s.goalNotice.show(s.prefs.getInt(TARGET,Review.FIRST_GOAL));
        s.prefs.edit().remove(WINS).apply();
    }

    static final class Notice {
        private final TextView panel;
        private final Runnable timeout=()->hide(true);
        private final int rise;
        Notice(Main s){
            panel=s.findViewById(R.id.goalNotice);
            rise=s.dp(32);
        }
        void show(int target){
            hide(false);
            // Keep the title and target on one baseline and scale them together.
            String title="Well done!";
            SpannableString text=new SpannableString(title+"  ·  Next goal "+target);
            text.setSpan(new StyleSpan(Typeface.BOLD),0,title.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            text.setSpan(new RelativeSizeSpan(1.3125f),0,title.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            panel.setText(text);
            panel.setAlpha(0);
            panel.setTranslationY(rise);
            panel.setVisibility(View.VISIBLE);
            panel.animate().alpha(1).translationY(0).setDuration(190)
                .setInterpolator(new DecelerateInterpolator()).start();
            panel.postDelayed(timeout,3600);
        }
        void hide(boolean animate){
            panel.removeCallbacks(timeout);
            panel.animate().cancel();
            if(animate&&panel.getVisibility()==View.VISIBLE){
                panel.animate().translationY(rise).alpha(0).setDuration(130)
                    .withEndAction(()->panel.setVisibility(View.GONE)).start();
            }else panel.setVisibility(View.GONE);
        }
    }
}
