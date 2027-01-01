package app.swipeup;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.Environment;
import android.view.*;
import android.widget.*;
import java.util.*;

final class Selection {
    static String size(Main s,long bytes){return android.text.format.Formatter.formatFileSize(s,bytes);}
    static String summary(Main s,Collection<Library> items){
        long bytes=0;
        int videos=0;
        for(Library x:items){bytes+=x.bytes;if(x.video)videos++;}
        int photos=items.size()-videos;
        return photos+(photos==1?" photo":" photos")+" · "+videos+(videos==1?" video":" videos")+" · "+size(s,bytes);
    }
    static void backup(Main s,List<Library> items,String scope,Batch.Action retry){
        long required=0;
        Map<String,Integer> months=new TreeMap<>(Collections.reverseOrder());
        for(Library x:items){required+=x.bytes;months.merge(x.month,1,Integer::sum);}
        long available=Environment.getExternalStorageDirectory().getUsableSpace();
        boolean space=Review.fits(available,required);
        StringBuilder details=new StringBuilder();
        if(months.size()>1)for(Map.Entry<String,Integer> e:months.entrySet())
            details.append("\n").append(s.pretty(e.getKey())).append(" · ").append(e.getValue());
        AlertDialog.Builder prompt=new AlertDialog.Builder(s).setTitle("Back up "+items.size()+(items.size()==1?" item?":" items?"))
            .setMessage(scope+"\n"+summary(s,items)+details+"\n\nPictures/Swipeup · Movies/Swipeup\n\n"+
                "Copy · Keep originals. Needs up to "+size(s,required)+" more space. "+size(s,available)+" free."+
                (!space?" Insufficient free space.":"")+(s.cleanupEnabled()?" Verified photos can be reviewed for cleanup.":"")+
                "\n\nMove · Change folders on the same drive. One local file stays visible in your gallery."+
                "\n\nLocal storage only. Check uploads in Google Photos. Camera backup can include skipped items.")
            .setNegativeButton("Cancel",null);
        if(retry!=Batch.Action.MOVE)prompt.setNeutralButton("Copy",(d,i)->s.start(Batch.Action.COPY,items));
        if(retry!=Batch.Action.COPY)prompt.setPositiveButton("Move",(d,i)->s.start(Batch.Action.MOVE,items));
        AlertDialog dialog=prompt.show();
        if(!space)dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setEnabled(false);
    }

    static void permanent(Main s,List<Library> items,String scope,Runnable approved){
        if(items.isEmpty()||s.busy)return;
        StringBuilder details=new StringBuilder(scope).append("\n").append(summary(s,items));
        details.append("\n\nThese local files will be deleted permanently. You cannot restore them from Trash or undo this in Swipeup.\n");
        for(Library item:items)details.append("\n").append(item.name);
        int n=items.size();
        AlertDialog dialog=new AlertDialog.Builder(s)
            .setTitle("Permanently delete "+n+(n==1?" item?":" items?"))
            .setMessage(details.toString())
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Delete forever",(d,i)->{
                if(!s.busy&&s.organize&&s.resumed)approved.run();
                else s.notice("Please review the selection again.");
            }).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(Main.RED);
    }

    static void deletion(Main s,List<Library> items,String scope){
        Set<Library> selected=new LinkedHashSet<>(items);
        LinearLayout body=new LinearLayout(s);
        body.setOrientation(LinearLayout.VERTICAL);
        TextView warning=new TextView(s);
        warning.setTextSize(14);warning.setTextColor(Main.INK);
        warning.setPadding(s.dp(16),s.dp(6),s.dp(16),s.dp(6));
        warning.setText(scope+"\nTap to preview. Uncheck to keep. "+
            (Library.MODERN?"Items in Trash may still use storage.":"Permanent deletion on Android 10. This cannot be undone."));
        body.addView(warning,-1,-2);
        TextView total=new TextView(s);
        total.setGravity(Gravity.CENTER);total.setTypeface(Typeface.DEFAULT_BOLD);total.setTextColor(Main.INK);
        body.addView(total,-1,s.dp(36));
        Button confirm=new Button(s);
        confirm.setTextColor(Main.RED);
        Button forever=new Button(s,null,android.R.attr.borderlessButtonStyle);
        forever.setAllCaps(false);
        forever.setTextColor(Main.RED);
        forever.setText("Delete permanently…");
        Runnable update=()->{
            total.setText(summary(s,selected));
            int n=selected.size();
            confirm.setText(n==0?"Keep all":(Library.MODERN?"Move to Trash · ":"Delete permanently · ")+n);
            forever.setVisibility(n>0&&Library.MODERN?View.VISIBLE:View.GONE);
        };
        update.run();
        GridView list=new GridView(s);
        int columns=Math.min(items.size(),s.getResources().getConfiguration().screenWidthDp<380?2:3);
        list.setNumColumns(columns);
        list.setPadding(s.dp(10),0,s.dp(10),0);
        list.setAdapter(new BaseAdapter(){
            public int getCount(){return items.size();}
            public Library getItem(int i){return items.get(i);}
            public long getItemId(int i){return i;}
            public View getView(int i,View recycled,ViewGroup parent){
                Library item=items.get(i);
                LinearLayout cell=(LinearLayout)recycled;
                if(cell==null){
                    cell=new LinearLayout(s);cell.setOrientation(LinearLayout.VERTICAL);
                    cell.setPadding(s.dp(3),s.dp(3),s.dp(3),s.dp(6));
                    ImageView thumb=new ImageView(s);
                    thumb.setScaleType(items.size()==1?ImageView.ScaleType.FIT_CENTER:ImageView.ScaleType.CENTER_CROP);
                    thumb.setBackgroundColor(0xffeef4f5);
                    cell.addView(thumb,-1,s.dp(items.size()==1?190:116));
                    CheckBox box=new CheckBox(s);box.setTextSize(12);box.setTextColor(Main.INK);
                    cell.addView(box,-1,s.dp(52));
                }
                ImageView thumb=(ImageView)cell.getChildAt(0);
                CheckBox box=(CheckBox)cell.getChildAt(1);
                box.setOnCheckedChangeListener(null);box.setChecked(selected.contains(item));
                box.setText((item.video?"▶ ":"")+item.month+"\n"+size(s,item.bytes));
                box.setOnCheckedChangeListener((v,checked)->{
                    if(checked)selected.add(item);else selected.remove(item);
                    update.run();
                });
                thumb.setImageDrawable(null);thumb.setTag(item);
                thumb.setContentDescription("Preview "+item.name);
                thumb.setOnClickListener(v->s.startActivity(new Intent(s,Preview.class)
                    .setData(item.uri).putExtra("video",item.video)));
                int w=s.getResources().getDisplayMetrics().widthPixels/columns;
                int h=s.dp(items.size()==1?190:116);
                Main.io.execute(()->{
                    try{
                        Bitmap b=PhotoSource.card(s.getContentResolver(),item,w,h,items.size()!=1);
                        s.runOnUiThread(()->{if(thumb.getTag()==item)thumb.setImageBitmap(b);});
                    }catch(Exception|OutOfMemoryError ignored){}
                });
                return cell;
            }
        });
        body.addView(list,new LinearLayout.LayoutParams(-1,-2,1));
        LinearLayout buttons=new LinearLayout(s);
        Button cancel=new Button(s);cancel.setText("Cancel");
        buttons.setPadding(s.dp(12),s.dp(6),s.dp(12),s.dp(12));
        cancel.setBackgroundResource(R.drawable.modes);
        cancel.setTextColor(Main.INK);cancel.setAllCaps(false);
        confirm.setBackground(s.shape(0xffffeef0,22));
        confirm.setAllCaps(false);
        buttons.addView(cancel,new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,-2,2);
        params.leftMargin=s.dp(8);
        buttons.addView(confirm,params);
        body.addView(buttons,-1,-2);
        if(Library.MODERN)body.addView(forever,-1,-2);
        AlertDialog dialog=new AlertDialog.Builder(s).setTitle("Review deletion").setView(body).create();
        dialog.show();
        dialog.getWindow().setLayout(-1,ViewGroup.LayoutParams.WRAP_CONTENT);
        cancel.setOnClickListener(v->dialog.dismiss());
        java.util.function.Consumer<Batch.Action> commit=action->{
            if(s.busy||!s.organize||!dialog.isShowing()){s.notice("Please review again.");return;}
            dialog.dismiss();
            SharedPreferences.Editor edit=s.prefs.edit();
            String history=History.get(s.prefs,true);
            int delta=0;
            for(Library item:items)if(!selected.contains(item)){
                String key=Review.key(item.key,true);
                delta+=Review.markDelta(true,item.video,s.prefs.getInt(key,Review.NEW),Review.RIGHT);
                edit.putInt(key,Review.RIGHT);
                history=Review.forget(history,item.key);
            }
            Goals.adjust(s.prefs,edit,delta);
            History.save(edit,true,history);edit.apply();
            s.rebuild();
            if(!selected.isEmpty())s.start(action,new ArrayList<>(selected));
        };
        View.OnClickListener askForever=v->{
            if(s.busy){s.notice("Checking media. Please try again.");return;}
            permanent(s,new ArrayList<>(selected),scope,()->commit.accept(Batch.Action.PERMANENT));
        };
        forever.setOnClickListener(askForever);
        confirm.setOnClickListener(v->{
            if(Library.MODERN||selected.isEmpty())commit.accept(Batch.Action.DELETE);
            else askForever.onClick(v);
        });
    }
}
