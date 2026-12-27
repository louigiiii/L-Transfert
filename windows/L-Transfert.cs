using System; using System.Collections.Generic; using System.Drawing; using System.Drawing.Drawing2D; using System.IO; using System.Net; using System.Net.Sockets; using System.Text; using System.Threading; using System.Windows.Forms;
class Dev{ public string Ip,Name,Code; public DateTime Seen; public float Pop; public PointF P; }
class Job{ public string Path,Name,Error=""; public long Size,Done; public int State; }
class Zone{ public RectangleF R; public Action A; }
class App:Form{
  volatile int receiving;
  static void Beep(params int[] hz){ var m=new MemoryStream(); var w=new BinaryWriter(m); int step=3500,len=step*hz.Length+9000; var d=new double[len];
    for(int n=0;n<hz.Length;n++) for(int i=0;i<12500&&n*step+i<len;i++) d[n*step+i]+=Math.Sin(2*Math.PI*hz[n]*i/44100)*Math.Exp(-i/2600.0)*Math.Min(1,i/200.0)*6500;
    w.Write(Encoding.ASCII.GetBytes("RIFF")); w.Write(36+len*2); w.Write(Encoding.ASCII.GetBytes("WAVEfmt ")); w.Write(16); w.Write((short)1); w.Write((short)1); w.Write(44100); w.Write(88200); w.Write((short)2); w.Write((short)16); w.Write(Encoding.ASCII.GetBytes("data")); w.Write(len*2); foreach(var v in d) w.Write((short)v);
    m.Position=0; try{ new System.Media.SoundPlayer(m).Play(); }catch{} }
  Dictionary<string,int> once=new Dictionary<string,int>(); NotifyIcon tray=new NotifyIcon{Icon=SystemIcons.Information,Visible=true};
  Dictionary<string,Dev> devs=new Dictionary<string,Dev>(); string pin=new Random(Guid.NewGuid().GetHashCode()).Next(100000,999999).ToString();
  string home=Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData),"Transfert");
  string dir=Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.UserProfile),"Downloads"), name=Environment.MachineName; bool light;
  volatile string status="Glisse des fichiers ou un dossier sur un appareil"; float t, shown; Dev hover, dest; int bad; volatile bool busy;
  Job[] jobs=new Job[0]; List<string> hist=new List<string>(); List<Zone> zones=new List<Zone>(); DateTime started; long startDone; Point mouse;
  static readonly Color Acc=Color.FromArgb(10,132,255), Sub=Color.FromArgb(132,146,166), Red=Color.FromArgb(239,68,68);
  Color Bg{get{return light?Color.FromArgb(244,246,248):Color.FromArgb(11,15,20);}} Color Card{get{return light?Color.White:Color.FromArgb(22,29,39);}} Color Fg{get{return light?Color.FromArgb(15,23,42):Color.FromArgb(248,250,252);}} Color Edge{get{return light?Color.FromArgb(22,0,0,0):Color.FromArgb(31,255,255,255);}}
  static void Crash(object e){ var f=Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.Desktop),"Transfert-erreur.txt"); try{ File.AppendAllText(f,DateTime.Now+"\r\n"+e+"\r\n\r\n"); }catch{} }
  [STAThread] static void Main(){
    AppDomain.CurrentDomain.UnhandledException+=(s,e)=>{ Crash(e.ExceptionObject); MessageBox.Show(e.ExceptionObject.ToString(),"Transfert : erreur"); };
    Application.SetUnhandledExceptionMode(UnhandledExceptionMode.CatchException);
    Application.ThreadException+=(s,e)=>{ Crash(e.Exception); };
    try{ Application.EnableVisualStyles(); Application.Run(new App()); }catch(Exception e){ Crash(e); MessageBox.Show(e.ToString(),"Transfert : erreur"); } }
  App(){ Text="L Transfert"; ClientSize=new Size(980,660); MinimumSize=new Size(860,600); DoubleBuffered=true; ResizeRedraw=true; AllowDrop=true; StartPosition=FormStartPosition.CenterScreen;
    Directory.CreateDirectory(home); Load_();
    var tm=new System.Windows.Forms.Timer{Interval=16}; tm.Tick+=(s,e)=>{ t+=0.016f; Invalidate(); }; tm.Start();
    Start(Listen); Start(Beacon); Start(Server);
    MouseMove+=(s,e)=>{ mouse=e.Location; hover=Hit(e.Location); Cursor=hover!=null||zones.Exists(z=>z.R.Contains(e.Location))?Cursors.Hand:Cursors.Default; };
    MouseClick+=(s,e)=>{ var d=Hit(e.Location); if(d!=null){ var o=new OpenFileDialog{Multiselect=true}; if(o.ShowDialog()==DialogResult.OK) Queue(d,o.FileNames); return; } var z=zones.Find(x=>x.R.Contains(e.Location)); if(z!=null) z.A(); };
    DragOver+=(s,e)=>{ hover=Hit(PointToClient(new Point(e.X,e.Y))); e.Effect=hover!=null&&!busy&&e.Data.GetDataPresent(DataFormats.FileDrop)?DragDropEffects.Copy:DragDropEffects.None; };
    DragDrop+=(s,e)=>{ var d=hover; var f=(string[])e.Data.GetData(DataFormats.FileDrop); if(d!=null) BeginInvoke((Action)(()=>Queue(d,f))); };
  }
  void Load_(){ try{ var a=File.ReadAllLines(Path.Combine(home,"reglages.txt")); name=a[0]; dir=a[1]; light=a[2]=="1"; }catch{} try{ hist.AddRange(File.ReadAllLines(Path.Combine(home,"historique.txt"))); }catch{} try{ Directory.CreateDirectory(dir); }catch{ status="Dossier de destination indisponible"; } }
  void Save(){ try{ File.WriteAllLines(Path.Combine(home,"reglages.txt"),new[]{name,dir,light?"1":"0"}); }catch{ status="Réglages non enregistrés"; } }
  void Log(string v){ lock(hist){ hist.Insert(0,DateTime.Now.ToString("dd/MM HH:mm")+"  "+v); if(hist.Count>10) hist.RemoveAt(10); try{ File.WriteAllLines(Path.Combine(home,"historique.txt"),hist.ToArray()); }catch{} } }
  void Start(ThreadStart a){ new Thread(()=>{ try{ a(); }catch(Exception e){ Crash(e); status="Erreur réseau (voir Transfert-erreur.txt sur le Bureau)"; } }){IsBackground=true}.Start(); }
  Dev Hit(Point p){ lock(devs) foreach(var d in devs.Values){ float x=p.X-d.P.X,y=p.Y-d.P.Y; if(x*x+y*y<46*46) return d; } return null; }
  void Beacon(){ var u=new UdpClient{EnableBroadcast=true}; int tick=0; while(true){ bool hide=receiving>0; if(hide||tick++%4==0){ var b=Encoding.UTF8.GetBytes("TRF1|"+name+(hide?"|bye":"")); try{ u.Send(b,b.Length,new IPEndPoint(IPAddress.Broadcast,8888)); }catch{} } Thread.Sleep(500); } }
  void Listen(){ try{ var u=new UdpClient(); u.Client.SetSocketOption(SocketOptionLevel.Socket,SocketOptionName.ReuseAddress,true); u.Client.Bind(new IPEndPoint(IPAddress.Any,8888));
      while(true){ var ep=new IPEndPoint(IPAddress.Any,0); var m=Encoding.UTF8.GetString(u.Receive(ref ep)).Split(new char[]{'|'}); string ip=ep.Address.ToString(); if(m.Length<2||m[0]!="TRF1"||Mine(ep.Address)) continue;
        if(m.Length>2&&m[2]=="bye"){ lock(devs) devs.Remove(ip); continue; }
        lock(devs){ Dev d; if(!devs.TryGetValue(ip,out d)) devs[ip]=d=new Dev{Ip=ip}; d.Name=m[1]; d.Seen=DateTime.Now; }
        if(m.Length==2&&receiving==0){ var rep=Encoding.UTF8.GetBytes("TRF1|"+name+"|r"); try{ u.Send(rep,rep.Length,new IPEndPoint(ep.Address,8888)); }catch(SocketException){} } } }catch(Exception e){ status="Détection impossible : "+e.Message; } }
  bool Mine(IPAddress a){ foreach(var x in Dns.GetHostAddresses(Dns.GetHostName())) if(x.Equals(a)) return true; return false; }
  string Line(Stream s){ var b=new StringBuilder(); int c; while((c=s.ReadByte())!='\n'){ if(c<0||b.Length>8000) throw new IOException(); if(c!='\r') b.Append((char)c); } return b.ToString(); }
  void Copy(Stream i,Stream o,long n){ var b=new byte[65536]; while(n>0){ int r=i.Read(b,0,(int)Math.Min(n,b.Length)); if(r<=0) throw new IOException(); o.Write(b,0,r); n-=r; } }
  void Server(){ try{ var l=new TcpListener(IPAddress.Any,8080); l.Start(); while(true){ var c=l.AcceptTcpClient(); Start(()=>Receive(c)); } }catch{ status="Port 8080 occupé : réception impossible"; } }
  void Receive(TcpClient c){ string part=null; try{ using(c){ c.ReceiveTimeout=30000; var s=new BufferedStream(c.GetStream()); var q=Line(s).Split(new char[]{' '}); long len=0; bool ch=false; string h; while((h=Line(s).ToLower()).Length>0){ if(h.StartsWith("content-length:")) len=long.Parse(h.Substring(15)); if(h.StartsWith("transfer-encoding:")&&h.Contains("chunked")) ch=true; }
      var a=new Dictionary<string,string>(); int i=q[1].IndexOf('?'); if(i>0) foreach(var kv in q[1].Substring(i+1).Split(new char[]{'&'})){ var p=kv.Split(new char[]{'='}); if(p.Length==2) a[p[0]]=Uri.UnescapeDataString(p[1].Replace('+',' ')); }
      if(q[1].StartsWith("/ask?")){ if(receiving>0){ Reply(c,"403 Forbidden"); return; } bool yes=(bool)Invoke((Func<bool>)(()=>Consent(a["k"],a["n"],a["f"],int.Parse(a["c"])))); Reply(c,yes?"200 OK":"403 Forbidden"); return; }
      bool ok=q[0]=="POST"&&a.ContainsKey("k")&&a.ContainsKey("n")&&Allowed(a["k"]);
      if(!ok){ bad++; Reply(c,"403 Forbidden"); return; }
      var n=a["n"]; foreach(var x in Path.GetInvalidFileNameChars()) n=n.Replace(x,'_'); var f=Path.Combine(dir,n); for(int k=1;File.Exists(f);k++) f=Path.Combine(dir,k+"-"+n); part=f+".part"; status="Réception de "+n+"…"; if(!ch&&len>new DriveInfo(Path.GetPathRoot(dir)).AvailableFreeSpace){ status="Espace disque insuffisant"; part=null; Reply(c,"507 Insufficient Storage"); return; }
      receiving++; try{ using(var o=File.Create(part)){ if(ch){ long z; while((z=Convert.ToInt64(Line(s).Trim(),16))>0){ Copy(s,o,z); Line(s); } } else Copy(s,o,len); }
      }finally{ receiving--; } File.Move(part,f); Reply(c,"200 OK"); status="Reçu : "+n+" ✓"; Log("⬇ "+n); BeginInvoke((Action)(()=>{ Beep(784,1047,1319); tray.ShowBalloonTip(4000,"Fichier reçu",n,ToolTipIcon.Info); })); } }catch{ try{ if(part!=null) File.Delete(part); }catch{} status="Réception interrompue (réseau ou disque plein)"; } }
  void Reply(TcpClient c,string code){ var b=Encoding.ASCII.GetBytes("HTTP/1.1 "+code+"\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"); c.GetStream().Write(b,0,b.Length); }
  string Ask(string title,string value){ var f=new Form{Text=title,ClientSize=new Size(300,110),FormBorderStyle=FormBorderStyle.FixedDialog,StartPosition=FormStartPosition.CenterParent,MaximizeBox=false,MinimizeBox=false};
    var x=new TextBox{Left=20,Top=18,Width=260,Font=new Font("Segoe UI",16),Text=value}; var ok=new Button{Text="OK",Left=180,Top=68,Width=100,DialogResult=DialogResult.OK}; f.Controls.Add(x); f.Controls.Add(ok); f.AcceptButton=ok; return f.ShowDialog(this)==DialogResult.OK?x.Text.Trim():null; }
  void Queue(Dev d,string[] paths){ if(busy){ status="Un envoi est déjà en cours"; return; } var l=new List<Job>();
    try{ foreach(var p in paths) foreach(var f in Directory.Exists(p)?Directory.GetFiles(p,"*",SearchOption.AllDirectories):new[]{p}) l.Add(new Job{Path=f,Name=Path.GetFileName(f),Size=new FileInfo(f).Length}); }catch{ status="Fichiers illisibles"; return; }
    if(l.Count==0) return; dest=d; jobs=l.ToArray(); Send(); }
  string Trusted{get{return Path.Combine(home,"autorises.txt");}}
  bool Known(string k){ return File.Exists(Trusted)&&Array.IndexOf(File.ReadAllLines(Trusted),k)>=0; }
  bool Allowed(string k){ lock(once){ if(Known(k)) return true; int n; if(!once.TryGetValue(k,out n)||n<1) return false; once[k]=n-1; return true; } }
  bool Consent(string k,string who,string what,int count){ if(Known(k)) return true; Beep(880,660,880); tray.ShowBalloonTip(5000,who,"veut vous envoyer "+what,ToolTipIcon.Info);
    var f=new Form{Text="Transfert",ClientSize=new Size(360,250),FormBorderStyle=FormBorderStyle.FixedDialog,StartPosition=FormStartPosition.CenterScreen,TopMost=true,BackColor=Card,ForeColor=Fg,MaximizeBox=false,MinimizeBox=false};
    f.Controls.Add(new Label{Text=who+"\nveut vous envoyer\n"+what,Font=new Font("Segoe UI",12),TextAlign=ContentAlignment.MiddleCenter,Bounds=new Rectangle(16,8,328,90)});
    var t=new[]{"Toujours autoriser","Seulement cette fois","Ne pas autoriser"}; var res=new[]{DialogResult.Yes,DialogResult.OK,DialogResult.No};
    for(int i=0;i<3;i++) f.Controls.Add(new Button{Text=t[i],DialogResult=res[i],Bounds=new Rectangle(40,104+i*46,280,38),FlatStyle=FlatStyle.Flat,Font=new Font("Segoe UI",10),BackColor=i==0?Acc:Card,ForeColor=i==0?Color.White:i==2?Red:Fg});
    var timer=new System.Windows.Forms.Timer{Interval=60000}; timer.Tick+=(s,e)=>f.Close(); timer.Start(); var r=f.ShowDialog(this); timer.Stop();
    if(r==DialogResult.Yes) File.AppendAllText(Trusted,k+"\r\n"); if(r==DialogResult.OK) lock(once) once[k]=count; return r==DialogResult.Yes||r==DialogResult.OK; }
  string Id(string to){ var p=Path.Combine(home,"id.txt"); if(!File.Exists(p)) File.WriteAllText(p,Guid.NewGuid().ToString("N")); using(var h=System.Security.Cryptography.SHA256.Create()) return BitConverter.ToString(h.ComputeHash(Encoding.UTF8.GetBytes(File.ReadAllText(p)+to))).Replace("-",""); }
  void Send(){ if(busy) return; busy=true; shown=0; started=DateTime.Now; startDone=0; foreach(var j in jobs) if(j.State==2) startDone+=j.Size; var d=dest; var list=jobs; var code=Id(d.Name);
    Start(()=>{ status="En attente de l'accord de "+d.Name+"…"; var left=Array.FindAll(list,x=>x.State!=2);
      try{ var q=(HttpWebRequest)WebRequest.Create("http://"+d.Ip+":8080/ask?k="+code+"&c="+left.Length+"&n="+Uri.EscapeDataString(name)+"&f="+Uri.EscapeDataString(left.Length>1?left.Length+" fichiers":left[0].Name)); q.Proxy=null; q.Timeout=70000; q.GetResponse().Close(); }
      catch{ foreach(var x in left){ x.State=3; x.Error="Refusé ou injoignable"; } status="Refusé ou injoignable"; Beep(330,247); busy=false; return; }
      started=DateTime.Now; foreach(var j in list){ if(j.State==2) continue; j.State=1; j.Done=0; status="Envoi vers "+d.Name;
        try{ var r=(HttpWebRequest)WebRequest.Create("http://"+d.Ip+":8080/u?k="+Uri.EscapeDataString(code)+"&n="+Uri.EscapeDataString(j.Name)); r.Method="POST"; r.Proxy=null; r.AllowWriteStreamBuffering=false; r.Timeout=30000;
          using(var i=File.OpenRead(j.Path)){ r.ContentLength=i.Length; using(var o=r.GetRequestStream()){ var b=new byte[65536]; int k; while((k=i.Read(b,0,b.Length))>0){ o.Write(b,0,k); j.Done+=k; } } }
          r.GetResponse().Close(); j.State=2; Log("⬆ "+j.Name+" → "+d.Name); }
        catch(WebException e){ var h=e.Response as HttpWebResponse; j.State=3; j.Error=e.Status==WebExceptionStatus.Timeout?"Délai dépassé":e.Status==WebExceptionStatus.ConnectFailure?"Appareil injoignable":h!=null&&(int)h.StatusCode==403?"Code refusé":"Refusé ou interrompu (code, réseau, disque)"; }
        catch{ j.State=3; j.Error="Lecture ou envoi impossible"; }
         }
      bool good=Array.TrueForAll(list,j=>j.State==2); status=good?"Envoyé ✓":"Envoi incomplet"; if(good) Beep(659,880,1319); else Beep(330,247); busy=false; }); }
  GraphicsPath Round(RectangleF r,float c){ var p=new GraphicsPath(); c*=2; p.AddArc(r.X,r.Y,c,c,180,90); p.AddArc(r.Right-c,r.Y,c,c,270,90); p.AddArc(r.Right-c,r.Bottom-c,c,c,0,90); p.AddArc(r.X,r.Bottom-c,c,c,90,90); p.CloseFigure(); return p; }
  void Panel_(Graphics g,RectangleF r,Color c){ if(r.Width<2||r.Height<2) return; bool on=c==Acc; using(var p=Round(r,Math.Min(24,r.Height/2))) using(var b=new LinearGradientBrush(r,on?Acc:Color.FromArgb(light?230:55,255,255,255),on?Acc:Color.FromArgb(light?150:16,255,255,255),45f)) using(var e=new Pen(Color.FromArgb(light?255:75,255,255,255),1.2f)){ g.FillPath(b,p); g.DrawPath(e,p); } }
  Bitmap back; bool backLight;
  void Backdrop(Graphics g){ int w=Math.Max(1,ClientSize.Width),h=Math.Max(1,ClientSize.Height);
    if(back==null||back.Width!=w||back.Height!=h||backLight!=light){ if(back!=null) back.Dispose(); back=new Bitmap(w,h); backLight=light; using(var bg=Graphics.FromImage(back)){ bg.Clear(Bg);
        Color[] col={Color.FromArgb(125,10,132,255),Color.FromArgb(105,191,90,242),Color.FromArgb(90,100,210,255)}; float[,] at={{0.05f,0.1f},{0.8f,0.35f},{0.3f,0.95f}};
        for(int i=0;i<3;i++){ float r=w*0.45f; using(var p=new GraphicsPath()){ p.AddEllipse(w*at[i,0]-r,h*at[i,1]-r,r*2,r*2); using(var br=new PathGradientBrush(p){CenterColor=col[i],SurroundColors=new[]{Color.FromArgb(0,col[i])}}) bg.FillPath(br,p); } } } }
    g.DrawImageUnscaled(back,0,0); }
  void Txt(Graphics g,string s,float size,Color c,float x,float y){ using(var f=new Font("Segoe UI",size)) using(var b=new SolidBrush(c)) g.DrawString(s,f,b,x,y,new StringFormat{Alignment=StringAlignment.Center,LineAlignment=StringAlignment.Center}); }
  void Left(Graphics g,string s,float size,Color c,RectangleF r){ using(var f=new Font("Segoe UI",size)) using(var b=new SolidBrush(c)) g.DrawString(s,f,b,r,new StringFormat{Trimming=StringTrimming.EllipsisCharacter,FormatFlags=StringFormatFlags.NoWrap}); }
  void Button_(Graphics g,string s,RectangleF r,Action a){ Panel_(g,r,r.Contains(mouse)?Acc:Card); Txt(g,s,10,r.Contains(mouse)?Color.White:Fg,r.X+r.Width/2,r.Y+r.Height/2); zones.Add(new Zone{R=r,A=a}); }
  void Disc(Graphics g,PointF p,float r,Color c){ using(var b=new SolidBrush(c)) g.FillEllipse(b,p.X-r,p.Y-r,r*2,r*2); }
  string Size_(double n){ return n<1048576?(n/1024).ToString("0")+" Ko":(n/1048576).ToString("0.0")+" Mo"; }
  void Icon_(Graphics g,int k,PointF c,Color col){ float x=c.X,y=c.Y; using(var p=new Pen(col,2){StartCap=LineCap.Round,EndCap=LineCap.Round}){
    if(k==0){ using(var r=Round(new RectangleF(x-8,y-13,16,26),4)) g.DrawPath(p,r); g.DrawLine(p,x-2,y+9,x+2,y+9); }
    else { using(var r=Round(new RectangleF(x-13,y-11,26,18),3)) g.DrawPath(p,r); if(k==1) g.DrawLine(p,x-17,y+11,x+17,y+11); else { g.DrawLine(p,x,y+7,x,y+12); g.DrawLine(p,x-7,y+12,x+7,y+12); } } } }
  protected override void OnPaint(PaintEventArgs e){ var g=e.Graphics; g.SmoothingMode=SmoothingMode.AntiAlias; zones.Clear(); Backdrop(g); float w=ClientSize.Width,h=ClientSize.Height, side=340, mw=w-side;
    Txt(g,"L Transfert",24,Fg,mw/2,34); Txt(g,"Visible comme « "+name+" » · glissez un fichier sur un appareil",11,Sub,mw/2,68);
    var m=new PointF(mw/2,h/2); float max=Math.Min(mw,h-220)/2;
    for(int i=0;i<3;i++){ float k=(t*0.25f+i/3f)%1; float r=34+k*(max-34); using(var p=new Pen(Color.FromArgb((int)(110*(1-k)),Acc),1.5f)) g.DrawEllipse(p,m.X-r,m.Y-r,r*2,r*2); }
    Disc(g,m,44,Color.FromArgb(48,Acc)); Disc(g,m,34,Acc); Icon_(g,1,m,Color.White); Txt(g,"Moi",11,Fg,m.X,m.Y+60);
    lock(devs){ var old=new List<string>(); foreach(var d in devs.Values) if((DateTime.Now-d.Seen).TotalSeconds>7) old.Add(d.Ip); foreach(var k in old) devs.Remove(k);
      int i=0; foreach(var d in devs.Values){ d.Pop+=(1-d.Pop)*0.1f; double a=-0.6+i++*2*Math.PI/devs.Count; float r=max*0.8f*d.Pop;
        d.P=new PointF(m.X+(float)Math.Cos(a)*r,m.Y+(float)Math.Sin(a)*r*0.85f+(float)Math.Sin(t*1.5+i)*4); float s=(d==hover?36:30)*d.Pop;
        Disc(g,d.P,s+6,Color.FromArgb(50,Acc)); Disc(g,d.P,s,Card); var n=d.Name.ToLower(); Icon_(g,n.Contains("tv")||n.Contains("bravia")?2:n.Contains("pc")||n.Contains("desktop")||n.Contains("laptop")?1:0,d.P,Fg); Txt(g,d.Name,10,Fg,d.P.X,d.P.Y+52); }
      if(devs.Count==0) Txt(g,"Recherche d'appareils…",11,Sub,m.X,m.Y+70); }
    Txt(g,status,11,Acc,mw/2,h-84);
    float bw=(mw-60)/4; Button_(g,"Ouvrir le dossier",new RectangleF(12,h-52,bw,38),()=>{ try{ System.Diagnostics.Process.Start(dir); }catch{ status="Dossier introuvable"; } });
    Button_(g,"Destination",new RectangleF(24+bw,h-52,bw,38),()=>{ var f=new FolderBrowserDialog{SelectedPath=dir}; if(f.ShowDialog()==DialogResult.OK){ dir=f.SelectedPath; Save(); } });
    Button_(g,"Renommer",new RectangleF(36+bw*2,h-52,bw,38),()=>{ var n=Ask("Nom de ce PC",name); if(!string.IsNullOrEmpty(n)){ name=n.Replace("|",""); Save(); } });
    Button_(g,light?"Mode sombre":"Mode clair",new RectangleF(48+bw*3,h-52,bw,38),()=>{ light=!light; Save(); });
    Button_(g,"À distance",new RectangleF(14,16,120,34),()=>{ try{ System.Diagnostics.Process.Start("https://calm-gaufre-28fc0c.netlify.app"); }catch{ status="Aucun navigateur"; } });
    float x=mw, cw=side-16; Panel_(g,new RectangleF(x,16,cw,h-222),Card); var list=jobs;
    long total=0,done=0; int ok=0; bool failed=false; foreach(var j in list){ total+=j.Size; done+=j.State==2?j.Size:j.Done; if(j.State==2) ok++; if(j.State==3) failed=true; }
    bool all=list.Length>0&&ok==list.Length; float goal=all?1:total>0?Math.Min(0.99f,(float)done/total):0; shown+=(goal-shown)*0.12f;
    var c=new PointF(x+cw/2,110); using(var p=new Pen(Edge,9)) g.DrawEllipse(p,c.X-64,c.Y-64,128,128);
    using(var p=new Pen(Acc,9){StartCap=LineCap.Round,EndCap=LineCap.Round}){ if(shown>0.005f) g.DrawArc(p,c.X-64,c.Y-64,128,128,-90,360*shown); if(all&&shown>0.98f) g.DrawLines(p,new[]{new PointF(c.X-24,c.Y),new PointF(c.X-6,c.Y+18),new PointF(c.X+28,c.Y-18)}); else Txt(g,(int)(shown*100)+" %",22,Fg,c.X,c.Y); }
    double sec=Math.Max(0.5,(DateTime.Now-started).TotalSeconds), sp=(done-startDone)/sec;
    Txt(g,busy?Size_(sp)+"/s"+(sp>0?"  ·  reste "+((total-done)/sp).ToString("0")+" s":""):list.Length==0?"Aucun envoi":ok+"/"+list.Length+" envoyé(s)  ·  "+Size_(total),10,Sub,c.X,198);
    float y=220; int first=0; while(first<list.Length-1&&list[first].State==2) first++;
    for(int i=first;i<list.Length&&y<h-290;i++,y+=42){ var j=list[i]; Left(g,j.Name,10,Fg,new RectangleF(x+16,y,cw-32,20)); Left(g,j.State==3?j.Error:j.State==2?"Terminé ✓":j.State==1?"En cours":"En attente",9,j.State==3?Red:j.State==2?Acc:Sub,new RectangleF(x+16,y+19,cw-32,18)); }
    if(failed&&!busy) Button_(g,"Réessayer",new RectangleF(x+16,h-254,cw-32,36),()=>Send());
    Panel_(g,new RectangleF(x,h-194,cw,180),Card); Left(g,"Récents",11,Fg,new RectangleF(x+16,h-184,cw-132,22)); if(hist.Count>0) Button_(g,"Effacer",new RectangleF(x+cw-96,h-188,80,28),()=>{ lock(hist){ hist.Clear(); try{ File.Delete(Path.Combine(home,"historique.txt")); }catch{ status="Effacement impossible"; } } Beep(520,390); });
    lock(hist) for(int i=0;i<hist.Count&&i<3;i++){ var v=hist[i]; if(v.Length<15) continue; bool inc=v[13]=='⬇'; float yy=h-154+i*44; Disc(g,new PointF(x+30,yy+18),15,inc?Acc:Color.FromArgb(59,130,246)); Txt(g,inc?"↓":"↑",12,Color.White,x+30,yy+18);
      Left(g,v.Substring(15),10,Fg,new RectangleF(x+54,yy,cw-68,20)); Left(g,(inc?"Reçu · ":"Envoyé · ")+v.Substring(0,11),8,Sub,new RectangleF(x+54,yy+19,cw-68,16)); } }
}
