package com.classicfoo.scanner;
import android.content.Context;import android.net.Uri;import android.graphics.*;import java.io.*;
final class ScanImage {
    static final int MAX=3500;
    static Bitmap decode(Context c,Uri uri)throws Exception{return ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.getContentResolver(),uri),(d,info,s)->{int w=info.getSize().getWidth(),h=info.getSize().getHeight();float scale=Math.min(1f,(float)MAX/Math.max(w,h));d.setTargetSize(Math.max(1,Math.round(w*scale)),Math.max(1,Math.round(h*scale)));d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);});}
    static float[] detect(Bitmap b){
        int[] dimensions=scaledSize(b,480);
        float[] corners=ScanMath.detect(grayAt(b,dimensions[0],dimensions[1]),dimensions[0],dimensions[1]);
        if(java.util.Arrays.equals(corners,ScanMath.full()))return corners;
        int[] fine=scaledSize(b,1200);
        if(fine[0]==dimensions[0]&&fine[1]==dimensions[1])return corners;
        return EdgeDetector.refineHighResolution(grayAt(b,fine[0],fine[1]),fine[0],fine[1],corners);
    }
    private static int[] scaledSize(Bitmap b,int limit){float s=Math.min(1f,(float)limit/Math.max(b.getWidth(),b.getHeight()));return new int[]{Math.max(5,Math.round(b.getWidth()*s)),Math.max(5,Math.round(b.getHeight()*s))};}
    private static int[] grayAt(Bitmap b,int w,int h){Bitmap small=Bitmap.createScaledBitmap(b,w,h,true);int[] p=new int[w*h];small.getPixels(p,0,w,0,0,w,h);for(int i=0;i<p.length;i++)p[i]=ScanMath.luminance(p[i]);if(small!=b)small.recycle();return p;}
    static Bitmap rotate(Bitmap bitmap){Matrix m=new Matrix();m.postRotate(90);return Bitmap.createBitmap(bitmap,0,0,bitmap.getWidth(),bitmap.getHeight(),m,true);}
    static Bitmap crop(Bitmap src,float[] points){
        int[] size=ScanMath.target(points,src.getWidth(),src.getHeight(),MAX);float[] input=points.clone();for(int i=0;i<4;i++){input[2*i]*=src.getWidth();input[2*i+1]*=src.getHeight();}
        Matrix m=new Matrix();if(!m.setPolyToPoly(input,0,new float[]{0,0,size[0],0,size[0],size[1],0,size[1]},0,4))throw new IllegalArgumentException("Invalid corners");
        Bitmap out=Bitmap.createBitmap(size[0],size[1],Bitmap.Config.ARGB_8888);Canvas c=new Canvas(out);c.drawColor(Color.WHITE);c.drawBitmap(src,m,new Paint(Paint.FILTER_BITMAP_FLAG|Paint.ANTI_ALIAS_FLAG));return out;
    }
    static Bitmap filter(Bitmap b,int mode){
        if(mode==0)return b;
        int w=b.getWidth(),h=b.getHeight();Bitmap out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        // Estimate a detailed local paper background by closing narrow ink strokes.
        // Keep memory bounded by processing full-resolution pixels one row at a time.
        int gw=Math.max(4,Math.min(w,Math.round(700f*w/Math.max(w,h)))),gh=Math.max(4,Math.min(h,Math.round(700f*h/Math.max(w,h))));
        int[] bg=null;
        if(mode==2){
            Bitmap small=Bitmap.createScaledBitmap(b,gw,gh,true);
            int[] low=new int[gw*gh];small.getPixels(low,0,gw,0,0,gw,gh);if(small!=b)small.recycle();
            for(int i=0;i<low.length;i++)low[i]=ScanMath.luminance(low[i]);
            bg=ShadowCleaner.background(low,gw,gh);
        }
        int[] row=new int[w];
        for(int y=0;y<h;y++){
            b.getPixels(row,0,w,0,y,w,1);
            float gy=y*(gh-1f)/Math.max(1,h-1);int y0=(int)gy,y1=Math.min(gh-1,y0+1);float fy=gy-y0;
            for(int x=0;x<w;x++){
                int g=ScanMath.luminance(row[x]);
                if(mode==2){
                    float gx=x*(gw-1f)/Math.max(1,w-1);int x0=(int)gx,x1=Math.min(gw-1,x0+1);float fx=gx-x0;
                    int illumination=ShadowCleaner.localBackground(g,bg[y0*gw+x0],bg[y0*gw+x1],bg[y1*gw+x0],bg[y1*gw+x1],fx,fy);
                    g=ShadowCleaner.clean(g,illumination);
                }
                row[x]=Color.rgb(g,g,g);
            }
            out.setPixels(row,0,w,0,y,w,1);
        }
        return out;
    }
}
