package org.globalwheat.field;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import java.util.*;

@android.annotation.SuppressLint("ViewConstructor") // Created only with decoded image data.
final class Overlay extends View {
    private static final int[] COLORS = {0xff63ffb7,0xffffd559,0xff55dafa,0xffff9981,0xffd0acff};
    final Bitmap photo, masks;
    private final Map<Integer,Integer> palette;
    static int traitColor(String name) {
        switch(name) {
            case "stressed wheat spikelet":
            case "underdeveloped wheat spikelet": return 0xffffa361;
            case "black spotted wheat spikelet": return 0xffe6a2ff;
            case "blackened wheat spikelet": return 0xffff7e8e;
            case "bleached wheat spikelet": return 0xffffe898;
            case "brown wheat spikelet": return 0xffeda576;
            case "terminal wheat spikelet": return 0xff66dfff;
            case "other wheat spikelet": return 0xffbed9d5;
            default: return 0xff63ffb7;
        }
    }
    private final Rect frame;
    final Prediction data;
    boolean mask = true, box = true, score = true, showIds;
    private float zoom=1, dx, dy, lastX, lastY, downX, downY;
    java.util.function.IntConsumer onHit;
    private boolean tapping;
    private final int slop;
    private final ScaleGestureDetector pinch;
    private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

    static Bitmap renderMasks(int w, int h, Prediction data,Map<Integer,Integer> palette) {
        int[] pixels = new int[w*h];
        for (Prediction.Head item : data.heads) {
            if (item.mask()!=null)
                Prediction.decode(item.mask(),w,h,pixels,color(item,palette) & 0x80ffffff);
        }
        return Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888);
    }
    static int color(Prediction.Head head,Map<Integer,Integer> palette) {
        if(palette.containsKey(head.idx()))return palette.get(head.idx());
        return COLORS[Math.floorMod(head.idx(),COLORS.length)];
    }
    Overlay(Context c, Bitmap photo, Bitmap masks, Prediction data,Map<Integer,Integer> palette) {
        super(c);
        slop=ViewConfiguration.get(c).getScaledTouchSlop();
        this.palette=palette;
        this.photo=photo;
        frame=new Rect(0,0,photo.getWidth(),photo.getHeight());
        this.masks=masks;
        this.data=data;
        setBackgroundColor(0xff102822);
        pinch = new ScaleGestureDetector(c,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            @Override public boolean onScale(ScaleGestureDetector d) {
                float old=zoom;
                zoom=Math.min(6,Math.max(1,old*d.getScaleFactor()));
                dx+=(d.getFocusX()-getWidth()/2f-dx)*(1-zoom/old);
                dy+=(d.getFocusY()-getHeight()/2f-dy)*(1-zoom/old);
                return true;
            }
        });
    }
    private float scale() {
        return zoom*Math.min((float)getWidth()/photo.getWidth(),(float)getHeight()/photo.getHeight());
    }
    void focusSelection() {
        addOnLayoutChangeListener(new OnLayoutChangeListener() {
          public void onLayoutChange(View view,int l,int t,int r,int b,int ol,int ot,int or,int ob) {
            removeOnLayoutChangeListener(this);
            if(data==null || data.heads.size()!=1 || getWidth()==0 || getHeight()==0)return;
            Prediction.Head h=data.heads.get(0);
            float fit=Math.min(getWidth()/Math.max(1f,h.w()),getHeight()/Math.max(1f,h.h()));
            zoom=Math.min(6f,Math.max(1f,fit*.64f/scale()));
            dx=(photo.getWidth()/2f-h.x()-h.w()/2f)*scale();
            dy=(photo.getHeight()/2f-h.y()-h.h()/2f)*scale();
            clamp();invalidate();
          }
        });
    }
    private void hit(float x,float y) {
        if(onHit==null || data==null)return;
        float px=(x-dx-getWidth()/2f)/scale()+photo.getWidth()/2f;
        float py=(y-dy-getHeight()/2f)/scale()+photo.getHeight()/2f;
        if(px<0 || px>=photo.getWidth() || py<0 || py>=photo.getHeight())return;
        int idx=Prediction.pick(data.heads,photo.getHeight(),px,py);
        if(idx>=0)onHit.accept(idx);
    }
    @Override public boolean performClick() { return super.performClick(); }
    @Override public boolean onTouchEvent(MotionEvent e) {
        getParent().requestDisallowInterceptTouchEvent(e.getPointerCount()>1 || zoom>1);
        pinch.onTouchEvent(e);
        if(e.getActionMasked()==MotionEvent.ACTION_DOWN) {
            tapping=true;downX=e.getX();downY=e.getY();
        }
        if(e.getPointerCount()>1 || Math.hypot(e.getX()-downX,e.getY()-downY)>slop)tapping=false;
        if(tapping && e.getActionMasked()==MotionEvent.ACTION_UP) {
            performClick();hit(e.getX(),e.getY());
        }
        if(e.getActionMasked()==MotionEvent.ACTION_MOVE && e.getPointerCount()==1 && zoom>1) {
            dx+=e.getX()-lastX;
            dy+=e.getY()-lastY;
        }
        int i=e.getActionMasked()==MotionEvent.ACTION_POINTER_UP && e.getActionIndex()==0 ? 1 : 0;
        lastX=e.getX(i);
        lastY=e.getY(i);
        clamp();invalidate();
        return true;
    }
    private void clamp() {
        float mx=Math.max(0,(photo.getWidth()*scale()-getWidth())/2);
        float my=Math.max(0,(photo.getHeight()*scale()-getHeight())/2);
        dx=Math.min(mx,Math.max(-mx,dx));
        dy=Math.min(my,Math.max(-my,dy));
    }
    @Override protected void onDraw(Canvas canvas) {
        float s=scale();
        canvas.translate(dx+(getWidth()-photo.getWidth()*s)/2,dy+(getHeight()-photo.getHeight()*s)/2);
        canvas.scale(s,s);
        canvas.drawBitmap(photo,null,frame,pen);
        if (mask && masks!=null) canvas.drawBitmap(masks,null,frame,pen);
        if (data==null) return;
        float dp=getResources().getDisplayMetrics().density/s;
        pen.setTextSize(11*dp);
        pen.setStrokeWidth(1.4f*dp);
        for(Prediction.Head head:data.heads) {
            float x=head.x(), y=head.y();
            pen.setColor(color(head,palette));
            if(box) {
                pen.setStyle(Paint.Style.STROKE);
                canvas.drawRect(x,y,x+head.w(),y+head.h(),pen);
            }
            boolean drawId = box && showIds;
            boolean drawScore = score && head.score() != null;
            if (drawId || drawScore) {
                String label = drawId ? "#" + head.idx() : "";
                if (drawScore) label += (drawId ? " " : "") + String.format(Locale.US, "%.0f%%", head.score()*100);
                pen.setStyle(Paint.Style.FILL);
                float bottom=Math.max(15*dp,y);
                x=Math.max(0,Math.min(x,photo.getWidth()-pen.measureText(label)-6*dp));
                canvas.drawRect(x,bottom-15*dp,x+pen.measureText(label)+6*dp,bottom,pen);
                pen.setColor(0xff102822);
                canvas.drawText(label,x+3*dp,bottom-3*dp,pen);
            }
        }
    }
}
