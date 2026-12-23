package com.klardeutsch.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

public final class MainActivity extends Activity {
    private static final String HOST = "appassets.androidplatform.net";
    private static final String START = "https://" + HOST + "/assets/index.html";
    private static final int MIC_REQUEST = 42, BACKUP_REQUEST = 43;
    private WebView web;
    private TextToSpeech tts;
    private boolean ttsReady, destroyed;
    private PermissionRequest pendingMic;
    private String backupJson;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().setStatusBarColor(Color.rgb(11,15,23));
        getWindow().setNavigationBarColor(Color.rgb(11,15,23));
        web = new WebView(this);
        web.setBackgroundColor(Color.rgb(11,15,23));
        setContentView(web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setSupportMultipleWindows(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        web.addJavascriptInterface(new Bridge(), "AndroidBridge");
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                return !isLocal(r.getUrl());
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v, String url) {
                return !isLocal(Uri.parse(url));
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                Uri url = r.getUrl();
                if (!isLocal(url)) return forbidden();
                String path = url.getPath();
                String name, mime, enc = "UTF-8";
                if ("/assets/index.html".equals(path)) { name = "index.html"; mime = "text/html"; }
                else if ("/assets/icon-192.png".equals(path)) { name = "icon-192.png"; mime = "image/png"; enc = null; }
                else if ("/assets/icon-512.png".equals(path)) { name = "icon-512.png"; mime = "image/png"; enc = null; }
                else if ("/assets/manifest.json".equals(path)) { name = "manifest.json"; mime = "application/manifest+json"; }
                else return forbidden();
                try { return new WebResourceResponse(mime, enc, getAssets().open(name)); }
                catch (IOException e) { return forbidden(); }
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onPermissionRequest(PermissionRequest r) {
                runOnUiThread(() -> {
                    if (destroyed || !isLocal(r.getOrigin()) || !requestsAudio(r)) { r.deny(); return; }
                    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                        r.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
                    } else {
                        if (pendingMic != null) pendingMic.deny();
                        pendingMic = r;
                        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, MIC_REQUEST);
                    }
                });
            }
            @Override public void onPermissionRequestCanceled(PermissionRequest r) {
                runOnUiThread(() -> { if (pendingMic == r) pendingMic = null; });
            }
        });
        tts = new TextToSpeech(this, status -> runOnUiThread(() -> {
            if (destroyed || tts == null || status != TextToSpeech.SUCCESS) return;
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) {}
                @Override public void onDone(String id) { finishSpeech(id, true); }
                @Override public void onError(String id) { finishSpeech(id, false); }
            });
            ttsReady = true;
        }));
        web.loadUrl(START);
    }

    private static boolean isLocal(Uri u) {
        return u != null && "https".equals(u.getScheme()) && HOST.equals(u.getHost())
            && (u.getPort() == -1 || u.getPort() == 443);
    }

    private static WebResourceResponse forbidden() {
        return new WebResourceResponse("text/plain", "UTF-8", 403, "Forbidden",
                java.util.Collections.emptyMap(), new ByteArrayInputStream(new byte[0]));
    }

    private static boolean requestsAudio(PermissionRequest r) {
        for (String resource : r.getResources()) {
            if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(resource)) return true;
        }
        return false;
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code == MIC_REQUEST && pendingMic != null) {
            PermissionRequest r = pendingMic;
            pendingMic = null;
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED && !destroyed)
                r.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
            else r.deny();
        }
    }

    private void finishSpeech(String id, boolean ok) {
        // Only numerical IDs originating in our own HTML may reach the JS callback.
        if (id == null || !id.matches("[0-9]{1,12}")) return;
        runOnUiThread(() -> {
            if (!destroyed && web != null)
                web.evaluateJavascript("window.__nativeSpeechDone && window.__nativeSpeechDone(" + id + "," + ok + ")", null);
        });
    }

    private void startSpeech(String text, float rate, int id) {
        if (destroyed) return;
        String sid = Integer.toString(id);
        if (!ttsReady || tts == null) {
            toast("Sprachausgabe wird vorbereitet.");
            finishSpeech(sid, false);
            return;
        }
        int language = tts.setLanguage(Locale.GERMANY);
        if (language == TextToSpeech.LANG_MISSING_DATA || language == TextToSpeech.LANG_NOT_SUPPORTED) {
            toast("Bitte eine deutsche Stimme in den Android-Sprachausgabe-Einstellungen installieren.");
            finishSpeech(sid, false);
            return;
        }
        try {
            Set<Voice> voices = tts.getVoices();
            if (voices != null) {
                Voice best = null;
                for (Voice voice : voices) {
                    if (!"de".equals(voice.getLocale().getLanguage()) || voice.isNetworkConnectionRequired()
                        || voice.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) continue;
                    if (best == null || ("DE".equals(voice.getLocale().getCountry())
                        && !"DE".equals(best.getLocale().getCountry()))) best = voice;
                }
                if (best != null) tts.setVoice(best);
            }
            tts.setSpeechRate(Math.max(0.5f, Math.min(2.0f, rate)));
            tts.setPitch(1.0f);
            if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, sid) == TextToSpeech.ERROR) {
                toast("Audio konnte nicht gestartet werden.");
                finishSpeech(sid, false);
            }
        } catch (Exception e) { finishSpeech(sid, false); }
    }

    private void toast(String msg) { Toast.makeText(this, msg, Toast.LENGTH_LONG).show(); }

    private final class Bridge {
        @JavascriptInterface public void speak(String text, float rate, int id) {
            if (text == null || text.length() > 10000 || id < 1) return;
            runOnUiThread(() -> startSpeech(text, rate, id));
        }
        @JavascriptInterface public void stopSpeech() {
            runOnUiThread(() -> { if (tts != null) tts.stop(); });
        }
        @JavascriptInterface public void saveBackup(String data, String filename) {
            if (data == null || data.length() > 5_000_000) return;
            runOnUiThread(() -> {
                if (destroyed) return;
                backupJson = data;
                Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("application/json");
                intent.putExtra(Intent.EXTRA_TITLE, filename != null && filename.matches("[a-zA-Z0-9_-]+\\.json") ? filename : "klardeutsch-backup.json");
                try { startActivityForResult(intent, BACKUP_REQUEST); }
                catch (Exception e) { backupJson = null; toast("Export nicht möglich."); }
            });
        }
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code != BACKUP_REQUEST) return;
        String json = backupJson;
        backupJson = null;
        if (result != RESULT_OK || data == null || data.getData() == null || json == null) return;
        try (OutputStream stream = getContentResolver().openOutputStream(data.getData())) {
            if (stream == null) throw new IOException("No output stream");
            stream.write(json.getBytes(StandardCharsets.UTF_8));
            toast("Backup exportiert.");
        } catch (Exception e) { toast("Export nicht möglich."); }
    }

    @Override protected void onPause() {
        if (tts != null) tts.stop();
        if (web != null) {
            web.evaluateJavascript("window.__nativePause && window.__nativePause()", null);
            web.onPause();
        }
        super.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
    }

    @Override protected void onDestroy() {
        destroyed = true;
        if (pendingMic != null) { pendingMic.deny(); pendingMic = null; }
        if (tts != null) { tts.stop(); tts.shutdown(); tts = null; }
        if (web != null) {
            web.removeJavascriptInterface("AndroidBridge");
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
