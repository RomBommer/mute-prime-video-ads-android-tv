package local.tv.addimmer;
import android.app.*; import android.content.*; import android.os.*; import android.provider.Settings; import android.text.InputType; import android.view.*; import android.widget.*;
public class Main extends Activity {
  interface Text { void accept(String s); }
  SharedPreferences p; TextView status, log; Button on, dim, mute, vol, pair, renew; final Handler h = new Handler(Looper.getMainLooper());
  final Runnable tick = new Runnable() { public void run() { refresh(); h.postDelayed(this, 1000); } };
  Button b(LinearLayout l, String t, Runnable r) { Button x = new Button(this); x.setText(t); x.setTextSize(18); x.setAllCaps(false); x.setGravity(Gravity.START | Gravity.CENTER_VERTICAL); x.setPadding(32, 16, 32, 16); x.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { r.run(); } }); l.addView(x, new LinearLayout.LayoutParams(-1, -2)); return x; }
  protected void onCreate(Bundle s) {
    super.onCreate(s); p = Dimmer.prefs(this); LinearLayout root = new LinearLayout(this); root.setPadding(64, 40, 64, 32); root.setBackgroundColor(0xFF101828);
    ScrollView sv = new ScrollView(this); LinearLayout l = new LinearLayout(this); l.setOrientation(1); sv.addView(l); root.addView(sv, new LinearLayout.LayoutParams(0, -1, 1f)); LinearLayout r = new LinearLayout(this); r.setOrientation(1); r.setPadding(48, 0, 0, 0); root.addView(r, new LinearLayout.LayoutParams(0, -1, 1f));
    TextView t = new TextView(this); t.setText("Prime Ad Dimmer"); t.setTextSize(28); t.setTextColor(0xFFFFFFFF); t.setPadding(0, 0, 0, 16); l.addView(t);
    on = b(l, "", new Runnable() { public void run() { flip("on"); } }); dim = b(l, "", new Runnable() { public void run() { flip("dim"); } }); mute = b(l, "", new Runnable() { public void run() { flip("mute"); } });
vol = b(l, "", new Runnable() { public void run() { flip("vol"); } });
    renew = b(l, "", new Runnable() { public void run() { p.edit().putBoolean("renew", !p.getBoolean("renew", false)).commit(); refresh(); } });
    b(l, "Test now: dark and silent for 8 seconds", new Runnable() { public void run() { Dimmer.Run d = Dimmer.run; if (d != null) d.test(); else say("Not running yet"); } });
    pair = b(l, "Pair with this TV", new Runnable() { public void run() { pair(); } }); b(l, "Use a permanent key instead", new Runnable() { public void run() { key(); } }); b(l, "Allow access (first setup only)", new Runnable() { public void run() { access(); } });
    status = new TextView(this); status.setTextSize(18); status.setTextColor(0xFFFFFFFF); r.addView(status); log = new TextView(this); log.setTextSize(14); log.setTextColor(0xFFB8C2D6); log.setPadding(0, 24, 0, 0); r.addView(log); setContentView(root); on.requestFocus();
  }
  protected void onResume() { super.onResume(); Dimmer.wake(this); check(); h.post(tick); } protected void onPause() { super.onPause(); h.removeCallbacks(tick); }
  void flip(String k) { p.edit().putBoolean(k, !p.getBoolean(k, true)).commit(); Dimmer.Run d = Dimmer.run; if (d != null) d.settings(); refresh(); }
  boolean allowed() { String s = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners"); return s != null && s.contains(getPackageName() + "/"); }
  void refresh() {
    boolean o = p.getBoolean("on", true); Dimmer.Run d = Dimmer.run; on.setText(o ? "Dimmer is ON" : "Dimmer is OFF"); dim.setText("Darken ads: " + (p.getBoolean("dim", true) ? "yes" : "no")); mute.setText("Mute ads: " + (p.getBoolean("mute", true) ? "yes" : "no")); vol.setText("Keep receiver volume buttons working: " + (p.getBoolean("vol", true) ? "yes" : "no")); renew.setText("Renew pairing by itself every week: " + (p.getBoolean("renew", false) ? "yes" : "no"));
    StringBuilder b = new StringBuilder(); b.append(!allowed() ? "Access: NOT ALLOWED. Press Allow access." : d == null ? "Starting..." : o ? "Running. It starts by itself when the TV restarts." : "Running, but switched off."); b.append("\nPairing: ").append(d == null ? "unknown" : d.paired); long at = p.getLong("paired_at", 0); if (p.getString("psk", null) != null) b.append(" (permanent key)"); else if (at > 0 && p.getBoolean("need_pin", false)) b.append(" (the TV wants a new PIN: press Pair with this TV)"); else if (at > 0) { long days = (System.currentTimeMillis() - at) / 86400000L; b.append(" (renewed ").append(days).append(days == 1 ? " day" : " days").append(" ago; it lasts 14)"); } else if (p.getString("cookie", null) == null) b.append(" (not paired yet: the TV shows a PIN)"); else if (p.getBoolean("need_pin", false)) b.append(" (the TV wants a new PIN: press Pair with this TV)"); else b.append(" (age unknown; press Pair with this TV to renew, usually no PIN)"); if (d != null && d.problem != null) b.append("\nProblem: ").append(d.problem); b.append("\nFormat detection: ").append(checkSelfPermission("android.permission.READ_LOGS") == 0 ? "on" : "off"); status.setText(b);
    StringBuilder g = new StringBuilder(); synchronized (Dimmer.LOG) { int n = 0; for (String x : Dimmer.LOG) if (n++ < 12) g.append(x).append('\n'); } log.setText(g);
  }
  void say(String s) { runOnUiThread(new Runnable() { public void run() { Toast.makeText(Main.this, s, Toast.LENGTH_LONG).show(); } }); }
  void check() { Dimmer.Run d = Dimmer.run; if (d != null) d.check(); else h.postDelayed(new Runnable() { public void run() { Dimmer.Run e = Dimmer.run; if (e != null) e.check(); } }, 3000); }
  void ask(String title, String msg, int type, Text ok) { EditText e = new EditText(this); e.setInputType(type); e.setTextSize(24); new AlertDialog.Builder(this).setTitle(title).setMessage(msg).setView(e).setPositiveButton("OK", new DialogInterface.OnClickListener() { public void onClick(DialogInterface a, int w) { ok.accept(e.getText().toString().trim()); } }).setNegativeButton("Cancel", null).show(); }
  /** The TV's own PIN box covers the app and Back cancels it, so the digits go in a strip drawn above everything, under the PIN. */
  View strip; boolean pairing, sent; WindowManager wm() { return (WindowManager) getApplicationContext().getSystemService(WINDOW_SERVICE); }
  final Runnable closeStrip = new Runnable() { public void run() { if (strip != null) { try { wm().removeView(strip); } catch (Exception e) { } strip = null; } } };
  public void onBackPressed() { if (strip != null) { closeStrip.run(); pairing = false; } else super.onBackPressed(); }
  void pair() {
    if (pairing) return; if (!Settings.canDrawOverlays(this)) { say("Run the one-time adb setup first (see the README)"); return; } pairing = true; sent = false;
    say("Asking the TV for a PIN");
    new Thread(new Runnable() { public void run() { try { int c = new Api(Main.this).pair(null); if (c == 200) { say("Paired, no PIN needed"); done(); } else if (c == 401) h.postDelayed(new Runnable() { public void run() { strip(); } }, 1500); else { say("The TV answered " + c); done(); } } catch (Exception e) { say("Failed: " + e.getMessage()); done(); } } }).start();
  }
  void done() { h.post(new Runnable() { public void run() { closeStrip.run(); pairing = false; check(); } }); }
  void strip() {
    closeStrip.run(); final StringBuilder pin = new StringBuilder(); final LinearLayout l = new LinearLayout(getApplicationContext()) { public boolean dispatchKeyEvent(KeyEvent e) { if (e.getKeyCode() == KeyEvent.KEYCODE_BACK) { if (e.getAction() == KeyEvent.ACTION_UP) { closeStrip.run(); pairing = false; } return true; } return super.dispatchKeyEvent(e); } };
    l.setBackgroundColor(0xFF1D4ED8); l.setPadding(24, 12, 24, 12); l.setGravity(Gravity.CENTER); final Context a = getApplicationContext(); final TextView t = new TextView(a); t.setTextSize(22); t.setTextColor(0xFFFFFFFF); t.setText("PIN: _ _ _ _"); t.setMinWidth(300); l.addView(t);
    for (int n = 1; n <= 11; n++) { final int d = n == 10 ? 0 : n; final Button b = new Button(a); b.setText(d == 11 ? "Clear" : "" + d); b.setTextSize(20); b.setMinWidth(0); b.setMinimumWidth(0);
      b.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
        if (sent) return; if (d == 11) pin.setLength(0); else if (pin.length() < 4) pin.append(d);
        StringBuilder x = new StringBuilder("PIN:"); for (int i = 0; i < 4; i++) x.append(' ').append(i < pin.length() ? pin.charAt(i) : '_'); t.setText(x);
        if (pin.length() == 4) { sent = true; final String code = pin.toString(); new Thread(new Runnable() { public void run() { try { int c = new Api(Main.this).pair(code); say(c == 200 ? "Paired" : "Wrong or expired PIN. Press Pair again."); } catch (Exception e) { say("Failed: " + e.getMessage()); } done(); } }).start(); }
      } }); l.addView(b, new LinearLayout.LayoutParams(d == 11 ? 170 : 110, -2)); }
    WindowManager.LayoutParams w = new WindowManager.LayoutParams(-1, -2, 2038 /* TYPE_APPLICATION_OVERLAY */, WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, -3); w.gravity = Gravity.BOTTOM;
    try { wm().addView(l, w); strip = l; l.post(new Runnable() { public void run() { l.getChildAt(1).requestFocus(); } }); h.removeCallbacks(closeStrip); h.postDelayed(new Runnable() { public void run() { closeStrip.run(); pairing = false; } }, 70000); } catch (Exception e) { pairing = false; say("Failed: " + e.getMessage()); }
  }
  protected void onDestroy() { closeStrip.run(); h.removeCallbacksAndMessages(null); super.onDestroy(); }
  void key() { ask("Permanent key", "Type the same Pre-Shared Key you set in the TV's IP control settings. Leave it empty to go back to the PIN.", InputType.TYPE_CLASS_TEXT, new Text() { public void accept(String k) { SharedPreferences.Editor e = p.edit(); if (k.isEmpty()) e.remove("psk"); else e.putString("psk", k); e.commit(); check(); } }); }
  void access() { try { startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")); } catch (Exception e) { say("Open Settings, Apps, Special app access, Notification access"); } }
}
