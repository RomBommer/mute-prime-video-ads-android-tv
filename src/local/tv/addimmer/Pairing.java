package local.tv.addimmer;
/** When to ask the TV for a fresh pairing cookie, if the owner switched that on in the app (off by default). The TV's cookie lasts 14 days, and asking again with the same app id gives a new one
 *  without a PIN. Asking when the TV does not know the app makes it show a PIN, so that is never retried until the owner pairs again. */
public class Pairing {
  public static final long RENEW_AFTER = 7L * 24 * 3600 * 1000, RETRY = 15L * 60 * 1000;
  public static boolean due(boolean hasCookie, boolean psk, boolean needPin, long pairedAt, long lastTry, boolean refused, long now) {
    if (!hasCookie || psk || needPin) return false;
    if (lastTry > 0 && now >= lastTry && now - lastTry < RETRY) return false;
    return refused || pairedAt <= 0 || now < pairedAt || now - pairedAt >= RENEW_AFTER;
  }
}
