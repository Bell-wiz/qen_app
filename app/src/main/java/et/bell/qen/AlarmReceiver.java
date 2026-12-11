package et.bell.qen;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** The alarm went off: show what is due, then set the next alarm. */
public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        final PendingResult pr = goAsync();
        new Thread(() -> {
            try {
                Alarms.fire(context);
            } catch (Throwable ignored) {
            } finally {
                Alarms.schedule(context);
                pr.finish();
            }
        }).start();
    }
}
