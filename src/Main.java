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
    FrameLayout card, deck, below;
    ImageView behind;
    TextView nextLabel, backup, organizeTab;
    volatile Library next;
    boolean organize, resumed;
    Batch batch;
    float downX, downY;
    boolean multiTouch;
    final android.util.LruCache<String,Bitmap> thumbnails=new android.util.LruCache<>(3);
    final Handler handler=new Handler(Looper.getMainLooper());
    final Runnable sync=()->{
        if(resumed && !this.busy && !this.moving && !this.dragging && !this.previewing && hasWindowFocus())refresh();
    };
    final android.database.ContentObserver observer=new android.database.ContentObserver(handler){
        @Override public void onChange(boolean selfChange){
            handler.removeCallbacks(sync);
            handler.postDelayed(sync,1000);
        }
    };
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
        organize=prefs.getBoolean("organize",false);
        month=prefs.getString(Review.key("month",organize),"");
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
        if(getResources().getConfiguration().screenHeightDp<550){
            ScrollView scroll=new ScrollView(this);
            scroll.addView(page);
            page.setMinimumHeight(dp(680));
            setContentView(scroll);
        }else setContentView(page);
        LinearLayout top=row();
        add(top,"Swipeup",24,GREEN,0,44,null).setGravity(Gravity.CENTER_VERTICAL);
        add(top,"Settings",14,GRAY,0,44,v->settings()).setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        LinearLayout modes=row();
        backup=add(modes,"Backup",16,INK,PANEL,44,v->switchMode(false));
        organizeTab=add(modes,"Organize",16,INK,PANEL,44,v->switchMode(true));
        styleTabs();
        title=add(page,"Library",19,INK,Color.WHITE,46,v->choose());
        counts=add(page,"Reading library…",13,GRAY,0,24,null);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(GREEN));
        LinearLayout.LayoutParams bar=new LinearLayout.LayoutParams(-1,dp(5));
        bar.setMargins(dp(5),0,dp(5),dp(12));
        page.addView(progress,bar);
        deck=new FrameLayout(this);
        page.addView(deck,new LinearLayout.LayoutParams(-1,0,1));
        below=new FrameLayout(this);
        below.setBackground(shape(Color.WHITE,24));
        below.setClipToOutline(true);
        deck.addView(below,-1,-1);
        behind=new ImageView(this);
        behind.setScaleType(ImageView.ScaleType.FIT_CENTER);
        below.addView(behind,-1,-1);
        nextLabel=new TextView(this);
        nextLabel.setGravity(Gravity.CENTER);
        nextLabel.setTextColor(INK);
        nextLabel.setBackgroundColor(0xebffffff);
        nextLabel.setPadding(dp(10),dp(10),dp(10),dp(10));
        below.addView(nextLabel,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
        card=new FrameLayout(this);
        card.setBackground(shape(Color.WHITE,24));
        card.setClipToOutline(true);
        card.setElevation(dp(3));
        deck.addView(card,-1,-1);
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
            @Override public boolean onSingleTapUp(MotionEvent e){return deck.performClick();}
            @Override public void onLongPress(MotionEvent e){if(!dragging)deck.performLongClick();}
            @Override public boolean onScroll(MotionEvent down,MotionEvent now,float dx,float dy){
                if(down==null||previewing||multiTouch||now.getPointerCount()!=1)return false;
                float shift=now.getRawX()-downX;
                if(!dragging && Math.abs(shift)<Math.abs(now.getRawY()-down.getRawY()))return false;
                dragging=true;
                deck.getParent().requestDisallowInterceptTouchEvent(true);
                // The stationary deck receives touch events. The opaque front card follows
                // the same point under the finger and reveals the next card underneath.
                card.setTranslationX(shift);
                card.setTranslationY(now.getRawY()-downY);
                boolean commit=Review.release(shift,deck.getWidth(),true)!=Review.NEW;
                status.setTextColor(commit?(shift>0?GREEN:RED):GRAY);
                status.setText(commit?"Release to "+(shift>0?(organize?"keep":"approve"):(organize?"mark for deletion":"skip"))
                                     :"Release to cancel  ·  Drag farther to decide");
                return true;
            }
        });
        deck.setOnLongClickListener(v->{preview();return true;});
        deck.setOnTouchListener((v,e)->touch(e));
        deck.setOnClickListener(v->{if(all.isEmpty()&&!busy)access();else preview();});
        status=add(page,"",13,GRAY,0,28,null);
        LinearLayout actions=row();
        skip=add(actions,"←  Skip",16,Color.WHITE,RED,52,v->decide(1));
        undo=add(actions,"↶  Undo",15,INK,PANEL,52,v->undo());
        approve=add(actions,"Approve →",15,Color.WHITE,GREEN,52,v->decide(2));
        copy=add(page,"Approved",16,GREEN,0xffDCF6E8,50,v->confirm());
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
    boolean canManageMedia(){
        return Build.VERSION.SDK_INT>=31 && android.provider.MediaStore.canManageMedia(this);
    }
    void manageMedia(){
        if(Build.VERSION.SDK_INT<31){
            new AlertDialog.Builder(this).setTitle("Media management")
                .setMessage("Android 12 or newer is required for a one-time media management grant. This device still needs Android’s confirmation.")
                .setPositiveButton("OK",null).show();
            return;
        }
        new AlertDialog.Builder(this).setTitle("Media management")
            .setMessage("Allow Swipeup to manage media in Android settings to reduce repeated permission prompts. Android may still ask for some files. Swipeup always asks you to confirm the selection before deleting. You can revoke this permission here anytime.")
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Open settings",(d,i)->{
                Intent grant=new Intent(android.provider.Settings.ACTION_REQUEST_MANAGE_MEDIA,
                    android.net.Uri.parse("package:"+getPackageName()));
                try{startActivity(grant);}
                catch(ActivityNotFoundException|SecurityException e){
                    Toast.makeText(this,"Look for Media management apps in Android Special app access.",Toast.LENGTH_LONG).show();
                }
            }).show();
    }
    boolean includeBackupPhotos(){return prefs.getBoolean(Review.INCLUDE_BACKUP,false);}
    void setBackupPhotos(boolean include){
        SharedPreferences.Editor editor=prefs.edit().putBoolean(Review.INCLUDE_BACKUP,include);
        if(!include){
            // Re-enabling must never silently restore marks from a previous session.
            for(Map.Entry<String,?> entry:prefs.getAll().entrySet()){
                if(entry.getKey().startsWith(Review.key("folder:",true)) && Integer.valueOf(Review.LEFT).equals(entry.getValue()))
                    editor.remove(entry.getKey());
            }
            if(prefs.getString(Review.last(true),"").startsWith("folder:"))editor.remove(Review.last(true));
        }
        editor.apply();
        rebuild();
    }
    void backupPhotoSetting(){
        boolean enabled=includeBackupPhotos();
        new AlertDialog.Builder(this).setTitle("Swipeup folder photos")
            .setMessage(enabled?"Turn off to protect photos in the Swipeup folder and clear their deletion marks."
                :"Show photos in the Swipeup folder in Organize and allow marking them for deletion. A moved photo may be your only copy. Check Google Photos first. Nothing is deleted automatically.")
            .setNegativeButton("Cancel",null)
            .setPositiveButton(enabled?"Turn off":"Turn on",(dialog,i)->setBackupPhotos(!enabled)).show();
    }
    void settings(){
        if(busy||moving||dragging)return;
        String state=Build.VERSION.SDK_INT<31?"Android 12+":canManageMedia()?"On":"Off";
        new AlertDialog.Builder(this).setTitle("Settings")
            .setItems(new String[]{"Media access","Monthly reminder","Sync device folders",
                "Media management · "+state,
                "Delete Swipeup folder photos · "+(includeBackupPhotos()?"On":"Off")},(dialog,i)->{
                if(i==0)access();
                else if(i==1)reminder();
                else if(i==2)refresh();
                else if(i==3)manageMedia();
                else backupPhotoSetting();
            }).show();
    }
    void styleTabs(){
        backup.setBackground(shape(organize?PANEL:GREEN,22));
        backup.setTextColor(organize?INK:Color.WHITE);
        organizeTab.setBackground(shape(organize?INK:PANEL,22));
        organizeTab.setTextColor(organize?Color.WHITE:INK);
        backup.setSelected(!organize);
        organizeTab.setSelected(organize);
    }
    void switchMode(boolean mode){
        if(busy||moving||dragging||organize==mode)return;
        organize=mode;
        prefs.edit().putBoolean("organize",mode).apply();
        month=prefs.getString(Review.key("month",mode),month);
        styleTabs();
        rebuild();
    }

    @Override protected void onResume(){
        super.onResume();
        resumed=true;
        previewing=false;
        getContentResolver().registerContentObserver(android.net.Uri.parse("content://media"),true,observer);
        if(batch==null)refresh();
    }
    @Override protected void onPause(){
        resumed=false;
        handler.removeCallbacks(sync);
        getContentResolver().unregisterContentObserver(observer);
        super.onPause();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==Batch.REQUEST&&batch!=null)batch.result(result==RESULT_OK);
    }
    void refresh(){
        if(batch!=null)return;
        busy=true;
        int token=++version;
        status.setText("Checking device folders…");
        io.execute(()->{
            try{
                Library.Catalog library=Library.scan(getApplicationContext(),prefs);
                runOnUiThread(()->{
                    if(isDestroyed()||version!=token)return;
                    busy=false;
                    all=library.items;
                    rebuild();
                });
            }catch(RuntimeException error){
                runOnUiThread(()->{
                    if(version!=token||isDestroyed())return;
                    busy=false;
                    status.setText("Sync failed · Retry in Settings");
                });
            }
        });
    }
    int decision(Library x){return prefs.getInt(Review.key(x.key,organize),0);}
    int remaining(List<Library> entries){
        int left=0;
        for(Library x:entries)if(decision(x)==0)left++;
        return left;
    }
    void rebuild(){
        months.clear();
        boolean enabled=includeBackupPhotos();
        for(Library x:all){
            if(!Review.visible(organize,x.inFolder,x.video,x.duplicate,enabled))continue;
            months.computeIfAbsent(x.month,k->new ArrayList<>()).add(x);
        }
        if(!months.containsKey(month))month=months.isEmpty()?"":months.keySet().iterator().next();
        if(!months.isEmpty()&&remaining(months.get(month))==0){
            for(String m:months.keySet())if(remaining(months.get(m))>0){month=m;break;}
        }
        render();
    }
    String pretty(String m){return YearMonth.parse(m).format(DateTimeFormatter.ofPattern("MMMM yyyy"));}
    void choose(){
        if(busy||moving||dragging)return;
        if(months.isEmpty()){if(all.isEmpty())access();else refresh();return;}
        String[] keys=months.keySet().toArray(new String[0]),names=new String[keys.length];
        for(int i=0;i<keys.length;i++)names[i]=pretty(keys[i])+"   ·   "+remaining(months.get(keys[i]))+" left";
        new AlertDialog.Builder(this).setTitle("Choose month").setItems(names,(d,i)->{
            month=keys[i];render();
        }).show();
    }
    void render(){
        moving=false;
        dragging=false;
        status.setTextColor(GRAY);
        card.animate().cancel();
        card.setTranslationX(0);card.setTranslationY(0);card.setRotation(0);
        pending.clear();
        current=null;
        next=null;
        int total=0,left=0;
        for(List<Library> list:months.values())for(Library x:list){
            int decision=decision(x);
            if(decision==Review.pending(organize))pending.add(x);
            if(!month.equals(x.month))continue;
            total++;
            if(decision==Review.NEW){
                left++;
                if(current==null)current=x;
                else if(next==null)next=x;
            }
        }
        if(total>0)prefs.edit().putString(Review.key("month",organize),month).apply();
        title.setText(total==0?"Library":pretty(month)+"   ▾");
        counts.setText(total==0?"No items to review":(total-left)+" of "+total+" reviewed    ·    "+left+" left");
        progress.setMax(Math.max(1,total));
        progress.setProgress(total-left);
        skip.setText(organize?"← Mark":"← Skip");
        approve.setText(organize?"Keep →":"Approve →");
        copy.setText((organize?"Review deletion":"Back up approved")+"   ·   "+pending.size());
        copy.setBackground(shape(organize?0xffffe5e8:0xffDCF6E8,22));
        copy.setTextColor(organize?RED:GREEN);
        copy.setEnabled(!pending.isEmpty());
        copy.setAlpha(pending.isEmpty()?.6f:1);
        undo.setAlpha(prefs.contains(Review.last(organize))?1f:.4f);
        skip.setAlpha(current==null?.4f:1f);
        approve.setAlpha(skip.getAlpha());
        photo.setImageDrawable(null);
        behind.setImageDrawable(null);
        below.setVisibility(next==null?View.INVISIBLE:View.VISIBLE);
        if(current==null){
            label.setText(total>0?"Month complete  ✓":all.isEmpty()?"Tap to choose media":"All caught up  ✓");
            status.setText(total>0?"Choose another month above":all.isEmpty()?"Check media access in Settings":"No new files outside Swipeup");
            return;
        }
        label.setTextColor(current.inFolder?RED:INK);
        label.setText(description(current));
        status.setText(organize?"Left to mark for deletion   ·   Right to keep":TIP);
        load(current,photo);
        if(next!=null){
            nextLabel.setText("Next   ·   "+description(next));
            load(next,behind);
        }
    }
    String description(Library item){
        return (item.inFolder?"Swipeup folder":item.video?"▶  Video":"Photo")+"    ·    "+DateTimeFormatter.ofPattern("d MMM, HH:mm:ss")
            .format(Instant.ofEpochMilli(item.date).atZone(ZoneId.systemDefault()));
    }
    void load(Library item,ImageView view){
        Bitmap cached=thumbnails.get(item.key);
        if(cached!=null){view.setImageBitmap(cached);return;}
        io.execute(()->{
            if(item!=current&&item!=next)return;
            try{
                Bitmap b=getContentResolver().loadThumbnail(item.uri,new Size(1080,1440),null);
                runOnUiThread(()->{
                    if(isDestroyed())return;
                    thumbnails.put(item.key,b);
                    if((view==photo?current:next)==item)view.setImageBitmap(b);
                });
            }catch(Exception e){
                runOnUiThread(()->{
                    if(current==item)status.setText("Thumbnail unavailable · Tap to open");
                    if(next==item)nextLabel.setText("Next thumbnail unavailable");
                });
            }
        });
    }
    void preview(){
        if(current==null||busy||moving||previewing||dragging)return;
        previewing=true;
        startActivity(new Intent(this,Preview.class).setData(current.uri).putExtra("video",current.video));
    }
    boolean touch(MotionEvent e){
        if(current==null||busy||moving)return false;
        int action=e.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            downX=e.getRawX();
            downY=e.getRawY();
            multiTouch=false;
            dragging=false;
            card.animate().cancel();
            card.setTranslationX(0);card.setTranslationY(0);card.setRotation(0);
        }
        if(action==MotionEvent.ACTION_POINTER_DOWN)multiTouch=true;
        gestures.onTouchEvent(e);
        if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){
            int choice=Review.release(e.getRawX()-downX,deck.getWidth(),
                !multiTouch&&!previewing&&dragging&&action==MotionEvent.ACTION_UP);
            dragging=false;
            if(choice!=Review.NEW)decide(choice);
            else{
                card.animate().translationX(0).translationY(0).rotation(0).setDuration(150);
                status.setTextColor(GRAY);
                status.setText(organize?"Left to mark for deletion   ·   Right to keep":TIP);
            }
        }
        return true;
    }
    void decide(int choice){
        if(moving||busy||dragging||current==null)return;
        moving=true;
        int dir=choice==Review.RIGHT?1:-1;
        prefs.edit().putInt(Review.key(current.key,organize),choice)
            .putString(Review.last(organize),current.key).apply();
        card.animate().rotation(dir*8).translationX(dir*card.getWidth()*1.2f)
            .setDuration(180).withEndAction(this::render);
    }
    void undo(){
        if(busy||moving||dragging)return;
        String latest=Review.last(organize);
        String key=prefs.getString(latest,"");
        for(List<Library> list:months.values())for(Library item:list)if(item.key.equals(key)){
            prefs.edit().remove(Review.key(key,organize)).remove(latest).apply();
            month=item.month;render();return;
        }
        status.setText("No available swipe to undo");
    }
    void confirm(){
        if(busy||moving||dragging||pending.isEmpty())return;
        List<Library> items=new ArrayList<>(pending.subList(0,Math.min(Batch.LIMIT,pending.size())));
        String scope=pending.size()>items.size()?"First "+items.size()+" of "+pending.size()+" across all months":"All months";
        if(organize){reviewDeletion(items,scope);return;}
        long bytes=0;
        for(Library item:items)bytes+=item.bytes;
        String size=android.text.format.Formatter.formatFileSize(this,bytes);
        new AlertDialog.Builder(this).setTitle("Back up "+items.size()+(items.size()==1?" item?":" items?"))
            .setMessage(scope+" · Swipeup folder\n\nCopy keeps originals in place and uses up to "+size+
                " more space.\n\nMove changes the folder and keeps one local file in your gallery.\n\nEnable the Swipeup folder in Google Photos. Camera backup may also upload skipped items.")
            .setNegativeButton("Cancel",null)
            .setNeutralButton("Copy",(d,i)->start(Batch.Action.COPY,items))
            .setPositiveButton("Move",(d,i)->start(Batch.Action.MOVE,items)).show();
    }
    void reviewDeletion(List<Library> items,String scope){
        Set<Library> selected=new LinkedHashSet<>(items);
        final Button confirmButton=new Button(this);
        ListView list=new ListView(this);
        list.setAdapter(new BaseAdapter(){
            public int getCount(){return items.size();}
            public Library getItem(int i){return items.get(i);}
            public long getItemId(int i){return i;}
            public View getView(int i,View recycled,ViewGroup parent){
                Library item=items.get(i);
                LinearLayout line=(LinearLayout)recycled;
                if(line==null){
                    line=new LinearLayout(Main.this);
                    line.setGravity(Gravity.CENTER_VERTICAL);
                    line.setPadding(dp(12),dp(6),dp(12),dp(6));
                    ImageView thumb=new ImageView(Main.this);
                    thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    line.addView(thumb,dp(62),dp(62));
                    CheckBox box=new CheckBox(Main.this);
                    box.setTextColor(INK);
                    box.setTextSize(13);
                    box.setMaxLines(3);
                    line.addView(box,new LinearLayout.LayoutParams(0,-2,1));
                }
                ImageView thumb=(ImageView)line.getChildAt(0);
                CheckBox box=(CheckBox)line.getChildAt(1);
                box.setOnCheckedChangeListener(null);
                box.setChecked(selected.contains(item));
                box.setTextColor(item.inFolder?RED:INK);
                box.setText(description(item)+"\n"+item.name);
                box.setOnCheckedChangeListener((v,checked)->{
                    if(checked)selected.add(item);else selected.remove(item);
                    updateDeleteLabel(confirmButton,selected);
                });
                thumb.setImageDrawable(null);
                thumb.setTag(item);
                thumb.setOnClickListener(v->box.toggle());
                io.execute(()->{
                    try{
                        Bitmap b=getContentResolver().loadThumbnail(item.uri,new Size(200,200),null);
                        runOnUiThread(()->{if(thumb.getTag()==item)thumb.setImageBitmap(b);});
                    }catch(Exception ignored){}
                });
                return line;
            }
        });
        // Show the exact count and consequences on the selection screen itself.
        LinearLayout body=new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        TextView warning=new TextView(this);
        warning.setTextSize(14);
        warning.setTextColor(INK);
        warning.setPadding(dp(16),dp(8),dp(16),dp(8));
        boolean folder=false;
        for(Library x:items)if(x.inFolder)folder=true;
        warning.setText(scope+" · Uncheck to keep. "+
            (Library.MODERN?"Selected files go to Android Trash.":"Permanent deletion on Android 10. This cannot be undone.")+
            (folder?" Swipeup folder photos may be your only copy. Check Google Photos first.":""));
        body.addView(warning,-1,-2);
        body.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout buttons=new LinearLayout(this);
        Button cancel=new Button(this);
        cancel.setText("Cancel");
        buttons.addView(cancel,new LinearLayout.LayoutParams(0,-2,1));
        confirmButton.setTextColor(RED);
        updateDeleteLabel(confirmButton,selected);
        buttons.addView(confirmButton,new LinearLayout.LayoutParams(0,-2,2));
        body.addView(buttons,-1,-2);
        AlertDialog review=new AlertDialog.Builder(this).setTitle("Review deletion").setView(body).create();
        review.show();
        review.getWindow().setLayout(-1,(int)(getResources().getDisplayMetrics().heightPixels*.84f));
        cancel.setOnClickListener(v->review.dismiss());
        confirmButton.setOnClickListener(v->{
            review.dismiss();
            SharedPreferences.Editor editor=prefs.edit();
            for(Library item:items)if(!selected.contains(item)){
                editor.putInt(Review.key(item.key,true),Review.RIGHT);
            }
            editor.apply();
            render();
            if(selected.isEmpty())return;
            start(Batch.Action.DELETE,new ArrayList<>(selected));
        });
    }
    void updateDeleteLabel(Button button, Set<Library> chosen){
        int count=chosen.size();
        button.setText(count==0?"Keep all":(Library.MODERN?"Delete ":"Delete forever ")+count+(count==1?" item":" items"));
    }
    void start(Batch.Action action,List<Library> items){
        if(busy||items.isEmpty()||organize!=(action==Batch.Action.DELETE))return;
        busy=true;
        status.setText("Processing "+items.size()+" items…");
        batch=new Batch(this,action,items);
        batch.start();
    }
}
