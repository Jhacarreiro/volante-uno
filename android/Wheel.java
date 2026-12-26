package pt.volante.uno;

import android.app.*;
import static pt.volante.uno.Preferences.t;
import android.content.*;
import android.hardware.usb.*;
import android.os.*;
import java.io.*;
import java.util.Arrays;

public final class Wheel extends Service {
    static volatile Wheel active;
    volatile String message=t("Waiting for the UNO","À espera do UNO"), metrics="";
    volatile boolean alive, playing, connected, menu, reverse, complete;
    volatile int[] cal;
    volatile int[] sample;
    volatile int centre;
    private SharedPreferences prefs;
    private Thread worker;
    private long updated, check;
    private boolean seen;
    static UsbDevice device(UsbManager manager) {
        UsbDevice match=null;
        for(UsbDevice d:manager.getDeviceList().values()) {
            if(d.getVendorId()==0x0403 && d.getProductId()==0x6001) {
                if(match!=null) return null;
                match=d;
            }
        }
        return match;
    }
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public void onCreate() {
        super.onCreate();
        Preferences.load(this);
        prefs=getSharedPreferences("wheel",MODE_PRIVATE);
        int[] values={0,0,512,512,1023,1023};
        for(int i=0;i<6;i++) values[i]=prefs.getInt("a"+i,values[i]);
        cal=values;
        complete=prefs.getBoolean("complete",false);
        reverse=prefs.getBoolean("reverse",false);
        menu=prefs.getBoolean("menu",false);
        NotificationManager nm=getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("wheel",t("USB wheel","Volante USB"),NotificationManager.IMPORTANCE_LOW));
        PendingIntent panel=PendingIntent.getActivity(this,0,new Intent(this,Panel.class),PendingIntent.FLAG_IMMUTABLE);
        startForeground(23,new Notification.Builder(this,"wheel").setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle("Volante UNO").setContentText(t("Reading USB data","Leitura por USB ativa")).setContentIntent(panel).build());
        alive=true;active=this;
        worker=new Thread(this::loop,"UNO");
        worker.start();
    }
    @Override public int onStartCommand(Intent intent,int flags,int id){return START_NOT_STICKY;}
    @Override public void onDestroy() {
        alive=false; playing=false; active=null;
        worker.interrupt(); disconnect();
        super.onDestroy();
    }
    void disconnect(){Reports.update(null);seen=false;check=0;}
    String action(int index) {
        int[] v=sample;
        if(index==5 || index==6) {
            if(index==5) reverse=!reverse; else menu=!menu;
            prefs.edit().putBoolean("reverse",reverse).putBoolean("menu",menu).apply();
            return "";
        }
        if(index==4 && playing){playing=false;disconnect();return t("Gamepad stopped.","Comando desligado.");}
        if(!connected || v==null) return t("Waiting for valid wheel data.","À espera de dados válidos do UNO.");
        if(index==4){
            if(!complete) return t("Calibrate released and full pedal positions first.","Marca o repouso e o máximo dos pedais primeiro.");
            playing=true;return "";
        }
        if(index==3){centre=v[4];return t("Steering centered.","Direção centrada.");}
        playing=false;disconnect();
        int[] next=cal.clone();
        if(index==1) {
            System.arraycopy(v,0,next,0,4);centre=v[4];complete=false;
            prefs.edit().putBoolean("rest",true).apply();
        } else {
            if(!prefs.getBoolean("rest",false) || Math.abs(v[0]-next[0])<20 || Math.abs(v[1]-next[1])<20)
                return t("Set rest first, then fully press both pedals.","Confirma o repouso e pressiona os dois pedais a fundo.");
            next[4]=v[0]; next[5]=v[1]; complete=true;
        }
        cal=next;
        SharedPreferences.Editor e=prefs.edit().putBoolean("complete",complete);
        for(int i=0;i<6;i++) e.putInt("a"+i,next[i]);
        e.apply();
        return complete ? t("Calibration saved. Release both pedals.","Calibração guardada. Larga os pedais.") : t("Rest saved. Press both pedals fully.","Repouso guardado. Pressiona os dois pedais a fundo.");
    }
    private void forward(byte[] data,long now) {
        if(!playing){disconnect();message=complete?t("Ready to play","Pronto para jogar"):t("Calibrate the pedals","Calibra os pedais");return;}
        if(!Reports.update(data)){message=t("Start the wheel helper using ADB.","Ativa o serviço do volante por ADB.");seen=false;return;}
        if(now>=check){
            check=now+750;
            seen=false;
            for(int id:android.view.InputDevice.getDeviceIds()){
                android.view.InputDevice d=android.view.InputDevice.getDevice(id);
                if(d!=null && "Volante UNO".equals(d.getName())){seen=true;break;}
            }
        }
        message=seen?t("Gamepad active  •  Open your game","Comando ativo  •  Podes abrir o jogo"):t("Connecting virtual gamepad…","A ligar o comando virtual…");
    }
    private static void control(UsbDeviceConnection c,int req,int value,int index)throws IOException {
        if(c.controlTransfer(0x40,req,value,index,null,0,800)!=0) throw new IOException("FTDI "+req);
    }
    private void stream(UsbManager manager,UsbDevice d) throws Exception {
        UsbDeviceConnection conn=manager.openDevice(d);
        if(conn==null) throw new IOException(t("USB permission required","Permissão USB em falta"));
        UsbInterface f=d.getInterface(0);
        try {
            if(!conn.claimInterface(f,true))throw new IOException(t("USB port busy","Porta USB ocupada"));
            UsbEndpoint ep=null;
            for(int i=0;i<f.getEndpointCount();i++){
                UsbEndpoint cand=f.getEndpoint(i);
                if(cand.getDirection()==UsbConstants.USB_DIR_IN && cand.getType()==UsbConstants.USB_ENDPOINT_XFER_BULK)ep=cand;
            }
            if(ep==null || ep.getMaxPacketSize()!=64)throw new IOException(t("Unsupported FTDI interface","Interface FTDI incompatível"));
            control(conn,0,0,1);control(conn,4,8,1);control(conn,3,26,0);
            control(conn,9,2,1);control(conn,1,0x303,1);
            Core core=new Core();
            byte[] raw=new byte[64];
            long last=SystemClock.elapsedRealtime();
            message=t("Waiting for W9 firmware…","À espera do firmware W9…");
            while(alive) {
                int n=conn.bulkTransfer(ep,raw,raw.length,60);
                long now=SystemClock.elapsedRealtime();
                if(n>2 && (raw[1]&0x1e)==0) {
                    // FT232R prepends modem and line status to every USB packet.
                    for(int i=2;i<n;i++) if(core.push(raw[i])){
                        if(!connected) centre=core.count;
                        connected=true;last=now;
                        int[] v=Arrays.copyOf(core.adc,5);v[4]=core.count;sample=v;
                        byte[] report=core.report(centre,cal,reverse,menu,Preferences.steering);
                        forward(report,now);
                        if(now-updated>=80) {
                            updated=now;
                            int angle=(int)Math.round(Steering.degrees(core.count-centre)*(reverse?-1:1));
                            int output=Math.round(core.out.getShort(2)*100f/32767);
                            metrics=t("Wheel","Direção")+"  "+angle+"°   →   "+output+"%      "+
                                t("Throttle","Acelerador")+"  "+v[0]+"      "+t("Brake","Travão")+"  "+v[1]+
                                "\nJoystick  "+v[2]+" / "+v[3]+"      "+t("Buttons","Botões")+"   "+
                                ((core.mask&1)!=0?"A ":"· ")+((core.mask&2)!=0?"B ":"· ")+
                                ((core.mask&4)!=0?"X ":"· ")+((core.mask&8)!=0?"Y ":"· ")+"      "+t("Errors","Erros")+"  "+core.errors;
                        }
                    }
                }
                if(now-last>(connected?300:5500)) throw new IOException(t("No W9 signal. Check USB and firmware.","Sem sinal W9. Verifica o USB e o firmware."));
                if(n<0) Thread.sleep(12);
            }
        }finally{
            conn.releaseInterface(f);conn.close();
        }
    }
    private void loop(){
        UsbManager manager=getSystemService(UsbManager.class);
        while(alive){
            try {
                UsbDevice d=device(manager);
                if(d==null) message=t("Connect one FTDI UNO via USB.","Liga um único UNO FTDI ao USB.");
                else if(!manager.hasPermission(d)) message=t("Select Connect USB and allow access.","Seleciona Ligar USB e autoriza a leitura.");
                else stream(manager,d);
            } catch(Exception e){message=e.getMessage();}
            finally {connected=false;playing=false;sample=null;metrics="";disconnect();}
            try{Thread.sleep(1500);}catch(InterruptedException e){return;}
        }
    }
}
