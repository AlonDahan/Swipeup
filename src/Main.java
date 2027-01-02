package app.swipeup;
import android.app.*;
import android.content.*;
import android.os.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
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
    Goals.Notice goalNotice;
    float downX, downY;
    boolean multiTouch;
    final android.util.LruCache<String,Bitmap> frames=new android.util.LruCache<String,Bitmap>(
            (int)Math.min(48L*1024*1024,Runtime.getRuntime().maxMemory()/5)){
        @Override protected int sizeOf(String key,Bitmap frame){return frame.getAllocationByteCount();}
    };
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
    Library.Catalog index;
    List<Library> all=new ArrayList<>();
    final Map<String,Library> byKey=new HashMap<>();
    final Map<String,LinkedHashSet<Library>> open=new HashMap<>();
    final Map<String,List<Library>> pending=new TreeMap<>(Collections.reverseOrder());
    final Set<String> fresh=new HashSet<>();
    enum Filter { ALL, NEW, KEPT }
    Filter filter=Filter.ALL;
    String returnMonth="";
    boolean cloudNotice,sessionStarted,offeredRecovery;
    // The delete limit applies across months, filters and media types.
    final List<Library> deletions=new ArrayList<>();
    boolean atLimit(){return deletions.size()>=Review.LIMIT;}
    int pendingCount,unseen;
    final NavigableSet<String> unfinished=new TreeSet<>();
    final List<Library> missing=new ArrayList<>();
    final List<Library> conflicts=new ArrayList<>();
    String stack="";
    Journal journal;
    void notice(String text){Toast.makeText(this,text,Toast.LENGTH_LONG).show();}
    final NavigableMap<String,List<Library>> months=new TreeMap<>();
    volatile Library current;
    String month,completedMonth,advancedTo;
    private TextView monthNotice;
    private final Runnable hideNotice=()->monthNotice.setVisibility(View.GONE);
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
        if(getResources().getConfiguration().screenHeightDp<635){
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
        goalNotice=new Goals.Notice(this);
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
        deck.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            if(r-l!=or-ol||b-t!=ob-ot)loadCards();
        });
        for(FrameLayout layer:new FrameLayout[]{below,card}){
            layer.findViewById(R.id.shade).setBackground(new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0x00051020,0x93051020,0xa0051020,0xffffffff}));
        }
        monthNotice=findViewById(R.id.monthNotice);
        monthNotice.setBackground(shape(0xf7082847,20));
        status=findViewById(R.id.status);
        status.setBackground(shape(0xf8ffffff,22));
        status.setElevation(dp(2));
        LinearLayout actions=findViewById(R.id.actions);
        skip=action(actions,R.drawable.cross,"Skip",v->decide(1));
        undo=action(actions,R.drawable.undo,"Undo",v->undo());
        approve=action(actions,R.drawable.check,"Approve",v->decide(2));
        copy=findViewById(R.id.copy);
        submit=findViewById(R.id.submit);
        submit.setOnClickListener(v->confirm(false));
        submit.setFocusable(true);
        styleTabs();
    }
    public void onCreate(Bundle state){
        super.onCreate(state);
        prefs=getSharedPreferences("review",0);
        Goals.migrate(prefs);
        journal=new Journal(this);
        if(state!=null){
            filter=Filter.values()[state.getInt("filter",0)];
            returnMonth=state.getString("returnMonth","");
            sessionStarted=true;
            fresh.addAll(getSharedPreferences("discovery",0).getStringSet("fresh",Collections.emptySet()));
            cloudNotice=state.getBoolean("cloud",false);
        }
        // Restore an interrupted activity, but always begin a new session in Organize.
        organize=state==null || state.getBoolean("organize",true);
        month=prefs.getString(Review.key("month",organize),"");
        if(state!=null)month=state.getString("visibleMonth",month);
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
                if(commit&&shift<0&&organize&&atLimit()){
                    status.setTextColor(RED);
                    showStatus("500 item limit · Review deletion or undo");
                    return true;
                }
                status.setTextColor(commit?(shift>0?GREEN:RED):GRAY);
                showStatus(commit?"Release to "+(shift>0?(organize?"keep":"approve"):(organize?"mark for deletion":"skip"))
                                     :"Release to cancel  ·  Drag farther to decide");
                return true;
            }
        });
        deck.setOnLongClickListener(v->{if(group().size()>1)compare();else preview();return true;});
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
                "Delete originals after Copy · "+(cleanupEnabled()?"On":"Off"),
                "New since last visit","Local copies & Google Photos","Last operation",
                "Goal banner · "+goalNotice.styleName(),"Transfer decisions","Check for updates"},(dialog,i)->{
                if(i==0)access();
                else if(i==1)reminder();
                else if(i==2){index=null;refresh();}
                else if(i==3)manageMedia();
                else if(i==4)cleanupSetting();
                else if(i==5){if(unseen>0)filter(Filter.NEW);else notice("No new unreviewed files in this mode.");}
                else if(i==6)copies();
                else if(i==7)operation();
                else if(i==8)goalNotice.chooseStyle();
                else if(i==9)transfer();
                else openLink("https://github.com/AlonDahan/Swipeup/releases/latest");
            }).show();
    }
    void styleTabs(){
        findViewById(R.id.goal).setVisibility(organize?View.VISIBLE:View.GONE);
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
        goalNotice.hide(false);
        clearAdvance();
        filter=Filter.ALL;
        organize=mode;
        month=prefs.getString(Review.key("month",mode),month);
        styleTabs();
        rebuild();
    }

    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);
        state.putBoolean("organize",organize);
        state.putInt("filter",filter.ordinal());
        state.putString("returnMonth",returnMonth);
        state.putString("visibleMonth",month);
        state.putBoolean("cloud",cloudNotice);
    }

    @Override protected void onResume(){
        super.onResume();
        resumed=true;
        previewing=false;
        getContentResolver().registerContentObserver(android.net.Uri.parse("content://media"),true,observer);
        if(batch==null&&!busy)refresh();
    }
    @Override protected void onPause(){
        resumed=false;
        goalNotice.hide(false);
        handler.removeCallbacks(sync);
        getContentResolver().unregisterContentObserver(observer);
        super.onPause();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==Batch.REQUEST&&batch!=null)batch.result(result==RESULT_OK);
        if(result!=RESULT_OK||data==null)return;
        if((request==Transfer.EXPORT||request==Transfer.IMPORT)&&data.getData()!=null)
            Transfer.run(this,data.getData(),request==Transfer.EXPORT);
        if(request==305){
            String key=data.getStringExtra("choice");
            Library pick=byKey.get(key);
            if(pick!=null && organize==data.getBooleanExtra("mode",true) && decision(pick)==Review.NEW){
                previewing=false;
                chooseItem(pick,Review.RIGHT);
            }
        }
    }
    void refresh(){
        if(batch!=null)return;
        busy=true;
        int token=++version;
        Library.Catalog previous=index;
        showStatus("Checking device folders…");
        io.execute(()->{
            try{
                Library.Catalog library=Library.scan(getApplicationContext(),prefs,previous);
                runOnUiThread(()->{
                    if(isDestroyed()||version!=token)return;
                    busy=false;
                    index=library;
                    all=library.items;
                    discover();
                    rebuild();
                    if(journal.interrupted()&&!offeredRecovery&&resumed){
                        offeredRecovery=true;
                        operation();
                    }else if(resumed&&organize&&!isFinishing())Goals.celebrate(this);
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
    void discover(){
        SharedPreferences seen=getSharedPreferences("discovery",0);
        Set<String> last=seen.getStringSet("seen",null);
        Set<String> now=new HashSet<>();
        if(!sessionStarted)fresh.clear();
        for(Library x:all){
            now.add(x.key);
            if(last!=null&&!last.contains(x.key))fresh.add(x.key);
        }
        sessionStarted=true;
        if(last==null||!last.equals(now)){
            // A temporary loss of access should not reset the baseline.
            if(!now.isEmpty()||last==null){
                seen.edit().putStringSet("seen",now).putStringSet("fresh",new HashSet<>(fresh)).apply();
            }
        }else if(!fresh.equals(seen.getStringSet("fresh",Collections.emptySet())))
            seen.edit().putStringSet("fresh",new HashSet<>(fresh)).apply();
    }
    int left(String m){return open.containsKey(m)?open.get(m).size():0;}
    void filter(Filter kind){
        if(busy||moving||dragging)return;
        clearAdvance();
        if(kind!=Filter.ALL&&filter==Filter.ALL)returnMonth=month;
        if(kind==Filter.KEPT){organize=false;styleTabs();}
        if(kind==Filter.ALL)month=returnMonth;
        filter=kind;rebuild();
        if(kind==Filter.NEW&&!unfinished.isEmpty()&&left(month)==0){month=unfinished.last();renderMonth();}
    }
    boolean eligible(Library x){return organize||!x.duplicate;}
    boolean kept(Library x){return prefs.getInt(Review.key(x.key,true),0)==Review.RIGHT&&!x.duplicate;}
    void rebuild(){
        months.clear();byKey.clear();open.clear();pending.clear();unfinished.clear();
        missing.clear();conflicts.clear();
        pendingCount=0;unseen=0;deletions.clear();
        // The catalog is newest first. Reverse traversal also changes the order
        // within each month, without mutating the shared scan or past decisions.
        boolean oldest=prefs.getBoolean(Review.key("oldestFirst",organize),false);
        for(int i=0;i<all.size();i++){
            Library x=all.get(oldest?all.size()-1-i:i);
            byKey.put(x.key,x);
            if(x.missing)missing.add(x);
            if(prefs.getInt(Review.key(x.key,true),0)==Review.LEFT)deletions.add(x);
            if(History.conflict(prefs,x.key))conflicts.add(x);
            if(!eligible(x))continue;
            int value=decision(x);
            if(value==Review.NEW&&fresh.contains(x.key))unseen++;
            if(filter==Filter.NEW&&!fresh.contains(x.key))continue;
            if(filter==Filter.KEPT&&!kept(x))continue;
            months.computeIfAbsent(x.month,k->new ArrayList<>()).add(x);
            if(value==Review.NEW){
                open.computeIfAbsent(x.month,k->new LinkedHashSet<>()).add(x);
                unfinished.add(x.month);
            }else if(value==Review.pending(organize)){
                pending.computeIfAbsent(x.month,k->new ArrayList<>()).add(x);
                pendingCount++;
            }
        }
        Goals.update(this);
        stack=History.get(prefs,organize);
        if(months.isEmpty())month="";
        else if(!months.containsKey(month)){
            String nearby=month.isEmpty()?null:months.higherKey(month);
            month=nearby==null?months.lastKey():nearby;
        }
        renderMonth();
    }
    String pretty(String m){return YearMonth.parse(m).format(DateTimeFormatter.ofPattern("MMMM yyyy"));}
    void jumpToEnd(boolean oldest){
        if(busy||moving||dragging)return;
        String target=Review.endMonth(unfinished,months.navigableKeySet(),oldest);
        if(target==null)return;
        clearAdvance();
        prefs.edit().putBoolean(Review.key("oldestFirst",organize),oldest).apply();
        month=target;
        rebuild();
    }
    void stepMonth(boolean newer){
        if(busy||moving||dragging)return;
        String target=Review.adjacent(months.navigableKeySet(),month,newer);
        if(target!=null){goalNotice.hide(false);month=target;renderMonth();}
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
        goalNotice.hide(false);
        Picker.show(this,month.substring(0,4));
    }
    private void clearAdvance(){
        completedMonth=advancedTo=null;
        monthNotice.removeCallbacks(hideNotice);
        hideNotice.run();
    }
    // Advance only after committing the last choice. Browsing and rescanning
    // must leave a completed month open for review.
    private void finishChoice(String done){
        if(organize)Goals.celebrate(this);
        if(!done.equals(month)||left(done)>0){renderMonth();return;}
        String target=Review.unfinished(unfinished,done);
        if(target==null){renderMonth();return;}
        completedMonth=done;
        month=advancedTo=target;
        renderMonth();
        monthNotice.setText(pretty(done)+" complete  ✓\nNow reviewing "+pretty(target));
        monthNotice.setVisibility(View.VISIBLE);
        monthNotice.postDelayed(hideNotice,5000);
    }
    void renderMonth(){
        if(completedMonth!=null&&(!month.equals(advancedTo)||!months.containsKey(completedMonth)
            ||left(completedMonth)>0))clearAdvance();
        moving=false;
        dragging=false;
        status.setTextColor(GRAY);
        card.animate().cancel();
        card.setTranslationX(0);card.setTranslationY(0);card.setRotation(0);
        int total=months.getOrDefault(month,Collections.emptyList()).size(),left=left(month);
        Iterator<Library> it=left==0?Collections.<Library>emptyList().iterator():open.get(month).iterator();
        current=it.hasNext()?it.next():null;
        next=it.hasNext()?it.next():null;
        if(filter==Filter.ALL&&total>0&&!month.equals(prefs.getString(Review.key("month",organize),"")))
            prefs.edit().putString(Review.key("month",organize),month).apply();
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
        int here=pending.getOrDefault(month,Collections.emptyList()).size();
        copy.setText((organize?"Review deletion   ·   ":"Back up ")+here);
        submit.setEnabled(here>0);
        submit.setAlpha(here==0?.55f:1);
        TextView scope=findViewById(R.id.scope);
        boolean full=organize&&atLimit();
        scope.setVisibility(full||pendingCount>here?View.VISIBLE:View.GONE);
        scope.setText((pendingCount-here)+" in other months   ·   Review all "+pendingCount);
        if(full)scope.setText("Limit reached  ·  Review all "+deletions.size());
        scope.setOnClickListener(v->confirm(true));
        shortcuts();
        ((View)undo.getParent()).setAlpha(stack.isEmpty()?.5f:1f);
        ((View)skip.getParent()).setAlpha(current==null||full?.4f:1f);
        ((View)approve.getParent()).setAlpha(current==null?.4f:1f);
        photo.setImageDrawable(null);
        behind.setImageDrawable(null);
        below.setVisibility(next==null?View.INVISIBLE:View.VISIBLE);
        if(current==null){
            deck.setContentDescription(null);
            label.setText(total>0?"Month complete  ✓":all.isEmpty()?"Tap to choose media":"All caught up  ✓");
            showStatus(filter!=Filter.ALL?"Return to all months above":total>0?"Choose another month above":all.isEmpty()?"Check media access in Settings":"No new files outside Swipeup");
            return;
        }
        if(full)deck.setContentDescription("500 item limit reached. Tap to preview or swipe right to keep.");
        else deck.setContentDescription((current.video?"Video":"Photo")+", "+description(current)+". Tap to preview, swipe left to "+(organize?"mark for deletion":"skip")+" or right to "+(organize?"keep":"approve"));
        label.setText(description(current));
        showStatus("");
        loadCards();
        if(next!=null)nextLabel.setText("Next   ·   "+description(next));
    }
    String description(Library item){
        return (item.video?"▶  Video   ·   ":"")+DateTimeFormatter.ofPattern("MMM d · HH:mm")
            .format(Instant.ofEpochMilli(item.date).atZone(ZoneId.systemDefault()));
    }
    private void loadCards(){
        if(deck.getWidth()<=0||deck.getHeight()<=0)return;
        if(current!=null)load(current,photo);
        if(next!=null)load(next,behind);
    }
    private void load(Library item,ImageView view){
        int w=deck.getWidth(),h=deck.getHeight();
        String key=item.key+"@"+item.generation+":"+w+"x"+h;
        view.setTag(key);
        Bitmap cached=frames.get(key);
        if(cached!=null){view.setImageBitmap(cached);return;}
        io.execute(()->{
            if(item!=current&&item!=next)return;
            try{
                Bitmap b=frames.get(key);
                if(b==null){
                    b=PhotoSource.card(getContentResolver(),item,w,h,true);
                    frames.put(key,b);
                }
                Bitmap image=b;
                runOnUiThread(()->{
                    if(!isDestroyed()&&key.equals(view.getTag())&&(view==photo?current:next)==item)
                        view.setImageBitmap(image);
                });
            }catch(Exception|OutOfMemoryError e){
                runOnUiThread(()->{
                    if(isDestroyed()||!key.equals(view.getTag()))return;
                    if(current==item)showStatus("Preview unavailable · Tap to open");
                    if(next==item)nextLabel.setText("Next preview unavailable");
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
            hideNotice.run();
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
    void chip(String text,Runnable action){
        LinearLayout row=findViewById(R.id.shortcuts);
        TextView tag=new TextView(this);
        tag.setText(text);tag.setTextColor(getColor(R.color.teal));tag.setTextSize(14);
        tag.setTypeface(Typeface.DEFAULT_BOLD);tag.setGravity(Gravity.CENTER);
        tag.setPadding(dp(13),0,dp(13),0);tag.setBackgroundResource(R.drawable.month);
        tag.setOnClickListener(v->{if(!busy&&!dragging&&!moving)action.run();});
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-2,dp(36));
        params.rightMargin=dp(8);row.addView(tag,params);
    }
    void shortcuts(){
        LinearLayout row=findViewById(R.id.shortcuts);row.removeAllViews();
        if(filter!=Filter.ALL)chip((filter==Filter.NEW?"New":"Kept")+"   ×   All months",()->filter(Filter.ALL));
        if(!conflicts.isEmpty())chip("Resolve "+conflicts.size()+" conflicts",()->resolve(conflicts.get(0)));
        if(current==null){
            String target=Review.unfinished(unfinished,month);
            if(target!=null)chip("Next · "+pretty(target)+" ("+left(target)+")",()->{month=target;renderMonth();});
        }
        String done=current==null?month:completedMonth;
        if(done!=null&&!done.isEmpty()){
            int selected=pending.getOrDefault(done,Collections.emptyList()).size();
            if(!done.equals(month)&&selected>0)
                chip("‹ "+pretty(done)+" · "+selected+" selected",()->{month=done;renderMonth();});
            if(organize&&filter==Filter.ALL){
                int n=0;
                for(Library item:months.get(done))if(kept(item)&&prefs.getInt(item.key,0)==Review.NEW)n++;
                if(n>0)chip("Review "+n+" kept for backup"+(done.equals(month)?"":" · "+pretty(done)),
                    ()->{month=done;filter(Filter.KEPT);});
            }
        }
        if(group().size()>1)chip("Compare "+group().size(),this::compare);
        if(unseen>0&&filter==Filter.ALL)chip(unseen+" new",()->filter(Filter.NEW));
        if(!missing.isEmpty())chip(missing.size()+" missing locally",this::copies);
        if(cloudNotice)chip("Saved locally · Check Photos",this::photos);
        if(journal.interrupted())chip("Interrupted operation",this::operation);
        findViewById(R.id.tools).setVisibility(row.getChildCount()>0?View.VISIBLE:View.GONE);
        findViewById(R.id.tools).scrollTo(0,0);
    }
    List<Library> group(){
        List<Library> result=new ArrayList<>();
        if(current==null||current.video||!open.containsKey(month))return result;
        for(Library item:open.get(month)){
            if(!Review.burst(current.date,item.date)||result.size()==8)break;
            if(!item.video)result.add(item);
        }
        return result;
    }
    void compare(){
        List<Library> group=group();
        if(group.size()<2||busy||moving||dragging||previewing)return;
        ArrayList<String> paths=new ArrayList<>(),keys=new ArrayList<>();
        for(Library x:group){paths.add(x.uri.toString());keys.add(x.key);}
        previewing=true;
        startActivityForResult(new Intent(this,Preview.class).setData(current.uri)
            .putStringArrayListExtra("paths",paths).putStringArrayListExtra("keys",keys)
            .putExtra("mode",organize),305);
    }
    void decide(int choice){
        if(moving||busy||dragging||current==null)return;
        chooseItem(current,choice);
    }
    private boolean allowMark(Library item){
        if(Review.canMark(deletions.size(),prefs.getInt(Review.key(item.key,true),Review.NEW)))return true;
        card.animate().translationX(0).translationY(0).rotation(0).setDuration(150);
        showStatus("");
        if(organize)goalNotice.showLimit();
        else notice("500 item limit. Review deletion in Organize first.");
        return false;
    }
    void chooseItem(Library item,int choice){
        if(organize&&choice==Review.LEFT&&!allowMark(item))return;
        if(choice==Review.pending(organize)&&prefs.getInt(Review.key(item.key,!organize),0)==Review.pending(!organize)){
            card.animate().translationX(0).translationY(0).setDuration(150);
            showStatus("");resolve(item);return;
        }
        if(open.get(item.month)==null||!open.get(item.month).remove(item))return;
        clearAdvance();
        stack=Review.push(stack,item.key);
        SharedPreferences.Editor edit=prefs.edit().putInt(Review.key(item.key,organize),choice)
            .putString(Review.last(organize),stack);
        int delta=Goals.markDelta(prefs,edit,item,organize,decision(item),choice);
        Goals.adjust(prefs,edit,delta);
        edit.apply();
        if(organize&&choice==Review.LEFT)deletions.add(item);
        if(delta!=0||organize&&atLimit())Goals.update(this);
        if(left(item.month)==0)unfinished.remove(item.month);
        if(fresh.contains(item.key))unseen--;
        if(choice==Review.pending(organize)){
            pending.computeIfAbsent(item.month,k->new ArrayList<>()).add(item);
            pendingCount++;
        }
        boolean reachedLimit=organize&&choice==Review.LEFT&&atLimit();
        Runnable finish=()->{
            finishChoice(item.month);
            if(reachedLimit&&resumed&&organize&&atLimit())goalNotice.showLimit();
        };
        if(previewing||item!=current||!resumed){finish.run();return;}
        moving=true;
        int dir=choice==Review.RIGHT?1:-1;
        card.animate().rotation(dir*8).translationX(dir*card.getWidth()*1.2f)
            .setDuration(180).withEndAction(finish);
    }
    void resolve(Library item){
        new AlertDialog.Builder(this).setTitle("Conflicting choices")
            .setMessage(item.name+"\n"+pretty(item.month)+"\n\nChoose one pending action. Nothing happens until you review and confirm.")
            .setNegativeButton("Cancel",null)
            .setNeutralButton("Mark for deletion",(d,i)->resolveAs(item,true))
            .setPositiveButton("Back up instead",(d,i)->resolveAs(item,false)).show();
    }
    void resolveAs(Library item,boolean delete){
        if(delete&&!allowMark(item))return;
        boolean wasFull=atLimit();
        boolean last=item.month.equals(month)&&left(month)==1&&decision(item)==Review.NEW;
        clearAdvance();
        SharedPreferences.Editor edit=prefs.edit();
        History.remove(prefs,edit,!delete,item.key);
        History.save(edit,delete,Review.push(History.get(prefs,delete),item.key));
        String key=Review.key(item.key,true);
        int choice=delete?Review.LEFT:Review.RIGHT;
        Goals.adjust(prefs,edit,Goals.markDelta(prefs,edit,item,true,prefs.getInt(key,Review.NEW),choice));
        edit.putInt(key,choice).putInt(item.key,choice).apply();
        rebuild();
        if(!wasFull&&atLimit()){
            if(organize)goalNotice.showLimit();
            else notice("500 item limit reached. Review deletion in Organize.");
        }
        Goals.celebrate(this);
        if(last)finishChoice(item.month);
    }
    void undo(){
        if(busy||moving||dragging)return;
        goalNotice.hide(true);
        for(String key:stack.split("\n")){
            Library x=byKey.get(key);
            if(x==null||!eligible(x)||decision(x)==Review.NEW||decision(x)==Review.EXPORTED)continue;
            stack=Review.forget(stack,key);
            SharedPreferences.Editor edit=prefs.edit().remove(Review.key(key,organize));
            Goals.adjust(prefs,edit,Goals.markDelta(prefs,edit,x,organize,decision(x),Review.NEW));
            History.save(edit,organize,stack);edit.apply();
            if(!months.getOrDefault(x.month,Collections.emptyList()).contains(x))filter=Filter.ALL;
            clearAdvance();month=x.month;rebuild();return;
        }
        showStatus("No available swipe to undo");
    }
    void confirm(boolean allMonths){
        if(busy||moving||dragging)return;
        goalNotice.hide(false);
        if(allMonths&&organize&&atLimit()){
            review(deletions,"All months · All filters",null);
            return;
        }
        List<Library> chosen=new ArrayList<>();
        if(allMonths)for(List<Library> items:pending.values())chosen.addAll(items);
        else chosen.addAll(pending.getOrDefault(month,Collections.emptyList()));
        if(chosen.isEmpty())return;
        String scope=allMonths?"All months":pretty(month);
        if(filter!=Filter.ALL)scope+=" · "+(filter==Filter.NEW?"New only":"Kept only");
        review(chosen,scope,null);
    }
    void review(List<Library> chosen,String scope,Batch.Action retry){
        for(Library x:chosen)if(History.conflict(prefs,x.key)){resolve(x);return;}
        if(chosen.size()>Batch.LIMIT)scope+=" · First "+Batch.LIMIT+" of "+chosen.size();
        List<Library> items=new ArrayList<>(chosen.subList(0,Math.min(Batch.LIMIT,chosen.size())));
        if(organize)Selection.deletion(this,items,scope);
        else Selection.backup(this,items,scope,retry);
    }
    void start(Batch.Action action,List<Library> items){
        if(busy||items.isEmpty()||organize!=action.organize())return;
        for(Library item:items)if(History.conflict(prefs,item.key)){resolve(item);return;}
        busy=true;
        showStatus("Processing "+items.size()+" items…");
        batch=new Batch(this,action,items);
        batch.start();
    }
    void operation(){
        String type=journal.action();
        boolean deletion="DELETE".equals(type)||"PERMANENT".equals(type);
        List<Library> remaining=new ArrayList<>();
        for(String key:journal.unfinished()){
            Library item=byKey.get(key);
            if(item!=null && (deletion||!item.duplicate) && !type.equals("CLEANUP") && !type.equals("PURGE")
                    && prefs.getInt(Review.key(key,deletion),0)==Review.pending(deletion))remaining.add(item);
        }
        AlertDialog.Builder dialog=new AlertDialog.Builder(this).setTitle("Last operation")
            .setMessage(journal.report()+(type.equals("CLEANUP")?"\nReview originals individually in Organize.":""))
            .setNegativeButton("Close",null);
        if(!remaining.isEmpty())dialog.setPositiveButton("Review "+remaining.size(),(d,i)->{
            organize=deletion;filter=Filter.ALL;styleTabs();rebuild();
            review(remaining,"Retry · "+type,deletion?Batch.Action.PERMANENT:Batch.Action.valueOf(type));
        });
        dialog.show();
    }
    void transfer(){
        new AlertDialog.Builder(this).setTitle("Transfer decisions")
            .setMessage("Save a private text file with content fingerprints, Keep, Skip and pending backup choices. No photos, deletion marks or cloud status. Import checks unique matches and keeps your existing choices. Reading videos may take time.")
            .setNegativeButton("Cancel",null).setNeutralButton("Export",(d,i)->Transfer.pick(this,true))
            .setPositiveButton("Import",(d,i)->Transfer.pick(this,false)).show();
    }
    void openLink(String url){
        try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(url)));}
        catch(ActivityNotFoundException e){notice("No app available to open this link.");}
    }
    void photos(){
        Intent launch=getPackageManager().getLaunchIntentForPackage("com.google.android.apps.photos");
        if(launch==null){notice("Google Photos is not installed.");return;}
        cloudNotice=false;
        try{startActivity(launch);}catch(ActivityNotFoundException e){notice("Open Google Photos to check uploads.");}
    }
    void copies(){
        boolean full=Library.readable(this,false)&&Library.readable(this,true);
        AlertDialog.Builder dialog=new AlertDialog.Builder(this).setTitle("Local copies & Google Photos")
            .setMessage("Swipeup checks local folders only. Enable folder backup and check uploads in Google Photos. Camera backup may include skipped files.\n\n"+
                (full?"":"Limited access. Grant full media access to check all local copies.\n")+
                missing.size()+" previously exported sources without a matching local copy in accessible storage.")
            .setNegativeButton("Close",null).setPositiveButton("Google Photos",(d,i)->photos());
        if(!missing.isEmpty())dialog.setNeutralButton("Review missing",(d,i)->{
            List<Library> list=new ArrayList<>(missing);
            String[] names=new String[list.size()];
            for(int j=0;j<names.length;j++)names[j]=list.get(j).name+" · "+pretty(list.get(j).month);
            new AlertDialog.Builder(this).setTitle("Return to backup review?")
                .setItems(names,(a,j)->{
                    Library x=list.get(j);
                    if(!Library.readable(this,x.video)){notice("Check media access first.");return;}
                    new AlertDialog.Builder(this).setTitle(x.name)
                      .setMessage("Return this source to the backup queue? No copy will be made until you approve it.")
                      .setNegativeButton("Cancel",null).setPositiveButton("Review again",(b,k)->{
                        prefs.edit().remove(x.key).apply();organize=false;filter=Filter.ALL;month=x.month;
                        styleTabs();refresh();
                      }).show();
                }).show();
        });
        dialog.show();
    }
}
