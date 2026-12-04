package com.tikkamasalla.geminienhanced;

import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.util.Log;
import android.webkit.MimeTypeMap;
import android.webkit.WebChromeClient;

import androidx.core.content.FileProvider;

import java.io.File;

import java.util.ArrayList;
import java.util.List;

// File chooser for the WebView: multi-select when the page asks for it
// (Gemini's Photos and Files entries do), accept types from the page,
// system photo picker for image-only inputs.
final class FilePick {
    private static final String TAG = "FilePick";
    private static final int MAX_IMAGES = 10;

    private FilePick() {}

    // Photo taken for Gemini's Camera entry (capture=true), written to the cache dir.
    private static File captureFile;
    private static Uri captureUri;

    // Camera entry: take a photo into the app cache, no gallery copy. Also deletes
    // the previous capture. No CAMERA permission is declared, so none is needed.
    private static Intent captureIntent(Context c) {
        try {
            File dir = new File(c.getCacheDir(), "capture");
            dir.mkdirs();
            File[] old = dir.listFiles();
            if (old != null) for (File f : old) f.delete();
            captureFile = new File(dir, "IMG_" + System.currentTimeMillis() + ".jpg");
            Uri uri = captureUri = FileProvider.getUriForFile(c, c.getPackageName() + ".capture", captureFile);
            Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            i.putExtra(MediaStore.EXTRA_OUTPUT, uri);
            i.setClipData(ClipData.newRawUri("", uri));
            i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            return i;
        } catch (Exception e) {
            Log.w(TAG, "capture setup failed", e);
            captureFile = null;
            return null;
        }
    }

    static Intent build(Context c, WebChromeClient.FileChooserParams p) {
        captureFile = null;
        if (p != null && p.isCaptureEnabled()) {
            String[] a = p.getAcceptTypes();
            boolean video = false;
            if (a != null) for (String t : a) if (t != null && t.startsWith("video/")) video = true;
            Intent cap = video ? null : captureIntent(c);
            if (cap != null) return cap;
        }
        List<String> types = new ArrayList<>();
        String[] raw = p == null ? null : p.getAcceptTypes();
        if (raw != null) {
            for (String t : raw) {
                if (t == null) continue;
                for (String s : t.split(",")) {
                    s = s.trim().toLowerCase();
                    if (s.startsWith(".")) s = MimeTypeMap.getSingleton().getMimeTypeFromExtension(s.substring(1));
                    if (s != null && s.contains("/") && !types.contains(s)) types.add(s);
                }
            }
        }
        boolean allImages = !types.isEmpty();
        for (String t : types) if (!t.startsWith("image/")) allImages = false;
        Log.i(TAG, "mode=" + (p == null ? -1 : p.getMode()) + " accept=" + java.util.Arrays.toString(raw)
                + " parsed=" + types + " capture=" + (p != null && p.isCaptureEnabled()) + " allImages=" + allImages);

        boolean multi = p == null || p.getMode() == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE;
        if (allImages && Build.VERSION.SDK_INT >= 33) {
            Intent i = new Intent(MediaStore.ACTION_PICK_IMAGES);
            if (multi) i.putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX, Math.min(MAX_IMAGES, MediaStore.getPickImagesMaxLimit()));
            if (types.size() == 1 && !types.get(0).equals("image/*")) i.setType(types.get(0));
            return i;
        }
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        if (multi) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        if (types.size() > 1) {
            i.setType("*/*");
            i.putExtra(Intent.EXTRA_MIME_TYPES, types.toArray(new String[0]));
        } else {
            i.setType(types.isEmpty() ? "*/*" : types.get(0));
        }
        return i;
    }

    // All selected Uris: ClipData first, then getData.
    static Uri[] parse(Intent intent) {
        if (captureFile != null) {
            File f = captureFile;
            captureFile = null;
            Log.i(TAG, "capture bytes=" + f.length());
            return f.length() > 0 ? new Uri[]{captureUri} : null;
        }
        if (intent == null) return null;
        List<Uri> out = new ArrayList<>();
        ClipData cd = intent.getClipData();
        if (cd != null) for (int k = 0; k < cd.getItemCount(); k++) {
            Uri u = cd.getItemAt(k).getUri();
            if (u != null) out.add(u);
        }
        if (out.isEmpty() && intent.getData() != null) out.add(intent.getData());
        Log.i(TAG, "result uris=" + out.size());
        return out.isEmpty() ? null : out.toArray(new Uri[0]);
    }
}
