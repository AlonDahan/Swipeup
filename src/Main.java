package app.swipeup;
import android.app.*;
import android.content.*;
import android.os.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import android.util.Size;
import java.time.*;
import java.time.format.*;
import java.util.*;
import java.util.concurrent.*;
import static android.Manifest.permission.*;

public class Main extends Activity {
    static final int INK=0xff17241F, GREEN=0xff007B4B, RED=0xffCA3042, GRAY=0xff55645F;
    static final int PAPER=0xffFAFBF8, PANEL=0xffEAF0EA;
    static final String TIP="Swipe to decide   ·   Tap or hold to preview";
    static final ExecutorService io=Executors.newSingleThreadExecutor();
    SharedPreferences prefs;
    LinearLayout page;
    FrameLayout card;
    ImageView photo;
    TextView label, title, counts, status, undo, copy, skip, approve;
    List<Library> all=new ArrayList<>(), pending=new ArrayList<>();
    Map<String,List<Library>> months=new LinkedHashMap<>();
    volatile Library current;
    String month;
    boolean busy, moving;
    GestureDetector gestures;
    boolean dragging, previewing;
    ProgressBar progress;
    int version;
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    GradientDrawable shape(int color,int radius){
        GradientDrawable d=new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }
    TextView add(LinearLayout row,String s,int size,int fg,int bg,int height,View.OnClickListener action){
        TextView t=new TextView(this);
        t.setText(s);
        t.setGravity(Gravity.CENTER);
        t.setTextSize(size);
        t.setTextColor(fg);
        t.setTypeface(Typeface.create("sans-serif-medium",0));
        t.setBackground(shape(bg,22));
        if(action!=null)t.setOnClickListener(action);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(row==page?-1:0,dp(height),row==page?0:1);
        p.setMargins(dp(3),dp(3),dp(3),dp(3));
        row.addView(t,p);
        return t;
    }
    LinearLayout row(){
        LinearLayout r=new LinearLayout(this);
        page.addView(r,-1,-2);
        return r;
    }
    public void onCreate(Bundle state){
        super.onCreate(state);
        prefs=getSharedPreferences("review",0);
        month=prefs.getString("month","");
        Reminder.schedule(this);
        page=new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(PAPER);
        if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
        page.setOnApplyWindowInsetsListener((v,i)->{
            int p=dp(14);
            v.setPadding(p+i.getSystemWindowInsetLeft(),p+i.getSystemWindowInsetTop(),
                p+i.getSystemWindowInsetRight(),p+i.getSystemWindowInsetBottom());
            return i;
        });
        if(getResources().getConfiguration().screenHeightDp<470){
            ScrollView scroll=new ScrollView(this);
            scroll.addView(page);
            page.setMinimumHeight(dp(600));
            setContentView(scroll);
        }else setContentView(page);
        LinearLayout top=row();
        add(top,"Swipeup",24,GREEN,0,44,null).setGravity(Gravity.CENTER_VERTICAL);
        add(top,"Access",14,GRAY,0,44,v->access());
        add(top,"Reminder",14,GRAY,0,44,v->reminder());
        title=add(page,"Library",19,INK,Color.WHITE,46,v->choose());
        counts=add(page,"Reading library…",13,GRAY,0,24,null);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(GREEN));
        LinearLayout.LayoutParams bar=new LinearLayout.LayoutParams(-1,dp(5));
        bar.setMargins(dp(5),0,dp(5),dp(12));
        page.addView(progress,bar);
        card=new FrameLayout(this);
        card.setBackground(shape(Color.WHITE,24));
        card.setClipToOutline(true);
        card.setElevation(dp(3));
        page.addView(card,new LinearLayout.LayoutParams(-1,0,1));
        photo=new ImageView(this);
        photo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        card.addView(photo,-1,-1);
        label=new TextView(this);
        label.setGravity(Gravity.CENTER);
        label.setTextColor(INK);
        label.setTextSize(14);
        label.setBackgroundColor(0xebffffff);
        card.addView(label,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
        label.setPadding(dp(10),dp(10),dp(10),dp(10));
        gestures=new GestureDetector(this,new GestureDetector.SimpleOnGestureListener(){
            @Override public boolean onDown(MotionEvent e){return true;}
            @Override public boolean onSingleTapUp(MotionEvent e){return card.performClick();}
            @Override public void onLongPress(MotionEvent e){card.performLongClick();}
            @Override public boolean onScroll(MotionEvent down,MotionEvent now,float dx,float dy){
                if(down==null||previewing||now.getPointerCount()!=1)return false;
                float shift=now.getRawX()-down.getRawX();
                if(!dragging && Math.abs(shift)<Math.abs(now.getRawY()-down.getRawY()))return false;
                dragging=true;
                card.getParent().requestDisallowInterceptTouchEvent(true);
                card.setTranslationX(shift);
                card.setRotation(12*shift/card.getWidth());
                status.setTextColor(shift>0?GREEN:RED);
                status.setText(shift>0?"Approve →":"← Skip");
                return true;
            }
        });
        card.setOnLongClickListener(v->{preview();return true;});
        card.setOnTouchListener((v,e)->touch(e));
        card.setOnClickListener(v->preview());
        status=add(page,"",13,GRAY,0,28,null);
        LinearLayout actions=row();
        skip=add(actions,"←  Skip",16,Color.WHITE,RED,52,v->decide(1));
        undo=add(actions,"↶  Undo",15,INK,PANEL,52,v->undo());
        approve=add(actions,"Approve →",15,Color.WHITE,GREEN,52,v->decide(2));
        copy=add(page,"Copy approved",16,GREEN,0xffDCF6E8,50,v->confirm());
        if(!prefs.contains("asked")){
            prefs.edit().putBoolean("asked",true).apply();
            access();
        }
    }
    public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
        if(code==1 && Build.VERSION.SDK_INT>=33 && !prefs.contains("notifications")){
            prefs.edit().putBoolean("notifications",true).apply();
            requestPermissions(new String[]{POST_NOTIFICATIONS},2);
        }
    }
    void access(){
        if(Build.VERSION.SDK_INT>=34)requestPermissions(new String[]{READ_MEDIA_IMAGES,READ_MEDIA_VIDEO,READ_MEDIA_VISUAL_USER_SELECTED},1);
        else if(Build.VERSION.SDK_INT==33)requestPermissions(new String[]{READ_MEDIA_IMAGES,READ_MEDIA_VIDEO},1);
        else requestPermissions(new String[]{READ_EXTERNAL_STORAGE},1);
    }
    void reminder(){
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(POST_NOTIFICATIONS)!=0){
            requestPermissions(new String[]{POST_NOTIFICATIONS},2);
            return;
        }
        boolean exact=Build.VERSION.SDK_INT<31 || getSystemService(AlarmManager.class).canScheduleExactAlarms();
        AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle("Monthly review")
            .setMessage("Last day of every month at 19:00 local time."+(exact?"":" Android may delay reminders without exact alarm access."))
            .setNegativeButton("Close",null).setNeutralButton("Notifications",(d,i)->startActivity(new Intent("android.settings.APP_NOTIFICATION_SETTINGS").putExtra("android.provider.extra.APP_PACKAGE",getPackageName())));
        if(!exact)b.setPositiveButton("Allow exact",(d,i)->startActivity(new Intent("android.settings.REQUEST_SCHEDULE_EXACT_ALARM",android.net.Uri.parse("package:"+getPackageName()))));
        b.show();
    }
    protected void onResume(){
        super.onResume();
        previewing=false;
        if(busy)return;
        int token=++version;
        io.execute(()->{
            List<Library> list=Library.scan(getApplicationContext());
            runOnUiThread(()->{
                if(isDestroyed()||version!=token||busy)return;
                all=list;
                months.clear();
                for(Library x:list)months.computeIfAbsent(x.month,k->new ArrayList<>()).add(x);
                if(!months.isEmpty()&&!months.containsKey(month))month=list.get(0).month;
                render();
            });
        });
    }
    String pretty(String m){return YearMonth.parse(m).format(DateTimeFormatter.ofPattern("MMMM yyyy"));}
    void choose(){
        if(busy||moving||months.isEmpty())return;
        String[] keys=months.keySet().toArray(new String[0]),names=new String[keys.length];
        for(int i=0;i<keys.length;i++)names[i]=pretty(keys[i])+"   ·   "+months.get(keys[i]).size();
        new AlertDialog.Builder(this).setTitle("Choose month").setItems(names,(d,i)->{
            month=keys[i];render();
        }).show();
    }
    void render(){
        moving=false;
        dragging=false;
        status.setTextColor(GRAY);
        card.animate().cancel();
        card.setTranslationX(0);card.setRotation(0);
        card.setAlpha(1);
        pending.clear();
        current=null;
        int total=0,left=0;
        for(Library x:all){
            int decision=prefs.getInt(x.key,0);
            if(decision==2)pending.add(x);
            if(!month.equals(x.month))continue;
            total++;
            if(decision==0){
                left++;
                if(current==null)current=x;
            }
        }
        if(total>0)prefs.edit().putString("month",month).apply();
        title.setText(total==0?"Library":pretty(month)+"   ▾");
        counts.setText(total==0?"No accessible media":(total-left)+" of "+total+" reviewed    ·    "+left+" left");
        progress.setMax(Math.max(1,total));
        progress.setProgress(total-left);
        copy.setText("Copy approved   ·   "+pending.size());
        copy.setEnabled(!pending.isEmpty());
        undo.setAlpha(prefs.contains("last")?1f:.4f);
        skip.setAlpha(current==null?.4f:1f);
        approve.setAlpha(skip.getAlpha());
        photo.setImageDrawable(null);
        if(current==null){
            label.setText(total==0?"Tap Access to choose media":"Month complete  ✓");
            status.setText(total==0?"Photos and videos stay on this device":"Choose another month above");
            return;
        }
        Library item=current;
        label.setText((item.video?"▶   Video":"Photo")+"    ·    "+DateTimeFormatter.ofPattern("d MMM, HH:mm").format(Instant.ofEpochMilli(item.date).atZone(ZoneId.systemDefault())));
        status.setText(TIP);
        io.execute(()->{
            if(item!=current)return;
            try{
                Bitmap b=getContentResolver().loadThumbnail(item.uri,new Size(1080,1440),null);
                runOnUiThread(()->{
                    if(current!=item)return;
                    photo.setImageBitmap(b);
                    photo.setAlpha(0f);photo.animate().alpha(1).setDuration(150);
                });
            }catch(Exception e){runOnUiThread(()->{if(current==item)status.setText("Thumbnail unavailable · Tap to open");});}
        });
    }
    void preview(){
        if(current==null||busy||moving||previewing||dragging)return;
        previewing=true;
        startActivity(new Intent(this,Preview.class).setData(current.uri).putExtra("video",current.video));
    }
    boolean touch(MotionEvent e){
        if(current==null||busy||moving)return true;
        int action=e.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            dragging=false;
            card.animate().cancel();
            card.setTranslationX(0);
            card.setRotation(0);
        }
        gestures.onTouchEvent(e);
        if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){
            float offset=card.getTranslationX();
            if(!previewing&&dragging&&action==MotionEvent.ACTION_UP&&Math.abs(offset)>card.getWidth()*.24f){
                decide(offset>0?2:1);
            }else{
                card.animate().translationX(0).rotation(0).setDuration(170);
                status.setTextColor(GRAY);
                status.setText(TIP);
            }
            dragging=false;
        }
        return true;
    }
    void decide(int decision){
        if(moving||busy||current==null)return;
        moving=true;
        int dir=decision==2?1:-1;
        prefs.edit().putInt(current.key,decision).putString("last",current.key).apply();
        card.animate().rotation(dir*15).translationX(dir*card.getWidth()*1.3f).alpha(0)
            .setDuration(195).withEndAction(this::render);
    }
    void undo(){
        if(busy||moving)return;
        String key=prefs.getString("last","");
        for(Library item:all)if(item.key.equals(key)){
            prefs.edit().remove(key).remove("last").apply();
            month=item.month;render();return;
        }
        status.setText("No available swipe to undo");
    }
    void confirm(){
        if(busy||moving||pending.isEmpty())return;
        long bytes=0;
        for(Library item:pending)bytes+=item.bytes;
        String size=android.text.format.Formatter.formatFileSize(this,bytes);
        new AlertDialog.Builder(this).setTitle("Copy "+pending.size()+" approved items?")
            .setMessage("Across all months, copies may use up to "+size+" of extra storage. Originals stay in place.\n\nEnable Swipeup under Google Photos → Backup → Back up device folders. Camera backup may also upload skipped items. For strict selection keep automatic backup off and manually back up the Swipeup copies in Photos.\n\nKeep Swipeup open until copying finishes.")
            .setNegativeButton("Cancel",null).setPositiveButton("Copy", (d,i)->export()).show();
    }
    void export(){
        busy=true;
        status.setText("Copying…");
        List<Library> batch=new ArrayList<>(pending);
        io.execute(()->{
            int added=0,failed=0;
            for(Library x:batch){
                try{if(Library.export(getContentResolver(),prefs,x))added++;}
                catch(Exception e){failed++;}
            }
            String result=added+" copied  ·  "+(batch.size()-added-failed)+" existing  ·  "+failed+" failed";
            runOnUiThread(()->{busy=false;if(!isDestroyed()){render();status.setText(result);}});
        });
    }
}
