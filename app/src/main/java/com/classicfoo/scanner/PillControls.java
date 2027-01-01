package com.classicfoo.scanner;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.ScaleDrawable;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;

/** Shared flat monochrome controls, with a full-size touch target. */
final class PillControls {
    private static final int INK=0xff202020, BORDER=0xffbdbdbd, TRACK=0xffe7e7e7;
    static int dp(Context c,float value){return Math.round(value*c.getResources().getDisplayMetrics().density);}
    static GradientDrawable shape(Context c,int fill,int stroke){
        GradientDrawable d=new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(c,32));
        if(stroke!=0)d.setStroke(dp(c,1),stroke);
        return d;
    }
    static Button button(Context c,String label,boolean primary){
        Button b=new Button(c);
        b.setAllCaps(false);
        b.setText(label);
        b.setTextSize(14);
        b.setTextColor(primary? Color.WHITE:INK);
        b.setStateListAnimator(null);
        b.setElevation(0);
        b.setTranslationZ(0);
        b.setMinHeight(dp(c,48));
        b.setMinimumHeight(dp(c,48));
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(c,10),0,dp(c,10),0);
        RippleDrawable ripple=new RippleDrawable(ColorStateList.valueOf(primary?0x33ffffff:0x18000000),
            shape(c,primary?INK:Color.WHITE,primary?0:BORDER),null);
        b.setBackground(new InsetDrawable(ripple,0,dp(c,3),0,dp(c,3)));
        b.setTextColor(new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},
            new int[]{primary?0xffc9c9c9:0xff999999,primary?Color.WHITE:INK}));
        return b;
    }
    static ProgressBar progress(Context c,int completed,int total){
        ProgressBar p=new ProgressBar(c,null,android.R.attr.progressBarStyleHorizontal);
        p.setIndeterminate(false);
        p.setMax(Math.max(1,total));
        ScaleDrawable fill=new ScaleDrawable(shape(c,INK,0),Gravity.START,1f,-1f);
        LayerDrawable layers=new LayerDrawable(new android.graphics.drawable.Drawable[]{shape(c,TRACK,0),fill});
        layers.setId(0,android.R.id.background);
        layers.setId(1,android.R.id.progress);
        p.setProgressDrawable(layers);
        p.setProgress(Math.min(total,Math.max(0,completed)));
        p.setContentDescription(completed+" of "+total+" pages processed");
        return p;
    }
    static LinearLayout.LayoutParams progressLayout(Context c){
        LinearLayout.LayoutParams layout=new LinearLayout.LayoutParams(-1,dp(c,8));
        layout.setMargins(0,0,0,dp(c,14));
        return layout;
    }
    private PillControls(){}
}
