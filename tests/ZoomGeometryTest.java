package com.classicfoo.scanner;

public final class ZoomGeometryTest {
    private static void equal(float actual,float wanted,String label){
        if(Math.abs(actual-wanted)>0.001f)throw new AssertionError(label+": "+actual+" != "+wanted);
    }
    private static void check(boolean condition,String label){if(!condition)throw new AssertionError(label);}
    public static void main(String[] args){
        ZoomGeometry g=new ZoomGeometry();
        g.setViewport(1000,1000,2000,1000);
        equal(g.scale(),0.5f,"fit scale");
        equal(g.left(),0,"fit left");
        equal(g.top(),250,"fit top");
        g.scaleBy(2,500,500,500,500);
        equal(g.zoom(),2,"zoom");
        equal(g.left(),-500,"zoom centre horizontally");
        equal(g.top(),0,"zoom centre vertically");
        float imageX=(650-g.left())/g.scale();
        float imageY=(400-g.top())/g.scale();
        g.scaleBy(1.5f,650,400,700,410);
        equal((700-g.left())/g.scale(),imageX,"pinch moving focus x");
        equal((410-g.top())/g.scale(),imageY,"pinch moving focus y");
        g.pan(10000,-10000);
        equal(g.left(),0,"left clamp");
        equal(g.top(),-500,"bottom clamp");
        g.pan(-10000,10000);
        equal(g.left(),-2000,"right clamp");
        equal(g.top(),0,"top clamp");
        g.scaleBy(.1f,100,100,200,200);
        check(g.isFit(),"pinch out returns to exact fit");
        equal(g.left(),0,"fit reset x");
        equal(g.top(),250,"fit reset y");
        g.scaleBy(30,500,500,500,500);
        equal(g.zoom(),4,"max zoom");
        g.scaleBy(Float.NaN,0,0,0,0);
        equal(g.zoom(),4,"invalid scale ignored");
        g.setViewport(1000,600,500,3000);
        equal(g.scale(),.2f,"portrait in landscape scale");
        g.scaleBy(4,500,300,500,300);
        g.pan(900,500);
        equal(g.left(),300,"letterboxed x cannot pan");
        g.setViewport(1000,600,0,0);
        check(!g.isReady(),"no image yet");
        g.scaleBy(3,500,300,500,300);
        check(g.isFit(),"no image yet cannot zoom");
        System.out.println("Zoom geometry checks passed.");
    }
}
