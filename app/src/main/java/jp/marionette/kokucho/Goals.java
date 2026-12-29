package jp.marionette.kokucho;

import java.time.LocalDate;
import org.json.JSONObject;

/** 目標の控え（WebView が読んで渡した JSON）から、その日にウィジェットへ出す分を選ぶ */
final class Goals {
  static final String[] KEYS = {"茜", "縹", "山吹"};
  final String[] life, sub;
  /** 下の段の見出し。年の目標で代えているときは、そうと分かる文にする */
  final String title;
  /** まだ一度も読めていない */
  final boolean unread;

  private Goals(String[] life, String[] sub, String title, boolean unread) {
    this.life = life; this.sub = sub; this.title = title; this.unread = unread;
  }

  static Goals pick(String json, LocalDate day) {
    JSONObject o;
    try { o = new JSONObject(json); } catch (Exception e) { o = new JSONObject(); }
    boolean unread = o.optLong("at") <= 0;
    int y = day.getYear(), m = day.getMonthValue();
    String[] life = three(o.optJSONObject("life"));
    String[] month = three(child(o, "months", String.format(java.util.Locale.ROOT, "%04d-%02d", y, m)));
    if (any(month)) return new Goals(life, month, "今月の目標　" + y + "年" + m + "月", unread);
    String[] year = three(child(o, "years", String.valueOf(y)));
    return new Goals(life, year, any(year) ? "年の目標　" + y + "年（今月の分はまだありません）" : "今月と今年の目標はまだありません", unread);
  }

  private static JSONObject child(JSONObject o, String k, String name) {
    JSONObject c = o.optJSONObject(k);
    return c == null ? null : c.optJSONObject(name);
  }
  private static String[] three(JSONObject o) {
    String[] r = new String[KEYS.length];
    for (int i = 0; i < r.length; i++) r[i] = o == null ? "" : o.optString(KEYS[i], "");
    return r;
  }
  private static boolean any(String[] a) { for (String s : a) if (!s.isEmpty()) return true; return false; }

  /** 使える行数を配る。まず 1 行ずつ、残りは足りないものへ順に 1 行ずつ */
  static int[] allot(int[] need, int budget) {
    int[] r = new int[need.length];
    for (int i = 0; i < r.length; i++) if (need[i] > 0) { r[i] = 1; budget--; }
    for (boolean more = true; more && budget > 0; ) {
      more = false;
      for (int i = 0; i < r.length && budget > 0; i++) if (r[i] < need[i]) { r[i]++; budget--; more = true; }
    }
    return r;
  }
}
