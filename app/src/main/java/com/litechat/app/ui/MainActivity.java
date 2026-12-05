package com.litechat.app.ui;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ClipData;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.os.Build;
import android.provider.OpenableColumns;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import com.litechat.app.R;
import com.litechat.app.data.Attachment;
import com.litechat.app.data.ChatStore;
import com.litechat.app.data.Conversation;
import com.litechat.app.data.Message;
import com.litechat.app.data.Prefs;
import com.litechat.app.net.DeepSeekClient;
import com.litechat.app.util.ImageUtils;
import com.litechat.app.util.Pricing;
import com.litechat.app.util.Ui;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Single-activity, dependency-free DeepSeek chat client.
 * Designed to feel close to the official mobile chat while staying small and transparent.
 */
public class MainActivity extends android.app.Activity implements MessageBubbleView.Listener {
    private static final String VERSION = "1.5.0";
    private static final int REQ_PICK_IMAGES = 4101;
    private static final int REQ_PICK_FILES = 4102;
    private static final int REQ_EXPORT_MD = 4201;
    private static final int MAX_ATTACHMENTS = 6;
    private static final String API_KEY_URL = "https://platform.deepseek.com/api_keys";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final DeepSeekClient client = new DeepSeekClient();
    private final ExecutorService fileExecutor = Executors.newSingleThreadExecutor();
    private final List<Attachment> pendingAttachments = new ArrayList<>();
    private final List<DeepSeekClient.Call> uploadCalls = new ArrayList<>();
    private boolean uploading;
    private boolean preparingAttachments;
    private int uploadGeneration;

    private Prefs prefs;
    private ChatStore store;
    private Conversation conversation;
    private boolean deepThink;
    private boolean webSearch;
    private boolean autoFollow;
    private boolean streaming;
    private boolean autoScroll = true;
    private boolean userTouchingChat;
    private boolean uiUpdateScheduled;
    private boolean drawerOpen;
    private boolean settingsOpen;
    private boolean settingsOnboarding;
    private boolean testingConnection;
    private int settingsGeneration;
    private String pendingPrompt;
    private String pendingExportMarkdown;
    private DeepSeekClient.Call currentCall;
    private Message streamMessage;
    private MessageBubbleView streamBubble;
    private long streamStartedAt;
    private long reasoningStartedAt;

    private FrameLayout root;
    private LinearLayout contentRoot;
    private FrameLayout topBar;
    private FrameLayout chatHost;
    private ScrollView chatScroll;
    private ScrollView welcomeScroll;
    private LinearLayout messages;
    private LinearLayout welcomeContent;
    private LinearLayout apiBanner;
    private View scrollFab;
    private LinearLayout bottomArea;
    private LinearLayout composerCard;
    private EditText input;
    private ImageButton sendBtn;
    private ImageButton attachBtn;
    private HorizontalScrollView pendingScroll;
    private LinearLayout pendingBar;
    private LinearLayout uploadStatusRow;
    private TextView uploadStatusText;
    private ProgressBar uploadProgress;
    private LinearLayout thinkingChip;
    private ImageView thinkingIcon;
    private TextView thinkingLabel;
    private LinearLayout searchChip;
    private ImageView searchIcon;
    private TextView searchLabel;
    private LinearLayout drawer;
    private LinearLayout drawerList;
    private View drawerScrim;

    private FrameLayout settingsOverlay;
    private View settingsScrim;
    private LinearLayout settingsSheet;
    private LinearLayout settingsFooter;
    private ScrollView settingsScroll;
    private EditText keyField;
    private EditText baseField;
    private EditText promptField;
    private ImageButton keyEye;
    private TextView testResult;
    private TextView testButton;
    private TextView settingsTitle;

    private float swipeStartX;
    private float swipeStartY;
    private boolean swipeCandidate;
    private EditText limitTokensField;
    private EditText limitCnyField;
    private CheckBox limitWeeklyBox;

    private int insetTop;
    private int barsBottom;
    private int imeBottom;
    private int bottomInset;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);
        store = new ChatStore(this);
        store.load();
        deepThink = prefs.deepThink();
        webSearch = prefs.webSearch();
        autoFollow = prefs.autoFollow();
        setupWindow();
        buildUi();
        bindInitialState();
        if (!prefs.onboarded() && prefs.apiKey().isEmpty()) {
            root.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (!isFinishing() && settingsOverlay == null) {
                        showSettings(true);
                    }
                }
            }, 550);
        }
    }

    // --------------------------------------------------------------------- window

    private void setupWindow() {
        Window window = getWindow();
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 29) {
            window.setStatusBarContrastEnforced(false);
            window.setNavigationBarContrastEnforced(false);
        }
        boolean dark = Ui.isDark(this);
        // getDecorView() must run before getInsetsController() on some Android 16 builds;
        // PhoneWindow otherwise throws an NPE because the decor view is still null.
        View decor = window.getDecorView();
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false);
            WindowInsetsController controller = decor.getWindowInsetsController();
            if (controller != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(dark ? 0 : mask, mask);
            }
        } else {
            int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            if (!dark) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                if (Build.VERSION.SDK_INT >= 27) {
                    flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                }
            }
            decor.setSystemUiVisibility(flags);
            if (Build.VERSION.SDK_INT == 26) {
                window.setNavigationBarColor(0xFF111318);
            }
        }
    }

    private void bindInitialState() {
        String id = store.currentId();
        Conversation c = id == null ? null : store.find(id);
        if (c != null && !c.isEmpty()) {
            openConversation(c, false);
        } else {
            showWelcome();
        }
    }

    // --------------------------------------------------------------------- UI scaffold

    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(col(R.color.bg));
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        contentRoot = new LinearLayout(this);
        contentRoot.setOrientation(LinearLayout.VERTICAL);
        contentRoot.setBackgroundColor(col(R.color.bg));
        root.addView(contentRoot, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        buildTopBar();
        contentRoot.addView(topBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(57)));

        chatHost = new FrameLayout(this);
        contentRoot.addView(chatHost, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        buildWelcome();
        buildChatScroll();
        buildScrollFab();
        buildComposer();

        buildDrawer();

        setContentView(root);
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                applyInsets(insets);
                return insets;
            }
        });
        root.requestApplyInsets();
    }

    private void buildTopBar() {
        topBar = new FrameLayout(this);
        topBar.setBackgroundColor(col(R.color.bg));

        ImageButton menu = Ui.iconButton(this, R.drawable.ic_menu, col(R.color.text_primary), "打开菜单");
        menu.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openDrawer();
            }
        });
        FrameLayout.LayoutParams mp = new FrameLayout.LayoutParams(dp(44), dp(44));
        mp.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
        mp.leftMargin = dp(7);
        topBar.addView(menu, mp);

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        LogoView logo = new LogoView(this);
        titleRow.addView(logo, new LinearLayout.LayoutParams(dp(25), dp(25)));
        TextView title = Ui.medium(this, "LiteChat", 18f, col(R.color.text_primary));
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tp.leftMargin = dp(8);
        titleRow.addView(title, tp);

        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.gravity = Gravity.CENTER;
        topBar.addView(titleRow, tlp);

        ImageButton newChat = Ui.iconButton(this, R.drawable.ic_add, col(R.color.text_primary), "新建对话");
        newChat.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                newChat();
            }
        });
        FrameLayout.LayoutParams np = new FrameLayout.LayoutParams(dp(44), dp(44));
        np.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
        np.rightMargin = dp(7);
        topBar.addView(newChat, np);

        ImageButton search = Ui.iconButton(this, R.drawable.ic_search,
                col(R.color.text_primary), "搜索对话");
        search.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showSearchDialog();
            }
        });
        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(dp(40), dp(40));
        sp.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
        sp.rightMargin = dp(50);
        topBar.addView(search, sp);
    }

    private void buildWelcome() {
        welcomeScroll = new ScrollView(this);
        welcomeScroll.setFillViewport(true);
        welcomeScroll.setVerticalScrollBarEnabled(false);
        welcomeScroll.setOverScrollMode(View.OVER_SCROLL_ALWAYS);
        welcomeScroll.setBackgroundColor(col(R.color.bg));

        welcomeContent = new LinearLayout(this);
        welcomeContent.setOrientation(LinearLayout.VERTICAL);
        welcomeContent.setGravity(Gravity.CENTER_HORIZONTAL);
        welcomeContent.setPadding(dp(24), dp(10), dp(24), dp(24));
        welcomeScroll.addView(welcomeContent, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        chatHost.addView(welcomeScroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        View topFlex = new View(this);
        welcomeContent.addView(topFlex, new LinearLayout.LayoutParams(
                1, 0, 0.8f));
        LogoView logo = new LogoView(this);
        welcomeContent.addView(logo, new LinearLayout.LayoutParams(dp(66), dp(66)));

        SpannableStringBuilder greeting = new SpannableStringBuilder("你好，我是 LiteChat");
        ForegroundColorSpan accentSpan = new ForegroundColorSpan(col(R.color.accent));
        greeting.setSpan(accentSpan, 5, greeting.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        TextView title = Ui.medium(this, greeting, 25f, col(R.color.text_primary));
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tp.topMargin = dp(19);
        welcomeContent.addView(title, tp);

        TextView subtitle = Ui.label(this,
                "写作、编程、分析问题，也可以联网搜索。", 14f, col(R.color.text_secondary));
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setLineSpacing(dp(4), 1f);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.topMargin = dp(8);
        welcomeContent.addView(subtitle, sp);

        buildApiBanner();
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.topMargin = dp(20);
        welcomeContent.addView(apiBanner, bp);
        refreshApiBanner();

        TextView tryLabel = Ui.medium(this, "试试这些", 11.5f, col(R.color.text_tertiary));
        tryLabel.setLetterSpacing(0.04f);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(24);
        tlp.bottomMargin = dp(9);
        welcomeContent.addView(tryLabel, tlp);

        addSuggestion(R.drawable.ic_edit, "写一封辞职信", "得体、真诚、不卑不亢",
                "帮我写一封简洁真诚的辞职信，语气得体，感谢团队的培养，并说明会在离职前完成交接。");
        addSuggestion(R.drawable.ic_spark, "解释量子纠缠", "用生活化的类比讲清楚",
                "用通俗易懂的方式解释量子纠缠，并举一个生活中的类比，避免公式。");
        addSuggestion(R.drawable.ic_code, "写一个 Python 爬虫", "抓取标题并保存 CSV",
                "用 Python 写一个简单的网页爬虫，抓取网页标题并保存为 CSV，附上逐行说明和运行方法。");
        addSuggestion(R.drawable.ic_map, "规划周末旅行", "杭州 · 两天 · 1500 元",
                "帮我规划一个周末去杭州的两天行程，预算 1500 元以内，喜欢自然风光和本地美食，请给出时间表。");

        TextView footer = Ui.text(this, "由 DeepSeek API 提供支持 · AI 生成内容仅供参考",
                10.5f, col(R.color.text_tertiary), Typeface.NORMAL);
        footer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fp.topMargin = dp(18);
        welcomeContent.addView(footer, fp);
        View bottomFlex = new View(this);
        welcomeContent.addView(bottomFlex, new LinearLayout.LayoutParams(
                1, 0, 1.2f));

        welcomeScroll.setVisibility(View.VISIBLE);
    }

    private void buildApiBanner() {
        apiBanner = new LinearLayout(this);
        apiBanner.setOrientation(LinearLayout.HORIZONTAL);
        apiBanner.setGravity(Gravity.CENTER_VERTICAL);
        apiBanner.setPadding(dp(13), dp(11), dp(11), dp(11));
        Ui.clickableRound(apiBanner, col(R.color.accent_soft), dp(14),
                Ui.withAlpha(col(R.color.accent), 0.10f));

        ImageView key = new ImageView(this);
        key.setImageResource(R.drawable.ic_key);
        key.setColorFilter(col(R.color.accent));
        apiBanner.addView(key, new LinearLayout.LayoutParams(dp(19), dp(19)));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tp.leftMargin = dp(10);
        apiBanner.addView(texts, tp);
        texts.addView(Ui.medium(this, "尚未配置 API Key", 13f, col(R.color.accent)));
        TextView hint = Ui.text(this, "连接 DeepSeek API 后即可开始对话", 11.5f,
                col(R.color.text_secondary), Typeface.NORMAL);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hp.topMargin = dp(2);
        texts.addView(hint, hp);

        ImageView chevron = new ImageView(this);
        chevron.setImageResource(R.drawable.ic_chevron_right);
        chevron.setColorFilter(col(R.color.accent));
        apiBanner.addView(chevron, new LinearLayout.LayoutParams(dp(16), dp(16)));

        apiBanner.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showSettings(true);
            }
        });
    }

    private void addSuggestion(int iconRes, String title, String subtitle, final String prompt) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(11), dp(10), dp(10), dp(10));
        GradientDrawableFactory.background(card, col(R.color.surface), col(R.color.border), dp(14));
        Ui.rippleOverlay(card, dp(14), Ui.withAlpha(col(R.color.text_secondary), 0.08f));
        card.setClickable(true);
        card.setFocusable(true);

        LinearLayout iconBox = new LinearLayout(this);
        iconBox.setGravity(Gravity.CENTER);
        iconBox.setBackground(Ui.round(col(R.color.accent_soft), dp(9)));
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        icon.setColorFilter(col(R.color.accent));
        iconBox.addView(icon, new LinearLayout.LayoutParams(dp(16), dp(16)));
        card.addView(iconBox, new LinearLayout.LayoutParams(dp(30), dp(30)));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tp.leftMargin = dp(11);
        card.addView(texts, tp);
        texts.addView(Ui.medium(this, title, 13.5f, col(R.color.text_primary)));
        TextView sub = Ui.text(this, subtitle, 10.5f, col(R.color.text_tertiary), Typeface.NORMAL);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.topMargin = dp(2);
        texts.addView(sub, sp);

        ImageView arrow = new ImageView(this);
        arrow.setImageResource(R.drawable.ic_chevron_right);
        arrow.setColorFilter(col(R.color.text_tertiary));
        card.addView(arrow, new LinearLayout.LayoutParams(dp(14), dp(14)));

        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (streaming) {
                    return;
                }
                if (prefs.apiKey().isEmpty()) {
                    pendingPrompt = prompt;
                    showSettings(true);
                } else {
                    sendPrompt(prompt);
                }
            }
        });

        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cp.bottomMargin = dp(8);
        welcomeContent.addView(card, cp);
    }

    private void refreshApiBanner() {
        if (apiBanner == null) {
            return;
        }
        apiBanner.setVisibility(prefs != null && !prefs.apiKey().isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void buildChatScroll() {
        chatScroll = new ChatScrollView(this);
        ((ChatScrollView) chatScroll).setOnUserTouchListener(new ChatScrollView.OnUserTouchListener() {
            @Override
            public void onUserTouch(boolean touching) {
                userTouchingChat = touching;
                if (!touching) {
                    updateScrollState();
                }
            }
        });
        chatScroll.setFillViewport(false);
        chatScroll.setClipToPadding(false);
        chatScroll.setVerticalScrollBarEnabled(false);
        chatScroll.setOverScrollMode(View.OVER_SCROLL_ALWAYS);
        chatScroll.setBackgroundColor(col(R.color.bg));

        messages = new LinearLayout(this);
        messages.setOrientation(LinearLayout.VERTICAL);
        messages.setPadding(dp(16), dp(12), dp(16), dp(6));
        chatScroll.addView(messages, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        chatScroll.setOnScrollChangeListener(new View.OnScrollChangeListener() {
            @Override
            public void onScrollChange(View v, int scrollX, int scrollY, int oldX, int oldY) {
                updateScrollState();
            }
        });

        chatHost.addView(chatScroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        chatScroll.setVisibility(View.GONE);
    }

    private void buildScrollFab() {
        scrollFab = new ImageButton(this);
        ((ImageButton) scrollFab).setImageResource(R.drawable.ic_chevron_down);
        ((ImageButton) scrollFab).setColorFilter(col(R.color.text_secondary));
        ((ImageButton) scrollFab).setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        ((ImageButton) scrollFab).setPadding(dp(10), dp(10), dp(10), dp(10));
        ((ImageButton) scrollFab).setContentDescription("回到底部");
        Ui.clickableRound(scrollFab, col(R.color.surface), dp(20),
                col(R.color.border), Math.max(1, dp(0.8f)),
                Ui.withAlpha(col(R.color.text_secondary), 0.10f));
        scrollFab.setElevation(dp(5));
        scrollFab.setVisibility(View.GONE);
        scrollFab.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                autoScroll = true;
                scrollToBottom(true);
            }
        });
        FrameLayout.LayoutParams fp = new FrameLayout.LayoutParams(dp(40), dp(40));
        fp.gravity = Gravity.END | Gravity.BOTTOM;
        fp.rightMargin = dp(15);
        fp.bottomMargin = dp(12);
        chatHost.addView(scrollFab, fp);
    }

    private void buildComposer() {
        bottomArea = new LinearLayout(this);
        bottomArea.setOrientation(LinearLayout.VERTICAL);
        bottomArea.setBackgroundColor(col(R.color.bg));
        bottomArea.setPadding(dp(12), dp(8), dp(12), dp(5));
        contentRoot.addView(bottomArea, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        composerCard = new LinearLayout(this);
        composerCard.setOrientation(LinearLayout.VERTICAL);
        composerCard.setPadding(dp(7), dp(4), dp(7), dp(7));
        GradientDrawableFactory.background(composerCard, col(R.color.surface),
                col(R.color.border), dp(24));
        composerCard.setElevation(dp(3));
        bottomArea.addView(composerCard, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        pendingScroll = new HorizontalScrollView(this);
        pendingScroll.setHorizontalScrollBarEnabled(false);
        pendingScroll.setFillViewport(false);
        pendingScroll.setVisibility(View.GONE);
        pendingBar = new LinearLayout(this);
        pendingBar.setOrientation(LinearLayout.HORIZONTAL);
        pendingBar.setGravity(Gravity.CENTER_VERTICAL);
        pendingBar.setPadding(dp(3), dp(3), dp(3), dp(1));
        pendingScroll.addView(pendingBar, new HorizontalScrollView.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        composerCard.addView(pendingScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        uploadStatusRow = new LinearLayout(this);
        uploadStatusRow.setOrientation(LinearLayout.HORIZONTAL);
        uploadStatusRow.setGravity(Gravity.CENTER_VERTICAL);
        uploadStatusRow.setPadding(dp(10), dp(4), dp(10), dp(2));
        uploadStatusRow.setVisibility(View.GONE);
        uploadProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleSmall);
        uploadProgress.setIndeterminate(true);
        uploadStatusRow.addView(uploadProgress, new LinearLayout.LayoutParams(dp(14), dp(14)));
        uploadStatusText = Ui.text(this, "", 11f, col(R.color.text_secondary), Typeface.NORMAL);
        LinearLayout.LayoutParams usp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        usp.leftMargin = dp(7);
        uploadStatusRow.addView(uploadStatusText, usp);
        composerCard.addView(uploadStatusRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        input = new EditText(this);
        input.setHint("给 LiteChat 发送消息");
        input.setHintTextColor(col(R.color.text_tertiary));
        input.setTextColor(col(R.color.text_primary));
        input.setTextSize(16f);
        input.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        input.setBackground(null);
        input.setPadding(dp(10), dp(9), dp(10), dp(8));
        input.setMinHeight(dp(44));
        input.setMaxHeight(dp(132));
        input.setGravity(Gravity.TOP | Gravity.START);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setImeOptions(EditorInfo.IME_ACTION_NONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        input.setVerticalScrollBarEnabled(true);
        input.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                updateComposerState();
            }
        });
        composerCard.addView(input, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(40));
        rp.topMargin = dp(2);
        composerCard.addView(row, rp);

        attachBtn = Ui.iconButton(this, R.drawable.ic_attach,
                col(R.color.text_secondary), "添加图片或文件");
        attachBtn.setPadding(dp(8), dp(8), dp(8), dp(8));
        attachBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAttachDialog();
            }
        });
        LinearLayout.LayoutParams attachParams = new LinearLayout.LayoutParams(dp(34), dp(32));
        attachParams.rightMargin = dp(4);
        row.addView(attachBtn, attachParams);

        thinkingChip = new LinearLayout(this);
        thinkingChip.setOrientation(LinearLayout.HORIZONTAL);
        thinkingChip.setGravity(Gravity.CENTER_VERTICAL);
        thinkingChip.setPadding(dp(10), dp(6), dp(11), dp(6));
        thinkingChip.setContentDescription("深度思考模式");
        thinkingChip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (streaming) {
                    return;
                }
                deepThink = !deepThink;
                prefs.setDeepThink(deepThink);
                if (conversation != null) {
                    conversation.model = currentModel();
                    store.saveAsync();
                }
                refreshThinkingChip();
            }
        });
        row.addView(thinkingChip, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(32)));

        searchChip = new LinearLayout(this);
        searchChip.setOrientation(LinearLayout.HORIZONTAL);
        searchChip.setGravity(Gravity.CENTER_VERTICAL);
        searchChip.setPadding(dp(10), dp(6), dp(11), dp(6));
        searchChip.setContentDescription("联网搜索模式");
        searchChip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (streaming) {
                    return;
                }
                webSearch = !webSearch;
                prefs.setWebSearch(webSearch);
                if (conversation != null) {
                    conversation.model = currentModel();
                    store.saveAsync();
                }
                refreshSearchChip();
            }
        });
        LinearLayout.LayoutParams searchParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(32));
        searchParams.leftMargin = dp(7);
        row.addView(searchChip, searchParams);

        View spacer = new View(this);
        row.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        sendBtn = new ImageButton(this);
        sendBtn.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        sendBtn.setPadding(dp(9), dp(9), dp(9), dp(9));
        sendBtn.setBackground(null);
        sendBtn.setElevation(dp(1));
        sendBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (streaming) {
                    stopStreaming(true);
                } else {
                    String text = input.getText().toString();
                    sendPrompt(text);
                }
            }
        });
        row.addView(sendBtn, new LinearLayout.LayoutParams(dp(38), dp(38)));

        TextView disclaimer = Ui.text(this, "AI 生成内容仅供参考，请仔细甄别",
                9.5f, col(R.color.text_tertiary), Typeface.NORMAL);
        disclaimer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams disclaimerParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        disclaimerParams.topMargin = dp(5);
        bottomArea.addView(disclaimer, disclaimerParams);

        refreshThinkingChip();
        refreshSearchChip();
        refreshPendingAttachments();
        updateComposerState();
    }

    private void refreshThinkingChip() {
        if (thinkingChip == null) {
            return;
        }
        thinkingChip.removeAllViews();
        int fill = deepThink ? col(R.color.accent_soft) : Color.TRANSPARENT;
        int stroke = deepThink ? Color.TRANSPARENT : col(R.color.border);
        GradientDrawableFactory.background(thinkingChip, fill, stroke, dp(15));
        thinkingChip.setAlpha(streaming ? 0.55f : 1f);
        thinkingChip.setEnabled(!streaming);

        thinkingIcon = new ImageView(this);
        thinkingIcon.setImageResource(R.drawable.ic_spark);
        thinkingIcon.setColorFilter(deepThink ? col(R.color.accent) : col(R.color.text_secondary));
        thinkingChip.addView(thinkingIcon, new LinearLayout.LayoutParams(dp(14), dp(14)));

        thinkingLabel = new TextView(this);
        thinkingLabel.setText("深度思考");
        thinkingLabel.setTextSize(12f);
        thinkingLabel.setTextColor(deepThink ? col(R.color.accent) : col(R.color.text_secondary));
        thinkingLabel.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        thinkingLabel.setIncludeFontPadding(false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(5);
        thinkingChip.addView(thinkingLabel, lp);
    }

    private void refreshSearchChip() {
        if (searchChip == null) {
            return;
        }
        searchChip.removeAllViews();
        int fill = webSearch ? col(R.color.accent_soft) : Color.TRANSPARENT;
        int stroke = webSearch ? Color.TRANSPARENT : col(R.color.border);
        GradientDrawableFactory.background(searchChip, fill, stroke, dp(15));
        searchChip.setAlpha(streaming ? 0.55f : 1f);
        searchChip.setEnabled(!streaming);

        searchIcon = new ImageView(this);
        searchIcon.setImageResource(R.drawable.ic_globe);
        searchIcon.setColorFilter(webSearch ? col(R.color.accent) : col(R.color.text_secondary));
        searchChip.addView(searchIcon, new LinearLayout.LayoutParams(dp(14), dp(14)));

        searchLabel = new TextView(this);
        searchLabel.setText("联网搜索");
        searchLabel.setTextSize(12f);
        searchLabel.setTextColor(webSearch ? col(R.color.accent) : col(R.color.text_secondary));
        searchLabel.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        searchLabel.setIncludeFontPadding(false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(5);
        searchChip.addView(searchLabel, lp);

        if (input != null) {
            input.setHint(webSearch ? "联网搜索已开启，向 LiteChat 提问" : "给 LiteChat 发送消息");
        }
    }

    private void showAttachDialog() {
        if (streaming || uploading || preparingAttachments) {
            return;
        }
        Ui.hideKeyboard(this);

        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCanceledOnTouchOutside(true);

        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(18), dp(10), dp(18), dp(12) + barsBottom);
        sheet.setBackground(Ui.roundCorners(col(R.color.surface),
                dp(24), dp(24), 0, 0));

        View handle = new View(this);
        handle.setBackground(Ui.round(col(R.color.border), dp(2)));
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(dp(38), dp(4));
        hp.gravity = Gravity.CENTER_HORIZONTAL;
        hp.bottomMargin = dp(14);
        sheet.addView(handle, hp);

        TextView title = Ui.medium(this, "添加内容", 19f, col(R.color.text_primary));
        sheet.addView(title);
        TextView subtitle = Ui.text(this, "图片会直接识别，文档先上传解析，再开始回答。",
                12f, col(R.color.text_secondary), Typeface.NORMAL);
        subtitle.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.topMargin = dp(5);
        sp.bottomMargin = dp(14);
        sheet.addView(subtitle, sp);

        sheet.addView(attachOption(R.drawable.ic_image, "图片",
                "照片、截图、图表 · JPEG / PNG / GIF / WebP", new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        dialog.dismiss();
                        pickAttachments(true);
                    }
                }), optionParams(0));

        sheet.addView(attachOption(R.drawable.ic_file, "文件",
                "PDF / Word / PPT / 文本 / 表格 / 电子书", new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        dialog.dismiss();
                        pickAttachments(false);
                    }
                }), optionParams(dp(8)));

        TextView cancel = Ui.medium(this, "取消", 14f, col(R.color.text_secondary));
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(0, dp(12), 0, dp(8));
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        sheet.addView(cancel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        dialog.setContentView(sheet);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setDimAmount(0.45f);
            window.setGravity(Gravity.BOTTOM);
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        dialog.show();
        if (window != null) {
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private LinearLayout.LayoutParams optionParams(int topMargin) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = topMargin;
        return p;
    }

    private View attachOption(int iconRes, String title, String subtitle,
                              final View.OnClickListener click) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(11), dp(10), dp(11));
        row.setBackground(Ui.round(col(R.color.surface_alt), dp(14),
                col(R.color.border), Math.max(1, dp(0.6f))));
        row.setClickable(true);
        row.setFocusable(true);
        Ui.rippleOverlay(row, dp(14), Ui.withAlpha(col(R.color.accent), 0.10f));
        row.setOnClickListener(click);

        FrameLayout iconBox = new FrameLayout(this);
        iconBox.setBackground(Ui.round(col(R.color.accent_soft), dp(11)));
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        icon.setColorFilter(col(R.color.accent));
        FrameLayout.LayoutParams ip = new FrameLayout.LayoutParams(dp(21), dp(21));
        ip.gravity = Gravity.CENTER;
        iconBox.addView(icon, ip);
        row.addView(iconBox, new LinearLayout.LayoutParams(dp(42), dp(42)));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tp.leftMargin = dp(12);
        row.addView(texts, tp);
        texts.addView(Ui.medium(this, title, 15f, col(R.color.text_primary)));
        TextView sub = Ui.text(this, subtitle, 11.5f,
                col(R.color.text_secondary), Typeface.NORMAL);
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams sup = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sup.topMargin = dp(3);
        texts.addView(sub, sup);

        ImageView chevron = new ImageView(this);
        chevron.setImageResource(R.drawable.ic_chevron_right);
        chevron.setColorFilter(col(R.color.text_tertiary));
        row.addView(chevron, new LinearLayout.LayoutParams(dp(16), dp(16)));
        return row;
    }

    private void pickAttachments(boolean images) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        if (images) {
            intent.setType("image/*");
            intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                    "image/jpeg", "image/png", "image/gif", "image/webp"
            });
        } else {
            intent.setType("*/*");
        }
        try {
            startActivityForResult(Intent.createChooser(intent,
                    images ? "选择图片" : "选择文件"), images ? REQ_PICK_IMAGES : REQ_PICK_FILES);
        } catch (Exception e) {
            Ui.toast(this, "无法打开系统文件选择器");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) {
            return;
        }
        if (requestCode == REQ_EXPORT_MD) {
            writeExport(data.getData());
            return;
        }
        if (requestCode != REQ_PICK_IMAGES && requestCode != REQ_PICK_FILES) {
            return;
        }
        List<Uri> uris = new ArrayList<>();
        ClipData clip = data.getClipData();
        if (clip != null) {
            for (int i = 0; i < clip.getItemCount(); i++) {
                Uri uri = clip.getItemAt(i).getUri();
                if (uri != null) {
                    uris.add(uri);
                }
            }
        } else if (data.getData() != null) {
            uris.add(data.getData());
        }
        if (uris.isEmpty()) {
            return;
        }
        prepareAttachments(uris, requestCode == REQ_PICK_IMAGES);
    }

    private void prepareAttachments(final List<Uri> uris, final boolean imageRequest) {
        final int generation = ++uploadGeneration;
        preparingAttachments = true;
        showUploadStatus("正在读取附件…");
        updateComposerState();
        fileExecutor.execute(new Runnable() {
            @Override
            public void run() {
                final List<Attachment> added = new ArrayList<>();
                String error = null;
                for (Uri uri : uris) {
                    if (pendingAttachments.size() + added.size() >= MAX_ATTACHMENTS) {
                        error = "最多添加 " + MAX_ATTACHMENTS + " 个附件";
                        break;
                    }
                    try {
                        Attachment attachment = copyAttachment(uri, imageRequest);
                        if (attachment != null) {
                            added.add(attachment);
                        }
                    } catch (Exception e) {
                        error = e.getMessage() == null ? "附件读取失败" : e.getMessage();
                    }
                }
                final String finalError = error;
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (generation != uploadGeneration) {
                            return;
                        }
                        preparingAttachments = false;
                        pendingAttachments.addAll(added);
                        hideUploadStatus();
                        refreshPendingAttachments();
                        updateComposerState();
                        if (finalError != null) {
                            Ui.toast(MainActivity.this, finalError);
                        }
                    }
                });
            }
        });
    }

    private Attachment copyAttachment(Uri uri, boolean imageRequest) throws Exception {
        String displayName = "附件";
        long declaredSize = -1;
        Cursor cursor = null;
        try {
            cursor = getContentResolver().query(uri,
                    new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE},
                    null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                int nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                int sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE);
                if (nameIndex >= 0) {
                    displayName = cursor.getString(nameIndex);
                }
                if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                    declaredSize = cursor.getLong(sizeIndex);
                }
            }
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        if (displayName == null || displayName.trim().isEmpty()) {
            displayName = "附件";
        }
        String mime = getContentResolver().getType(uri);
        if (mime == null) {
            mime = "";
        }
        String ext = extensionOf(displayName);
        if (ext.isEmpty()) {
            ext = extensionFromMime(mime);
        }
        boolean image = mime.startsWith("image/") || isImageExt(ext);
        if (imageRequest && !image) {
            throw new Exception("所选文件不是支持的图片");
        }
        if (image) {
            if (!isImageExt(ext) && !mime.startsWith("image/")) {
                throw new Exception("仅支持 JPEG / PNG / GIF / WebP 图片");
            }
            if (ext.isEmpty()) {
                ext = mime.contains("png") ? "png" : mime.contains("gif") ? "gif"
                        : mime.contains("webp") ? "webp" : "jpg";
            }
            if (!(ext.equals("jpg") || ext.equals("jpeg") || ext.equals("png")
                    || ext.equals("gif") || ext.equals("webp"))) {
                throw new Exception("仅支持 JPEG / PNG / GIF / WebP 图片");
            }
            if (declaredSize > 32L * 1024 * 1024) {
                throw new Exception("图片不能超过 32 MB");
            }
            if (mime.isEmpty()) {
                mime = ext.equals("png") ? "image/png" : ext.equals("gif") ? "image/gif"
                        : ext.equals("webp") ? "image/webp" : "image/jpeg";
            }
        } else {
            if (!isSupportedFileExt(ext)) {
                throw new Exception("暂不支持这种文件类型");
            }
            if (isParsedDocExt(ext)) {
                if (declaredSize > 100L * 1024 * 1024) {
                    throw new Exception("文档不能超过 100 MB");
                }
                mime = mime.isEmpty() ? mimeForExt(ext) : mime;
            } else {
                if (declaredSize > 32L * 1024 * 1024) {
                    throw new Exception("该类型文件不能超过 32 MB");
                }
                mime = mime.isEmpty() ? "application/octet-stream" : mime;
            }
        }

        File dir = new File(getFilesDir(), "attachments");
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new Exception("无法创建附件目录");
        }
        String localName = java.util.UUID.randomUUID().toString()
                + (ext.isEmpty() ? "" : "." + ext);
        File target = new File(dir, localName);
        long maxBytes = image ? 32L * 1024 * 1024
                : (isParsedDocExt(ext) ? 100L * 1024 * 1024 : 32L * 1024 * 1024);
        InputStream in = getContentResolver().openInputStream(uri);
        if (in == null) {
            throw new Exception("无法读取附件");
        }
        long total = 0;
        FileOutputStream out = new FileOutputStream(target);
        byte[] buffer = new byte[32 * 1024];
        int read;
        try {
            while ((read = in.read(buffer)) != -1) {
                total += read;
                if (total > maxBytes) {
                    throw new Exception("附件超过大小限制");
                }
                out.write(buffer, 0, read);
            }
        } finally {
            try {
                in.close();
            } catch (Exception ignored) {
            }
            out.close();
        }
        if (total == 0) {
            target.delete();
            throw new Exception("附件为空");
        }
        String purpose;
        if (image) {
            purpose = "user_data";
        } else if (isParsedDocExt(ext)) {
            purpose = "rich_layout_recognition";
        } else {
            purpose = "user_data";
        }
        return new Attachment(localName, displayName, mime,
                image ? Attachment.KIND_IMAGE : Attachment.KIND_FILE, purpose, total);
    }

    private static String extensionOf(String name) {
        if (name == null) {
            return "";
        }
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot + 1 >= name.length()) {
            return "";
        }
        return name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private String extensionFromMime(String mime) {
        if (mime == null) {
            return "";
        }
        if (mime.contains("jpeg")) return "jpg";
        if (mime.contains("png")) return "png";
        if (mime.contains("gif")) return "gif";
        if (mime.contains("webp")) return "webp";
        if (mime.contains("pdf")) return "pdf";
        if (mime.contains("wordprocessingml")) return "docx";
        if (mime.contains("msword")) return "doc";
        if (mime.contains("presentationml")) return "pptx";
        if (mime.contains("spreadsheetml")) return "xlsx";
        if (mime.contains("json")) return "json";
        if (mime.startsWith("text/")) return "txt";
        return "";
    }

    private static boolean isImageExt(String ext) {
        return "jpg".equals(ext) || "jpeg".equals(ext) || "png".equals(ext)
                || "gif".equals(ext) || "webp".equals(ext);
    }

    private static boolean isParsedDocExt(String ext) {
        return "pdf".equals(ext) || "doc".equals(ext) || "docx".equals(ext)
                || "ppt".equals(ext) || "pptx".equals(ext);
    }

    private static boolean isSupportedFileExt(String ext) {
        if (isImageExt(ext) || isParsedDocExt(ext)) {
            return true;
        }
        switch (ext) {
            case "txt": case "md": case "markdown": case "csv": case "json":
            case "xml": case "html": case "htm": case "log": case "sql":
            case "py": case "java": case "kt": case "js": case "ts": case "c":
            case "cpp": case "h": case "hpp": case "go": case "rs": case "rb":
            case "php": case "sh": case "yaml": case "yml": case "ini":
            case "conf": case "xls": case "xlsx": case "epub": case "mobi":
                return true;
            default:
                return false;
        }
    }

    private static String mimeForExt(String ext) {
        switch (ext) {
            case "pdf": return "application/pdf";
            case "doc": return "application/msword";
            case "docx": return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
            case "ppt": return "application/vnd.ms-powerpoint";
            case "pptx": return "application/vnd.openxmlformats-officedocument.presentationml.presentation";
            default: return "application/octet-stream";
        }
    }

    private void refreshPendingAttachments() {
        if (pendingBar == null) {
            return;
        }
        pendingBar.removeAllViews();
        if (pendingAttachments.isEmpty()) {
            pendingScroll.setVisibility(View.GONE);
            return;
        }
        pendingScroll.setVisibility(View.VISIBLE);
        for (final Attachment attachment : pendingAttachments) {
            View item = attachment.isImage()
                    ? pendingImageView(attachment) : pendingFileView(attachment);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            p.rightMargin = dp(6);
            pendingBar.addView(item, p);
        }
    }

    private View pendingImageView(final Attachment attachment) {
        FrameLayout frame = new FrameLayout(this);
        ImageView image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setBackground(Ui.round(col(R.color.surface_alt), dp(10)));
        image.setClipToOutline(true);
        Bitmap bitmap = ImageUtils.thumbnail(attachment.localFile(this), 180);
        if (bitmap != null) {
            image.setImageBitmap(bitmap);
        } else {
            image.setImageResource(R.drawable.ic_image);
            image.setColorFilter(col(R.color.text_tertiary));
        }
        frame.addView(image, new FrameLayout.LayoutParams(dp(54), dp(54)));
        ImageButton remove = removeButton();
        remove.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (uploading || preparingAttachments) {
                    return;
                }
                pendingAttachments.remove(attachment);
                refreshPendingAttachments();
                updateComposerState();
            }
        });
        FrameLayout.LayoutParams rp = new FrameLayout.LayoutParams(dp(19), dp(19));
        rp.gravity = Gravity.TOP | Gravity.END;
        frame.addView(remove, rp);
        return frame;
    }

    private View pendingFileView(final Attachment attachment) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(9), dp(5), dp(4), dp(5));
        row.setBackground(Ui.round(col(R.color.surface_alt), dp(10),
                col(R.color.border), Math.max(1, dp(0.6f))));
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_file);
        icon.setColorFilter(col(R.color.accent));
        row.addView(icon, new LinearLayout.LayoutParams(dp(16), dp(16)));
        TextView name = Ui.text(this, attachment.displayName, 11f,
                col(R.color.text_primary), Typeface.NORMAL);
        name.setMaxWidth(dp(130));
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        np.leftMargin = dp(6);
        row.addView(name, np);
        ImageButton remove = removeButton();
        remove.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (uploading || preparingAttachments) {
                    return;
                }
                pendingAttachments.remove(attachment);
                refreshPendingAttachments();
                updateComposerState();
            }
        });
        row.addView(remove, new LinearLayout.LayoutParams(dp(25), dp(25)));
        return row;
    }

    private ImageButton removeButton() {
        ImageButton remove = new ImageButton(this);
        remove.setImageResource(R.drawable.ic_close);
        remove.setColorFilter(col(R.color.text_secondary));
        remove.setBackground(Ui.round(col(R.color.surface), dp(10)));
        remove.setPadding(dp(4), dp(4), dp(4), dp(4));
        remove.setContentDescription("移除附件");
        return remove;
    }

    private void showUploadStatus(String text) {
        if (uploadStatusRow == null) {
            return;
        }
        uploadStatusText.setText(text);
        uploadStatusRow.setVisibility(View.VISIBLE);
    }

    private void hideUploadStatus() {
        if (uploadStatusRow != null) {
            uploadStatusRow.setVisibility(View.GONE);
        }
    }

    private void uploadAttachmentsAndSend(final String text) {
        final int generation = ++uploadGeneration;
        uploading = true;
        updateComposerState();
        refreshPendingAttachments();
        uploadNext(generation, text, 0);
    }

    private void uploadNext(final int generation, final String text, final int startIndex) {
        if (generation != uploadGeneration || !uploading) {
            return;
        }
        int index = startIndex;
        while (index < pendingAttachments.size()
                && pendingAttachments.get(index).fileId != null
                && !pendingAttachments.get(index).fileId.isEmpty()) {
            index++;
        }
        if (index >= pendingAttachments.size()) {
            uploading = false;
            uploadCalls.clear();
            hideUploadStatus();
            updateComposerState();
            sendPromptNow(text);
            return;
        }
        final Attachment attachment = pendingAttachments.get(index);
        final File file = attachment.localFile(this);
        if (file == null || !file.isFile()) {
            uploading = false;
            hideUploadStatus();
            updateComposerState();
            Ui.toast(this, "附件文件不存在，请重新添加");
            return;
        }
        showUploadStatus("正在上传并解析附件 " + (index + 1) + "/" + pendingAttachments.size() + "…");
        final int position = index;
        DeepSeekClient.Call call = client.uploadFile(prefs.apiKey(), prefs.baseUrl(),
                file, attachment.displayName, attachment.mime, attachment.purpose,
                new DeepSeekClient.UploadListener() {
                    @Override
                    public void onSuccess(String fileId) {
                        if (generation != uploadGeneration || !uploading) {
                            return;
                        }
                        attachment.fileId = fileId;
                        refreshPendingAttachments();
                        uploadNext(generation, text, position + 1);
                    }

                    @Override
                    public void onError(String message) {
                        if (generation != uploadGeneration) {
                            return;
                        }
                        uploading = false;
                        uploadCalls.clear();
                        hideUploadStatus();
                        updateComposerState();
                        Ui.toast(MainActivity.this, message);
                    }
                });
        uploadCalls.add(call);
    }

    private void cancelPendingUploads() {
        uploadGeneration++;
        uploading = false;
        preparingAttachments = false;
        for (DeepSeekClient.Call call : uploadCalls) {
            call.cancel();
        }
        uploadCalls.clear();
        hideUploadStatus();
    }

    private void updateComposerState() {
        if (sendBtn == null) {
            return;
        }
        boolean hasText = input != null && !input.getText().toString().trim().isEmpty();
        boolean hasAttachments = !pendingAttachments.isEmpty();
        boolean busy = uploading || preparingAttachments;
        boolean canSend = !busy && (hasText || hasAttachments);
        sendBtn.setEnabled(streaming || canSend);
        sendBtn.setImageResource(streaming ? R.drawable.ic_stop : R.drawable.ic_send);
        int onAccent = Ui.isDark(this) ? 0xFF10131A : Color.WHITE;
        boolean active = streaming || canSend;
        sendBtn.setColorFilter(active ? onAccent : col(R.color.text_tertiary));
        Ui.clickableRound(sendBtn,
                active ? col(R.color.accent) : col(R.color.surface_alt),
                dp(19), Ui.withAlpha(active ? onAccent : col(R.color.text_tertiary), 0.12f));
        sendBtn.setAlpha(active ? 1f : 0.85f);
        sendBtn.setContentDescription(streaming ? "停止生成" : "发送消息");
        if (attachBtn != null) {
            attachBtn.setEnabled(!streaming && !busy);
            attachBtn.setAlpha(streaming || busy ? 0.45f : 1f);
        }
        if (thinkingChip != null) {
            thinkingChip.setEnabled(!streaming && !busy);
            thinkingChip.setAlpha(streaming || busy ? 0.55f : 1f);
        }
        if (searchChip != null) {
            searchChip.setEnabled(!streaming && !busy);
            searchChip.setAlpha(streaming || busy ? 0.55f : 1f);
        }
    }

    // --------------------------------------------------------------------- chat

    private void showWelcome() {
        if (welcomeScroll != null) {
            welcomeScroll.setVisibility(View.VISIBLE);
        }
        if (chatScroll != null) {
            chatScroll.setVisibility(View.GONE);
        }
        if (scrollFab != null) {
            scrollFab.setVisibility(View.GONE);
        }
        refreshApiBanner();
    }

    private void showChat() {
        if (welcomeScroll != null) {
            welcomeScroll.setVisibility(View.GONE);
        }
        if (chatScroll != null) {
            chatScroll.setVisibility(View.VISIBLE);
        }
    }

    private void openConversation(Conversation c, boolean persist) {
        if (streaming) {
            stopStreaming(false);
        }
        cancelPendingUploads();
        pendingAttachments.clear();
        refreshPendingAttachments();
        conversation = c;
        Message lastAssistant = null;
        for (int i = c.messages.size() - 1; i >= 0; i--) {
            Message candidate = c.messages.get(i);
            if (!candidate.isUser()) {
                lastAssistant = candidate;
                break;
            }
        }
        if (lastAssistant != null) {
            deepThink = lastAssistant.deepThink
                    || Prefs.MODEL_REASONER.equals(lastAssistant.model);
            webSearch = lastAssistant.webSearch;
        } else {
            deepThink = prefs.deepThink();
            webSearch = prefs.webSearch();
        }
        prefs.setDeepThink(deepThink);
        prefs.setWebSearch(webSearch);
        if (persist) {
            store.setCurrentId(c.id);
        }
        autoScroll = true;
        refreshThinkingChip();
        refreshSearchChip();
        renderConversation();
        updateComposerState();
        closeDrawer();
    }

    private void exportCurrentConversation() {
        if (conversation == null || conversation.isEmpty()) {
            Ui.toast(this, "当前没有可导出的对话");
            return;
        }
        pendingExportMarkdown = buildConversationMarkdown(conversation);
        String title = conversation.title == null || conversation.title.isEmpty()
                ? "LiteChat 对话" : conversation.title;
        title = title.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
        if (title.length() > 40) {
            title = title.substring(0, 40);
        }
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("text/markdown");
        intent.putExtra(Intent.EXTRA_TITLE, title + ".md");
        try {
            startActivityForResult(intent, REQ_EXPORT_MD);
        } catch (Exception e) {
            Ui.toast(this, "无法打开系统保存页面");
        }
    }

    private void writeExport(Uri uri) {
        if (uri == null || pendingExportMarkdown == null) {
            return;
        }
        java.io.OutputStream out = null;
        try {
            out = getContentResolver().openOutputStream(uri, "w");
            if (out == null) {
                throw new java.io.IOException("no output stream");
            }
            out.write(pendingExportMarkdown.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            out.flush();
            Ui.toast(this, "对话已保存到本地");
        } catch (Exception e) {
            Ui.toast(this, "保存失败：" + (e.getMessage() == null ? "无法写入文件" : e.getMessage()));
        } finally {
            if (out != null) {
                try {
                    out.close();
                } catch (Exception ignored) {
                }
            }
            pendingExportMarkdown = null;
        }
    }

    private String buildConversationMarkdown(Conversation c) {
        StringBuilder sb = new StringBuilder();
        sb.append("# ").append(c.title == null || c.title.isEmpty() ? "LiteChat 对话" : c.title)
                .append("\n\n");
        sb.append("- 导出时间：").append(new java.text.SimpleDateFormat(
                "yyyy-MM-dd HH:mm", Locale.CHINA).format(new java.util.Date())).append("\n");
        sb.append("- 模型：").append(c.model == null ? "" : c.model).append("\n\n");
        for (Message m : c.messages) {
            if (m.isUser()) {
                sb.append("## 用户\n\n");
                if (m.hasAttachments()) {
                    for (Attachment a : m.attachments) {
                        sb.append("- 附件：").append(a.isImage() ? "[图片] " : "[文件] ")
                                .append(a.displayName).append("\n");
                    }
                    sb.append("\n");
                }
                if (m.content != null && !m.content.trim().isEmpty()) {
                    sb.append(m.content.trim()).append("\n\n");
                }
            } else {
                sb.append("## LiteChat\n\n");
                if (m.content != null && !m.content.trim().isEmpty()) {
                    sb.append(m.content.trim()).append("\n\n");
                }
                if (m.hasSources()) {
                    sb.append("### 参考来源\n\n");
                    for (Message.Source source : m.sources) {
                        sb.append("- [").append(source.title == null ? source.url : source.title)
                                .append("](").append(source.url).append(")\n");
                    }
                    sb.append("\n");
                }
                if (m.effectiveTotalTokens() > 0) {
                    sb.append("> 用量：").append(m.effectiveTotalTokens()).append(" tokens");
                    double cost = Pricing.estimateCny(m);
                    if (cost > 0) {
                        sb.append(" · 估算 ").append(Pricing.formatCny(cost))
                                .append("（").append(Pricing.rateLabel(m.createdAt, m.model))
                                .append("）");
                    }
                    sb.append("\n\n");
                }
            }
        }
        return sb.toString();
    }

    private double costForConversation(Conversation c) {
        if (c == null) {
            return 0;
        }
        double sum = 0;
        for (Message m : c.messages) {
            sum += Pricing.estimateCny(m);
        }
        return sum;
    }

    private double[] periodUsage() {
        Calendar start = Calendar.getInstance();
        start.set(Calendar.HOUR_OF_DAY, 0);
        start.set(Calendar.MINUTE, 0);
        start.set(Calendar.SECOND, 0);
        start.set(Calendar.MILLISECOND, 0);
        if (prefs.limitWeekly()) {
            int day = start.get(Calendar.DAY_OF_WEEK);
            int back = (day + 5) % 7; // Monday = 0
            start.add(Calendar.DAY_OF_MONTH, -back);
        }
        long since = start.getTimeInMillis();
        long tokens = 0;
        double cny = 0;
        for (Conversation c : store.all()) {
            for (Message m : c.messages) {
                if (m.createdAt >= since && Message.ROLE_ASSISTANT.equals(m.role)) {
                    tokens += m.effectiveTotalTokens();
                    cny += Pricing.estimateCny(m);
                }
            }
        }
        return new double[]{tokens, cny};
    }

    private boolean checkUsageLimit() {
        long tokenLimit = prefs.limitTokens();
        double cnyLimit = prefs.limitCny();
        if (tokenLimit <= 0 && cnyLimit <= 0) {
            return true;
        }
        double[] used = periodUsage();
        boolean tokensHit = tokenLimit > 0 && used[0] >= tokenLimit;
        boolean cnyHit = cnyLimit > 0 && used[1] >= cnyLimit;
        if (!tokensHit && !cnyHit) {
            return true;
        }
        String period = prefs.limitWeekly() ? "本周" : "今日";
        new AlertDialog.Builder(this)
                .setTitle("已达到用量上限")
                .setMessage(period + "已用 " + formatTokens((long) used[0]) + " tokens，估算 "
                        + Pricing.formatCny(used[1]) + "。\n\n"
                        + (tokenLimit > 0 ? "Token 上限：" + formatTokens(tokenLimit) + "\n" : "")
                        + (cnyLimit > 0 ? "人民币上限：" + Pricing.formatCny(cnyLimit) : "")
                        + "\n\n可以调高上限，或等待下一个统计周期。")
                .setNegativeButton("取消", null)
                .setPositiveButton("去设置", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int which) {
                        showSettings(false);
                    }
                })
                .show();
        return false;
    }

    private double costTotal() {
        double sum = 0;
        for (Conversation c : store.all()) {
            sum += costForConversation(c);
        }
        return sum;
    }

    private void showSearchDialog() {
        Ui.hideKeyboard(this);
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(col(R.color.bg));
        root.setPadding(dp(16), insetTop + dp(10), dp(16), barsBottom + dp(8));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = Ui.medium(this, "搜索对话", 20f, col(R.color.text_primary));
        header.addView(title, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageButton close = Ui.iconButton(this, R.drawable.ic_close,
                col(R.color.text_secondary), "关闭搜索");
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        header.addView(close, new LinearLayout.LayoutParams(dp(38), dp(38)));
        root.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final EditText search = new EditText(this);
        search.setHint("搜索标题或消息内容");
        search.setHintTextColor(col(R.color.text_tertiary));
        search.setTextColor(col(R.color.text_primary));
        search.setTextSize(15f);
        search.setSingleLine(true);
        search.setBackground(Ui.round(col(R.color.surface_alt), dp(13)));
        search.setPadding(dp(14), dp(10), dp(14), dp(10));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.topMargin = dp(14);
        root.addView(search, sp);

        final LinearLayout results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(results, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        rp.topMargin = dp(8);
        root.addView(scroll, rp);

        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                refreshSearchResults(s.toString(), results, dialog);
            }
        });
        refreshSearchResults("", results, dialog);

        dialog.setContentView(root);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(col(R.color.bg)));
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT);
            window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                    | android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }
        dialog.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(android.content.DialogInterface d) {
                Ui.hideKeyboard(MainActivity.this);
            }
        });
        dialog.show();
        search.requestFocus();
    }

    private void refreshSearchResults(String rawQuery, LinearLayout results, final Dialog dialog) {
        results.removeAllViews();
        String query = rawQuery == null ? "" : rawQuery.trim().toLowerCase(Locale.ROOT);
        if (query.isEmpty()) {
            TextView hint = Ui.text(this, "输入关键词，搜索所有本地对话的标题和消息内容。",
                    12.5f, col(R.color.text_tertiary), Typeface.NORMAL);
            hint.setPadding(dp(4), dp(12), dp(4), dp(12));
            results.addView(hint);
            return;
        }
        int count = 0;
        for (final Conversation c : new ArrayList<>(store.all())) {
            String title = c.title == null || c.title.isEmpty() ? "新对话" : c.title;
            String snippet = null;
            if (title.toLowerCase(Locale.ROOT).contains(query)) {
                snippet = title;
            } else {
                for (Message m : c.messages) {
                    String source = m.content;
                    if (Message.ROLE_ASSISTANT.equals(m.role)
                            && (source == null || source.isEmpty())) {
                        source = m.reasoning;
                    }
                    if (source != null && source.toLowerCase(Locale.ROOT).contains(query)) {
                        snippet = searchSnippet(source, query);
                        break;
                    }
                }
            }
            if (snippet == null) {
                continue;
            }
            count++;
            if (count > 50) {
                break;
            }
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));
            Ui.clickableRound(row, col(R.color.surface_alt), dp(11),
                    Ui.withAlpha(col(R.color.text_secondary), 0.08f));
            TextView titleView = Ui.medium(this, title, 13f, col(R.color.text_primary));
            titleView.setSingleLine(true);
            titleView.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(titleView);
            TextView snippetView = Ui.text(this, snippet, 11.5f,
                    col(R.color.text_secondary), Typeface.NORMAL);
            snippetView.setMaxLines(2);
            snippetView.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams snp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            snp.topMargin = dp(3);
            row.addView(snippetView, snp);
            TextView meta = Ui.text(this, c.messages.size() + " 条 · "
                            + Ui.compactTime(c.updatedAt), 10f,
                    col(R.color.text_tertiary), Typeface.NORMAL);
            LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            mp.topMargin = dp(3);
            row.addView(meta, mp);
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dialog.dismiss();
                    openConversation(c, true);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(7);
            results.addView(row, lp);
        }
        if (count == 0) {
            TextView empty = Ui.text(this, "没有找到包含「" + rawQuery.trim() + "」的对话。",
                    12.5f, col(R.color.text_tertiary), Typeface.NORMAL);
            empty.setPadding(dp(4), dp(16), dp(4), dp(16));
            results.addView(empty);
        }
    }

    private String searchSnippet(String text, String query) {
        String lower = text.toLowerCase(Locale.ROOT);
        int index = lower.indexOf(query);
        if (index < 0) {
            return Ui.oneLine(text, 80);
        }
        int start = Math.max(0, index - 28);
        int end = Math.min(text.length(), index + query.length() + 72);
        String snippet = text.substring(start, end).replace('\n', ' ').replace('\r', ' ');
        return (start > 0 ? "…" : "") + snippet + (end < text.length() ? "…" : "");
    }

    private void renderConversation() {
        if (conversation == null || conversation.isEmpty()) {
            showWelcome();
            return;
        }
        showChat();
        messages.removeAllViews();
        streamBubble = null;
        int count = conversation.messages.size();
        for (int i = 0; i < count; i++) {
            Message m = conversation.messages.get(i);
            MessageBubbleView bubble = new MessageBubbleView(this, m, this);
            boolean last = i == count - 1;
            bubble.render(last);
            messages.addView(bubble, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            if (last && m.status == Message.STATUS_STREAMING) {
                streamBubble = bubble;
            }
        }
        messages.post(new Runnable() {
            @Override
            public void run() {
                scrollToBottom(false);
            }
        });
    }

    private void showConversationList() {
        rebuildDrawer();
        openDrawer();
    }

    private void newChat() {
        if (streaming) {
            stopStreaming(false);
        }
        cancelPendingUploads();
        pendingAttachments.clear();
        refreshPendingAttachments();
        conversation = null;
        store.setCurrentId(null);
        closeDrawer();
        showWelcome();
        updateComposerState();
        Ui.hideKeyboard(this);
    }

    private void sendPrompt(String raw) {
        if (raw == null) {
            return;
        }
        String text = raw.trim();
        boolean hasAttachments = !pendingAttachments.isEmpty();
        if ((text.isEmpty() && !hasAttachments) || streaming || uploading
                || preparingAttachments) {
            return;
        }
        if (prefs.apiKey().isEmpty()) {
            pendingPrompt = text;
            showSettings(true);
            return;
        }
        if (!checkUsageLimit()) {
            return;
        }
        if (hasAttachments) {
            uploadAttachmentsAndSend(text);
            return;
        }
        sendPromptNow(text);
    }

    private void sendPromptNow(String text) {
        if (streaming) {
            return;
        }
        final List<Attachment> attached = new ArrayList<>(pendingAttachments);
        boolean hasAttachments = !attached.isEmpty();
        if (conversation == null) {
            conversation = store.create(currentModel());
        }
        String model = currentModel();
        conversation.model = model;
        boolean first = conversation.messages.isEmpty();
        Message user = new Message(Message.ROLE_USER);
        user.content = text;
        user.attachments.addAll(attached);
        conversation.messages.add(user);
        if (first || conversation.title == null || conversation.title.equals("新对话")) {
            String titleSource = text;
            if (titleSource.isEmpty() && !attached.isEmpty()) {
                titleSource = attached.get(0).displayName;
            }
            conversation.title = ChatStore.makeTitle(titleSource);
        }
        Message assistant = new Message(Message.ROLE_ASSISTANT);
        assistant.model = model;
        assistant.webSearch = webSearch;
        assistant.deepThink = deepThink;
        assistant.status = Message.STATUS_STREAMING;
        conversation.messages.add(assistant);

        store.touch(conversation);
        store.saveAsync();
        input.setText("");
        pendingAttachments.clear();
        refreshPendingAttachments();
        Ui.hideKeyboard(this);
        input.clearFocus();
        autoScroll = true;
        streaming = true;
        updateComposerState();
        refreshThinkingChip();
        refreshSearchChip();
        renderConversation();
        scrollToBottom(false);
        beginStream(assistant);
    }

    private void beginStream(Message assistant) {
        streamMessage = assistant;
        streamStartedAt = System.currentTimeMillis();
        reasoningStartedAt = 0;
        streaming = true;
        updateComposerState();
        refreshThinkingChip();
        refreshSearchChip();
        final Message target = assistant;
        List<Message> context = buildContext(conversation, assistant);
        currentCall = client.send(prefs.apiKey(), prefs.baseUrl(), assistant.model,
                prefs.systemPrompt(), context, assistant.webSearch, assistant.deepThink,
                new DeepSeekClient.Listener() {
                    @Override
                    public void onReasoning(String delta) {
                        if (target.status != Message.STATUS_STREAMING) {
                            return;
                        }
                        if (reasoningStartedAt == 0) {
                            reasoningStartedAt = System.currentTimeMillis();
                        }
                        target.reasoning += delta;
                        scheduleStreamRender();
                    }

                    @Override
                    public void onContent(String delta) {
                        if (target.status != Message.STATUS_STREAMING) {
                            return;
                        }
                        if (target.content.isEmpty()) {
                            if (reasoningStartedAt > 0) {
                                target.reasoningMs = System.currentTimeMillis() - reasoningStartedAt;
                            }
                            if (streamBubble != null) {
                                streamBubble.collapseReasoning();
                            }
                        }
                        target.content += delta;
                        scheduleStreamRender();
                    }

                    @Override
                    public void onSearchStatus(String status) {
                        if (target.status != Message.STATUS_STREAMING) {
                            return;
                        }
                        target.searchStatus = status;
                        scheduleStreamRender();
                    }

                    @Override
                    public void onSource(DeepSeekClient.Source source) {
                        if (target.status != Message.STATUS_STREAMING) {
                            return;
                        }
                        target.addSource(new Message.Source(source.url,
                                source.title, source.siteName));
                        scheduleStreamRender();
                    }

                    @Override
                    public void onComplete(DeepSeekClient.Usage usage, String finishReason) {
                        if (target.status != Message.STATUS_STREAMING) {
                            return;
                        }
                        target.status = Message.STATUS_COMPLETE;
                        if (usage != null) {
                            target.promptTokens = usage.promptTokens;
                            target.completionTokens = usage.completionTokens;
                            target.cachedTokens = usage.cachedTokens;
                            target.totalTokens = usage.effectiveTotal();
                        }
                        if (reasoningStartedAt > 0 && target.reasoningMs == 0) {
                            target.reasoningMs = System.currentTimeMillis() - reasoningStartedAt;
                        }
                        currentCall = null;
                        streaming = false;
                        handler.removeCallbacks(streamRenderRunnable);
                        uiUpdateScheduled = false;
                        store.touch(conversation);
                        store.saveAsync();
                        if (streamBubble != null) {
                            streamBubble.render(true);
                        }
                        updateComposerState();
                        refreshThinkingChip();
                        updateScrollState();
                        rebuildDrawerIfOpen();
                    }

                    @Override
                    public void onError(String message, int httpCode) {
                        if (target.status != Message.STATUS_STREAMING) {
                            return;
                        }
                        target.status = Message.STATUS_ERROR;
                        target.error = message;
                        if (reasoningStartedAt > 0 && target.reasoningMs == 0) {
                            target.reasoningMs = System.currentTimeMillis() - reasoningStartedAt;
                        }
                        currentCall = null;
                        streaming = false;
                        handler.removeCallbacks(streamRenderRunnable);
                        uiUpdateScheduled = false;
                        store.touch(conversation);
                        store.saveAsync();
                        if (streamBubble != null) {
                            streamBubble.render(true);
                        }
                        updateComposerState();
                        refreshThinkingChip();
                        updateScrollState();
                        rebuildDrawerIfOpen();
                    }
                });
    }

    private final Runnable streamRenderRunnable = new Runnable() {
        @Override
        public void run() {
            uiUpdateScheduled = false;
            if (!streaming || streamMessage == null) {
                return;
            }
            if (streamBubble != null) {
                if (!streamBubble.updateStreaming()) {
                    streamBubble.render(true);
                }
            }
            // Auto-follow is opt-in. When enabled, one debounced scroll is posted after the
            // incremental render, and never while the user is holding/dragging the list.
            if (autoFollow && autoScroll && !userTouchingChat) {
                scrollToBottom(false);
            }
            updateScrollState();
        }
    };

    private void scheduleStreamRender() {
        if (uiUpdateScheduled) {
            return;
        }
        uiUpdateScheduled = true;
        handler.postDelayed(streamRenderRunnable, 70);
    }

    private void stopStreaming(boolean notify) {
        if (!streaming) {
            return;
        }
        Message target = streamMessage;
        if (target != null && target.status == Message.STATUS_STREAMING) {
            target.status = Message.STATUS_STOPPED;
            if (reasoningStartedAt > 0 && target.reasoningMs == 0) {
                target.reasoningMs = System.currentTimeMillis() - reasoningStartedAt;
            }
        }
        streaming = false;
        if (currentCall != null) {
            currentCall.cancel();
            currentCall = null;
        }
        handler.removeCallbacks(streamRenderRunnable);
        uiUpdateScheduled = false;
        if (conversation != null) {
            store.touch(conversation);
            store.saveAsync();
        }
        if (streamBubble != null) {
            streamBubble.render(true);
        }
        updateComposerState();
        refreshThinkingChip();
        refreshSearchChip();
        if (notify) {
            root.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK);
        }
    }

    private List<Message> buildContext(Conversation c, Message placeholder) {
        List<Message> out = new ArrayList<>();
        if (c == null) {
            return out;
        }
        for (Message m : c.messages) {
            if (m == placeholder) {
                continue;
            }
            if (m.isUser()) {
                if (!m.content.trim().isEmpty() || m.hasAttachments()) {
                    out.add(m);
                }
            } else if (!m.content.trim().isEmpty()
                    && m.status != Message.STATUS_ERROR
                    && !m.isStreaming()) {
                out.add(m);
            }
        }
        int total = 0;
        for (Message m : out) {
            total += m.content.length();
        }
        while (total > 60_000 && out.size() > 2) {
            Message removed = out.remove(0);
            total -= removed.content.length();
        }
        while (!out.isEmpty() && Message.ROLE_ASSISTANT.equals(out.get(0).role)) {
            Message removed = out.remove(0);
            total -= removed.content.length();
        }
        return out;
    }

    private String currentModel() {
        if (webSearch || !pendingAttachments.isEmpty() || conversationHasAttachments()) {
            return Prefs.MODEL_FLASH;
        }
        return deepThink ? Prefs.MODEL_REASONER : Prefs.MODEL_CHAT;
    }

    private boolean conversationHasAttachments() {
        if (conversation == null) {
            return false;
        }
        for (Message message : conversation.messages) {
            if (message.hasAttachments()) {
                return true;
            }
        }
        return false;
    }

    // --------------------------------------------------------------------- message actions

    @Override
    public void onCopy(Message message) {
        if (message != null) {
            Ui.copy(this, "消息", message.content);
        }
    }

    @Override
    public void onRegenerate(Message message) {
        regenerate(message);
    }

    @Override
    public void onRetry(Message message) {
        regenerate(message);
    }

    private void regenerate(Message old) {
        if (streaming || conversation == null || old == null) {
            return;
        }
        if (!checkUsageLimit()) {
            return;
        }
        int index = conversation.messages.indexOf(old);
        if (index < 0) {
            return;
        }
        boolean hadAttachments = conversationHasAttachments()
                || (index > 0 && conversation.messages.get(index - 1).hasAttachments());
        while (conversation.messages.size() > index) {
            conversation.messages.remove(conversation.messages.size() - 1);
        }
        if (conversation.messages.isEmpty()
                || !Message.ROLE_USER.equals(conversation.messages.get(
                conversation.messages.size() - 1).role)) {
            renderConversation();
            return;
        }
        String oldModel = old.model == null || old.model.isEmpty() ? currentModel() : old.model;
        boolean search = old.webSearch;
        boolean think = old.deepThink || Prefs.MODEL_REASONER.equals(oldModel);
        String model = (search || hadAttachments) ? Prefs.MODEL_FLASH
                : (think ? Prefs.MODEL_REASONER : Prefs.MODEL_CHAT);
        webSearch = search;
        deepThink = think;
        prefs.setDeepThink(deepThink);
        prefs.setWebSearch(webSearch);
        conversation.model = model;
        refreshThinkingChip();
        refreshSearchChip();

        Message assistant = new Message(Message.ROLE_ASSISTANT);
        assistant.model = model;
        assistant.webSearch = webSearch;
        assistant.deepThink = deepThink;
        assistant.status = Message.STATUS_STREAMING;
        conversation.messages.add(assistant);
        streamMessage = assistant;
        store.touch(conversation);
        store.saveAsync();
        streaming = true;
        autoScroll = true;
        updateComposerState();
        renderConversation();
        scrollToBottom(false);
        beginStream(assistant);
    }

    private boolean scrollToBottomScheduled;
    private boolean pendingScrollAnimate;

    private final Runnable scrollToBottomRunnable = new Runnable() {
        @Override
        public void run() {
            scrollToBottomScheduled = false;
            if (chatScroll == null || messages == null) {
                return;
            }
            int target = Math.max(0, messages.getHeight() - chatScroll.getHeight());
            if (pendingScrollAnimate) {
                chatScroll.smoothScrollTo(0, target);
            } else {
                chatScroll.scrollTo(0, target);
            }
            pendingScrollAnimate = false;
        }
    };

    private void scrollToBottom(boolean animate) {
        if (chatScroll == null || messages == null) {
            return;
        }
        if (animate) {
            messages.removeCallbacks(scrollToBottomRunnable);
            scrollToBottomScheduled = false;
            pendingScrollAnimate = true;
        } else if (scrollToBottomScheduled) {
            return;
        }
        scrollToBottomScheduled = true;
        messages.post(scrollToBottomRunnable);
    }

    private void updateScrollState() {
        if (chatScroll == null || messages == null) {
            return;
        }
        int distance = messages.getHeight() - chatScroll.getScrollY() - chatScroll.getHeight();
        boolean atBottom = distance < dp(90);
        if (atBottom) {
            autoScroll = true;
        } else if (!streaming) {
            autoScroll = false;
        } else if (userTouchingChat && distance > dp(120)) {
            // Content growth must not cancel auto-follow; only a deliberate drag should.
            autoScroll = false;
        }
        if (scrollFab != null) {
            boolean show = !atBottom && chatScroll.getVisibility() == View.VISIBLE
                    && conversation != null && !conversation.isEmpty();
            scrollFab.setVisibility(show ? View.VISIBLE : View.GONE);
        }
    }

    // --------------------------------------------------------------------- drawer

    private void buildDrawer() {
        drawerScrim = new View(this);
        drawerScrim.setBackgroundColor(col(R.color.scrim));
        drawerScrim.setAlpha(0f);
        drawerScrim.setVisibility(View.GONE);
        drawerScrim.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                closeDrawer();
            }
        });
        root.addView(drawerScrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        int width = Math.min(dp(338), (int) (getResources().getDisplayMetrics().widthPixels * 0.84f));
        drawer = new LinearLayout(this);
        drawer.setOrientation(LinearLayout.VERTICAL);
        drawer.setBackgroundColor(col(R.color.drawer_bg));
        drawer.setElevation(dp(18));
        drawer.setTranslationX(-width);
        drawer.setVisibility(View.GONE);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                width, ViewGroup.LayoutParams.MATCH_PARENT);
        lp.gravity = Gravity.START;
        root.addView(drawer, lp);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(17), dp(10), dp(9), dp(6));
        LogoView logo = new LogoView(this);
        header.addView(logo, new LinearLayout.LayoutParams(dp(27), dp(27)));
        TextView title = Ui.medium(this, "LiteChat", 17f, col(R.color.text_primary));
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tp.leftMargin = dp(9);
        header.addView(title, tp);
        ImageButton close = Ui.iconButton(this, R.drawable.ic_close,
                col(R.color.text_secondary), "关闭菜单");
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                closeDrawer();
            }
        });
        header.addView(close, new LinearLayout.LayoutParams(dp(40), dp(40)));
        drawer.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(55)));

        LinearLayout newRow = new LinearLayout(this);
        newRow.setOrientation(LinearLayout.HORIZONTAL);
        newRow.setGravity(Gravity.CENTER_VERTICAL);
        newRow.setPadding(dp(14), dp(10), dp(14), dp(10));
        Ui.clickableRound(newRow, col(R.color.surface), dp(13),
                col(R.color.border), Math.max(1, dp(0.8f)),
                Ui.withAlpha(col(R.color.accent), 0.08f));
        ImageView plus = new ImageView(this);
        plus.setImageResource(R.drawable.ic_add);
        plus.setColorFilter(col(R.color.accent));
        newRow.addView(plus, new LinearLayout.LayoutParams(dp(17), dp(17)));
        TextView newLabel = Ui.medium(this, "新建对话", 13.5f, col(R.color.text_primary));
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        np.leftMargin = dp(9);
        newRow.addView(newLabel, np);
        newRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                newChat();
            }
        });
        LinearLayout.LayoutParams nrp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        nrp.leftMargin = dp(14);
        nrp.rightMargin = dp(14);
        nrp.topMargin = dp(8);
        drawer.addView(newRow, nrp);

        TextView recent = Ui.medium(this, "最近对话", 11f, col(R.color.text_tertiary));
        recent.setLetterSpacing(0.05f);
        recent.setPadding(dp(18), dp(16), dp(18), dp(4));
        drawer.addView(recent);

        ScrollView listScroll = new ScrollView(this);
        listScroll.setVerticalScrollBarEnabled(false);
        drawerList = new LinearLayout(this);
        drawerList.setOrientation(LinearLayout.VERTICAL);
        drawerList.setPadding(0, dp(4), 0, dp(8));
        listScroll.addView(drawerList, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        drawer.addView(listScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        View divider = new View(this);
        divider.setBackgroundColor(col(R.color.border));
        drawer.addView(divider, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.6f))));

        LinearLayout settingsRow = new LinearLayout(this);
        settingsRow.setOrientation(LinearLayout.HORIZONTAL);
        settingsRow.setGravity(Gravity.CENTER_VERTICAL);
        settingsRow.setPadding(dp(18), dp(12), dp(14), dp(9));
        settingsRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                closeDrawer();
                showSettings(false);
            }
        });
        ImageView gear = new ImageView(this);
        gear.setImageResource(R.drawable.ic_settings);
        gear.setColorFilter(col(R.color.text_secondary));
        settingsRow.addView(gear, new LinearLayout.LayoutParams(dp(17), dp(17)));
        TextView settingsLabel = Ui.medium(this, "设置", 13f, col(R.color.text_primary));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        slp.leftMargin = dp(9);
        settingsRow.addView(settingsLabel, slp);
        View dot = new View(this);
        dot.setBackground(Ui.round(prefs.apiKey().isEmpty()
                ? col(R.color.danger) : col(R.color.success), dp(3)));
        settingsRow.addView(dot, new LinearLayout.LayoutParams(dp(6), dp(6)));
        TextView status = Ui.text(this, prefs.apiKey().isEmpty() ? "未配置" : "已配置",
                10.5f, col(R.color.text_tertiary), Typeface.NORMAL);
        LinearLayout.LayoutParams stp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stp.leftMargin = dp(5);
        settingsRow.addView(status, stp);
        ImageView arrow = new ImageView(this);
        arrow.setImageResource(R.drawable.ic_chevron_right);
        arrow.setColorFilter(col(R.color.text_tertiary));
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(dp(14), dp(14));
        ap.leftMargin = dp(7);
        settingsRow.addView(arrow, ap);
        drawer.addView(settingsRow);

        TextView version = Ui.text(this, "LiteChat " + VERSION + " · 非官方 DeepSeek API 客户端",
                9.5f, col(R.color.text_tertiary), Typeface.NORMAL);
        version.setPadding(dp(18), 0, dp(18), dp(9));
        drawer.addView(version);
    }

    private void rebuildDrawer() {
        if (drawerList == null) {
            return;
        }
        drawerList.removeAllViews();
        if (store.all().isEmpty()) {
            TextView empty = Ui.text(this, "还没有对话", 12f,
                    col(R.color.text_tertiary), Typeface.NORMAL);
            empty.setPadding(dp(18), dp(18), dp(18), dp(18));
            drawerList.addView(empty);
            return;
        }
        for (final Conversation c : new ArrayList<>(store.all())) {
            boolean active = conversation != null && conversation.id.equals(c.id);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(11), dp(7), dp(5), dp(7));
            Ui.clickableRound(row, active ? col(R.color.accent_soft) : Color.TRANSPARENT,
                    dp(10), Ui.withAlpha(col(R.color.text_secondary), 0.07f));

            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            row.addView(texts, tp);
            TextView title = Ui.medium(this, c.title == null || c.title.isEmpty() ? "新对话" : c.title,
                    13f, active ? col(R.color.accent) : col(R.color.text_primary));
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            texts.addView(title);
            TextView meta = Ui.text(this, c.messages.size() + " 条 · " + Ui.compactTime(c.updatedAt),
                    10f, col(R.color.text_tertiary), Typeface.NORMAL);
            LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            mp.topMargin = dp(2);
            texts.addView(meta, mp);

            ImageButton delete = Ui.iconButton(this, R.drawable.ic_trash,
                    col(R.color.text_tertiary), "删除对话");
            delete.setPadding(dp(7), dp(7), dp(7), dp(7));
            delete.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    confirmDelete(c);
                }
            });
            row.addView(delete, new LinearLayout.LayoutParams(dp(30), dp(30)));

            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openConversation(c, true);
                }
            });
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rp.leftMargin = dp(8);
            rp.rightMargin = dp(8);
            rp.bottomMargin = dp(2);
            drawerList.addView(row, rp);
        }
    }

    private void rebuildDrawerIfOpen() {
        if (drawerOpen) {
            rebuildDrawer();
        }
    }

    private void confirmDelete(final Conversation c) {
        new AlertDialog.Builder(this)
                .setTitle("删除对话？")
                .setMessage("「" + Ui.oneLine(c.title, 20) + "」将被永久删除。")
                .setNegativeButton("取消", null)
                .setPositiveButton("删除", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        boolean wasCurrent = conversation != null && conversation.id.equals(c.id);
                        if (wasCurrent && streaming) {
                            stopStreaming(false);
                        }
                        store.delete(c.id);
                        if (wasCurrent) {
                            conversation = null;
                            showWelcome();
                        }
                        rebuildDrawer();
                    }
                })
                .show();
    }

    private void openDrawer() {
        if (drawerOpen || drawer == null || settingsOpen) {
            return;
        }
        drawerOpen = true;
        rebuildDrawer();
        drawerScrim.setVisibility(View.VISIBLE);
        drawerScrim.setAlpha(0f);
        drawer.setVisibility(View.VISIBLE);
        int drawerWidth = drawer.getWidth() > 0 ? drawer.getWidth()
                : Math.min(dp(338), (int) (getResources().getDisplayMetrics().widthPixels * 0.84f));
        drawer.setTranslationX(-drawerWidth);
        drawer.animate().cancel();
        drawer.animate().translationX(0f).setDuration(220)
                .setInterpolator(new DecelerateInterpolator()).start();
        drawerScrim.animate().cancel();
        drawerScrim.animate().alpha(1f).setDuration(200).start();
    }

    private void closeDrawer() {
        if (!drawerOpen || drawer == null) {
            return;
        }
        drawerOpen = false;
        int width = drawer.getWidth() > 0 ? drawer.getWidth()
                : Math.min(dp(338), (int) (getResources().getDisplayMetrics().widthPixels * 0.84f));
        drawer.animate().cancel();
        drawer.animate().translationX(-width).setDuration(190)
                .setInterpolator(new DecelerateInterpolator()).start();
        drawerScrim.animate().cancel();
        drawerScrim.animate().alpha(0f).setDuration(180)
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        if (!drawerOpen) {
                            drawer.setVisibility(View.GONE);
                            drawerScrim.setVisibility(View.GONE);
                        }
                    }
                }).start();
    }

    // --------------------------------------------------------------------- settings

    private void showSettings(boolean onboarding) {
        if (settingsOpen || isFinishing()) {
            return;
        }
        Ui.hideKeyboard(this);
        closeDrawer();
        settingsOnboarding = onboarding;
        settingsOpen = true;
        settingsGeneration++;
        final int generation = settingsGeneration;

        settingsOverlay = new FrameLayout(this);
        settingsOverlay.setClickable(true);
        settingsScrim = new View(this);
        settingsScrim.setBackgroundColor(col(R.color.scrim));
        settingsScrim.setAlpha(0f);
        settingsScrim.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dismissSettings(false);
            }
        });
        settingsOverlay.addView(settingsScrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        settingsSheet = new LinearLayout(this);
        settingsSheet.setOrientation(LinearLayout.VERTICAL);
        settingsSheet.setBackground(Ui.roundCorners(col(R.color.surface),
                dp(24), dp(24), 0, 0));
        settingsSheet.setElevation(dp(24));
        settingsSheet.setClickable(true);
        settingsSheet.setTranslationY(dp(38));
        settingsSheet.setAlpha(0f);

        View handle = new View(this);
        handle.setBackground(Ui.round(col(R.color.border_strong), dp(2)));
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(dp(36), dp(4));
        hp.gravity = Gravity.CENTER_HORIZONTAL;
        hp.topMargin = dp(9);
        settingsSheet.addView(handle, hp);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(20), dp(10), dp(10), dp(6));
        settingsTitle = Ui.medium(this, onboarding ? "连接 DeepSeek API" : "设置", 20f,
                col(R.color.text_primary));
        header.addView(settingsTitle, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageButton close = Ui.iconButton(this, R.drawable.ic_close,
                col(R.color.text_secondary), "关闭");
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dismissSettings(false);
            }
        });
        header.addView(close, new LinearLayout.LayoutParams(dp(40), dp(40)));
        settingsSheet.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        settingsScroll = new ScrollView(this);
        settingsScroll.setVerticalScrollBarEnabled(false);
        settingsScroll.setFillViewport(false);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(0), dp(20), dp(18));
        settingsScroll.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        settingsSheet.addView(settingsScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        if (onboarding) {
            content.addView(Ui.label(this,
                    "输入 DeepSeek 开放平台的 API Key，即可开始对话。Key 只保存在本机。",
                    12.5f, col(R.color.text_secondary)));
        } else {
            content.addView(Ui.label(this,
                    "配置 API 与对话偏好。重新连接后无需再次输入。",
                    12.5f, col(R.color.text_secondary)));
        }

        addSectionLabel(content, "API KEY", dp(18));
        LinearLayout keyRow = new LinearLayout(this);
        keyRow.setOrientation(LinearLayout.HORIZONTAL);
        keyRow.setGravity(Gravity.CENTER_VERTICAL);
        keyRow.setBackground(inputBackground(false));
        keyField = createInput(prefs.apiKey(), "sk-…", android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD, false);
        keyField.setBackground(null);
        keyField.setPadding(dp(12), dp(10), dp(4), dp(10));
        keyRow.addView(keyField, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        keyEye = Ui.iconButton(this, R.drawable.ic_eye_off,
                col(R.color.text_tertiary), "显示 API Key");
        keyEye.setPadding(dp(9), dp(9), dp(9), dp(9));
        keyEye.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean hidden = (keyField.getInputType()
                        & android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD) != 0;
                int selection = keyField.getSelectionEnd();
                keyField.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                        | (hidden ? android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                        : android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD));
                keyField.setSelection(Math.max(0, Math.min(selection, keyField.length())));
                keyEye.setImageResource(hidden ? R.drawable.ic_eye : R.drawable.ic_eye_off);
                keyEye.setContentDescription(hidden ? "隐藏 API Key" : "显示 API Key");
            }
        });
        keyRow.addView(keyEye, new LinearLayout.LayoutParams(dp(40), dp(44)));
        content.addView(keyRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        keyField.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                keyRow.setBackground(inputBackground(hasFocus));
                if (hasFocus) {
                    scrollSettingsTo(keyRow);
                }
            }
        });
        keyField.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (testResult != null) {
                    testResult.setVisibility(View.GONE);
                }
            }
        });

        TextView keyHelp = Ui.text(this, "在 platform.deepseek.com 创建，Key 仅保存在本机。",
                10.5f, col(R.color.text_tertiary), Typeface.NORMAL);
        LinearLayout.LayoutParams khp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        khp.topMargin = dp(6);
        content.addView(keyHelp, khp);
        TextView getKey = Ui.medium(this, "如何获取 API Key？", 11f, col(R.color.accent));
        LinearLayout.LayoutParams gkp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gkp.topMargin = dp(5);
        content.addView(getKey, gkp);
        getKey.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openUrl(API_KEY_URL);
            }
        });

        addSectionLabel(content, "API 地址", dp(18));
        baseField = createInput(prefs.baseUrl(), Prefs.DEFAULT_BASE,
                android.text.InputType.TYPE_CLASS_TEXT
                        | android.text.InputType.TYPE_TEXT_VARIATION_URI, false);
        content.addView(baseField, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        baseField.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                if (hasFocus) {
                    scrollSettingsTo(baseField);
                }
            }
        });
        baseField.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (testResult != null) {
                    testResult.setVisibility(View.GONE);
                }
            }
        });
        TextView baseHelp = Ui.text(this,
                "默认 https://api.deepseek.com。本地调试可使用 http://127.0.0.1:8787。",
                10.5f, col(R.color.text_tertiary), Typeface.NORMAL);
        LinearLayout.LayoutParams bhp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bhp.topMargin = dp(6);
        content.addView(baseHelp, bhp);

        LinearLayout testRow = new LinearLayout(this);
        testRow.setOrientation(LinearLayout.HORIZONTAL);
        testRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams trp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        trp.topMargin = dp(12);
        content.addView(testRow, trp);
        testButton = new TextView(this);
        testButton.setText("测试连接");
        testButton.setTextSize(12f);
        testButton.setTextColor(col(R.color.accent));
        testButton.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        testButton.setGravity(Gravity.CENTER);
        testButton.setPadding(dp(13), dp(8), dp(13), dp(8));
        Ui.clickableRound(testButton, Color.TRANSPARENT, dp(18),
                col(R.color.border_strong), Math.max(1, dp(0.8f)),
                Ui.withAlpha(col(R.color.accent), 0.08f));
        testRow.addView(testButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        testResult = Ui.text(this, "", 11f, col(R.color.text_secondary), Typeface.NORMAL);
        testResult.setVisibility(View.GONE);
        LinearLayout.LayoutParams trsp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        trsp.leftMargin = dp(10);
        testRow.addView(testResult, trsp);
        testResult.setMaxLines(3);
        testButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                testConnection(generation);
            }
        });

        if (!onboarding) {
            addSectionLabel(content, "对话偏好", dp(22));
            TextView promptLabel = Ui.medium(this, "系统提示词（可选）", 12f,
                    col(R.color.text_secondary));
            content.addView(promptLabel);
            promptField = createInput(prefs.systemPrompt(),
                    "例如：请用简洁、直接的中文回答，并在最后给出结论。",
                    android.text.InputType.TYPE_CLASS_TEXT
                            | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE, true);
            LinearLayout.LayoutParams pfp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            pfp.topMargin = dp(7);
            content.addView(promptField, pfp);
            TextView promptHelp = Ui.text(this,
                    "会作为 system 消息发送，影响之后的所有对话。",
                    10.5f, col(R.color.text_tertiary), Typeface.NORMAL);
            LinearLayout.LayoutParams php = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            php.topMargin = dp(5);
            content.addView(promptHelp, php);

            final CheckBox follow = new CheckBox(this);
            follow.setText("生成时自动跟随");
            follow.setTextSize(12.5f);
            follow.setTextColor(col(R.color.text_primary));
            follow.setChecked(autoFollow);
            int[][] states = new int[][]{
                    new int[]{android.R.attr.state_checked},
                    new int[]{}
            };
            follow.setButtonTintList(new android.content.res.ColorStateList(states,
                    new int[]{col(R.color.accent), col(R.color.text_tertiary)}));
            follow.setPadding(0, dp(4), 0, 0);
            follow.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    autoFollow = follow.isChecked();
                    prefs.setAutoFollow(autoFollow);
                }
            });
            content.addView(follow, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            TextView followHelp = Ui.text(this,
                    "默认关闭。开启后仅在用户没有按住屏幕时跟随到底部；上滑会停止跟随。",
                    10.5f, col(R.color.text_tertiary), Typeface.NORMAL);
            content.addView(followHelp);

            addSectionLabel(content, "用量限制", dp(18));
            limitWeeklyBox = new CheckBox(this);
            limitWeeklyBox.setText("按每周统计（关闭则按每日）");
            limitWeeklyBox.setTextSize(11.5f);
            limitWeeklyBox.setTextColor(col(R.color.text_secondary));
            limitWeeklyBox.setChecked(prefs.limitWeekly());
            content.addView(limitWeeklyBox);
            limitTokensField = createInput(prefs.limitTokens() == 0 ? "" :
                            String.valueOf(prefs.limitTokens()),
                    "Token 上限，0 或留空表示不限",
                    android.text.InputType.TYPE_CLASS_NUMBER, false);
            content.addView(limitTokensField);
            limitCnyField = createInput(prefs.limitCny() <= 0 ? "" :
                            String.format(Locale.CHINA, "%.2f", prefs.limitCny()),
                    "人民币上限（元），留空表示不限",
                    android.text.InputType.TYPE_CLASS_NUMBER
                            | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL, false);
            content.addView(limitCnyField);
            double[] periodUsage = periodUsage();
            TextView limitHelp = Ui.text(this,
                    "当前" + (prefs.limitWeekly() ? "本周" : "今日") + "已用 "
                            + formatTokens((long) periodUsage[0]) + " tokens · 约 "
                            + Pricing.formatCny(periodUsage[1])
                            + "。达到任一上限后会阻止新的请求；仅统计本机保留的对话。",
                    10.5f, col(R.color.text_tertiary), Typeface.NORMAL);
            LinearLayout.LayoutParams lhp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lhp.topMargin = dp(5);
            content.addView(limitHelp, lhp);

            addSectionLabel(content, "本地用量", dp(22));
            long currentTokens = store.tokensFor(conversation);
            long allTokens = store.tokensTotal();
            double currentCost = costForConversation(conversation);
            double allCost = costTotal();
            content.addView(Ui.label(this,
                    "当前对话：" + formatTokens(currentTokens) + " tokens · 约 "
                            + Pricing.formatCny(currentCost) + "\n"
                            + "全部本地对话：" + formatTokens(allTokens) + " tokens · 约 "
                            + Pricing.formatCny(allCost),
                    11.5f, col(R.color.text_secondary)));
            TextView usageHelp = Ui.text(this,
                    "按 API 返回的 usage 累计；费用按官方美元价 × 7.2 估算（Flash/Pro 峰谷价），"
                            + "不含文件解析费和汇率波动。删除对话后会相应减少。",
                    10.5f, col(R.color.text_tertiary), Typeface.NORMAL);
            LinearLayout.LayoutParams uhp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            uhp.topMargin = dp(5);
            content.addView(usageHelp, uhp);

            addSectionLabel(content, "数据", dp(22));
            LinearLayout exportRow = new LinearLayout(this);
            exportRow.setOrientation(LinearLayout.HORIZONTAL);
            exportRow.setGravity(Gravity.CENTER_VERTICAL);
            exportRow.setPadding(dp(12), dp(10), dp(12), dp(10));
            Ui.clickableRound(exportRow, col(R.color.surface_alt), dp(10),
                    Ui.withAlpha(col(R.color.accent), 0.08f));
            ImageView exportIcon = new ImageView(this);
            exportIcon.setImageResource(R.drawable.ic_file);
            exportIcon.setColorFilter(col(R.color.accent));
            exportRow.addView(exportIcon, new LinearLayout.LayoutParams(dp(15), dp(15)));
            LinearLayout exportTexts = new LinearLayout(this);
            exportTexts.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams etp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            etp.leftMargin = dp(8);
            exportRow.addView(exportTexts, etp);
            exportTexts.addView(Ui.medium(this, "保存当前对话到本地", 12.5f,
                    col(R.color.text_primary)));
            TextView exportSub = Ui.text(this, "Markdown 文件 · 通过系统文件选择器保存",
                    10f, col(R.color.text_tertiary), Typeface.NORMAL);
            LinearLayout.LayoutParams esp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            esp.topMargin = dp(2);
            exportTexts.addView(exportSub, esp);
            exportRow.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    exportCurrentConversation();
                }
            });
            content.addView(exportRow, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            View exportGap = new View(this);
            content.addView(exportGap, new LinearLayout.LayoutParams(1, dp(8)));

            LinearLayout clearRow = new LinearLayout(this);
            clearRow.setOrientation(LinearLayout.HORIZONTAL);
            clearRow.setGravity(Gravity.CENTER_VERTICAL);
            clearRow.setPadding(dp(12), dp(10), dp(12), dp(10));
            Ui.clickableRound(clearRow, col(R.color.danger_soft), dp(10),
                    Ui.withAlpha(col(R.color.danger), 0.08f));
            ImageView trash = new ImageView(this);
            trash.setImageResource(R.drawable.ic_trash);
            trash.setColorFilter(col(R.color.danger));
            clearRow.addView(trash, new LinearLayout.LayoutParams(dp(15), dp(15)));
            TextView clearLabel = Ui.medium(this, "清空全部对话", 12.5f, col(R.color.danger));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            clp.leftMargin = dp(8);
            clearRow.addView(clearLabel, clp);
            clearRow.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    confirmClearAll();
                }
            });
            content.addView(clearRow, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            addSectionLabel(content, "关于", dp(22));
            content.addView(Ui.label(this,
                    "LiteChat " + VERSION + " · 非官方 DeepSeek API 客户端\n"
                            + "对话记录与 API Key 只保存在本机；消息会发送到你配置的 API 地址。",
                    10.5f, col(R.color.text_tertiary)));
        }

        settingsFooter = new LinearLayout(this);
        settingsFooter.setOrientation(LinearLayout.HORIZONTAL);
        settingsFooter.setGravity(Gravity.CENTER_VERTICAL);
        settingsFooter.setPadding(dp(20), dp(10), dp(20), dp(10));
        settingsFooter.setBackgroundColor(col(R.color.surface));
        View topDivider = new View(this);
        topDivider.setBackgroundColor(col(R.color.border));
        LinearLayout footerWrap = new LinearLayout(this);
        footerWrap.setOrientation(LinearLayout.VERTICAL);
        footerWrap.setBackgroundColor(col(R.color.surface));
        footerWrap.addView(topDivider, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.6f))));
        footerWrap.addView(settingsFooter, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        settingsSheet.addView(footerWrap, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        if (onboarding) {
            TextView skip = textButton("稍后设置", col(R.color.text_secondary));
            skip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dismissSettings(false);
                }
            });
            settingsFooter.addView(skip, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(44)));
            TextView save = primaryButton("保存并开始");
            save.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    saveSettings();
                }
            });
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, dp(44), 1f);
            sp.leftMargin = dp(12);
            settingsFooter.addView(save, sp);
        } else {
            TextView cancel = textButton("取消", col(R.color.text_secondary));
            cancel.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dismissSettings(false);
                }
            });
            settingsFooter.addView(cancel, new LinearLayout.LayoutParams(0, dp(44), 0.7f));
            TextView save = primaryButton("保存");
            save.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    saveSettings();
                }
            });
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, dp(44), 1.3f);
            sp.leftMargin = dp(10);
            settingsFooter.addView(save, sp);
        }

        int initialWidth = Math.min(getResources().getDisplayMetrics().widthPixels, dp(560));
        FrameLayout.LayoutParams sheetParams = new FrameLayout.LayoutParams(
                initialWidth, dp(620));
        sheetParams.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        settingsOverlay.addView(settingsSheet, sheetParams);

        root.addView(settingsOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.post(new Runnable() {
            @Override
            public void run() {
                resizeSettingsSheet();
                if (settingsOverlay == null) {
                    return;
                }
                settingsScrim.animate().alpha(1f).setDuration(220).start();
                settingsSheet.animate().translationY(0f).alpha(1f)
                        .setDuration(260).setInterpolator(new DecelerateInterpolator()).start();
            }
        });
        root.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (settingsOpen) {
                    resizeSettingsSheet();
                }
            }
        }, 80);
    }

    private void addSectionLabel(LinearLayout parent, String text, int topMargin) {
        TextView label = Ui.medium(this, text, 10.5f, col(R.color.text_tertiary));
        label.setLetterSpacing(0.07f);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = topMargin;
        p.bottomMargin = dp(7);
        parent.addView(label, p);
    }

    private EditText createInput(String value, String hint, int inputType, boolean multiline) {
        EditText et = new EditText(this);
        et.setText(value);
        et.setHint(hint);
        et.setHintTextColor(col(R.color.text_tertiary));
        et.setTextColor(col(R.color.text_primary));
        et.setTextSize(14.5f);
        et.setTypeface(Typeface.create(multiline ? "sans-serif" : "monospace", Typeface.NORMAL));
        et.setBackground(inputBackground(false));
        et.setPadding(dp(12), dp(10), dp(12), dp(10));
        // setSingleLine() rewrites the input type, so apply it before the real one.
        et.setSingleLine(!multiline);
        et.setInputType(inputType);
        if (multiline) {
            et.setGravity(Gravity.TOP | Gravity.START);
            et.setMinHeight(dp(86));
            et.setMaxHeight(dp(160));
            et.setImeOptions(EditorInfo.IME_ACTION_NONE);
            et.setVerticalScrollBarEnabled(true);
        } else {
            et.setImeOptions(EditorInfo.IME_ACTION_NEXT);
        }
        et.setSelectAllOnFocus(false);
        return et;
    }

    private StateListDrawable inputBackground(boolean focused) {
        StateListDrawable d = new StateListDrawable();
        d.addState(new int[]{android.R.attr.state_focused},
                Ui.round(col(R.color.surface), dp(11),
                        col(R.color.accent), Math.max(1, dp(1.1f))));
        d.addState(new int[]{},
                Ui.round(col(R.color.surface_alt), dp(11),
                        focused ? col(R.color.accent) : col(R.color.border), Math.max(1, dp(0.8f))));
        return d;
    }

    private TextView textButton(String label, int color) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(13f);
        tv.setTextColor(color);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(12), 0, dp(12), 0);
        Ui.clickableRound(tv, Color.TRANSPARENT, dp(22),
                Ui.withAlpha(color, 0.08f));
        return tv;
    }

    private TextView primaryButton(String label) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(14f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tv.setTextColor(Ui.isDark(this) ? 0xFF10131A : Color.WHITE);
        tv.setGravity(Gravity.CENTER);
        Ui.clickableRound(tv, col(R.color.accent), dp(22),
                Ui.withAlpha(Ui.isDark(this) ? 0xFF10131A : Color.WHITE, 0.16f));
        return tv;
    }

    private void scrollSettingsTo(final View target) {
        if (settingsScroll == null) {
            return;
        }
        settingsScroll.post(new Runnable() {
            @Override
            public void run() {
                if (settingsScroll != null && target != null) {
                    settingsScroll.smoothScrollTo(0, Math.max(0, target.getTop() - dp(12)));
                }
            }
        });
    }

    private void testConnection(final int generation) {
        if (testingConnection) {
            return;
        }
        String key = keyField == null ? "" : keyField.getText().toString().trim();
        String base = baseField == null ? "" : baseField.getText().toString().trim();
        if (key.isEmpty()) {
            showTestResult(false, "请先填写 API Key。");
            return;
        }
        if (!validBaseUrl(base)) {
            showTestResult(false, "API 地址格式不正确。");
            return;
        }
        testingConnection = true;
        testButton.setEnabled(false);
        testButton.setAlpha(0.55f);
        showTestResult(true, "正在测试连接…");
        client.testConnection(key, Prefs.normalizeBase(base), new DeepSeekClient.TestListener() {
            @Override
            public void onResult(boolean ok, String message) {
                if (generation != settingsGeneration || !settingsOpen) {
                    return;
                }
                testingConnection = false;
                if (testButton != null) {
                    testButton.setEnabled(true);
                    testButton.setAlpha(1f);
                }
                showTestResult(ok, message);
            }
        });
    }

    private void showTestResult(boolean ok, String message) {
        if (testResult == null) {
            return;
        }
        testResult.setVisibility(View.VISIBLE);
        testResult.setText(message);
        testResult.setTextColor(ok ? col(R.color.success) : col(R.color.danger));
    }

    private boolean validBaseUrl(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return false;
        }
        try {
            URL url = new URL(Prefs.normalizeBase(raw));
            String protocol = url.getProtocol();
            return ("http".equalsIgnoreCase(protocol) || "https".equalsIgnoreCase(protocol))
                    && url.getHost() != null && !url.getHost().isEmpty();
        } catch (Exception e) {
            return false;
        }
    }

    private void saveSettings() {
        if (!settingsOpen) {
            return;
        }
        String key = keyField == null ? "" : keyField.getText().toString().trim();
        String base = baseField == null ? "" : baseField.getText().toString().trim();
        if (settingsOnboarding && key.isEmpty()) {
            showTestResult(false, "请填写 API Key，或选择“稍后设置”。");
            keyField.requestFocus();
            return;
        }
        if (!validBaseUrl(base)) {
            showTestResult(false, "API 地址格式不正确，应以 http:// 或 https:// 开头。");
            baseField.requestFocus();
            return;
        }
        prefs.setApiKey(key);
        prefs.setBaseUrl(base);
        if (promptField != null) {
            prefs.setSystemPrompt(promptField.getText().toString());
        }
        if (limitWeeklyBox != null) {
            prefs.setLimitWeekly(limitWeeklyBox.isChecked());
        }
        if (limitTokensField != null) {
            try {
                String v = limitTokensField.getText().toString().trim();
                prefs.setLimitTokens(v.isEmpty() ? 0 : Long.parseLong(v));
            } catch (Exception ignored) {
                prefs.setLimitTokens(0);
            }
        }
        if (limitCnyField != null) {
            try {
                String v = limitCnyField.getText().toString().trim();
                prefs.setLimitCny(v.isEmpty() ? 0 : Double.parseDouble(v));
            } catch (Exception ignored) {
                prefs.setLimitCny(0);
            }
        }
        prefs.setOnboarded(true);
        refreshApiBanner();
        String pending = pendingPrompt;
        pendingPrompt = null;
        dismissSettings(true);
        if (pending != null && !pending.isEmpty()) {
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    sendPrompt(pending);
                }
            }, 260);
        }
        rebuildDrawerIfOpen();
    }

    private void dismissSettings(boolean saved) {
        if (!settingsOpen || settingsOverlay == null) {
            return;
        }
        settingsOpen = false;
        settingsGeneration++;
        Ui.hideKeyboard(this);
        final FrameLayout overlay = settingsOverlay;
        final LinearLayout sheet = settingsSheet;
        final boolean wasOnboarding = settingsOnboarding;
        settingsOverlay = null;
        settingsSheet = null;
        settingsFooter = null;
        settingsScroll = null;
        keyField = null;
        baseField = null;
        promptField = null;
        keyEye = null;
        testResult = null;
        testButton = null;
        settingsTitle = null;
        testingConnection = false;
        settingsOnboarding = false;
        if (!saved && wasOnboarding) {
            prefs.setOnboarded(true);
            if (pendingPrompt != null) {
                final String pending = pendingPrompt;
                pendingPrompt = null;
                input.setText(pending);
                input.setSelection(input.length());
            }
        }
        if (settingsScrim != null) {
            settingsScrim.animate().alpha(0f).setDuration(160).start();
        }
        if (sheet != null) {
            sheet.animate().translationY(dp(46)).alpha(0f).setDuration(180)
                    .withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            if (overlay != null && overlay.getParent() != null) {
                                root.removeView(overlay);
                            }
                        }
                    }).start();
        } else if (overlay != null && overlay.getParent() != null) {
            root.removeView(overlay);
        }
        settingsScrim = null;
        updateComposerState();
    }

    private void resizeSettingsSheet() {
        if (settingsSheet == null) {
            return;
        }
        int rootHeight = root.getHeight() > 0 ? root.getHeight()
                : getResources().getDisplayMetrics().heightPixels;
        int rootWidth = root.getWidth() > 0 ? root.getWidth()
                : getResources().getDisplayMetrics().widthPixels;
        int maxHeight = (int) (rootHeight * 0.88f);
        int available = rootHeight - imeBottom - dp(12);

        // Size a short sheet to its natural content; only long settings pages scroll.
        int desired = 0;
        if (settingsScroll != null && settingsScroll.getChildCount() > 0
                && settingsSheet.getHeight() > 0 && settingsScroll.getHeight() > 0) {
            int contentHeight = settingsScroll.getChildAt(0).getMeasuredHeight();
            int chrome = settingsSheet.getHeight() - settingsScroll.getHeight();
            if (contentHeight > 0 && chrome > 0) {
                desired = chrome + contentHeight + dp(2);
            }
        }
        int height = desired > 0 ? desired : Math.min(maxHeight, available);
        height = Math.max(dp(300), Math.min(height, Math.min(maxHeight, available)));
        int width = Math.min(rootWidth, dp(560));

        ViewGroup.LayoutParams raw = settingsSheet.getLayoutParams();
        if (raw instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) raw;
            if (lp.height == height && lp.width == width && lp.bottomMargin == imeBottom) {
                return;
            }
            lp.width = width;
            lp.height = height;
            lp.bottomMargin = imeBottom;
            lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
            settingsSheet.setLayoutParams(lp);
        }
        if (settingsFooter != null) {
            int bottom = dp(10) + (imeBottom > 0 ? 0 : barsBottom);
            settingsFooter.setPadding(dp(20), dp(10), dp(20), bottom);
        }
    }

    private void confirmClearAll() {
        new AlertDialog.Builder(this)
                .setTitle("清空全部对话？")
                .setMessage("所有本地对话记录将被永久删除，此操作无法撤销。API Key 不会被删除。")
                .setNegativeButton("取消", null)
                .setPositiveButton("清空", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        if (streaming) {
                            stopStreaming(false);
                        }
                        store.clear();
                        conversation = null;
                        dismissSettings(true);
                        showWelcome();
                        updateComposerState();
                    }
                })
                .show();
    }

    private void openUrl(String url) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            startActivity(intent);
        } catch (Exception e) {
            Ui.toast(this, "无法打开浏览器");
        }
    }

    // --------------------------------------------------------------------- insets

    private void applyInsets(WindowInsets insets) {
        int top = 0;
        int left = 0;
        int right = 0;
        int ime = 0;
        int bars = 0;
        if (Build.VERSION.SDK_INT >= 30) {
            Insets system = insets.getInsets(WindowInsets.Type.systemBars());
            Insets cutout = insets.getInsets(WindowInsets.Type.displayCutout());
            Insets imeInsets = insets.getInsets(WindowInsets.Type.ime());
            top = Math.max(system.top, cutout.top);
            left = Math.max(system.left, cutout.left);
            right = Math.max(system.right, cutout.right);
            bars = system.bottom;
            ime = insets.isVisible(WindowInsets.Type.ime()) ? imeInsets.bottom : 0;
        } else {
            top = insets.getSystemWindowInsetTop();
            left = insets.getSystemWindowInsetLeft();
            right = insets.getSystemWindowInsetRight();
            bars = insets.getSystemWindowInsetBottom();
        }
        int bottom = Math.max(bars, ime);
        insetTop = top;
        barsBottom = bars;
        imeBottom = ime;
        bottomInset = bottom;

        contentRoot.setPadding(left, top, right, 0);
        bottomArea.setPadding(dp(12), dp(8), dp(12), dp(5) + bottom);
        if (drawer != null) {
            drawer.setPadding(0, top + dp(7), 0, bars + dp(6));
        }
        resizeSettingsSheet();
        if (ime > 0 && autoScroll) {
            chatScroll.post(new Runnable() {
                @Override
                public void run() {
                    scrollToBottom(false);
                }
            });
        }
    }

    private void updateSettingsSheetInsets() {
        resizeSettingsSheet();
    }

    // --------------------------------------------------------------------- lifecycle

    @Override
    protected void onPause() {
        super.onPause();
        if (store != null) {
            store.saveNow();
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (store != null) {
            store.saveNow();
        }
    }

    @Override
    protected void onDestroy() {
        cancelPendingUploads();
        fileExecutor.shutdownNow();
        handler.removeCallbacksAndMessages(null);
        if (streaming) {
            if (streamMessage != null && streamMessage.status == Message.STATUS_STREAMING) {
                streamMessage.status = Message.STATUS_STOPPED;
            }
            if (currentCall != null) {
                currentCall.cancel();
                currentCall = null;
            }
            if (store != null) {
                store.saveNow();
            }
        }
        super.onDestroy();
    }

    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent event) {
        int action = event.getActionMasked();
        if (action == android.view.MotionEvent.ACTION_DOWN) {
            swipeStartX = event.getX();
            swipeStartY = event.getY();
            swipeCandidate = !drawerOpen && !settingsOpen;
        } else if (action == android.view.MotionEvent.ACTION_MOVE && swipeCandidate) {
            float dx = event.getX() - swipeStartX;
            float dy = event.getY() - swipeStartY;
            if (dx > dp(80) && dx > Math.abs(dy) * 1.6f) {
                swipeCandidate = false;
                openDrawer();
            }
        } else if (action == android.view.MotionEvent.ACTION_UP
                || action == android.view.MotionEvent.ACTION_CANCEL) {
            swipeCandidate = false;
        }
        return super.dispatchTouchEvent(event);
    }

    @Override
    public void onBackPressed() {
        if (settingsOpen) {
            dismissSettings(false);
            return;
        }
        if (drawerOpen) {
            closeDrawer();
            return;
        }
        if (uploading || preparingAttachments) {
            cancelPendingUploads();
            updateComposerState();
            return;
        }
        if (streaming) {
            stopStreaming(true);
            return;
        }
        super.onBackPressed();
    }

    private static class ChatScrollView extends ScrollView {
        interface OnUserTouchListener {
            void onUserTouch(boolean touching);
        }

        private OnUserTouchListener userTouchListener;

        ChatScrollView(android.content.Context context) {
            super(context);
        }

        void setOnUserTouchListener(OnUserTouchListener listener) {
            userTouchListener = listener;
        }

        private void reportTouch(android.view.MotionEvent event) {
            if (userTouchListener == null) {
                return;
            }
            int action = event.getActionMasked();
            if (action == android.view.MotionEvent.ACTION_DOWN) {
                userTouchListener.onUserTouch(true);
            } else if (action == android.view.MotionEvent.ACTION_UP
                    || action == android.view.MotionEvent.ACTION_CANCEL) {
                userTouchListener.onUserTouch(false);
            }
        }

        @Override
        public boolean onInterceptTouchEvent(android.view.MotionEvent event) {
            reportTouch(event);
            return super.onInterceptTouchEvent(event);
        }

        @Override
        public boolean onTouchEvent(android.view.MotionEvent event) {
            reportTouch(event);
            return super.onTouchEvent(event);
        }
    }

    // --------------------------------------------------------------------- tiny helpers

    private int dp(float value) {
        return Ui.dp(this, value);
    }

    private int col(int res) {
        return getColor(res);
    }

    private String formatTokens(long value) {
        return NumberFormat.getIntegerInstance(Locale.CHINA).format(Math.max(0, value));
    }

    private View space(int heightDp) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(heightDp)));
        return v;
    }

    /** GradientDrawable + border convenience used by cards. */
    private static final class GradientDrawableFactory {
        static void background(View view, int fill, int stroke, int radius) {
            view.setBackground(Ui.round(fill, radius, stroke, Math.max(1,
                    (int) (view.getResources().getDisplayMetrics().density * 0.8f))));
        }
    }
}
