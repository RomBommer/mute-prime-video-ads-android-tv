package local.tv.addimmer;
import android.content.*; import android.media.AudioManager; import java.io.*; import java.net.*; import java.util.*; import org.json.*;
/** The TV's own control API on 127.0.0.1. Sound uses Android's mute, which needs no pairing. */
class Api implements Core.Tv {
  static class Refused extends IOException { Refused(String m) { super(m); } }
  /** Manual pairing (its own thread) and renewal (the dimmer thread) never send actRegister at the same time: each success replaces the other's cookie. */
  static final Object LOCK = new Object();
  static final String ME = "{\"clientid\":\"prime-ad-dimmer-app:1\",\"nickname\":\"Prime Ad Dimmer app\",\"level\":\"private\"}";
  final SharedPreferences p; final AudioManager am;
  Api(Context c) { p = Dimmer.prefs(c); am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE); }
  public boolean muted() { return am.isStreamMute(AudioManager.STREAM_MUSIC); }
  public void mute(boolean m) { if (muted() == m) return; am.adjustStreamVolume(AudioManager.STREAM_MUSIC, m ? AudioManager.ADJUST_MUTE : AudioManager.ADJUST_UNMUTE, 0); for (int i = 0; i < 10 && muted() != m; i++) android.os.SystemClock.sleep(50); }
  Vol.Dev vol() { final int S = AudioManager.STREAM_MUSIC; return new Vol.Dev() {
    /** Needs no pairing. Anything but a clear "audioSystem" counts as no. */
    public boolean receiver() throws Exception { JSONArray a = call("audio", "getSoundSettings", "1.1", new JSONArray().put(new JSONObject().put("target", "outputTerminal"))).getJSONArray("result").getJSONArray(0); return a.length() == 1 && "audioSystem".equals(a.getJSONObject(0).getString("currentValue")); }
    public boolean muted() { return Api.this.muted(); } public int now() { return am.getStreamVolume(S); } public int max() { return am.getStreamMaxVolume(S); } public void to(int v) { am.setStreamVolume(S, v, 0); } }; }
  HttpURLConnection send(String svc, String body, String basic) throws IOException {
    HttpURLConnection c = (HttpURLConnection) new URL("http://127.0.0.1/sony/" + svc).openConnection(); c.setConnectTimeout(4000); c.setReadTimeout(6000); c.setDoOutput(true); c.setUseCaches(false);
    c.setRequestProperty("Content-Type", "application/json"); String k = p.getString("cookie", null), psk = p.getString("psk", null);
    if (basic != null) { if (!basic.isEmpty()) c.setRequestProperty("Authorization", basic); } else if (psk != null) c.setRequestProperty("X-Auth-PSK", psk); else if (k != null) c.setRequestProperty("Cookie", k);
    try (OutputStream o = c.getOutputStream()) { o.write(body.getBytes("UTF-8")); } return c;
  }
  JSONObject call(String method, JSONArray params) throws Exception { return call("video", method, "1.0", params); }
  JSONObject call(String svc, String method, String ver, JSONArray params) throws Exception {
    HttpURLConnection c = send(svc, new JSONObject().put("method", method).put("id", 1).put("version", ver).put("params", params).toString(), null);
    try { int code = c.getResponseCode(); if (code == 401 || code == 403) throw new Refused("pairing needed"); if (code != 200) throw new IOException("TV answered " + code);
      ByteArrayOutputStream b = new ByteArrayOutputStream(); try (InputStream in = c.getInputStream()) { byte[] x = new byte[8192]; int n; while ((n = in.read(x)) > 0) b.write(x, 0, n); }
      JSONObject j = new JSONObject(b.toString("UTF-8")); JSONArray e = j.optJSONArray("error"); if (e != null) { int n = e.optInt(0); if (n == 401 || n == 403) throw new Refused("pairing needed"); throw new IOException("TV error " + e); } return j;
    } finally { c.disconnect(); }
  }
  public String[] get() throws Exception {
    JSONArray a = call("getPictureQualitySettings", new JSONArray().put(new JSONObject().put("target", ""))).getJSONArray("result").getJSONArray(0); Map<String, String> m = new HashMap<>();
    for (int i = 0; i < a.length(); i++) m.put(a.getJSONObject(i).getString("target"), a.getJSONObject(i).getString("currentValue")); return new String[]{m.get("brightness"), m.get("contrast"), m.get("xtendedDynamicRange"), m.get("pictureMode")};
  }
  public void set(String b, String c, String x) throws Exception {
    JSONArray s = new JSONArray(); String[][] v = {{"brightness", b}, {"contrast", c}, {"xtendedDynamicRange", x}}; for (String[] i : v) s.put(new JSONObject().put("target", i[0]).put("value", i[1]));
    call("setPictureQualitySettings", new JSONArray().put(new JSONObject().put("settings", s)));
  }
  /** Writes back the current brightness, which changes nothing, to see whether the TV accepts us. Call only from the dimmer thread, outside ads. */
  boolean paired() throws Exception { String[] g = get(); try { call("setPictureQualitySettings", new JSONArray().put(new JSONObject().put("settings", new JSONArray().put(new JSONObject().put("target", "brightness").put("value", g[0]))))); return true; } catch (Refused r) { return false; } }
  /** A fresh cookie for the app the TV already knows, with no PIN. Never more often than Pairing allows; a 401 means the TV now wants a PIN, so stop asking. */
  int renew() throws Exception { p.edit().putLong("renew_try", System.currentTimeMillis()).commit(); int c = pair(null); if (c == 401) p.edit().putBoolean("need_pin", true).commit(); return c; }
  boolean renewDue(boolean refused) { return Pairing.due(p.getString("cookie", null) != null, p.getString("psk", null) != null, p.getBoolean("need_pin", false), p.getLong("paired_at", 0), p.getLong("renew_try", 0), refused, System.currentTimeMillis()); }
  /** Run by a button press, or by renew(). pin null = ask the TV to show a PIN, or a fresh cookie if it already knows the app. Returns the HTTP code; 200 means paired. */
  int pair(String pin) throws Exception { synchronized (LOCK) { return pair0(pin); } }
  int pair0(String pin) throws Exception {
    HttpURLConnection c = send("accessControl", "{\"method\":\"actRegister\",\"id\":8,\"version\":\"1.0\",\"params\":[" + ME + ",[]]}", pin == null ? "" : "Basic " + android.util.Base64.encodeToString((":" + pin).getBytes("UTF-8"), android.util.Base64.NO_WRAP));
    try { int code = c.getResponseCode(); String k = c.getHeaderField("Set-Cookie"); if (code == 200 && k != null) p.edit().putString("cookie", k.split(";")[0]).remove("psk").putLong("paired_at", System.currentTimeMillis()).putBoolean("need_pin", false).commit(); return code == 200 && k == null ? 500 : code; } finally { c.disconnect(); }
  }
}
