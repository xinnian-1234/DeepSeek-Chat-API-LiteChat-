package com.litechat.app.data;

import android.content.Context;
import android.util.AtomicFile;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Tiny JSON-backed store. All mutations happen on the UI thread; disk writes are serialized
 * on a background executor so streaming never blocks the main thread.
 */
public final class ChatStore {
    private static final String TAG = "ChatStore";
    private static final int MAX_CONVERSATIONS = 80;

    private final File file;
    private final List<Conversation> conversations = new ArrayList<>();
    private final ExecutorService writer = Executors.newSingleThreadExecutor();
    private String currentId;
    private boolean loaded;

    public ChatStore(Context context) {
        file = new File(context.getFilesDir(), "conversations.json");
    }

    public void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        if (!file.isFile()) {
            return;
        }
        try {
            byte[] data = new AtomicFile(file).readFully();
            JSONObject root = new JSONObject(new String(data, StandardCharsets.UTF_8));
            JSONArray arr = root.optJSONArray("conversations");
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o != null) {
                        Conversation c = Conversation.fromJson(o);
                        if (!c.messages.isEmpty()) {
                            conversations.add(c);
                        }
                    }
                }
            }
            currentId = root.optString("currentId", null);
            if ("null".equals(currentId) || (currentId != null && currentId.isEmpty())) {
                currentId = null;
            }
            sort();
            if (currentId != null && find(currentId) == null) {
                currentId = null;
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to read conversations", e);
            conversations.clear();
            currentId = null;
        }
    }

    private void sort() {
        Collections.sort(conversations, new Comparator<Conversation>() {
            @Override
            public int compare(Conversation a, Conversation b) {
                return Long.compare(b.updatedAt, a.updatedAt);
            }
        });
    }

    public List<Conversation> all() {
        return conversations;
    }

    public Conversation find(String id) {
        if (id == null) {
            return null;
        }
        for (Conversation c : conversations) {
            if (id.equals(c.id)) {
                return c;
            }
        }
        return null;
    }

    public Conversation current() {
        return find(currentId);
    }

    public String currentId() {
        return currentId;
    }

    public void setCurrentId(String id) {
        currentId = id;
        saveAsync();
    }

    public Conversation create(String model) {
        Conversation c = new Conversation();
        c.model = model;
        conversations.add(0, c);
        while (conversations.size() > MAX_CONVERSATIONS) {
            conversations.remove(conversations.size() - 1);
        }
        currentId = c.id;
        saveAsync();
        return c;
    }

    public void touch(Conversation c) {
        if (c == null) {
            return;
        }
        c.touch();
        sort();
    }

    public void delete(String id) {
        for (int i = 0; i < conversations.size(); i++) {
            if (conversations.get(i).id.equals(id)) {
                conversations.remove(i);
                break;
            }
        }
        if (id != null && id.equals(currentId)) {
            currentId = null;
        }
        saveAsync();
    }

    public void clear() {
        conversations.clear();
        currentId = null;
        saveNow();
    }

    public void saveAsync() {
        final String json = serialize();
        if (json == null) {
            return;
        }
        writer.execute(new Runnable() {
            @Override
            public void run() {
                write(json);
            }
        });
    }

    public void saveNow() {
        String json = serialize();
        if (json != null) {
            write(json);
        }
    }

    private String serialize() {
        try {
            JSONObject root = new JSONObject();
            root.put("version", 1);
            root.put("currentId", currentId == null ? JSONObject.NULL : currentId);
            JSONArray arr = new JSONArray();
            for (Conversation c : conversations) {
                arr.put(c.toJson());
            }
            root.put("conversations", arr);
            return root.toString();
        } catch (Exception e) {
            Log.e(TAG, "serialize failed", e);
            return null;
        }
    }

    private void write(String json) {
        FileOutputStream out = null;
        try {
            File tmp = new File(file.getParentFile(), "conversations.json.tmp");
            out = new FileOutputStream(tmp);
            out.write(json.getBytes(StandardCharsets.UTF_8));
            out.flush();
            out.getFD().sync();
            out.close();
            out = null;
            if (!tmp.renameTo(file)) {
                AtomicFile af = new AtomicFile(file);
                FileOutputStream afOut = af.startWrite();
                afOut.write(json.getBytes(StandardCharsets.UTF_8));
                af.finishWrite(afOut);
            }
        } catch (Exception e) {
            Log.e(TAG, "write failed", e);
        } finally {
            if (out != null) {
                try {
                    out.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    public long tokensFor(Conversation c) {
        if (c == null) {
            return 0;
        }
        long total = 0;
        for (Message m : c.messages) {
            total += m.effectiveTotalTokens();
        }
        return total;
    }

    public long tokensTotal() {
        long total = 0;
        for (Conversation c : conversations) {
            total += tokensFor(c);
        }
        return total;
    }

    public static String makeTitle(String text) {
        if (text == null) {
            return "新对话";
        }
        String cleaned = text.replaceAll("[#>*`_\\[\\]]", " ")
                .replace('\n', ' ').replace('\r', ' ').trim()
                .replaceAll("\\s+", " ");
        if (cleaned.isEmpty()) {
            return "新对话";
        }
        if (cleaned.length() > 22) {
            cleaned = cleaned.substring(0, 22).trim() + "…";
        }
        return cleaned;
    }
}
