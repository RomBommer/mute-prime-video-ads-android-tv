package local.tv.addimmer;
import android.content.*;
/** Android reconnects the service at boot by itself; this asks again in case it did not. Only the two system broadcasts count. */
public class Boot extends BroadcastReceiver { public void onReceive(Context c, Intent i) { String a = i == null ? null : i.getAction(); if (Intent.ACTION_BOOT_COMPLETED.equals(a) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) Dimmer.wake(c); } }
