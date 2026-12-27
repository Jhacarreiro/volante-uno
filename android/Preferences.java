package pt.volante.uno;

import android.content.Context;
import android.content.SharedPreferences;


final class Preferences {
    static volatile Steering steering;
    private static volatile boolean pt;
    static void load(Context context) {
        SharedPreferences p=context.getSharedPreferences("wheel",Context.MODE_PRIVATE);
        pt=p.getBoolean("pt",false);
        int percent=p.contains("reduction") ? p.getInt("reduction",Steering.DEFAULT_COMPENSATION)
                : Steering.migrate(p.getInt("compensation",20));
        steering=new Steering(p.getInt("range",Steering.DEFAULT_RANGE),
                percent,p.getInt("steeringType",Steering.SOFT),p.getInt("autoCenter",Steering.OFF));
        if(!p.contains("reduction")) change(context,steering,pt);
    }
    static void change(Context context,Steering s,boolean portuguese){
        context.getSharedPreferences("wheel",Context.MODE_PRIVATE).edit()
                .putInt("range",s.range).putInt("reduction",s.compensation)
                .putInt("steeringType",s.type).putInt("autoCenter",s.auto).putBoolean("pt",portuguese).apply();
        steering=s;
        pt=portuguese;
    }
    static boolean portuguese(){return pt;}
    static String t(String english,String portuguese){return pt?portuguese:english;}
}
