package tr.pisan.mobil;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

/* Pisan Mobil: kendi Minecraft istemcimiz. WebView, telefondaki yerel köprüyü (Bridge) açar; internet relay'i yok. */
public class Main extends Activity {
    static Bridge bridge;
    WebView web;
    static synchronized void ensureBridge(android.content.Context c) throws java.io.IOException { if (bridge == null) { bridge = new Bridge(c); bridge.start(); } }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Window w = getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        if (Build.VERSION.SDK_INT >= 28) w.getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        try { ensureBridge(getApplicationContext()); }
        catch (Exception e) { new AlertDialog.Builder(this).setMessage("Köprü başlatılamadı: " + e).show(); return; }
        // köprüyü arka planda da açık tut (bildirimli ön plan hizmeti)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[] { "android.permission.POST_NOTIFICATIONS" }, 1);
        try { Intent si = new Intent(this, BridgeService.class); if (Build.VERSION.SDK_INT >= 26) startForegroundService(si); else startService(si); } catch (Exception e) { }
        web = new WebView(this);
        web.setBackgroundColor(Color.BLACK);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false); s.setSupportZoom(false); s.setUseWideViewPort(true); s.setLoadWithOverviewMode(true);
        s.setUserAgentString(s.getUserAgentString() + " PisanMobil/1.0");
        final String base = "http://127.0.0.1:" + bridge.port + "/";
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if ("127.0.0.1".equals(u.getHost())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception e) { } // Microsoft bağlantısı vb. → tarayıcı
                return true;
            }
        });
        setContentView(web);
        immersive();
        if (saved != null) web.restoreState(saved); else web.loadUrl(base);
    }

    void immersive() {
        if (web != null) web.setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }
    @Override public void onWindowFocusChanged(boolean f) { super.onWindowFocusChanged(f); if (f) immersive(); }
    @Override protected void onSaveInstanceState(Bundle o) { super.onSaveInstanceState(o); if (web != null) web.saveState(o); }
    @Override protected void onPause() { super.onPause(); if (web != null) web.onPause(); }
    @Override protected void onResume() { super.onResume(); if (web != null) web.onResume(); }
    @Override
    public void onBackPressed() {
        new AlertDialog.Builder(this).setMessage("Pisan Mobil kapatılsın mı?")
            .setPositiveButton("Kapat", (d, i) -> { try { stopService(new Intent(this, BridgeService.class)); } catch (Exception e) { } finish(); }).setNegativeButton("Kal", null).show();
    }
    @Override protected void onDestroy() { if (web != null) web.destroy(); super.onDestroy(); }
}
