package com.classicfoo.scanner;
import android.content.Context;import android.net.Uri;import android.graphics.*;import java.io.*;
final class ScanImage {
    static final int MAX=3500;
    static Bitmap decode(Context c,Uri uri)throws Exception{return ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.getContentResolver(),uri),(d,info,s)->{int w=info.getSize().getWidth(),h=info.getSize().getHeight();float scale=Math.min(1f,(float)MAX/Math.max(w,h));d.setTargetSize(Math.max(1,Math.round(w*scale)),Math.max(1,Math.round(h*scale)));d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);});}
    static float[] detect(Bitmap b){float s=Math.min(1f,220f/Math.max(b.getWidth(),b.getHeight()));int w=Math.max(5,Math.round(b.getWidth()*s)),h=Math.max(5,Math.round(b.getHeight()*s));Bitmap small=Bitmap.createScaledBitmap(b,w,h,true);int[] p=new int[w*h];small.getPixels(p,0,w,0,0,w,h);for(int i=0;i<p.length;i++)p[i]=ScanMath.luminance(p[i]);if(small!=b)small.recycle();return ScanMath.detect(p,w,h);}
    static Bitmap rotate(Bitmap bitmap){Matrix m=new Matrix();m.postRotate(90);return Bitmap.createBitmap(bitmap,0,0,bitmap.getWidth(),bitmap.getHeight(),m,true);}
    static Bitmap crop(Bitmap src,float[] points){
        int[] size=ScanMath.target(points,src.getWidth(),src.getHeight(),MAX);float[] input=points.clone();for(int i=0;i<4;i++){input[2*i]*=src.getWidth();input[2*i+1]*=src.getHeight();}
        Matrix m=new Matrix();if(!m.setPolyToPoly(input,0,new float[]{0,0,size[0],0,size[0],size[1],0,size[1]},0,4))throw new IllegalArgumentException("Invalid corners");
        Bitmap out=Bitmap.createBitmap(size[0],size[1],Bitmap.Config.ARGB_8888);Canvas c=new Canvas(out);c.drawColor(Color.WHITE);c.drawBitmap(src,m,new Paint(Paint.FILTER_BITMAP_FLAG|Paint.ANTI_ALIAS_FLAG));return out;
    }
    static Bitmap filter(Bitmap b,int mode){
        if(mode==0)return b;
        int w=b.getWidth(),h=b.getHeight();Bitmap out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        // Sample bright local paper tones at low resolution to normalize broad shadows.
        int gw=Math.max(4,Math.min(100,w/20)),gh=Math.max(4,Math.min(100,h/20));Bitmap small=Bitmap.createScaledBitmap(b,gw,gh,true);int[] low=new int[gw*gh];small.getPixels(low,0,gw,0,0,gw,gh);if(small!=b)small.recycle();
        int[] bg=new int[low.length];for(int i=0;i<low.length;i++)low[i]=ScanMath.luminance(low[i]);
        for(int y=0;y<gh;y++)for(int x=0;x<gw;x++){int sum=0,count=0;for(int yy=Math.max(0,y-3);yy<=Math.min(gh-1,y+3);yy++)for(int xx=Math.max(0,x-3);xx<=Math.min(gw-1,x+3);xx++){sum+=low[yy*gw+xx];count++;}bg[y*gw+x]=sum/count;}
        int[] row=new int[w];for(int y=0;y<h;y++){b.getPixels(row,0,w,0,y,w,1);float gy=y*(gh-1f)/Math.max(1,h-1);int y0=(int)gy,y1=Math.min(gh-1,y0+1);float fy=gy-y0;
            for(int x=0;x<w;x++){int g=ScanMath.luminance(row[x]);if(mode==2){float gx=x*(gw-1f)/Math.max(1,w-1);int x0=(int)gx,x1=Math.min(gw-1,x0+1);float fx=gx-x0;int a=Math.round(bg[y0*gw+x0]*(1-fx)+bg[y0*gw+x1]*fx),z=Math.round(bg[y1*gw+x0]*(1-fx)+bg[y1*gw+x1]*fx);g=ScanMath.clean(g,Math.round(a*(1-fy)+z*fy));}row[x]=Color.rgb(g,g,g);}out.setPixels(row,0,w,0,y,w,1);}
        return out;
    }
}
