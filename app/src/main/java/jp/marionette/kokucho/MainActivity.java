package jp.marionette.kokucho;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import androidx.webkit.WebViewAssetLoader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

public class MainActivity extends Activity {
  private static final int REQ_SAVE = 1, REQ_OPEN = 2;
  private WebView web;
  private ValueCallback<Uri[]> fileCb;
  private String pendingText;

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    web = new WebView(this);
    setContentView(web);
    WebSettings s = web.getSettings();
    s.setJavaScriptEnabled(true);
    s.setDomStorageEnabled(true);
    s.setDatabaseEnabled(true);
    final WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
        .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this)).build();
    web.setWebViewClient(new WebViewClient() {
      @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
        return loader.shouldInterceptRequest(r.getUrl());
      }
      @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
        Uri u = r.getUrl();
        if ("appassets.androidplatform.net".equals(u.getHost())) return false;
        try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception e) {}
        return true;
      }
    });
    web.setWebChromeClient(new WebChromeClient() {
      @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
        if (fileCb != null) fileCb.onReceiveValue(null);
        fileCb = cb;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        startActivityForResult(i, REQ_OPEN);
        return true;
      }
    });
    web.addJavascriptInterface(new Bridge(), "Android");
    if (b != null) web.restoreState(b);
    else web.loadUrl("https://appassets.androidplatform.net/assets/index.html");
  }

  @Override protected void onSaveInstanceState(Bundle o) { super.onSaveInstanceState(o); web.saveState(o); }

  @Override public void onBackPressed() {
    web.evaluateJavascript("window.kokuchoBack&&window.kokuchoBack()", r -> {
      if (!"true".equals(r)) MainActivity.super.onBackPressed();
    });
  }

  @Override protected void onActivityResult(int req, int res, Intent data) {
    super.onActivityResult(req, res, data);
    if (req == REQ_OPEN && fileCb != null) {
      fileCb.onReceiveValue(res == RESULT_OK && data != null && data.getData() != null ? new Uri[]{data.getData()} : null);
      fileCb = null;
    } else if (req == REQ_SAVE) {
      boolean ok = false;
      if (res == RESULT_OK && data != null && data.getData() != null && pendingText != null) {
        try (OutputStream os = getContentResolver().openOutputStream(data.getData())) {
          os.write(pendingText.getBytes(StandardCharsets.UTF_8)); ok = true;
        } catch (Exception e) {}
      }
      pendingText = null;
      web.evaluateJavascript("window.kokuchoSaved&&window.kokuchoSaved(" + ok + ")", null);
    }
  }

  class Bridge {
    @JavascriptInterface public void copy(String text) {
      runOnUiThread(() -> ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("刻帖", text)));
    }
    @JavascriptInterface public void save(String name, String mime, String text) {
      pendingText = text;
      runOnUiThread(() -> {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(mime).putExtra(Intent.EXTRA_TITLE, name);
        startActivityForResult(i, REQ_SAVE);
      });
    }
  }
}
