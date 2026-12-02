package com.iris.pachilevel;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 画面部品の共通処理 */
public class Ui {
    public static final int BG = 0xFF15181B;
    public static final int CARD = 0xFF22272C;
    public static final int BTN = 0xFF2A3036;
    public static final int ACCENT = 0xFF9BD12E;
    public static final int OK = 0xFF7CF7A0;
    public static final int SUB = 0xFF8A939B;

    public static int dp(Context c, float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics());
    }

    public static void window(Activity a) {
        a.getWindow().setStatusBarColor(BG);
        a.getWindow().setNavigationBarColor(0xFF0E1012);
    }

    /**
     * 画面の上（時計などのステータスバー）と下（操作ボタン）に重ならないように余白を付ける。
     * Android 15 以降は全画面表示が標準なので必須。キーボード表示中はその分も空ける。
     */
    public static void fitSystemBars(android.view.View root) {
        final int l = root.getPaddingLeft(), t = root.getPaddingTop(), r = root.getPaddingRight(), b = root.getPaddingBottom();
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top, bottom, left, right;
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(
                        android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout());
                android.graphics.Insets ime = insets.getInsets(android.view.WindowInsets.Type.ime());
                top = bars.top;
                bottom = Math.max(bars.bottom, ime.bottom);
                left = bars.left;
                right = bars.right;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
                left = insets.getSystemWindowInsetLeft();
                right = insets.getSystemWindowInsetRight();
            }
            v.setPadding(l + left, t + top, r + right, b + bottom);
            return insets;
        });
        root.requestApplyInsets();
    }

    public static GradientDrawable round(int color, float radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusPx);
        return g;
    }

    public static Button button(Context c, String text) {
        Button b = new Button(c);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setTextSize(15);
        b.setPadding(dp(c, 14), 0, dp(c, 14), 0);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setBackground(round(BTN, dp(c, 22)));
        return b;
    }

    public static Button accentButton(Context c, String text) {
        Button b = button(c, text);
        b.setTextColor(BG);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setBackground(round(ACCENT, dp(c, 22)));
        return b;
    }

    public static TextView text(Context c, String s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    public static TextView title(Context c, String s) {
        TextView t = text(c, s, 19, Color.WHITE);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        return t;
    }

    /** 戻る・タイトル・右ボタン の上部バー */
    public static LinearLayout topBar(Activity a, String title, Button right) {
        LinearLayout top = new LinearLayout(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(a, 8), dp(a, 10), dp(a, 8), dp(a, 6));
        Button back = button(a, "← 戻る");
        back.setOnClickListener(v -> a.finish());
        top.addView(back, new LinearLayout.LayoutParams(-2, dp(a, 40)));
        TextView t = title(a, title);
        top.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        if (right != null) top.addView(right, new LinearLayout.LayoutParams(-2, dp(a, 40)));
        else top.addView(new TextView(a), new LinearLayout.LayoutParams(dp(a, 80), 1));
        return top;
    }

    /** ダイアログ用の入力欄 */
    public static EditText field(Context c, LinearLayout parent, String label, String value, boolean multiLine) {
        TextView l = new TextView(c);
        l.setText(label);
        l.setPadding(0, dp(c, 10), 0, 0);
        parent.addView(l);
        EditText e = new EditText(c);
        e.setText(value);
        if (multiLine) {
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
            e.setMinLines(2);
        } else {
            e.setInputType(InputType.TYPE_CLASS_TEXT);
            e.setSingleLine(true);
        }
        parent.addView(e);
        return e;
    }

    public static LinearLayout dialogBox(Context c) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(c, 22), dp(c, 4), dp(c, 22), 0);
        return box;
    }
}
