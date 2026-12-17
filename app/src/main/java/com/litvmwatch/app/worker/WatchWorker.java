package com.litvmwatch.app.worker;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.os.Build;
import androidx.core.app.NotificationCompat;
import androidx.work.Worker;
import androidx.work.WorkerParameters;
import com.litvmwatch.app.R;
import com.litvmwatch.app.core.MonitorEngine;
import org.json.JSONObject;

public class WatchWorker extends Worker {
    public static final String CHANNEL = "litvm_watch_alerts";
    public WatchWorker(Context context, WorkerParameters params) { super(context, params); }
    @Override public Result doWork() {
        try {
            JSONObject result = new MonitorEngine(getApplicationContext()).run(null);
            int count = result.optInt("newTokens", 0);
            if (count > 0) notifyUser("New token discovery", count + " new token/launchpad event(s) detected. Review contract and liquidity manually.");
            return Result.success();
        } catch (Exception e) { return Result.retry(); }
    }
    private void notifyUser(String title, String body) {
        Context c = getApplicationContext(); NotificationManager nm = (NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(new NotificationChannel(CHANNEL, "LitVM Watch alerts", NotificationManager.IMPORTANCE_DEFAULT));
        NotificationCompat.Builder b = new NotificationCompat.Builder(c, CHANNEL).setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title).setContentText(body).setStyle(new NotificationCompat.BigTextStyle().bigText(body)).setAutoCancel(true);
        nm.notify((int)(System.currentTimeMillis() & 0x7fffffff), b.build());
    }
}
