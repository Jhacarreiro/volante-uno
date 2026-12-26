package pt.volante.uno;

import android.app.*;
import static pt.volante.uno.Preferences.t;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.hardware.usb.*;
import android.os.*;
import android.view.*;
import android.widget.*;

public final class Panel extends Activity {
    private final Handler ui=new Handler(Looper.getMainLooper());
    private TextView status,readings,hint;
    private Button[] keys=new Button[12];
    private String note="";
    private long noteUntil=0;
    private final String grant="pt.volante.uno.USB";
    private final BroadcastReceiver receiver=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){
            UsbManager m=getSystemService(UsbManager.class);
            UsbDevice d=Wheel.device(m);
            if(d!=null && m.hasPermission(d)) startWheel();
            else say(t("USB access was denied.","A autorização USB não foi concedida."));
        }
    };
    void say(String text){note=text;noteUntil=SystemClock.elapsedRealtime()+5000;}
    void startWheel(){
        if(Wheel.active==null)startForegroundService(new Intent(this,Wheel.class));
        say(t("Use Center to set straight ahead.","Usa Centrar para definir a marcha em frente."));
    }
    void click(int n){
        if(n>=8){tune(n);return;}
        if(n==0){
            UsbManager m=getSystemService(UsbManager.class);
            UsbDevice d=Wheel.device(m);
            if(d==null){say("Liga apenas o UNO FTDI ao USB da Shield.");return;}
            if(m.hasPermission(d)) startWheel();
            else m.requestPermission(d,PendingIntent.getBroadcast(this,1,new Intent(grant).setPackage(getPackageName()),
                PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));
        } else if(n==7) {
            stopService(new Intent(this,Wheel.class)); say(t("Wheel disconnected.","Volante desligado."));
        } else if(Wheel.active!=null) {
            Wheel w=Wheel.active;
            if(w!=null) say(w.action(n));
        } else say(t("Connect USB first.","Começa por ligar o USB."));
    }
    private int dp(int d){return (int)(d*getResources().getDisplayMetrics().density+0.5f);}
    TextView line(LinearLayout parent,String text,int size,int color){
        TextView t=new TextView(this);t.setText(text);t.setTextSize(size);t.setTextColor(color);
        t.setPadding(0,dp(3),0,dp(4)); parent.addView(t);return t;
    }
    void paint(Button b,boolean selected){
        GradientDrawable bg=new GradientDrawable(); bg.setColor(selected?0xff61e2bc:0xff223448);
        bg.setCornerRadius(dp(9));b.setBackground(bg);
        b.setTextColor(selected?0xff0a2132:0xfff0f7ff);
    }
    private String[] curves(){
        return new String[]{t("Very gentle","Muito suave"),t("Gentle","Suave"),"Linear",
            t("Quick","Rápida"),t("Very quick","Muito rápida")};
    }
    private void tune(int n){
        Steering s=Preferences.steering;
        if(n==11){
            Preferences.change(this,s,!Preferences.portuguese());
            recreate();
            return;
        }
        String[] items;
        String title;
        int selected=0;
        if(n==8){
            items=new String[Steering.RANGES.length];
            title=t("Total rotation","Rotação total");
            for(int i=0;i<items.length;i++){
                items[i]=Steering.RANGES[i]+"°";
                if(Steering.RANGES[i]==s.range) selected=i;
            }
        } else if(n==9){
            title=t("Dead zone compensation","Compensação da zona morta");
            selected=s.compensation;
            items=new String[31];
            for(int i=0;i<items.length;i++) items[i]=i+"%";
        } else {
            items=curves();
            title=t("Sensitivity near the center","Sensibilidade junto ao centro");
            selected=s.curve+2;
        }
        new AlertDialog.Builder(this).setTitle(title).setSingleChoiceItems(items,selected,(d,i)->{
            Preferences.change(this,new Steering(n==8?Steering.RANGES[i]:s.range,
                    n==9?i:s.compensation,n==10?i-2:s.curve),Preferences.portuguese());
            updateSettings();
            say(t("Saved. The new response applies immediately.","Guardado. A nova resposta já está ativa."));
            d.dismiss();
        }).show();
    }
    private void updateSettings(){
        Steering s=Preferences.steering;
        keys[8].setText(t("Rotation","Rotação")+"   "+s.range+"°");
        keys[9].setText(t("Compensation","Compensação")+"   "+s.compensation+"%");
        keys[10].setText(t("Curve","Curva")+"   "+curves()[s.curve+2]);
        keys[11].setText(t("Português","English"));
    }
    private void row(LinearLayout root,int first,String[] names){
        LinearLayout row=new LinearLayout(this);
        root.addView(row);
        for(int j=first;j<first+4;j++){
            final int id=j;
            Button b=new Button(this);
            keys[j]=b;
            b.setText(names[j]);
            b.setAllCaps(false);
            b.setTextSize(15);
            b.setPadding(dp(3),0,dp(3),0);
            b.setFocusable(true);
            paint(b,false);
            b.setOnFocusChangeListener((v,focused)->paint((Button)v,focused));
            b.setOnClickListener(v->click(id));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(43),1);
            lp.setMargins(0,dp(5),dp(7),dp(2));
            row.addView(b,lp);
        }
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        Preferences.load(this);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(receiver,new IntentFilter(grant),Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(receiver,new IntentFilter(grant));
        ScrollView scroll=new ScrollView(this);
        scroll.setBackgroundColor(0xff0d1724);
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(38),dp(17),dp(31),dp(20));
        scroll.addView(root);
        line(root,"VOLANTE    /    UNO                                     USB    •    1.2",14,0xff61e2bc).setTypeface(Typeface.DEFAULT_BOLD);
        line(root,t("Steering and pedals","Direção e pedais"),26,Color.WHITE).setTypeface(Typeface.DEFAULT_BOLD);
        status=line(root,"",16,0xff96c7fa);
        readings=line(root,"",15,0xffeff6ff);
        readings.setMinLines(2);
        String[] names={t("Connect USB","Ligar USB"),t("Set rest","Marcar repouso"),t("Set maximum","Marcar máximo"),
            t("Center","Centrar"),"","","",t("Disconnect","Desligar"),"","","",""};
        row(root,0,names);
        row(root,4,names);
        line(root,t("STEERING RESPONSE","RESPOSTA DA DIREÇÃO"),12,0xff96c7fa).setTypeface(Typeface.DEFAULT_BOLD);
        row(root,8,names);
        updateSettings();
        hint=line(root,"",14,0xff61e2bc);
        line(root,t("1   Release the pedals and stick. Set rest, then hold both pedals down and set maximum.\n"+
                "2   Release both pedals. Center the wheel, start the gamepad and press Home to open your game.\n"+
                "3   If steering jumps, lower compensation. If it responds late, raise it.    A + B = Menu    X + Y = View",
                "1   Larga os pedais e o joystick. Marca o repouso, pressiona os dois pedais a fundo e marca o máximo.\n"+
                "2   Larga os pedais. Centra a roda, ativa o comando e usa Início para abrir o jogo.\n"+
                "3   Se a direção der um salto, reduz a compensação. Se demorar a reagir, aumenta-a.    A + B = Menu    X + Y = Ver"),13,0xffbdd1e3);
        setContentView(scroll);
        keys[0].requestFocus();
    }
    private final Runnable refresh=new Runnable(){
        public void run(){
            Wheel w=Wheel.active;
            status.setText(w==null?t("Wheel disconnected","Volante desligado"):w.message);
            readings.setText(w==null||w.metrics.isEmpty()?t("Wheel   —            Throttle   —            Brake   —\nJoystick   —            Buttons   —",
                    "Direção   —            Acelerador   —            Travão   —\nJoystick   —            Botões   —"):w.metrics);
            keys[4].setText(w!=null&&w.playing?t("Stop gamepad","Parar comando"):t("Start gamepad","Ativar comando"));
            keys[5].setText(w!=null&&w.reverse?t("Inverted steering","Direção invertida"):t("Normal steering","Direção normal"));
            keys[6].setText(w!=null&&w.menu?t("D-pad","Joystick em cruz"):t("Right stick","Joystick livre"));
            hint.setText(SystemClock.elapsedRealtime()<noteUntil&&!note.isEmpty()?note:
                w!=null&&w.complete?t("Calibration saved. Use Center to set straight ahead.","Calibração guardada. Usa Centrar para definir a marcha em frente."):
                t("The initial wheel position is zero.","A posição inicial da roda define o zero."));
            ui.postDelayed(this,150);
        }
    };
    @Override protected void onResume(){super.onResume();ui.post(refresh);}
    @Override protected void onPause(){ui.removeCallbacks(refresh);super.onPause();}
    @Override protected void onDestroy(){unregisterReceiver(receiver);super.onDestroy();}
}
