package org.globalwheat.field;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.util.BitSet;

/** Every row samples one rectangle of the same source bitmap. No per-row bitmap or file. */
@android.annotation.SuppressLint("ViewConstructor")
final class CropView extends View {
    private final Bitmap source;
    private final Rect box;
    private final RectF dest=new RectF();
    private final Paint brush=new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Path mask;
    private boolean focus;

    CropView(Context c,Bitmap source,Rect box,Path mask,boolean focus) {
        super(c);
        this.source=source;
        this.box=box;
        this.mask=mask;
        this.focus=focus;
    }
    void focus(boolean value){focus=value;invalidate();}

    // COCO runs are column-major. Split at column boundaries before drawing.
    static Path outline(BitSet bits,int height) {
        Path path=new Path();
        for(int start=bits.nextSetBit(0);start>=0;) {
            int stop=bits.nextClearBit(start);
            for(int pos=start;pos<stop;) {
                int x=pos/height,y=pos%height;
                int end=Math.min(stop,(x+1)*height);
                path.addRect(x,y,x+1,y+end-pos,Path.Direction.CW);
                pos=end;
            }
            start=bits.nextSetBit(stop);
        }
        return path;
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) {
        float s=Math.min((float)w/box.width(),(float)h/box.height());
        float dx=(w-box.width()*s)/2f,dy=(h-box.height()*s)/2f;
        dest.set(dx,dy,w-dx,h-dy);
    }
    @Override protected void onDraw(Canvas canvas) {
        if(dest.isEmpty())return;
        canvas.drawBitmap(source,box,dest,brush);
        if(!focus || mask==null || mask.isEmpty())return;
        int checkpoint=canvas.save();
        canvas.clipRect(dest);
        canvas.translate(dest.left,dest.top);
        canvas.scale(dest.width()/box.width(),dest.height()/box.height());
        canvas.translate(-box.left,-box.top);
        canvas.clipOutPath(mask);
        canvas.drawColor(0xc010241d);
        canvas.restoreToCount(checkpoint);
    }
}
