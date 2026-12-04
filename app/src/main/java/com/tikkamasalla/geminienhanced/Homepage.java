package com.tikkamasalla.geminienhanced;

import android.content.Context;
import android.util.Log;
import android.webkit.WebView;

import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Collections;

// Runs assets/homepage.js (hide suggestions, restore the picked mode,
// no intro animation). Called from MainActivity.onPageFinished. The first call
// also registers the script as a document-start script, so every later full page
// load gets the CSS before the first paint; the script guards against a double install.
final class Homepage {
    private static final String TAG = "GeminiEnhanced";
    private static final String ORIGIN = "https://gemini.google.com";
    private static String js = null;
    private static boolean registered = false;

    private Homepage() {
    }

    static synchronized void inject(Context c, WebView view) {
        try {
            if (js == null) {
                InputStream in = c.getAssets().open("homepage.js");
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                in.close();
                js = out.toString("UTF-8");
            }
            if (!registered && WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                WebViewCompat.addDocumentStartJavaScript(view, js, Collections.singleton(ORIGIN));
                registered = true;
            }
            view.evaluateJavascript(js, null);
        } catch (Exception e) {
            Log.e(TAG, "[homepage] inject failed", e);
        }
    }
}
