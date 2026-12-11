package et.bell.qen;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Just after midnight, and when the time or time zone changes: show the new date. */
public class TickReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Today.refresh(context);
    }
}
