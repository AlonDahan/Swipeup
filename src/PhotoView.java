package app.swipeup;

import android.content.Context;
import android.graphics.*;
import android.net.Uri;
import android.view.*;
import java.util.concurrent.Future;

/** Screen-fit base for smooth interaction plus a source-resolution viewport on zoom. */
final class PhotoView extends View {
    private final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF frame=new RectF(),detailFrame=new RectF();
    private final ScaleGestureDetector pinch;
    private final GestureDetector gestures;
    private PhotoSource source;
    private Bitmap detail;
    private Future<?> baseJob,tileJob;
    private Uri uri;
    private int generation,revision;
    private float zoom=1,x,y;
    private boolean nativePixels;
    private Runnable ready,error;
    PhotoView peer;

    PhotoView(Context context){
        super(context);
        pinch=new ScaleGestureDetector(context,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            @Override public boolean onScale(ScaleGestureDetector detector){
                scale(zoom*detector.getScaleFactor(),detector.getFocusX(),detector.getFocusY());
                return true;
            }
        });
        pinch.setQuickScaleEnabled(false);
        gestures=new GestureDetector(context,new GestureDetector.SimpleOnGestureListener(){
            @Override public boolean onDown(MotionEvent event){return true;}
            @Override public boolean onDoubleTap(MotionEvent event){
                if(source!=null)scale(zoom>1?1:Math.max(2,1/fit()),event.getX(),event.getY());
                return true;
            }
            @Override public boolean onScroll(MotionEvent a,MotionEvent b,float dx,float dy){
                if(!pinch.isInProgress()&&b.getPointerCount()==1&&zoom>1){
                    x-=dx;y-=dy;update(true);
                }
                return true;
            }
        });
    }
    void show(Uri path,Runnable onReady,Runnable onError){
        cancel();
        uri=path;ready=onReady;error=onError;source=null;
        if(peer==null){nativePixels=false;zoom=1;x=y=0;}
        invalidate();
        if(getWidth()>0&&getHeight()>0)load();
    }
    private void load(){
        int w=getWidth(),h=getHeight();
        Uri path=uri;
        int token=++generation;
        if(baseJob!=null)baseJob.cancel(false);
        baseJob=Main.io.submit(()->{
            try{
                PhotoSource image=PhotoSource.read(getContext().getContentResolver(),path,w,h,false);
                post(()->{
                    if(token!=generation)return;
                    source=image;
                    if(nativePixels)zoom=1/fit();
                    update(false);
                    ready.run();
                });
            }catch(Exception|OutOfMemoryError e){
                post(()->{if(token==generation)error.run();});
            }
        });
    }
    void original(){
        boolean reset=nativePixels;
        resetView(reset);
        if(peer!=null)peer.resetView(reset);
    }
    private void resetView(boolean reset){
        nativePixels=!reset;
        x=y=0;
        if(source!=null){zoom=reset?1:1/fit();update(false);}
    }
    private float fit(){return Math.min(getWidth()/(float)source.width,getHeight()/(float)source.height);}
    private void scale(float target,float fx,float fy){
        if(source==null)return;
        nativePixels=false;
        float next=Math.max(1,Math.min(Math.max(6,2/fit()),target));
        float ratio=next/zoom;
        x=x*ratio+(fx-getWidth()/2f)*(1-ratio);
        y=y*ratio+(fy-getHeight()/2f)*(1-ratio);
        zoom=next;update(true);
    }
    private void update(boolean linked){
        if(source==null||getWidth()==0||getHeight()==0)return;
        float scale=fit()*zoom;
        float w=source.width*scale,h=source.height*scale;
        float dx=(getWidth()-w)/2,dy=(getHeight()-h)/2;
        x=dx>=0?0:Math.max(dx,Math.min(-dx,x));
        y=dy>=0?0:Math.max(dy,Math.min(-dy,y));
        float left=dx+x,top=dy+y;
        if(Math.abs(scale-1)<.0001f){
            left=Math.round(left);top=Math.round(top);
            w=source.width;h=source.height;
        }
        frame.set(left,top,left+w,top+h);
        dropTile();
        if(w>source.pixels.getWidth()+.5f||h>source.pixels.getHeight()+.5f)postDelayed(refine,85);
        invalidate();
        if(linked&&peer!=null){
            peer.nativePixels=nativePixels;
            if(!nativePixels)peer.zoom=zoom;
            peer.x=x*peer.getWidth()/getWidth();peer.y=y*peer.getHeight()/getHeight();
            peer.update(false);
        }
    }
    private final Runnable refine=()->{
        int token=revision;
        Uri path=uri;
        int w=Math.max(1,Math.min(source.width,Math.round(frame.width())));
        int h=Math.max(1,Math.min(source.height,Math.round(frame.height())));
        boolean nativeSize=w==source.width&&h==source.height;
        float sx=frame.width()/w,sy=frame.height()/h;
        Rect region=new Rect(Math.max(0,(int)Math.floor(-frame.left/sx)),Math.max(0,(int)Math.floor(-frame.top/sy)),
            Math.min(w,(int)Math.ceil((getWidth()-frame.left)/sx)),Math.min(h,(int)Math.ceil((getHeight()-frame.top)/sy)));
        if(region.isEmpty())return;
        final RectF bounds=new RectF(frame.left+sx*region.left,frame.top+sy*region.top,
            frame.left+sx*region.right,frame.top+sy*region.bottom);
        tileJob=Main.io.submit(()->{
            try{
                Bitmap tile=PhotoSource.tile(getContext().getContentResolver(),path,w,h,region,nativeSize);
                post(()->{
                    if(token!=revision)return;
                    detail=tile;detailFrame.set(bounds);invalidate();
                });
            }catch(Exception|OutOfMemoryError unavailable){
                post(()->{if(token==revision)error.run();});
            }
        });
    };
    @Override protected void onDraw(Canvas canvas){
        if(source==null)return;
        if(detail==null)canvas.drawBitmap(source.pixels,null,frame,paint);
        else canvas.drawBitmap(detail,null,detailFrame,paint);
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        if(w>0&&h>0&&uri!=null){update(false);load();}
    }
    @Override public boolean onTouchEvent(MotionEvent event){
        pinch.onTouchEvent(event);gestures.onTouchEvent(event);return true;
    }
    private void dropTile(){
        revision++;
        detail=null;removeCallbacks(refine);
        if(tileJob!=null)tileJob.cancel(false);
    }
    private void cancel(){
        generation++;
        if(baseJob!=null)baseJob.cancel(false);
        dropTile();
    }
    @Override protected void onDetachedFromWindow(){cancel();super.onDetachedFromWindow();}
}
