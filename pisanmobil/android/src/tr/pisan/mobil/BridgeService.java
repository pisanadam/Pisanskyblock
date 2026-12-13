package tr.pisan.mobil;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

/* Köprüyü ön plan hizmeti olarak canlı tutar: uygulama arka plandayken de (ör. telefon tarayıcısında
   PisanMobil.html açıkken) Android süreci dondurmaz/kapatmaz. Bildirimdeki "Kapat" köprüyü durdurur. */
public class BridgeService extends Service {
    static final String CH = "kopru";

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && "kapat".equals(intent.getAction())) { stopForeground(true); stopSelf(); return START_NOT_STICKY; }
        try { Main.ensureBridge(getApplicationContext()); } catch (Exception e) { stopSelf(); return START_NOT_STICKY; }
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            nm.createNotificationChannel(new NotificationChannel(CH, "Pisan Mobil köprüsü", NotificationManager.IMPORTANCE_LOW));
            b = new Notification.Builder(this, CH);
        } else b = new Notification.Builder(this);
        int fl = Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, Main.class), fl);
        PendingIntent stop = PendingIntent.getService(this, 1, new Intent(this, BridgeService.class).setAction("kapat"), fl);
        b.setSmallIcon(R.mipmap.ic_launcher).setContentTitle("Pisan Mobil köprüsü açık")
            .setContentText("127.0.0.1:" + Main.bridge.port + " — tarayıcıdaki PisanMobil.html de bağlanabilir")
            .setContentIntent(open).setOngoing(true).addAction(new Notification.Action.Builder(null, "Kapat", stop).build());
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, b.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(1, b.build());
        return START_STICKY;
    }
}
