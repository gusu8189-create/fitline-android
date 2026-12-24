package app.fitline.train;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.os.Build;
import android.os.SystemClock;

public final class RestAlarm extends BroadcastReceiver {
    static final String CHANNEL="rest_finished_v1";
    static final int ID=73;
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("fitline_rest",0);}
    static boolean exact(Context c) {
        return Build.VERSION.SDK_INT<31 || c.getSystemService(AlarmManager.class).canScheduleExactAlarms();
    }
    static void channel(Context c) {
        NotificationChannel ch=new NotificationChannel(CHANNEL,"组间休息到时",NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription("休息倒计时结束时提醒下一组");
        ch.enableVibration(true);
        ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        ch.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT).build());
        c.getSystemService(NotificationManager.class).createNotificationChannel(ch);
    }
    private static PendingIntent pi(Context c,long token) {
        return PendingIntent.getBroadcast(c,8,new Intent(c,RestAlarm.class).putExtra("token",token),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }
    static void arm(Context c,int seconds,int total) {
        SharedPreferences p=prefs(c);
        long token=p.getLong("token",0)+1, at=SystemClock.elapsedRealtime()+seconds*1000L;
        p.edit().putLong("token",token).putLong("at",at).putInt("total",total).putInt("pause",0).putBoolean("finished",false).commit();
        c.getSystemService(NotificationManager.class).cancel(ID);
        schedule(c,at,token);
    }
    static void schedule(Context c,long at,long token) {
        AlarmManager manager=c.getSystemService(AlarmManager.class);
        PendingIntent intent=pi(c,token);
        try {
            if(exact(c)){manager.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,at,intent);return;}
        } catch (SecurityException ignored) {}
        manager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,at,intent);
    }
    static void cancel(Context c,int pause) {
        SharedPreferences p=prefs(c);
        long token=p.getLong("token",0)+1;
        p.edit().putLong("token",token).putLong("at",0).putInt("pause",pause).putBoolean("finished",false).commit();
        PendingIntent i=pi(c,token);
        c.getSystemService(AlarmManager.class).cancel(i);i.cancel();
        c.getSystemService(NotificationManager.class).cancel(ID);
    }
    static void finish(Context c,long token) {
        SharedPreferences p=prefs(c);
        long at=p.getLong("at",0);
        if(p.getLong("token",0)!=token || at==0 || SystemClock.elapsedRealtime()+100<at)return;
        p.edit().putLong("at",0).putInt("pause",0).putBoolean("finished",true).commit();
        channel(c);
        if(Build.VERSION.SDK_INT>=33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return;
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        if(!nm.areNotificationsEnabled())return;
        Intent open=new Intent(c,MainActivity.class).putExtra("open_rest",true).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent tap=PendingIntent.getActivity(c,9,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        nm.notify(ID,new Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.ic_alarm).setContentTitle("休息结束")
            .setContentText("准备好了就开始下一组。").setCategory(Notification.CATEGORY_ALARM)
            .setContentIntent(tap).setAutoCancel(true).build());
    }
    @Override public void onReceive(Context c,Intent intent){finish(c,intent.getLongExtra("token",-1));}
}
