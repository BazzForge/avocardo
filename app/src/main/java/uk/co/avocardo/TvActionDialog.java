package uk.co.avocardo;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;

/** Bounded modal: independently scrollable form, fixed action footer, TV focus navigation. */
final class TvActionDialog extends Dialog {
    private final Activity owner;
    private final LinearLayout root;
    private final ScrollView scroll;
    private final Button cancel,positive;
    private final boolean preferForm,tv;
    private int lastWidth=-1,lastHeight=-1;
    private boolean positiveEnabled=false;
    private final ViewTreeObserver.OnGlobalLayoutListener layoutListener=this::layoutChanged;
    private void layoutChanged(){resizeToViewport();if(tv)refreshFocus();}
    private final ViewTreeObserver.OnGlobalFocusChangeListener focusListener=(old,next)->revealFocused(next);

    TvActionDialog(Activity activity,String title,String message,ScrollView body,String negative,String affirmative,boolean preferForm){
        super(activity);
        owner=activity;scroll=body;this.preferForm=preferForm;tv=TivimateReader.isTv(activity);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setCancelable(true);setCanceledOnTouchOutside(false);
        root=new LinearLayout(activity);root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(tv?20:12),dp(12),dp(tv?20:12),dp(12));
        root.setBackground(SoftUi.shape(activity,Appearance.surface(activity),Appearance.border(activity),1,24));
        // Title and explanatory copy share the scroll viewport, rather than competing with the footer.
        View content=scroll.getChildAt(0);
        if(!(content instanceof LinearLayout))throw new IllegalArgumentException("TV form requires a linear body");
        LinearLayout fields=(LinearLayout)content;
        if(message!=null&&!message.isEmpty())fields.addView(text(message,14,Appearance.muted(activity)),0);
        fields.addView(text(title,20,Appearance.foreground(activity)),0);
        scroll.setFillViewport(false);scroll.setVerticalScrollBarEnabled(true);
        scroll.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        scroll.setFocusable(true);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1f));
        View divider=new View(activity);divider.setBackgroundColor(Appearance.border(activity));
        root.addView(divider,new LinearLayout.LayoutParams(-1,dp(1)));
        // Fixed footer is a sibling of the scroll view: scrolling cannot hide the actions.
        LinearLayout footer=new LinearLayout(activity);footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);footer.setPadding(0,dp(6),0,0);
        cancel=button(negative,android.R.id.button2);cancel.setOnClickListener(v->cancel());
        footer.addView(cancel,new LinearLayout.LayoutParams(0,-2,1f));
        if(affirmative!=null){
            positive=button(affirmative,android.R.id.button1);
            positive.setEnabled(false);positive.setFocusable(false);
            LinearLayout.LayoutParams right=new LinearLayout.LayoutParams(0,-2,1f);right.leftMargin=dp(12);
            footer.addView(positive,right);
        }else positive=null;
        root.addView(footer,new LinearLayout.LayoutParams(-1,-2));
        style(fields);
        setContentView(root);
        Window window=getWindow();
        if(window!=null){
            ScreenshotPolicy.apply(owner,window,true);
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setGravity(Gravity.CENTER);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN|WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
    }
    private int dp(float value){return Math.round(owner.getResources().getDisplayMetrics().density*value);}
    private TextView text(String value,int size,int color){
        TextView v=new TextView(owner);v.setText(value);v.setTextSize(size);v.setTextColor(color);v.setGravity(Gravity.START);
        v.setPadding(0,dp(4),0,dp(8));v.setFocusable(false);
        return v;
    }
    private Button button(String label,int id){
        Button b=new Button(owner);b.setId(id);b.setText(label);b.setAllCaps(false);b.setTextSize(tv?16:14);SoftUi.button(b,id==android.R.id.button1?SoftUi.Kind.PRIMARY:SoftUi.Kind.OUTLINE);styleControl(b);return b;
    }
    private void style(View v){
        if(v instanceof Button||v instanceof EditText||v.isFocusable()&&!(v instanceof ViewGroup))styleControl(v);
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)style(g.getChildAt(i));}
    }
    private void styleControl(View v){
        if(v.getId()==View.NO_ID)v.setId(View.generateViewId());
        v.setFocusable(v.isEnabled());v.setMinimumHeight(dp(44));
        GradientDrawable outline=new GradientDrawable();outline.setColor(Color.TRANSPARENT);outline.setCornerRadius(dp(v instanceof Button&&!(v instanceof android.widget.CompoundButton)?24:12));outline.setStroke(dp(3),Appearance.accent(owner));
        StateListDrawable focus=new StateListDrawable();focus.addState(new int[]{android.R.attr.state_focused},outline);
        focus.addState(new int[]{},new ColorDrawable(Color.TRANSPARENT));v.setForeground(focus);
    }
    Button action(int which){
        if(which==android.content.DialogInterface.BUTTON_POSITIVE)return positive;
        if(which==android.content.DialogInterface.BUTTON_NEGATIVE)return cancel;
        return null;
    }
    void enablePositive(boolean enabled){
        if(positive==null)return;
        positiveEnabled=enabled;positive.setEnabled(enabled);positive.setFocusable(enabled);
        if(!enabled&&positive.hasFocus())cancel.requestFocus();
        if(isShowing()&&tv)refreshFocus();
    }
    private void collect(View v,ArrayList<Integer> ids){
        if(!v.isShown()||!v.isEnabled())return;
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)collect(g.getChildAt(i),ids);}
        else if(v.isFocusable()&&v.getId()!=View.NO_ID)ids.add(v.getId());
    }
    private int[] formIds(){
        ArrayList<Integer> ids=new ArrayList<>();collect(scroll.getChildAt(0),ids);
        int[] out=new int[ids.size()];for(int i=0;i<out.length;i++)out[i]=ids.get(i);return out;
    }
    private void refreshFocus(){
        int[] ids=formIds();
        for(int[] row:TvDialogPolicy.vertical(ids,cancel.getId(),positive==null?View.NO_ID:positive.getId(),positiveEnabled)){
            View v=root.findViewById(row[0]);if(v!=null){v.setNextFocusUpId(row[1]);v.setNextFocusDownId(row[2]);}
        }
        // Explicit left/right links apply only to footer controls, never to text entry.
        cancel.setNextFocusRightId(positiveEnabled?positive.getId():View.NO_ID);
        if(positive!=null)positive.setNextFocusLeftId(cancel.getId());
    }
    private void revealFocused(View focus){
        if(focus==null||focus==cancel||focus==positive)return;
        android.view.ViewParent p=focus.getParent();
        while(p!=null&&p!=scroll)p=p.getParent();
        if(p==scroll)focus.post(()->{if(focus.hasFocus())focus.requestRectangleOnScreen(new Rect(0,0,focus.getWidth(),focus.getHeight()),false);});
    }
    private void resizeToViewport(){
        Rect visible=new Rect();owner.getWindow().getDecorView().getWindowVisibleDisplayFrame(visible);
        android.util.DisplayMetrics dm=owner.getResources().getDisplayMetrics();
        int width=visible.width()>0?Math.min(visible.width(),dm.widthPixels):dm.widthPixels;
        int height=visible.height()>0?Math.min(visible.height(),dm.heightPixels):dm.heightPixels;
        // Recalculate on keyboard, rotation and window changes. The weighted body absorbs the change.
        // Use the owner's viewport, never the already bounded dialog dimensions.
        if(android.os.Build.VERSION.SDK_INT>=30){
            android.view.WindowMetrics metrics=owner.getWindowManager().getCurrentWindowMetrics();
            Rect area=metrics.getBounds();
            android.view.WindowInsets insets=root.getRootWindowInsets();
            if(insets!=null){
                android.graphics.Insets edges=insets.getInsets(android.view.WindowInsets.Type.systemBars()|android.view.WindowInsets.Type.displayCutout()|android.view.WindowInsets.Type.ime());
                width=Math.min(width,Math.max(1,area.width()-edges.left-edges.right));
                height=Math.min(height,Math.max(1,area.height()-edges.top-edges.bottom));
            }
        }
        int[] bounds=TvDialogPolicy.bounds(width,height,dm.density,tv);
        Window window=getWindow();
        if(window!=null&&(lastWidth!=bounds[0]||lastHeight!=bounds[1])){
            lastWidth=bounds[0];lastHeight=bounds[1];window.setLayout(bounds[0],bounds[1]);
        }
    }
    @Override protected void onStart(){
        super.onStart();
        lastWidth=-1;lastHeight=-1;resizeToViewport();
        root.getViewTreeObserver().addOnGlobalLayoutListener(layoutListener);
        root.getViewTreeObserver().addOnGlobalFocusChangeListener(focusListener);
        root.post(()->{
            if(!isShowing())return;
            if(tv){
                refreshFocus();
                View first=root.findViewById(TvDialogPolicy.initial(formIds(),cancel.getId(),preferForm));
                if(first!=null)first.requestFocus();
            }
        });
    }
    @Override protected void onStop(){
        ViewTreeObserver observer=root.getViewTreeObserver();
        if(observer.isAlive()){observer.removeOnGlobalLayoutListener(layoutListener);observer.removeOnGlobalFocusChangeListener(focusListener);}
        super.onStop();
    }
}
