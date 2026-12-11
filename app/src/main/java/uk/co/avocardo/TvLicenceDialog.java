package uk.co.avocardo;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Read-only bundled document viewer with a fixed, remote-accessible footer. */
final class TvLicenceDialog extends Dialog {
    private final Activity owner;
    private final ScrollView scroll;
    private final LinearLayout root;
    private final TextView body;
    private final Button previous,next,close;
    TvLicenceDialog(Activity owner,String title,String document){
        super(owner);
        this.owner=owner;
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setCancelable(true);setCanceledOnTouchOutside(false);
        root=new LinearLayout(owner);root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20),dp(12),dp(20),dp(12));
        GradientDrawable bg=new GradientDrawable();bg.setColor(Appearance.surface(owner));bg.setCornerRadius(dp(12));root.setBackground(bg);
        TextView heading=new TextView(owner);heading.setText(title);heading.setTextSize(20);heading.setTextColor(Appearance.foreground(owner));
        root.addView(heading,new LinearLayout.LayoutParams(-1,-2));
        TextView hint=new TextView(owner);hint.setText(R.string.tvlicence_offline_document_scroll_select_buttons_back_closes);hint.setTextSize(13);hint.setTextColor(Appearance.muted(owner));hint.setPadding(0,dp(4),0,dp(8));
        root.addView(hint,new LinearLayout.LayoutParams(-1,-2));
        body=new TextView(owner);body.setText(document);body.setTextSize(16);body.setTextColor(Appearance.foreground(owner));
        // A TV remote needs scrolling, not text-selection handles or clickable spans.
        body.setTextIsSelectable(false);body.setAutoLinkMask(0);body.setLinksClickable(false);body.setFocusable(false);
        body.setPadding(dp(8),dp(4),dp(12),dp(8));
        scroll=new ScrollView(owner);scroll.setVerticalScrollBarEnabled(true);scroll.setScrollbarFadingEnabled(false);scroll.setFocusable(false);
        scroll.addView(body,new ScrollView.LayoutParams(-1,-2));
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1f));
        View line=new View(owner);line.setBackgroundColor(Appearance.border(owner));root.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));
        LinearLayout footer=new LinearLayout(owner);footer.setPadding(0,dp(6),0,0);footer.setOrientation(LinearLayout.HORIZONTAL);
        previous=button("Page up");next=button("Page down");close=button("Close");
        for(Button b:new Button[]{previous,next,close})footer.addView(b,new LinearLayout.LayoutParams(0,-2,1f));
        previous.setNextFocusRightId(next.getId());next.setNextFocusLeftId(previous.getId());next.setNextFocusRightId(close.getId());close.setNextFocusLeftId(next.getId());
        previous.setOnClickListener(v->move(-1,true));next.setOnClickListener(v->move(1,true));close.setOnClickListener(v->dismiss());
        root.addView(footer,new LinearLayout.LayoutParams(-1,-2));
        setContentView(root);
        Window window=getWindow();if(window!=null){window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));window.setGravity(Gravity.CENTER);}
    }
    private int dp(float value){return Math.round(owner.getResources().getDisplayMetrics().density*value);}
    private Button button(String text){
        Button b=new Button(owner);b.setId(View.generateViewId());b.setText(text);b.setAllCaps(false);b.setFocusable(true);b.setMinimumHeight(dp(44));
        GradientDrawable outline=new GradientDrawable();outline.setColor(Color.TRANSPARENT);outline.setCornerRadius(dp(6));outline.setStroke(dp(3),Appearance.accent(owner));
        StateListDrawable focus=new StateListDrawable();focus.addState(new int[]{android.R.attr.state_focused},outline);focus.addState(new int[]{},new ColorDrawable(Color.TRANSPARENT));b.setForeground(focus);
        return b;
    }
    private void move(int direction,boolean page){
        scroll.scrollTo(0,TvLicenceScroll.target(scroll.getScrollY(),scroll.getHeight(),body.getHeight(),direction,page));
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event){
        int key=event.getKeyCode();
        if(key==KeyEvent.KEYCODE_DPAD_UP||key==KeyEvent.KEYCODE_DPAD_DOWN){
            if(event.getAction()==KeyEvent.ACTION_DOWN)move(key==KeyEvent.KEYCODE_DPAD_UP?-1:1,false);
            return true;
        }
        // Left/right and select retain native footer focus/activation; Back retains native cancellation.
        return super.dispatchKeyEvent(event);
    }
    @Override protected void onStart(){
        super.onStart();
        Rect visible=new Rect();owner.getWindow().getDecorView().getWindowVisibleDisplayFrame(visible);
        android.util.DisplayMetrics dm=owner.getResources().getDisplayMetrics();
        int w=visible.width()>0?Math.min(visible.width(),dm.widthPixels):dm.widthPixels;
        int h=visible.height()>0?Math.min(visible.height(),dm.heightPixels):dm.heightPixels;
        int[] bounds=TvDialogPolicy.bounds(w,h,dm.density);
        Window window=getWindow();if(window!=null)window.setLayout(bounds[0],bounds[1]);
        root.post(()->{if(isShowing())close.requestFocus();});
    }
}
