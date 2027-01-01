package app.swipeup;
import android.app.*;
import android.content.*;
import android.os.Build;
import java.time.*;

public class Reminder extends BroadcastReceiver {
    static void schedule(Context c) {
        AlarmManager a = c.getSystemService(AlarmManager.class);
        PendingIntent p = PendingIntent.getBroadcast(c,0,
            new Intent(c,Reminder.class).setAction("app.swipeup.MONTH"),PendingIntent.FLAG_IMMUTABLE);
        long t = Schedule.next(ZonedDateTime.now()).toInstant().toEpochMilli();
        if (Build.VERSION.SDK_INT < 31 || a.canScheduleExactAlarms())
            a.setExactAndAllowWhileIdle(0,t,p);
        else a.setAndAllowWhileIdle(0,t,p);
    }
    public void onReceive(Context c, Intent i) {
        schedule(c);
        if (!"app.swipeup.MONTH".equals(i.getAction())) return;
        NotificationManager n = c.getSystemService(NotificationManager.class);
        n.createNotificationChannel(new NotificationChannel("review","Monthly review",3));
        n.notify(1,new Notification.Builder(c,"review").setSmallIcon(R.drawable.icon)
            .setColor(c.getColor(R.color.teal))
            .setContentTitle("Your monthly review").setContentText("Choose photos and videos for backup")
            .setAutoCancel(true).setContentIntent(PendingIntent.getActivity(c,0,
                new Intent(c,Main.class),PendingIntent.FLAG_IMMUTABLE)).build());
    }
}
