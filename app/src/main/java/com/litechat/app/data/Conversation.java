package com.litechat.app.data;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class Conversation {
    public String id;
    public String title;
    public long createdAt;
    public long updatedAt;
    public String model = Prefs.MODEL_CHAT;
    public final List<Message> messages = new ArrayList<>();

    public Conversation() {
        id = UUID.randomUUID().toString();
        createdAt = System.currentTimeMillis();
        updatedAt = createdAt;
        title = "新对话";
    }

    public boolean isEmpty() {
        return messages.isEmpty();
    }

    public Message lastMessage() {
        return messages.isEmpty() ? null : messages.get(messages.size() - 1);
    }

    public void touch() {
        updatedAt = System.currentTimeMillis();
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("title", title);
        o.put("createdAt", createdAt);
        o.put("updatedAt", updatedAt);
        o.put("model", model);
        JSONArray arr = new JSONArray();
        for (Message m : messages) {
            arr.put(m.toJson());
        }
        o.put("messages", arr);
        return o;
    }

    public static Conversation fromJson(JSONObject o) {
        Conversation c = new Conversation();
        c.id = o.optString("id", c.id);
        c.title = o.optString("title", "新对话");
        c.createdAt = o.optLong("createdAt", c.createdAt);
        c.updatedAt = o.optLong("updatedAt", c.createdAt);
        c.model = o.optString("model", Prefs.MODEL_CHAT);
        JSONArray arr = o.optJSONArray("messages");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject mo = arr.optJSONObject(i);
                if (mo != null) {
                    c.messages.add(Message.fromJson(mo));
                }
            }
        }
        return c;
    }
}
