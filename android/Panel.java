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
    private Button[] keys=new Button[13];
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
        if(n==0 && Wheel.active!=null){
            stopService(new Intent(this,Wheel.class));
            say(t("Wheel disconnected.","Volante desligado."));
        } else if(n==0){
            UsbManager m=getSystemService(UsbManager.class);
            UsbDevice d=Wheel.device(m);
            if(d==null){say(t("Connect one FTDI UNO.","Liga um único UNO FTDI."));return;}
            if(m.hasPermission(d)) startWheel();
            else m.requestPermission(d,PendingIntent.getBroadcast(this,1,new Intent(grant).setPackage(getPackageName()),
                PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));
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
    private String[] types(){
        return new String[]{"Linear", t("Progressive Soft","Progressiva suave"), t("Progressive Sport","Progressiva desportiva")};
    }
    private String[] reductions(){
        return new String[]{t("Low","Baixa")+" · 5%", "Normal · 10%", t("High","Alta")+" · 20%"};
    }
    private String[] centers(){
        return new String[]{t("Off","Desligado"),t("Always","Sempre"),t("On unwind","Ao desfazer")};
    }
    private void tune(int n){
        Steering s=Preferences.steering;
        if(n==11){
            new AlertDialog.Builder(this).setTitle(t("Language","Idioma"))
                    .setSingleChoiceItems(new String[]{"English","Português"},Preferences.portuguese()?1:0,(d,i)->{
                        Preferences.change(this,s,i==1);
                        d.dismiss();
                        recreate();
                    }).show();
            return;
        }
        String[] items;
        String title;
        int selected=0;
        if(n==8){
            items=new String[Steering.RANGES.length];
            title=t("Total rotation","Rotação total");
            for(int i=0;i<items.length;i++){
                items[i]=new String[]{"270° · Arcade","360° · "+t("Default","Padrão"),"540° · Pro/Drift"}[i];
                if(Steering.RANGES[i]==s.range) selected=i;
            }
        } else if(n==9){
            title=t("Reduce the game’s dead zone","Reduzir a zona morta do jogo");
            selected=s.level();
            items=reductions();
        } else if(n==12){
            items=centers();
            title=t("Auto-center after 1 s at rest","Centrar após 1 s sem movimento");
            selected=s.auto;
        } else {
            items=types();
            title=t("Steering type","Tipo de direção");
            selected=s.type;
        }
        new AlertDialog.Builder(this).setTitle(title).setSingleChoiceItems(items,selected,(d,i)->{
            Preferences.change(this,new Steering(n==8?Steering.RANGES[i]:s.range,
                    n==9?Steering.LEVELS[i]:s.compensation,n==10?i:s.type,n==12?i:s.auto),Preferences.portuguese());
            updateSettings();
            say(t("Saved. The new response applies immediately.","Guardado. A nova resposta já está ativa."));
            d.dismiss();
        }).show();
    }
    private void updateSettings(){
        Steering s=Preferences.steering;
        keys[8].setText(s.range==270?"270° · Arcade":s.range==540?"540° · Pro/Drift":"360° · "+t("Default","Padrão"));
        keys[9].setText(t("Reduce dead zone","Reduzir zona morta")+"\n"+reductions()[s.level()]);
        keys[10].setText(t("Steering type","Tipo de direção")+"\n"+types()[s.type]);
        keys[12].setText(t("Auto-center","Autocentrar")+"\n"+centers()[s.auto]);
        keys[11].setText(t("Language\nEnglish","Idioma\nPortuguês"));
    }
    private void row(LinearLayout root,int first,String[] names){
        LinearLayout row=new LinearLayout(this);
        root.addView(row);
        for(int j=first;j<first+(first==8?5:4);j++){
            final int id=j==11?12:j==12?11:j;
            Button b=new Button(this);
            keys[id]=b;
            b.setText(names[j]);
            b.setAllCaps(false);
            b.setTextSize(first==8?13:14);
            b.setPadding(dp(3),0,dp(3),0);
            b.setFocusable(true);
            paint(b,false);
            b.setOnFocusChangeListener((v,focused)->paint((Button)v,focused));
            b.setOnClickListener(v->click(id));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(51),1);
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
        line(root,"VOLANTE    /    UNO                                     USB    •    1.6.0",14,0xff61e2bc).setTypeface(Typeface.DEFAULT_BOLD);
        line(root,t("Steering and pedals","Direção e pedais"),26,Color.WHITE).setTypeface(Typeface.DEFAULT_BOLD);
        status=line(root,"",16,0xff96c7fa);
        readings=line(root,"",15,0xffeff6ff);
        readings.setMinLines(2);
        String[] names=new String[13];
        names[1]=t("Center","Centrar");
        row(root,0,names);
        line(root,t("STEERING RESPONSE","RESPOSTA DA DIREÇÃO"),12,0xff96c7fa).setTypeface(Typeface.DEFAULT_BOLD);
        row(root,8,names);
        updateSettings();
        hint=line(root,"",14,0xff61e2bc);
        line(root,t("1   Connect the controller. To calibrate, release both pedals and the stick, then choose Calibrate pedals.\n"+
                "2   Press each pedal fully, one at a time. Release both, then save. Check that each reaches 100%.\n"+
                "3   Center sets straight ahead. Press Home to play. A + B = Menu. X + Y = View.",
                "1   Liga o comando. Para calibrar, larga os pedais e o joystick e escolhe Calibrar pedais.\n"+
                "2   Carrega a fundo num pedal de cada vez. Larga os dois, guarda e confirma que chegam a 100%.\n"+
                "3   Centrar define a marcha em frente. Usa Início para abrir o jogo. A + B = Menu. X + Y = Ver."),14,0xffbdd1e3);
        setContentView(scroll);
        keys[0].requestFocus();
    }
    private final Runnable refresh=new Runnable(){
        public void run(){
            Wheel w=Wheel.active;
            status.setText(w==null?t("Wheel disconnected","Volante desligado"):w.message);
            readings.setText(w==null||w.metrics.isEmpty()?t("Wheel   —            Throttle   —            Brake   —\nJoystick   —            Buttons   —",
                    "Direção   —            Acelerador   —            Travão   —\nJoystick   —            Botões   —"):w.metrics);
            keys[0].setText(w==null?t("Connect controller","Ligar comando"):t("Disconnect controller","Desligar comando"));
            keys[2].setText(w!=null&&w.travel!=null?t("Save pedals","Guardar pedais"):t("Calibrate pedals","Calibrar pedais"));
            boolean dpad=w==null?getSharedPreferences("wheel",MODE_PRIVATE).getBoolean("menu",false):w.menu;
            keys[3].setText(dpad?t("Stick · D-pad","Joystick · Cruz direcional"):t("Stick · Right analog","Joystick · Analógico direito"));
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
