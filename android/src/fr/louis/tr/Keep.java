package fr.louis.tr;
import android.app.*; import android.content.*; import android.os.*;
public class Keep extends Service{
  PowerManager.WakeLock lock;
  public IBinder onBind(Intent i){ return null; }
  public int onStartCommand(Intent i,int f,int id){
    if(i==null){ stopSelf(); return START_NOT_STICKY; }
    if(i.getBooleanExtra("t",false)) { Main.paused=!Main.paused; if(Main.paused) Main.beep(660,440); else Main.beep(440,660); }
    if(lock==null) lock=((PowerManager)getSystemService("power")).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"lt:r");
    if(Main.paused){ if(lock.isHeld()) lock.release(); } else if(!lock.isHeld()) lock.acquire();
    try{ NotificationManager m=(NotificationManager)getSystemService("notification"); Class<?> ch=Class.forName("android.app.NotificationChannel");
      Object c=ch.getConstructor(String.class,CharSequence.class,int.class).newInstance("s","Réception active",2); NotificationManager.class.getMethod("createNotificationChannel",ch).invoke(m,c);
      Notification.Builder b=new Notification.Builder(this).setSmallIcon(R.drawable.ic).setContentTitle("L Transfert").setContentText(Main.paused?"En pause":"Prêt à recevoir").setOngoing(true)
        .setContentIntent(PendingIntent.getActivity(this,0,new Intent(this,Main.class),0x04000000))
        .addAction(0,Main.paused?"Reprendre":"Pause",PendingIntent.getService(this,1,new Intent(this,Keep.class).putExtra("t",true),0x0c000000));
      Notification.Builder.class.getMethod("setChannelId",String.class).invoke(b,"s"); startForeground(2,b.build());
    }catch(Exception e){ stopSelf(); }
    return START_STICKY;
  }
}
