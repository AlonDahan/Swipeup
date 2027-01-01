package app.swipeup;

import android.app.Activity;
import android.content.Intent;
import java.util.ArrayList;
import android.graphics.*;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.concurrent.Future;

/** Local, read-only preview. No URI is shared with other apps. */
public class Preview extends Activity {
    private TextView hint;
    private VideoView video;
    private Future<?> decode;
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
        page.addView(close, -2, -2);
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
            Photo photo = new Photo();
            stage.addView(photo, -1, -1);
            decode = Main.io.submit(() -> {
                try {
                    Bitmap bitmap = ImageDecoder.decodeBitmap(
                        ImageDecoder.createSource(getContentResolver(), uri),
                        (decoder,info,source) -> {
                            int w = info.getSize().getWidth(), h = info.getSize().getHeight();
                            // Limit the longest edge and pixel count even for very large panoramas.
                            double ratio = Math.max(Math.max(w,h)/4096.0,Math.sqrt(w*(double)h/6000000));
                            if (ratio > 1) decoder.setTargetSize(Math.max(1,(int)(w/ratio)), Math.max(1,(int)(h/ratio)));
                        });
                    runOnUiThread(() -> {
                        if (isDestroyed() || isFinishing()) return;
                        photo.setImageBitmap(bitmap);
                        hint.setText("Pinch or double-tap to zoom");
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> hint.setText("This photo could not be opened."));
                }
            });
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
        if (decode != null) decode.cancel(true);
        if (video != null) video.stopPlayback();
        super.onDestroy();
    }

    private void comparison(LinearLayout page,FrameLayout stage,ArrayList<String> paths){
        ArrayList<String> keys=getIntent().getStringArrayListExtra("keys");
        boolean organize=getIntent().getBooleanExtra("mode",true);
        hint.setText("Taken within 10 seconds · Pinch to zoom both");
        LinearLayout pair=new LinearLayout(this);
        stage.addView(pair,-1,-1);
        Photo[] photos={new Photo(),new Photo()};
        photos[0].peer=photos[1];photos[1].peer=photos[0];
        int[] slots={0,1};
        for(int i=0;i<2;i++){
            final int side=i;
            LinearLayout column=new LinearLayout(this);
            column.setOrientation(LinearLayout.VERTICAL);
            pair.addView(column,new LinearLayout.LayoutParams(0,-1,1));
            Button cycle=new Button(this,null,android.R.attr.borderlessButtonStyle);
            column.addView(cycle,-1,-2);
            Photo photo=photos[i];photo.setBackgroundColor(0xffeef5f6);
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
                photo.setImageDrawable(null);
                Main.io.execute(()->{
                    if(isDestroyed()||slots[side]!=index)return;
                    try{
                        Bitmap bitmap=ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(),
                            Uri.parse(paths.get(index))),(decoder,info,src)->{
                                int w=info.getSize().getWidth(),h=info.getSize().getHeight();
                                float f=Math.max(w,h)/2048f;
                                if(f>1)decoder.setTargetSize(Math.max(1,(int)(w/f)),Math.max(1,(int)(h/f)));
                            });
                        runOnUiThread(()->{
                            if(!isDestroyed()&&slots[side]==index){photo.setImageBitmap(bitmap);choose.setEnabled(true);}
                        });
                    }catch(Exception e){runOnUiThread(()->hint.setText("Photo unavailable"));}
                });
            };
            cycle.setEnabled(paths.size()>2);
            cycle.setOnClickListener(v->{
                do{slots[side]=(slots[side]+1)%paths.size();}while(slots[side]==slots[1-side]);
                load.run();
            });
            load.run();
        }
    }

    private final class Photo extends ImageView {
        private final Matrix transform = new Matrix();
        private final GestureDetector gestures;
        private final ScaleGestureDetector pinch;
        private float zoom=1, x, y;
        Photo peer;

        Photo() {
            super(Preview.this);
            setScaleType(ScaleType.MATRIX);
            pinch = new ScaleGestureDetector(Preview.this,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
                @Override public boolean onScale(ScaleGestureDetector detector) {
                    scale(zoom*detector.getScaleFactor(),detector.getFocusX(),detector.getFocusY());
                    return true;
                }
            });
            pinch.setQuickScaleEnabled(false);
            gestures = new GestureDetector(Preview.this,new GestureDetector.SimpleOnGestureListener(){
                @Override public boolean onDown(MotionEvent e) { return true; }
                @Override public boolean onDoubleTap(MotionEvent e) {
                    scale(zoom>1 ? 1 : 2.5f,e.getX(),e.getY());
                    return true;
                }
                @Override public boolean onScroll(MotionEvent a,MotionEvent b,float dx,float dy) {
                    if (!pinch.isInProgress() && b.getPointerCount()==1) {
                        x-=dx; y-=dy; update();
                    }
                    return true;
                }
            });
        }
        @Override public boolean onTouchEvent(MotionEvent e) {
            pinch.onTouchEvent(e);
            gestures.onTouchEvent(e);
            return true;
        }
        @Override public void setImageBitmap(Bitmap bmp) {
            super.setImageBitmap(bmp);
            update();
        }
        @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) {
            super.onSizeChanged(w,h,oldW,oldH);
            update();
        }
        private void scale(float target,float fx,float fy) {
            float next=Math.min(6,Math.max(1,target));
            float ratio=next/zoom;
            x=x*ratio+(fx-getWidth()/2f)*(1-ratio);
            y=y*ratio+(fy-getHeight()/2f)*(1-ratio);
            zoom=next;
            update();
        }
        private void update() {
            if (getDrawable()==null || getWidth()==0 || getHeight()==0) return;
            float w=getDrawable().getIntrinsicWidth(), h=getDrawable().getIntrinsicHeight();
            float scale=zoom*Math.min(getWidth()/w,getHeight()/h);
            float dx=(getWidth()-w*scale)/2, dy=(getHeight()-h*scale)/2;
            x=dx>=0 ? 0 : Math.max(dx,Math.min(-dx,x));
            y=dy>=0 ? 0 : Math.max(dy,Math.min(-dy,y));
            transform.setScale(scale,scale);
            transform.postTranslate(dx+x,dy+y);
            setImageMatrix(transform);
            if(peer!=null){
                Photo other=peer;
                other.zoom=zoom;
                other.x=x*other.getWidth()/getWidth();other.y=y*other.getHeight()/getHeight();
                other.peer=null;other.update();other.peer=this;
            }
        }
    }
}
