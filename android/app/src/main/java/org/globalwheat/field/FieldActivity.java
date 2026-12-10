package org.globalwheat.field;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import androidx.core.view.*;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

/** Shared native controls for the capture, preparation and review screens. */
abstract class FieldActivity extends Activity {
    // GWHS brand green needs dark text. Use the darker action green on white.
    static final int PAPER=0xfff3f4f5, INK=0xff282f34, GREEN=0xff167549, BRAND=0xff2eb872,
            MINT=0xffe6f6ee, GRAY=0xff53616a, WHITE=Color.WHITE, RED=0xffa43227,
            LINE=0xffdce3e0, DEEP=INK;
    int dp(float d) { return Math.round(d*getResources().getDisplayMetrics().density); }
    LinearLayout column() {
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }
    LinearLayout row() {
        LinearLayout l=new LinearLayout(this);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }
    void pad(View v,int x,int y) { v.setPadding(dp(x),dp(y),dp(x),dp(y)); }
    void round(View v,int color,int r) {
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(r));
        v.setBackground(bg);
    }
    void feedback(View v,int radius) {
        GradientDrawable mask=new GradientDrawable();
        mask.setColor(WHITE);mask.setCornerRadius(dp(radius));
        v.setForeground(new RippleDrawable(ColorStateList.valueOf(0x302eb872),null,mask));
        v.setFocusable(true);
    }
    void mark(TextView t,boolean active) {
        t.setSelected(active);
        if(active) {
            GradientDrawable fill=new GradientDrawable();
            fill.setColor(MINT);fill.setCornerRadius(dp(10));fill.setStroke(dp(2),GREEN);
            t.setBackground(fill);
        }
    }
    TextView text(String value,int size,int color,boolean bold) {
        TextView t=new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));
        t.setFontFeatureSettings("tnum");
        t.setTextColor(color);

        t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }
    TextView button(String value,int fg,int bg,Runnable action) {
        TextView t=text(value,14,fg,true);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(48));
        pad(t,12,8);
        round(t,bg,10);feedback(t,10);
        t.setOnClickListener(v->action.run());
        t.setFocusable(true);
        return t;
    }
    void flex(LinearLayout l, View v) { l.addView(v,new LinearLayout.LayoutParams(0,WRAP_CONTENT,1)); }
    void gap(LinearLayout l,int n) { l.addView(new Space(this),dp(n),dp(n)); }
    void fitSystemBars(View root) {
        WindowCompat.setDecorFitsSystemWindows(getWindow(),false);
        ViewCompat.setOnApplyWindowInsetsListener(root,(v,insets)->{
            androidx.core.graphics.Insets bars=insets.getInsets(WindowInsetsCompat.Type.systemBars() |
                    WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            v.setPadding(bars.left,bars.top,bars.right,bars.bottom);
            return insets;
        });
    }
}
