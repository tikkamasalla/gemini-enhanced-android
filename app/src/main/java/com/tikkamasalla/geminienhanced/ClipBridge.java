package com.tikkamasalla.geminienhanced;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.util.Log;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

// Clipboard bridge for the Gemini page (assets/clip.js routes
// navigator.clipboard.writeText / write to setText / setHtml, which call
// ClipboardManager.setPrimaryClip directly instead of going through the
// WebView's own clipboard permission and focus path.
public class ClipBridge {
    public static final String NAME = "GeminiClip";
    private static final String TAG = "ClipBridge";
    private final Context ctx;

    public ClipBridge(Context appContext) {
        this.ctx = appContext.getApplicationContext();
    }

    @JavascriptInterface
    public boolean setText(String text) {
        return put(ClipData.newPlainText("Gemini", text == null ? "" : text));
    }

    @JavascriptInterface
    public boolean setHtml(String text, String html) {
        String t = text == null ? "" : text;
        if (html == null || html.isEmpty()) return setText(t);
        return put(ClipData.newHtmlText("Gemini", t, html));
    }

    private boolean put(ClipData clip) {
        try {
            ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(clip);
            return true;
        } catch (Exception e) {
            Log.w(TAG, "setPrimaryClip failed", e);
            return false;
        }
    }

    // Run assets/clip.js in the page (guarded against double install there).
    public static void inject(WebView view) {
        try {
            InputStream in = view.getContext().getApplicationContext().getAssets().open("clip.js");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            in.close();
            view.evaluateJavascript(out.toString("UTF-8"), null);
        } catch (Exception e) {
            Log.e(TAG, "clip.js inject failed", e);
        }
    }
}
