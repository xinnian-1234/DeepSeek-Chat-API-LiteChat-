package com.litechat.app.util;

import com.litechat.app.data.Message;
import com.litechat.app.data.Prefs;

import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Rough CNY estimate from the provider's published USD token prices.
 *
 * DeepSeek peak hours: 01:00-04:00 and 06:00-10:00 UTC, Monday-Friday.
 * Chinese public holidays are not modelled. The USD/CNY rate is a fixed estimate.
 * Search tool calls are free since 2026-11-18; file parsing pages are not included.
 */
public final class Pricing {
    private static final double USD_CNY = 7.2;
    private static final double FLASH_HIT = 0.006;
    private static final double FLASH_MISS = 0.30;
    private static final double FLASH_OUT = 1.20;
    private static final double PRO_HIT = 0.044;
    private static final double PRO_MISS = 1.32;
    private static final double PRO_OUT = 3.96;

    private Pricing() {}

    public static double estimateCny(Message message) {
        if (message == null) {
            return 0;
        }
        return estimateCny(message.createdAt, message.model, message.promptTokens,
                message.completionTokens, message.cachedTokens);
    }

    public static double estimateCny(long createdAt, String model, long prompt,
                                     long completion, long cached) {
        boolean pro = Prefs.MODEL_REASONER.equals(model);
        boolean peak = isPeak(createdAt);
        double factor = peak ? 1.0 : 0.5;
        double hit = (pro ? PRO_HIT : FLASH_HIT) * factor;
        double miss = (pro ? PRO_MISS : FLASH_MISS) * factor;
        double out = (pro ? PRO_OUT : FLASH_OUT) * factor;
        long cachedTokens = Math.max(0, Math.min(cached, prompt));
        long missTokens = Math.max(0, prompt - cachedTokens);
        long outputTokens = Math.max(0, completion);
        double usd = (cachedTokens * hit + missTokens * miss + outputTokens * out) / 1_000_000.0;
        return usd * USD_CNY;
    }

    public static String formatCny(double value) {
        if (value <= 0) {
            return "¥0";
        }
        if (value < 0.01) {
            return String.format(Locale.CHINA, "¥%.5f", value);
        }
        if (value < 1) {
            return String.format(Locale.CHINA, "¥%.4f", value);
        }
        return String.format(Locale.CHINA, "¥%.2f", value);
    }

    public static String rateLabel(long createdAt, String model) {
        boolean pro = Prefs.MODEL_REASONER.equals(model);
        return (pro ? "Pro" : "Flash") + (isPeak(createdAt) ? " · 峰时" : " · 谷时");
    }

    private static boolean isPeak(long epochMillis) {
        if (epochMillis <= 0) {
            epochMillis = System.currentTimeMillis();
        }
        Calendar calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        calendar.setTimeInMillis(epochMillis);
        int day = calendar.get(Calendar.DAY_OF_WEEK);
        if (day == Calendar.SATURDAY || day == Calendar.SUNDAY) {
            return false;
        }
        int hour = calendar.get(Calendar.HOUR_OF_DAY);
        return (hour >= 1 && hour < 4) || (hour >= 6 && hour < 10);
    }
}
