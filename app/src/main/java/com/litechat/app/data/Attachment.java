package com.litechat.app.data;

import android.content.Context;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;

/** A local attachment that has been (or will be) uploaded to the provider's Files API. */
public class Attachment {
    public static final String KIND_IMAGE = "image";
    public static final String KIND_FILE = "file";

    public String localName = "";
    public String displayName = "";
    public String mime = "application/octet-stream";
    public String kind = KIND_FILE;
    public String purpose = "user_data";
    public String fileId = "";
    public long size;

    public Attachment() {}

    public Attachment(String localName, String displayName, String mime, String kind,
                      String purpose, long size) {
        this.localName = localName;
        this.displayName = displayName;
        this.mime = mime;
        this.kind = kind;
        this.purpose = purpose;
        this.size = size;
    }

    public boolean isImage() {
        return KIND_IMAGE.equals(kind);
    }

    public File localFile(Context context) {
        if (localName == null || localName.isEmpty()) {
            return null;
        }
        return new File(new File(context.getFilesDir(), "attachments"), localName);
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("localName", localName);
        o.put("displayName", displayName);
        o.put("mime", mime);
        o.put("kind", kind);
        o.put("purpose", purpose);
        o.put("fileId", fileId);
        o.put("size", size);
        return o;
    }

    public static Attachment fromJson(JSONObject o) {
        Attachment a = new Attachment();
        a.localName = o.optString("localName", "");
        a.displayName = o.optString("displayName", "");
        a.mime = o.optString("mime", "application/octet-stream");
        a.kind = o.optString("kind", KIND_FILE);
        a.purpose = o.optString("purpose", "user_data");
        a.fileId = o.optString("fileId", "");
        a.size = o.optLong("size", 0);
        return a;
    }
}
