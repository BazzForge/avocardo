package uk.co.avocardo;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.*;
import android.view.View;
import android.widget.Button;

/** Flat, rounded native controls. Presentation only; preserves listeners and focus order. */
final class SoftUi {
    enum Kind { PRIMARY, OUTLINE, SOFT, DANGER }
    private SoftUi(){}
    static int dp(Context c,float n){return Math.round(c.getResources().getDisplayMetrics().density*n);}
    static float corner(Context c){return c.getResources().getDimension(R.dimen.buddy_corner_radius);}
    static int soft(Context c){return Appearance.high(c)?Appearance.background(c):Appearance.light(c)?0xffe5edce:0xff304731;}
    static int primary(Context c){return Appearance.high(c)?Appearance.foreground(c):Appearance.light(c)?0xff52751d:0xffb5d97c;}
    static int onPrimary(Context c){return Appearance.high(c)?Appearance.background(c):Appearance.light(c)?Color.WHITE:0xff17251a;}
    static int disabled(Context c){return Appearance.light(c)?0xffe6e6df:0xff343a35;}
    static int disabledText(Context c){return Appearance.light(c)?0xff64665e:0xffb8beb5;}
    static GradientDrawable shape(Context c,int fill,int stroke,int width){
        GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(corner(c));
        if(width>0)d.setStroke(dp(c,width),stroke);return d;
    }
    static StateListDrawable background(Context c,Kind kind){
        int fill=kind==Kind.PRIMARY?primary(c):kind==Kind.SOFT?soft(c):kind==Kind.DANGER?(Appearance.light(c)?0xfffbe3e1:0xff492b2b):Appearance.surface(c);
        int edge=kind==Kind.OUTLINE?Appearance.border(c):fill;
        int focus=kind==Kind.PRIMARY?onPrimary(c):Appearance.accent(c);
        StateListDrawable d=new StateListDrawable();
        d.addState(new int[]{-android.R.attr.state_enabled},shape(c,disabled(c),Appearance.border(c),1));
        d.addState(new int[]{android.R.attr.state_pressed},shape(c,fill,focus,3));
        d.addState(new int[]{android.R.attr.state_focused},shape(c,fill,focus,3));
        d.addState(new int[]{},shape(c,fill,edge,kind==Kind.OUTLINE||Appearance.high(c)?1:0));
        return d;
    }
    static void button(Button b,Kind kind){
        Context c=b.getContext();
        int normal=kind==Kind.PRIMARY?onPrimary(c):kind==Kind.DANGER?(Appearance.light(c)?0xff97251d:0xffffb4ad):kind==Kind.SOFT?Appearance.accent(c):Appearance.foreground(c);
        b.setAllCaps(false);b.setTextColor(new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},new int[]{disabledText(c),normal}));
        b.setBackgroundTintList(null);b.setBackground(background(c,kind));
        b.setStateListAnimator(null);b.setElevation(0);
        b.setMinimumHeight(dp(c,48));b.setMinHeight(dp(c,48));
        b.setPadding(dp(c,16),dp(c,10),dp(c,16),dp(c,10));
    }
    static void tile(Button b,Kind kind,int icon){
        button(b,kind);Context c=b.getContext();
        b.setMinWidth(0);b.setMinimumWidth(0);
        b.setPadding(dp(c,6),dp(c,14),dp(c,6),dp(c,14));b.setMinimumHeight(dp(c,96));
        Drawable image=c.getDrawable(icon);
        if(image!=null){image=image.mutate();image.setTintList(b.getTextColors());image.setBounds(0,0,dp(c,26),dp(c,26));b.setCompoundDrawables(null,image,null,null);}
        b.setCompoundDrawablePadding(dp(c,6));
    }
}
