package local.tv.addimmer;
import android.content.*; import android.media.AudioManager;
/** Test hook for the owner's helper over adb only (needs the DUMP permission, which apps do not get).
 *  do=test runs Test now; do=mute / do=unmute send one raw mute or unmute request and log what Android reports. */
public class Hook extends BroadcastReceiver {
  public void onReceive(Context c, Intent i) {
    String what = String.valueOf(i.getStringExtra("do"));
    if ("test".equals(what)) { Dimmer.Run d = Dimmer.run; if (d != null) d.test(); else Dimmer.log("Hook: dimmer not running"); return; }
    if ("mute".equals(what) || "unmute".equals(what)) {
      AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE); boolean before = am.isStreamMute(AudioManager.STREAM_MUSIC);
      am.adjustStreamVolume(AudioManager.STREAM_MUSIC, "mute".equals(what) ? AudioManager.ADJUST_MUTE : AudioManager.ADJUST_UNMUTE, 0);
      Dimmer.log("Hook: " + what + " request; Android said muted=" + before + " before, " + am.isStreamMute(AudioManager.STREAM_MUSIC) + " after"); return; }
    Dimmer.log("Hook: unknown request " + what);
  }
}
