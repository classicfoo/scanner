package com.classicfoo.scanner;
import java.util.*;
final class ScanMath {
    static float[] full(){return new float[]{0,0,1,0,1,1,0,1};}
    static double dist(float x,float y,float xx,float yy){return Math.hypot(x-xx,y-yy);}
    static double area(float[] p){double sum=0;for(int i=0;i<4;i++){int j=(i+1)%4;sum+=p[2*i]*p[2*j+1]-p[2*j]*p[2*i+1];}return sum/2;}
    static boolean valid(float[] p){
        if(p==null||p.length!=8)return false;
        for(float x:p)if(!Float.isFinite(x)||x<0||x>1)return false;
        if(area(p)<.025)return false;
        for(int i=0;i<4;i++){int j=(i+1)%4,k=(i+2)%4;
            double cross=(p[j*2]-p[i*2])*(p[k*2+1]-p[j*2+1])-(p[j*2+1]-p[i*2+1])*(p[k*2]-p[j*2]);
            if(cross<.0005||dist(p[i*2],p[i*2+1],p[j*2],p[j*2+1])<.04)return false;}
        return true;
    }
    static int[] target(float[] p,int w,int h,int max){
        if(!valid(p))throw new IllegalArgumentException("Invalid corners");
        double wt=(dist(p[0]*w,p[1]*h,p[2]*w,p[3]*h)+dist(p[6]*w,p[7]*h,p[4]*w,p[5]*h))/2;
        double ht=(dist(p[0]*w,p[1]*h,p[6]*w,p[7]*h)+dist(p[2]*w,p[3]*h,p[4]*w,p[5]*h))/2;
        double scale=Math.min(1,max/Math.max(wt,ht));return new int[]{Math.max(16,(int)Math.round(wt*scale)),Math.max(16,(int)Math.round(ht*scale))};
    }
    static float[] detect(int[] gray,int w,int h){return EdgeDetector.find(gray,w,h);}
    static int luminance(int rgb){return (77*((rgb>>16)&255)+150*((rgb>>8)&255)+29*(rgb&255))>>8;}
    // Bounded normalization; never reconstruct ink or use hard binary threshold.
    static int clean(int g,int background){if(background<85)return g;int normalized=Math.min(255,(int)Math.round(g*250.0/background));return Math.max(0,Math.min(255,Math.round(.75f*normalized+.25f*g)));}
}
