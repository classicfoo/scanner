package com.classicfoo.scanner;
import android.content.Context;import android.graphics.*;import android.view.*;
final class CornerView extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    Bitmap bitmap;float[] corners=ScanMath.full();RectF frame=new RectF();int moving=-1;
    CornerView(Context c){super(c);setLayerType(View.LAYER_TYPE_SOFTWARE,null);setContentDescription("Drag the four page corners");}
    void set(Bitmap b,float[] p){bitmap=b;corners=p.clone();invalidate();}
    float[] getCorners(){return corners.clone();}
    float px(int i){return frame.left+corners[2*i]*frame.width();}float py(int i){return frame.top+corners[2*i+1]*frame.height();}
    @Override protected void onDraw(Canvas c){super.onDraw(c);c.drawColor(0xff151515);if(bitmap==null)return;
        float pad=24*getResources().getDisplayMetrics().density;float scale=Math.min((getWidth()-pad*2)/bitmap.getWidth(),(getHeight()-pad*2)/bitmap.getHeight());
        if(scale<=0)return;float w=bitmap.getWidth()*scale,h=bitmap.getHeight()*scale;frame.set((getWidth()-w)/2,(getHeight()-h)/2,(getWidth()+w)/2,(getHeight()+h)/2);
        paint.setStyle(Paint.Style.FILL);paint.setColor(Color.WHITE);c.drawBitmap(bitmap,null,frame,paint);
        Path path=new Path();path.moveTo(px(0),py(0));for(int i=1;i<4;i++)path.lineTo(px(i),py(i));path.close();
        c.save();c.clipOutPath(path);paint.setColor(0x99000000);c.drawRect(frame,paint);c.restore();
        paint.setColor(0xffe7e7e7);paint.setStrokeWidth(2*getResources().getDisplayMetrics().density);paint.setStyle(Paint.Style.STROKE);c.drawPath(path,paint);
        paint.setStyle(Paint.Style.FILL);float r=12*getResources().getDisplayMetrics().density;
        for(int i=0;i<4;i++){paint.setColor(0xff181818);c.drawCircle(px(i),py(i),r+2,paint);paint.setColor(Color.WHITE);c.drawCircle(px(i),py(i),r,paint);paint.setColor(0xff202020);c.drawCircle(px(i),py(i),r/2,paint);}
    }
    @Override public boolean onTouchEvent(android.view.MotionEvent e){
        if(bitmap==null||frame.width()<=0)return false;
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:float minimum=Float.MAX_VALUE;moving=-1;for(int i=0;i<4;i++){float d=(float)Math.hypot(e.getX()-px(i),e.getY()-py(i));if(d<minimum){minimum=d;moving=i;}}if(minimum>42*getResources().getDisplayMetrics().density){moving=-1;return false;}getParent().requestDisallowInterceptTouchEvent(true);return true;
            case MotionEvent.ACTION_MOVE:if(moving>=0){float[] candidate=corners.clone();candidate[moving*2]=Math.min(1,Math.max(0,(e.getX()-frame.left)/frame.width()));candidate[moving*2+1]=Math.min(1,Math.max(0,(e.getY()-frame.top)/frame.height()));if(ScanMath.valid(candidate)){corners=candidate;invalidate();}}return true;
            case MotionEvent.ACTION_CANCEL:case MotionEvent.ACTION_UP:moving=-1;getParent().requestDisallowInterceptTouchEvent(false);performClick();return true;
            default:return true;
        }
    }
    @Override public boolean performClick(){return super.performClick();}
}
