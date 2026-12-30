package top.niunaijun.blackboxa.appearance;

import android.app.Activity;
import top.niunaijun.blackboxa.R;

import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.os.Build;
import java.util.*;

public final class AppearanceSettings {
    public static final String[] MODES={"Follow device","Light","Dark"};
    public static final String[] THEMES={"Classic","Ocean","Mint","Lavender","Rose","AMOLED Black"};
    public static final String[] ACCENTS={"Indigo","Ocean","Mint","Rose","Amber","Slate","Soft Blue"};
    public static final String[] ICONS={"Original","Ocean","Mint","Rose"};
    private static final String[] ALIASES={"top.niunaijun.blackboxa.LauncherOriginal","top.niunaijun.blackboxa.LauncherOcean","top.niunaijun.blackboxa.LauncherMint","top.niunaijun.blackboxa.LauncherRose"};
    private static final int[] BASE={0xff5b52cf,0xff176caa,0xff167664,0xffa13a69,0xff946200,0xff49637e,0xff4e687a};
    private static final int[] DARK_ACCENT={0xffaca8ff,0xff83cbfb,0xff81dbc0,0xfff5a6c8,0xfff4ce80,0xffacc9e2,0xffb6d6e0};
    private static final int[] DAY_PAPER={0xfff7f4ec,0xffeef6fa,0xffeff8f2,0xfff4f0fc,0xfffaf0f3,0xfff5f5f5};
    private static final int[] DAY_SURFACE={0xffffffff,0xfffafdff,0xfffafffb,0xfffdfbff,0xfffff9fb,0xffffffff};
    private static final int[] NIGHT_PAPER={0xff141824,0xff0c1e2b,0xff0d241d,0xff1c142b,0xff27151f,0xff000000};
    private static final int[] NIGHT_SURFACE={0xff202638,0xff152b3b,0xff173329,0xff2a203c,0xff3b2230,0xff191919};
    static final class Palette{
        final int ink,dim,paper,surface,accent,primary,pale;
        Palette(int ink,int dim,int paper,int surface,int accent,int primary,int pale){this.ink=ink;this.dim=dim;this.paper=paper;this.surface=surface;this.accent=accent;this.primary=primary;this.pale=pale;}
    }
    private static final int[][][] STYLES = {
        {
            {R.style.TnAppearance_Day_0_0, R.style.TnAppearance_Day_0_1, R.style.TnAppearance_Day_0_2, R.style.TnAppearance_Day_0_3, R.style.TnAppearance_Day_0_4, R.style.TnAppearance_Day_0_5, R.style.TnAppearance_Day_0_6},
            {R.style.TnAppearance_Day_1_0, R.style.TnAppearance_Day_1_1, R.style.TnAppearance_Day_1_2, R.style.TnAppearance_Day_1_3, R.style.TnAppearance_Day_1_4, R.style.TnAppearance_Day_1_5, R.style.TnAppearance_Day_1_6},
            {R.style.TnAppearance_Day_2_0, R.style.TnAppearance_Day_2_1, R.style.TnAppearance_Day_2_2, R.style.TnAppearance_Day_2_3, R.style.TnAppearance_Day_2_4, R.style.TnAppearance_Day_2_5, R.style.TnAppearance_Day_2_6},
            {R.style.TnAppearance_Day_3_0, R.style.TnAppearance_Day_3_1, R.style.TnAppearance_Day_3_2, R.style.TnAppearance_Day_3_3, R.style.TnAppearance_Day_3_4, R.style.TnAppearance_Day_3_5, R.style.TnAppearance_Day_3_6},
            {R.style.TnAppearance_Day_4_0, R.style.TnAppearance_Day_4_1, R.style.TnAppearance_Day_4_2, R.style.TnAppearance_Day_4_3, R.style.TnAppearance_Day_4_4, R.style.TnAppearance_Day_4_5, R.style.TnAppearance_Day_4_6},
            {R.style.TnAppearance_Day_5_0, R.style.TnAppearance_Day_5_1, R.style.TnAppearance_Day_5_2, R.style.TnAppearance_Day_5_3, R.style.TnAppearance_Day_5_4, R.style.TnAppearance_Day_5_5, R.style.TnAppearance_Day_5_6}
        },
        {
            {R.style.TnAppearance_Night_0_0, R.style.TnAppearance_Night_0_1, R.style.TnAppearance_Night_0_2, R.style.TnAppearance_Night_0_3, R.style.TnAppearance_Night_0_4, R.style.TnAppearance_Night_0_5, R.style.TnAppearance_Night_0_6},
            {R.style.TnAppearance_Night_1_0, R.style.TnAppearance_Night_1_1, R.style.TnAppearance_Night_1_2, R.style.TnAppearance_Night_1_3, R.style.TnAppearance_Night_1_4, R.style.TnAppearance_Night_1_5, R.style.TnAppearance_Night_1_6},
            {R.style.TnAppearance_Night_2_0, R.style.TnAppearance_Night_2_1, R.style.TnAppearance_Night_2_2, R.style.TnAppearance_Night_2_3, R.style.TnAppearance_Night_2_4, R.style.TnAppearance_Night_2_5, R.style.TnAppearance_Night_2_6},
            {R.style.TnAppearance_Night_3_0, R.style.TnAppearance_Night_3_1, R.style.TnAppearance_Night_3_2, R.style.TnAppearance_Night_3_3, R.style.TnAppearance_Night_3_4, R.style.TnAppearance_Night_3_5, R.style.TnAppearance_Night_3_6},
            {R.style.TnAppearance_Night_4_0, R.style.TnAppearance_Night_4_1, R.style.TnAppearance_Night_4_2, R.style.TnAppearance_Night_4_3, R.style.TnAppearance_Night_4_4, R.style.TnAppearance_Night_4_5, R.style.TnAppearance_Night_4_6},
            {R.style.TnAppearance_Night_5_0, R.style.TnAppearance_Night_5_1, R.style.TnAppearance_Night_5_2, R.style.TnAppearance_Night_5_3, R.style.TnAppearance_Night_5_4, R.style.TnAppearance_Night_5_5, R.style.TnAppearance_Night_5_6}
        }
    };
    private AppearanceSettings(){}
    public static void applyTo(Activity activity){
        activity.setTheme(STYLES[dark(activity)?1:0][theme(activity)][accent(activity)]);
    }
    public static String themeStamp(Context c){return theme(c)+":"+accent(c)+":"+dark(c);}

    static SharedPreferences prefs(Context c){return c.getSharedPreferences("appearance",Context.MODE_PRIVATE);}
    static int clamp(int n,int length){return n>=0&&n<length?n:0;}
    public static int mode(Context c){return clamp(prefs(c).getInt("mode",0),MODES.length);}
    public static int theme(Context c){return clamp(prefs(c).getInt("theme",0),THEMES.length);}
    public static void setThemePreset(Context c,int n){
        if(n<0||n>=THEMES.length)throw new IllegalArgumentException();
        SharedPreferences.Editor e=prefs(c).edit().putInt("theme",n);
        if(n==THEMES.length-1)e.putInt("mode",2);
        else e.putInt("accent",new int[]{6,1,2,0,3}[n]);
        e.apply();
    }
    public static int accent(Context c){return clamp(prefs(c).getInt("accent",ACCENTS.length-1),ACCENTS.length);}
    public static int icon(Context c){return clamp(prefs(c).getInt("icon",0),ICONS.length);}
    public static void setMode(Context c,int n){
        if(n<0||n>=MODES.length)throw new IllegalArgumentException();
        SharedPreferences.Editor e=prefs(c).edit().putInt("mode",n);
        if(n!=2&&theme(c)==THEMES.length-1)e.putInt("theme",0);
        e.apply();
    }
    public static void setAccent(Context c,int n){if(n<0||n>=ACCENTS.length)throw new IllegalArgumentException();prefs(c).edit().putInt("accent",n).apply();}
    public static boolean dark(Context c){int m=mode(c);return theme(c)==THEMES.length-1||m==2||(m==0&&(c.getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES);}
    static Palette palette(Context c){
        int i=accent(c),t=theme(c);
        return dark(c)?new Palette(0xffedf1f8,0xffb1bace,NIGHT_PAPER[t],NIGHT_SURFACE[t],DARK_ACCENT[i],BASE[i],t==0&&i==6?0xff4d5b69:blend(NIGHT_SURFACE[t],DARK_ACCENT[i],.24f))
                :new Palette(0xff18213a,0xff526078,DAY_PAPER[t],DAY_SURFACE[t],BASE[i],BASE[i],blend(DAY_SURFACE[t],BASE[i],.20f));
    }
    public static int backgroundColor(Context c){return palette(c).paper;}
    public static int cardColor(Context c){return palette(c).surface;}
    public static int navigationColor(Context c){return theme(c)==THEMES.length-1&&dark(c)?0xff1f1f1f:palette(c).paper;}
    public static int navigationSurface(Context c){return dark(c)&&theme(c)==THEMES.length-1?navigationColor(c):palette(c).surface;}
    public static int navigationIndicator(Context c){Palette p=palette(c);return blend(navigationSurface(c),p.accent,dark(c)?.30f:.22f);}
    private static int blend(int a,int b,float amount){return 0xff000000|(Math.round(((a>>16)&255)*(1-amount)+((b>>16)&255)*amount)<<16)|(Math.round(((a>>8)&255)*(1-amount)+((b>>8)&255)*amount)<<8)|Math.round((a&255)*(1-amount)+(b&255)*amount);}

    public static int textColor(Context c){return palette(c).ink;}
    public static int primaryColor(Context c){return palette(c).primary;}
    static int themeSwatch(int i,boolean dark){i=clamp(i,THEMES.length);return dark?NIGHT_PAPER[i]:DAY_PAPER[i];}
    static int themeCardSwatch(int i,boolean dark){i=clamp(i,THEMES.length);return dark?NIGHT_SURFACE[i]:DAY_SURFACE[i];}
    static int color(int i){return BASE[clamp(i,BASE.length)];}
    public static int drawable(Context c,int i){return new int[]{R.drawable.tn_logo,R.drawable.tn_logo_ocean,R.drawable.tn_logo_mint,R.drawable.tn_logo_rose}[clamp(i,ICONS.length)];}
    public static String stamp(Context c){return mode(c)+":"+theme(c)+":"+accent(c)+":"+icon(c)+":"+dark(c);}
    public static void setIcon(Context c,int n){
        if(n<0||n>=ICONS.length)throw new IllegalArgumentException();
        PackageManager pm=c.getPackageManager();
        String base=c.getPackageName();int flags=PackageManager.DONT_KILL_APP;
        if(Build.VERSION.SDK_INT>=33){
            ArrayList<PackageManager.ComponentEnabledSetting> list=new ArrayList<>();
            for(int i=0;i<ALIASES.length;i++)list.add(new PackageManager.ComponentEnabledSetting(
                    new ComponentName(base,ALIASES[i]),i==n?PackageManager.COMPONENT_ENABLED_STATE_ENABLED:PackageManager.COMPONENT_ENABLED_STATE_DISABLED,flags));
            pm.setComponentEnabledSettings(list);
        }else{
            pm.setComponentEnabledSetting(new ComponentName(base,ALIASES[n]),PackageManager.COMPONENT_ENABLED_STATE_ENABLED,flags);
            for(int i=0;i<ALIASES.length;i++)if(i!=n)pm.setComponentEnabledSetting(new ComponentName(base,ALIASES[i]),PackageManager.COMPONENT_ENABLED_STATE_DISABLED,flags);
        }
        prefs(c).edit().putInt("icon",n).apply();
    }
}
