package com.classicfoo.scanner;

/** A fit-centred image transform in a fixed viewport. No Android dependency. */
final class ZoomGeometry {
    static final float MIN_ZOOM = 1f, MAX_ZOOM = 4f;
    private float vw, vh, iw, ih, fit;
    private float zoom=MIN_ZOOM, tx, ty;

    void setViewport(float width, float height, float imageWidth, float imageHeight) {
        vw=width; vh=height; iw=imageWidth; ih=imageHeight;
        fit=width>0 && height>0 && imageWidth>0 && imageHeight>0
                ? Math.min(width/imageWidth,height/imageHeight) : 0;
        zoom=MIN_ZOOM; tx=ty=0;
    }

    float zoom(){return zoom;}
    boolean isFit(){return zoom==MIN_ZOOM;}
    boolean isReady(){return fit>0;}
    float scale(){return fit*zoom;}
    float left(){return (vw-iw*scale())/2f+tx;}
    float top(){return (vh-ih*scale())/2f+ty;}

    /** Keep the same image point under the moving focal point while scaling. */
    void scaleBy(float factor,float oldX,float oldY,float newX,float newY){
        if(!isReady() || !Float.isFinite(factor) || factor<=0)return;
        float next=Math.max(MIN_ZOOM,Math.min(MAX_ZOOM,zoom*factor));
        if(next==MIN_ZOOM){zoom=MIN_ZOOM; tx=ty=0;return;}
        float ratio=next/zoom;
        tx=newX-vw/2f+ratio*(tx+vw/2f-oldX);
        ty=newY-vh/2f+ratio*(ty+vh/2f-oldY);
        zoom=next;
        clamp();
    }

    void pan(float dx,float dy){
        if(!isReady()||isFit())return;
        tx+=dx;ty+=dy;clamp();
    }

    private void clamp(){
        // Centre axes where the photo is smaller than the viewport; don't pan
        // the image past its real edges where it is larger.
        float maxX=Math.max(0f,(iw*scale()-vw)/2f);
        float maxY=Math.max(0f,(ih*scale()-vh)/2f);
        tx=Math.max(-maxX,Math.min(maxX,tx));
        ty=Math.max(-maxY,Math.min(maxY,ty));
    }
}
