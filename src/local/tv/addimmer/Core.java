package local.tv.addimmer;
import java.util.*;
/** Decision logic only, no Android code, so it can be tested off the TV.
 *  The TV keeps picture values per app group, signal (0 SDR, 1 HDR10, 3 Dolby Vision) and picture mode, and only the set on screen can be read or written.
 *  A set that reads exactly DIM is one we dimmed. The picture is never dimmed before both the app group and the signal are known. */
public class Core {
  public interface Tv { /** {brightness, contrast, xtendedDynamicRange, pictureMode} */ String[] get() throws Exception; void set(String b, String c, String x) throws Exception; boolean muted() throws Exception; void mute(boolean m) throws Exception; }
  public interface Store { String get(String k); void put(String k, String v); void remove(String k); List<String> keys(); }
  public interface Out { void log(String s); }
  public static final String DIM = "0,0,off", VIDEO = "AndroidWorldVideo"; public static final long MAX_AD_MS = 10 * 60000L, SETTLE = 600, LOST_MS = 5000, UNKNOWN_MS = 60000, NEW_AD_GAP = 5000, ARM_OLD = 120000; static final String MUTE = "mute";
  public static final int OFF = 0, AD = 1, SHOW = 2;
  final Tv tv; final Store st; final Out out;
  int play = OFF, sig = -1, strikes, muteTries, dimTries, mergeTries; long adStart, carry, lastEvent = -1000000, darkAt = -1, brightAt = -1; String darkKey = "", brightKey = "", grp;
  boolean override, on = true, muteDone, dimOn = true, muteOn = true, test;
  final Set<String> thisAd = new HashSet<>();
  public Core(Tv tv, Store st, Out out) { this.tv = tv; this.st = st; this.out = out; }
  /** Android PlaybackState: 3 = playing, 0/1/7 = none/stopped/error; paused and buffering keep the last answer. */
  public static int classify(int state, float speed, int prev) { return state == 3 ? (speed == 0f ? AD : SHOW) : state == 0 || state == 1 || state == 7 ? OFF : prev; }
  int raw = -1; long pauseAt = -1, armAt; boolean why, ownerOn, muteGone, dimGone, primeMoved;
  /** Prime's raw state. A pause or a buffering stretch that ends in another frozen-speed playback starts a new ad:
   *  Prime's menu and its pre-roll ads can both read playing at speed 0 with nothing in between. */
  public boolean playback(int state, float speed, long now) { int prev = raw; raw = state; int c = classify(state, speed, play);
    if (state != prev && (now - adStart > MAX_AD_MS || !PRIME.equals(fg))) primeMoved = true; if ((state == 2 || state == 6) && prev != 2 && prev != 6) pauseAt = now;
    if (c == AD && play == AD && !test && state == 3 && (prev == 2 || prev == 6)) { long gap = pauseAt < 0 ? 0 : now - pauseAt; pauseAt = -1;
      // a short pause or buffering stretch is the same ad: keep the owner's choices and the 10-minute clock
      if (gap >= NEW_AD_GAP || now - adStart > MAX_AD_MS) { rearm(now, "Ad (again, after a pause)"); return true; }
      // a short stop long after this ad state began, after you had unmuted or changed the picture: likely a title starting from Prime's menu.
      // Mute and darken the new ad, but keep the 10-minute clock.
      if (now - armAt > ARM_OLD && (ownerOn || override && !dimGone)) { long a = adStart; rearm(now, "Ad (new, after a short stop)"); adStart = a; return true; } return false; }
    if (state == 3) pauseAt = -1; return play(c, now); }
  void rearm(long now, String msg) { touch(now); armAt = now; if (raw == 2 || raw == 6) pauseAt = now; override = dimGone; muteDone = muteGone; muteTries = dimTries = 0; primeMoved = false; thisAd.clear(); adStart = now; carry = 0; why = false; ownerOn = false; out.log(msg); }
  /** After a restart inside an ad: the time the ad began, so the 10 minute limit does not start over. */
  public void resumeAd(long start) { carry = start; }
  public long adStarted() { return play == AD && !test ? adStart : 0; }
  public boolean play(int p, long now) {
    if (p == play && !test) return false;
    test = false; play = p; touch(now); override = false; muteDone = false; muteGone = dimGone = primeMoved = false; muteTries = dimTries = 0; thisAd.clear(); why = false; ownerOn = false; if (p == AD) adStart = carry > 0 && carry <= now ? carry : now; carry = 0; armAt = now;
    out.log(p == AD ? "Ad" : p == SHOW ? "Show" : "Prime closed"); return true;
  }
  /** A pretend ad on whatever is on screen, started by the owner. Any real change from Prime ends it. */
  public void test(boolean start, long now) { if (start && play == AD) return; if (start) { play(AD, now); test = true; } else if (test) play(OFF, now); }
  void touch(long now) { lastEvent = now; strikes = 0; mergeTries = 0; darkAt = brightAt = -1; }
  public boolean signal(int s, long now) { if (s == sig) return false; sig = s; touch(now); return true; }
  public boolean group(String g, long now) { if (g.equals(grp)) return false; grp = g; touch(now); return true; }
  public void enable(boolean b, long now) { boolean was = on; on = b; lastEvent = now; if (b && !was) { override = false; muteDone = false; muteTries = dimTries = 0; } }
  public void features(boolean dim, boolean mute, long now) { if (mute && !muteOn) { muteDone = false; muteTries = 0; } dimOn = dim; muteOn = mute; lastEvent = now; }
  /** The app on screen. Prime's player can report an ad while it sits behind YouTube, so only Prime in front counts. */
  public static final String PRIME = "com.amazon.amazonvideo.livingroom"; public String fg;
  public boolean foreground(String p, long now) { if (p.equals(fg)) return false; boolean known = fg != null, was = PRIME.equals(fg), is = PRIME.equals(p); if (known && was != is) out.log(is ? "Prime on screen" : "Prime left the screen"); fg = p;
    // back in Prime after the 10 minutes: a fresh ad only if Prime itself changed since; otherwise the stale state stays released
    if (known && is && !was && play == AD && !test && now - adStart > MAX_AD_MS && primeMoved) { rearm(now, "Ad (Prime back on screen)"); return true; } touch(now); override = dimGone; dimTries = 0; thisAd.clear(); return true; }
  boolean live(long now) { return play == AD && on && now - adStart <= MAX_AD_MS && (test || ((grp == null || grp.equals(VIDEO)) && (fg == null || fg.equals(PRIME)))); }
  boolean mayDim(long now) { return live(now) && dimOn && !override && known(); }
  static String fallback(int sig, String mode) { boolean n = "custom".equals(mode); return sig == 3 ? "30,90,high" : sig == 1 ? (n ? "25,90,medium" : "50,90,high") : (n ? "5,90,low" : "40,90,high"); }
  /** Mute has no settle time. Only a mute we made is undone, and unmuting by remote during an ad is respected. */
  void sound(long now) throws Exception {
    if (live(now) && muteOn) {
      if (muteDone) { if (!ownerOn && st.get(MUTE) != null && !tv.muted()) { ownerOn = true; out.log("Sound turned on during the ad (remote or volume key); leaving it on"); } return; } String mine = st.get(MUTE);
      if (mine == null && tv.muted()) { muteDone = true; out.log("The TV was already muted, so the sound was left alone"); return; }
      if (mine == null) st.put(MUTE, "1"); if (muteTries == 0 && !tv.muted()) tv.mute(true);
      if (tv.muted()) { muteDone = true; if (mine == null) out.log("Muted"); } else if (++muteTries >= 3) { st.remove(MUTE); muteDone = muteGone = true; out.log("Could not mute this output"); }
    } else if (st.get(MUTE) != null) { if (muteTries < 3 && tv.muted()) tv.mute(false); if (tv.muted() && ++muteTries < 3) throw new IllegalStateException("could not turn the sound back on"); st.remove(MUTE); muteDone = false; boolean stuck = muteTries >= 3; muteTries = 0; out.log(stuck ? "Could not turn the sound back on; press mute on the remote" : "Sound back"); }
  }
  static String vals(String[] g) { return g[0] + "," + g[1] + "," + g[2]; }
  String[] read() throws Exception { String[] g = tv.get(); for (String v : g) if (v == null || v.isEmpty()) throw new IllegalStateException("incomplete answer from TV"); return g; }
  String key(String[] g) { return "v|" + grp + "|" + sig + "|" + g[3]; }
  /** One pass. Returns ms until the next pass is needed, or -1 to wait for an event. */
  public long step(long now) throws Exception {
    if (live(now)) why = false; else if (play == AD && !test && !why) { why = true; out.log(!on ? "Ad, but the dimmer is switched off" : now - adStart > MAX_AD_MS ? "10-minute limit reached: sound and picture back" : grp != null && !grp.equals(VIDEO) ? "Ad, but the picture group is " + grp : "Ad, but Prime is not on screen (another app is)"); }
    Exception snd = null; try { sound(now); } catch (Exception e) { snd = e; }
    long d = picture(now); if (snd != null) throw snd; return live(now) && muteOn && !muteDone ? Math.min(d < 0 ? 1000 : d, 1000) : d;
  }
  long picture(long now) throws Exception {
    if (now - lastEvent < SETTLE) return SETTLE - (now - lastEvent);
    String[] g = read(); String cur = vals(g), key = key(g); boolean dark = cur.equals(DIM);
    String tmp = st.get("t|" + g[3]);
    if (!dark && tmp != null && known() && st.get(key) != null) { // a temporary default is showing and we now know which save belongs here
      if (cur.equals(tmp)) { put(st.get(key)); if (vals(read()).equals(st.get(key))) { st.remove(key); st.remove("t|" + g[3]); out.log("Your own picture is back"); } return 1000; }
      st.remove("t|" + g[3]);
    }
    if (mayDim(now)) {
      darkAt = -1; if (dark) { strikes = 0; brightAt = -1; if (st.get(key) != null) thisAd.add(key); return 4000; }
      if (sameSignal(key)) { if (++strikes >= 3) { override = true; out.log("You changed the picture during the ad, leaving it alone"); } return 1000; }
      String bid = key + "=" + cur; if (brightAt < 0 || !bid.equals(brightKey)) { brightAt = now; brightKey = bid; return SETTLE; } else if (dimTries == 0 && now - brightAt < SETTLE) return SETTLE - (now - brightAt);
      String prev = st.get(key); st.put(key, prev == null ? cur : dimTries == 0 ? merge(cur, prev) : fill(cur, prev)); tv.set("0", "0", "off"); g = read();
      if (vals(g).equals(DIM) && key(g).equals(key)) { brightAt = -1; dimTries = 0; thisAd.add(key); out.log("Dimmed (was " + cur + ", " + g[3] + ", signal " + sig + ")"); return 4000; }
      if (++dimTries >= 5) { override = dimGone = true; out.log("The TV did not take the dimming"); } return 1000;
    }
    if (dark) {
      String id = key + "=" + cur; if (darkAt < 0 || !id.equals(darkKey)) { darkAt = now; darkKey = id; return SETTLE; }
      String from = st.get(key) != null ? key : other(key), v = from == null ? null : st.get(from), src = ""; long need = v != null ? SETTLE : known() || !saved() ? LOST_MS : UNKNOWN_MS; if (now - darkAt < need) return Math.max(100, Math.min(1000, need - (now - darkAt)));
      if (v == null) { v = fallback(sig, g[3]); src = " (default)"; }
      if (from == null && saved()) st.put("t|" + g[3], v);
      put(v); g = read();
      if (vals(g).equals(v) && key(g).equals(key)) { if (from != null) st.remove(from); darkAt = -1; out.log("Restored " + v + src); }
      return 1000;
    }
    String mine = known() ? st.get(key) : null;
    if (mine != null && !live(now)) { // part of our dimming is still on this set (you changed the rest during the ad), or a save is left over
      String id = key + "=" + cur; if (darkAt < 0 || !id.equals(darkKey)) { darkAt = now; darkKey = id; return SETTLE; }
      String m = merge(cur, mine); long need = m.equals(cur) ? LOST_MS : SETTLE; if (now - darkAt < need) return Math.min(1000, need - (now - darkAt)); darkAt = -1; if (mergeTries >= 3) return 60000;
      if (m.equals(cur)) { st.remove(key); out.log("Kept your picture " + cur); return 1000; }
      put(m); g = read(); if (vals(g).equals(m) && key(g).equals(key)) { st.remove(key); out.log("Put back " + m + ", keeping your own change"); } else if (++mergeTries == 3) out.log("The TV did not take the picture back"); return 1000;
    }
    darkAt = -1; if (play == AD && live(now)) return 4000; if (now - lastEvent < 15000) return 1500;
    return st.keys().isEmpty() ? -1 : 60000;
  }
  void put(String v) throws Exception { String[] p = v.split(","); tv.set(p[0], p[1], p[2]); }
  /** Each of brightness, contrast and peak luminance that still has its dimmed value gets the saved value back; anything you set yourself stays. */
  static String merge(String cur, String saved) { String[] c = cur.split(","), v = saved.split(","), d = DIM.split(","); if (!c[1].equals(d[1])) return cur; StringBuilder b = new StringBuilder(); for (int i = 0; i < 3; i++) { if (i > 0) b.append(','); b.append(c[i].equals(d[i]) ? v[i] : c[i]); } return b.toString(); }
  /** Retry after our own write did not take: every value that reads as dimmed is ours, the rest is the TV's or the owner's. */
  static String fill(String cur, String saved) { String[] c = cur.split(","), v = saved.split(","), d = DIM.split(","); StringBuilder b = new StringBuilder(); for (int i = 0; i < 3; i++) { if (i > 0) b.append(','); b.append(c[i].equals(d[i]) ? v[i] : c[i]); } return b.toString(); }
  boolean known() { return grp != null && sig >= 0; }
  boolean saved() { for (String k : st.keys()) if (k.startsWith("v|")) return true; return false; }
  /** The format is not known yet: use the only save with the same picture mode, if there is exactly one. Saves always carry a known group and signal. */
  String other(String key) {
    String mode = key.substring(key.lastIndexOf('|')), hit = null;
    for (String k : st.keys()) if (!known() && k.startsWith("v|") && k.endsWith(mode)) { if (hit != null) return null; hit = k; }
    return hit;
  }
  /** Last act before this connection ends: give the sound and picture back now, without waiting. */
  public void release() {
    play = OFF; test = false;
    for (int i = 0; i < 3; i++) try { sound(lastEvent); break; } catch (Exception e) { }
    for (int i = 0; i < 3; i++) try { String[] g = read(); if (!vals(g).equals(DIM)) return; String k = key(g), from = st.get(k) != null ? k : other(k); if (from == null && saved()) return; // the next connection sorts it out
      String v = from != null ? st.get(from) : fallback(sig, g[3]); put(v); if (vals(read()).equals(v)) { if (from != null) st.remove(from); out.log("Restored " + v + " before stopping"); return; } } catch (Exception e) { }
  }
  boolean sameSignal(String key) { String p = key.substring(0, key.lastIndexOf('|') + 1); for (String k : thisAd) if (k.startsWith(p)) return true; return false; }
}
