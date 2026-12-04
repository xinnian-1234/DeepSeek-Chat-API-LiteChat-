package com.litechat.app.net;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.litechat.app.data.Attachment;
import com.litechat.app.data.Message;
import com.litechat.app.data.Prefs;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.net.ssl.SSLException;

/**
 * Minimal streaming client for the OpenAI-compatible DeepSeek chat API.
 * Uses only HttpURLConnection so the APK needs no third-party runtime libraries.
 */
public final class DeepSeekClient {
    private static final String TAG = "DeepSeekClient";
    private static final int CONNECT_TIMEOUT = 30_000;
    private static final int READ_TIMEOUT = 180_000;
    private static final ExecutorService POOL = Executors.newCachedThreadPool();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    public interface Listener {
        void onReasoning(String delta);

        void onContent(String delta);

        void onSearchStatus(String status);

        void onSource(Source source);

        void onComplete(Usage usage, String finishReason);

        void onError(String message, int httpCode);
    }

    public interface TestListener {
        void onResult(boolean ok, String message);
    }

    public interface UploadListener {
        void onSuccess(String fileId);

        void onError(String message);
    }

    public static final class Usage {
        public int promptTokens;
        public int completionTokens;
        public int cachedTokens;
        public int totalTokens;

        public int effectiveTotal() {
            if (totalTokens > 0) {
                return totalTokens;
            }
            return Math.max(0, promptTokens) + Math.max(0, completionTokens);
        }
    }

    /** A web result or citation shown under an answer. */
    public static final class Source {
        public final String url;
        public final String title;
        public final String siteName;

        public Source(String url, String title, String siteName) {
            this.url = url == null ? "" : url;
            this.title = title == null ? "" : title;
            this.siteName = siteName == null ? "" : siteName;
        }
    }

    public static final class Call {
        private final AtomicBoolean cancelled = new AtomicBoolean(false);
        private volatile HttpURLConnection connection;

        public void cancel() {
            cancelled.set(true);
            HttpURLConnection c = connection;
            if (c != null) {
                try {
                    c.disconnect();
                } catch (Exception ignored) {
                }
            }
        }

        public boolean isCancelled() {
            return cancelled.get();
        }
    }

    public Call send(String apiKey, String baseUrl, String model, String systemPrompt,
                     List<Message> history, boolean webSearch, boolean deepThink,
                     final Listener listener) {
        final Call call = new Call();
        final String key = apiKey == null ? "" : apiKey.trim();
        final String base = trimSlash(baseUrl);
        final String mdl = model == null || model.isEmpty() ? Prefs.MODEL_CHAT : model;
        final String system = systemPrompt == null ? "" : systemPrompt.trim();
        final JSONArray messages = buildMessages(system, history, webSearch);
        final boolean search = webSearch;
        final boolean thinking = deepThink;
        POOL.execute(new Runnable() {
            @Override
            public void run() {
                stream(call, key, base, mdl, search, thinking, messages, listener);
            }
        });
        return call;
    }

    public Call uploadFile(String apiKey, String baseUrl, File file, String filename,
                           String mime, String purpose, final UploadListener listener) {
        final Call call = new Call();
        final String key = apiKey == null ? "" : apiKey.trim();
        final String base = trimSlash(baseUrl);
        final String safeMime = mime == null || mime.isEmpty()
                ? "application/octet-stream" : mime;
        final String safeName = escapeFilename(filename);
        final String safePurpose = purpose == null ? "user_data" : purpose;
        POOL.execute(new Runnable() {
            @Override
            public void run() {
                HttpURLConnection conn = null;
                try {
                    if (call.isCancelled()) {
                        return;
                    }
                    if (key.isEmpty()) {
                        postUploadError(call, listener, "尚未配置 API Key，请先前往设置填写。");
                        return;
                    }
                    if (file == null || !file.isFile()) {
                        postUploadError(call, listener, "附件文件不存在。");
                        return;
                    }
                    String boundary = "----LiteChat" + UUID.randomUUID().toString().replace("-", "");
                    String head = "--" + boundary + "\r\n"
                            + "Content-Disposition: form-data; name=\"purpose\"\r\n\r\n"
                            + safePurpose + "\r\n"
                            + "--" + boundary + "\r\n"
                            + "Content-Disposition: form-data; name=\"file\"; filename=\""
                            + safeName + "\"\r\n"
                            + "Content-Type: " + safeMime + "\r\n\r\n";
                    String tail = "\r\n--" + boundary + "--\r\n";
                    byte[] headBytes = head.getBytes(StandardCharsets.UTF_8);
                    byte[] tailBytes = tail.getBytes(StandardCharsets.UTF_8);
                    long length = headBytes.length + file.length() + tailBytes.length;

                    URL url = new URL(base + "/files");
                    conn = (HttpURLConnection) url.openConnection();
                    call.connection = conn;
                    conn.setRequestMethod("POST");
                    conn.setConnectTimeout(CONNECT_TIMEOUT);
                    conn.setReadTimeout(300_000);
                    conn.setDoOutput(true);
                    conn.setFixedLengthStreamingMode(length);
                    conn.setRequestProperty("Content-Type",
                            "multipart/form-data; boundary=" + boundary);
                    conn.setRequestProperty("Accept", "application/json");
                    conn.setRequestProperty("Authorization", "Bearer " + key);
                    conn.setRequestProperty("User-Agent", "LiteChat/1.2 (Android)");

                    OutputStream out = conn.getOutputStream();
                    out.write(headBytes);
                    FileInputStream in = new FileInputStream(file);
                    byte[] buffer = new byte[16 * 1024];
                    int read;
                    while (!call.isCancelled() && (read = in.read(buffer)) != -1) {
                        out.write(buffer, 0, read);
                    }
                    in.close();
                    out.write(tailBytes);
                    out.flush();
                    out.close();
                    if (call.isCancelled()) {
                        return;
                    }

                    int code = conn.getResponseCode();
                    String response = readAll(code >= 200 && code < 300
                            ? conn.getInputStream() : conn.getErrorStream(), 64 * 1024);
                    if (code < 200 || code >= 300) {
                        postUploadError(call, listener, httpMessage(code, extractError(response)));
                        return;
                    }
                    JSONObject obj = new JSONObject(response);
                    String id = obj.optString("id", "");
                    if (id.isEmpty()) {
                        postUploadError(call, listener, "文件上传成功，但服务端没有返回 file_id。");
                        return;
                    }
                    final String fileId = id;
                    MAIN.post(new Runnable() {
                        @Override
                        public void run() {
                            if (!call.isCancelled()) {
                                listener.onSuccess(fileId);
                            }
                        }
                    });
                } catch (SocketTimeoutException e) {
                    postUploadError(call, listener, "文件上传或解析超时，请稍后重试。");
                } catch (UnknownHostException e) {
                    postUploadError(call, listener, "无法解析服务器地址，请检查网络。");
                } catch (SSLException e) {
                    postUploadError(call, listener, "安全连接失败，请检查网络环境。");
                } catch (IOException e) {
                    if (!call.isCancelled()) {
                        Log.w(TAG, "upload error", e);
                        postUploadError(call, listener, "文件上传失败，请检查网络后重试。");
                    }
                } catch (Exception e) {
                    if (!call.isCancelled()) {
                        Log.e(TAG, "upload error", e);
                        postUploadError(call, listener, "文件上传失败：" + shortMessage(e));
                    }
                } finally {
                    if (conn != null) {
                        conn.disconnect();
                    }
                }
            }
        });
        return call;
    }

    private static String escapeFilename(String name) {
        String n = name == null || name.trim().isEmpty() ? "attachment" : name.trim();
        n = n.replace("\\", "_").replace("\"", "_")
                .replace("\r", "").replace("\n", "");
        return n.length() > 180 ? n.substring(0, 180) : n;
    }

    private void postUploadError(final Call call, final UploadListener listener,
                                 final String message) {
        if (call.isCancelled()) {
            return;
        }
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                if (!call.isCancelled()) {
                    listener.onError(message);
                }
            }
        });
    }

    private void stream(Call call, String key, String base, String model, boolean webSearch,
                        boolean deepThink, JSONArray messages, final Listener listener) {
        HttpURLConnection conn = null;
        try {
            if (call.isCancelled()) {
                return;
            }
            if (key.isEmpty()) {
                deliverError(call, listener, "尚未配置 API Key，请先前往设置填写。", 0);
                return;
            }
            URL url = new URL(base + "/chat/completions");
            if (!"https".equalsIgnoreCase(url.getProtocol())
                    && !"http".equalsIgnoreCase(url.getProtocol())) {
                deliverError(call, listener, "API 地址必须以 https:// 或 http:// 开头。", 0);
                return;
            }
            JSONObject body = new JSONObject();
            body.put("model", model);
            body.put("messages", messages);
            body.put("stream", true);
            body.put("max_tokens", 8192);
            JSONObject streamOptions = new JSONObject();
            streamOptions.put("include_usage", true);
            body.put("stream_options", streamOptions);
            if (webSearch) {
                // Server-side search/fetch tools; the model decides whether to use them.
                JSONArray tools = new JSONArray();
                JSONObject search = new JSONObject();
                search.put("type", "deepseek_web_search");
                tools.put(search);
                body.put("tools", tools);
            }
            if (webSearch || Prefs.MODEL_FLASH.equals(model)) {
                JSONObject thinking = new JSONObject();
                thinking.put("type", deepThink ? "enabled" : "disabled");
                body.put("thinking", thinking);
            }
            byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);

            conn = (HttpURLConnection) url.openConnection();
            call.connection = conn;
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(CONNECT_TIMEOUT);
            conn.setReadTimeout(READ_TIMEOUT);
            conn.setDoOutput(true);
            conn.setFixedLengthStreamingMode(bytes.length);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            conn.setRequestProperty("Accept", "text/event-stream");
            conn.setRequestProperty("Authorization", "Bearer " + key);
            conn.setRequestProperty("User-Agent", "LiteChat/1.1 (Android)");
            conn.setRequestProperty("Cache-Control", "no-cache");

            OutputStream out = conn.getOutputStream();
            out.write(bytes);
            out.flush();
            out.close();
            if (call.isCancelled()) {
                return;
            }

            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                String bodyText = readAll(conn.getErrorStream(), 32 * 1024);
                String detail = extractError(bodyText);
                deliverError(call, listener, httpMessage(code, detail), code);
                return;
            }

            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
            StringBuilder event = new StringBuilder();
            final Usage usage = new Usage();
            final String[] finishReason = new String[]{"stop"};
            String line;
            boolean done = false;
            boolean failed = false;
            while (!call.isCancelled() && (line = reader.readLine()) != null) {
                if (line.isEmpty()) {
                    if (event.length() > 0) {
                        int result = dispatchEvent(call, event.toString(), listener, usage, finishReason);
                        if (result == EVENT_DONE) {
                            done = true;
                            break;
                        }
                        if (result == EVENT_ERROR) {
                            failed = true;
                            break;
                        }
                        event.setLength(0);
                    }
                    continue;
                }
                if (line.startsWith(":")) {
                    continue;
                }
                if (line.startsWith("data:")) {
                    String data = line.substring(5);
                    if (data.startsWith(" ")) {
                        data = data.substring(1);
                    }
                    if (event.length() > 0) {
                        event.append('\n');
                    }
                    event.append(data);
                }
                // event:, id:, retry: and unknown fields are intentionally ignored
            }
            if (!call.isCancelled() && !done && !failed && event.length() > 0) {
                if (dispatchEvent(call, event.toString(), listener, usage, finishReason) == EVENT_ERROR) {
                    failed = true;
                }
            }
            reader.close();
            if (!call.isCancelled() && !failed) {
                MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        listener.onComplete(usage, finishReason[0]);
                    }
                });
            }
        } catch (SocketTimeoutException e) {
            deliverError(call, listener, "请求超时，请检查网络后重试。", 0);
        } catch (UnknownHostException e) {
            deliverError(call, listener, "无法解析服务器地址，请检查 API 地址或网络。", 0);
        } catch (SSLException e) {
            deliverError(call, listener, "安全连接失败，请检查网络环境或 API 地址。", 0);
        } catch (IOException e) {
            if (!call.isCancelled()) {
                Log.w(TAG, "network error", e);
                deliverError(call, listener, "网络连接中断，请检查网络后重试。", 0);
            }
        } catch (Exception e) {
            if (!call.isCancelled()) {
                Log.e(TAG, "stream error", e);
                deliverError(call, listener, "发生意外错误：" + shortMessage(e), 0);
            }
        } finally {
            if (conn != null) {
                try {
                    conn.disconnect();
                } catch (Exception ignored) {
                }
            }
        }
    }

    private static final int EVENT_CONTINUE = 0;
    private static final int EVENT_DONE = 1;
    private static final int EVENT_ERROR = 2;

    private int dispatchEvent(final Call call, String data, final Listener listener,
                              Usage usage, String[] finishReason) {
        if (data == null) {
            return EVENT_CONTINUE;
        }
        for (String piece : data.split("\n")) {
            String payload = piece.trim();
            if (payload.isEmpty()) {
                continue;
            }
            if ("[DONE]".equals(payload)) {
                return EVENT_DONE;
            }
            try {
                JSONObject obj = new JSONObject(payload);
                JSONObject rootError = obj.optJSONObject("error");
                if (rootError != null) {
                    String msg = rootError.optString("message", "");
                    if (msg.isEmpty()) {
                        msg = "生成过程中断，请稍后重试。";
                    }
                    deliverError(call, listener, msg, 0);
                    return EVENT_ERROR;
                }
                JSONObject usageObj = obj.optJSONObject("usage");
                if (usageObj != null) {
                    usage.promptTokens = usageObj.optInt("prompt_tokens",
                            usageObj.optInt("input_tokens", usage.promptTokens));
                    usage.completionTokens = usageObj.optInt("completion_tokens",
                            usageObj.optInt("output_tokens", usage.completionTokens));
                    usage.totalTokens = usageObj.optInt("total_tokens", usage.totalTokens);
                    int cached = usageObj.optInt("prompt_cache_hit_tokens", -1);
                    if (cached < 0) {
                        JSONObject promptDetails = usageObj.optJSONObject("prompt_tokens_details");
                        if (promptDetails != null) {
                            cached = promptDetails.optInt("cached_tokens", 0);
                        }
                    }
                    if (cached >= 0) {
                        usage.cachedTokens = cached;
                    }
                    if (usage.totalTokens <= 0) {
                        usage.totalTokens = usage.promptTokens + usage.completionTokens;
                    }
                }
                JSONArray choices = obj.optJSONArray("choices");
                if (choices == null || choices.length() == 0) {
                    continue;
                }
                JSONObject choice = choices.optJSONObject(0);
                if (choice == null) {
                    continue;
                }
                String reason = choice.optString("finish_reason", "");
                if (!reason.isEmpty() && !"null".equals(reason)) {
                    finishReason[0] = reason;
                }
                JSONObject toolEvent = choice.optJSONObject("server_tool_event");
                if (toolEvent != null) {
                    handleServerToolEvent(call, toolEvent, listener);
                }
                JSONObject delta = choice.optJSONObject("delta");
                if (delta != null) {
                    String reasoning = null;
                    if (delta.has("reasoning_content") && !delta.isNull("reasoning_content")) {
                        reasoning = delta.optString("reasoning_content", "");
                    } else if (delta.has("reasoning") && !delta.isNull("reasoning")) {
                        reasoning = delta.optString("reasoning", "");
                    }
                    if (reasoning != null && !reasoning.isEmpty()) {
                        final String r = reasoning;
                        MAIN.post(new Runnable() {
                            @Override
                            public void run() {
                                if (!call.isCancelled()) {
                                    listener.onReasoning(r);
                                }
                            }
                        });
                    }
                    if (delta.has("content") && !delta.isNull("content")) {
                        final String content = delta.optString("content", "");
                        if (!content.isEmpty()) {
                            MAIN.post(new Runnable() {
                                @Override
                                public void run() {
                                    if (!call.isCancelled()) {
                                        listener.onContent(content);
                                    }
                                }
                            });
                        }
                    }
                    collectDeltaSources(call, delta, listener);
                }
            } catch (Exception e) {
                Log.w(TAG, "Bad SSE payload: " + UiLog.safe(payload), e);
            }
        }
        return EVENT_CONTINUE;
    }

    private void handleServerToolEvent(final Call call, JSONObject event, final Listener listener) {
        String type = event.optString("type", "");
        JSONObject callObj = event.optJSONObject("call");
        if (callObj == null) {
            return;
        }
        if ("call_started".equals(type)) {
            JSONObject action = callObj.optJSONObject("action");
            if (action == null) {
                return;
            }
            String actionType = action.optString("type", "");
            if ("search".equals(actionType)) {
                postSearchStatus(call, listener, queriesStatus(action.optJSONArray("queries")));
            } else if ("open_page".equals(actionType)) {
                postSearchStatus(call, listener, "正在打开网页");
            } else if ("find_in_page".equals(actionType)) {
                postSearchStatus(call, listener, "正在核对网页内容");
            }
        } else if ("call_completed".equals(type)) {
            postSources(call, listener, callObj.optJSONArray("sources"));
        }
    }

    private void collectDeltaSources(final Call call, JSONObject delta, final Listener listener) {
        JSONArray steps = delta.optJSONArray("server_tool_calls");
        if (steps != null) {
            for (int i = 0; i < steps.length(); i++) {
                JSONObject step = steps.optJSONObject(i);
                if (step == null) {
                    continue;
                }
                JSONArray calls = step.optJSONArray("calls");
                if (calls == null) {
                    continue;
                }
                for (int j = 0; j < calls.length(); j++) {
                    JSONObject callObj = calls.optJSONObject(j);
                    if (callObj != null) {
                        postSources(call, listener, callObj.optJSONArray("sources"));
                    }
                }
            }
        }
        JSONArray annotations = delta.optJSONArray("annotations");
        if (annotations != null) {
            for (int i = 0; i < annotations.length(); i++) {
                JSONObject ann = annotations.optJSONObject(i);
                if (ann == null) {
                    continue;
                }
                JSONObject citation = ann.optJSONObject("url_citation");
                if (citation == null) {
                    continue;
                }
                postSource(call, listener, new Source(
                        citation.optString("url", ""),
                        citation.optString("title", ""),
                        ""));
            }
        }
    }

    private static String queriesStatus(JSONArray queries) {
        if (queries == null || queries.length() == 0) {
            return "正在联网搜索";
        }
        StringBuilder sb = new StringBuilder("正在搜索：");
        int used = 0;
        for (int i = 0; i < queries.length() && used < 2; i++) {
            String q = queries.optString(i, "").trim();
            if (q.isEmpty()) {
                continue;
            }
            if (used > 0) {
                sb.append("、");
            }
            sb.append(q);
            used++;
            if (sb.length() > 56) {
                break;
            }
        }
        String text = sb.toString();
        if (text.length() > 58) {
            text = text.substring(0, 58).trim() + "…";
        }
        return text;
    }

    private void postSources(final Call call, final Listener listener, JSONArray sources) {
        if (sources == null) {
            return;
        }
        for (int i = 0; i < sources.length(); i++) {
            JSONObject s = sources.optJSONObject(i);
            if (s == null) {
                continue;
            }
            postSource(call, listener, new Source(
                    s.optString("url", ""),
                    s.optString("title", ""),
                    s.optString("site_name", "")));
        }
    }

    private void postSource(final Call call, final Listener listener, final Source source) {
        if (call.isCancelled() || source == null || source.url.trim().isEmpty()) {
            return;
        }
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                if (!call.isCancelled()) {
                    listener.onSource(source);
                }
            }
        });
    }

    private void postSearchStatus(final Call call, final Listener listener, final String status) {
        if (call.isCancelled() || status == null || status.isEmpty()) {
            return;
        }
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                if (!call.isCancelled()) {
                    listener.onSearchStatus(status);
                }
            }
        });
    }

    private JSONArray buildMessages(String system, List<Message> history, boolean includeReasoning) {
        JSONArray arr = new JSONArray();
        try {
            if (!system.isEmpty()) {
                JSONObject s = new JSONObject();
                s.put("role", "system");
                s.put("content", system);
                arr.put(s);
            }
            if (history != null) {
                for (Message m : history) {
                    if (m == null) {
                        continue;
                    }
                    if (!Message.ROLE_USER.equals(m.role) && !Message.ROLE_ASSISTANT.equals(m.role)) {
                        continue;
                    }
                    boolean hasText = m.content != null && !m.content.trim().isEmpty();
                    boolean hasFiles = m.isUser() && m.hasAttachments();
                    if (!hasText && !hasFiles) {
                        continue;
                    }
                    JSONObject o = new JSONObject();
                    o.put("role", m.role);
                    if (hasFiles) {
                        JSONArray content = new JSONArray();
                        if (hasText) {
                            JSONObject text = new JSONObject();
                            text.put("type", "text");
                            text.put("text", m.content);
                            content.put(text);
                        }
                        for (Attachment a : m.attachments) {
                            if (a.fileId != null && !a.fileId.isEmpty()) {
                                JSONObject file = new JSONObject();
                                file.put("type", "file");
                                file.put("file_id", a.fileId);
                                content.put(file);
                            }
                        }
                        if (content.length() == 0) {
                            continue;
                        }
                        o.put("content", content);
                    } else {
                        o.put("content", m.content);
                    }
                    if (includeReasoning && Message.ROLE_ASSISTANT.equals(m.role)
                            && m.reasoning != null && !m.reasoning.trim().isEmpty()) {
                        // Requests carrying tools require prior reasoning to be sent back.
                        o.put("reasoning_content", m.reasoning);
                    }
                    arr.put(o);
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "buildMessages", e);
        }
        return arr;
    }

    public void testConnection(String apiKey, String baseUrl, final TestListener listener) {
        final String key = apiKey == null ? "" : apiKey.trim();
        final String base = trimSlash(baseUrl);
        POOL.execute(new Runnable() {
            @Override
            public void run() {
                HttpURLConnection conn = null;
                try {
                    if (key.isEmpty()) {
                        postTest(listener, false, "请先填写 API Key。");
                        return;
                    }
                    conn = (HttpURLConnection) new URL(base + "/models").openConnection();
                    conn.setRequestMethod("GET");
                    conn.setConnectTimeout(15_000);
                    conn.setReadTimeout(20_000);
                    conn.setRequestProperty("Authorization", "Bearer " + key);
                    conn.setRequestProperty("Accept", "application/json");
                    conn.setRequestProperty("User-Agent", "LiteChat/1.1 (Android)");
                    int code = conn.getResponseCode();
                    if (code >= 200 && code < 300) {
                        postTest(listener, true, "连接成功，API Key 可用。");
                    } else {
                        String body = readAll(conn.getErrorStream(), 16 * 1024);
                        postTest(listener, false, httpMessage(code, extractError(body)));
                    }
                } catch (UnknownHostException e) {
                    postTest(listener, false, "无法解析服务器地址。");
                } catch (SSLException e) {
                    postTest(listener, false, "安全连接失败，请检查网络环境。");
                } catch (SocketTimeoutException e) {
                    postTest(listener, false, "连接超时，请稍后重试。");
                } catch (Exception e) {
                    postTest(listener, false, "连接失败：" + shortMessage(e));
                } finally {
                    if (conn != null) {
                        conn.disconnect();
                    }
                }
            }
        });
    }

    private static void postTest(final TestListener listener, final boolean ok, final String message) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                listener.onResult(ok, message);
            }
        });
    }

    private void deliverError(final Call call, final Listener listener,
                              final String message, final int code) {
        if (call.isCancelled()) {
            return;
        }
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                if (!call.isCancelled()) {
                    listener.onError(message, code);
                }
            }
        });
    }

    private static String httpMessage(int code, String detail) {
        String base;
        switch (code) {
            case 400:
                base = "请求格式有误，请稍后重试。";
                break;
            case 401:
                base = "API Key 无效或已过期，请在设置中检查。";
                break;
            case 402:
                base = "账户余额不足，请前往 DeepSeek 开放平台充值。";
                break;
            case 403:
                base = "当前 API Key 无权访问该模型。";
                break;
            case 404:
                base = "API 地址或模型不存在，请检查设置。";
                break;
            case 422:
                base = "请求参数有误，请检查设置。";
                break;
            case 429:
                base = "请求过于频繁，请稍候再试。";
                break;
            case 500:
            case 502:
            case 503:
            case 504:
                base = "DeepSeek 服务暂时不可用，请稍后再试。";
                break;
            default:
                base = "请求失败（HTTP " + code + "）。";
                break;
        }
        if (detail != null && !detail.trim().isEmpty() && code != 401) {
            String clean = detail.trim();
            if (clean.length() > 180) {
                clean = clean.substring(0, 180) + "…";
            }
            return base + "\n" + clean;
        }
        return base;
    }

    private static String extractError(String body) {
        if (body == null || body.trim().isEmpty()) {
            return "";
        }
        try {
            JSONObject root = new JSONObject(body);
            JSONObject error = root.optJSONObject("error");
            if (error != null) {
                String msg = error.optString("message", "");
                if (!msg.isEmpty()) {
                    return msg;
                }
            }
            return root.optString("message", "");
        } catch (Exception ignored) {
            return body.length() > 240 ? body.substring(0, 240) : body;
        }
    }

    private static String readAll(InputStream in, int maxBytes) throws IOException {
        if (in == null) {
            return "";
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int read;
        while ((read = in.read(buffer)) != -1 && out.size() < maxBytes) {
            out.write(buffer, 0, Math.min(read, maxBytes - out.size()));
        }
        in.close();
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    private static String trimSlash(String value) {
        String v = value == null ? Prefs.DEFAULT_BASE : value.trim();
        while (v.endsWith("/")) {
            v = v.substring(0, v.length() - 1);
        }
        return v;
    }

    private static String shortMessage(Exception e) {
        String m = e.getMessage();
        if (m == null || m.isEmpty()) {
            return e.getClass().getSimpleName();
        }
        return m.length() > 140 ? m.substring(0, 140) : m;
    }

    private static final class UiLog {
        static String safe(String value) {
            return value.length() > 160 ? value.substring(0, 160) : value;
        }
    }
}
