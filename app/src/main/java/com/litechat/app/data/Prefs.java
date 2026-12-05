package com.litechat.app.data;

import android.content.Context;
import android.content.SharedPreferences;

/** Local, non-exported configuration. The API key never leaves this device except to the chosen API. */
public final class Prefs {
    private static final String FILE = "litechat";
    private static final String KEY_API = "api_key";
    private static final String KEY_BASE = "base_url";
    private static final String KEY_PROMPT = "system_prompt";
    private static final String KEY_DEEP = "deep_think";
    private static final String KEY_SEARCH = "web_search";
    private static final String KEY_AUTO_FOLLOW = "auto_follow";
    private static final String KEY_LIMIT_TOKENS = "limit_tokens";
    private static final String KEY_LIMIT_CNY = "limit_cny";
    private static final String KEY_LIMIT_WEEKLY = "limit_weekly";
    private static final String KEY_ONBOARDED = "onboarded";

    public static final String DEFAULT_BASE = "https://api.deepseek.com";
    public static final String MODEL_CHAT = "deepseek-chat";
    public static final String MODEL_REASONER = "deepseek-reasoner";
    public static final String MODEL_FLASH = "deepseek-flash";

    private final SharedPreferences sp;

    public Prefs(Context context) {
        sp = context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public String apiKey() {
        return sp.getString(KEY_API, "").trim();
    }

    public void setApiKey(String value) {
        sp.edit().putString(KEY_API, value == null ? "" : value.trim()).apply();
    }

    public String baseUrl() {
        String v = sp.getString(KEY_BASE, DEFAULT_BASE);
        if (v == null || v.trim().isEmpty()) {
            return DEFAULT_BASE;
        }
        return normalizeBase(v.trim());
    }

    public void setBaseUrl(String value) {
        String v = value == null ? "" : value.trim();
        if (v.isEmpty()) {
            v = DEFAULT_BASE;
        }
        sp.edit().putString(KEY_BASE, normalizeBase(v)).apply();
    }

    public String systemPrompt() {
        return sp.getString(KEY_PROMPT, "");
    }

    public void setSystemPrompt(String value) {
        sp.edit().putString(KEY_PROMPT, value == null ? "" : value.trim()).apply();
    }

    public boolean deepThink() {
        return sp.getBoolean(KEY_DEEP, false);
    }

    public void setDeepThink(boolean value) {
        sp.edit().putBoolean(KEY_DEEP, value).apply();
    }

    public boolean webSearch() {
        return sp.getBoolean(KEY_SEARCH, false);
    }

    public void setWebSearch(boolean value) {
        sp.edit().putBoolean(KEY_SEARCH, value).apply();
    }

    public boolean autoFollow() {
        return sp.getBoolean(KEY_AUTO_FOLLOW, false);
    }

    public void setAutoFollow(boolean value) {
        sp.edit().putBoolean(KEY_AUTO_FOLLOW, value).apply();
    }

    public long limitTokens() {
        return Math.max(0, sp.getLong(KEY_LIMIT_TOKENS, 0));
    }

    public void setLimitTokens(long value) {
        sp.edit().putLong(KEY_LIMIT_TOKENS, Math.max(0, value)).apply();
    }

    public double limitCny() {
        return Math.max(0, Double.longBitsToDouble(sp.getLong(KEY_LIMIT_CNY,
                Double.doubleToLongBits(0))));
    }

    public void setLimitCny(double value) {
        sp.edit().putLong(KEY_LIMIT_CNY,
                Double.doubleToLongBits(Math.max(0, value))).apply();
    }

    public boolean limitWeekly() {
        return sp.getBoolean(KEY_LIMIT_WEEKLY, false);
    }

    public void setLimitWeekly(boolean value) {
        sp.edit().putBoolean(KEY_LIMIT_WEEKLY, value).apply();
    }

    public boolean onboarded() {
        return sp.getBoolean(KEY_ONBOARDED, false);
    }

    public void setOnboarded(boolean value) {
        sp.edit().putBoolean(KEY_ONBOARDED, value).apply();
    }

    public static String normalizeBase(String raw) {
        String base = raw.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        if (base.endsWith("/chat/completions")) {
            base = base.substring(0, base.length() - "/chat/completions".length());
        }
        return base.isEmpty() ? DEFAULT_BASE : base;
    }

    public String endpoint(String suffix) {
        return baseUrl() + suffix;
    }

    public String chatEndpoint() {
        return endpoint("/chat/completions");
    }

    public String modelsEndpoint() {
        return endpoint("/models");
    }
}
