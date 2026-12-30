package top.niunaijun.blackboxa.appearance;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.util.ArrayList;
import java.util.List;

/** Stable, compact appearance screen. Selecting an option only recolors the existing views. */
public final class AppearanceActivity extends Activity {
    private static final int MODE=0,THEME=1,ACCENT=2,ICON=3;
    private AppearanceSettings.Palette palette;
    private ScrollView scroll;
    private LinearLayout page,preview;
    private TextView previewTitle,previewSubtitle,title;
    private ImageView previewIcon;
    private Button back;
    private final List<TextView> headings=new ArrayList<>();
    private final List<Choice> choices=new ArrayList<>();
    private static final class Choice{
        int kind,index;LinearLayout card;TextView label,mark,glyph;View swatch,swatch2;ImageView icon;
    }
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    TextView text(String s,int size,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    GradientDrawable shape(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    void add(LinearLayout l,View v,int bottom){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(bottom);l.addView(v,p);}
    @Override public void onCreate(Bundle state){
        setTheme(AppearanceSettings.dark(this)?android.R.style.Theme_Material_NoActionBar:android.R.style.Theme_Material_Light_NoActionBar);
        super.onCreate(state);build();
        if(state!=null){int y=state.getInt("appearanceScroll",0);scroll.post(()->scroll.scrollTo(0,y));}
    }
    @Override protected void onSaveInstanceState(Bundle out){out.putInt("appearanceScroll",scroll==null?0:scroll.getScrollY());super.onSaveInstanceState(out);}
    private void build(){
        scroll=new ScrollView(this);scroll.setTag("appearance-scroll");scroll.setFillViewport(true);
        page=col();page.setPadding(dp(16),dp(16),dp(16),dp(20));scroll.addView(page);
        LinearLayout top=row();back=new Button(this);back.setText("‹");back.setContentDescription("Back");back.setOnClickListener(v->finish());top.addView(back,new LinearLayout.LayoutParams(dp(48),dp(48)));
        title=text("Appearance",23,true);title.setPadding(dp(12),0,0,0);top.addView(title);add(page,top,12);
        preview=row();preview.setPadding(dp(12),dp(12),dp(12),dp(12));
        previewIcon=new ImageView(this);previewIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);previewIcon.setBackground(shape(0xfff7f4ec,12));previewIcon.setClipToOutline(true);preview.addView(previewIcon,new LinearLayout.LayoutParams(dp(52),dp(52)));
        LinearLayout copy=col();copy.setPadding(dp(12),0,0,0);previewTitle=text("TwinNest",16,true);previewSubtitle=text("",12,false);copy.addView(previewTitle);copy.addView(previewSubtitle);preview.addView(copy,new LinearLayout.LayoutParams(0,-2,1));add(page,preview,12);
        int width=getResources().getConfiguration().screenWidthDp;
        section("Display mode");grid(MODE,AppearanceSettings.MODES,3,76);
        section("Themes");grid(THEME,AppearanceSettings.THEMES,width>=360?3:2,92);
        section("Accent color");grid(ACCENT,AppearanceSettings.ACCENTS,width>=400?4:3,82);
        section("App icon");grid(ICON,AppearanceSettings.ICONS,width>=400?4:2,100);
        setContentView(scroll);refresh();
    }
    void section(String s){TextView t=text(s,15,true);t.setPadding(0,dp(8),0,0);headings.add(t);add(page,t,7);}
    void grid(int kind,String[] names,int columns,int height){
        for(int n=0;n<names.length;n+=columns){
            LinearLayout r=row();r.setGravity(Gravity.TOP);
            for(int j=0;j<columns;j++){
                int idx=n+j;View tile=idx<names.length?choice(kind,idx,names[idx]):new View(this);
                LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);tile.setMinimumHeight(dp(height));p.setMarginEnd(dp(j==columns-1?0:7));r.addView(tile,p);
            }add(page,r,7);
        }
    }
    View choice(int kind,int idx,String name){
        Choice x=new Choice();x.kind=kind;x.index=idx;x.card=col();x.card.setGravity(Gravity.CENTER);x.card.setFocusable(true);x.card.setPadding(dp(4),dp(4),dp(4),dp(4));x.card.setTag("appearance:"+kind+":"+idx);
        if(kind==MODE){x.glyph=text(new String[]{"◐","☀","☾"}[idx],19,true);x.glyph.setGravity(Gravity.CENTER);x.card.addView(x.glyph,new LinearLayout.LayoutParams(-1,-2));}
        else if(kind==THEME){
            LinearLayout sample=row();x.swatch=new View(this);x.swatch2=new View(this);sample.addView(x.swatch,new LinearLayout.LayoutParams(dp(26),dp(26)));sample.addView(x.swatch2,new LinearLayout.LayoutParams(dp(26),dp(26)));x.card.addView(sample);
        }else if(kind==ACCENT){x.swatch=new View(this);x.card.addView(x.swatch,new LinearLayout.LayoutParams(dp(28),dp(28)));}
        else if(kind==ICON){x.icon=new ImageView(this);x.icon.setImageResource(AppearanceSettings.drawable(this,idx));x.icon.setBackground(shape(0xfff7f4ec,10));x.icon.setClipToOutline(true);x.card.addView(x.icon,new LinearLayout.LayoutParams(dp(43),dp(43)));}
        x.label=text(name,12,true);x.label.setGravity(Gravity.CENTER);x.label.setMaxLines(2);x.card.addView(x.label,new LinearLayout.LayoutParams(-1,-2));
        x.mark=text("✓",11,true);x.mark.setGravity(Gravity.CENTER);x.card.addView(x.mark,new LinearLayout.LayoutParams(-1,-2));
        x.card.setOnClickListener(v->choose(x));choices.add(x);return x.card;
    }
    int selected(int kind){switch(kind){case MODE:return AppearanceSettings.mode(this);case THEME:return AppearanceSettings.theme(this);case ACCENT:return AppearanceSettings.accent(this);default:return AppearanceSettings.icon(this);}}
    void choose(Choice x){
        if(x.index==selected(x.kind))return;
        switch(x.kind){
            case MODE:AppearanceSettings.setMode(this,x.index);break;
            case THEME:AppearanceSettings.setThemePreset(this,x.index);break;
            case ACCENT:AppearanceSettings.setAccent(this,x.index);break;
            default:
                try{AppearanceSettings.setIcon(this,x.index);Toast.makeText(this,"Icon updated. Launcher refresh may take a moment.",Toast.LENGTH_SHORT).show();}
                catch(RuntimeException ex){Toast.makeText(this,"Icon change failed on this launcher",Toast.LENGTH_SHORT).show();}
        }
        refresh();
    }
    void refresh(){
        palette=AppearanceSettings.palette(this);boolean dark=AppearanceSettings.dark(this);
        getWindow().setStatusBarColor(palette.paper);getWindow().setNavigationBarColor(AppearanceSettings.navigationColor(this));getWindow().getDecorView().setSystemUiVisibility(dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | (android.os.Build.VERSION.SDK_INT>=26?View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR:0));
        scroll.setBackgroundColor(palette.paper);back.setTextColor(palette.accent);back.setBackground(shape(palette.pale,14));title.setTextColor(palette.ink);
        preview.setBackground(shape(palette.surface,18));previewIcon.setImageResource(AppearanceSettings.drawable(this,AppearanceSettings.icon(this)));
        previewTitle.setTextColor(palette.ink);previewSubtitle.setTextColor(palette.dim);
        previewSubtitle.setText(AppearanceSettings.THEMES[AppearanceSettings.theme(this)]+" · "+AppearanceSettings.MODES[AppearanceSettings.mode(this)]+"\n"+AppearanceSettings.ACCENTS[AppearanceSettings.accent(this)]);
        for(TextView heading:headings)heading.setTextColor(palette.ink);
        for(Choice x:choices){
            boolean on=selected(x.kind)==x.index;
            GradientDrawable card=shape(on?palette.pale:palette.surface,15);if(on)card.setStroke(dp(1),palette.accent);x.card.setBackground(card);
            x.card.setSelected(on);x.label.setTextColor(palette.ink);x.mark.setTextColor(palette.accent);x.mark.setVisibility(on?View.VISIBLE:View.INVISIBLE);
            if(x.glyph!=null)x.glyph.setTextColor(on?palette.accent:palette.dim);
            if(x.kind==THEME){
                boolean swatchDark=dark||x.index==AppearanceSettings.THEMES.length-1;
                GradientDrawable left=shape(AppearanceSettings.themeSwatch(x.index,swatchDark),8);left.setStroke(dp(1),palette.dim);x.swatch.setBackground(left);
                GradientDrawable right=shape(AppearanceSettings.themeCardSwatch(x.index,swatchDark),8);right.setStroke(dp(1),palette.dim);x.swatch2.setBackground(right);
            }else if(x.kind==ACCENT){GradientDrawable s=shape(AppearanceSettings.color(x.index),20);s.setStroke(dp(1),palette.dim);x.swatch.setBackground(s);}
            x.card.setContentDescription(x.label.getText()+(on?", selected":", not selected"));
        }
    }
}
