package app.swipeup;
import android.app.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.time.format.*;
import java.util.*;

/** Three columns keep all months of a year within reach. */
final class Picker {
    static void show(Main s,String year){
        Set<String> years=new TreeSet<>(Collections.reverseOrder());
        for(String m:s.months.keySet())years.add(m.substring(0,4));
        LinearLayout body=new LinearLayout(s);
        body.setOrientation(LinearLayout.VERTICAL);
        int pad=s.dp(12);
        body.setPadding(pad,pad,pad,pad);
        Button jump=new Button(s, null, android.R.attr.borderlessButtonStyle);
        jump.setText("Year   "+year+"   ▾");
        jump.setTextColor(Main.INK);
        jump.setTextSize(21);
        body.addView(jump,-1,s.dp(52));
        ScrollView scroll=new ScrollView(s);scroll.addView(body);
        AlertDialog dialog=new AlertDialog.Builder(s).setView(scroll).setNegativeButton("Close",null).create();
        LinearLayout ends=new LinearLayout(s);
        ends.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        body.addView(ends,-1,-2);
        for(boolean oldest:new boolean[]{false,true}){
            Button button=new Button(s);
            button.setAllCaps(false);
            button.setText(oldest?"Oldest":"Newest");
            button.setTextSize(16);
            button.setTextColor(s.getColor(R.color.teal));
            button.setBackgroundResource(R.drawable.month);
            button.setOnClickListener(v->{dialog.dismiss();s.jumpToEnd(oldest);});
            LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,-2,1);
            int gap=s.dp(3);params.setMargins(gap,gap,gap,s.dp(10));
            ends.addView(button,params);
        }
        jump.setOnClickListener(v->{
            String[] choices=years.toArray(new String[0]);
            new AlertDialog.Builder(s).setTitle("Choose year").setItems(choices,(d,i)->{
                dialog.dismiss();show(s,choices[i]);
            }).show();
        });
        LinearLayout row=null;
        for(int i=1;i<=12;i++){
            if(i%3==1){
                row=new LinearLayout(s);
                body.addView(row,-1,s.dp(76));
            }
            YearMonth ym=YearMonth.of(Integer.parseInt(year),i);
            String key=ym.toString();
            boolean exists=s.months.containsKey(key);
            int left=s.left(key);
            TextView cell=new TextView(s);
            cell.setText(ym.format(DateTimeFormatter.ofPattern("MMM"))+"\n"+(!exists?"—":left==0?"✓ Done":left+" left"));
            cell.setTextSize(14);
            cell.setGravity(Gravity.CENTER);
            cell.setContentDescription(s.pretty(key)+(exists?", "+left+" left":", empty"));
            cell.setTextColor(Main.INK);
            cell.setTypeface(Typeface.DEFAULT_BOLD);
            cell.setBackgroundResource(key.equals(s.month)?R.drawable.aqua:R.drawable.modes);
            cell.setAlpha(exists?1f:.35f);
            cell.setSelected(s.month.equals(key));
            if(exists)cell.setOnClickListener(v->{
                dialog.dismiss();
                if(s.months.containsKey(key)&&!s.busy){s.month=key;s.renderMonth();}
            });
            LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,-1,1);
            int gap=s.dp(3);params.setMargins(gap,gap,gap,gap);
            row.addView(cell,params);
        }
        dialog.show();
    }
}
