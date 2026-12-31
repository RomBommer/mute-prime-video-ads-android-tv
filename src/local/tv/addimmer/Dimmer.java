package local.tv.addimmer;
import android.content.*; import android.media.session.*; import android.os.*; import android.service.notification.*; import android.util.Log; import java.io.*; import java.text.*; import java.util.*; import java.util.regex.*;
/** Runs in the background. Uses notification access only to read Prime's play state; it ignores notifications. */
public class Dimmer extends NotificationListenerService {
  static final String PRIME = "com.amazon.amazonvideo.livingroom"; static volatile Run run; static final LinkedList<String> LOG = new LinkedList<>(); static volatile long adStart;
  /** One worker thread for the life of the app. Every connection posts to it in order, so two can never touch the TV at the same time. It is never stopped. */
  static final Handler H; static { HandlerThread t = new HandlerThread("dimmer"); t.start(); H = new Handler(t.getLooper()); }
  static SharedPreferences prefs(Context c) { return c.getSharedPreferences("s", 0); }
  static volatile Context app;
  /** Also appended to the app's own file (shell-readable: /sdcard/Android/data/local.tv.addimmer/files/log.txt), so a missed ad can be explained later. */
  static final Object FILE = new Object(); static java.io.File dir;
  static void file(String s) { Context a = app; if (a == null) return; String line = new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US).format(new Date()) + "  " + s + "\n";
    synchronized (FILE) { try { if (dir == null) dir = a.getExternalFilesDir(null); if (dir == null) return; java.io.File f = new java.io.File(dir, "log.txt"); if (f.length() > 262144) f.renameTo(new java.io.File(dir, "log.1.txt")); try (java.io.FileWriter w = new java.io.FileWriter(f, true)) { w.write(line); } } catch (Throwable t) { dir = null; } } }
  static void log(String s) { Log.i("AdDimmer", s); synchronized (LOG) { LOG.addFirst(new SimpleDateFormat("h:mm:ss a", Locale.US).format(new Date()) + "  " + s); if (LOG.size() > 60) LOG.removeLast(); } file(s); }
  static void wake(Context c) { try { if (run == null) NotificationListenerService.class.getMethod("requestRebind", ComponentName.class).invoke(null, new ComponentName(c, Dimmer.class)); /* added in Android 7, newer than the build kit */ } catch (Throwable t) { Log.w("AdDimmer", "" + t); } }
  static long now() { return SystemClock.elapsedRealtime(); }
  Run mine;
  public synchronized void onListenerConnected() { if (mine != null) return; mine = new Run(this); run = mine; mine.begin(); }
  /** Android does not promise to reconnect, so ask, and keep asking for a while. */
  public void onListenerDisconnected() { Context a = getApplicationContext(); Handler m = new Handler(Looper.getMainLooper()); end(new Runnable() { public void run() { for (long t : new long[]{1000, 10000, 60000, 300000, 1800000}) m.postDelayed(new Runnable() { public void run() { wake(a); } }, t); } }); }
   public void onDestroy() { end(new Runnable() { public void run() {  } }); super.onDestroy(); }
  synchronized void end(Runnable after) { if (mine == null) { after.run(); return; } Run r = mine; mine = null; if (run == r) run = null; r.finish(after); }

  /** Everything that belongs to one connection. A new connection gets a new Run, so an old one can never stop it. */
  static class Run {
    final Context c; final SharedPreferences p; final Api api; final Core core; MediaSessionManager msm; MediaController mc; volatile boolean alive = true; volatile String problem, paired = "checking"; volatile java.lang.Process lc; int errs;
    final MediaSessionManager.OnActiveSessionsChangedListener ls = new MediaSessionManager.OnActiveSessionsChangedListener() { public void onActiveSessionsChanged(List<MediaController> l) { attach(l); } };
    final MediaController.Callback cb = new MediaController.Callback() { public void onPlaybackStateChanged(PlaybackState s) { state(s); } public void onSessionDestroyed() { drop(); } };
    final Runnable tick = new Runnable() { public void run() { tick(); } };
    Run(Context c) {
      this.c = c; app = c.getApplicationContext(); p = prefs(c); api = new Api(c);
      core = new Core(api, new Core.Store() { public String get(String k) { return p.getString("c." + k, null); } public void put(String k, String v) { p.edit().putString("c." + k, v).commit(); } public void remove(String k) { p.edit().remove("c." + k).commit(); } public List<String> keys() { List<String> l = new ArrayList<>(); for (String k : p.getAll().keySet()) if (k.startsWith("c.")) l.add(k.substring(2)); return l; } }, new Core.Out() { public void log(String s) { Dimmer.log(s); } });
    }
    /** Runs on the worker only while this connection is alive; finish() removes what is still waiting. */
    void post(Runnable x) { later(x, 0); }
    void later(Runnable x, long ms) { Message m = Message.obtain(H, new Runnable() { public void run() { if (alive) x.run(); } }); m.obj = this; H.sendMessageDelayed(m, ms); }
    void begin() {
      log("Started"); c.registerReceiver(vol, new IntentFilter("android.media.VOLUME_CHANGED_ACTION")); volSoon(3000);
      post(new Runnable() { public void run() { core.features(p.getBoolean("dim", true), p.getBoolean("mute", true), now()); core.enable(p.getBoolean("on", true), now()); core.resumeAd(adStart);
        ComponentName n = new ComponentName(c, Dimmer.class); msm = (MediaSessionManager) c.getSystemService(MEDIA_SESSION_SERVICE); try { msm.addOnActiveSessionsChangedListener(ls, n, H); attach(msm.getActiveSessions(n)); } catch (SecurityException e) { log("No notification access"); } core.resumeAd(0); check(); kick(0); later(renewTask, 120000); } });
      Thread t = new Thread(new Runnable() { public void run() { signals(); } }, "signals"); t.setDaemon(true); t.start();
    }
    /** The TV announces every volume change; wait half a second so a held button finishes first. */
    final BroadcastReceiver vol = new BroadcastReceiver() { public void onReceive(Context x, Intent i) { if (i.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", -1) == android.media.AudioManager.STREAM_MUSIC && i.getIntExtra("android.media.EXTRA_VOLUME_STREAM_VALUE", -1) != i.getIntExtra("android.media.EXTRA_PREV_VOLUME_STREAM_VALUE", -1)) volSoon(1500); /* a mute press is not a volume change; reacting to it sent the receiver an extra press */ } };
    final Runnable volTask = new Runnable() { public void run() { if (!alive || !p.getBoolean("vol", true)) return; try { if (Vol.center(api.vol())) log("Receiver volume: the TV's count was at its end, moved to the middle"); } catch (Throwable e) { Log.w("AdDimmer", "volume " + e); } } };
    void volSoon(long ms) { H.removeCallbacks(volTask); if (alive) H.postDelayed(volTask, ms); }
    void finish(Runnable after) { try { c.unregisterReceiver(vol); } catch (Throwable e) { } H.removeCallbacks(volTask); alive = false; java.lang.Process x = lc; if (x != null) x.destroy(); H.removeCallbacks(tick); H.removeCallbacksAndMessages(this); H.post(new Runnable() { public void run() { core.release(); try { if (msm != null) msm.removeOnActiveSessionsChangedListener(ls); } catch (Throwable e) { } try { if (mc != null) mc.unregisterCallback(cb); } catch (Throwable e) { } mc = null; after.run(); } }); }
    void attach(List<MediaController> l) { if (!alive) return;
      MediaController f = null; if (l != null) for (MediaController m : l) if (PRIME.equals(m.getPackageName())) { f = m; break; }
      if (f == null) { drop(); return; } if (mc != null && mc.getSessionToken().equals(f.getSessionToken())) return;
      if (mc != null) mc.unregisterCallback(cb); mc = f; mc.registerCallback(cb, H); state(mc.getPlaybackState());
    }
    void drop() { if (!alive) return; if (mc != null) { mc.unregisterCallback(cb); mc = null; } if (core.play != Core.OFF && !core.test) { core.play(Core.OFF, now()); adStart = 0; kick(0); } }
    String lastRaw = "";
    void state(PlaybackState s) { if (!alive) return; int st = s == null ? 0 : s.getState(); float v = s == null ? 0f : s.getPlaybackSpeed(); String r = st + "/" + v + "/" + (s == null ? 0 : s.getActions()); if (!r.equals(lastRaw)) { lastRaw = r; file("Prime state " + st + " speed " + v + " actions " + (s == null ? 0 : s.getActions())); } if (core.test && Core.classify(st, v, Core.OFF) == Core.OFF) return; if (core.playback(st, v, now())) { adStart = core.adStarted(); kick(0); } }
    void kick(long ms) { if (alive) { H.removeCallbacks(tick); H.postDelayed(tick, ms); } }
    void tick() {
      if (!alive) return; long d; try { d = core.step(now()); errs = 0; problem = null; } catch (Api.Refused e) { d = 30000; if (renew(true)) { kick(0); return; } paired = "NEEDED. Press Pair with this TV."; if (problem == null) log("The TV refused: open this app and pair again"); problem = "Pairing needed"; }
      catch (Throwable e) { errs++; d = Math.min(60000, 1000L << Math.min(errs, 6)); if (errs == 3) { problem = "" + e.getMessage(); log("Problem: " + e.getMessage()); } }
      if (d >= 0) kick(d);
    }
    /** Reads the history once and uses only the newest signal and app group, then follows new lines. */
    void signals() {
      if (c.checkSelfPermission("android.permission.READ_LOGS") != 0) { log("Video format detection is off, so ads are muted but not darkened"); return; }
      while (alive) { try {
          String[] last = new String[3]; scan(true, last); if (!alive) return; post(new Runnable() { public void run() { boolean a = last[0] != null && core.group(last[0], now()), b = last[1] != null && core.signal(Integer.parseInt(last[1]), now()), f = last[2] != null && core.foreground(last[2], now()); if (a || b || f) kick(0); } });
          scan(false, null);
        } catch (Throwable t) { Log.w("AdDimmer", "signals " + t); } SystemClock.sleep(3000); }
    }
    static final Pattern SIG = Pattern.compile("onReceiveHdrSignal signalType=(-?\\d+)"), GRP = Pattern.compile("PictureModeController: changeState: to:(\\w+)"), FG = Pattern.compile("^\\[\\d+,([\\w.]+)/");
    void scan(boolean history, String[] last) throws IOException {
      List<String> a = new ArrayList<>(Arrays.asList("logcat", "-v", "raw")); if (history) a.add("-d"); else { a.add("-T"); a.add("20"); } a.addAll(Arrays.asList("-b", "main", "-b", "events", "-s", "SonySystemService:I", "SVServ:I", "wm_set_resumed_activity:I"));
      java.lang.Process x = new ProcessBuilder(a).redirectErrorStream(true).start(); lc = x;
      try (BufferedReader r = new BufferedReader(new InputStreamReader(x.getInputStream()))) { String l; while (alive && (l = r.readLine()) != null) {
          Matcher g = GRP.matcher(l), s = SIG.matcher(l), f = FG.matcher(l); boolean isG = g.find(), isS = !isG && s.find(), isF = !isG && !isS && f.find(); if (!isG && !isS && !isF) continue; String v = isG ? g.group(1) : isS ? s.group(1) : f.group(1); int k = isG ? 0 : isS ? 1 : 2;
          if (history) last[k] = v; else post(new Runnable() { public void run() { if (k == 0 ? core.group(v, now()) : k == 1 ? core.signal(Integer.parseInt(v), now()) : core.foreground(v, now())) kick(0); } }); }
      } finally { x.destroy(); }
    }
    void settings() { post(new Runnable() { public void run() { core.features(p.getBoolean("dim", true), p.getBoolean("mute", true), now()); core.enable(p.getBoolean("on", true), now()); errs = 0; kick(0); } }); }
    /** On this thread and never during an ad, so it cannot collide with dimming. Reading needs no pairing, so only a write proves it. */
    void check() { post(new Runnable() { public void run() { if (core.play == Core.AD) { later(new Runnable() { public void run() { check(); } }, 5000); return; } try { paired = api.paired() ? "OK" : "NEEDED. Press Pair with this TV."; } catch (Exception e) { paired = "cannot reach the TV (" + e.getMessage() + ")"; } if (paired.equals("OK")) { errs = 0; kick(0); } } }); }
    /** On this thread and never during an ad. True when the TV gave a fresh cookie. */
    /** Only if the owner switched it on. Not during a live ad unless the TV just refused us; checked by the wall clock, so deep sleep in standby cannot stretch it. */
    boolean renew(boolean refused) { if (!p.getBoolean("renew", false) || (core.live(now()) && !refused) || !api.renewDue(refused)) return false; try { int r = api.renew(); if (r == 200) { log("Pairing renewed"); paired = "OK"; problem = null; errs = 0; return true; } if (r == 401) { paired = "NEEDED. Press Pair with this TV."; problem = "The TV wants a new PIN"; log("The TV wants a new PIN: open this app and press Pair"); } else log("Pairing renewal: the TV answered " + r + "; trying again within 30 minutes"); } catch (Exception e) { log("Pairing renewal failed: " + e.getMessage() + "; trying again within 30 minutes"); } return false; }
    final Runnable renewTask = new Runnable() { public void run() { if (!alive) return; renew(false); later(this, 30 * 60 * 1000L); } };
    void test() { post(new Runnable() { public void run() { if (core.play == Core.AD) { log("An ad is on now, so no test"); return; } log(core.known() ? "Test: pretending an ad for 8 seconds" : "Test: sound only, the video format is not known yet. Play any video and try again"); core.test(true, now()); kick(0); later(new Runnable() { public void run() { core.test(false, now()); if (mc != null) state(mc.getPlaybackState()); kick(0); } }, 8000); } }); }
  }
}
