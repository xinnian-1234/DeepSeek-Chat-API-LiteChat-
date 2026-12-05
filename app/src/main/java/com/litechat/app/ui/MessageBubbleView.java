package com.litechat.app.ui;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.litechat.app.R;
import com.litechat.app.data.Attachment;
import com.litechat.app.data.Message;
import com.litechat.app.util.ImageUtils;
import com.litechat.app.util.Pricing;
import com.litechat.app.util.Ui;

import java.io.File;
import java.text.NumberFormat;
import java.util.Locale;

/** Renders one user or assistant turn. */
public class MessageBubbleView extends LinearLayout {
    public interface Listener {
        void onCopy(Message message);

        void onRegenerate(Message message);

        void onRetry(Message message);
    }

    private final Message message;
    private final Listener listener;
    private final Context context;
    private boolean reasoningExpanded;
    private boolean wasStreaming;
    private boolean sourcesExpanded;
    private LinearLayout reasoningBody;
    private ImageView reasoningChevron;
    private MarkdownView streamingMarkdown;
    private TextView reasoningTextView;
    private TextView waitingTextView;
    private boolean renderedHasReasoning;
    private boolean renderedHasContent;
    private boolean renderedWaiting;
    private String renderedContent = "";

    public MessageBubbleView(Context context, Message message, Listener listener) {
        super(context);
        this.context = context;
        this.message = message;
        this.listener = listener;
        this.wasStreaming = message.isStreaming();
        this.reasoningExpanded = message.isStreaming();
        setOrientation(VERTICAL);
        setLayoutParams(new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    public void render(boolean lastAssistant) {
        boolean justFinished = wasStreaming && !message.isStreaming();
        wasStreaming = message.isStreaming();
        if (justFinished && reasoningExpanded) {
            reasoningExpanded = false;
        }
        streamingMarkdown = null;
        reasoningTextView = null;
        waitingTextView = null;
        renderedHasReasoning = false;
        renderedHasContent = false;
        renderedWaiting = false;
        renderedContent = message.content == null ? "" : message.content;
        removeAllViews();
        if (message.isUser()) {
            renderUser();
        } else {
            renderAssistant(lastAssistant);
        }
    }

    public void collapseReasoning() {
        if (!reasoningExpanded) {
            return;
        }
        reasoningExpanded = false;
        if (reasoningBody != null) {
            reasoningBody.setVisibility(GONE);
        }
        if (reasoningChevron != null) {
            reasoningChevron.setImageResource(R.drawable.ic_chevron_right);
        }
    }

    private void renderUser() {
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(VERTICAL);
        column.setGravity(Gravity.END);
        column.setLayoutParams(new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        if (message.hasAttachments()) {
            addUserAttachments(column);
        }
        String text = message.content == null ? "" : message.content.trim();
        if (!text.isEmpty()) {
            TextView bubble = new TextView(context);
            bubble.setText(text);
            bubble.setTextSize(16f);
            bubble.setTextColor(context.getColor(R.color.text_primary));
            bubble.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            bubble.setIncludeFontPadding(false);
            bubble.setLineSpacing(Ui.dp(context, 6), 1f);
            bubble.setTextIsSelectable(true);
            bubble.setPadding(Ui.dp(context, 14), Ui.dp(context, 10),
                    Ui.dp(context, 14), Ui.dp(context, 10));
            bubble.setBackground(Ui.roundCorners(context.getColor(R.color.user_bubble),
                    Ui.dp(context, 18), Ui.dp(context, 18), Ui.dp(context, 5), Ui.dp(context, 18)));
            int max = (int) (context.getResources().getDisplayMetrics().widthPixels * 0.82f);
            bubble.setMaxWidth(max);
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (message.hasAttachments()) {
                bp.topMargin = Ui.dp(context, 6);
            }
            column.addView(bubble, bp);
        }
        addView(column, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        View bottom = new View(context);
        addView(bottom, new LayoutParams(1, Ui.dp(context, 19)));
    }

    private void addUserAttachments(LinearLayout column) {
        java.util.List<Attachment> images = new java.util.ArrayList<>();
        java.util.List<Attachment> files = new java.util.ArrayList<>();
        for (Attachment attachment : message.attachments) {
            if (attachment.isImage()) {
                images.add(attachment);
            } else {
                files.add(attachment);
            }
        }
        if (!images.isEmpty()) {
            android.widget.HorizontalScrollView scroll = new android.widget.HorizontalScrollView(context);
            scroll.setHorizontalScrollBarEnabled(false);
            scroll.setFillViewport(true);
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.END);
            for (Attachment attachment : images) {
                FrameLayout frame = new FrameLayout(context);
                ImageView image = new ImageView(context);
                image.setScaleType(ImageView.ScaleType.CENTER_CROP);
                image.setBackground(Ui.round(context.getColor(R.color.surface_alt), Ui.dp(context, 12)));
                image.setClipToOutline(true);
                File file = attachment.localFile(context);
                android.graphics.Bitmap bitmap = ImageUtils.thumbnail(file, 360);
                if (bitmap != null) {
                    image.setImageBitmap(bitmap);
                } else {
                    image.setImageResource(R.drawable.ic_image);
                    image.setColorFilter(context.getColor(R.color.text_tertiary));
                }
                frame.addView(image, new FrameLayout.LayoutParams(Ui.dp(context, 72), Ui.dp(context, 72)));
                LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(
                        Ui.dp(context, 72), Ui.dp(context, 72));
                fp.leftMargin = Ui.dp(context, 6);
                row.addView(frame, fp);
            }
            scroll.addView(row, new android.widget.HorizontalScrollView.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            column.addView(scroll, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        for (Attachment attachment : files) {
            LinearLayout chip = new LinearLayout(context);
            chip.setOrientation(LinearLayout.HORIZONTAL);
            chip.setGravity(Gravity.CENTER_VERTICAL);
            chip.setPadding(Ui.dp(context, 10), Ui.dp(context, 7),
                    Ui.dp(context, 11), Ui.dp(context, 7));
            chip.setBackground(Ui.round(context.getColor(R.color.surface_alt), Ui.dp(context, 10),
                    context.getColor(R.color.border), Math.max(1, Ui.dp(context, 0.6f))));
            ImageView icon = new ImageView(context);
            icon.setImageResource(R.drawable.ic_file);
            icon.setColorFilter(context.getColor(R.color.accent));
            chip.addView(icon, new LinearLayout.LayoutParams(Ui.dp(context, 16), Ui.dp(context, 16)));
            LinearLayout texts = new LinearLayout(context);
            texts.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tp.leftMargin = Ui.dp(context, 7);
            chip.addView(texts, tp);
            TextView name = Ui.medium(context, attachment.displayName, 11.5f,
                    context.getColor(R.color.text_primary));
            name.setMaxWidth(Ui.dp(context, 220));
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            texts.addView(name);
            TextView meta = Ui.text(context, ImageUtils.formatSize(attachment.size),
                    9.5f, context.getColor(R.color.text_tertiary), Typeface.NORMAL);
            texts.addView(meta);
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cp.topMargin = Ui.dp(context, 4);
            cp.gravity = Gravity.END;
            column.addView(chip, cp);
        }
    }

    private void renderAssistant(boolean lastAssistant) {
        addHeader();

        if (message.hasReasoning()) {
            addReasoning();
        }

        boolean streaming = message.isStreaming();
        boolean hasContent = message.content != null && !message.content.trim().isEmpty();

        renderedHasContent = hasContent;
        if (hasContent) {
            MarkdownView markdown = new MarkdownView(context);
            markdown.render(message.content, streaming);
            streamingMarkdown = markdown;
            addView(markdown, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        if (streaming && !hasContent && message.status != Message.STATUS_ERROR) {
            renderedWaiting = true;
            addWaitingRow();
        }

        if (message.status == Message.STATUS_ERROR) {
            addErrorCard();
        } else if (message.status == Message.STATUS_STOPPED && !hasContent) {
            addMutedLine("已停止生成", R.drawable.ic_stop);
        } else if (message.status == Message.STATUS_STOPPED && hasContent) {
            addMutedLine("已停止生成", R.drawable.ic_stop);
        } else if (!streaming && !hasContent) {
            addMutedLine("没有返回内容。", 0);
        }

        if (message.hasSources() && (!streaming || hasContent)) {
            addSources();
        }

        if (!streaming && message.hasUsage()) {
            addUsage();
        }

        if (!streaming && (hasContent || message.status == Message.STATUS_ERROR
                || message.status == Message.STATUS_STOPPED)) {
            addActions(lastAssistant);
        } else {
            View bottom = new View(context);
            addView(bottom, new LayoutParams(1, Ui.dp(context, 14)));
        }
    }

    private void addHeader() {
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        LogoView logo = new LogoView(context);
        header.addView(logo, new LinearLayout.LayoutParams(Ui.dp(context, 24), Ui.dp(context, 24)));

        TextView name = Ui.medium(context, "LiteChat", 13f,
                context.getColor(R.color.text_primary));
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        np.leftMargin = Ui.dp(context, 8);
        header.addView(name, np);

        if (message.webSearch) {
            addHeaderBadge(header, "联网");
        }
        if (message.deepThink) {
            addHeaderBadge(header, "深度思考");
        }

        View spacer = new View(context);
        header.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        TextView time = Ui.text(context, Ui.compactTime(message.createdAt), 10.5f,
                context.getColor(R.color.text_tertiary), Typeface.NORMAL);
        header.addView(time);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hp.bottomMargin = Ui.dp(context, 7);
        addView(header, hp);
    }

    private void addHeaderBadge(LinearLayout header, String text) {
        TextView badge = new TextView(context);
        badge.setText(text);
        badge.setTextSize(9.5f);
        badge.setTextColor(context.getColor(R.color.accent));
        badge.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        badge.setIncludeFontPadding(false);
        badge.setPadding(Ui.dp(context, 5), Ui.dp(context, 2),
                Ui.dp(context, 5), Ui.dp(context, 2));
        badge.setBackground(Ui.round(context.getColor(R.color.accent_soft), Ui.dp(context, 4)));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.leftMargin = Ui.dp(context, 5);
        header.addView(badge, bp);
    }

    private void addReasoning() {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(VERTICAL);
        card.setBackground(Ui.round(context.getColor(R.color.surface_alt), Ui.dp(context, 12),
                context.getColor(R.color.border), Math.max(1, Ui.dp(context, 0.6f))));
        card.setClipToOutline(true);

        final LinearLayout header = new LinearLayout(context);
        header.setOrientation(HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(Ui.dp(context, 12), Ui.dp(context, 9),
                Ui.dp(context, 10), Ui.dp(context, 9));
        header.setClickable(true);
        header.setFocusable(true);
        Ui.rippleOverlay(header, Ui.dp(context, 12), Ui.withAlpha(context.getColor(R.color.accent), 0.10f));

        ImageView spark = new ImageView(context);
        spark.setImageResource(R.drawable.ic_spark);
        spark.setColorFilter(context.getColor(R.color.accent));
        header.addView(spark, new LinearLayout.LayoutParams(Ui.dp(context, 13), Ui.dp(context, 13)));

        boolean thinking = message.isStreaming() && TextUtils.isEmpty(message.content);
        String label;
        if (thinking) {
            label = message.webSearch ? "正在深度思考并搜索…" : "正在深度思考…";
        } else {
            label = "已深度思考";
            if (message.reasoningMs > 0) {
                long seconds = Math.max(1, Math.round(message.reasoningMs / 1000.0));
                label += " · " + seconds + " 秒";
            }
        }
        TextView labelView = Ui.medium(context, label, 12.5f,
                context.getColor(R.color.text_secondary));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = Ui.dp(context, 7);
        header.addView(labelView, lp);

        View spacer = new View(context);
        header.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        final ImageView chevron = new ImageView(context);
        reasoningChevron = chevron;
        chevron.setImageResource(reasoningExpanded ? R.drawable.ic_chevron_down : R.drawable.ic_chevron_right);
        chevron.setColorFilter(context.getColor(R.color.text_tertiary));
        header.addView(chevron, new LinearLayout.LayoutParams(Ui.dp(context, 15), Ui.dp(context, 15)));
        card.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        reasoningBody = new LinearLayout(context);
        reasoningBody.setOrientation(VERTICAL);
        reasoningBody.setPadding(Ui.dp(context, 12), 0, Ui.dp(context, 12), Ui.dp(context, 11));
        TextView body = new TextView(context);
        body.setText(MarkdownRenderer.inline(context, message.reasoning.trim()));
        reasoningTextView = body;
        renderedHasReasoning = true;
        body.setTextSize(13.2f);
        body.setTextColor(context.getColor(R.color.text_secondary));
        body.setIncludeFontPadding(false);
        body.setLineSpacing(Ui.dp(context, 5), 1f);
        body.setTextIsSelectable(true);
        body.setMovementMethod(android.text.method.LinkMovementMethod.getInstance());
        reasoningBody.addView(body, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (thinking) {
            View cursor = new View(context);
            cursor.setBackground(Ui.round(context.getColor(R.color.accent), Ui.dp(context, 2)));
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                    Ui.dp(context, 7), Ui.dp(context, 14));
            cp.topMargin = Ui.dp(context, 5);
            reasoningBody.addView(cursor, cp);
        }
        reasoningBody.setVisibility(reasoningExpanded ? VISIBLE : GONE);
        card.addView(reasoningBody, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        header.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                reasoningExpanded = !reasoningExpanded;
                reasoningBody.setVisibility(reasoningExpanded ? VISIBLE : GONE);
                chevron.setImageResource(reasoningExpanded
                        ? R.drawable.ic_chevron_down : R.drawable.ic_chevron_right);
            }
        });

        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardParams.bottomMargin = Ui.dp(context, 11);
        addView(card, cardParams);
    }

    private void addWaitingRow() {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Ui.dp(context, 2), 0, Ui.dp(context, 2));
        String label;
        if (message.webSearch) {
            label = message.searchStatus == null || message.searchStatus.isEmpty()
                    ? "正在联网搜索" : message.searchStatus;
        } else if (message.deepThink) {
            label = message.hasReasoning() ? "正在生成回答" : "正在深度思考";
        } else {
            label = "正在思考";
        }
        if (message.webSearch) {
            ImageView globe = new ImageView(context);
            globe.setImageResource(R.drawable.ic_globe);
            globe.setColorFilter(context.getColor(R.color.accent));
            LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(
                    Ui.dp(context, 14), Ui.dp(context, 14));
            gp.rightMargin = Ui.dp(context, 6);
            row.addView(globe, gp);
        }
        TextView tv = Ui.text(context, label, 13.5f,
                context.getColor(R.color.text_secondary), Typeface.NORMAL);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tv.setMaxWidth((int) (context.getResources().getDisplayMetrics().widthPixels * 0.68f));
        row.addView(tv);
        TypingDotsView dots = new TypingDotsView(context);
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(Ui.dp(context, 34), Ui.dp(context, 18));
        dp.leftMargin = Ui.dp(context, 6);
        row.addView(dots, dp);
        waitingTextView = tv;
        addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    /**
     * Fast path used while a response is streaming. It updates existing text/content views
     * instead of tearing down and recreating the whole bubble on every SSE delta.
     *
     * @return false when the structure changed and a full render is required.
     */
    public boolean updateStreaming() {
        if (!message.isStreaming() || message.status != Message.STATUS_STREAMING
                || message.hasSources()) {
            return false;
        }
        boolean hasContent = message.content != null && !message.content.trim().isEmpty();
        boolean hasReasoning = message.hasReasoning();
        boolean waiting = !hasContent && message.status != Message.STATUS_ERROR;
        if (hasContent != renderedHasContent || hasReasoning != renderedHasReasoning
                || waiting != renderedWaiting) {
            return false;
        }
        if (hasReasoning) {
            if (reasoningTextView == null) {
                return false;
            }
            reasoningTextView.setText(MarkdownRenderer.inline(context, message.reasoning.trim()));
        }
        if (waiting) {
            if (waitingTextView == null) {
                return false;
            }
            waitingTextView.setText(waitingLabel());
        }
        if (hasContent) {
            if (streamingMarkdown == null) {
                return false;
            }
            String content = message.content == null ? "" : message.content;
            if (!content.equals(renderedContent)) {
                streamingMarkdown.render(content, true);
                renderedContent = content;
            }
        }
        return true;
    }

    private String waitingLabel() {
        if (message.webSearch) {
            return message.searchStatus == null || message.searchStatus.isEmpty()
                    ? "正在联网搜索" : message.searchStatus;
        }
        if (message.deepThink) {
            return message.hasReasoning() ? "正在生成回答" : "正在深度思考";
        }
        return "正在思考";
    }

    private void addErrorCard() {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(HORIZONTAL);
        card.setGravity(Gravity.TOP);
        card.setPadding(Ui.dp(context, 11), Ui.dp(context, 10),
                Ui.dp(context, 11), Ui.dp(context, 10));
        card.setBackground(Ui.round(context.getColor(R.color.danger_soft), Ui.dp(context, 11),
                Ui.withAlpha(context.getColor(R.color.danger), 0.24f),
                Math.max(1, Ui.dp(context, 0.7f))));

        ImageView icon = new ImageView(context);
        icon.setImageResource(R.drawable.ic_warning);
        icon.setColorFilter(context.getColor(R.color.danger));
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(Ui.dp(context, 15), Ui.dp(context, 15));
        ip.topMargin = Ui.dp(context, 1);
        card.addView(icon, ip);

        String text = message.error == null || message.error.trim().isEmpty()
                ? "请求失败，请稍后重试。" : message.error.trim();
        TextView tv = Ui.label(context, text, 13f, context.getColor(R.color.danger));
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tp.leftMargin = Ui.dp(context, 8);
        card.addView(tv, tp);

        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cp.topMargin = Ui.dp(context, 8);
        cp.bottomMargin = Ui.dp(context, 3);
        addView(card, cp);
    }

    private void addMutedLine(String text, int iconRes) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Ui.dp(context, 3), 0, Ui.dp(context, 1));
        if (iconRes != 0) {
            ImageView icon = new ImageView(context);
            icon.setImageResource(iconRes);
            icon.setColorFilter(context.getColor(R.color.text_tertiary));
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(Ui.dp(context, 12), Ui.dp(context, 12));
            ip.rightMargin = Ui.dp(context, 5);
            row.addView(icon, ip);
        }
        TextView tv = Ui.text(context, text, 12f,
                context.getColor(R.color.text_tertiary), Typeface.NORMAL);
        row.addView(tv);
        addView(row);
    }

    private void addUsage() {
        int prompt = Math.max(0, message.promptTokens);
        int completion = Math.max(0, message.completionTokens);
        int cached = Math.max(0, message.cachedTokens);
        int total = message.effectiveTotalTokens();
        if (total <= 0) {
            return;
        }

        LinearLayout row = new LinearLayout(context);
        row.setOrientation(HORIZONTAL);
        row.setGravity(Gravity.TOP);
        row.setPadding(0, Ui.dp(context, 4), 0, 0);
        ImageView icon = new ImageView(context);
        icon.setImageResource(R.drawable.ic_usage);
        icon.setColorFilter(context.getColor(R.color.text_tertiary));
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(
                Ui.dp(context, 12), Ui.dp(context, 12));
        ip.topMargin = Ui.dp(context, 2);
        row.addView(icon, ip);

        String text = "用量 · 合计 " + formatTokens(total) + " tokens";
        if (prompt > 0 || completion > 0) {
            text += "\n输入 " + formatTokens(prompt) + " · 输出 " + formatTokens(completion);
            if (cached > 0) {
                text += " · 缓存命中 " + formatTokens(cached);
            }
        }
        double cny = Pricing.estimateCny(message);
        if (cny > 0) {
            text += "\n估算 " + Pricing.formatCny(cny)
                    + " · " + Pricing.rateLabel(message.createdAt, message.model);
        }
        TextView info = Ui.text(context, text, 10.5f,
                context.getColor(R.color.text_tertiary), Typeface.NORMAL);
        info.setLineSpacing(Ui.dp(context, 2), 1f);
        info.setIncludeFontPadding(false);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tp.leftMargin = Ui.dp(context, 5);
        row.addView(info, tp);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rp.topMargin = Ui.dp(context, 2);
        rp.bottomMargin = Ui.dp(context, 4);
        addView(row, rp);
    }

    private String formatTokens(long value) {
        return NumberFormat.getIntegerInstance(Locale.CHINA).format(value);
    }

    private void addSources() {
        LinearLayout heading = new LinearLayout(context);
        heading.setOrientation(HORIZONTAL);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        ImageView globe = new ImageView(context);
        globe.setImageResource(R.drawable.ic_globe);
        globe.setColorFilter(context.getColor(R.color.accent));
        heading.addView(globe, new LinearLayout.LayoutParams(Ui.dp(context, 12), Ui.dp(context, 12)));
        TextView title = Ui.medium(context,
                "参考来源 · " + message.sources.size(), 11f,
                context.getColor(R.color.text_secondary));
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tp.leftMargin = Ui.dp(context, 5);
        heading.addView(title, tp);
        View spacer = new View(context);
        heading.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
        final ImageView chevron = new ImageView(context);
        chevron.setImageResource(sourcesExpanded
                ? R.drawable.ic_chevron_down : R.drawable.ic_chevron_right);
        chevron.setColorFilter(context.getColor(R.color.text_tertiary));
        heading.addView(chevron, new LinearLayout.LayoutParams(Ui.dp(context, 14),
                Ui.dp(context, 14)));
        heading.setClickable(true);
        heading.setFocusable(true);
        Ui.rippleOverlay(heading, Ui.dp(context, 7),
                Ui.withAlpha(context.getColor(R.color.text_secondary), 0.08f));
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hp.topMargin = Ui.dp(context, 7);
        hp.bottomMargin = Ui.dp(context, 6);
        addView(heading, hp);

        final LinearLayout card = new LinearLayout(context);
        card.setVisibility(sourcesExpanded ? VISIBLE : GONE);
        heading.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                sourcesExpanded = !sourcesExpanded;
                card.setVisibility(sourcesExpanded ? VISIBLE : GONE);
                chevron.setImageResource(sourcesExpanded
                        ? R.drawable.ic_chevron_down : R.drawable.ic_chevron_right);
            }
        });
        card.setOrientation(VERTICAL);
        card.setBackground(Ui.round(context.getColor(R.color.surface), Ui.dp(context, 12),
                context.getColor(R.color.border), Math.max(1, Ui.dp(context, 0.7f))));
        card.setClipToOutline(true);

        int limit = Math.min(message.sources.size(), 10);
        for (int i = 0; i < limit; i++) {
            final Message.Source source = message.sources.get(i);
            if (i > 0) {
                View divider = new View(context);
                divider.setBackgroundColor(context.getColor(R.color.border));
                LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(context, 0.5f)));
                dp.leftMargin = Ui.dp(context, 41);
                card.addView(divider, dp);
            }

            LinearLayout row = new LinearLayout(context);
            row.setOrientation(HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(context, 10), Ui.dp(context, 9),
                    Ui.dp(context, 9), Ui.dp(context, 9));
            row.setClickable(true);
            row.setFocusable(true);
            Ui.rippleOverlay(row, 0, Ui.withAlpha(context.getColor(R.color.text_secondary), 0.08f));
            row.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    openSource(source.url);
                }
            });

            TextView number = new TextView(context);
            number.setText(String.valueOf(i + 1));
            number.setTextSize(10f);
            number.setTextColor(context.getColor(R.color.accent));
            number.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            number.setGravity(Gravity.CENTER);
            number.setIncludeFontPadding(false);
            number.setBackground(Ui.round(context.getColor(R.color.accent_soft), Ui.dp(context, 9)));
            row.addView(number, new LinearLayout.LayoutParams(Ui.dp(context, 19), Ui.dp(context, 19)));

            LinearLayout texts = new LinearLayout(context);
            texts.setOrientation(VERTICAL);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tlp.leftMargin = Ui.dp(context, 9);
            row.addView(texts, tlp);

            String host = hostOf(source.url);
            String displayTitle = source.title == null ? "" : source.title.trim();
            if (displayTitle.isEmpty() || displayTitle.equals(source.url)) {
                displayTitle = host.isEmpty() ? source.url : host;
            }
            TextView sourceTitle = Ui.medium(context, displayTitle, 12f,
                    context.getColor(R.color.text_primary));
            sourceTitle.setMaxLines(2);
            sourceTitle.setEllipsize(TextUtils.TruncateAt.END);
            sourceTitle.setLineSpacing(Ui.dp(context, 2), 1f);
            texts.addView(sourceTitle);

            String site = source.siteName == null ? "" : source.siteName.trim();
            if (!site.isEmpty() && !host.isEmpty() && !site.equals(host)) {
                site = site + " · " + host;
            } else if (site.isEmpty()) {
                site = host;
            }
            TextView meta = Ui.text(context, site, 10f,
                    context.getColor(R.color.text_tertiary), Typeface.NORMAL);
            meta.setSingleLine(true);
            meta.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            mp.topMargin = Ui.dp(context, 2);
            texts.addView(meta, mp);

            ImageView arrow = new ImageView(context);
            arrow.setImageResource(R.drawable.ic_chevron_right);
            arrow.setColorFilter(context.getColor(R.color.text_tertiary));
            LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(
                    Ui.dp(context, 13), Ui.dp(context, 13));
            ap.leftMargin = Ui.dp(context, 6);
            row.addView(arrow, ap);
            row.setContentDescription("打开来源：" + displayTitle);

            card.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        if (message.sources.size() > limit) {
            TextView more = Ui.text(context,
                    "另有 " + (message.sources.size() - limit) + " 条来源未显示",
                    10f, context.getColor(R.color.text_tertiary), Typeface.NORMAL);
            more.setPadding(Ui.dp(context, 10), Ui.dp(context, 6),
                    Ui.dp(context, 10), Ui.dp(context, 8));
            card.addView(more);
        }

        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cp.bottomMargin = Ui.dp(context, 12);
        addView(card, cp);
    }

    private String hostOf(String url) {
        if (url == null) {
            return "";
        }
        try {
            Uri uri = Uri.parse(url);
            String host = uri.getHost();
            if (host == null) {
                return "";
            }
            return host.startsWith("www.") ? host.substring(4) : host;
        } catch (Exception e) {
            return "";
        }
    }

    private void openSource(String url) {
        if (url == null || !(url.startsWith("https://") || url.startsWith("http://"))) {
            Ui.toast(context, "来源链接不可用");
            return;
        }
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        } catch (Exception e) {
            Ui.toast(context, "无法打开来源链接");
        }
    }

    private void addActions(boolean lastAssistant) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Ui.dp(context, 2), 0, 0);

        if (message.content != null && !message.content.trim().isEmpty()) {
            row.addView(actionButton(R.drawable.ic_copy, "复制", new OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (listener != null) {
                        listener.onCopy(message);
                    }
                }
            }));
        }
        if (lastAssistant && !message.isStreaming()) {
            if (message.status == Message.STATUS_ERROR) {
                row.addView(actionButton(R.drawable.ic_refresh, "重试", new OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (listener != null) {
                            listener.onRetry(message);
                        }
                    }
                }));
            } else if (message.status == Message.STATUS_STOPPED
                    || (message.content != null && !message.content.trim().isEmpty())) {
                row.addView(actionButton(R.drawable.ic_refresh, "重新生成", new OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (listener != null) {
                            listener.onRegenerate(message);
                        }
                    }
                }));
            }
        }

        View spacer = new View(context);
        row.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(context, 34));
        rp.topMargin = Ui.dp(context, 2);
        rp.bottomMargin = Ui.dp(context, 17);
        addView(row, rp);
    }

    private LinearLayout actionButton(int iconRes, String label, OnClickListener click) {
        LinearLayout button = new LinearLayout(context);
        button.setOrientation(HORIZONTAL);
        button.setGravity(Gravity.CENTER_VERTICAL);
        button.setPadding(Ui.dp(context, 8), Ui.dp(context, 5),
                Ui.dp(context, 8), Ui.dp(context, 5));
        Ui.clickableRound(button, Color.TRANSPARENT, Ui.dp(context, 8),
                Ui.withAlpha(context.getColor(R.color.text_secondary), 0.10f));
        button.setMinimumHeight(Ui.dp(context, 30));
        button.setOnClickListener(click);
        button.setContentDescription(label);

        ImageView icon = new ImageView(context);
        icon.setImageResource(iconRes);
        icon.setColorFilter(context.getColor(R.color.text_tertiary));
        button.addView(icon, new LinearLayout.LayoutParams(Ui.dp(context, 13), Ui.dp(context, 13)));

        TextView tv = new TextView(context);
        tv.setText(label);
        tv.setTextSize(11.5f);
        tv.setTextColor(context.getColor(R.color.text_tertiary));
        tv.setIncludeFontPadding(false);
        tv.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = Ui.dp(context, 4);
        button.addView(tv, lp);

        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.rightMargin = Ui.dp(context, 3);
        button.setLayoutParams(p);
        return button;
    }
}
