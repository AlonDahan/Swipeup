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
    static final int INK=0xff0B1A48, GREEN=0xff008039, RED=0xffCA1724, GRAY=0xff455071;
    View submit;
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
    final NavigableMap<String,List<Library>> months=new TreeMap<>();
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
    private TextView action(LinearLayout row, int icon, String caption, View.OnClickListener listener){
        LinearLayout column=new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER);
        column.setClipChildren(false);
        column.setClipToPadding(false);
        column.setPadding(0,0,0,dp(4));
        column.setOnClickListener(listener);
        column.setFocusable(true);
        int diameter=dp(Math.min(72,getResources().getConfiguration().screenWidthDp/5));
        ImageView button=new ImageView(this);
        button.setImageResource(icon);
        button.setScaleType(ImageView.ScaleType.CENTER);
        button.setElevation(dp(4));
        button.setDuplicateParentStateEnabled(true);
        button.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(getColor(R.color.ripple)),
                shape(Color.WHITE,100),null));
        column.addView(button,diameter,diameter);
        TextView text=new TextView(this);
        text.setTextColor(INK);
        text.setGravity(Gravity.CENTER);
        text.setTypeface(Typeface.DEFAULT_BOLD);
        text.setText(caption);
        text.setSingleLine();
        text.setAutoSizeTextTypeUniformWithConfiguration(11,16,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        column.addView(text,-1,dp(34));
        row.addView(column,new LinearLayout.LayoutParams(0,-2,1));
        return text;
    }
    void showStatus(String message){
        status.setVisibility(message.isEmpty()?View.GONE:View.VISIBLE);
        status.setText(message);
    }
    private void setupReview(){
        page=(LinearLayout)getLayoutInflater().inflate(R.layout.review,null);
        if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
        View root=page;
        if(getResources().getConfiguration().screenHeightDp<550){
            ScrollView scroll=new ScrollView(this);
            scroll.addView(page,-1,dp(680));
            root=scroll;
        }
        root.setOnApplyWindowInsetsListener((v,insets)->{
            if(Build.VERSION.SDK_INT>=30){
                Insets safe=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                v.setPadding(safe.left,safe.top,safe.right,safe.bottom);
            }
            return insets;
        });
        setContentView(root);
        ImageView logo=findViewById(R.id.brand);
        logo.setBackground(shape(getColor(R.color.aqua),10));
        logo.setClipToOutline(true);
        findViewById(R.id.settings).setOnClickListener(v->settings());
        backup=findViewById(R.id.backup);
        organizeTab=findViewById(R.id.organize);
        backup.setOnClickListener(v->switchMode(false));
        organizeTab.setOnClickListener(v->switchMode(true));
        title=findViewById(R.id.month);
        findViewById(R.id.earlier).setOnClickListener(v->stepMonth(false));
        findViewById(R.id.later).setOnClickListener(v->stepMonth(true));
        title.setOnClickListener(v->choose());
        counts=findViewById(R.id.counts);
        progress=findViewById(R.id.progress);
        deck=findViewById(R.id.deck);
        card=findViewById(R.id.front);
        below=findViewById(R.id.behind);
        below.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        behind=below.findViewById(R.id.media);
        nextLabel=below.findViewById(R.id.date);
        photo=card.findViewById(R.id.media);
        label=card.findViewById(R.id.date);
        for(FrameLayout layer:new FrameLayout[]{below,card}){
            layer.findViewById(R.id.shade).setBackground(new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0x00051020,0x93051020,0xa0051020,0xffffffff}));
        }
        status=findViewById(R.id.status);
        status.setBackground(shape(0xf8ffffff,22));
        status.setElevation(dp(2));
        LinearLayout actions=findViewById(R.id.actions);
        skip=action(actions,R.drawable.cross,"Skip",v->decide(1));
        undo=action(actions,R.drawable.undo,"Undo",v->undo());
        approve=action(actions,R.drawable.check,"Approve",v->decide(2));
        copy=findViewById(R.id.copy);
        submit=findViewById(R.id.submit);
        submit.setOnClickListener(v->confirm());
        submit.setFocusable(true);
        styleTabs();
    }
    public void onCreate(Bundle state){
        super.onCreate(state);
        prefs=getSharedPreferences("review",0);
        // Restore an interrupted activity, but always begin a new session in Organize.
        organize=state==null || state.getBoolean("organize",true);
        month=prefs.getString(Review.key("month",organize),"");
        Reminder.schedule(this);
        setupReview();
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
                showStatus(commit?"Release to "+(shift>0?(organize?"keep":"approve"):(organize?"mark for deletion":"skip"))
                                     :"Release to cancel  ·  Drag farther to decide");
                return true;
            }
        });
        deck.setOnLongClickListener(v->{preview();return true;});
        deck.setOnTouchListener((v,e)->touch(e));
        deck.setOnClickListener(v->{if(all.isEmpty()&&!busy)access();else preview();});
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
    boolean cleanupEnabled(){return prefs.getBoolean(Review.CLEANUP,false);}
    void cleanupSetting(){
        boolean enabled=cleanupEnabled();
        new AlertDialog.Builder(this).setTitle("Delete originals after Copy")
            .setMessage("After copying photos, Swipeup verifies the local copies and asks once per batch whether to delete the originals. Videos, skipped files and existing duplicates are never included. Google Photos uploads are not verified.")
            .setNegativeButton("Cancel",null)
            .setPositiveButton(enabled?"Turn off":"Turn on",(dialog,i)->
                prefs.edit().putBoolean(Review.CLEANUP,!enabled).apply()).show();
    }
    void settings(){
        if(busy||moving||dragging)return;
        String state=Build.VERSION.SDK_INT<31?"Android 12+":canManageMedia()?"On":"Off";
        new AlertDialog.Builder(this).setTitle("Settings")
            .setItems(new String[]{"Media access","Monthly reminder","Sync device folders",
                "Media management · "+state,
                "Delete originals after Copy · "+(cleanupEnabled()?"On":"Off")},(dialog,i)->{
                if(i==0)access();
                else if(i==1)reminder();
                else if(i==2)refresh();
                else if(i==3)manageMedia();
                else cleanupSetting();
            }).show();
    }
    void styleTabs(){
        backup.setSelected(!organize);
        organizeTab.setSelected(organize);
        backup.setTextColor(organize?GRAY:INK);
        organizeTab.setTextColor(organize?INK:GRAY);
        if(organize){
            GradientDrawable border=shape(Color.WHITE,22);
            border.setStroke(dp(2),RED);
            submit.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x20CA1724),border,null));
        }else submit.setBackgroundResource(R.drawable.submit);
        ((ImageView)findViewById(R.id.submitIcon)).setImageResource(organize?R.drawable.trash:R.drawable.upload);
        copy.setTextColor(organize?RED:INK);
    }
    void switchMode(boolean mode){
        if(busy||moving||dragging||organize==mode)return;
        organize=mode;
        month=prefs.getString(Review.key("month",mode),month);
        styleTabs();
        rebuild();
    }

    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);
        state.putBoolean("organize",organize);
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
        showStatus("Checking device folders…");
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
                    showStatus("Sync failed · Retry in Settings");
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
        for(Library x:all){
            if(!organize&&x.duplicate)continue;
            months.computeIfAbsent(x.month,k->new ArrayList<>()).add(x);
        }
        // Keep completed months in place, even after returning from preview or a rescan.
        if(months.isEmpty())month="";
        else if(!months.containsKey(month)){
            String nearby=month.isEmpty()?null:months.higherKey(month);
            month=nearby==null?months.lastKey():nearby;
        }
        render();
    }
    String pretty(String m){return YearMonth.parse(m).format(DateTimeFormatter.ofPattern("MMMM yyyy"));}
    void stepMonth(boolean newer){
        if(busy||moving||dragging)return;
        String target=Review.adjacent(months.navigableKeySet(),month,newer);
        if(target!=null){month=target;renderMonth();}
    }
    void updateArrow(int id,boolean newer){
        View arrow=findViewById(id);
        String target=Review.adjacent(months.navigableKeySet(),month,newer);
        arrow.setEnabled(target!=null);
        arrow.setAlpha(target==null?.25f:1f);
        String action=newer?"Next month":"Previous month";
        arrow.setContentDescription(target==null?action:action+", "+pretty(target));
    }
    void choose(){
        if(busy||moving||dragging)return;
        if(months.isEmpty()){if(all.isEmpty())access();else refresh();return;}
        String[] keys=months.descendingKeySet().toArray(new String[0]),names=new String[keys.length];
        int selected=0;
        for(int i=0;i<keys.length;i++){
            names[i]=pretty(keys[i])+"   ·   "+remaining(months.get(keys[i]))+" left";
            if(keys[i].equals(month))selected=i;
        }
        new AlertDialog.Builder(this).setTitle("Choose month").setSingleChoiceItems(names,selected,(d,i)->{
            d.dismiss();
            if(months.containsKey(keys[i])){month=keys[i];renderMonth();}
        }).show();
    }
    void render(){
        pending.clear();
        for(List<Library> list:months.descendingMap().values())for(Library x:list){
            if(decision(x)==Review.pending(organize))pending.add(x);
        }
        renderMonth();
    }
    // Month navigation never changes the pending batch. Only scan the visible month.
    void renderMonth(){
        moving=false;
        dragging=false;
        status.setTextColor(GRAY);
        card.animate().cancel();
        card.setTranslationX(0);card.setTranslationY(0);card.setRotation(0);
        current=null;
        next=null;
        List<Library> entries=months.getOrDefault(month,Collections.emptyList());
        int total=entries.size(),left=0;
        for(Library x:entries){
            if(decision(x)==Review.NEW){
                left++;
                if(current==null)current=x;
                else if(next==null)next=x;
            }
        }
        if(total>0)prefs.edit().putString(Review.key("month",organize),month).apply();
        String text=total==0?"Library":pretty(month);
        title.setContentDescription(text);
        if(total>0 && getResources().getConfiguration().screenWidthDp<360)
            text=YearMonth.parse(month).format(DateTimeFormatter.ofPattern("MMM yyyy"));
        title.setText(text);
        updateArrow(R.id.earlier,false);
        updateArrow(R.id.later,true);
        counts.setText((total-left)+" of "+total);
        counts.setContentDescription(left+" left");
        progress.setMax(Math.max(1,total));
        progress.setProgress(total-left);
        skip.setText(organize?"Mark":"Skip");
        approve.setText(organize?"Keep":"Approve");
        copy.setText((organize?"Review deletion   ·   ":"Back up ")+pending.size());
        submit.setEnabled(!pending.isEmpty());
        submit.setAlpha(pending.isEmpty()?.55f:1);
        ((View)undo.getParent()).setAlpha(prefs.contains(Review.last(organize))?1f:.5f);
        ((View)skip.getParent()).setAlpha(current==null?.4f:1f);
        ((View)approve.getParent()).setAlpha(current==null?.4f:1f);
        photo.setImageDrawable(null);
        behind.setImageDrawable(null);
        below.setVisibility(next==null?View.INVISIBLE:View.VISIBLE);
        if(current==null){
            deck.setContentDescription(null);
            label.setText(total>0?"Month complete  ✓":all.isEmpty()?"Tap to choose media":"All caught up  ✓");
            showStatus(total>0?"Choose another month above":all.isEmpty()?"Check media access in Settings":"No new files outside Swipeup");
            return;
        }
        deck.setContentDescription((current.video?"Video":"Photo")+", "+description(current)+". Tap to preview, swipe left to "+(organize?"mark for deletion":"skip")+" or right to "+(organize?"keep":"approve"));
        label.setText(description(current));
        showStatus("");
        load(current,photo);
        if(next!=null){
            nextLabel.setText("Next   ·   "+description(next));
            load(next,behind);
        }
    }
    String description(Library item){
        return (item.video?"▶  Video   ·   ":"")+DateTimeFormatter.ofPattern("MMM d · HH:mm")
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
                    if(current==item)showStatus("Thumbnail unavailable · Tap to open");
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
                showStatus("");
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
        showStatus("No available swipe to undo");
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
                " more space."+(cleanupEnabled()?" You can delete the original photos after verification.":"")+"\n\nMove changes the folder and keeps one local file in your gallery.\n\nEnable the Swipeup folder in Google Photos. Camera backup may also upload skipped items.")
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
        warning.setText(scope+" · Uncheck to keep. "+
            (Library.MODERN?"Selected files go to Android Trash.":"Permanent deletion on Android 10. This cannot be undone."));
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
        showStatus("Processing "+items.size()+" items…");
        batch=new Batch(this,action,items);
        batch.start();
    }
}
