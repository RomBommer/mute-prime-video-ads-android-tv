package local.tv.addimmer;
/** The receiver never reports its volume, so the TV keeps its own 0..max count and stops sending presses at the ends.
 *  At an end this moves the count to the middle. Each count change sends the receiver one press, so one press back cancels it.
 *  It never acts on the TV speakers, where the count IS the volume, nor while muted. */
public class Vol {
  public interface Dev { /** true only when the sound goes to the receiver */ boolean receiver() throws Exception; boolean muted(); int now(); int max(); void to(int v); }
  /** Returns true when it moved the count. */
  public static boolean center(Dev d) throws Exception {
    int m = d.max(), v = d.now(); if (m < 20 || v > 0 && v < m || d.muted() || !d.receiver()) return false;
    int mid = m / 2; boolean top = v == m; d.to(mid); if (d.now() != mid) return false; d.to(top ? mid + 1 : mid - 1); return true;
  }
}
