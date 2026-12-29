package jp.marionette.kokucho;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;
import java.time.LocalDate;
import java.time.ZoneId;

/** 目標のウィジェット。通信もトークンの読み取りもしない。アプリが置いた控えを、その日の日付で描くだけ */
public class GoalWidget extends AppWidgetProvider {
  static final String OPEN = "jp.marionette.kokucho.OPEN_GOALS";
  private static final String TICK = "jp.marionette.kokucho.GOAL_TICK";
  private static final int[] TITLE = {R.id.life_title, R.id.sub_title};
  private static final int[] ROW = {R.id.row0, R.id.row1, R.id.row2, R.id.row3, R.id.row4, R.id.row5};
  private static final int[] TEXT = {R.id.text0, R.id.text1, R.id.text2, R.id.text3, R.id.text4, R.id.text5};
  // res/layout/goal_widget.xml の余白と合わせる（dp）。横: 外側 14*2 + 印 36 + 間 8、縦: 外側 12*2 + 区切り 13、行の間 4
  private static final int SIDE = 72, CHROME = 37, GAP = 4, CHIP = 18;

  // 目標の控え専用。ファイル名を変えるときは res/xml の除外設定（2 つ）も変える
  static SharedPreferences store(Context c) { return c.getSharedPreferences("kokucho_goals", Context.MODE_PRIVATE); }

  @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { refresh(c); }
  @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) { m.updateAppWidget(id, views(c, o)); }
  @Override public void onDisabled(Context c) { c.getSystemService(AlarmManager.class).cancel(tick(c)); }
  @Override public void onReceive(Context c, Intent i) {
    String a = i.getAction();
    if (TICK.equals(a) || Intent.ACTION_TIME_CHANGED.equals(a) || Intent.ACTION_TIMEZONE_CHANGED.equals(a)) refresh(c);
    else super.onReceive(c, i);
  }

  static void refresh(Context c) {
    AppWidgetManager m = c.getSystemService(AppWidgetManager.class);
    if (m == null) return;
    int[] ids = m.getAppWidgetIds(new ComponentName(c, GoalWidget.class));
    if (ids.length == 0) return;
    for (int id : ids) m.updateAppWidget(id, views(c, m.getAppWidgetOptions(id)));
    // 日付が変わったら描き直す。端末は起こさず、眠っていたら次に起きたときに動く
    long next = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
    c.getSystemService(AlarmManager.class).setWindow(AlarmManager.RTC, next, 600_000, tick(c));
  }

  private static PendingIntent tick(Context c) {
    return PendingIntent.getBroadcast(c, 0, new Intent(c, GoalWidget.class).setAction(TICK), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
  }

  /** 縦向きと横向きで使える大きさが違うので、両方を作って渡す */
  private static RemoteViews views(Context c, Bundle o) {
    Goals g = Goals.pick(store(c).getString("json", ""), LocalDate.now());
    RemoteViews port = draw(c, g, o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH), o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT));
    RemoteViews land = draw(c, g, o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH), o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT));
    return new RemoteViews(land, port);
  }

  private static RemoteViews draw(Context c, Goals g, int w, int h) {
    if (w <= 0) w = 250;
    if (h <= 0) h = 180;
    RemoteViews v = new RemoteViews(c.getPackageName(), g.unread ? R.layout.goal_widget_empty : R.layout.goal_widget);
    Intent open = new Intent(c, MainActivity.class).setAction(OPEN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
    v.setOnClickPendingIntent(android.R.id.background, PendingIntent.getActivity(c, 0, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
    if (g.unread) return v;

    String[] t = new String[ROW.length];
    int rows = 0;
    for (int i = 0; i < t.length; i++) { t[i] = i < 3 ? g.life[i] : g.sub[i - 3]; if (!t[i].isEmpty()) rows++; }
    float fs = c.getResources().getConfiguration().fontScale, head = 12 * fs;
    int width = Math.max(40, w - SIDE), room = h - CHROME - rows * GAP - 2 * (int) Math.ceil(line(c, head));
    // 全文が入るいちばん大きい字を選ぶ。どれでも入らなければ、いちばん小さい字にして行数を配る
    float size = 0;
    int[] need = null;
    for (int s = 18; s >= 13; s--) {
      size = s * fs;
      need = lines(c, t, size, width);
      if (sum(need) * row(c, size) <= room) break;
    }
    // 文字を大きくする設定で 1 行ずつも入らないときは、設定より小さくしてでも 6 つを出す
    if (rows * row(c, size) > room) {
      size = Math.min(size, 12);
      head = Math.min(head, 11);
      room = h - CHROME - rows * GAP - 2 * (int) Math.ceil(line(c, head));
      need = lines(c, t, size, width);
    }
    int[] max = Goals.allot(need, (int) (room / row(c, size)));
    v.setTextViewText(R.id.sub_title, g.title);
    for (int id : TITLE) v.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, head);
    for (int i = 0; i < t.length; i++) {
      v.setViewVisibility(ROW[i], t[i].isEmpty() ? View.GONE : View.VISIBLE);
      v.setTextViewText(TEXT[i], t[i]);
      v.setTextViewTextSize(TEXT[i], TypedValue.COMPLEX_UNIT_DIP, size);
      v.setInt(TEXT[i], "setMaxLines", Math.max(1, max[i]));
    }
    return v;
  }

  private static int sum(int[] a) { int n = 0; for (int x : a) n += x; return n; }
  private static float row(Context c, float size) { return Math.max(CHIP, line(c, size)); }
  private static float line(Context c, float size) { return layout(c, "目標Ag", size, 1000).getHeight() / c.getResources().getDisplayMetrics().density; }
  private static int[] lines(Context c, String[] t, float size, int width) {
    int[] n = new int[t.length];
    for (int i = 0; i < n.length; i++) n[i] = t[i].isEmpty() ? 0 : layout(c, t[i], size, width).getLineCount();
    return n;
  }
  private static StaticLayout layout(Context c, String s, float size, int width) {
    float d = c.getResources().getDisplayMetrics().density;
    TextPaint p = new TextPaint(TextPaint.ANTI_ALIAS_FLAG);
    p.setTextSize(size * d);
    StaticLayout.Builder b = StaticLayout.Builder.obtain(s, 0, s.length(), p, (int) (width * d)).setIncludePad(false);
    if (Build.VERSION.SDK_INT >= 28) b.setUseLineSpacingFromFallbacks(true);
    return b.build();
  }
}
