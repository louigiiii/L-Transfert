package fr.louis.tr;
import fr.louis.tr.R;
import android.app.*; import android.content.*; import android.database.Cursor; import android.net.Uri; import android.os.*; import android.provider.OpenableColumns;
import android.graphics.drawable.GradientDrawable; import android.view.*; import android.widget.*;
import android.graphics.*; import java.text.SimpleDateFormat; import java.io.*; import java.net.*; import java.security.SecureRandom; import java.util.*;

public class Main extends Activity {
  static ServerSocket server; static String pin; static boolean paused; static volatile int receiving; static Main ui; File dir; LinearLayout list, jobsBox; TextView status, info; volatile int bad; Ring ring;
  static class Peer{ String name; long seen; float x,y,pop; }
  static class Job{ Uri u; String name; long size; volatile long done; int state; String error=""; }
  static final Map<String,Peer> found=new HashMap<String,Peer>(); final Map<String,String> codes=new HashMap<String,String>(); final ArrayList<Job> jobs=new ArrayList<Job>();
  String dest, destName; boolean sending; static final Map<String,Integer> once=new HashMap<String,Integer>(); boolean front; long started, startBytes;
  static final int ACC=0xff0a84ff; int BG,CARD,FG,SUB,LINE;
  SharedPreferences prefs(){ return getSharedPreferences("p",0); }
  String myName(){ return prefs().getString("name","TV "+Build.MODEL); }
  public void onCreate(Bundle b){ super.onCreate(b); dir=getExternalFilesDir(null); if(pin==null) pin=String.valueOf(100000+new SecureRandom().nextInt(900000)); ui=this; startService(new Intent(this,Keep.class));
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); build(); if(server==null) discover(); if(Build.VERSION.SDK_INT>=33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},9);
    if(server==null) try{ server=new ServerSocket(8080); new Thread(){public void run(){ while(!server.isClosed()) try{ final Socket c=server.accept(); new Thread(){public void run(){ serve(c); }}.start(); }catch(IOException e){} }}.start(); }catch(IOException e){ say("Port 8080 occupé"); }
  }
  protected void onDestroy(){ super.onDestroy(); if(ui==this) ui=null; }
  int dp(int v){ return (int)(v*getResources().getDisplayMetrics().density); }
  GradientDrawable shape(int c){ GradientDrawable g; if(c==ACC||c==(CARD|0xff000000)){ g=new GradientDrawable(); g.setColor(c); } else { boolean light=prefs().getBoolean("light",false); g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,light?new int[]{0xe6ffffff,0x99ffffff}:new int[]{0x3dffffff,0x12ffffff}); }
    g.setCornerRadius(dp(28)); g.setStroke(dp(1),prefs().getBoolean("light",false)?0xffffffff:0x4dffffff); return g; }
  class Glass extends android.graphics.drawable.Drawable{ Paint p=new Paint(1);
    public void draw(Canvas c){ Rect r=getBounds(); c.drawColor(BG); float w=r.width(),h=r.height(); int[] col={0x800a84ff,0x66bf5af2,0x5564d2ff}; float[][] at={{0,0.1f},{1,0.42f},{0.1f,0.85f}};
      for(int i=0;i<3;i++){ float x=w*at[i][0],y=h*at[i][1]; p.setShader(new RadialGradient(x,y,w*0.85f,col[i],col[i]&0xffffff,Shader.TileMode.CLAMP)); c.drawCircle(x,y,w*0.85f,p); } }
    public void setAlpha(int a){} public void setColorFilter(ColorFilter f){} public int getOpacity(){ return -3; } }
  TextView text(ViewGroup p,String v,int size,int c){ TextView t=new TextView(this); t.setText(v); t.setTextSize(size); t.setTextColor(c); t.setPadding(0,dp(4),0,dp(4)); p.addView(t); return t; }
  LinearLayout card(ViewGroup p){ LinearLayout l=new LinearLayout(this); l.setOrientation(1); l.setPadding(dp(16),dp(14),dp(16),dp(14)); l.setBackground(shape(CARD)); LinearLayout.LayoutParams q=new LinearLayout.LayoutParams(-1,-2); q.setMargins(0,dp(6),0,dp(6)); p.addView(l,q); return l; }
  void button(ViewGroup p,String v,final Runnable r){ final TextView t=text(p,v,16,FG); t.setGravity(Gravity.CENTER); t.setPadding(dp(14),dp(14),dp(14),dp(14)); t.setBackground(shape(CARD)); t.setFocusable(true);
    t.setOnFocusChangeListener(new View.OnFocusChangeListener(){public void onFocusChange(View w,boolean f){ t.setBackground(shape(f?ACC:CARD)); }});
    t.setOnClickListener(new View.OnClickListener(){public void onClick(View w){ r.run(); }}); ((LinearLayout.LayoutParams)t.getLayoutParams()).setMargins(0,dp(4),0,dp(4)); }
  void build(){
    boolean light=prefs().getBoolean("light",false); BG=light?0xfff4f6f8:0xff0b0f14; CARD=light?0xffffffff:0xcc161d27; FG=light?0xff0f172a:0xfff8fafc; SUB=0xff8492a6; LINE=light?0x14000000:0x1fffffff;
    getWindow().setStatusBarColor(BG); getWindow().setNavigationBarColor(BG); getWindow().getDecorView().setSystemUiVisibility(light?0x2010:0);
    LinearLayout l=new LinearLayout(this); l.setOrientation(1); l.setPadding(dp(20),dp(24),dp(20),dp(32));
    text(l,"L Transfert",34,FG).setTypeface(null,Typeface.BOLD); String ip=ip(); text(l,ip==null?"Pas de Wi-Fi":"Visible comme « "+myName()+" » · touche un appareil pour envoyer",14,SUB);
    l.addView(new Radar(),new LinearLayout.LayoutParams(-1,dp(300)));
    LinearLayout tr=card(l); ring=new Ring(); tr.addView(ring,new LinearLayout.LayoutParams(-1,dp(170))); info=text(tr,"",14,SUB); info.setGravity(Gravity.CENTER); jobsBox=new LinearLayout(this); jobsBox.setOrientation(1); tr.addView(jobsBox); tr.setVisibility(jobs.isEmpty()?View.GONE:View.VISIBLE); ring.box=tr;
    status=text(l,"",14,ACC);
    button(l,paused?"Reprendre la réception":"Mettre en pause",new Runnable(){public void run(){ paused=!paused; if(paused) beep(660,440); else beep(440,660); startService(new Intent(Main.this,Keep.class)); build(); }});
    button(l,"Partager sur une page web",new Runnable(){public void run(){ dest=null; pick(); }});
    text(l,"http://"+ip+":8080  ·  code de la page : "+pin,13,SUB);
     list=new LinearLayout(this); list.setOrientation(1);
    text(l,"Historique",18,FG); for(String x:prefs().getString("h","").split("\n")){ if(x.length()<15) continue; boolean in=x.charAt(13)=='⬇'; LinearLayout row=card(l); row.setOrientation(0); row.setGravity(Gravity.CENTER_VERTICAL);
      TextView ic=text(row,in?"↓":"↑",20,-1); ic.setGravity(Gravity.CENTER); GradientDrawable g=new GradientDrawable(); g.setShape(1); g.setColor(in?ACC:0xff3b82f6); ic.setBackground(g); ic.setLayoutParams(new LinearLayout.LayoutParams(dp(40),dp(40)));
      LinearLayout v=new LinearLayout(this); v.setOrientation(1); v.setPadding(dp(14),0,0,0); row.addView(v); text(v,x.substring(15),15,FG).setSingleLine(); text(v,(in?"Reçu · ":"Envoyé · ")+x.substring(0,11),12,SUB); }
    if(h().length()>0) button(l,"Effacer l'historique",new Runnable(){public void run(){ prefs().edit().remove("h").commit(); beep(520,390); build(); }});
    button(l,"Renommer cet appareil",new Runnable(){public void run(){ rename(); }});
    button(l,"Ouvrir les téléchargements",new Runnable(){public void run(){ try{ startActivity(new Intent("android.intent.action.VIEW_DOWNLOADS")); }catch(Exception e){ say("Indisponible sur cet appareil"); } }});
    button(l,light?"Thème sombre":"Thème clair",new Runnable(){public void run(){ prefs().edit().putBoolean("light",!prefs().getBoolean("light",false)).apply(); build(); }});
    ScrollView s=new ScrollView(this); s.setBackground(new Glass()); s.addView(l); setContentView(s); refresh(); rows();
  }
  String h(){ return prefs().getString("h",""); }
  static void beep(final int... hz){ new Thread(){public void run(){ try{ int step=3500, len=step*hz.length+9000; short[] d=new short[len];
    for(int n=0;n<hz.length;n++) for(int i=0;i<12500&&n*step+i<len;i++) d[n*step+i]+=(short)(Math.sin(2*Math.PI*hz[n]*i/44100)*Math.exp(-i/2600.0)*Math.min(1,i/200.0)*6500);
    android.media.AudioTrack a=new android.media.AudioTrack(5,44100,4,2,len*2,0); a.write(d,0,len); a.play(); Thread.sleep(len/44+200); a.release(); }catch(Exception e){} }}.start(); }
  void say(final String m){ runOnUiThread(new Runnable(){public void run(){ status.setText(m); refresh(); }}); }
  synchronized void log(String v){ String[] o=(new SimpleDateFormat("dd/MM HH:mm",Locale.FRANCE).format(new Date())+"  "+v+"\n"+prefs().getString("h","")).split("\n"); StringBuilder b=new StringBuilder(); for(int i=0;i<o.length&&i<10;i++) b.append(o[i]).append('\n'); prefs().edit().putString("h",b.toString()).apply(); }
  void refresh(){ list.removeAllViews(); File[] fs=dir.listFiles(); for(final File f:fs) if(!f.getName().endsWith(".part")) button(list,f.getName()+"  ·  "+size(f.length()),new Runnable(){public void run(){ keep(f); }}); if(list.getChildCount()==0) text(list,"Aucun fichier reçu",13,SUB); }
  String size(long n){ return n<1048576?(n/1024)+" Ko":String.format(Locale.FRANCE,"%.1f Mo",n/1048576f); }
  void rename(){ final EditText e=new EditText(this); e.setText(myName()); new AlertDialog.Builder(this).setTitle("Nom de l'appareil").setView(e).setPositiveButton("OK",new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){ String n=e.getText().toString().replace("|","").trim(); if(n.length()>0) prefs().edit().putString("name",n).apply(); build(); }}).show(); }
  void ask(String h){ if(sending){ say("Un envoi est déjà en cours"); return; } Peer p=found.get(h); destName=p==null?h:p.name; dest=h; pick(); }
  String id(String to){ String me=prefs().getString("me",null); if(me==null){ me=UUID.randomUUID().toString(); prefs().edit().putString("me",me).commit(); }
    try{ byte[] d=java.security.MessageDigest.getInstance("SHA-256").digest((me+to).getBytes("UTF-8")); return new java.math.BigInteger(1,d).toString(16); }catch(Exception e){ return me; } }
  boolean allowed(String k){ if(k==null||paused) return false; if(prefs().getStringSet("ok",new HashSet<String>()).contains(k)) return true; Integer n=once.get(k); if(n==null||n<1) return false; once.put(k,n-1); return true; }
  void always(String k){ Set<String> a=new HashSet<String>(prefs().getStringSet("ok",new HashSet<String>())); a.add(k); prefs().edit().putStringSet("ok",a).commit(); }
  protected void onResume(){ super.onResume(); front=true; } protected void onPause(){ super.onPause(); front=false; }
  void notice(String title,String body){ if(ui!=null&&ui.front){ if(title.startsWith("Fichier")) beep(784,1047,1319); else beep(880,660,880); return; }
    try{ NotificationManager m=(NotificationManager)getSystemService("notification"); Class<?> ch=Class.forName("android.app.NotificationChannel");
      Object c=ch.getConstructor(String.class,CharSequence.class,int.class).newInstance("t","Transferts",4); NotificationManager.class.getMethod("createNotificationChannel",ch).invoke(m,c);
      Notification.Builder b=new Notification.Builder(this).setSmallIcon(R.drawable.ic).setContentTitle(title).setContentText(body).setAutoCancel(true).setContentIntent(PendingIntent.getActivity(this,0,new Intent(this,Main.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),0x04000000));
      Notification.Builder.class.getMethod("setChannelId",String.class).invoke(b,"t"); m.notify(1,b.build()); }catch(Exception e){} }
  boolean consent(final String k,final String who,final String what,final int count){ if(prefs().getStringSet("ok",new HashSet<String>()).contains(k)) return true;
    final java.util.concurrent.CountDownLatch wait=new java.util.concurrent.CountDownLatch(1); final boolean[] yes={false}; final Dialog[] d={null};
    final Main[] shown={null};
    runOnUiThread(new Runnable(){public void run(){ notice(who+" veut t'envoyer un fichier",what); }});
    try{ for(int t=0;t<240&&!wait.await(250,java.util.concurrent.TimeUnit.MILLISECONDS);t++){ final Main m=ui; if(m==null||!m.front||m==shown[0]) continue; shown[0]=m;
      m.runOnUiThread(new Runnable(){public void run(){ d[0]=new Dialog(m); d[0].requestWindowFeature(1); LinearLayout l=new LinearLayout(m); l.setOrientation(1); l.setPadding(m.dp(20),m.dp(20),m.dp(20),m.dp(12)); l.setBackground(m.shape(CARD|0xff000000));
      m.text(l,who,22,FG).setGravity(Gravity.CENTER); m.text(l,"veut vous envoyer\n"+what,15,SUB).setGravity(Gravity.CENTER);
      String[] t={"Toujours autoriser","Seulement cette fois","Ne pas autoriser"}; for(int i=0;i<3;i++){ final int n=i; m.button(l,t[i],new Runnable(){public void run(){ if(n==0) always(k); if(n==1) synchronized(once){ once.put(k,count); } yes[0]=n<2; d[0].dismiss(); wait.countDown(); }}); }
      d[0].setContentView(l); d[0].setCancelable(false); d[0].getWindow().setBackgroundDrawableResource(android.R.color.transparent); d[0].show(); }}); } }catch(InterruptedException e){}
    runOnUiThread(new Runnable(){public void run(){ try{ if(d[0]!=null) d[0].dismiss(); }catch(Exception e){} }}); return yes[0]; }
  void pick(){ try{ startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true),1); }catch(Exception e){ say("Pas de sélecteur de fichiers"); } }
  protected void onActivityResult(int r,int res,Intent data){ if(res!=RESULT_OK||data==null) return;
    ArrayList<Uri> us=new ArrayList<Uri>(); ClipData cd=data.getClipData(); if(cd!=null) for(int i=0;i<cd.getItemCount();i++) us.add(cd.getItemAt(i).getUri()); else us.add(data.getData());
    final ArrayList<Job> add=new ArrayList<Job>(); for(Uri u:us){ Job j=new Job(); j.u=u; j.name="fichier"; Cursor c=getContentResolver().query(u,null,null,null,null); if(c!=null){ if(c.moveToFirst()){ j.name=c.getString(c.getColumnIndex(OpenableColumns.DISPLAY_NAME)); j.size=c.getLong(c.getColumnIndex(OpenableColumns.SIZE)); } c.close(); } add.add(j); }
    if(dest==null){ say("Ajout en cours…"); new Thread(){public void run(){ for(Job j:add) try{ InputStream in=getContentResolver().openInputStream(j.u); store(j.name,in,-1); in.close(); }catch(Exception e){ say("Ajout impossible (espace ?)"); return; } say("Partagé ✓"); }}.start(); return; }
    jobs.clear(); jobs.addAll(add); send();
  }
  void send(){ if(sending) return; sending=true; started=SystemClock.elapsedRealtime(); startBytes=0; for(Job j:jobs) startBytes+=j.state==2?j.size:0; ring.box.setVisibility(View.VISIBLE); ring.shown=0; rows();
    final String h=dest, code=id(destName);
    say("En attente de l'accord de "+destName+"…");
    new Thread(){public void run(){ boolean go=false; int left=0; String first=""; for(Job j:jobs) if(j.state!=2){ if(left++==0) first=j.name; }
      try{ HttpURLConnection a=(HttpURLConnection)new URL("http://"+h+":8080/ask?k="+code+"&c="+left+"&n="+URLEncoder.encode(myName(),"UTF-8")+"&f="+URLEncoder.encode(left>1?left+" fichiers":first,"UTF-8")).openConnection(); a.setConnectTimeout(8000); a.setReadTimeout(70000); go=a.getResponseCode()==200; }catch(Exception e){}
      say(go?"Accepté":"Refusé ou injoignable"); if(!go) for(Job j:jobs) if(j.state!=2) fail(j,"Refusé ou injoignable"); ui();
      for(final Job j:jobs){ if(!go) break; if(j.state==2) continue; j.state=1; j.done=0; ui();
        try{ HttpURLConnection c=(HttpURLConnection)new URL("http://"+h+":8080/u?k="+code+"&n="+URLEncoder.encode(j.name,"UTF-8")).openConnection(); c.setConnectTimeout(8000); c.setReadTimeout(30000); c.setDoOutput(true); c.setRequestMethod("POST"); c.setChunkedStreamingMode(65536);
          InputStream in=getContentResolver().openInputStream(j.u); OutputStream o=c.getOutputStream(); byte[] b=new byte[65536]; int n; while((n=in.read(b))>0){ o.write(b,0,n); j.done+=n; } o.close(); in.close();
          int rc=c.getResponseCode(); if(rc!=200){ if(rc==403) codes.remove(h); throw new IOException("Code refusé"); } j.state=2; log("⬆ "+j.name+" → "+destName); }
        catch(SocketTimeoutException e){ fail(j,"Délai dépassé"); } catch(ConnectException e){ fail(j,"Appareil injoignable"); } catch(Exception e){ fail(j,"Code refusé".equals(e.getMessage())?"Code refusé":"Interrompu (réseau ou espace disque)"); }
        ui(); }
      runOnUiThread(new Runnable(){public void run(){ sending=false; boolean ok=true; for(Job j:jobs) ok&=j.state==2; if(ok) beep(659,880,1319); else beep(330,247); rows(); }}); }}.start(); }
  void fail(Job j,String why){ j.state=3; j.error=why; }
  void ui(){ runOnUiThread(new Runnable(){public void run(){ rows(); }}); }
  void rows(){ jobsBox.removeAllViews(); boolean failed=false; String[] st={"En attente","En cours","Terminé ✓"}; for(Job j:jobs){ failed|=j.state==3; text(jobsBox,j.name+"\n"+size(j.size)+"  ·  "+(j.state==3?j.error:st[j.state]),13,j.state==3?0xffef4444:j.state==2?ACC:FG); }
    if(failed&&!sending) button(jobsBox,"Réessayer",new Runnable(){public void run(){ send(); }}); }
  class Radar extends View{ Paint p=new Paint(1);
    Radar(){ super(Main.this); setFocusable(true); setOnClickListener(new OnClickListener(){public void onClick(View v){ if(found.isEmpty()) return; final String[] ips=found.keySet().toArray(new String[0]); String[] n=new String[ips.length]; for(int i=0;i<ips.length;i++) n[i]=found.get(ips[i]).name; new AlertDialog.Builder(Main.this).setTitle("Envoyer vers").setItems(n,new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){ ask(ips[w]); }}).show(); }}); }
    void disc(Canvas c,float x,float y,float r,int color){ p.setStyle(Paint.Style.FILL); p.setColor(color); c.drawCircle(x,y,r,p); }
    void label(Canvas c,String v,float x,float y,int size,int color){ p.setStyle(Paint.Style.FILL); p.setColor(color); p.setTextSize(dp(size)); p.setTextAlign(Paint.Align.CENTER); c.drawText(v,x,y,p); }
    void icon(Canvas c,int k,float x,float y,int color){ p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(dp(2)); p.setStrokeCap(Paint.Cap.ROUND); p.setColor(color); float u=dp(1);
      if(k==0){ c.drawRoundRect(new RectF(x-7*u,y-12*u,x+7*u,y+12*u),3*u,3*u,p); c.drawLine(x-2*u,y+8*u,x+2*u,y+8*u,p); }
      else { c.drawRoundRect(new RectF(x-12*u,y-10*u,x+12*u,y+6*u),2*u,2*u,p); if(k==1) c.drawLine(x-15*u,y+10*u,x+15*u,y+10*u,p); else { c.drawLine(x,y+6*u,x,y+11*u,p); c.drawLine(x-6*u,y+11*u,x+6*u,y+11*u,p); } } }
    protected void onDraw(Canvas c){ float cx=getWidth()/2f, cy=getHeight()/2f, max=Math.min(cx,cy); long now=SystemClock.elapsedRealtime(); float t=(now%100000000)/1000f;
      p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(dp(1)); for(int i=0;i<3;i++){ float k=(t*0.25f+i/3f)%1; p.setColor(ACC); p.setAlpha((int)(110*(1-k))); c.drawCircle(cx,cy,dp(30)+k*(max-dp(30)),p); }
      p.setAlpha(255); disc(c,cx,cy,dp(30),ACC); disc(c,cx,cy,dp(38),0x300a84ff); disc(c,cx,cy,dp(30),ACC); icon(c,0,cx,cy,-1); label(c,"Moi",cx,cy+dp(56),13,FG);
      Iterator<Peer> it=found.values().iterator(); while(it.hasNext()) if(now-it.next().seen>7000) it.remove();
      int i=0; for(Peer q:found.values()){ q.pop+=(1-q.pop)*0.1f; double a=-0.6+i++*2*Math.PI/found.size(); q.x=cx+(float)Math.cos(a)*max*0.75f*q.pop; q.y=cy+(float)Math.sin(a)*max*0.62f*q.pop+(float)Math.sin(t*1.5+i)*dp(4);
        disc(c,q.x,q.y,dp(28)*q.pop,0x330a84ff); disc(c,q.x,q.y,dp(23)*q.pop,CARD|0xff000000); icon(c,q.name.matches("(?i).*(pc|desktop|laptop).*")?1:q.name.matches("(?i).*(tv|bravia).*")?2:0,q.x,q.y,FG); label(c,q.name,q.x,q.y+dp(42),12,FG); }
      if(found.isEmpty()) label(c,"Recherche d'appareils…",cx,cy+dp(62),13,SUB); postInvalidateOnAnimation(); }
    public boolean onTouchEvent(MotionEvent e){ if(e.getAction()==MotionEvent.ACTION_UP) for(Map.Entry<String,Peer> x:found.entrySet()){ Peer q=x.getValue(); if(Math.hypot(e.getX()-q.x,e.getY()-q.y)<dp(40)){ ask(x.getKey()); break; } } return true; } }
  class Ring extends View{ Paint p=new Paint(1); float shown; View box; Ring(){ super(Main.this); }
    protected void onDraw(Canvas c){ long total=0,done=0; int ok=0; for(Job j:jobs){ total+=j.size; done+=j.state==2?j.size:j.done; if(j.state==2) ok++; }
      boolean all=!jobs.isEmpty()&&ok==jobs.size(); float goal=all?1:total>0?Math.min(0.99f,(float)done/total):0; shown+=(goal-shown)*0.12f;
      float x=getWidth()/2f,y=getHeight()/2f,r=dp(70); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(dp(10)); p.setStrokeCap(Paint.Cap.ROUND); p.setColor(LINE); c.drawCircle(x,y,r,p); p.setColor(ACC); c.drawArc(new RectF(x-r,y-r,x+r,y+r),-90,360*shown,false,p);
      if(all&&shown>0.98f){ Path k=new Path(); k.moveTo(x-dp(26),y); k.lineTo(x-dp(6),y+dp(20)); k.lineTo(x+dp(30),y-dp(20)); c.drawPath(k,p); }
      else { p.setStyle(Paint.Style.FILL); p.setColor(FG); p.setTextSize(dp(32)); p.setTextAlign(Paint.Align.CENTER); c.drawText((int)(shown*100)+" %",x,y+dp(11),p); }
      if(sending){ float sp=(done-startBytes)/Math.max(0.5f,(SystemClock.elapsedRealtime()-started)/1000f); info.setText(String.format(Locale.FRANCE,"%.1f Mo/s",sp/1048576)+(sp>0?"  ·  reste "+(long)((total-done)/sp)+" s":"")+"  ·  "+jobs.size()+" fichier(s), "+size(total)); }
      else if(!jobs.isEmpty()) info.setText(ok+"/"+jobs.size()+" envoyé(s) vers "+destName);
      postInvalidateOnAnimation(); } }
  String ip(){ try{ for(NetworkInterface n:Collections.list(NetworkInterface.getNetworkInterfaces())) if(n.getName().startsWith("wlan")||n.getName().startsWith("eth")) for(InetAddress a:Collections.list(n.getInetAddresses())) if(a instanceof Inet4Address) return a.getHostAddress(); }catch(Exception e){} return null; }
  void discover(){
    try{ ((android.net.wifi.WifiManager)getApplicationContext().getSystemService("wifi")).createMulticastLock("t").acquire(); }catch(Exception e){}
    new Thread(){public void run(){ try{ DatagramSocket u=new DatagramSocket(null); u.setReuseAddress(true); u.bind(new InetSocketAddress(8888)); byte[] b=new byte[512];
      while(true){ DatagramPacket p=new DatagramPacket(b,b.length); u.receive(p); final String[] m=new String(b,0,p.getLength(),"UTF-8").split("\\|"); final String from=p.getAddress().getHostAddress();
        if(m.length<2||!m[0].equals("TRF1")||from.equals(ip())) continue;
        if(m.length>2&&m[2].equals("bye")){ runOnUiThread(new Runnable(){public void run(){ found.remove(from); }}); continue; }
        final String nm=m[1]; runOnUiThread(new Runnable(){public void run(){ Peer q=found.get(from); if(q==null) found.put(from,q=new Peer()); q.name=nm; q.seen=SystemClock.elapsedRealtime(); }}); }
      }catch(Exception e){} }}.start();
    new Thread(){public void run(){ try{ DatagramSocket u=new DatagramSocket(); u.setBroadcast(true); 
      int tick=0; while(true){ boolean hide=paused||receiving>0; if(hide||tick++%4==0){ byte[] b=("TRF1|"+myName()+(hide?"|bye":"")).getBytes("UTF-8"); try{ u.send(new DatagramPacket(b,b.length,InetAddress.getByName("255.255.255.255"),8888)); }catch(IOException e){} } Thread.sleep(500); } }catch(Exception e){} }}.start();
  }
  void copy(InputStream in,OutputStream o,long len) throws IOException{ byte[] b=new byte[65536]; int r; while(len!=0&&(r=in.read(b,0,len<0?b.length:(int)Math.min(len,b.length)))>0){ o.write(b,0,r); if(len>0) len-=r; } if(len>0) throw new IOException("coupé"); }
  String clean(String n){ n=n.replaceAll("[/\\\\\\p{Cntrl}]","_"); return n.startsWith(".")?"_"+n:n; }
  File store(String n,InputStream in,long len) throws IOException{ n=clean(n); File f=new File(dir,n); for(int i=1;f.exists();i++) f=new File(dir,i+"-"+n); File t=new File(dir,f.getName()+".part"); FileOutputStream o=new FileOutputStream(t);
    try{ copy(in,o,len); o.close(); if(t.renameTo(f)) log("⬇ "+f.getName()); }finally{ o.close(); t.delete(); } return f; }
  void keep(final File f){ if(Build.VERSION.SDK_INT<29){ say("Copie possible à partir d'Android 10"); return; } say("Copie…");
    new Thread(){public void run(){ try{ ContentValues v=new ContentValues(); v.put("_display_name",f.getName()); v.put("relative_path","Download/");
      Uri u=getContentResolver().insert(Uri.parse("content://media/external/downloads"),v); OutputStream o=getContentResolver().openOutputStream(u); InputStream in=new FileInputStream(f); copy(in,o,-1); in.close(); o.close(); say("Copié dans Téléchargements ✓"); }catch(Exception e){ say("Copie impossible"); } }}.start(); }
  String line(InputStream in) throws IOException{ StringBuilder s=new StringBuilder(); int c; while((c=in.read())>=0&&c!='\n'){ if(c!='\r') s.append((char)c); if(s.length()>8000) throw new IOException(); } return s.toString(); }
  void head(OutputStream o,String code,String type,long len,String extra) throws IOException{ o.write(("HTTP/1.1 "+code+"\r\nContent-Type: "+type+"\r\nContent-Length: "+len+"\r\nConnection: close\r\n"+extra+"\r\n").getBytes("UTF-8")); }
  void page(OutputStream o,String code,String html) throws IOException{ byte[] b=html.getBytes("UTF-8"); head(o,code,"text/html; charset=utf-8",b.length,""); o.write(b); }
  void serve(Socket c){ try{ c.setSoTimeout(30000); InputStream in=new BufferedInputStream(c.getInputStream()); OutputStream o=c.getOutputStream(); String[] q=line(in).split(" "); long len=0; boolean chunked=false; String h;
      while((h=line(in)).length()>0){ String x=h.toLowerCase(); if(x.startsWith("content-length:")) len=Long.parseLong(x.substring(15).trim()); if(x.startsWith("transfer-encoding:")&&x.contains("chunked")) chunked=true; }
      Uri u=Uri.parse("http://x"+q[1]); String k=u.getQueryParameter("k");
      if(paused||(receiving>0&&u.getPath().equals("/ask"))) page(o,"403 Forbidden","occupé"); else if(u.getPath().equals("/ask")){ int n=Integer.parseInt(u.getQueryParameter("c")); if(k!=null&&consent(k,u.getQueryParameter("n"),u.getQueryParameter("f"),n)) page(o,"200 OK","ok"); else page(o,"403 Forbidden","non"); }
      else if(q[0].equals("POST")&&allowed(k)){ final File got; receiving++; try{ got=store(u.getQueryParameter("n"),chunked?new Chunks(in):in,chunked?-1:len); }finally{ receiving--; } page(o,"200 OK","ok"); runOnUiThread(new Runnable(){public void run(){ notice("Fichier reçu",got.getName()); keep(got); if(ui!=null) ui.build(); }}); }
      else if(bad>=10) page(o,"429 Too Many","Trop d'essais : relance l'appli.");
      else if(!pin.equals(k)){ if(k!=null) bad++; page(o,"403 Forbidden","<meta name=viewport content='width=device-width'><body style=font-family:sans-serif><h2>Transfert</h2><form><input name=k inputmode=numeric placeholder='Code'> <button>Entrer</button></form>"); }
      else if(q[0].equals("POST")){ final File got=store(u.getQueryParameter("n"),chunked?new Chunks(in):in,chunked?-1:len); page(o,"200 OK","ok"); runOnUiThread(new Runnable(){public void run(){ notice("Fichier reçu",got.getName()); keep(got); if(ui!=null) ui.build(); }}); }
      else if(u.getPath().startsWith("/f/")){ File f=new File(dir,clean(u.getLastPathSegment())); head(o,"200 OK","application/octet-stream",f.length(),"Content-Disposition: attachment\r\n"); InputStream fi=new FileInputStream(f); copy(fi,o,-1); fi.close(); }
      else { StringBuilder p=new StringBuilder("<!doctype html><meta name=viewport content='width=device-width'><style>body{font-family:sans-serif;background:#0f172a;color:#fff;max-width:600px;margin:auto;padding:20px}a{display:block;background:#1e293b;color:#fff;padding:16px;margin:8px 0;border-radius:14px;text-decoration:none;word-break:break-all}#z{border:2px dashed #60a5fa;border-radius:20px;padding:40px;text-align:center}</style><h1>Transfert</h1><div id=z>Dépose tes fichiers ici<p><input type=file multiple id=i></div><p id=s></p>");
        for(File f:dir.listFiles()) if(!f.getName().endsWith(".part")) p.append("<a href='/f/"+Uri.encode(f.getName())+"?k="+pin+"'>⬇ "+android.text.TextUtils.htmlEncode(f.getName())+"</a>");
        p.append("<script>async function go(l){for(const f of l){s.textContent='Envoi de '+f.name+'…';const r=await fetch('/u?k="+pin+"&n='+encodeURIComponent(f.name),{method:'POST',body:f});if(!r.ok){s.textContent='Échec';return}}location.reload()}i.onchange=()=>go(i.files);z.ondragover=e=>e.preventDefault();z.ondrop=e=>{e.preventDefault();go(e.dataTransfer.files)}</script>"); page(o,"200 OK",p.toString()); }
      o.flush(); }catch(Exception e){} finally{ try{ c.close(); }catch(IOException e){} } }
  static class Chunks extends InputStream{ InputStream in; long left; boolean end; Chunks(InputStream i){in=i;}
    public int read() throws IOException{ byte[] b=new byte[1]; return read(b,0,1)<0?-1:b[0]&255; }
    public int read(byte[] b,int off,int n) throws IOException{ if(end) return -1; if(left==0){ String s=next(); if(s.length()==0) s=next(); left=Long.parseLong(s.trim(),16); if(left==0){ end=true; return -1; } }
      int r=in.read(b,off,(int)Math.min(n,left)); if(r<0) throw new IOException("coupé"); left-=r; return r; }
    String next() throws IOException{ StringBuilder s=new StringBuilder(); int c; while((c=in.read())!='\n'){ if(c<0) throw new IOException("coupé"); if(c!='\r') s.append((char)c); } return s.toString(); } }
}
