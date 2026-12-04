package com.litechat.app.util;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.litechat.app.R;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** Small, dependency-free view and theme helpers. */
public final class Ui {
    private Ui() {}

    public static int dp(Context c, float value) {
        return Math.round(value * c.getResources().getDisplayMetrics().density);
    }

    public static int color(Context c, int res) {
        return c.getColor(res);
    }

    public static boolean isDark(Context c) {
        int mode = c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES;
    }

    public static GradientDrawable round(int fill, float radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(fill);
        d.setCornerRadius(radiusPx);
        return d;
    }

    public static GradientDrawable round(int fill, float radiusPx, int strokeColor, int strokeWidthPx) {
        GradientDrawable d = round(fill, radiusPx);
        if (strokeWidthPx > 0 && strokeColor != Color.TRANSPARENT) {
            d.setStroke(strokeWidthPx, strokeColor);
        }
        return d;
    }

    public static GradientDrawable roundCorners(int fill, float tl, float tr, float br, float bl) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(fill);
        d.setCornerRadii(new float[]{tl, tl, tr, tr, br, br, bl, bl});
        return d;
    }

    /** Rounded background that shows a ripple and clips it to the same shape. */
    public static void clickableRound(View view, int fill, float radiusPx, int rippleColor) {
        GradientDrawable content = round(fill, radiusPx);
        GradientDrawable mask = round(Color.WHITE, radiusPx);
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask));
        view.setClickable(true);
        view.setFocusable(true);
    }

    public static void clickableRound(View view, int fill, float radiusPx, int strokeColor,
                                      int strokeWidthPx, int rippleColor) {
        GradientDrawable content = round(fill, radiusPx, strokeColor, strokeWidthPx);
        GradientDrawable mask = round(Color.WHITE, radiusPx);
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask));
        view.setClickable(true);
        view.setFocusable(true);
    }

    /** Ripple drawn above child views, for cards made from several children. */
    public static void rippleOverlay(View view, float radiusPx, int rippleColor) {
        if (Build.VERSION.SDK_INT >= 23) {
            GradientDrawable mask = round(Color.WHITE, radiusPx);
            view.setForeground(new RippleDrawable(ColorStateList.valueOf(rippleColor), null, mask));
        }
    }

    public static TextView text(Context c, CharSequence value, float sizeSp, int color, int style) {
        TextView tv = new TextView(c);
        tv.setText(value);
        tv.setTextSize(sizeSp);
        tv.setTextColor(color);
        tv.setTypeface(Typeface.create("sans-serif", style));
        tv.setIncludeFontPadding(false);
        return tv;
    }

    public static TextView medium(Context c, CharSequence value, float sizeSp, int color) {
        TextView tv = text(c, value, sizeSp, color, Typeface.NORMAL);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return tv;
    }

    public static TextView label(Context c, CharSequence value, float sizeSp, int color) {
        TextView tv = text(c, value, sizeSp, color, Typeface.NORMAL);
        tv.setLineSpacing(dp(c, 3), 1f);
        return tv;
    }

    public static ImageButton iconButton(Context c, int iconRes, int tint, String description) {
        ImageButton b = new ImageButton(c);
        b.setImageResource(iconRes);
        b.setColorFilter(tint);
        b.setBackground(null);
        b.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        b.setPadding(dp(c, 11), dp(c, 11), dp(c, 11), dp(c, 11));
        b.setContentDescription(description);
        b.setTooltipText(description);
        return b;
    }

    public static ImageView icon(Context c, int iconRes, int tint, int sizeDp) {
        ImageView iv = new ImageView(c);
        iv.setImageResource(iconRes);
        iv.setColorFilter(tint);
        iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        iv.setLayoutParams(new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        return iv;
    }

    public static LinearLayout.LayoutParams lp(int width, int height) {
        return new LinearLayout.LayoutParams(width, height);
    }

    public static LinearLayout.LayoutParams lp(Context c, float widthDp, float heightDp) {
        return new LinearLayout.LayoutParams(dp(c, widthDp), dp(c, heightDp));
    }

    public static LinearLayout.LayoutParams lpMargins(Context c, int width, int height,
                                                     float left, float top, float right, float bottom) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(width, height);
        p.setMargins(dp(c, left), dp(c, top), dp(c, right), dp(c, bottom));
        return p;
    }

    public static void margins(View v, float left, float top, float right, float bottom) {
        ViewGroup.LayoutParams raw = v.getLayoutParams();
        if (!(raw instanceof ViewGroup.MarginLayoutParams)) {
            return;
        }
        ViewGroup.MarginLayoutParams p = (ViewGroup.MarginLayoutParams) raw;
        float density = v.getResources().getDisplayMetrics().density;
        p.setMargins(Math.round(left * density), Math.round(top * density),
                Math.round(right * density), Math.round(bottom * density));
        v.setLayoutParams(p);
    }

    public static View spacer(Context c, int heightDp) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(c, heightDp)));
        return v;
    }

    public static View divider(Context c, int color) {
        View v = new View(c);
        v.setBackgroundColor(color);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 0.6f)));
        v.setLayoutParams(p);
        return v;
    }

    public static void hideKeyboard(Activity activity) {
        View focus = activity.getCurrentFocus();
        if (focus == null) {
            return;
        }
        InputMethodManager imm = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(focus.getWindowToken(), 0);
        }
    }

    public static void showKeyboard(View view) {
        if (view == null) {
            return;
        }
        view.requestFocus();
        InputMethodManager imm = (InputMethodManager) view.getContext()
                .getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT);
        }
    }

    public static void copy(Context c, String label, String value) {
        ClipboardManager cm = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText(label, value));
        }
        toast(c, "已复制到剪贴板");
    }

    public static void toast(Context c, String message) {
        Toast.makeText(c, message, Toast.LENGTH_SHORT).show();
    }

    public static String compactTime(long millis) {
        Calendar now = Calendar.getInstance();
        Calendar then = Calendar.getInstance();
        then.setTimeInMillis(millis);
        boolean sameDay = now.get(Calendar.YEAR) == then.get(Calendar.YEAR)
                && now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR);
        if (sameDay) {
            return new SimpleDateFormat("HH:mm", Locale.CHINA).format(new Date(millis));
        }
        Calendar yesterday = (Calendar) now.clone();
        yesterday.add(Calendar.DAY_OF_YEAR, -1);
        if (yesterday.get(Calendar.YEAR) == then.get(Calendar.YEAR)
                && yesterday.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)) {
            return "昨天";
        }
        if (now.get(Calendar.YEAR) == then.get(Calendar.YEAR)) {
            return new SimpleDateFormat("M月d日", Locale.CHINA).format(new Date(millis));
        }
        return new SimpleDateFormat("yyyy/M/d", Locale.CHINA).format(new Date(millis));
    }

    public static String oneLine(String text, int maxChars) {
        if (text == null) {
            return "";
        }
        String s = text.replace('\n', ' ').replace('\r', ' ').trim()
                .replaceAll("\\s+", " ");
        if (s.length() > maxChars) {
            return s.substring(0, Math.max(1, maxChars - 1)).trim() + "…";
        }
        return s;
    }

    public static void setVisible(View v, boolean visible) {
        v.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    public static int blend(int from, int to, float fraction) {
        fraction = Math.max(0f, Math.min(1f, fraction));
        int a = (int) (Color.alpha(from) + (Color.alpha(to) - Color.alpha(from)) * fraction);
        int r = (int) (Color.red(from) + (Color.red(to) - Color.red(from)) * fraction);
        int g = (int) (Color.green(from) + (Color.green(to) - Color.green(from)) * fraction);
        int b = (int) (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * fraction);
        return Color.argb(a, r, g, b);
    }

    public static int withAlpha(int color, float alpha) {
        return (color & 0x00FFFFFF) | (Math.round(255 * alpha) << 24);
    }

    public static void setSelectable(TextView tv) {
        tv.setTextIsSelectable(true);
        if (Build.VERSION.SDK_INT >= 26) {
            tv.setJustificationMode(android.text.Layout.JUSTIFICATION_MODE_NONE);
        }
        tv.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_HIGH_QUALITY);
        tv.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
    }

    public static void safeMargins(View view) {
        if (view.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            view.setLayoutParams(view.getLayoutParams());
        }
    }

    public static String trimTo(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() <= max ? text : text.substring(0, max);
    }

    public static boolean isEmpty(CharSequence s) {
        return TextUtils.isEmpty(s);
    }

    public static int statusBarHeight(Context c) {
        int id = c.getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? c.getResources().getDimensionPixelSize(id) : dp(c, 24);
    }
}
