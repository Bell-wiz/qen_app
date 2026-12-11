package et.bell.qen;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Alarms are cleared on reboot, app update and time changes: catch up and set the next one again. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        final PendingResult pr = goAsync();
        new Thread(() -> {
            try {
                Alarms.fire(context);
            } catch (Throwable ignored) {
            } finally {
                Alarms.schedule(context);
                Today.refresh(context);
                pr.finish();
            }
        }).start();
    }
}
