package jp.marionette.kokucho;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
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
  private volatile boolean openGoals; // ウィジェットから開いた。画面側が goalsOpen() で受け取る

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    web = new WebView(this);
    setContentView(web);
    // トークン欄を自動入力サービスに保存させない
    web.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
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
    if (b == null) noteGoals(getIntent());
    if (b != null) web.restoreState(b);
    else web.loadUrl("https://appassets.androidplatform.net/assets/index.html");
  }

  // 履歴から開き直したときは、前のウィジェットの合図を使い回さない
  private void noteGoals(Intent i) {
    if (GoalWidget.OPEN.equals(i.getAction()) && (i.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0) openGoals = true;
  }
  @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); noteGoals(i); }
  @Override protected void onResume() { super.onResume(); web.evaluateJavascript("window.kokuchoOpen&&window.kokuchoOpen()", null); }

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

  // トークン専用。ファイル名を変えるときは res/xml の除外設定（2 つ）も変える
  private SharedPreferences tokens() { return getSharedPreferences("kokucho_tokens", MODE_PRIVATE); }
  // 取り込み直後の控え。WebView の localStorage は書き込みが遅れるので、Todoist を完了にする前にここへ確実に書く
  private SharedPreferences journal() { return getSharedPreferences("kokucho_journal", MODE_PRIVATE); }

  class Bridge {
    private boolean known(String name) { return "todoist".equals(name) || "github".equals(name); }
    @JavascriptInterface public String tokenGet(String name) { return known(name) ? tokens().getString(name, "") : ""; }
    @JavascriptInterface public boolean tokenSet(String name, String value) {
      return known(name) && value != null && tokens().edit().putString(name, value).commit();
    }
    @JavascriptInterface public boolean tokenDel(String name) { return known(name) && tokens().edit().remove(name).commit(); }
    @JavascriptInterface public String journalGet() { return journal().getString("tasks", ""); }
    @JavascriptInterface public boolean journalSet(String json) { return journal().edit().putString("tasks", json).commit(); }
    @JavascriptInterface public String goalsGet() { return GoalWidget.store(MainActivity.this).getString("json", ""); }
    @JavascriptInterface public boolean goalsSet(String json) {
      boolean ok = GoalWidget.store(MainActivity.this).edit().putString("json", json).commit();
      if (ok) GoalWidget.refresh(getApplicationContext());
      return ok;
    }
    @JavascriptInterface public boolean goalsOpen() { boolean o = openGoals; openGoals = false; return o; }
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
