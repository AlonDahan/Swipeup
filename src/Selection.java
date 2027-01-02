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

    static void deletion(Main s,List<Library> items,String scope){
        Set<Library> selected=new LinkedHashSet<>(items);
        Dialog dialog=new Dialog(s,R.style.Swipeup);
        dialog.setContentView(R.layout.deletion);
        dialog.findViewById(R.id.cancelSelection).setOnClickListener(v->dialog.dismiss());
        TextView detail=dialog.findViewById(R.id.selectionScope);
        detail.setText(scope+"\nTap to preview. Uncheck to keep.");
        TextView count=dialog.findViewById(R.id.selectedCount);
        TextView bytes=dialog.findViewById(R.id.selectedSize);
        Button confirm=dialog.findViewById(R.id.commitSelection);
        Runnable update=()->{
            long total=0;
            int videos=0;
            for(Library item:selected){total+=item.bytes;if(item.video)videos++;}
            int n=selected.size();
            String kind=videos==0?"photo":videos==n?"video":"item";
            count.setText(n+" "+kind+(n==1?"":"s")+" selected");
            bytes.setText(size(s,total));
            dialog.findViewById(R.id.permanence).setVisibility(n==0?View.INVISIBLE:View.VISIBLE);
            confirm.setText(n==0?"Keep all":"Delete");
            confirm.setBackground(s.shape(n==0?s.getColor(R.color.teal):Main.RED,28));
        };
        update.run();
        GridView list=dialog.findViewById(R.id.selectedGrid);
        int columns=Math.min(items.size(),s.getResources().getConfiguration().screenWidthDp>=600?4:2);
        list.setNumColumns(columns);
        list.setAdapter(new BaseAdapter(){
            public int getCount(){return items.size();}
            public Library getItem(int i){return items.get(i);}
            public long getItemId(int i){return i;}
            public View getView(int i,View recycled,ViewGroup parent){
                Library item=items.get(i);
                FrameLayout cell=(FrameLayout)recycled;
                // GridView can measure and recycle the first child before the
                // parent has a width. Size the thumbnail itself during that pass.
                int fallback=s.getResources().getDisplayMetrics().widthPixels-s.dp(32+8*(columns-1));
                int w=list.getColumnWidth()>0?list.getColumnWidth():Math.max(s.dp(80),fallback/columns);
                int h=items.size()==1?Math.min(s.dp(360),w):Math.max(s.dp(80),Math.min(s.dp(210),w*3/4));
                if(cell==null){
                    cell=new FrameLayout(s);
                    ImageView thumb=new ImageView(s);
                    thumb.setScaleType(items.size()==1?ImageView.ScaleType.FIT_CENTER:ImageView.ScaleType.CENTER_CROP);
                    thumb.setBackground(s.shape(0xffeef4f5,14));
                    thumb.setClipToOutline(true);
                    cell.addView(thumb,-1,h);
                    CheckBox box=new CheckBox(s);
                    box.setButtonDrawable(null);
                    box.setBackground(null);
                    box.setForeground(s.getDrawable(R.drawable.selection_check));
                    box.setForegroundGravity(Gravity.CENTER);
                    cell.addView(box,new FrameLayout.LayoutParams(s.dp(48),s.dp(48),Gravity.TOP|Gravity.RIGHT));
                    TextView badge=new TextView(s);
                    badge.setText("▶  Video");badge.setTextColor(Color.WHITE);
                    badge.setBackground(s.shape(0x990b1a48,8));
                    badge.setPadding(s.dp(6),s.dp(2),s.dp(6),s.dp(2));
                    FrameLayout.LayoutParams corner=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.LEFT);
                    corner.setMargins(s.dp(8),0,0,s.dp(8));cell.addView(badge,corner);
                }
                ImageView thumb=(ImageView)cell.getChildAt(0);
                thumb.getLayoutParams().height=h;
                CheckBox box=(CheckBox)cell.getChildAt(1);
                cell.getChildAt(2).setVisibility(item.video?View.VISIBLE:View.GONE);
                box.setOnCheckedChangeListener(null);box.setChecked(selected.contains(item));
                box.setContentDescription("Select "+item.name);
                thumb.setAlpha(box.isChecked()?1f:.45f);
                box.setOnCheckedChangeListener((v,checked)->{
                    if(checked)selected.add(item);else selected.remove(item);
                    thumb.setAlpha(checked?1f:.45f);
                    update.run();
                });
                thumb.setImageDrawable(null);thumb.setTag(item);
                thumb.setContentDescription("Preview "+item.name);
                thumb.setOnClickListener(v->s.startActivity(new Intent(s,Preview.class)
                    .setData(item.uri).putExtra("video",item.video)));
                Main.io.execute(()->{
                    try{
                        Bitmap b=PhotoSource.card(s.getContentResolver(),item,w,h,items.size()!=1);
                        s.runOnUiThread(()->{if(thumb.getTag()==item)thumb.setImageBitmap(b);});
                    }catch(Exception|OutOfMemoryError ignored){}
                });
                return cell;
            }
        });
        confirm.setOnClickListener(v->{
            if(s.busy||!s.organize||!s.resumed||!dialog.isShowing()){s.notice("Please review again.");return;}
            dialog.dismiss();
            SharedPreferences.Editor edit=s.prefs.edit();
            String history=History.get(s.prefs,true);
            int delta=0;
            for(Library item:items)if(!selected.contains(item)){
                String key=Review.key(item.key,true);
                delta+=Goals.markDelta(s.prefs,edit,item,true,s.prefs.getInt(key,Review.NEW),Review.RIGHT);
                edit.putInt(key,Review.RIGHT);
                history=Review.forget(history,item.key);
            }
            Goals.adjust(s.prefs,edit,delta);
            History.save(edit,true,history);edit.apply();
            s.rebuild();
            if(!selected.isEmpty())s.start(Batch.Action.PERMANENT,new ArrayList<>(selected));
        });
        dialog.show();
        dialog.getWindow().setLayout(-1,-1);
    }
}
