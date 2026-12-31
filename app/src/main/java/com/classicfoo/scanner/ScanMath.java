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
    // Largest connected bright region at a small resolution. Conservative fallback to full image.
    static float[] detect(int[] gray,int w,int h){
        if(gray.length!=w*h||w<5||h<5)return full();
        int[] hist=new int[256];long total=0;for(int v:gray){v=Math.max(0,Math.min(255,v));hist[v]++;total+=v;}
        long left=0;int count=0,t=165;double best=-1;
        for(int i=0;i<256;i++){count+=hist[i];left+=(long)i*hist[i];if(count==0||count==gray.length)continue;
            double a=(double)left/count,b=(double)(total-left)/(gray.length-count),score=(double)count*(gray.length-count)*(a-b)*(a-b);
            if(score>best){best=score;t=i;}}
        t=Math.max(115,t+12);
        boolean[] seen=new boolean[gray.length];int[] queue=new int[gray.length];int max=0;float[] corners=null;
        for(int start=0;start<gray.length;start++){if(seen[start]||gray[start]<t)continue;seen[start]=true;int a=0,b=1;queue[0]=start;int minSum=Integer.MAX_VALUE,maxSum=Integer.MIN_VALUE,minDiff=Integer.MAX_VALUE,maxDiff=Integer.MIN_VALUE;int tl=start,tr=start,br=start,bl=start;
            while(a<b){int p=queue[a++],x=p%w,y=p/w,s=x+y,d=x-y;if(s<minSum){minSum=s;tl=p;}if(s>maxSum){maxSum=s;br=p;}if(d>maxDiff){maxDiff=d;tr=p;}if(d<minDiff){minDiff=d;bl=p;}
                if(x>0)b=add(gray,seen,queue,b,p-1,t);if(x<w-1)b=add(gray,seen,queue,b,p+1,t);if(y>0)b=add(gray,seen,queue,b,p-w,t);if(y<h-1)b=add(gray,seen,queue,b,p+w,t);}
            if(b>max){max=b;corners=new float[8];int[] pts={tl,tr,br,bl};for(int i=0;i<4;i++){corners[2*i]=(float)(pts[i]%w)/(w-1);corners[2*i+1]=(float)(pts[i]/w)/(h-1);}}
        }
        if(corners==null||max<gray.length*.18||max>gray.length*.95||!valid(corners)||area(corners)<.15)return full();
        // A small outward margin keeps text at the edge in the crop suggestion.
        float cx=0,cy=0;for(int i=0;i<4;i++){cx+=corners[2*i]/4;cy+=corners[2*i+1]/4;}
        for(int i=0;i<4;i++){corners[2*i]=Math.max(0,Math.min(1,cx+(corners[2*i]-cx)*1.045f));corners[2*i+1]=Math.max(0,Math.min(1,cy+(corners[2*i+1]-cy)*1.045f));}
        return valid(corners)?corners:full();
    }
    static int add(int[] gray,boolean[] seen,int[] q,int b,int i,int t){if(!seen[i]&&gray[i]>=t){seen[i]=true;q[b++]=i;}return b;}
    static int luminance(int rgb){return (77*((rgb>>16)&255)+150*((rgb>>8)&255)+29*(rgb&255))>>8;}
    // Bounded normalization; never reconstruct ink or use hard binary threshold.
    static int clean(int g,int background){if(background<85)return g;int normalized=Math.min(255,(int)Math.round(g*250.0/background));return Math.max(0,Math.min(255,Math.round(.75f*normalized+.25f*g)));}
}
