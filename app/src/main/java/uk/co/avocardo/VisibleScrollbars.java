package uk.co.avocardo;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.View;
import android.widget.ScrollView;

/** A permanent, proportional scroll indicator for app-owned scrolling surfaces.
 * Native scrolling/focus is unchanged. Android draws the thumb only on overflow. */
final class VisibleScrollbars {
    private VisibleScrollbars(){}

    static ScrollView create(Context context){
        ScrollView scroll=new ScrollView(context);
        apply(scroll,Appearance.high(context)?Appearance.foreground(context):Appearance.accent(context),
                Appearance.light(context)?0xffc5d2c2:0xff344c40);
        return scroll;
    }

    static int widthDp(Context context){
        return TivimateReader.isTv(context)?8:6;
    }

    static void apply(View view,int thumbColor,int trackColor){
        int width=Math.max(1,Math.round(widthDp(view.getContext())
                *view.getResources().getDisplayMetrics().density));
        view.setVerticalScrollBarEnabled(true);
        view.setScrollbarFadingEnabled(false);
        view.setScrollBarSize(width);
        view.setScrollBarStyle(View.SCROLLBARS_INSIDE_INSET);
        if(Build.VERSION.SDK_INT>=29){
            view.setVerticalScrollbarThumbDrawable(rounded(thumbColor,width));
            view.setVerticalScrollbarTrackDrawable(rounded(trackColor,width));
        }
    }

    private static GradientDrawable rounded(int color,int width){
        GradientDrawable drawable=new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(width/2f);
        drawable.setSize(width,width);
        return drawable;
    }
}
