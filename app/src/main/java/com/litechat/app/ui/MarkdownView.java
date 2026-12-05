package com.litechat.app.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.method.LinkMovementMethod;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.litechat.app.R;
import com.litechat.app.util.Ui;

import java.io.File;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Block-level Markdown layout without WebView or external libraries.
 * Paragraphs, headings, lists, quotes, tables and fenced code are supported.
 */
public class MarkdownView extends LinearLayout {
    private static final Pattern LIST = Pattern.compile("^(\\s*)([-*+]|(\\d+)[.)])\\s+(.*)$");
    private static final Pattern HR = Pattern.compile("^\\s*([-*_])(\\s*\\1){2,}\\s*$");
    private static final Pattern TABLE_SEPARATOR =
            Pattern.compile("^\\s*\\|?\\s*:?-{3,}:?\\s*(\\|\\s*:?-{3,}:?\\s*)+\\|?\\s*$");

    private final Context context;
    private final int textColor;
    private final int secondary;
    private final int tertiary;
    private final int accent;
    private final int border;
    private final int codeBg;
    private final int codeHeader;
    private final int surfaceAlt;

    public MarkdownView(Context context) {
        super(context);
        this.context = context;
        this.textColor = context.getColor(R.color.text_primary);
        this.secondary = context.getColor(R.color.text_secondary);
        this.tertiary = context.getColor(R.color.text_tertiary);
        this.accent = context.getColor(R.color.accent);
        this.border = context.getColor(R.color.border);
        this.codeBg = context.getColor(R.color.code_bg);
        this.codeHeader = context.getColor(R.color.code_header);
        this.surfaceAlt = context.getColor(R.color.surface_alt);
        setOrientation(VERTICAL);
        setLayoutParams(new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    public void render(String markdown, boolean streaming) {
        removeAllViews();
        if (markdown == null || markdown.isEmpty()) {
            return;
        }
        String text = markdown.replace("\r\n", "\n").replace('\r', '\n');
        String[] lines = text.split("\n", -1);

        StringBuilder paragraph = new StringBuilder();
        boolean inCode = false;
        String codeLang = "";
        StringBuilder code = new StringBuilder();

        int i = 0;
        while (i < lines.length) {
            String line = lines[i];
            String trimmed = line.trim();

            if (inCode) {
                if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
                    addCodeBlock(code.toString(), codeLang);
                    code.setLength(0);
                    inCode = false;
                } else {
                    if (code.length() > 0) {
                        code.append('\n');
                    }
                    code.append(line);
                }
                i++;
                continue;
            }

            if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
                flushParagraph(paragraph);
                codeLang = fenceLanguage(trimmed);
                code.setLength(0);
                inCode = true;
                i++;
                continue;
            }

            if (trimmed.isEmpty()) {
                flushParagraph(paragraph);
                i++;
                continue;
            }

            Matcher heading = Pattern.compile("^(#{1,6})\\s+(.*)$").matcher(trimmed);
            if (heading.matches()) {
                flushParagraph(paragraph);
                addHeading(heading.group(2), heading.group(1).length());
                i++;
                continue;
            }

            if (HR.matcher(line).matches()) {
                flushParagraph(paragraph);
                addDivider();
                i++;
                continue;
            }

            if (looksLikeTable(lines, i)) {
                flushParagraph(paragraph);
                i = addTable(lines, i);
                continue;
            }

            if (trimmed.startsWith(">")) {
                flushParagraph(paragraph);
                StringBuilder quote = new StringBuilder();
                while (i < lines.length) {
                    String q = lines[i].trim();
                    if (!q.startsWith(">")) {
                        break;
                    }
                    q = q.substring(1);
                    if (q.startsWith(" ")) {
                        q = q.substring(1);
                    }
                    if (quote.length() > 0) {
                        quote.append('\n');
                    }
                    quote.append(q);
                    i++;
                }
                addQuote(quote.toString());
                continue;
            }

            Matcher list = LIST.matcher(line);
            if (list.matches()) {
                flushParagraph(paragraph);
                List<ListItem> items = new ArrayList<>();
                while (i < lines.length) {
                    Matcher m = LIST.matcher(lines[i]);
                    if (!m.matches()) {
                        break;
                    }
                    int spaces = m.group(1).length();
                    boolean ordered = m.group(3) != null;
                    String marker = ordered ? m.group(3) + "." : "•";
                    items.add(new ListItem(marker, m.group(4), ordered, spaces / 2));
                    i++;
                }
                addList(items);
                continue;
            }

            if (paragraph.length() > 0) {
                paragraph.append('\n');
            }
            paragraph.append(line);
            i++;
        }
        if (inCode) {
            addCodeBlock(code.toString(), codeLang);
        }
        flushParagraph(paragraph);

        if (streaming && getChildCount() > 0) {
            addCursor();
        }
    }

    private String fenceLanguage(String fence) {
        String rest = fence.substring(3).trim();
        if (rest.isEmpty()) {
            return "";
        }
        int space = rest.indexOf(' ');
        return space > 0 ? rest.substring(0, space) : rest;
    }

    private void flushParagraph(StringBuilder paragraph) {
        String text = paragraph.toString().trim();
        paragraph.setLength(0);
        if (text.isEmpty()) {
            return;
        }
        TextView tv = baseText();
        tv.setTextSize(16.2f);
        tv.setLineSpacing(Ui.dp(context, 6), 1f);
        tv.setText(MarkdownRenderer.inline(context, text));
        addWithBottom(tv, 13);
    }

    private void addHeading(String text, int level) {
        TextView tv = baseText();
        float size = level <= 1 ? 21f : level == 2 ? 19f : level == 3 ? 17.5f : 16.5f;
        tv.setTextSize(size);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tv.setLineSpacing(Ui.dp(context, 4), 1f);
        tv.setText(MarkdownRenderer.inline(context, text));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = Ui.dp(context, 7);
        p.bottomMargin = Ui.dp(context, 9);
        addView(tv, p);
    }

    private TextView baseText() {
        TextView tv = new TextView(context);
        tv.setTextColor(textColor);
        tv.setIncludeFontPadding(false);
        tv.setTextIsSelectable(true);
        tv.setMovementMethod(LinkMovementMethod.getInstance());
        tv.setHighlightColor(Color.TRANSPARENT);
        tv.setLinkTextColor(accent);
        tv.setBreakStrategy(Layout.BREAK_STRATEGY_HIGH_QUALITY);
        tv.setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE);
        return tv;
    }

    private void addWithBottom(View view, int bottomDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.bottomMargin = Ui.dp(context, bottomDp);
        addView(view, p);
    }

    private void addList(List<ListItem> items) {
        LinearLayout container = new LinearLayout(context);
        container.setOrientation(VERTICAL);
        for (ListItem item : items) {
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(HORIZONTAL);
            int indent = Math.min(item.depth, 3) * 16;
            row.setPadding(Ui.dp(context, indent), 0, 0, 0);

            TextView bullet = new TextView(context);
            String marker = item.marker;
            String content = item.text;
            if (content.startsWith("[ ] ")) {
                marker = "☐";
                content = content.substring(4);
            } else if (content.toLowerCase(Locale.ROOT).startsWith("[x] ")) {
                marker = "☑";
                content = content.substring(4);
            }
            bullet.setText(marker);
            bullet.setTextSize(item.ordered ? 14.5f : 17f);
            bullet.setTextColor(item.ordered ? secondary : accent);
            bullet.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            bullet.setIncludeFontPadding(false);
            bullet.setGravity(Gravity.TOP | Gravity.END);
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                    Ui.dp(context, item.ordered ? 32 : 24), ViewGroup.LayoutParams.WRAP_CONTENT);
            bp.topMargin = Ui.dp(context, 1);
            bp.rightMargin = Ui.dp(context, 6);
            row.addView(bullet, bp);

            TextView tv = baseText();
            tv.setTextSize(16.2f);
            tv.setLineSpacing(Ui.dp(context, 5), 1f);
            tv.setText(MarkdownRenderer.inline(context, content));
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            row.addView(tv, tp);

            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rp.bottomMargin = Ui.dp(context, 6);
            container.addView(row, rp);
        }
        addWithBottom(container, 7);
    }

    private void addQuote(String text) {
        LinearLayout outer = new LinearLayout(context);
        outer.setOrientation(HORIZONTAL);
        outer.setBackground(Ui.round(surfaceAlt, Ui.dp(context, 10)));
        View strip = new View(context);
        strip.setBackground(Ui.round(Ui.withAlpha(accent, 0.65f), Ui.dp(context, 2)));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(Ui.dp(context, 3),
                ViewGroup.LayoutParams.MATCH_PARENT);
        sp.setMargins(Ui.dp(context, 12), Ui.dp(context, 12), Ui.dp(context, 0), Ui.dp(context, 12));
        outer.addView(strip, sp);

        TextView tv = baseText();
        tv.setTextSize(15f);
        tv.setTextColor(secondary);
        tv.setLineSpacing(Ui.dp(context, 5), 1f);
        tv.setPadding(Ui.dp(context, 11), Ui.dp(context, 11), Ui.dp(context, 12), Ui.dp(context, 11));
        tv.setText(MarkdownRenderer.inline(context, text));
        outer.addView(tv, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        addWithBottom(outer, 13);
    }

    private void addDivider() {
        View line = new View(context);
        line.setBackgroundColor(border);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(context, 0.7f)));
        p.topMargin = Ui.dp(context, 8);
        p.bottomMargin = Ui.dp(context, 14);
        addView(line, p);
    }

    private void addCodeBlock(String rawCode, String lang) {
        String code = rawCode;
        if (code.endsWith("\n")) {
            code = code.substring(0, code.length() - 1);
        }
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(VERTICAL);
        card.setBackground(Ui.round(codeBg, Ui.dp(context, 12), border, Math.max(1, Ui.dp(context, 0.7f))));
        card.setClipToOutline(true);

        LinearLayout header = new LinearLayout(context);
        header.setOrientation(HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackgroundColor(codeHeader);
        header.setPadding(Ui.dp(context, 13), 0, Ui.dp(context, 8), 0);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(context, 37));
        card.addView(header, hp);

        TextView langLabel = new TextView(context);
        langLabel.setText(displayLanguage(lang));
        langLabel.setTextSize(11.5f);
        langLabel.setTextColor(tertiary);
        langLabel.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        langLabel.setIncludeFontPadding(false);
        header.addView(langLabel, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if ("html".equalsIgnoreCase(lang) || "htm".equalsIgnoreCase(lang)) {
            LinearLayout preview = new LinearLayout(context);
            preview.setOrientation(HORIZONTAL);
            preview.setGravity(Gravity.CENTER_VERTICAL);
            preview.setPadding(Ui.dp(context, 8), Ui.dp(context, 5), Ui.dp(context, 8), Ui.dp(context, 5));
            Ui.clickableRound(preview, Color.TRANSPARENT, Ui.dp(context, 7),
                    Ui.withAlpha(accent, 0.12f));
            android.widget.ImageView globe = new android.widget.ImageView(context);
            globe.setImageResource(R.drawable.ic_globe);
            globe.setColorFilter(accent);
            preview.addView(globe, new LinearLayout.LayoutParams(Ui.dp(context, 13), Ui.dp(context, 13)));
            TextView previewLabel = new TextView(context);
            previewLabel.setText("预览");
            previewLabel.setTextSize(11.5f);
            previewLabel.setTextColor(accent);
            previewLabel.setIncludeFontPadding(false);
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            plp.leftMargin = Ui.dp(context, 4);
            preview.addView(previewLabel, plp);
            LinearLayout.LayoutParams pvp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            pvp.rightMargin = Ui.dp(context, 4);
            header.addView(preview, pvp);
            final String html = code;
            preview.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    try {
                        File dir = new File(context.getCacheDir(), "html-preview");
                        if (!dir.isDirectory() && !dir.mkdirs()) {
                            throw new java.io.IOException("no cache dir");
                        }
                        File out = new File(dir, "preview-" + System.currentTimeMillis() + ".html");
                        java.io.FileOutputStream fos = new java.io.FileOutputStream(out);
                        fos.write(html.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                        fos.close();
                        android.content.Intent intent = new android.content.Intent(context,
                                HtmlPreviewActivity.class);
                        intent.putExtra("html_path", out.getAbsolutePath());
                        context.startActivity(intent);
                    } catch (Exception e) {
                        Ui.toast(context, "无法打开 HTML 预览");
                    }
                }
            });
        }

        LinearLayout copy = new LinearLayout(context);
        copy.setOrientation(HORIZONTAL);
        copy.setGravity(Gravity.CENTER_VERTICAL);
        copy.setPadding(Ui.dp(context, 8), Ui.dp(context, 5), Ui.dp(context, 8), Ui.dp(context, 5));
        Ui.clickableRound(copy, Color.TRANSPARENT, Ui.dp(context, 7),
                Ui.withAlpha(accent, 0.12f));
        android.widget.ImageView copyIcon = new android.widget.ImageView(context);
        copyIcon.setImageResource(R.drawable.ic_copy);
        copyIcon.setColorFilter(secondary);
        copy.addView(copyIcon, new LinearLayout.LayoutParams(Ui.dp(context, 13), Ui.dp(context, 13)));
        TextView copyLabel = new TextView(context);
        copyLabel.setText("复制");
        copyLabel.setTextSize(11.5f);
        copyLabel.setTextColor(secondary);
        copyLabel.setIncludeFontPadding(false);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.leftMargin = Ui.dp(context, 4);
        copy.addView(copyLabel, clp);
        header.addView(copy, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final String codeToCopy = code;
        copy.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                Ui.copy(context, "代码", codeToCopy);
                copyLabel.setText("已复制");
                copy.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        copyLabel.setText("复制");
                    }
                }, 1600);
            }
        });

        HorizontalScrollView scroll = new HorizontalScrollView(context);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setFillViewport(false);
        TextView codeView = new TextView(context);
        codeView.setTypeface(Typeface.create("monospace", Typeface.NORMAL));
        codeView.setTextSize(13f);
        codeView.setTextColor(textColor);
        codeView.setIncludeFontPadding(false);
        codeView.setLineSpacing(Ui.dp(context, 3), 1f);
        codeView.setTextIsSelectable(true);
        codeView.setText(CodeHighlighter.highlight(context, code, lang));
        codeView.setPadding(Ui.dp(context, 13), Ui.dp(context, 11),
                Ui.dp(context, 13), Ui.dp(context, 12));
        scroll.addView(codeView, new HorizontalScrollView.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        addWithBottom(card, 14);
    }

    private boolean looksLikeTable(String[] lines, int index) {
        if (index + 1 >= lines.length) {
            return false;
        }
        String header = lines[index];
        String separator = lines[index + 1];
        if (header.indexOf('|') < 0 || !TABLE_SEPARATOR.matcher(separator).matches()) {
            return false;
        }
        int headerCells = splitRow(header).size();
        int sepCells = splitRow(separator).size();
        return headerCells > 0 && headerCells == sepCells;
    }

    private int addTable(String[] lines, int index) {
        List<String> header = splitRow(lines[index]);
        int columns = header.size();
        List<List<String>> rows = new ArrayList<>();
        int i = index + 2;
        while (i < lines.length) {
            String line = lines[i];
            if (line.trim().isEmpty() || line.indexOf('|') < 0) {
                break;
            }
            List<String> row = splitRow(line);
            while (row.size() < columns) {
                row.add("");
            }
            if (row.size() > columns) {
                row = new ArrayList<>(row.subList(0, columns));
            }
            rows.add(row);
            i++;
        }

        LinearLayout table = new LinearLayout(context);
        table.setOrientation(VERTICAL);
        table.setBackground(Ui.round(context.getColor(R.color.surface), Ui.dp(context, 12),
                border, Math.max(1, Ui.dp(context, 0.7f))));
        table.setClipToOutline(true);

        addTableRow(table, header, true);
        for (List<String> row : rows) {
            View divider = new View(context);
            divider.setBackgroundColor(border);
            table.addView(divider, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(context, 0.6f))));
            addTableRow(table, row, false);
        }
        addWithBottom(table, 14);
        return i;
    }

    private void addTableRow(LinearLayout table, List<String> cells, boolean header) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(HORIZONTAL);
        if (header) {
            row.setBackgroundColor(codeHeader);
        }
        for (int i = 0; i < cells.size(); i++) {
            TextView cell = new TextView(context);
            cell.setText(MarkdownRenderer.inline(context, cells.get(i).trim()));
            cell.setTextSize(13.2f);
            cell.setTextColor(header ? textColor : secondary);
            if (header) {
                cell.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            }
            cell.setIncludeFontPadding(false);
            cell.setLineSpacing(Ui.dp(context, 3), 1f);
            cell.setPadding(Ui.dp(context, 10), Ui.dp(context, 9),
                    Ui.dp(context, 10), Ui.dp(context, 9));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            row.addView(cell, p);
        }
        table.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private List<String> splitRow(String line) {
        String value = line.trim();
        if (value.startsWith("|")) {
            value = value.substring(1);
        }
        if (value.endsWith("|")) {
            value = value.substring(0, value.length() - 1);
        }
        String[] parts = value.split("\\|", -1);
        List<String> out = new ArrayList<>();
        for (String part : parts) {
            out.add(part.trim());
        }
        return out;
    }

    private String displayLanguage(String lang) {
        if (lang == null || lang.trim().isEmpty()) {
            return "代码";
        }
        String l = lang.trim().toLowerCase(Locale.ROOT);
        switch (l) {
            case "js":
                return "JavaScript";
            case "ts":
                return "TypeScript";
            case "py":
                return "Python";
            case "kt":
                return "Kotlin";
            case "c++":
                return "C++";
            case "cs":
                return "C#";
            case "sh":
                return "Shell";
            case "yml":
                return "YAML";
            case "md":
                return "Markdown";
            default:
                return l.substring(0, 1).toUpperCase(Locale.ROOT) + l.substring(1);
        }
    }

    private void addCursor() {
        View cursor = new View(context);
        cursor.setBackground(Ui.round(accent, Ui.dp(context, 2)));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                Ui.dp(context, 8), Ui.dp(context, 15));
        p.topMargin = Ui.dp(context, 2);
        p.bottomMargin = Ui.dp(context, 6);
        addView(cursor, p);
    }

    private static final class ListItem {
        final String marker;
        final String text;
        final boolean ordered;
        final int depth;

        ListItem(String marker, String text, boolean ordered, int depth) {
            this.marker = marker;
            this.text = text;
            this.ordered = ordered;
            this.depth = depth;
        }
    }
}
