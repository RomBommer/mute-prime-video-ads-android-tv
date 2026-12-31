import local.tv.addimmer.Core; import local.tv.addimmer.Vol; import local.tv.addimmer.Pairing; import java.util.*; import java.nio.file.*; import java.util.regex.*;
public class CoreTest {
  static int fails; static void ok(boolean c, String n) { if (!c) { fails++; System.out.println("FAIL " + n); } }
  static void known(boolean c, String n) { if (!c) System.out.println("KNOWN " + n.substring(0, Math.min(n.length(), 120))); }
  /** Fake TV: separate values per signal and mode; real signal can lead or lag the reported one. */
  static class Sim implements Core.Tv { Map<String,String> m = new TreeMap<>(); int real; String mode = "custom", g = ""; boolean broken; int writes;
    Sim() { for (int s : new int[]{0,1,3}) for (String x : new String[]{"custom","standard"}) { m.put(s + x, (s*10+5) + "," + (x.equals("custom") ? 90 : 88) + ",low"); m.put("G" + s + x, (s*10+6) + ",87,medium"); } }
    boolean mu, noMute, noDim; int mw; public boolean muted() throws Exception { if (broken) throw new Exception("down"); return mu; } public void mute(boolean b) throws Exception { if (broken) throw new Exception("down"); mw++; if (!noMute) mu = b; }
    String k() { return g + real + mode; }
    public String[] get() throws Exception { if (broken) throw new Exception("down"); String[] a = m.get(k()).split(","); return new String[]{a[0], a[1], a[2], mode}; }
    public void set(String b, String c, String x) throws Exception { if (broken) throw new Exception("403"); writes++; if (noDim) return; m.put(k(), b + "," + c + "," + x); } }
  static class St implements Core.Store { Map<String,String> m = new TreeMap<>(); public String get(String k) { return m.get(k); } public void put(String k, String v) { m.put(k, v); } public void remove(String k) { m.remove(k); } public List<String> keys() { return new ArrayList<>(m.keySet()); } }
  static long t = 0; static void run(Core c, long ms) { long end = t + ms, next = t; while (t < end) { if (t >= next) { long d; try { d = c.step(t); } catch (Exception e) { d = 2000; if (!"down".equals(e.getMessage()) && !"403".equals(e.getMessage()) && !String.valueOf(e.getMessage()).startsWith("could not turn")) throw new RuntimeException(e); } next = d < 0 ? Long.MAX_VALUE : t + d; if (d == 0) throw new RuntimeException("busy loop"); } t += 100; } }
  static List<String> said = new ArrayList<>(); static Core mk(Sim s, St st) { said.clear(); Core c = new Core(s, st, x -> said.add(x)); c.signal(s.real, t); c.group("AndroidWorldVideo", t); run(c, 700); return c; }
  public static void main(String[] a) throws Exception {
    ok(Core.classify(3, 0f, Core.OFF) == Core.AD, "playing at speed 0 is an ad"); ok(Core.classify(3, 1f, Core.AD) == Core.SHOW, "speed 1 is show"); ok(Core.classify(2, 0f, Core.AD) == Core.AD, "pause keeps ad"); ok(Core.classify(6, 0f, Core.SHOW) == Core.SHOW, "buffering keeps show"); ok(Core.classify(0, 0f, Core.AD) == Core.OFF, "closed");
    { Sim s = new Sim(); St st = new St(); Core c = mk(s, st); String o = s.m.get("0custom"); c.playback(3, 0f, t); run(c, 1500); ok(s.m.get("0custom").equals(Core.DIM), "dims within 1.5 s"); c.playback(3, 1f, t); run(c, 2500); ok(s.m.get("0custom").equals(o), "restores within 2.5 s"); ok(st.m.isEmpty(), "store empty"); }
    { Sim s = new Sim(); St st = new St(); Core c = mk(s, st); c.playback(3, 0f, t); run(c, 3000); s.mode = "standard"; run(c, 6000); ok(s.m.get("0standard").equals("5,88,low"), "switching mode escapes the dark"); c.playback(3, 1f, t); run(c, 3000); s.mode = "custom"; run(c, 61000); ok(s.m.get("0custom").equals("5,90,low"), "first mode restored later"); }
    { Sim s = new Sim(); Core c = mk(s, new St()); c.playback(3, 0f, t); run(c, 3000); s.m.put("0custom", "20,90,low"); run(c, 8000); ok(s.m.get("0custom").equals("20,90,low"), "owner raising brightness in an ad wins"); }
    { Sim s = new Sim(); Core c = mk(s, new St()); c.playback(3, 0f, t); run(c, 605000); ok(s.m.get("0custom").equals("5,90,low"), "never dark longer than 10 min"); }
    { Sim s = new Sim(); St st = new St(); Core c = mk(s, st); c.playback(3, 0f, t); run(c, 3000); Core d = mk(s, st); run(d, 3000); ok(s.m.get("0custom").equals("5,90,low"), "restart during an ad restores"); }
    { Sim s = new Sim(); s.m.put("0custom", Core.DIM); Core c = mk(s, new St()); run(c, 9000); ok(!s.m.get("0custom").equals(Core.DIM), "lost store still gives a picture"); }
    { Sim s = new Sim(); Core c = mk(s, new St()); c.playback(3, 0f, t); s.broken = true; run(c, 5000); s.broken = false; run(c, 3000); ok(s.m.get("0custom").equals(Core.DIM), "recovers after TV API outage"); c.playback(3, 1f, t); s.broken = true; run(c, 9000); s.broken = false; run(c, 3000); ok(s.m.get("0custom").equals("5,90,low"), "restores after outage"); }
    { Sim s = new Sim(); Core c = mk(s, new St()); c.enable(false, t); c.playback(3, 0f, t); run(c, 5000); ok(s.writes == 0, "switched off does nothing"); }
    { Sim s = new Sim(); s.mu = true; Core c = mk(s, new St()); c.playback(3, 0f, t); run(c, 3000); c.playback(3, 1f, t); run(c, 3000); ok(s.mu, "owner's own mute is kept"); }
    { Sim s = new Sim(); Core c = mk(s, new St()); c.playback(3, 0f, t); run(c, 300); ok(s.mu, "mutes at once"); s.mu = false; run(c, 9000); ok(!s.mu, "unmuting during an ad is respected"); c.playback(3, 1f, t); run(c, 300); ok(!s.mu, "still on"); }
    { Sim s = new Sim(); St st = new St(); Core c = mk(s, st); c.playback(3, 0f, t); run(c, 3000); Core d = mk(s, st); run(d, 2000); ok(!s.mu, "restart during an ad gives sound back"); }
    { Sim s = new Sim(); Core c = mk(s, new St()); c.playback(3, 0f, t); run(c, 3000); c.playback(0, 0f, t); run(c, 300); ok(!s.mu, "leaving Prime gives sound back at once"); }
    { Sim s = new Sim(); Core c = mk(s, new St()); c.playback(3, 0f, t); run(c, 605000); ok(!s.mu, "never muted longer than 10 min"); }
    { Sim s = new Sim(); Core c = mk(s, new St()); c.playback(3, 0f, t); run(c, 3000); c.enable(false, t); run(c, 3000); ok(!s.mu && s.m.get("0custom").equals("5,90,low"), "switching off mid-ad gives everything back"); }
    { Sim s = new Sim(); St st = new St(); Core c = mk(s, st); c.group("AndroidWorldVideo", t); c.playback(3, 0f, t); run(c, 3000); s.g = "G"; c.group("AndroidWorldGeneral", t); run(c, 9000); ok(s.m.get("G0custom").equals("6,87,medium") && !s.mu, "leaving Prime mid-ad never darkens or mutes another app"); s.g = ""; c.play(Core.OFF, t); c.group("AndroidWorldVideo", t); run(c, 3000); ok(s.m.get("0custom").equals("5,90,low"), "Prime's own picture comes back later"); }
    { Sim s = new Sim(); St st = new St(); Core c = new Core(s, st, x -> {}); c.playback(3, 0f, t); run(c, 5000); ok(s.writes == 0 && s.mu, "unknown signal and group: mutes but never darkens"); c.group("AndroidWorldVideo", t); run(c, 5000); ok(s.writes == 0, "unknown signal: still never darkens"); c.signal(0, t); run(c, 3000); ok(s.m.get("0custom").equals(Core.DIM), "darkens once both are known"); for (String k : st.m.keySet()) ok(!k.contains("null") && !k.contains("|-1|"), "no key without signal or group: " + k); c.playback(3, 1f, t); run(c, 3000); ok(s.m.get("0custom").equals("5,90,low"), "exact values back"); }
    { Sim s = new Sim(); St st = new St(); Core c = mk(s, st); c.playback(3, 0f, t); run(c, 3000); Core d = new Core(s, st, x -> {}); d.playback(3, 1f, t); run(d, 2500); d.signal(0, t); d.group("AndroidWorldVideo", t); run(d, 3000); ok(s.m.get("0custom").equals("5,90,low"), "restart with late detection restores the exact values"); }
    { Sim s = new Sim(); St st = new St(); Core c = mk(s, st); c.playback(3, 0f, t); long start = c.adStarted(); run(c, 400000); Core d = new Core(s, st, x -> {}); d.resumeAd(start); d.playback(3, 0f, t); d.signal(0, t); d.group("AndroidWorldVideo", t); run(d, 206000); ok(s.m.get("0custom").equals("5,90,low") && !s.mu, "10 minute limit survives a restart"); }
    { Sim s = new Sim(); s.noMute = true; St st = new St(); Core c = mk(s, st); c.playback(3, 0f, t); run(c, 9000); ok(s.mw == 1 && st.get("mute") == null && said.contains("Could not mute this output"), "failed mute gives up and says so"); ok(s.m.get("0custom").equals(Core.DIM), "still darkens"); }
    { Sim s = new Sim(); s.noDim = true; Core c = mk(s, new St()); c.playback(3, 0f, t); run(c, 20000); ok(s.writes == 5 && said.contains("The TV did not take the dimming") && !String.valueOf(said).contains("You changed"), "dim that does not take is reported as that"); }
    { Sim s = new Sim(); St st = new St(); Core c = mk(s, st); s.g = "G"; c.group("AndroidWorldPartner", t); run(c, 1000); c.test(true, t); run(c, 3000); ok(s.m.get("G0custom").equals(Core.DIM) && s.mu, "Test now works from the app's own screen"); c.test(false, t); run(c, 3000); ok(s.m.get("G0custom").equals("6,87,medium") && !s.mu && st.m.isEmpty(), "test puts everything back"); }
    { Sim s = new Sim(); s.m.put("0custom", "17,83,medium"); St st = new St(); Core c = mk(s, st); c.playback(3, 0f, t); run(c, 3000); Core d = new Core(s, st, x -> {}); run(d, 20000); ok(s.m.get("0custom").equals("17,83,medium") && st.m.isEmpty(), "power cut, format unknown: the owner's values come back, not defaults"); }
    { Sim s = new Sim(); St st = new St(); st.put("v|AndroidWorldVideo|1|custom", "9,9,low"); st.put("v|AndroidWorldVideo|0|custom", "17,83,medium"); s.m.put("0custom", Core.DIM); Core d = new Core(s, st, x -> {}); run(d, 20000); ok(s.m.get("0custom").equals(Core.DIM) && st.m.size() == 2, "two saves and format unknown: waits"); d.signal(0, t); d.group("AndroidWorldVideo", t); run(d, 3000); ok(s.m.get("0custom").equals("17,83,medium"), "then restores the right one"); }
    { Sim s = new Sim(); St st = new St(); st.put("v|AndroidWorldVideo|1|custom", "9,9,low"); st.put("v|AndroidWorldVideo|0|custom", "8,8,low"); s.m.put("0custom", Core.DIM); Core d = new Core(s, st, x -> {}); run(d, 70000); ok(!s.m.get("0custom").equals(Core.DIM), "still never dark for good"); }
    { Sim s = new Sim(); s.m.put("0custom", "17,83,medium"); St st = new St(); Core c = mk(s, st); c.playback(3, 0f, t); run(c, 3000); c.release(); ok(s.m.get("0custom").equals("17,83,medium") && !s.mu && st.m.isEmpty(), "connection dropped mid-ad: picture and sound back at once"); }
    { Sim s = new Sim(); St st = new St(); Core c = new Core(s, st, x -> {}); c.test(true, t); run(c, 3000); ok(s.writes == 0 && s.mu, "Test now before the format is known: sound only"); c.test(false, t); run(c, 2000); ok(!s.mu && st.m.isEmpty(), "and the sound comes back"); }
    { Sim s = new Sim(); St st = new St(); st.put("v|AndroidWorldVideo|1|custom", "9,9,low"); st.put("v|AndroidWorldVideo|0|custom", "17,83,medium"); s.m.put("0custom", Core.DIM); Core d = new Core(s, st, x -> {}); run(d, 70000); ok(s.m.get("0custom").equals("5,90,low"), "temporary default after a minute"); d.signal(0, t); d.group("AndroidWorldVideo", t); run(d, 70000); ok(s.m.get("0custom").equals("17,83,medium"), "own values replace the temporary default");  ok(st.get("v|AndroidWorldVideo|1|custom") != null, "the other save is kept"); }
    { Sim s = new Sim(); St st = new St(); st.put("v|AndroidWorldVideo|1|custom", "9,9,low"); st.put("v|AndroidWorldVideo|0|custom", "17,83,medium"); s.m.put("0custom", Core.DIM); Core d = new Core(s, st, x -> {}); run(d, 70000); d.signal(0, t); d.group("AndroidWorldVideo", t); d.playback(3, 0f, t); run(d, 5000); ok(s.m.get("0custom").equals(Core.DIM), "an ad right then still dims"); d.playback(3, 1f, t); run(d, 4000); ok(s.m.get("0custom").equals("17,83,medium"), "and the owner's values survive it"); }
    { Sim s = new Sim(); St st = new St(); st.put("v|AndroidWorldVideo|1|custom", "9,9,low"); st.put("v|AndroidWorldVideo|0|custom", "8,8,low"); s.m.put("0custom", Core.DIM); Core d = new Core(s, st, x -> {}); d.release(); ok(st.m.size() == 2, "stopping with unclear saves keeps them"); run(d, 70000); ok(!s.m.get("0custom").equals(Core.DIM), "next pass still lights the screen"); }
    { // receiver volume: v = the TV's count, rcv = the real receiver, one step per count change
      class D implements Vol.Dev { int v, rcv = 40; boolean rx = true, mu, stuck; D(int v) { this.v = v; } public boolean receiver() { return rx; } public boolean muted() { return mu; } public int now() { return v; } public int max() { return 100; } public void to(int n) { if (stuck || n == v) return; rcv += n > v ? 1 : -1; v = n; } }
      D d = new D(100); ok(Vol.center(d) && d.v == 51 && d.rcv == 40, "top: centred, receiver unchanged"); d = new D(0); ok(Vol.center(d) && d.v == 49 && d.rcv == 40, "bottom: centred, receiver unchanged"); d = new D(60); ok(!Vol.center(d) && d.v == 60, "middle: untouched");
      d = new D(0); d.rx = false; ok(!Vol.center(d) && d.v == 0, "TV speakers at 0 stay at 0"); d = new D(100); d.rx = false; ok(!Vol.center(d) && d.v == 100, "TV speakers at max untouched"); d = new D(0); d.mu = true; ok(!Vol.center(d) && d.v == 0, "muted: untouched"); d = new D(100); d.stuck = true; ok(!Vol.center(d), "count that will not move is left alone"); }
    { // receiver mute is a toggle: one owner press must undo one app mute, with no extra presses from the app
      Sim s = new Sim(); St st = new St(); Core c = mk(s, st); int before = s.mw; c.playback(3, 0f, t); run(c, 3000); c.playback(3, 1f, t); run(c, 3000); ok(s.mw - before == 2 && !s.mu, "one mute and one unmute per ad, nothing more: " + (s.mw - before)); }
    { Sim s = new Sim(); St st = new St(); Core c = mk(s, st); c.playback(3, 0f, t); run(c, 3000); int w = s.mw; s.noMute = true; c.playback(3, 1f, t); run(c, 20000); ok(s.mw - w <= 3 && st.get("mute") == null, "unmute that will not take: at most 3 tries, then stops: " + (s.mw - w)); }
    { Sim s = new Sim(); St st = new St(); Core c = mk(s, st); c.foreground("com.google.android.youtube.tv", t); int w = s.writes, m = s.mw; c.playback(3, 0f, t); run(c, 20000); ok(s.writes == w && s.mw == m && !s.mu, "Prime behind YouTube says ad: YouTube is never darkened or muted"); }
    { Sim s = new Sim(); St st = new St(); Core c = mk(s, st); c.foreground(Core.PRIME, t); c.playback(3, 0f, t); run(c, 3000); ok(s.m.get("0custom").equals(Core.DIM) && s.mu, "Prime in front: ad darkened and muted"); c.foreground("org.smarttube.stable", t); run(c, 3000); ok(s.m.get("0custom").equals("5,90,low") && !s.mu && st.m.isEmpty(), "switching to another app mid-ad gives picture and sound back"); c.foreground(Core.PRIME, t); run(c, 3000); ok(s.m.get("0custom").equals(Core.DIM) && s.mu, "back to Prime during the ad: dark again " + s.m.get("0custom") + " mu=" + s.mu); }
    { Sim s = new Sim(); St st = new St(); Core c = mk(s, st); c.foreground("com.google.android.youtube.tv", t); c.test(true, t); run(c, 3000); ok(s.m.get("0custom").equals(Core.DIM) && s.mu, "Test now works whatever app is in front"); c.test(false, t); run(c, 3000); ok(!s.mu, "test ends"); }
    // v1.5: what the dimmer left behind is put back after the ad; the owner's own changes stay
    { Sim s = new Sim(); St st = new St(); Core c = mk(s, st); c.playback(3, 0f, t); run(c, 3000); s.m.put("0custom", "20,0,off"); run(c, 8000); ok(s.m.get("0custom").equals("20,0,off"), "owner change during the ad is left alone"); c.playback(3, 1f, t); run(c, 3000); ok(s.m.get("0custom").equals("20,90,low") && st.m.isEmpty(), "after the ad: contrast and peak back, owner's brightness kept " + s.m.get("0custom") + st.m); }
    { Sim s = new Sim(); St st = new St(); Core c = mk(s, st); c.playback(3, 0f, t); run(c, 3000); s.m.put("0custom", "30,80,high"); run(c, 8000); c.playback(3, 1f, t); run(c, 7000); ok(s.m.get("0custom").equals("30,80,high") && st.m.isEmpty(), "owner changed all three: kept, save cleared after the 5 s wait " + s.m.get("0custom") + st.m); }
    { Sim s = new Sim(); St st = new St(); st.put("v|AndroidWorldVideo|0|custom", "5,90,low"); s.m.put("0custom", "25,0,low"); Core c = mk(s, st); c.foreground("com.google.android.youtube.tv", t); run(c, 3000); ok(s.m.get("0custom").equals("25,90,low") && st.m.isEmpty(), "left-over contrast 0 fixed on YouTube, brightness kept " + s.m.get("0custom")); }
    { Sim s = new Sim(); St st = new St(); s.m.put("0custom", "25,0,low"); Core c = mk(s, st); run(c, 5000); ok(s.m.get("0custom").equals("25,0,low") && s.writes == 0, "no save: the owner's values are never touched"); }
    { Sim s = new Sim(); St st = new St(); st.put("v|AndroidWorldVideo|0|custom", "5,90,low"); s.m.put("0custom", "25,0,low"); Core d = new Core(s, st, x -> {}); run(d, 5000); ok(s.m.get("0custom").equals("25,0,low") && st.m.size() == 1, "format unknown: waits, save kept"); }
    { Sim s = new Sim(); St st = new St(); Core c = mk(s, st); c.foreground(Core.PRIME, t); c.playback(3, 0f, t); run(c, 3000); s.m.put("0custom", "20,0,off"); run(c, 8000); c.foreground("org.smarttube.stable", t); run(c, 3000); ok(s.m.get("0custom").equals("20,90,low") && !s.mu && st.m.isEmpty(), "owner change then leaving Prime mid-ad: leftovers back " + s.m.get("0custom")); }
    { Sim s = new Sim(); St st = new St(); Core c = mk(s, st); c.foreground(Core.PRIME, t); c.foreground("com.google.android.youtube.tv", t); c.foreground("com.spocky.projengmenu", t); c.foreground(Core.PRIME, t); ok(said.contains("Prime left the screen") && said.contains("Prime on screen") && said.stream().filter(x -> x.startsWith("Prime ")).count() == 2, "Prime on or off screen is logged once per change " + said); }
    { long D = 24L * 3600 * 1000, n = 100 * D;
      ok(!Pairing.due(false, false, false, 0, 0, true, n), "no cookie: never asks"); ok(!Pairing.due(true, true, false, 0, 0, true, n), "permanent key: never asks"); ok(!Pairing.due(true, false, true, 0, 0, true, n), "TV wants a PIN: stops asking");
      ok(Pairing.due(true, false, false, 0, 0, false, n), "pairing age unknown: renew"); ok(!Pairing.due(true, false, false, n - D, 0, false, n), "1 day old: wait"); ok(Pairing.due(true, false, false, n - 8 * D, 0, false, n), "8 days old: renew");
      ok(Pairing.due(true, false, false, n - D, 0, true, n), "refused: renew at once"); ok(!Pairing.due(true, false, false, n - 8 * D, n - 600000, true, n), "tried 10 minutes ago: wait"); ok(Pairing.due(true, false, false, n - 8 * D, n - 1200000, true, n), "tried 20 minutes ago: try again"); ok(Pairing.due(true, false, false, n + D, 0, false, n), "clock went backwards: renew"); }
    // ===== review cases (adversarial review of 1.5) =====
    // R1: the ad was SDR, the show is Dolby Vision. The TV switches sets between two passes and the signal report is 0.1 s late.
    { Sim s = new Sim(); s.m.put("0custom", "17,83,medium"); St st = new St(); Core c = mk(s, st); c.playback(3, 0f, t); run(c, 3000);
      c.playback(3, 1f, t); run(c, 1200); s.real = 3; run(c, 100); c.signal(3, t); run(c, 5000);
      ok(st.get("v|AndroidWorldVideo|0|custom") != null && s.m.get("3custom").equals("35,90,low"), "R1 still-dark SDR set keeps its save, DV set untouched: store=" + st.m + " dv=" + s.m.get("3custom") + " log=" + said);
      s.real = 0; c.signal(0, t); run(c, 8000); ok(s.m.get("0custom").equals("17,83,medium"), "R1 SDR set later gets the owner's values, not a default: " + s.m.get("0custom") + " log=" + said); }
    // R1b: same, the owner's DV set has peak luminance off (a mode with peak luminance off)
    { Sim s = new Sim(); s.m.put("0custom", "17,83,medium"); s.m.put("3custom", "30,90,off"); St st = new St(); Core c = mk(s, st); c.playback(3, 0f, t); run(c, 3000);
      c.playback(3, 1f, t); run(c, 1200); s.real = 3; run(c, 100); c.signal(3, t); run(c, 5000);
      ok(s.m.get("3custom").equals("30,90,off"), "R1b owner's DV set with peak off is not written: dv=" + s.m.get("3custom") + " store=" + st.m + " log=" + said); }
    // R1c: reverse order. Owner changed the SDR set during an ad that also had a DV part; the merge timer starts on the SDR set,
    // then the TV switches to the (dark) DV set and the report is 0.1 s late.
    { Sim s = new Sim(); St st = new St(); Core c = mk(s, st); c.playback(3, 0f, t); run(c, 3000);
      s.real = 3; c.signal(3, t); run(c, 3000); s.real = 0; c.signal(0, t); run(c, 3000);
      s.m.put("0custom", "20,0,off"); run(c, 8000);
      c.playback(3, 1f, t); run(c, 1200); s.real = 3; run(c, 100); c.signal(3, t); run(c, 5000);
      ok(s.m.get("3custom").equals("35,90,low"), "R1c DV set gets its own values back: dv=" + s.m.get("3custom") + " store=" + st.m + " log=" + said);
      s.real = 0; c.signal(0, t); run(c, 5000); ok(s.m.get("0custom").equals("20,90,low"), "R1c SDR leftovers put back: sdr=" + s.m.get("0custom") + " log=" + said); }
    // R1d: owner changed the SDR set in the ad; the merge timer starts on it, then the TV switches to DV and the report is 0.1 s late
    { Sim s = new Sim(); s.m.put("3custom", "30,90,off"); St st = new St(); Core c = mk(s, st); c.playback(3, 0f, t); run(c, 3000); s.m.put("0custom", "20,0,off"); run(c, 8000);
      c.playback(3, 1f, t); run(c, 1200); s.real = 3; run(c, 100); c.signal(3, t); run(c, 5000);
      ok(s.m.get("3custom").equals("30,90,off"), "R1d DV set not written: dv=" + s.m.get("3custom") + " store=" + st.m + " log=" + said);
      s.real = 0; c.signal(0, t); run(c, 5000); ok(s.m.get("0custom").equals("20,90,low"), "R1d SDR leftovers still put back later: sdr=" + s.m.get("0custom") + " log=" + said); }
    // R5 (pre-existing): the ad starts; the TV switches to its DV format right at the first pass and the report is 0.1 s late
    { Sim s = new Sim(); s.m.put("3custom", "30,90,off"); St st = new St(); Core c = mk(s, st); c.playback(3, 0f, t); run(c, 600); s.real = 3; run(c, 100); c.signal(3, t); run(c, 8000);
      c.playback(3, 1f, t); run(c, 3000);
      ok(s.m.get("3custom").equals("30,90,off"), "R5 DV set gets the owner's values after the ad (not a default after a black wait): dv=" + s.m.get("3custom") + " store=" + st.m + " log=" + said); }
    // R6 (pre-existing): an ad with SDR and DV parts leaves both sets dark; the dark timer starts on SDR, then the TV switches to DV, report 0.1 s late
    { Sim s = new Sim(); s.m.put("3custom", "30,90,off"); St st = new St(); Core c = mk(s, st); c.playback(3, 0f, t); run(c, 3000); s.real = 3; c.signal(3, t); run(c, 3000); s.real = 0; c.signal(0, t); run(c, 3000);
      c.playback(3, 1f, t); run(c, 1200); s.real = 3; run(c, 100); c.signal(3, t); run(c, 5000);
      known(s.m.get("3custom").equals("30,90,off"), "R6 (known, since 1.2: two dark sets and a late signal report) DV set gets its own values back: dv=" + s.m.get("3custom") + " store=" + st.m + " log=" + said); }
    // R2: owner raises brightness in an SDR ad, show resumes in DV (SDR set not on screen), next ad break is SDR again
    { Sim s = new Sim(); St st = new St(); Core c = mk(s, st); c.playback(3, 0f, t); run(c, 3000); s.m.put("0custom", "20,0,off"); run(c, 8000);
      c.playback(3, 1f, t); s.real = 3; c.signal(3, t); run(c, 10000);
      c.playback(3, 0f, t); s.real = 0; c.signal(0, t); run(c, 6000); c.playback(3, 1f, t); run(c, 5000);
      ok(s.m.get("0custom").equals("20,90,low"), "R2 contrast and peak come back after the second SDR ad: sdr=" + s.m.get("0custom") + " store=" + st.m + " log=" + said); }
    // R2b: a TV that takes brightness and contrast but keeps its own peak setting
    { Sim s = new Sim() { public void set(String b, String c2, String x) throws Exception { String[] o = m.get(k()).split(","); super.set(b, c2, x.equals("off") ? o[2] : x); } };
      St st = new St(); Core c = mk(s, st); c.playback(3, 0f, t); run(c, 8000); c.playback(3, 1f, t); run(c, 5000);
      ok(s.m.get("0custom").equals("5,90,low"), "R2b partial dim: picture back after the ad: sdr=" + s.m.get("0custom") + " store=" + st.m + " log=" + said); }
    // R2c dropped: this TV takes contrast 0 (every dim read back 0,0,off); the contrast gate in merge() is kept so an old save never undoes the owner's own off or 0 (R4, R4b)
    // R3: leftover with a save, and the TV does not take the write
    { Sim s = new Sim(); St st = new St(); st.put("v|AndroidWorldVideo|0|custom", "5,90,low"); s.m.put("0custom", "25,0,low"); Core c = mk(s, st); s.noDim = true; int w = s.writes; run(c, 60000);
      ok(s.writes - w <= 5, "R3 merge write that does not take is not retried forever: " + (s.writes - w) + " writes in 60 s"); }
    // R4: a save left by 1.4, the owner later chose peak luminance off
    { Sim s = new Sim(); St st = new St(); st.put("v|AndroidWorldVideo|0|custom", "5,90,low"); s.m.put("0custom", "25,90,off"); Core c = mk(s, st); run(c, 5000);
      ok(s.m.get("0custom").equals("25,90,off"), "R4 old save does not undo the owner's own peak off: sdr=" + s.m.get("0custom") + " log=" + said); }
    // R4b: same with the owner's own brightness 0 (a Standard set at brightness 0)
    { Sim s = new Sim(); s.mode = "standard"; St st = new St(); st.put("v|AndroidWorldVideo|0|standard", "40,88,high"); s.m.put("0standard", "0,88,high"); Core c = mk(s, st); run(c, 5000);
      ok(s.m.get("0standard").equals("0,88,high"), "R4b old save does not undo the owner's own brightness 0: std=" + s.m.get("0standard") + " log=" + said); }
    // ===== end review cases =====
    // v1.7: a new ad after a pause or a return to Prime, and every skipped mute explains itself
    { Sim s = new Sim(); St st = new St(); Core c = mk(s, st); c.playback(3, 0f, t); run(c, 3000); ok(s.mu, "ad muted"); s.mu = false; run(c, 5000); ok(!s.mu && said.contains("Sound turned on during the ad (remote or volume key); leaving it on"), "owner unmute is kept and logged " + said);
      c.playback(2, 0f, t); run(c, 1000); c.playback(3, 0f, t); run(c, 3000); ok(!s.mu && !said.contains("Ad (again, after a pause)"), "a 1 s pause inside the ad keeps the owner unmute " + said); c.playback(2, 0f, t); run(c, 6000); c.playback(3, 0f, t); run(c, 3000); ok(s.mu && said.contains("Ad (again, after a pause)"), "a 6 s pause then frozen playback is a new ad: muted again " + said); c.playback(3, 1f, t); run(c, 3000); ok(!s.mu && s.m.get("0custom").equals("5,90,low"), "show: all back"); }
    { Sim s = new Sim(); St st = new St(); Core c = mk(s, st); c.playback(3, 0f, t); run(c, 605000); ok(!s.mu && s.m.get("0custom").equals("5,90,low") && said.contains("10-minute limit reached: sound and picture back"), "stale menu: limit logged, all back " + said);
      c.playback(6, 0f, t); run(c, 1000); c.playback(3, 0f, t); run(c, 3000); ok(s.mu && s.m.get("0custom").equals(Core.DIM), "pre-roll after a stale menu state is muted and darkened"); c.playback(3, 1f, t); run(c, 3000); ok(!s.mu && s.m.get("0custom").equals("5,90,low") && st.m.isEmpty(), "and put back"); }
    { Sim s = new Sim(); St st = new St(); Core c = mk(s, st); c.foreground(Core.PRIME, t); c.playback(3, 0f, t); run(c, 605000); c.foreground("com.google.android.youtube.tv", t); run(c, 2000); c.foreground(Core.PRIME, t); run(c, 3000); ok(!s.mu && !said.contains("Ad (Prime back on screen)"), "back to an unchanged stale state after the limit: stays released " + said); c.foreground("com.google.android.youtube.tv", t); c.playback(6, 0f, t); run(c, 2000); c.playback(3, 0f, t); c.foreground(Core.PRIME, t); run(c, 3000); ok(s.mu && s.m.get("0custom").equals(Core.DIM), "back to Prime after Prime changed: a fresh ad " + said); c.playback(3, 1f, t); run(c, 3000); ok(!s.mu && s.m.get("0custom").equals("5,90,low"), "and put back"); }
    { Sim s = new Sim(); s.mu = true; St st = new St(); Core c = mk(s, st); c.playback(3, 0f, t); run(c, 3000); ok(said.contains("The TV was already muted, so the sound was left alone"), "already muted is logged " + said); }
    { Sim s = new Sim(); St st = new St(); Core c = mk(s, st); c.foreground("com.google.android.youtube.tv", t); c.playback(3, 0f, t); run(c, 3000); ok(!s.mu && said.contains("Ad, but Prime is not on screen (another app is)"), "not on screen is logged " + said); }
    { Sim s = new Sim(); St st = new St(); Core c = mk(s, st); c.playback(3, 0f, t); run(c, 3000); c.playback(6, 0f, t); run(c, 500); c.playback(3, 0f, t); run(c, 3000); ok(s.mu && s.mw == 1, "buffering inside one ad: no second mute command " + s.mw); }
    // ===== 1.8 review cases (A1-E1, G1-G2) =====
    // A1: README "If you unmute during an ad, the app leaves the sound alone for the rest of that ad". One buffering stretch inside the same ad.
    { Sim s = new Sim(); St st = new St(); Core c = mk(s, st); c.foreground(Core.PRIME, t); c.playback(3, 0f, t); run(c, 3000); s.mu = false; run(c, 5000);
      c.playback(6, 0f, t); run(c, 500); c.playback(3, 0f, t); run(c, 3000); boolean mid = s.mu; c.playback(3, 1f, t); run(c, 3000);
      ok(!mid && s.mw == 1, "A1 owner's unmute survives buffering inside the ad; app mute requests for the ad = 1: muted after buffer=" + mid + " requests=" + s.mw); }
    // A2: README "If you change the picture yourself during an ad, your change is kept". Owner raises brightness, then a buffering stretch (or a pause).
    for (int stt : new int[]{6, 2}) { Sim s = new Sim(); St st = new St(); Core c = mk(s, st); c.foreground(Core.PRIME, t); c.playback(3, 0f, t); run(c, 3000); s.m.put("0custom", "20,0,off"); run(c, 8000);
      c.playback(stt, 0f, t); run(c, 500); c.playback(3, 0f, t); run(c, 3000); String mid = s.m.get("0custom"); c.playback(3, 1f, t); run(c, 4000);
      ok(mid.equals("20,0,off"), "A2 owner's picture change survives state " + stt + " inside the ad: mid-ad=" + mid + " after=" + s.m.get("0custom")); }
    // B1: README "never dark or silent for more than 10 minutes". One AD state, owner steps out of Prime for 2 s every 5 minutes.
    { Sim s = new Sim(); St st = new St(); Core c = mk(s, st); c.foreground(Core.PRIME, t); long t0 = t; c.playback(3, 0f, t); run(c, 3000);
      for (int i = 0; i < 5; i++) { run(c, 300000); c.foreground("com.spocky.projengmenu", t); run(c, 2000); c.foreground(Core.PRIME, t); } run(c, 3000);
      ok(!s.mu && s.m.get("0custom").equals("5,90,low"), "B1 one AD state is released within 10 min even if Prime leaves and returns: after " + (t - t0) / 60000 + " min muted=" + s.mu + " picture=" + s.m.get("0custom")); }
    // B2: short buffering stretches inside the first 10 minutes do not extend the limit
    { Sim s = new Sim(); St st = new St(); Core c = mk(s, st); c.foreground(Core.PRIME, t); long t0 = t; c.playback(3, 0f, t); run(c, 3000);
      for (int i = 0; i < 4; i++) { run(c, 120000); c.playback(6, 0f, t); run(c, 500); c.playback(3, 0f, t); } run(c, 605000 - (t - t0));
      ok(!s.mu && s.m.get("0custom").equals("5,90,low"), "B2 one AD state with buffering every 2 min is released at 10 min: muted=" + s.mu + " picture=" + s.m.get("0custom")); }
    // C1: CoreTest line 34 ("10 minute limit survives a restart") with the foreground report the real Dimmer posts after its history scan (new Core: fg == null)
    { Sim s = new Sim(); St st = new St(); Core c = mk(s, st); c.foreground(Core.PRIME, t); c.playback(3, 0f, t); long start = c.adStarted(); run(c, 400000);
      Core d = new Core(s, st, x -> {}); d.resumeAd(start); d.playback(3, 0f, t); d.signal(0, t); d.group("AndroidWorldVideo", t); d.foreground(Core.PRIME, t); run(d, 206000);
      ok(s.m.get("0custom").equals("5,90,low") && !s.mu, "C1 10 minute limit survives a restart when the history says Prime is in front: muted=" + s.mu + " picture=" + s.m.get("0custom")); }
    // C2: restart after the limit already gave sound and picture back; first tick before the history scan, as Dimmer.begin() orders it
    { Sim s = new Sim(); St st = new St(); Core c = mk(s, st); c.foreground(Core.PRIME, t); c.playback(3, 0f, t); long start = c.adStarted(); run(c, 660000); int m0 = s.mw; boolean before = s.mu;
      Core e = new Core(s, st, x -> said.add("e:" + x)); e.resumeAd(start); e.playback(3, 0f, t); run(e, 300); e.group("AndroidWorldVideo", t); e.signal(0, t); e.foreground(Core.PRIME, t); run(e, 5000);
      ok(!before && !s.mu && s.mw == m0 && s.m.get("0custom").equals("5,90,low"), "C2 restart 11 min into a stale AD state does not mute or darken again: muted=" + s.mu + " extra requests=" + (s.mw - m0) + " picture=" + s.m.get("0custom")); }
    // C3: the connection dies 9.8 min into an ad (muted, dark); the new one starts at 11 min: first tick, then the history post
    { Sim s = new Sim(); St st = new St(); Core c = mk(s, st); c.foreground(Core.PRIME, t); c.playback(3, 0f, t); long start = c.adStarted(); run(c, 588000); int m0 = s.mw;
      t += 72000; Core e = new Core(s, st, x -> {}); e.resumeAd(start); e.playback(3, 0f, t); run(e, 300); e.group("AndroidWorldVideo", t); e.signal(0, t); e.foreground(Core.PRIME, t); run(e, 5000);
      ok(!s.mu && s.mw - m0 == 1 && s.m.get("0custom").equals("5,90,low"), "C3 restart past the limit: one unmute, then stays released: requests=" + (s.mw - m0) + " muted=" + s.mu + " picture=" + s.m.get("0custom")); }
    // D1: an output where the mute request does not change Android's flag ("Could not mute this output"), 3 buffering stretches in one ad
    { Sim s = new Sim(); s.noMute = true; St st = new St(); Core c = mk(s, st); c.foreground(Core.PRIME, t); c.playback(3, 0f, t); run(c, 9000);
      for (int i = 0; i < 3; i++) { c.playback(6, 0f, t); run(c, 500); c.playback(3, 0f, t); run(c, 9000); } c.playback(3, 1f, t); run(c, 3000);
      ok(s.mw == 1, "D1 mute that does not take is requested once per ad (each request is a CEC toggle on a full-volume output): requests=" + s.mw); }
    // D2: a TV that does not take the dimming: 5 tries per ad
    { Sim s = new Sim(); s.noDim = true; St st = new St(); Core c = mk(s, st); c.foreground(Core.PRIME, t); c.playback(3, 0f, t); run(c, 20000);
      for (int i = 0; i < 2; i++) { c.playback(6, 0f, t); run(c, 500); c.playback(3, 0f, t); run(c, 20000); }
      ok(s.writes == 5, "D2 dim that does not take: 5 writes per ad, not per buffering stretch: writes=" + s.writes); }
    // E1 (1.7 feature): the 10-minute limit is one of the listed skip reasons; a picture-group blip earlier in the same ad suppresses it
    { Sim s = new Sim(); St st = new St(); Core c = mk(s, st); c.foreground(Core.PRIME, t); c.playback(3, 0f, t); run(c, 3000); c.group("AndroidWorldGeneral", t); run(c, 2000); c.group("AndroidWorldVideo", t); run(c, 605000);
      ok(said.contains("10-minute limit reached: sound and picture back"), "E1 10-minute limit is logged after an earlier group blip: " + said); }
    // G1 (control, no regression expected): Prime leaves and returns 3 times during a live ad
    { Sim s = new Sim(); St st = new St(); Core c = mk(s, st); c.foreground(Core.PRIME, t); c.playback(3, 0f, t); run(c, 3000);
      for (int i = 0; i < 3; i++) { c.foreground("com.google.android.youtube.tv", t); run(c, 3000); c.foreground(Core.PRIME, t); run(c, 3000); } c.playback(3, 1f, t); run(c, 3000);
      ok(s.mw == 8 && !s.mu, "G1 control: leave/return x3 in a live ad = 8 mute requests in both versions: " + s.mw); }
    // G2 (control): buffering inside an ad with no owner action sends no extra request
    { Sim s = new Sim(); St st = new St(); Core c = mk(s, st); c.foreground(Core.PRIME, t); c.playback(3, 0f, t); run(c, 3000); for (int i = 0; i < 4; i++) { c.playback(6, 0f, t); run(c, 500); c.playback(3, 0f, t); run(c, 3000); } c.playback(3, 1f, t); run(c, 3000);
      ok(s.mw == 2 && !s.mu, "G2 control: 4 buffering stretches, no owner action = 1 mute + 1 unmute: " + s.mw); }
    // 1.8 second review: a title started from Prime's menu after the owner unmuted it (N1), an absorbed blip must not count as Prime changing (N2), and the return-to-Prime re-arm itself (T1)
    { Sim s = new Sim(); St st = new St(); Core c = mk(s, st); c.foreground(Core.PRIME, t); c.playback(3, 0f, t); run(c, 3000); s.mu = false; run(c, 120000);
      c.playback(6, 0f, t); run(c, 2000); c.playback(3, 0f, t); run(c, 3000); ok(s.mu && s.m.get("0custom").equals(Core.DIM), "N1 pre-roll after a short buffer, 2 min after the owner unmuted the menu, is muted and dark: muted=" + s.mu + " " + said);
      c.playback(3, 1f, t); run(c, 3000); ok(!s.mu && s.m.get("0custom").equals("5,90,low"), "N1 and put back"); }
    { Sim s = new Sim(); St st = new St(); Core c = mk(s, st); c.foreground(Core.PRIME, t); long t0 = t; c.playback(3, 0f, t); run(c, 60000); c.playback(6, 0f, t); run(c, 1000); c.playback(3, 0f, t); run(c, 605000 - (t - t0));
      int m0 = s.mw; c.foreground("com.google.android.youtube.tv", t); run(c, 2000); c.foreground(Core.PRIME, t); run(c, 5000);
      ok(!s.mu && s.mw == m0 && s.m.get("0custom").equals("5,90,low"), "N2 a blip inside the first 10 min does not re-arm a later return to Prime: muted=" + s.mu + " requests=" + (s.mw - m0)); }
    { Sim s = new Sim(); St st = new St(); Core c = mk(s, st); c.foreground(Core.PRIME, t); c.playback(3, 0f, t); run(c, 605000); ok(!s.mu, "T1 released at the limit");
      c.foreground("com.google.android.youtube.tv", t); c.playback(8, 0f, t); run(c, 1000); c.playback(3, 0f, t); run(c, 2000); ok(!s.mu, "T1 nothing while Prime is behind YouTube");
      c.foreground(Core.PRIME, t); run(c, 3000); ok(s.mu && s.m.get("0custom").equals(Core.DIM) && said.contains("Ad (Prime back on screen)"), "T1 Prime changed in the background: back on screen re-arms " + said);
      c.playback(3, 1f, t); run(c, 3000); ok(!s.mu && s.m.get("0custom").equals("5,90,low"), "T1 and put back"); }
    // random sequences: ads with format changes, reported signal and app group up to 0.5 s early or late (tonight's logs showed under 0.1 s)
    for (int seed = 0; seed < 20000; seed++) { Random r = new Random(seed); Sim s = new Sim(); Map<String,String> orig = new TreeMap<>(s.m); St st = new St(); s.real = new int[]{0,1,3}[r.nextInt(3)]; Core c = mk(s, st); c.group("AndroidWorldVideo", t); String log = "";
      for (int i = 0; i < 6; i++) { boolean ad = i % 2 == 0; c.playback(3, ad ? 0f : 1f, t); int n = r.nextInt(3);
        for (int j = 0; j < n; j++) { int ns = new int[]{0,1,3}[r.nextInt(3)]; long lag = r.nextInt(6) * 100; if (r.nextBoolean()) { s.real = ns; run(c, lag); c.signal(ns, t); } else { c.signal(ns, t); run(c, lag); s.real = ns; } run(c, 6000 + r.nextInt(5000)); if (r.nextInt(4) == 0) { long lg = r.nextInt(6) * 100; s.g = "G"; run(c, lg); c.group("AndroidWorldGeneral", t); run(c, 5000); if (s.mu || !s.m.get(s.k()).equals(orig.get(s.k()))) { ok(false, "seed " + seed + " other app touched " + log + s.m); } s.g = ""; run(c, r.nextInt(6) * 100); c.group("AndroidWorldVideo", t); run(c, 6000); } log += (ad ? "A" : "S") + ns + " "; }
        run(c, 6000 + r.nextInt(20000));
        if (ad != s.mu) { ok(false, "seed " + seed + " mute wrong " + log); break; }
        if (ad && !s.m.get(s.k()).equals(Core.DIM)) { ok(false, "seed " + seed + " ad not dark " + log + s.m); break; }
        if (!ad && !s.m.get(s.k()).equals(orig.get(s.k()))) { ok(false, "seed " + seed + " show wrong " + log + s.k() + s.m + st.m); break; } }
      c.playback(0, 0f, t); for (int sg : new int[]{0,1,3}) { s.real = sg; c.signal(sg, t); run(c, 4000); }
      ok(s.m.equals(orig), "seed " + seed + " end state " + s.m + " log " + log); if (fails > 12) break; }
    { List<String> got = new ArrayList<>(); int p = 0, states = 0; Pattern q = Pattern.compile("^\\S+ (\\S+) .*PlaybackState \\{state=(\\d+), .*?speed=([\\d.]+)");
      for (String l : Files.readAllLines(Paths.get("test/tv_prime_events.log"))) { Matcher m = q.matcher(l); if (!m.find()) continue; states++; int n = Core.classify(Integer.parseInt(m.group(2)), Float.parseFloat(m.group(3)), p); if (n != p) got.add(m.group(1).substring(0, 8) + "=" + n); p = n; }
      ok(got.equals(Arrays.asList("20:02:00=1", "20:03:45=2", "20:06:00=0", "20:09:45=2", "20:20:00=1", "20:24:45=2")), "replay of a Prime state log " + got); System.out.println("replayed " + states + " Prime states"); }
    System.out.println(fails == 0 ? "ALL PASS" : fails + " FAILED"); System.exit(fails == 0 ? 0 : 1);
  }
}
