package app.swipeup;

import android.app.Dialog;
import android.content.SharedPreferences;
import android.graphics.*;
import android.view.*;
import android.view.animation.OvershootInterpolator;
import android.widget.*;
import java.util.*;

/** Local, cumulative Organize goals, independent of the active month. */
final class Goals {
    private static final String PHOTOS="goals.photos",TARGET="goals.target",
        REACHED="goals.reached",WINS="goals.wins";
    private static final Random random=new Random();

    // An unfinished second target from 1.9 used a total of 20. Keep all
    // earned credit and any later goal already drawn on that version.
    static void migrate(SharedPreferences prefs){
        if(prefs.getInt(TARGET,0)==20&&prefs.getInt(PHOTOS,0)<20)
            prefs.edit().putInt(TARGET,21).apply();
    }

    // Committed with the successful file decision on the serial media executor.
    // UI redraws, app launches, cancellations and purges never draw a new goal.
    static void credit(SharedPreferences prefs,SharedPreferences.Editor edit){
        int count=prefs.getInt(PHOTOS,0);
        if(count==Integer.MAX_VALUE)return;
        edit.putInt(PHOTOS,++count);
        int goal=prefs.getInt(TARGET,Review.FIRST_GOAL);
        if(count!=goal)return;
        int next=Review.nextGoal(goal,random);
        String wins=prefs.getString(WINS,"");
        edit.putInt(REACHED,goal).putInt(TARGET,next)
            .putString(WINS,wins.isEmpty()?String.valueOf(goal):wins+" · "+goal);
    }

    static void update(Main s){
        int count=s.prefs.getInt(PHOTOS,0);
        int target=s.prefs.getInt(TARGET,Review.FIRST_GOAL);
        TextView label=s.findViewById(R.id.goalCount);
        label.setText(count+" / "+target);
        s.findViewById(R.id.goal).setContentDescription("Photo goals · "+count+" of "+target+" photos cleared");
        ProgressBar bar=s.findViewById(R.id.goalBar);
        bar.setMax(target);
        bar.setProgress(count,true);
    }

    static void celebrate(Main s){
        if(!s.prefs.getString(WINS,"").isEmpty()){
            show(s,true);
            s.prefs.edit().remove(WINS).apply();
        }
    }

    private static TextView text(Main s,LinearLayout body,String label,int size,int color,boolean bold){
        TextView view=new TextView(s);
        view.setText(label);view.setGravity(Gravity.CENTER);
        view.setTextSize(size);view.setTextColor(color);
        if(bold)view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setPadding(0,s.dp(4),0,s.dp(4));
        body.addView(view,-1,-2);
        return view;
    }

    static void show(Main s,boolean success){
        int count=s.prefs.getInt(PHOTOS,0);
        int target=s.prefs.getInt(TARGET,Review.FIRST_GOAL);
        int reached=s.prefs.getInt(REACHED,0);
        Dialog dialog=new Dialog(s);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        ScrollView scroll=new ScrollView(s);
        LinearLayout body=new LinearLayout(s);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad=s.dp(22);
        body.setPadding(pad,pad,pad,pad);
        scroll.addView(body);
        FrameLayout hero=new FrameLayout(s);
        body.addView(hero,-1,s.dp(102));
        ImageView cup=new ImageView(s);
        cup.setBackground(s.shape(0xffe2faf6,50));
        cup.setPadding(s.dp(12),s.dp(12),s.dp(12),s.dp(12));
        cup.setImageResource(R.drawable.trophy);
        hero.addView(cup,new FrameLayout.LayoutParams(s.dp(88),s.dp(88),Gravity.CENTER));
        int[] colors={0xff00aaa0,0xffffb52c,0xff627ae6,0xffff8064};
        for(int i=0;i<12;i++){
            View fleck=new View(s);
            fleck.setBackground(s.shape(colors[i%4],2));
            int x=s.dp((i%2==0?1:-1)*(56+(i*17)%42));
            int y=s.dp((i*29)%78-36);
            fleck.setTranslationX(x);fleck.setTranslationY(y);
            fleck.setRotation(i*53);
            hero.addView(fleck,new FrameLayout.LayoutParams(s.dp(4),s.dp(9),Gravity.CENTER));
            if(success){
                fleck.setTranslationX(x*.55f);fleck.setTranslationY(0);
                fleck.animate().translationX(x).translationY(y).rotationBy(175)
                    .setDuration(540).setStartDelay(i*16).setInterpolator(new OvershootInterpolator()).start();
            }
        }
        text(s,body,success?"Success!":"Photo goals",28,Main.INK,true);
        if(success){
            String wins=s.prefs.getString(WINS,"");
            text(s,body,wins.contains("·")?"Goals reached · "+wins:reached+" photos cleared!",
                18,s.getColor(R.color.teal),true);
        }else{
            text(s,body,"Photos cleared in Organize count across all months. Moving to Trash counts once. Videos and backup cleanup are excluded.",
                15,Main.GRAY,false);
        }
        text(s,body,"Next goal  ·  "+count+" / "+target,17,Main.INK,true).setPadding(0,s.dp(18),0,s.dp(8));
        ProgressBar meter=new ProgressBar(s,null,android.R.attr.progressBarStyleHorizontal);
        meter.setProgressDrawable(s.getDrawable(R.drawable.progress));
        meter.setMax(target);body.addView(meter,-1,s.dp(10));
        meter.post(()->meter.setProgress(count,true));
        text(s,body,(target-count)+(target-count==1?" photo":" photos")+" to go",14,Main.GRAY,false);
        if(!success){
            text(s,body,reached==0?"First milestone · 6 photos":"✓  Completed  ·  "+reached+" photos",
                15,s.getColor(R.color.teal),true);
        }
        Button close=new Button(s);
        close.setAllCaps(false);close.setText(success?"Continue":"Close");
        close.setTextSize(17);close.setTextColor(Main.INK);
        close.setBackgroundResource(R.drawable.month);
        close.setOnClickListener(v->dialog.dismiss());
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,s.dp(50));
        params.topMargin=s.dp(14);body.addView(close,params);
        dialog.setContentView(scroll);
        dialog.getWindow().setBackgroundDrawable(s.shape(Color.WHITE,26));
        dialog.show();
        dialog.getWindow().setLayout(Math.min(s.dp(360),s.getResources().getDisplayMetrics().widthPixels-s.dp(36)),-2);
        if(success){
            cup.setScaleX(.45f);cup.setScaleY(.45f);
            cup.animate().scaleX(1).scaleY(1).setDuration(470).setInterpolator(new OvershootInterpolator()).start();
        }
    }
}
