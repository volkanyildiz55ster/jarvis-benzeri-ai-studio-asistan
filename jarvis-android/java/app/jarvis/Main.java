package app.jarvis;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityManager;
import android.content.ActivityNotFoundException;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Insets;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.StatFs;
import android.provider.AlarmClock;
import android.provider.MediaStore;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.util.Base64;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.webkit.GeolocationPermissions;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import org.json.JSONException;
import org.json.JSONObject;

public class Main extends Activity {
    static final String HOST = "appassets.androidplatform.net", HOME = "https://" + HOST + "/index.html";
    static final Locale TR = new Locale("tr", "TR");
    static volatile boolean visible;

    private WebView web;
    private FrameLayout root;
    private TextToSpeech tts;
    private boolean ttsReady, muted;
    private SpeechRecognizer rec;
    private int recId;
    private AudioManager am;
    private ValueCallback<Uri[]> files;
    private final List<Runnable> afterPermission = new ArrayList<>();

    /* ---------- Ekran ---------- */
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        am = getSystemService(AudioManager.class);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        root = new FrameLayout(this);
        root.setBackgroundColor(0xFF03101A);
        web = new WebView(this);
        web.setBackgroundColor(0xFF03101A);
        root.addView(web);
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v, in) -> {
                Insets i = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(i.left, i.top, i.right, i.bottom);
                return WindowInsets.CONSUMED;
            });
        } else root.setFitsSystemWindows(true);
        setContentView(root);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setTextZoom(100);
        web.setWebViewClient(new Client());
        web.setWebChromeClient(new Chrome());
        web.addJavascriptInterface(new Bridge(), "JarvisNative");
        tts = new TextToSpeech(this, r -> { if (r == TextToSpeech.SUCCESS) prepareVoice(); });
        web.loadUrl(HOME + (Intent.ACTION_ASSIST.equals(getIntent().getAction()) ? "#dinle" : ""));
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (Intent.ACTION_ASSIST.equals(i.getAction())) js("window.jarvisAssist&&jarvisAssist()");
    }
    @Override protected void onResume() { super.onResume(); visible = true; web.onResume(); }
    @Override protected void onPause() { visible = false; stopListening(); web.onPause(); super.onPause(); }
    @Override protected void onDestroy() {
        stopListening();
        if (rec != null) rec.destroy();
        tts.shutdown();
        root.removeView(web);
        web.destroy();
        super.onDestroy();
    }
    @Override public void onBackPressed() {
        web.evaluateJavascript("window.jarvisBack?jarvisBack():false", r -> { if (!"true".equals(r)) moveTaskToBack(true); });
    }

    private void js(String code) { runOnUiThread(() -> { if (web != null) web.evaluateJavascript(code, null); }); }
    private void event(String fn, Object... a) {
        StringBuilder b = new StringBuilder("window.").append(fn).append("&&").append(fn).append("(");
        for (int i = 0; i < a.length; i++) b.append(i > 0 ? "," : "").append(a[i] instanceof String ? JSONObject.quote((String) a[i]) : a[i]);
        js(b.append(")").toString());
    }

    private class Client extends WebViewClient {
        @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
            Uri u = r.getUrl();
            if (!HOST.equals(u.getHost())) return null;
            try {
                if ("/index.html".equals(u.getPath())) return new WebResourceResponse("text/html", "utf-8", getAssets().open("index.html"));
            } catch (IOException ignored) { }
            return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", null, new ByteArrayInputStream(new byte[0]));
        }
        @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
            if (r.isForMainFrame() && r.getUrl().toString().startsWith(HOME)) return false;
            browse(r.getUrl().toString());
            return true;                                 // Jarvis penceresinde başka sayfa açılmaz
        }
    }

    private class Chrome extends WebChromeClient {
        @Override public void onPermissionRequest(PermissionRequest q) {
            if (!HOST.equals(q.getOrigin().getHost())) { q.deny(); return; }
            List<String> need = new ArrayList<>();
            for (String r : q.getResources()) {
                if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(r)) need.add(Manifest.permission.CAMERA);
                if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(r)) need.add(Manifest.permission.RECORD_AUDIO);
            }
            withPermission(() -> { if (!need.isEmpty() && has(need)) q.grant(q.getResources()); else q.deny(); }, need);
        }
        @Override public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback cb) {
            List<String> loc = java.util.Arrays.asList(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION);
            withPermission(() -> cb.invoke(origin, checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED, false), loc);
        }
        @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
            if (files != null) files.onReceiveValue(null);
            files = cb;
            Intent i = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            try { startActivityForResult(i, 1); return true; } catch (ActivityNotFoundException e) { files = null; return false; }
        }
    }

    @Override protected void onActivityResult(int code, int result, Intent d) {
        super.onActivityResult(code, result, d);
        if (code != 1 || files == null) return;
        List<Uri> l = new ArrayList<>();
        if (result == RESULT_OK && d != null) {
            if (d.getClipData() != null) for (int n = 0; n < d.getClipData().getItemCount(); n++) l.add(d.getClipData().getItemAt(n).getUri());
            else if (d.getData() != null) l.add(d.getData());
        }
        files.onReceiveValue(l.isEmpty() ? null : l.toArray(new Uri[0]));
        files = null;
    }

    /* ---------- İzinler ---------- */
    private boolean has(List<String> p) { for (String x : p) if (checkSelfPermission(x) != PackageManager.PERMISSION_GRANTED) return false; return true; }
    private void withPermission(Runnable then, List<String> p) {
        if (has(p)) { then.run(); return; }
        afterPermission.add(then);
        requestPermissions(p.toArray(new String[0]), 2);
    }
    @Override public void onRequestPermissionsResult(int c, String[] p, int[] g) {
        super.onRequestPermissionsResult(c, p, g);
        List<Runnable> todo = new ArrayList<>(afterPermission);
        afterPermission.clear();
        for (Runnable r : todo) r.run();
    }

    /* ---------- Dinleme ---------- */
    private void mute(boolean on) {                      // uyandırma beklerken sistemin "bip" sesini gizler
        if (on == muted || (on && am.isMusicActive())) return;
        muted = on;
        try { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, on ? AudioManager.ADJUST_MUTE : AudioManager.ADJUST_UNMUTE, 0); } catch (SecurityException ignored) { }
    }
    private void stopListening() { recId = 0; if (rec != null) rec.cancel(); mute(false); }
    private void listen(int id, boolean wake) {
        if (!visible) { event("jarvisHear", id, "end", "", 0); return; }
        if (rec != null) rec.destroy();
        rec = SpeechRecognizer.createSpeechRecognizer(this);
        recId = id;
        rec.setRecognitionListener(new RecognitionListener() {
            private boolean on() { return recId == id; }
            private String text(Bundle b) { ArrayList<String> l = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION); return l == null || l.isEmpty() ? "" : l.get(0); }
            @Override public void onReadyForSpeech(Bundle b) { web.postDelayed(() -> { if (on()) mute(false); }, 350); }
            @Override public void onBeginningOfSpeech() { }
            @Override public void onRmsChanged(float db) { if (on() && !wake) event("jarvisHear", id, "level", "", Math.max(0, Math.min(1, (db + 2) / 12))); }
            @Override public void onBufferReceived(byte[] b) { }
            @Override public void onEndOfSpeech() { }
            @Override public void onPartialResults(Bundle b) { if (on()) event("jarvisHear", id, "partial", text(b), 0); }
            @Override public void onEvent(int t, Bundle b) { }
            @Override public void onResults(Bundle b) { if (!on()) return; recId = 0; mute(false); event("jarvisHear", id, "final", text(b), 0); event("jarvisHear", id, "end", "", 0); }
            @Override public void onError(int e) {
                if (!on()) return;
                recId = 0; mute(false);
                String k = e == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ? "not-allowed"
                    : e == SpeechRecognizer.ERROR_NETWORK || e == SpeechRecognizer.ERROR_NETWORK_TIMEOUT || e == SpeechRecognizer.ERROR_SERVER ? "network"
                    : e == SpeechRecognizer.ERROR_AUDIO ? "audio-capture" : e == 12 || e == 13 ? "language" : "no-speech";
                event("jarvisHear", id, "error", k, 0); event("jarvisHear", id, "end", "", 0);
            }
        });
        if (wake) mute(true);
        rec.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR").putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true).putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, getPackageName())
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 800L));
    }

    /* ---------- Konuşma ---------- */
    private void prepareVoice() {
        ttsReady = tts.setLanguage(TR) >= TextToSpeech.LANG_AVAILABLE;
        tts.setPitch(.9f);
        tts.setSpeechRate(1.05f);
        try {
            Voice best = null;
            if (tts.getVoices() != null) for (Voice v : tts.getVoices())
                if ("tr".equals(v.getLocale().getLanguage()) && !v.isNetworkConnectionRequired() && !v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) && (best == null || v.getQuality() > best.getQuality())) best = v;
            if (best != null) tts.setVoice(best);
        } catch (RuntimeException ignored) { }           // bazı ses motorları liste vermiyor
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String id) { event("jarvisSaid", id, "start"); }
            @Override public void onRangeStart(String id, int a, int b, int f) { event("jarvisSaid", id, "word"); }
            @Override public void onDone(String id) { event("jarvisSaid", id, "end"); }
            @Override public void onStop(String id, boolean i) { event("jarvisSaid", id, "end"); }
            @Override public void onError(String id) { event("jarvisSaid", id, "end"); }
        });
    }

    /* ---------- Telefon komutları ---------- */
    private void launch(Intent i, String fail) {
        try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (ActivityNotFoundException | SecurityException e) { throw new IllegalStateException(fail); }
    }
    private void browse(String url) {
        String s = Uri.parse(url).getScheme();
        if (!"https".equalsIgnoreCase(s) && !"http".equalsIgnoreCase(s)) return;
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)); } catch (ActivityNotFoundException ignored) { }
    }
    private static String norm(String s) { return Normalizer.normalize(s.toLowerCase(TR), Normalizer.Form.NFD).replaceAll("\\p{M}", "").replace('ı', 'i').replaceAll("[^a-z0-9]", ""); }

    private JSONObject openApp(String name) throws JSONException {
        PackageManager pm = getPackageManager();
        String q = norm(name), label = null, pkg = null;
        int best = 0;
        if (q.isEmpty()) throw new IllegalStateException("Uygulama adı boş.");
        for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
            String l = r.loadLabel(pm).toString(), n = norm(l);
            int score = n.isEmpty() ? 0 : n.equals(q) ? 4 : n.startsWith(q) ? 3 : n.contains(q) ? 2 : n.length() > 3 && q.contains(n) ? 1 : 0;
            if (score > best) { best = score; label = l; pkg = r.activityInfo.packageName; }
        }
        Intent i = pkg == null ? null : pm.getLaunchIntentForPackage(pkg);
        if (i == null) throw new IllegalStateException("“" + name + "” adlı bir uygulama telefonda bulunamadı.");
        launch(i, label + " açılamadı.");
        return new JSONObject().put("acildi", label);
    }

    private void torch(boolean on) {
        CameraManager cm = getSystemService(CameraManager.class);
        try {
            for (String id : cm.getCameraIdList()) if (Boolean.TRUE.equals(cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE))) { cm.setTorchMode(id, on); return; }
        } catch (CameraAccessException e) { throw new IllegalStateException("Fener şu anda kullanılamıyor."); }
        throw new IllegalStateException("Bu cihazda fener yok.");
    }

    private void media(int key) { am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, key)); am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, key)); }
    private void volume(int dir, int times) { for (int n = 0; n < times; n++) am.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, AudioManager.FLAG_SHOW_UI); }

    private JSONObject control(String cmd) throws JSONException {
        switch (cmd) {
            case "ses_ac": volume(AudioManager.ADJUST_RAISE, 3); break;
            case "ses_kis": volume(AudioManager.ADJUST_LOWER, 3); break;
            case "sessiz": volume(AudioManager.ADJUST_TOGGLE_MUTE, 1); break;
            case "oynat_duraklat": media(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE); break;
            case "sonraki": media(KeyEvent.KEYCODE_MEDIA_NEXT); break;
            case "onceki": media(KeyEvent.KEYCODE_MEDIA_PREVIOUS); break;
            case "fener_ac": torch(true); break;
            case "fener_kapat": torch(false); break;
            default: throw new IllegalStateException("Bilinmeyen komut.");
        }
        return new JSONObject().put("ok", true);
    }

    private JSONObject stats() throws JSONException {
        ActivityManager.MemoryInfo m = new ActivityManager.MemoryInfo();
        getSystemService(ActivityManager.class).getMemoryInfo(m);
        StatFs f = new StatFs(Environment.getDataDirectory().getPath());
        int b = getSystemService(BatteryManager.class).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        return new JSONObject().put("battery", b >= 0 && b <= 100 ? b : JSONObject.NULL).put("ram", Math.round(100f * (m.totalMem - m.availMem) / m.totalMem))
            .put("disk", Math.round(100f * (f.getTotalBytes() - f.getAvailableBytes()) / f.getTotalBytes()));
    }

    private JSONObject run(String cmd, JSONObject a) throws JSONException {
        switch (cmd) {
            case "info": return new JSONObject().put("apps", new org.json.JSONArray());
            case "stats": return stats();
            case "open": return openApp(a.getString("app"));
            case "control": return control(a.getString("cmd"));
            case "clock":
                launch(new Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, a.getInt("saat")).putExtra(AlarmClock.EXTRA_MINUTES, a.getInt("dakika"))
                    .putExtra(AlarmClock.EXTRA_MESSAGE, a.optString("ad", "Jarvis")).putExtra(AlarmClock.EXTRA_SKIP_UI, true), "Saat uygulaması bulunamadı.");
                return new JSONObject().put("ok", true);
            case "dial":
                launch(new Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", a.getString("numara"), null)), "Telefon uygulaması bulunamadı.");
                return new JSONObject().put("bilgi", "Numara çeviricide hazır. Aramayı kullanıcı başlatacak.");
            case "message":
                launch(new Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", a.optString("numara"), null)).putExtra("sms_body", a.getString("metin")), "Mesaj uygulaması bulunamadı.");
                return new JSONObject().put("bilgi", "Mesaj taslağı hazır. Kullanıcı kontrol edip gönderecek.");
            case "navigate":
                launch(new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(a.getString("yer")))), "Harita uygulaması bulunamadı.");
                return new JSONObject().put("ok", true);
            default: throw new IllegalStateException("Bilinmeyen komut.");
        }
    }

    private String save(String name, String mime, byte[] data) throws IOException {
        name = name.replaceAll("[^\\w.-]", "_");
        if (Build.VERSION.SDK_INT < 29) {
            File f = new File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), System.currentTimeMillis() + "-" + name);
            try (OutputStream o = new FileOutputStream(f)) { o.write(data); }
            return f.getPath();
        }
        ContentValues v = new ContentValues();
        v.put(MediaStore.Downloads.DISPLAY_NAME, name);
        v.put(MediaStore.Downloads.MIME_TYPE, mime);
        v.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Jarvis");
        Uri u = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
        if (u == null) throw new IOException();
        try (OutputStream o = getContentResolver().openOutputStream(u)) { o.write(data); }
        return "İndirilenler/Jarvis";
    }

    /** Sayfanın çağırabildiği yöntemler. Yalnızca uygulamanın içindeki sayfa yüklenir. */
    private class Bridge {
        @JavascriptInterface public boolean canHear() { return SpeechRecognizer.isRecognitionAvailable(Main.this); }
        @JavascriptInterface public boolean canSpeak() { return ttsReady; }
        @JavascriptInterface public void listen(int id, boolean wake) {
            runOnUiThread(() -> { List<String> p = Collections.singletonList(Manifest.permission.RECORD_AUDIO);
                withPermission(() -> { if (has(p)) Main.this.listen(id, wake); else { event("jarvisHear", id, "error", "not-allowed", 0); event("jarvisHear", id, "end", "", 0); } }, p); });
        }
        @JavascriptInterface public void finish() { runOnUiThread(() -> { if (rec != null) rec.stopListening(); }); }
        @JavascriptInterface public void cancel(int id) { runOnUiThread(() -> { if (recId == id) stopListening(); }); }
        @JavascriptInterface public void say(String id, String text) { if (tts.speak(text, TextToSpeech.QUEUE_ADD, null, id) != TextToSpeech.SUCCESS) event("jarvisSaid", id, "end"); }
        @JavascriptInterface public void hush() { tts.stop(); }
        @JavascriptInterface public void browse(String url) { runOnUiThread(() -> Main.this.browse(url)); }
        @JavascriptInterface public void timers(String json) {
            try { Alarm.sync(Main.this, json); } catch (JSONException ignored) { return; }
            if (Build.VERSION.SDK_INT >= 33 && json.length() > 2) runOnUiThread(() -> withPermission(() -> { }, Collections.singletonList(Manifest.permission.POST_NOTIFICATIONS)));
        }
        @JavascriptInterface public String run(String cmd, String args) {
            try { return Main.this.run(cmd, new JSONObject(args)).toString(); }
            catch (JSONException e) { return "{\"error\":\"Komutta eksik bilgi var.\"}"; }
            catch (RuntimeException e) { return "{\"error\":" + JSONObject.quote(e instanceof IllegalStateException ? e.getMessage() : "Komut çalışmadı.") + "}"; }
        }
        @JavascriptInterface public String save(String name, String mime, String b64) {
            try { return Main.this.save(name, mime, Base64.decode(b64, Base64.DEFAULT)); } catch (IOException | RuntimeException e) { return ""; }
        }
    }
}
