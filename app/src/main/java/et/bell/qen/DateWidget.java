package et.bell.qen;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;

/** Home-screen clock with today's Ethiopian date. */
public class DateWidget extends AppWidgetProvider {
    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        Today.refresh(context);
    }

    @Override
    public void onEnabled(Context context) {
        Today.refresh(context);
    }
}
