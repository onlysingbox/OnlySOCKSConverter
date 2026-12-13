package com.onlysingbox.socksconverter;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.*;

public class MainActivity extends Activity {
    private final int lavender=0xFFF0E6FA, purple=0xFF8054A6, blueBg=0xFFEAF4FF, blueLine=0xFF69A9F5, purpleBg=0xFFF1E6FA, purpleLine=0xFFAD83D1;
    private EditText input; private TextView output,status; private Button startButton,stopButton;
    private ExecutorService executor; private volatile boolean stopRequested=false,scanning=false; private int nextIndex=0;
    private List<ProxyItem> items=new ArrayList<>(); private final List<String> goodResults=new ArrayList<>();

    @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().setStatusBarColor(lavender);getWindow().setNavigationBarColor(lavender);getWindow().getDecorView().setSystemUiVisibility( View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);executor=Executors.newSingleThreadExecutor();buildUi();}
    private int dp(float v){return (int)(v*getResources().getDisplayMetrics().density+0.5f);}
    private GradientDrawable shape(int c,int s){GradientDrawable d=new GradientDrawable();d.setColor(c);d.setCornerRadius(dp(14));if(s!=0)d.setStroke(dp(1),s);return d;}
    private TextView label(String s,int c,int z){TextView t=new TextView(this);t.setText(s);t.setTextColor(c);t.setTextSize(z);t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    private LinearLayout.LayoutParams lp(int w,int h){return new LinearLayout.LayoutParams(w<0?w:dp(w),h<0?h:dp(h));}
    private void buildUi(){
        LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(12),dp(8),dp(12),dp(10));root.setBackgroundColor(lavender);setContentView(root);
        TextView title=label("Only SOCKS Converter",0xFF57366F,20);title.setGravity(Gravity.CENTER);root.addView(title,lp(-1,38));
        LinearLayout in=new LinearLayout(this);in.setOrientation(1);in.setPadding(dp(10),dp(8),dp(10),dp(8));in.setBackground(shape(blueBg,blueLine));
        in.addView(label("ورودی SOCKS",0xFF2866A5,15),lp(-1,28));
        input=new EditText(this);input.setGravity(Gravity.TOP|Gravity.START);input.setTextSize(13);input.setHint("IP:PORT یا socks4:// و socks5://\\nهر پروکسی در یک خط");input.setPadding(dp(10),dp(8),dp(10),dp(8));input.setTextColor(0xFF234B78);input.setHintTextColor(0xFF6E91B4);input.setBackground(shape(Color.WHITE,blueLine));input.setInputType( android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);in.addView(input,new LinearLayout.LayoutParams(-1,0,1f));
        LinearLayout.LayoutParams inLp=new LinearLayout.LayoutParams(-1,0,1f);inLp.bottomMargin=dp(8);root.addView(in,inLp);
        LinearLayout buttons=new LinearLayout(this);buttons.setOrientation(0);
        Button clear=makeButton("پاک کردن",0xFFD9535D);stopButton=makeButton("توقف",0xFFD99A36);startButton=makeButton("شروع تست",purple);
        buttons.addView(clear,new LinearLayout.LayoutParams(0,dp(48),1));LinearLayout.LayoutParams mid=new LinearLayout.LayoutParams(0,dp(48),1);mid.setMargins(dp(6),0,dp(6),0);buttons.addView(stopButton,mid);buttons.addView(startButton,new LinearLayout.LayoutParams(0,dp(48),1));root.addView(buttons,lp(-1,48));
        clear.setOnClickListener(v->{
            if(scanning){Toast.makeText(this,"ابتدا تست را متوقف کنید.",Toast.LENGTH_SHORT).show();return;}
            input.setText("");items.clear();goodResults.clear();nextIndex=0;
            output.setText("هنوز تستی انجام نشده است.");status.setText("آماده تست");startButton.setText("شروع تست");
        });
        stopButton.setOnClickListener(v->{if(scanning){stopRequested=true;stopButton.setEnabled(false);status.setText("در حال توقف...");}});
        startButton.setOnClickListener(v->startOrResume());
        LinearLayout out=new LinearLayout(this);out.setOrientation(1);out.setPadding(dp(10),dp(8),dp(10),dp(8));out.setBackground(shape(purpleBg,purpleLine));
        LinearLayout head=new LinearLayout(this);head.setGravity(Gravity.CENTER_VERTICAL);head.addView(label("خروجی پروکسی‌های سالم",0xFF70449A,15),new LinearLayout.LayoutParams(0,dp(30),1));
        TextView copyAll=label("کپی همه",0xFF70449A,12);copyAll.setPadding(dp(10),dp(5),dp(5),dp(5));head.addView(copyAll,lp(-2,30));out.addView(head,lp(-1,30));
        copyAll.setOnClickListener(v->copy(output.getText().toString()));
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);output=new TextView(this);output.setTextSize(12);output.setTextColor(0xFF553477);output.setPadding(dp(10),dp(10),dp((10)),dp(10));output.setText("هنوز تستی انجام نشده است.");output.setBackground(shape(Color.WHITE,purpleLine));scroll.addView(output,new ScrollView.LayoutParams(-1,-1));out.addView(scroll,new LinearLayout.LayoutParams(-1,0,1f));
        status=new TextView(this);status.setText("آماده تست");status.setTextColor(0xFF57366F);status.setTextSize(11);status.setPadding(dp(2),dp(5),dp(2),0);out.addView(status,lp(-1,24));
        LinearLayout.LayoutParams outLp=new LinearLayout.LayoutParams(-1,0,1f);outLp.topMargin=dp(8);root.addView(out,outLp);
    }
    private Button makeButton(String s,int c){Button b=new Button(this);b.setText(s);b.setTextColor(Color.WHITE);b.setTextSize(12);b.setAllCaps(false);b.setPadding(dp(2),0,dp(2),0);b.setBackground(shape(c,0));return b;}
    private void copy(String s){if(s==null||s.trim().isEmpty())return;ClipboardManager cm=(ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);cm.setPrimaryClip(ClipData.newPlainText("SOCKS results",s));Toast.makeText(this,"کپی شد",Toast.LENGTH_SHORT).show();}
    private void startOrResume(){
        if(scanning)return;
        if(items.isEmpty()||nextIndex==0){items=parseItems(input.getText().toString());goodResults.clear();output.setText("");nextIndex=0;}
        if(items.isEmpty()){Toast.makeText(this,"ابتدا IP و پورت پروکسی‌ها را وارد کنید.",Toast.LENGTH_LONG).show();return;}
        if(nextIndex>=items.size()){Toast.makeText(this,"تست همه ورودی‌ها تمام شده است.",Toast.LENGTH_LONG).show();return;}
        stopRequested=false;scanning=true;startButton.setEnabled(false);stopButton.setEnabled(true);startButton.setText("در حال تست");
        executor.execute(()->{
            for(;nextIndex<items.size();nextIndex++){
                if(stopRequested)break;ProxyItem p=items.get(nextIndex);final int cur=nextIndex+1;runOnUiThread(()->status.setText("در حال بررسی "+cur+" از "+items.size()+" ..."));
                try{long ms=testProxy(p);String row=p.host+":"+p.port+"   |   SOCKS"+(p.version==0?"4/5":p.version)+"   |   "+ms+" ms";synchronized(goodResults){goodResults.add(row);goodResults.sort(Comparator.comparingLong(x->{try{return Long.parseLong(x.substring(x.lastIndexOf("|")+1).trim().replace(" ms",""));}catch(Exception e){return Long.MAX_VALUE;}}));}runOnUiThread(()->{StringBuilder sb=new StringBuilder();for(String x:goodResults)sb.append("✓  ").append(x).append('\n');output.setText(sb.toString());});}catch(Exception ignored){}
            }
            runOnUiThread(()->{scanning=false;stopButton.setEnabled(true);startButton.setEnabled(true);if(nextIndex<items.size()){startButton.setText("ادامه تست");status.setText("متوقف شد. ادامه از همین نقطه ممکن است.");}else{startButton.setText("پایان تست");status.setText("پایان: "+goodResults.size()+" پروکسی سالم از "+items.size());}});
        });
    }
    private List<ProxyItem> parseItems(String raw){
        LinkedHashMap<String,ProxyItem> map=new LinkedHashMap<>();
        for(String line:raw.split("[\\r\\n,;\\s]+")){if(line.trim().isEmpty())continue;try{String s=line.trim();if(s.contains("://")){URI u=new URI(s);String scheme=u.getScheme().toLowerCase(Locale.ROOT);if(!scheme.startsWith("socks"))continue;String h=u.getHost();int p=u.getPort();if(h==null||p<1||p>65535)continue;int v=scheme.equals("socks4")||scheme.equals("socks4a")?4:5;ProxyItem x=new ProxyItem(h,p,v,u.getUserInfo());map.put(h+":"+p+":"+v+":"+x.userInfo,x);}else{String[] a=s.split(":");if(a.length!=2)continue;int p=Integer.parseInt(a[1]);if(p<1||p>65535)continue;ProxyItem x=new ProxyItem(a[0],p,0,null);map.put(a[0]+":"+p,x);}}catch(Exception ignored){}}
        return new ArrayList<>(map.values());
    }
    private long testProxy(ProxyItem p)throws Exception{
        if(p.version==0){
            try { long t=testWithVersion(p,5); p.version=5; return t; }
            catch(Exception first) { long t=testWithVersion(p,4); p.version=4; return t; }
        }
        return testWithVersion(p,p.version);
    }
    private long testWithVersion(ProxyItem p,int version)throws Exception{
        long start=System.nanoTime(); Socket s=new Socket();
        try {
            s.connect(new InetSocketAddress(p.host,p.port),4500); s.setSoTimeout(6000);
            if(version==5) socks5(s,p); else socks4(s,p);
            SSLSocket tls=(SSLSocket)SSLSocketFactory.getDefault().createSocket(s,"www.google.com",443,true);
            tls.setSoTimeout(6000); tls.startHandshake(); tls.close();
            return Math.max(1,(System.nanoTime()-start)/1000000);
        } finally { try{s.close();}catch(Exception ignored){} }
    }
    private void socks5(Socket s,ProxyItem p)throws Exception{
        InputStream in=s.getInputStream();OutputStream out=s.getOutputStream();String[] a=p.userInfo==null?new String[0]:p.userInfo.split(":",2);boolean auth=a.length==2;
        out.write(auth?new byte[]{5,2,0,2}:new byte[]{5,1,0});out.flush();int ver=in.read(),method=in.read();if(ver!=5||method==255||method<0)throw new IOException("SOCKS5 negotiation failed");
        if(method==2){if(!auth)throw new IOException("SOCKS5 authentication required");byte[] u=a[0].getBytes("UTF-8"),pw=a[1].getBytes("UTF-8");out.write(1);out.write(u.length);out.write(u);out.write(pw.length);out.write(pw);out.flush();if(in.read()!=1||in.read()!=0)throw new IOException("SOCKS5 auth failed");}else if(method!=0)throw new IOException("Unsupported auth");
        byte[] host=p.host.getBytes("UTF-8");if(host.length>255)throw new IOException("Host too long");out.write(new byte[]{5,1,0,3,(byte)host.length});out.write(host);out.write((p.port>>8)&255);out.write(p.port&255);out.flush();
        int v=in.read(),rep=in.read();in.read();int atyp=in.read();if(v!=5||rep!=0)throw new IOException("SOCKS5 connect rejected: "+rep);int n=atyp==1?4:atyp==4?16:atyp==3?in.read():-1;if(n<0)throw new IOException("Invalid response");for(int i=0;i<n;i++)if(in.read()<0)throw new EOFException();in.read();in.read();
    }
    private void socks4(Socket s,ProxyItem p)throws Exception{
        if(p.userInfo!=null)throw new IOException("SOCKS4 user/password is not supported");byte[] ip=InetAddress.getByName(p.host).getAddress();if(ip.length!=4)throw new IOException("SOCKS4 requires IPv4");OutputStream out=s.getOutputStream();InputStream in=s.getInputStream();out.write(4);out.write(1);out.write((p.port>>8)&255);out.write(p.port&255);out.write(ip);out.write(0);out.flush();byte[] r=new byte[8];new DataInputStream(in).readFully(r);if(r[1]!=90)throw new IOException("SOCKS4 connect rejected");
    }
    private static class ProxyItem{String host,userInfo;int port,version;ProxyItem(String h,int p,int v,String u){host=h;port=p;version=v;userInfo=u;}}
    @Override protected void onDestroy(){stopRequested=true;if(executor!=null)executor.shutdownNow();super.onDestroy();}
}