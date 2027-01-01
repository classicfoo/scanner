package com.classicfoo.scanner;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

/**
 * A fixed-size viewport. Transform the bitmap, not the touch-receiving View:
 * scaling/translating the View itself also changes its local touch coordinates
 * mid-pinch, which can cause a lagging or jumping scale detector.
 */
class ZoomPhotoView extends View {
    private final ZoomGeometry geometry=new ZoomGeometry();
    private final Matrix imageMatrix=new Matrix();
    private final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
    private Bitmap bitmap;
    private final ScaleGestureDetector pinch;
    private final GestureDetector doubleTap;
    private float downX,downY,lastX,lastY,focusX,focusY;
    private int activePointer=-1;
    private boolean multi, doubleTapped;

    ZoomPhotoView(Context context){
        super(context);
        setClickable(true);
        setContentDescription("Document. Pinch or double tap to zoom.");
        pinch=new ScaleGestureDetector(context,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            @Override public boolean onScaleBegin(ScaleGestureDetector d){
                if(!geometry.isReady())return false;
                focusX=d.getFocusX();focusY=d.getFocusY();return true;
            }
            @Override public boolean onScale(ScaleGestureDetector d){
                float fx=d.getFocusX(),fy=d.getFocusY();
                geometry.scaleBy(d.getScaleFactor(),focusX,focusY,fx,fy);
                focusX=fx;focusY=fy;
                applyTransform();return true;
            }
        });
        pinch.setQuickScaleEnabled(false);
        pinch.setStylusScaleEnabled(false);
        doubleTap=new GestureDetector(context,new GestureDetector.SimpleOnGestureListener(){
            @Override public boolean onDown(MotionEvent e){return true;}
            @Override public boolean onDoubleTap(MotionEvent e){
                if(multi)return false;
                doubleTapped=true;
                float factor=geometry.isFit()?2.5f:1f/geometry.zoom();
                geometry.scaleBy(factor,e.getX(),e.getY(),e.getX(),e.getY());
                applyTransform();return true;
            }
        });
    }

    void setImageBitmap(Bitmap b){
        bitmap=b;
        resetGeometry(getWidth(),getHeight());
    }

    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){
        super.onSizeChanged(w,h,oldw,oldh);
        resetGeometry(w,h);
    }

    private void resetGeometry(int w,int h){
        geometry.setViewport(w,h,bitmap==null?0:bitmap.getWidth(),bitmap==null?0:bitmap.getHeight());
        applyTransform();
    }

    private void applyTransform(){
        imageMatrix.setScale(geometry.scale(),geometry.scale());
        imageMatrix.postTranslate(geometry.left(),geometry.top());
        // Coalesce multiple touch events into one draw on the next vsync.
        postInvalidateOnAnimation();
    }

    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        if(bitmap!=null && geometry.isReady())canvas.drawBitmap(bitmap,imageMatrix,paint);
    }

    @Override public boolean onTouchEvent(MotionEvent e){
        int action=e.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            multi=false;doubleTapped=false;
            activePointer=e.getPointerId(0);
            downX=lastX=e.getX();downY=lastY=e.getY();
        }else if(action==MotionEvent.ACTION_POINTER_DOWN){
            multi=true;
        }
        pinch.onTouchEvent(e);
        // Deliver the whole stream so the detector can cancel taps on pointer
        // changes and reset itself cleanly when a pinch ends.
        doubleTap.onTouchEvent(e);

        switch(action){
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN:
                return true;
            case MotionEvent.ACTION_POINTER_UP:
                // With one finger remaining, reset the pan baseline so the
                // handoff from a pinch to a drag never jumps.
                if(e.getPointerCount()==2){
                    int survivor=e.getActionIndex()==0?1:0;
                    activePointer=e.getPointerId(survivor);
                    lastX=e.getX(survivor);lastY=e.getY(survivor);
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                if(e.getPointerCount()>1 || pinch.isInProgress()){multi=true;return true;}
                int index=e.findPointerIndex(activePointer);
                if(index<0){activePointer=e.getPointerId(0);lastX=e.getX();lastY=e.getY();return true;}
                float x=e.getX(index),y=e.getY(index);
                if(!geometry.isFit()){geometry.pan(x-lastX,y-lastY);applyTransform();}
                lastX=x;lastY=y;return true;
            case MotionEvent.ACTION_UP:
                float dx=e.getX()-downX,dy=e.getY()-downY;
                float distance=55f*getResources().getDisplayMetrics().density;
                if(!multi&&!doubleTapped&&geometry.isFit()&&Math.abs(dx)>distance&&Math.abs(dx)>Math.abs(dy)*1.5f){
                    if(!onSwipe(dx<0?1:-1))performClick();
                }else performClick();
                activePointer=-1;return true;
            case MotionEvent.ACTION_CANCEL:
                activePointer=-1;return true;
            default:
                return true;
        }
    }

    /** Gallery overrides this for its next/previous photo navigation. */
    boolean onSwipe(int delta){return false;}

    @Override public boolean performClick(){super.performClick();return true;}
}
