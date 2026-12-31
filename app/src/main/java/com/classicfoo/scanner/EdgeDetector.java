package com.classicfoo.scanner;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/** Offline, bounded-resolution document detector. Uses oriented edges and
 * verifies all four sides of a perspective quadrilateral, rather than assuming
 * paper is the brightest connected component. */
final class EdgeDetector {
    private static final int ANGLES=180, MAX_LINES=44;
    final int w,h,d;
    final int[] image;
    final float[] gx,gy,mag;
    final double[] cs=new double[ANGLES],sn=new double[ANGLES];
    final int stride;
    final int[] votes;
    final double scale;

    private EdgeDetector(int[] gray,int w,int h) {
        this.w=w;this.h=h;this.image=gray;this.scale=Math.min(w,h);
        d=(int)Math.ceil(Math.hypot(w,h));stride=2*d+1;
        votes=new int[ANGLES*stride];
        gx=new float[w*h];gy=new float[w*h];mag=new float[w*h];
        for(int a=0;a<ANGLES;a++){double t=Math.PI*a/ANGLES;cs[a]=Math.cos(t);sn[a]=Math.sin(t);}
    }

    static float[] find(int[] gray,int w,int h) {
        if(w<12||h<12||gray.length!=w*h)return ScanMath.full();
        return new EdgeDetector(gray,w,h).run();
    }

    static float[] refineHighResolution(int[] gray,int w,int h,float[] initial){
        if(!ScanMath.valid(initial)||Arrays.equals(initial,ScanMath.full())||gray.length!=w*h)return initial;
        Line[] lines=new Line[4];
        for(int i=0;i<4;i++){
            int j=(i+1)%4;double x=initial[2*i]*(w-1),y=initial[2*i+1]*(h-1);
            double xx=initial[2*j]*(w-1),yy=initial[2*j+1]*(h-1);
            double len=Math.hypot(xx-x,yy-y),tx=(xx-x)/len,ty=(yy-y)/len,nx=-ty,ny=tx;
            int radius=Math.max(4,Math.min(10,Math.round(Math.max(w,h)/150f)));
            double sw=0,st=0,so=0,stt=0,sto=0;int hits=0;
            for(int k=0;k<64;k++){
                double t=(.06+.88*(k+.5)/64)*len,px=x+tx*t,py=y+ty*t,best=0,off=0;
                for(int z=-radius;z<=radius;z++){
                    // Smoothed normal difference across a 3-pixel neighbourhood.
                    double delta=0;int count=0;
                    for(int along=-1;along<=1;along++){
                        int a=sample(gray,w,h,px+nx*(z+2)+tx*along,py+ny*(z+2)+ty*along);
                        int b=sample(gray,w,h,px+nx*(z-2)+tx*along,py+ny*(z-2)+ty*along);
                        if(a>=0&&b>=0){delta+=a-b;count++;}
                    }
                    if(count==0)continue;
                    double strength=Math.abs(delta/count)/(1+.055*Math.abs(z));
                    if(strength>best){best=strength;off=z;}
                }
                if(best<7)continue;
                hits++;double weight=Math.min(30,best);
                sw+=weight;st+=weight*t;so+=weight*off;stt+=weight*t*t;sto+=weight*t*off;
            }
            double m=0,b=0,den=sw*stt-st*st;
            if(hits>=30&&den>1){m=Math.max(-.018,Math.min(.018,(sw*sto-st*so)/den));b=Math.max(-radius,Math.min(radius,(so-m*st)/sw));}
            double rx=nx-m*tx,ry=ny-m*ty,norm=Math.hypot(rx,ry);
            lines[i]=new Line(rx/norm,ry/norm,(rx*x+ry*y+b-1)/norm,0);
        }
        float[] refined=new float[8];
        for(int i=0;i<4;i++){
            Line a=lines[(i+3)%4],b=lines[i];double det=a.x*b.y-a.y*b.x;
            if(Math.abs(det)<.32)return initial;
            double x=(a.r*b.y-a.y*b.r)/det,y=(a.x*b.r-a.r*b.x)/det;
            if(x< -3||y< -3||x>w+2||y>h+2)return initial;
            if(Math.hypot(x-initial[2*i]*(w-1),y-initial[2*i+1]*(h-1))>Math.max(w,h)*.018)return initial;
            refined[2*i]=(float)(Math.max(0,Math.min(w-1,x))/(w-1));
            refined[2*i+1]=(float)(Math.max(0,Math.min(h-1,y))/(h-1));
        }
        return ScanMath.valid(refined)?refined:initial;
    }
    private static int sample(int[] gray,int w,int h,double x,double y){
        int ix=(int)Math.round(x),iy=(int)Math.round(y);
        return ix>=0&&ix<w&&iy>=0&&iy<h?gray[iy*w+ix]:-1;
    }

    private static class Line {
        final double x,y,r;final int weight;
        Line(double x,double y,double r,int weight){this.x=x;this.y=y;this.r=r;this.weight=weight;}
        double dot(Line b){return x*b.x+y*b.y;}
        double at(double px,double py){return x*px+y*py-r;}
    }
    private static class Pair {final Line a,b; Pair(Line a,Line b){this.a=a;this.b=b;}}

    private float[] run() {
        gradients();
        List<Line> lines=lines();
        List<Pair> pairs=new ArrayList<>();
        for(int i=0;i<lines.size();i++)for(int j=i+1;j<lines.size();j++){
            Line a=lines.get(i),b=lines.get(j);double dot=a.dot(b);
            if(Math.abs(dot)<.68)continue;
            double sep=Math.abs(a.at(w/2.,h/2.)-Math.copySign(1,dot)*b.at(w/2.,h/2.));
            if(sep<scale*.13)continue;
            pairs.add(new Pair(a,b));
        }
        float[] best=null;double bestScore=0;
        for(int i=0;i<pairs.size();i++)for(int j=i+1;j<pairs.size();j++){
            Pair p=pairs.get(i),q=pairs.get(j);
            if(Math.abs(p.a.dot(q.a))>.82||Math.abs(p.b.dot(q.b))>.82)continue;
            double[] a=cross(p.a,q.a),b=cross(p.a,q.b),c=cross(p.b,q.b),e=cross(p.b,q.a);
            if(a==null||b==null||c==null||e==null)continue;
            float[] corners=ordered(a,b,c,e);
            if(corners==null||!ScanMath.valid(corners))continue;
            double area=ScanMath.area(corners);if(area<.12||area>.995)continue;
            double min=1,mean=0;boolean reject=false;
            for(int k=0;k<4;k++){
                int l=(k+1)%4;
                double side=side(corners[2*k]*(w-1),corners[2*k+1]*(h-1),
                        corners[2*l]*(w-1),corners[2*l+1]*(h-1));
                if(side<.34){reject=true;break;}
                min=Math.min(min,side);mean+=side*.25;
            }
            if(reject)continue;
            // Prefer a well-supported outer boundary over text boxes/inner borders.
            double score=.43*min+.33*mean+.24*Math.sqrt(area);
            if(score>bestScore){bestScore=score;best=corners;}
        }
        if(best==null||bestScore<.48)return ScanMath.full();
        return refine(best);
    }

    private void gradients(){
        // 3x3 Gaussian-smoothed Sobel; suppress non-maxima before oriented Hough voting.
        int[] smooth=new int[image.length];
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            int sum=0;
            for(int j=-1;j<=1;j++)for(int i=-1;i<=1;i++)
                sum+=image[clamp(y+j,0,h-1)*w+clamp(x+i,0,w-1)]*(i==0?2:1)*(j==0?2:1);
            smooth[y*w+x]=sum/16;
        }
        for(int y=1;y<h-1;y++)for(int x=1;x<w-1;x++){
            int p=y*w+x;
            float a=(smooth[p-w+1]+2*smooth[p+1]+smooth[p+w+1]-smooth[p-w-1]-2*smooth[p-1]-smooth[p+w-1])*.25f;
            float b=(smooth[p+w-1]+2*smooth[p+w]+smooth[p+w+1]-smooth[p-w-1]-2*smooth[p-w]-smooth[p-w+1])*.25f;
            gx[p]=a;gy[p]=b;mag[p]=(float)Math.hypot(a,b);
        }
        for(int y=2;y<h-2;y++)for(int x=2;x<w-2;x++){
            int p=y*w+x;float m=mag[p];if(m<5)continue;
            int dx=Math.round(gx[p]/m),dy=Math.round(gy[p]/m);
            if(m<mag[p+dy*w+dx]||m<mag[p-dy*w-dx])continue;
            int center=(int)Math.round(Math.toDegrees(Math.atan2(gy[p],gx[p])));
            int weight=(int)Math.min(18,3+Math.sqrt(m)*1.5);
            for(int k=-8;k<=8;k++){
                int a=Math.floorMod(center+k,ANGLES);
                int r=(int)Math.round(x*cs[a]+y*sn[a])+d;
                votes[a*stride+r]+=weight;
            }
        }
    }

    private List<Line> lines(){
        List<Line> out=new ArrayList<>();
        int threshold=Math.max(60,(int)(scale*1.1));
        for(int k=0;k<MAX_LINES;k++){
            int peak=0,idx=-1;
            for(int i=0;i<votes.length;i++)if(votes[i]>peak){peak=votes[i];idx=i;}
            if(peak<threshold)break;
            int a=idx/stride,r=idx%stride-d;
            out.add(new Line(cs[a],sn[a],r,peak));
            // Suppress near-duplicate lines around the centre, including angular wrap.
            double centerR=r-cs[a]*w*.5-sn[a]*h*.5;
            for(int delta=-4;delta<=4;delta++){
                int aa=Math.floorMod(a+delta,ANGLES);
                double dot=cs[a]*cs[aa]+sn[a]*sn[aa];
                int rr=(int)Math.round(Math.copySign(1,dot)*centerR+cs[aa]*w*.5+sn[aa]*h*.5)+d;
                for(int v=Math.max(0,rr-5);v<=Math.min(stride-1,rr+5);v++)votes[aa*stride+v]=0;
            }
        }
        return out;
    }

    private double[] cross(Line a,Line b){
        double det=a.x*b.y-a.y*b.x;if(Math.abs(det)<.32)return null;
        double x=(a.r*b.y-a.y*b.r)/det,y=(a.x*b.r-a.r*b.x)/det;
        if(x< -2||y< -2||x>w+1||y>h+1)return null;
        return new double[]{Math.max(0,Math.min(w-1,x)),Math.max(0,Math.min(h-1,y))};
    }
    private float[] ordered(double[] a,double[] b,double[] c,double[] e){
        double[][] pts={a,b,c,e};double cx=0,cy=0;
        for(double[] p:pts){cx+=p[0]/4;cy+=p[1]/4;}
        final double mx=cx,my=cy;
        Arrays.sort(pts,Comparator.comparingDouble(p->Math.atan2(p[1]-my,p[0]-mx)));
        int start=0;for(int i=1;i<4;i++)if(pts[i][0]/w+pts[i][1]/h<pts[start][0]/w+pts[start][1]/h)start=i;
        float[] res=new float[8];
        for(int i=0;i<4;i++){double[] p=pts[(start+i)%4];res[2*i]=(float)(p[0]/(w-1));res[2*i+1]=(float)(p[1]/(h-1));}
        return res;
    }

    private double side(double x,double y,double xx,double yy){
        double dx=xx-x,dy=yy-y,len=Math.hypot(dx,dy);
        if(len<scale*.13)return 0;
        double nx=-dy/len,ny=dx/len;
        int hits=0,positive=0,negative=0;double strength=0;
        final int n=18;
        for(int i=0;i<n;i++){
            double t=.06+.88*(i+.5)/n,px=x+t*dx,py=y+t*dy;
            double max=0,sign=0;
            for(int k=-3;k<=3;k++){
                int p=index(px+nx*k,py+ny*k);
                if(p<0)continue;
                double g=gx[p]*nx+gy[p]*ny;
                if(Math.abs(g)>max){max=Math.abs(g);sign=g;}
            }
            if(max>=5){hits++;if(sign>0)positive++;else negative++;}
            strength+=Math.min(1,max/16);
        }
        // Lines require continuous, mostly same-polarity evidence, not isolated letters.
        double consistency=hits==0?0:(double)Math.max(positive,negative)/hits;
        return (.72*hits/n+.28*strength/n)*(.60+.40*consistency);
    }

    private float[] refine(float[] c){
        Line[] refined=new Line[4];
        for(int i=0;i<4;i++){
            int j=(i+1)%4;
            double x=c[2*i]*(w-1),y=c[2*i+1]*(h-1),xx=c[2*j]*(w-1),yy=c[2*j+1]*(h-1);
            double len=Math.hypot(xx-x,yy-y),tx=(xx-x)/len,ty=(yy-y)/len,nx=-ty,ny=tx;
            double sw=0,st=0,so=0,stt=0,sto=0;
            for(int k=0;k<48;k++){
                double t=(.08+.84*(k+.5)/48)*len,px=x+tx*t,py=y+ty*t;
                double best=0,off=0;
                for(int z=-4;z<=4;z++){
                    int p=index(px+nx*z,py+ny*z);if(p<0)continue;
                    double s=Math.abs(gx[p]*nx+gy[p]*ny)/(1+.15*Math.abs(z));
                    if(s>best){best=s;off=z;}
                }
                if(best<5)continue;
                double weight=Math.min(20,best);
                sw+=weight;st+=weight*t;so+=weight*off;stt+=weight*t*t;sto+=weight*t*off;
            }
            double b=0,m=0,den=sw*stt-st*st;
            if(den>1&&sw>40){m=Math.max(-.035,Math.min(.035,(sw*sto-st*so)/den));b=Math.max(-4,Math.min(4,(so-m*st)/sw));}
            double rx=nx-m*tx,ry=ny-m*ty,norm=Math.hypot(rx,ry);
            // Small outward tolerance to avoid clipping a hairline at the border.
            refined[i]=new Line(rx/norm,ry/norm,(rx*x+ry*y+b-.65)/norm,0);
        }
        float[] r=new float[8];
        for(int i=0;i<4;i++){double[] p=cross(refined[(i+3)%4],refined[i]);if(p==null)return c;r[2*i]=(float)(p[0]/(w-1));r[2*i+1]=(float)(p[1]/(h-1));}
        return ScanMath.valid(r)&&Math.abs(ScanMath.area(r)-ScanMath.area(c))<.08?r:c;
    }

    private int index(double x,double y){int a=(int)Math.round(x),b=(int)Math.round(y);return a>=1&&a<w-1&&b>=1&&b<h-1?b*w+a:-1;}
    private static int clamp(int x,int lo,int hi){return Math.max(lo,Math.min(hi,x));}
}
