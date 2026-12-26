package pt.volante.uno;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Locale;

final class Preferences {
    static volatile Steering steering;
    private static volatile boolean pt;
    static void load(Context context) {
        SharedPreferences p=context.getSharedPreferences("wheel",Context.MODE_PRIVATE);
        pt=p.getBoolean("pt",p.contains("complete") || "pt".equals(Locale.getDefault().getLanguage()));
        if(!p.contains("pt"))p.edit().putBoolean("pt",pt).apply();
        steering=new Steering(p.getInt("range",Steering.DEFAULT_RANGE),
                p.getInt("compensation",Steering.DEFAULT_COMPENSATION),p.getInt("curve",0));
    }
    static void change(Context context,Steering s,boolean portuguese){
        context.getSharedPreferences("wheel",Context.MODE_PRIVATE).edit()
                .putInt("range",s.range).putInt("compensation",s.compensation)
                .putInt("curve",s.curve).putBoolean("pt",portuguese).apply();
        steering=s;
        pt=portuguese;
    }
    static boolean portuguese(){return pt;}
    static String t(String english,String portuguese){return pt?portuguese:english;}
}
