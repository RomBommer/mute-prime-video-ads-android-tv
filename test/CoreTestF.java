import local.tv.addimmer.Core; import java.util.*; import java.nio.file.*; import java.util.regex.*;
public class CoreTestF {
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
    // F1 (1.5 only): one dark SDR set, show resumes in DV, the signal report is 0.8 s late. 1.4 keeps the save; 1.5 deletes it ("Kept your picture" with the DV values) after 0.6 s.
    { Sim s = new Sim(); s.m.put("0custom", "17,83,medium"); St st = new St(); Core c = mk(s, st); c.playback(3, 0f, t); run(c, 3000);
      c.playback(3, 1f, t); run(c, 1200); s.real = 3; run(c, 800); c.signal(3, t); run(c, 8000);
      ok(st.get("v|AndroidWorldVideo|0|custom") != null, "F1 late report: the still-dark SDR set keeps its save: store=" + st.m + " log=" + said);
      s.real = 0; c.signal(0, t); run(c, 10000); ok(s.m.get("0custom").equals("17,83,medium"), "F1 the SDR set later gets the owner's values, not a default: " + s.m.get("0custom") + " log=" + said); }
    // F1b (1.5 only): leaving Prime mid-ad for an app in another picture group; the group report is 2 s late
    { Sim s = new Sim(); s.m.put("0custom", "17,83,medium"); St st = new St(); Core c = mk(s, st); c.foreground(Core.PRIME, t); c.playback(3, 0f, t); run(c, 3000);
      c.foreground("com.google.android.tvlauncher", t); s.g = "G"; run(c, 2000); c.group("AndroidWorldGeneral", t); run(c, 8000);
      ok(st.get("v|AndroidWorldVideo|0|custom") != null, "F1b late group report: Prime's dark set keeps its save: store=" + st.m + " log=" + said);
      c.foreground(Core.PRIME, t); s.g = ""; c.group("AndroidWorldVideo", t); c.playback(3, 1f, t); run(c, 10000); ok(s.m.get("0custom").equals("17,83,medium"), "F1b Prime's set gets the owner's values back: " + s.m.get("0custom")); }
    // F2: the first dim write is acknowledged but does not take; the owner raises brightness 0.5 s later, before the retry. 1.4 restores his 20 after the ad; 1.5 restores the old 5.
    { final long[] at = {-1}; Sim s = new Sim() { int n; public void set(String b, String c2, String x) throws Exception { if (n++ == 0) { writes++; at[0] = t + 500; return; } super.set(b, c2, x); }
        public String[] get() throws Exception { if (at[0] > 0 && t >= at[0]) { m.put(k(), "20,90,low"); at[0] = 0; } return super.get(); } };
      St st = new St(); Core c = mk(s, st); c.playback(3, 0f, t); run(c, 8000); String dark = s.m.get("0custom"); c.playback(3, 1f, t); run(c, 4000);
      ok(dark.equals(Core.DIM) && s.m.get("0custom").equals("20,90,low"), "F2 the owner's brightness from before the retry survives the ad: during=" + dark + " after=" + s.m.get("0custom") + " store=" + st.m); }
    System.out.println(fails == 0 ? "ALL PASS" : fails + " FAILED"); System.exit(fails == 0 ? 0 : 1);
  }
}
