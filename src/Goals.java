package app.swipeup;

import android.content.SharedPreferences;
import android.provider.MediaStore;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.style.ForegroundColorSpan;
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

    private static int target(SharedPreferences prefs){
        return Math.min(Review.LIMIT,prefs.getInt(TARGET,Review.FIRST_GOAL));
    }

    // Apply once per editor, in the same transaction as the review decisions.
    // Undo affects the total but never revokes prizes or rerolls the next target.
    static void adjust(SharedPreferences prefs,SharedPreferences.Editor edit,int delta){
        if(delta==0)return;
        int old=prefs.getInt(PHOTOS,0);
        int count=(int)Math.max(0,Math.min(Integer.MAX_VALUE,(long)old+delta));
        edit.putInt(PHOTOS,count);
        int goal=target(prefs);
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
        boolean full=s.atLimit();
        int count=full?Review.LIMIT:Math.min(Review.LIMIT,s.prefs.getInt(PHOTOS,0));
        int target=full?Review.LIMIT:target(s.prefs);
        ImageView cup=s.findViewById(R.id.cup);
        int tier=Review.tier(count);
        if(!Integer.valueOf(tier).equals(cup.getTag())){
            cup.setTag(tier);
            cup.setColorFilter(new int[]{0xffb35a21,0xff546d88,0xff9b6a00,0xff7143d1}[tier]);
        }
        TextView label=s.findViewById(R.id.goalCount);
        label.setText(count+(target>=100?"/":" / ")+target);
        s.findViewById(R.id.goal).setContentDescription(full?"Top score · 500 of 500 items marked":"Photo goals · "+count+" of "+target+" photos marked");
        ProgressBar bar=s.findViewById(R.id.goalBar);
        bar.setMax(target);
        bar.setProgress(count,true);
    }

    static void celebrate(Main s){
        if(!s.resumed||s.isFinishing()||s.isDestroyed()||!s.organize
                ||s.prefs.getString(WINS,"").isEmpty())return;
        if(!s.atLimit()&&s.prefs.getInt(PHOTOS,0)<Review.LIMIT)s.goalNotice.show(target(s.prefs));
        s.prefs.edit().remove(WINS).apply();
    }

    static final class Notice {
        private static final String STYLE="goals.style";
        private static final String[] STYLES={"Lagoon","Midnight","Pearl"};
        private final Main screen;
        private final TextView panel;
        private final Confetti confetti;
        private final Runnable timeout=()->hide(true);
        private final int rise;
        Notice(Main s){
            screen=s;
            panel=s.findViewById(R.id.goalNotice);
            confetti=s.findViewById(R.id.confetti);
            rise=s.dp(18);
        }
        private int style(){return screen.prefs.getInt(STYLE,0);}
        String styleName(){return STYLES[style()];}
        void chooseStyle(){
            new android.app.AlertDialog.Builder(screen).setTitle("Goal banner")
                .setSingleChoiceItems(STYLES,style(),(dialog,i)->{
                    screen.prefs.edit().putInt(STYLE,i).apply();
                    dialog.dismiss();
                    if(screen.atLimit())showLimit();
                    else show(target(screen.prefs));
                }).setNegativeButton("Cancel",null).show();
        }
        void show(int target){show("Well done!","Next goal "+target);}
        void showLimit(){show("Top score!","500 / 500");}
        private void show(String title,String detail){
            hide(false);
            int style=style();
            boolean night=style==1, pearl=style==2;
            int[] colors=night?new int[]{0xff091943,0xff113463,0xff006876}:
                pearl?new int[]{0xffffffff,0xfff6fffd,0xffd6fff7}:
                new int[]{screen.getColor(R.color.mint),screen.getColor(R.color.aqua),0xff28c1cf};
            GradientDrawable background=new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,colors);
            background.setCornerRadius(screen.dp(night?17:pearl?22:32));
            if(pearl)background.setStroke(screen.dp(1),0xffa1f2e2);
            panel.setBackground(background);
            panel.setTextColor(night?0xffffffff:Main.INK);
            Drawable icon=screen.getDrawable(R.drawable.trophy).mutate();
            icon.setTint(night?0xffffd373:pearl?0xff00827b:Main.INK);
            panel.setCompoundDrawablesWithIntrinsicBounds(icon,null,null,null);

            // Scale both parts on a single baseline even at compact display widths.
            String separator="  ·  ";
            SpannableString text=new SpannableString(title+separator+detail);
            int end=text.length(),start=title.length()+separator.length();
            text.setSpan(new StyleSpan(Typeface.BOLD),0,title.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            text.setSpan(new RelativeSizeSpan(1.28f),0,title.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            text.setSpan(new ForegroundColorSpan(night?0xff71ffda:pearl?0xff006f6c:Main.INK),
                    start,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            int number=detail.startsWith("Next goal ")?start+"Next goal ".length():start;
            text.setSpan(new StyleSpan(Typeface.BOLD),number,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            text.setSpan(new RelativeSizeSpan(1.16f),number,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            panel.setText(text);
            panel.setAlpha(0);
            panel.setTranslationY(rise);
            panel.setVisibility(View.VISIBLE);
            panel.animate().alpha(1).translationY(0).setDuration(190)
                .setInterpolator(new DecelerateInterpolator()).start();
            confetti.burst(panel);
            panel.postDelayed(timeout,5500);
        }
        void hide(boolean animate){
            panel.removeCallbacks(timeout);
            panel.animate().cancel();
            confetti.stop();
            if(animate&&panel.getVisibility()==View.VISIBLE){
                panel.animate().translationY(rise).alpha(0).setDuration(130)
                    .withEndAction(()->panel.setVisibility(View.GONE)).start();
            }else panel.setVisibility(View.GONE);
        }
    }
}
