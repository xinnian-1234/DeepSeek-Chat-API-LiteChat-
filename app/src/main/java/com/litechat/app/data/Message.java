package com.litechat.app.data;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** A single message. Reasoning is displayed but never sent back as visible content. */
public class Message {
    public static final String ROLE_USER = "user";
    public static final String ROLE_ASSISTANT = "assistant";

    public static final int STATUS_COMPLETE = 0;
    public static final int STATUS_STREAMING = 1;
    public static final int STATUS_STOPPED = 2;
    public static final int STATUS_ERROR = 3;

    public String id;
    public String role;
    public String content = "";
    public String reasoning = "";
    public String model = "";
    public long createdAt;
    public int status = STATUS_COMPLETE;
    public String error = "";
    public int promptTokens;
    public int completionTokens;
    public int cachedTokens;
    public int totalTokens;
    public long reasoningMs;
    public boolean webSearch;
    public boolean deepThink;
    /** Transient label shown while the server is searching. */
    public String searchStatus = "";
    public final List<Source> sources = new ArrayList<>();
    public final List<Attachment> attachments = new ArrayList<>();

    public Message(String role) {
        this.id = UUID.randomUUID().toString();
        this.role = role;
        this.createdAt = System.currentTimeMillis();
    }

    public boolean isUser() {
        return ROLE_USER.equals(role);
    }

    public boolean isStreaming() {
        return status == STATUS_STREAMING;
    }

    public boolean hasReasoning() {
        return reasoning != null && !reasoning.trim().isEmpty();
    }

    public boolean hasSources() {
        return !sources.isEmpty();
    }

    public boolean hasAttachments() {
        return !attachments.isEmpty();
    }

    public boolean hasUsage() {
        return totalTokens > 0 || promptTokens > 0 || completionTokens > 0;
    }

    public int effectiveTotalTokens() {
        if (totalTokens > 0) {
            return totalTokens;
        }
        return Math.max(0, promptTokens) + Math.max(0, completionTokens);
    }

    /** Adds a source, de-duplicating by URL and filling in missing display fields. */
    public void addSource(Source source) {
        if (source == null || source.url == null || source.url.trim().isEmpty()) {
            return;
        }
        String url = source.url.trim();
        for (Source existing : sources) {
            if (url.equalsIgnoreCase(existing.url)) {
                if ((existing.title == null || existing.title.isEmpty()
                        || existing.title.equals(existing.url)) && source.title != null
                        && !source.title.isEmpty()) {
                    existing.title = source.title;
                }
                if ((existing.siteName == null || existing.siteName.isEmpty())
                        && source.siteName != null && !source.siteName.isEmpty()) {
                    existing.siteName = source.siteName;
                }
                return;
            }
        }
        Source copy = new Source(url, source.title, source.siteName);
        sources.add(copy);
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("role", role);
        o.put("content", content == null ? "" : content);
        o.put("reasoning", reasoning == null ? "" : reasoning);
        o.put("model", model == null ? "" : model);
        o.put("createdAt", createdAt);
        o.put("status", status);
        o.put("error", error == null ? "" : error);
        o.put("promptTokens", promptTokens);
        o.put("completionTokens", completionTokens);
        o.put("cachedTokens", cachedTokens);
        o.put("totalTokens", totalTokens);
        o.put("reasoningMs", reasoningMs);
        o.put("webSearch", webSearch);
        o.put("deepThink", deepThink);
        JSONArray arr = new JSONArray();
        for (Source s : sources) {
            arr.put(s.toJson());
        }
        o.put("sources", arr);
        JSONArray files = new JSONArray();
        for (Attachment a : attachments) {
            files.put(a.toJson());
        }
        o.put("attachments", files);
        return o;
    }

    public static Message fromJson(JSONObject o) {
        Message m = new Message(o.optString("role", ROLE_USER));
        m.id = o.optString("id", m.id);
        m.content = o.optString("content", "");
        m.reasoning = o.optString("reasoning", "");
        m.model = o.optString("model", "");
        m.createdAt = o.optLong("createdAt", m.createdAt);
        m.status = o.optInt("status", STATUS_COMPLETE);
        if (m.status == STATUS_STREAMING) {
            m.status = STATUS_STOPPED;
        }
        m.error = o.optString("error", "");
        m.promptTokens = o.optInt("promptTokens", 0);
        m.completionTokens = o.optInt("completionTokens", 0);
        m.cachedTokens = o.optInt("cachedTokens", 0);
        m.totalTokens = o.optInt("totalTokens", 0);
        m.reasoningMs = o.optLong("reasoningMs", 0);
        m.webSearch = o.optBoolean("webSearch", false);
        m.deepThink = o.has("deepThink")
                ? o.optBoolean("deepThink", false)
                : Prefs.MODEL_REASONER.equals(m.model);
        JSONArray arr = o.optJSONArray("sources");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject so = arr.optJSONObject(i);
                if (so != null) {
                    m.addSource(Source.fromJson(so));
                }
            }
        }
        JSONArray files = o.optJSONArray("attachments");
        if (files != null) {
            for (int i = 0; i < files.length(); i++) {
                JSONObject fo = files.optJSONObject(i);
                if (fo != null) {
                    m.attachments.add(Attachment.fromJson(fo));
                }
            }
        }
        return m;
    }

    public static final class Source {
        public String url;
        public String title;
        public String siteName;

        public Source(String url, String title, String siteName) {
            this.url = url;
            this.title = title == null ? "" : title;
            this.siteName = siteName == null ? "" : siteName;
        }

        public JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject();
            o.put("url", url);
            o.put("title", title);
            o.put("siteName", siteName);
            return o;
        }

        public static Source fromJson(JSONObject o) {
            return new Source(o.optString("url", ""), o.optString("title", ""),
                    o.optString("siteName", ""));
        }
    }
}
