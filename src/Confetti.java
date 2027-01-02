package app.swipeup;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

/** A single short burst in deck coordinates, behind the stationary goal banner. */
public final class Confetti extends View {
    private static final int[] COLORS={0xff43f2c1,0xffffc557,0xffffffff,0xff49d7ff,0xfffe937b};
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp=getResources().getDisplayMetrics().density;
    private final ValueAnimator flight=ValueAnimator.ofFloat(0,1);
    private View source;

    public Confetti(Context context,AttributeSet attrs){
        super(context,attrs);
        flight.setDuration(1150);
        flight.setInterpolator(null);
        flight.addUpdateListener(a->invalidate());
    }
    void burst(View panel){
        stop();
        if(!ValueAnimator.areAnimatorsEnabled())return;
        source=panel;
        flight.start();
    }
    void stop(){
        flight.cancel();
        source=null;
        invalidate();
    }
    @Override protected void onDetachedFromWindow(){
        stop();
        super.onDetachedFromWindow();
    }
    @Override protected void onDraw(Canvas c){
        if(source==null||!flight.isRunning())return;
        float elapsed=flight.getAnimatedFraction();
        for(int i=0;i<14;i++){
            float t=(elapsed-(i%4)*.035f)/.895f;
            if(t<=0||t>=1)continue;
            int side=i%2==0?-1:1;
            float origin=source.getLeft()+source.getWidth()*(.5f+side*(.06f+.034f*(i/2)));
            float x=origin+side*(24+i*7%56)*dp*t;
            float y=source.getTop()+dp*(6-(193+i*43%130)*t+344*t*t);
            paint.setColor(COLORS[i%COLORS.length]);
            paint.setAlpha(Math.min(255,(int)((1-t)*740)));
            c.save();
            c.translate(x,y);
            c.rotate(side*(i*31+390*t));
            float half=dp*(i%3==0?2:4);
            c.drawRoundRect(-1.55f*dp,-half,1.55f*dp,half,dp,dp,paint);
            c.restore();
        }
    }
}
