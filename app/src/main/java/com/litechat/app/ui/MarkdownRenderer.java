package com.litechat.app.ui;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.BackgroundColorSpan;
import android.text.style.ClickableSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.view.View;
import android.widget.Toast;

import com.litechat.app.R;

/** A deliberately small Markdown inline renderer: bold, italic, code, links, strike. */
public final class MarkdownRenderer {
    private MarkdownRenderer() {}

    public static CharSequence inline(Context context, String raw) {
        SpannableStringBuilder out = new SpannableStringBuilder();
        if (raw != null && !raw.isEmpty()) {
            parse(context, raw, 0, raw.length(), out, 0);
        }
        return out;
    }

    private static void parse(Context c, String s, int start, int end,
                              SpannableStringBuilder out, int depth) {
        if (depth > 10) {
            out.append(s, start, end);
            return;
        }
        int i = start;
        while (i < end) {
            char ch = s.charAt(i);
            if (ch == '\\' && i + 1 < end) {
                char next = s.charAt(i + 1);
                if ("\\`*_[]()#!~".indexOf(next) >= 0) {
                    out.append(next);
                    i += 2;
                    continue;
                }
            }
            if (ch == '`') {
                int close = find(s, "`", i + 1, end);
                if (close > i) {
                    int from = out.length();
                    out.append(s, i + 1, close);
                    styleCode(c, out, from, out.length());
                    i = close + 1;
                    continue;
                }
            }
            if (ch == '*' && i + 1 < end && s.charAt(i + 1) == '*') {
                int close = find(s, "**", i + 2, end);
                if (close > i + 2) {
                    int from = out.length();
                    parse(c, s, i + 2, close, out, depth + 1);
                    out.setSpan(new StyleSpan(Typeface.BOLD), from, out.length(),
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = close + 2;
                    continue;
                }
            }
            if (ch == '*') {
                int close = find(s, "*", i + 1, end);
                if (close > i + 1) {
                    int from = out.length();
                    parse(c, s, i + 1, close, out, depth + 1);
                    out.setSpan(new StyleSpan(Typeface.ITALIC), from, out.length(),
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = close + 1;
                    continue;
                }
            }
            if (ch == '~' && i + 1 < end && s.charAt(i + 1) == '~') {
                int close = find(s, "~~", i + 2, end);
                if (close > i + 2) {
                    int from = out.length();
                    parse(c, s, i + 2, close, out, depth + 1);
                    out.setSpan(new StrikethroughSpan(), from, out.length(),
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = close + 2;
                    continue;
                }
            }
            if (ch == '[') {
                int mid = find(s, "](", i + 1, end);
                if (mid > 0) {
                    int close = find(s, ")", mid + 2, end);
                    if (close > mid + 1) {
                        String label = s.substring(i + 1, mid);
                        String url = s.substring(mid + 2, close).trim();
                        if (isSafeUrl(url)) {
                            int from = out.length();
                            if (label.isEmpty()) {
                                label = url;
                            }
                            parse(c, label, 0, label.length(), out, depth + 1);
                            int to = out.length();
                            out.setSpan(new LinkSpan(c, url), from, to,
                                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                            out.setSpan(new ForegroundColorSpan(c.getColor(R.color.accent)),
                                    from, to, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                            i = close + 1;
                            continue;
                        }
                    }
                }
            }
            out.append(ch);
            i++;
        }
    }

    private static void styleCode(Context c, SpannableStringBuilder out, int from, int to) {
        if (from >= to) {
            return;
        }
        out.setSpan(new TypefaceSpan("monospace"), from, to, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        out.setSpan(new RelativeSizeSpan(0.92f), from, to, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        out.setSpan(new BackgroundColorSpan(c.getColor(R.color.inline_code_bg)), from, to,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        out.setSpan(new ForegroundColorSpan(c.getColor(R.color.text_primary)), from, to,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    private static int find(String s, String needle, int from, int end) {
        int i = from;
        while (i < end) {
            if (s.charAt(i) == '\\') {
                i += 2;
                continue;
            }
            if (s.startsWith(needle, i) && i + needle.length() <= end) {
                return i;
            }
            i++;
        }
        return -1;
    }

    private static boolean isSafeUrl(String url) {
        if (url == null) {
            return false;
        }
        String lower = url.toLowerCase();
        return lower.startsWith("http://") || lower.startsWith("https://")
                || lower.startsWith("mailto:");
    }

    private static final class LinkSpan extends ClickableSpan {
        private final Context context;
        private final String url;
        private final int color;

        LinkSpan(Context context, String url) {
            this.context = context;
            this.url = url;
            this.color = context.getColor(R.color.accent);
        }

        @Override
        public void onClick(View widget) {
            try {
                Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(intent);
            } catch (ActivityNotFoundException e) {
                Toast.makeText(context, "无法打开该链接", Toast.LENGTH_SHORT).show();
            }
        }

        @Override
        public void updateDrawState(TextPaint ds) {
            ds.setColor(color);
            ds.setUnderlineText(false);
            ds.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        }
    }
}
