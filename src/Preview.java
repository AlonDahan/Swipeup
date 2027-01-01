package app.swipeup;

import android.app.Activity;
import android.content.Intent;
import java.util.ArrayList;
import android.graphics.*;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.widget.*;

/** Local, read-only preview. No URI is shared with other apps. */
public class Preview extends Activity {
    private TextView hint;
    private VideoView video;
    private PhotoView primary;
    private int position;
    private boolean play = true;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        Uri uri = getIntent().getData();
        if (uri == null) { finish(); return; }
        boolean isVideo = getIntent().getBooleanExtra("video", false);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setFitsSystemWindows(true);
        Button close = new Button(this, null, android.R.attr.borderlessButtonStyle);
        close.setAllCaps(false);
        close.setText("←   Back to review");
        close.setTextColor(getColor(R.color.teal));
        close.setOnClickListener(v -> finish());
        LinearLayout toolbar=new LinearLayout(this);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        close.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        toolbar.addView(close,new LinearLayout.LayoutParams(0,-2,1));
        if(!isVideo){
            Button nativeSize=new Button(this,null,android.R.attr.borderlessButtonStyle);
            nativeSize.setText("1:1");nativeSize.setTextColor(getColor(R.color.teal));
            nativeSize.setContentDescription("Original pixels · 1:1");
            nativeSize.setOnClickListener(v->{if(primary!=null)primary.original();});
            toolbar.addView(nativeSize,-2,-2);
        }
        page.addView(toolbar,-1,-2);
        FrameLayout stage = new FrameLayout(this);
        stage.setBackgroundColor(Color.WHITE);
        page.addView(stage, new LinearLayout.LayoutParams(-1, 0, 1));
        hint = new TextView(this);
        hint.setGravity(Gravity.CENTER);
        hint.setTextColor(Main.GRAY);
        hint.setText("Loading…");
        int pad = Math.round(16 * getResources().getDisplayMetrics().density);
        hint.setPadding(pad,pad,pad,pad);
        page.addView(hint,-1,-2);
        setContentView(page);
        ArrayList<String> paths=getIntent().getStringArrayListExtra("paths");
        if(paths!=null && paths.size()>1){
            comparison(page,stage,paths);
            return;
        }
        if (isVideo) {
            if (state != null) {
                position = state.getInt("position");
                play = state.getBoolean("play",true);
            }
            video = new VideoView(this);
            stage.addView(video, new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
            MediaController controls = new MediaController(this);
            video.setMediaController(controls);
            video.setOnPreparedListener(player -> {
                hint.setText("Tap the video for playback controls");
                controls.show(3000);
            });
            video.setOnErrorListener((player,what,extra) -> {
                hint.setText("This video could not be played.");
                return true;
            });
            video.setVideoURI(uri);
        } else {
            primary=new PhotoView(this);
            stage.addView(primary,-1,-1);
            primary.show(uri,()->hint.setText("Pinch or double-tap to zoom"),
                    ()->hint.setText("Could not load photo detail"));
        }
    }

    @Override protected void onResume() {
        super.onResume();
        if (video != null) {
            if (position > 0) video.seekTo(position);
            if (play) video.start();
        }
    }
    @Override protected void onPause() {
        if (video != null) {
            position = video.getCurrentPosition();
            play = video.isPlaying();
            video.pause();
        }
        super.onPause();
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("position",position);
        out.putBoolean("play",play);
    }
    @Override protected void onDestroy() {
        if (video != null) video.stopPlayback();
        super.onDestroy();
    }

    private void comparison(LinearLayout page,FrameLayout stage,ArrayList<String> paths){
        ArrayList<String> keys=getIntent().getStringArrayListExtra("keys");
        boolean organize=getIntent().getBooleanExtra("mode",true);
        hint.setText("Taken within 10 seconds · Pinch to zoom both");
        LinearLayout pair=new LinearLayout(this);
        stage.addView(pair,-1,-1);
        PhotoView[] photos={new PhotoView(this),new PhotoView(this)};
        primary=photos[0];
        photos[0].peer=photos[1];photos[1].peer=photos[0];
        int[] slots={0,1};
        for(int i=0;i<2;i++){
            final int side=i;
            LinearLayout column=new LinearLayout(this);
            column.setOrientation(LinearLayout.VERTICAL);
            pair.addView(column,new LinearLayout.LayoutParams(0,-1,1));
            Button cycle=new Button(this,null,android.R.attr.borderlessButtonStyle);
            column.addView(cycle,-1,-2);
            PhotoView photo=photos[i];photo.setBackgroundColor(0xffeef5f6);
            column.addView(photo,new LinearLayout.LayoutParams(-1,0,1));
            Button choose=new Button(this,null,android.R.attr.borderlessButtonStyle);
            choose.setText(organize?"Keep this":"Approve this");
            choose.setOnClickListener(v->{
                setResult(RESULT_OK,new Intent().putExtra("choice",keys.get(slots[side])).putExtra("mode",organize));
                finish();
            });
            column.addView(choose,-1,-2);
            Runnable load=()->{
                int index=slots[side];
                cycle.setText((index+1)+" / "+paths.size()+(paths.size()>2?"   ›":""));
                choose.setEnabled(false);
                photo.show(Uri.parse(paths.get(index)),()->choose.setEnabled(true),
                    ()->hint.setText("Could not load photo detail"));
            };
            cycle.setEnabled(paths.size()>2);
            cycle.setOnClickListener(v->{
                do{slots[side]=(slots[side]+1)%paths.size();}while(slots[side]==slots[1-side]);
                load.run();
            });
            load.run();
        }
    }

}
