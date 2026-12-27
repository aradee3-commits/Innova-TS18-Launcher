package com.innova.ts18.launcher;

import android.app.*;
import android.os.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class MainActivity extends Activity {
    private android.content.SharedPreferences prefs;
    private FrameLayout root;
    private float sx=1, sy=1;
    private int accent;
    private Bitmap scenePhoto, sceneTinted;
    private int sceneTintColor;
    private static final int PICK_SCENE=301;
    private TextView clock,date,track,artist,source,elapsed,total,play;
    private ImageView album;
    private SeekBar seek;
    private boolean dragging;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private MediaController controller;
    private final String[] defaultApps={"com.android.chrome","com.google.android.youtube","",""};
    private final String[] defaultLabels={"المتصفح","YouTube","الراديو","الفيديو"};
    private final String[] defaultSymbols={"◎","▶","▤","▸"};
    private final Runnable refresh=new Runnable(){public void run(){update();handler.postDelayed(this,1000);}};
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        prefs=getSharedPreferences("innova_layout",MODE_PRIVATE);
        accent=prefs.getInt("accent",0xff28ed70);
        loadScene();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        root=new FrameLayout(this);
        root.setBackgroundColor(0xff020a0b);
        setContentView(root);
        root.addOnLayoutChangeListener((v,l,t,r,bot,ol,ot,or,ob)->{
            if(r-l!=or-ol || bot-t!=ob-ot) root.post(()->build());
        });
    }
    @Override protected void onResume(){super.onResume();handler.removeCallbacks(refresh);handler.post(refresh);}
    @Override protected void onPause(){handler.removeCallbacks(refresh);super.onPause();}
    @Override protected void onDestroy(){handler.removeCallbacks(refresh);super.onDestroy();}
    private void add(FrameLayout parent,View v,int x,int y,int w,int h){
        FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(Math.max(1,Math.round(w*sx)),Math.max(1,Math.round(h*sy)));
        p.leftMargin=Math.round(x*sx);p.topMargin=Math.round(y*sy);
        parent.addView(v,p);
    }
    private GradientDrawable panel(boolean solid){
        GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{blend(0xff06191b,accent,0.13f),0xff030c0d,blend(0xff031415,accent,0.18f)});
        d.setCornerRadius(24*sy);d.setStroke(Math.max(1,Math.round(2*sy)),blend(accent,0xffffffff,0.2f));return d;
    }
    private int blend(int a,int b,float f){return Color.rgb((int)(Color.red(a)*(1-f)+Color.red(b)*f),(int)(Color.green(a)*(1-f)+Color.green(b)*f),(int)(Color.blue(a)*(1-f)+Color.blue(b)*f));}
    private FrameLayout box(int x,int y,int w,int h){FrameLayout f=new FrameLayout(this);f.setBackground(panel(true));add(root,f,x,y,w,h);return f;}
    private TextView label(FrameLayout f,String value,int x,int y,int w,int h,float size,int color,boolean bold){
        TextView v=new TextView(this);v.setText(value);v.setTextColor(color);v.setGravity(Gravity.CENTER);
        v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,size*sy);v.setMaxLines(1);v.setEllipsize(TextUtils.TruncateAt.END);
        if(bold)v.setTypeface(android.graphics.Typeface.DEFAULT,1);add(f,v,x,y,w,h);return v;
    }
    private TextView control(FrameLayout f,String title,int x,int y,int w,int h,Runnable action){
        TextView v=label(f,title,x,y,w,h,25,Color.WHITE,true);v.setBackground(panel(true));v.setOnClickListener(z->action.run());return v;
    }
    private void build(){
        if(root.getWidth()==0 || root.getHeight()==0)return;
        sx=root.getWidth()/1280f;sy=root.getHeight()/720f;root.removeAllViews();
        add(root,new Scenery(this),0,0,1280,720);
        label(root,"⌂",24,4,55,47,35,Color.WHITE,true).setOnClickListener(v->update());
        label(root,"Innova TS18",86,4,240,47,21,0xffbdd0cf,false);
        label(root,"الواجهة الرئيسية",925,4,320,47,24,Color.WHITE,true);
        FrameLayout nav=box(30,82,565,370);
        label(nav,"الملاحة  ◇",18,8,527,55,32,Color.WHITE,true);
        add(nav,new NavArt(this),20,68,525,212);
        label(nav,"اضغط لفتح تطبيق الخرائط",15,289,535,52,25,Color.WHITE,true);
        nav.setOnClickListener(v->openChoice("nav","اختيار تطبيق الملاحة","com.google.android.apps.maps"));
        nav.setOnLongClickListener(v->{pick("nav","اختيار تطبيق الملاحة",null);return true;});
        if(scenePhoto!=null){
            ImageView scene=new ImageView(this);
            scene.setScaleType(ImageView.ScaleType.FIT_XY);
            scene.setImageBitmap(themedScene());
            add(root,scene,607,66,643,147);
        }else{
            add(root,new CarArt(this),930,70,312,145);
        }
        clock=label(root,"--:--",610,85,320,90,76,Color.WHITE,true);
        clock.setShadowLayer(5*sy,0,3*sy,0xff02090b);
        date=label(root,"",610,172,320,38,22,Color.WHITE,false);
        date.setShadowLayer(4*sy,0,2*sy,0xff02090b);
        FrameLayout music=box(607,226,438,226);
        album=new ImageView(this);album.setScaleType(ImageView.ScaleType.CENTER_CROP);add(music,album,14,13,62,62);
        source=label(music,"الموسيقى ▾",82,8,338,37,27,Color.WHITE,true);
        source.setOnClickListener(v->musicChoice());
        album.setOnClickListener(v->musicChoice());
        track=label(music,"اختر منصة الموسيقى",82,42,338,31,20,Color.WHITE,false);
        artist=label(music,"",82,72,338,26,17,0xffb3cccc,false);
        track.setOnClickListener(v->musicChoice());
        elapsed=label(music,"--:--",10,105,56,31,17,Color.WHITE,false);
        total=label(music,"--:--",370,105,59,31,17,Color.WHITE,false);
        seek=new SeekBar(this);seek.setMax(1000);
        seek.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));seek.setThumbTintList(android.content.res.ColorStateList.valueOf(accent));
        add(music,seek,65,105,306,31);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int p,boolean user){}
            public void onStartTrackingTouch(SeekBar s){dragging=true;}
            public void onStopTrackingTouch(SeekBar s){dragging=false;MediaController c=current();long d=duration(c);if(c!=null&&d>0&&supports(c,PlaybackState.ACTION_SEEK_TO))c.getTransportControls().seekTo(d*s.getProgress()/1000L);else notice("المنصة لا تدعم تغيير الموضع");}
        });
        control(music,"−15",14,150,76,62,()->transport(0));
        control(music,"|◀",96,150,76,62,()->transport(1));
        play=control(music,"▶",178,145,82,67,()->transport(2));
        control(music,"▶|",266,150,76,62,()->transport(3));
        control(music,"+15",348,150,76,62,()->transport(4));
        FrameLayout phone=box(1056,226,194,226);
        label(phone,"☎",8,24,178,100,78,accent,true);
        label(phone,"الهاتف",8,126,178,50,29,Color.WHITE,true);
        label(phone,"فتح التطبيق",8,176,178,32,18,0xffb3cccc,false);
        phone.setOnClickListener(v->openChoice("phone","اختيار تطبيق الهاتف أو البلوتوث","com.android.dialer"));
        phone.setOnLongClickListener(v->{pick("phone","اختيار تطبيق الهاتف أو البلوتوث",null);return true;});
        dock(30,0,"الإعدادات","⚙",null);
        dock(233,1,"التطبيقات","▦",null);
        for(int i=0;i<4;i++)dock(436+203*i,i+2,defaultLabels[i],defaultSymbols[i],prefs.getString("slot"+i,defaultApps[i]));
        FrameLayout colors=box(150,629,980,65);
        label(colors,"لون الواجهة",8,0,190,65,24,Color.WHITE,true);
        control(colors,"◉",203,7,75,51,()->customColor());
        int[] palette={0xff28ed70,0xff168dff,0xffae47ff,0xffff3555,0xffff951c,0xffffd21f,0xff25d9e8};
        for(int i=0;i<palette.length;i++){
            int c=palette[i];TextView t=label(colors,c==accent?"✓":"",290+i*96,9,48,48,26,Color.WHITE,true);
            GradientDrawable d=new GradientDrawable();d.setShape(GradientDrawable.OVAL);d.setColor(c);d.setStroke(2,0xffe0eeee);t.setBackground(d);t.setContentDescription("تغيير لون الواجهة");t.setOnClickListener(v->setAccent(c));
        }
        update();
    }
    private void dock(int x,int index,String title,String symbol,String pkg){
        FrameLayout f=box(x,475,190,111);
        Drawable icon=appIcon(pkg);
        if(icon!=null){ImageView iv=new ImageView(this);iv.setImageDrawable(icon);add(f,iv,70,8,50,50);}
        else label(f,symbol,10,5,170,58,42,Color.WHITE,true);
        label(f,appLabel(pkg,title),4,66,182,36,21,Color.WHITE,true);
        if(index==0)f.setOnClickListener(v->settingsMenu());
        else if(index==1)f.setOnClickListener(v->pick(null,"التطبيقات المثبتة",null));
        else{
            int slot=index-2;
            f.setOnClickListener(v->{String p=prefs.getString("slot"+slot,defaultApps[slot]);if(!launch(p))pick("slot"+slot,"اختيار التطبيق المفضل",null);});
            f.setOnLongClickListener(v->{pick("slot"+slot,"استبدال التطبيق المفضل",null);return true;});
        }
    }
    private void notice(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    private void loadScene(){
        scenePhoto=null;sceneTinted=null;
        try(java.io.InputStream in=openFileInput("innova_scene.jpg")){
            scenePhoto=BitmapFactory.decodeStream(in);
        }catch(Exception ignored){}
        if(scenePhoto==null){
            try(java.io.InputStream in=getAssets().open("innova_scene.jpg")){
                scenePhoto=BitmapFactory.decodeStream(in);
            }catch(Exception ignored){}
        }
    }
    private Bitmap themedScene(){
        if(scenePhoto==null)return null;
        if(sceneTinted!=null&&sceneTintColor==accent)return sceneTinted;
        int w=scenePhoto.getWidth(),h=scenePhoto.getHeight();
        int[] px=new int[w*h];scenePhoto.getPixels(px,0,w,0,0,w,h);
        float[] theme=new float[3],hsv=new float[3];Color.colorToHSV(accent,theme);
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            boolean light=(x<w*0.18&&y<h*0.30)||(x>w*0.86&&y>h*0.65)||(x>w*0.20&&x<w*0.52&&y>h*0.85);
            if(!light)continue;
            int i=y*w+x,c=px[i],r=Color.red(c),g=Color.green(c),b=Color.blue(c);
            if(g>95&&g>r*1.55f&&g>b*1.3f){
                Color.colorToHSV(c,hsv);hsv[0]=theme[0];hsv[1]*=theme[1];px[i]=Color.HSVToColor(hsv);
            }
        }
        sceneTinted=Bitmap.createBitmap(px,w,h,Bitmap.Config.ARGB_8888);sceneTintColor=accent;
        return sceneTinted;
    }
    private void chooseScene(){
        try{
            Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("image/*");i.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(i,PICK_SCENE);
        }catch(Exception e){notice("اختيار الصور غير متاح");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=PICK_SCENE||result!=RESULT_OK||data==null||data.getData()==null)return;
        try{
            BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;
            try(java.io.InputStream in=getContentResolver().openInputStream(data.getData())){BitmapFactory.decodeStream(in,null,bounds);}
            if(bounds.outWidth<=0||bounds.outHeight<=0)throw new java.io.IOException("Invalid image");
            BitmapFactory.Options o=new BitmapFactory.Options();o.inSampleSize=1;
            while(Math.max(bounds.outWidth,bounds.outHeight)/o.inSampleSize>1600)o.inSampleSize*=2;
            Bitmap image;
            try(java.io.InputStream in=getContentResolver().openInputStream(data.getData())){image=BitmapFactory.decodeStream(in,null,o);}
            if(image==null)throw new java.io.IOException("Invalid image");
            float ratio=643f/147f;
            int w=image.getWidth(),h=image.getHeight();
            if(w/(float)h>ratio){int nw=Math.max(1,Math.round(h*ratio));image=Bitmap.createBitmap(image,(w-nw)/2,0,nw,h);}
            else {int nh=Math.max(1,Math.round(w/ratio));image=Bitmap.createBitmap(image,0,(h-nh)/2,w,nh);}
            try(java.io.OutputStream out=openFileOutput("innova_scene.jpg",MODE_PRIVATE)){if(!image.compress(Bitmap.CompressFormat.JPEG,94,out))throw new java.io.IOException("Save failed");}
            loadScene();build();notice("تم حفظ الخلفية");
        }catch(Exception e){notice("تعذر تحميل الصورة");}
    }
    private void setAccent(int c){accent=c;prefs.edit().putInt("accent",c).apply();build();}
    private void customColor(){
        LinearLayout ll=new LinearLayout(this);ll.setOrientation(1);ll.setPadding(24,20,24,20);
        TextView preview=new TextView(this);preview.setText("معاينة اللون");preview.setGravity(Gravity.CENTER);preview.setTextColor(Color.WHITE);ll.addView(preview,new LinearLayout.LayoutParams(-1,70));
        int[] rgb={Color.red(accent),Color.green(accent),Color.blue(accent)};preview.setBackgroundColor(accent);
        for(int i=0;i<3;i++){final int k=i;TextView name=new TextView(this);name.setText(new String[]{"أحمر","أخضر","أزرق"}[i]);ll.addView(name);SeekBar s=new SeekBar(this);s.setMax(255);s.setProgress(rgb[i]);ll.addView(s);s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar s,int p,boolean u){rgb[k]=p;preview.setBackgroundColor(Color.rgb(rgb[0],rgb[1],rgb[2]));}public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}});}
        new AlertDialog.Builder(this).setTitle("اختيار لون مخصص").setView(ll).setPositiveButton("حفظ",(d,w)->setAccent(Color.rgb(rgb[0],rgb[1],rgb[2]))).setNegativeButton("إلغاء",null).show();
    }
    private Drawable appIcon(String pkg){if(pkg==null||pkg.isEmpty())return null;try{return getPackageManager().getApplicationIcon(pkg);}catch(Exception e){return null;}}
    private String appLabel(String pkg,String fallback){if(pkg==null||pkg.isEmpty())return fallback;try{return getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg,0)).toString();}catch(Exception e){return fallback;}}
    private boolean launch(String pkg){if(pkg==null||pkg.isEmpty())return false;try{Intent i=getPackageManager().getLaunchIntentForPackage(pkg);if(i==null)return false;startActivity(i);return true;}catch(Exception e){return false;}}
    private void openChoice(String key,String title,String fallback){if(!launch(prefs.getString(key,fallback)))pick(key,title,null);}
    private static final String[] MUSIC={"com.spotify.music","com.google.android.apps.youtube.music","com.anghami","com.apple.android.music","com.soundcloud.android","deezer.android.app","com.amazon.mp3","org.videolan.vlc"};
    private void musicChoice(){pick("music","اختيار منصة الموسيقى",MUSIC);}
    private void pick(String key,String title,String[] filter){
        Intent i=new Intent(Intent.ACTION_MAIN);i.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> all=getPackageManager().queryIntentActivities(i,0);TreeMap<String,String> map=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for(ResolveInfo a:all){String p=a.activityInfo.packageName;if(p.equals(getPackageName()))continue;if(filter!=null&&!Arrays.asList(filter).contains(p))continue;map.put(a.loadLabel(getPackageManager())+"  ·  "+p,p);}
        if(filter!=null){map.put("اختيار من جميع التطبيقات…","@all");map.put("السماح بالتحكم بالموسيقى…","@access");map.put("أي جلسة وسائط نشطة","@auto");}
        String[] names=map.keySet().toArray(new String[0]);
        if(names.length==0){notice("لا توجد تطبيقات متاحة");return;}
        new AlertDialog.Builder(this).setTitle(title).setItems(names,(d,w)->{
            String p=map.get(names[w]);
            if("@all".equals(p)){pick(key,title,null);return;}
            if("@access".equals(p)){openSettings(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);return;}
            if("@auto".equals(p)){prefs.edit().remove("music").apply();update();return;}
            if(key!=null){prefs.edit().putString(key,p).apply();build();}
            if(key==null||!key.startsWith("slot")){if(!launch(p))notice("تعذر فتح التطبيق");}
        }).setNegativeButton("إلغاء",null).show();
    }
    private void openSettings(String action){try{startActivity(new Intent(action));}catch(Exception e){notice("الخيار غير متاح على هذا النظام");}}
    private void settingsMenu(){String[] options={"إعدادات أندرويد","تغيير الواجهة الافتراضية","إذن التحكم بالموسيقى (الوصول للإشعارات)","اختيار تطبيق الملاحة","اختيار تطبيق الهاتف","ترتيب التطبيقات المفضلة","اختيار لون مخصص","اختيار صورة الخلفية","استعادة الخلفية الأصلية"};
        new AlertDialog.Builder(this).setTitle("الإعدادات").setItems(options,(d,w)->{switch(w){case 0:openSettings(Settings.ACTION_SETTINGS);break;case 1:openSettings(Settings.ACTION_HOME_SETTINGS);break;case 2:openSettings(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);break;case 3:pick("nav","اختيار الملاحة",null);break;case 4:pick("phone","اختيار الهاتف",null);break;case 5:reorder();break;case 6:customColor();break;case 7:chooseScene();break;case 8:deleteFile("innova_scene.jpg");loadScene();build();break;}}).setNegativeButton("إغلاق",null).show();}
    private void reorder(){String[] n=new String[4];for(int i=0;i<4;i++)n[i]=appLabel(prefs.getString("slot"+i,defaultApps[i]),defaultLabels[i]);new AlertDialog.Builder(this).setTitle("اختر الخانة الأولى").setItems(n,(d,a)->new AlertDialog.Builder(this).setTitle("تبديلها مع").setItems(n,(d2,b)->{String p=prefs.getString("slot"+a,defaultApps[a]),q=prefs.getString("slot"+b,defaultApps[b]);prefs.edit().putString("slot"+a,q).putString("slot"+b,p).apply();build();}).show()).show();}
    private MediaController current(){
        String selected=prefs.getString("music","");
        try{
            MediaSessionManager mgr=(MediaSessionManager)getSystemService(MEDIA_SESSION_SERVICE);
            List<MediaController> list=mgr.getActiveSessions(new ComponentName(this,MediaAccess.class));
            if(!selected.isEmpty()){for(MediaController c:list)if(selected.equals(c.getPackageName()))return c;return null;}
            for(MediaController c:list)if(c.getPlaybackState()!=null&&c.getPlaybackState().getState()==PlaybackState.STATE_PLAYING)return c;
            return list.isEmpty()?null:list.get(0);
        }catch(Exception e){return null;}
    }
    private long duration(MediaController c){MediaMetadata m=c==null?null:c.getMetadata();return m==null?0:Math.max(0,m.getLong(MediaMetadata.METADATA_KEY_DURATION));}
    private boolean supports(MediaController c,long a){return c!=null&&c.getPlaybackState()!=null&&(c.getPlaybackState().getActions()&a)!=0;}
    private long position(MediaController c){PlaybackState p=c==null?null:c.getPlaybackState();if(p==null)return 0;long pos=p.getPosition();if(p.getState()==PlaybackState.STATE_PLAYING&&p.getLastPositionUpdateTime()>0)pos+=(long)((SystemClock.elapsedRealtime()-p.getLastPositionUpdateTime())*p.getPlaybackSpeed());long d=duration(c);return Math.max(0,d>0?Math.min(d,pos):pos);}
    private String fmt(long ms){long s=ms/1000;return String.format(Locale.US,"%02d:%02d",s/60,s%60);}
    private String metadata(MediaMetadata m,String key,String fallback){String s=m==null?null:m.getString(key);return TextUtils.isEmpty(s)?fallback:s;}
    private void update(){
        if(clock==null)return;
        Date now=new Date();clock.setText(new SimpleDateFormat("HH:mm",Locale.US).format(now));date.setText(new SimpleDateFormat("EEEE، d MMMM",new Locale("ar")).format(now));
        controller=current();MediaMetadata m=controller==null?null:controller.getMetadata();PlaybackState p=controller==null?null:controller.getPlaybackState();
        String selected=prefs.getString("music","");
        source.setText(appLabel(controller!=null?controller.getPackageName():selected,"الموسيقى")+" ▾");
        track.setText(metadata(m,MediaMetadata.METADATA_KEY_TITLE,"اختر منصة أو شغّل مقطعاً"));
        artist.setText(metadata(m,MediaMetadata.METADATA_KEY_ARTIST,controller==null?"لا توجد جلسة وسائط متاحة":""));
        Bitmap b=m==null?null:m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);if(b==null&&m!=null)b=m.getBitmap(MediaMetadata.METADATA_KEY_ART);
        if(b!=null)album.setImageBitmap(b);else{Drawable d=appIcon(controller!=null?controller.getPackageName():selected);if(d==null)d=getDrawable(com.innova.ts18.launcher.R.drawable.launcher_icon);album.setImageDrawable(d);}
        long dur=duration(controller),pos=position(controller);
        elapsed.setText(controller==null?"--:--":fmt(pos));total.setText(dur==0?"--:--":fmt(dur));
        seek.setEnabled(dur>0&&supports(controller,PlaybackState.ACTION_SEEK_TO));
        if(!dragging)seek.setProgress(dur>0?(int)Math.min(1000,pos*1000/dur):0);
        play.setText(p!=null&&p.getState()==PlaybackState.STATE_PLAYING?"Ⅱ":"▶");
    }
    private void transport(int a){
        MediaController c=current();if(c==null){notice("افتح منصة الموسيقى واسمح بالوصول للإشعارات");return;}
        MediaController.TransportControls t=c.getTransportControls();
        try{switch(a){
        case 0:case 4:if(supports(c,PlaybackState.ACTION_SEEK_TO)){long d=duration(c);long pos=Math.max(0,position(c)+(a==0?-15000:15000));t.seekTo(d>0?Math.min(d,pos):pos);}else notice("التقديم والتأخير غير مدعومين");break;
        case 1:if(supports(c,PlaybackState.ACTION_SKIP_TO_PREVIOUS))t.skipToPrevious();else notice("السابق غير مدعوم");break;
        case 2:if(c.getPlaybackState()!=null&&c.getPlaybackState().getState()==PlaybackState.STATE_PLAYING)t.pause();else t.play();break;
        case 3:if(supports(c,PlaybackState.ACTION_SKIP_TO_NEXT))t.skipToNext();else notice("التالي غير مدعوم");break;
        }}catch(Exception e){notice("تعذر التحكم بالمنصة");}
    }
    private class Scenery extends View {
        Paint p=new Paint(3);Scenery(Context c){super(c);}
        protected void onDraw(Canvas c){c.save();c.scale(getWidth()/1280f,getHeight()/720f);p.setShader(new LinearGradient(0,0,0,240,new int[]{0xff051115,0xff19333c,0xff0a1518},null,Shader.TileMode.CLAMP));c.drawRect(0,0,1280,240,p);p.setShader(null);
        Path m=new Path();m.moveTo(0,176);m.lineTo(175,87);m.lineTo(350,147);m.lineTo(620,53);m.lineTo(760,128);m.lineTo(920,91);m.lineTo(1280,170);m.lineTo(1280,240);m.lineTo(0,240);m.close();p.setColor(0xff0d242b);c.drawPath(m,p);
        p.setStyle(Paint.Style.STROKE);p.setColor(accent);p.setStrokeWidth(3);p.setShadowLayer(12,0,0,accent);Path line=new Path();line.moveTo(0,78);line.cubicTo(300,12,510,87,720,65);line.cubicTo(940,40,1140,90,1280,52);c.drawPath(line,p);line.reset();line.moveTo(0,595);line.cubicTo(320,650,920,590,1280,603);c.drawPath(line,p);p.clearShadowLayer();p.setStyle(Paint.Style.FILL);c.restore();}
    }
    private class NavArt extends View{
        Paint p=new Paint(3);NavArt(Context c){super(c);}
        protected void onDraw(Canvas c){c.save();c.scale(getWidth()/525f,getHeight()/212f);p.setColor(0xff16323a);p.setStrokeWidth(2);for(int i=0;i<6;i++)c.drawLine(0,i*39,525,i*39,p);for(int i=-6;i<9;i++)c.drawLine(262+i*55,0,262+i*110,212,p);
        p.setColor(0xff2c6472);p.setStyle(Paint.Style.FILL);Path a=new Path();a.moveTo(262,32);a.lineTo(310,162);a.lineTo(262,137);a.lineTo(214,162);a.close();c.drawPath(a,p);p.setStyle(Paint.Style.STROKE);p.setColor(accent);p.setStrokeWidth(4);c.drawPath(a,p);p.setStyle(Paint.Style.FILL);c.restore();}
    }
    private class CarArt extends View{
        Paint p=new Paint(3);CarArt(Context c){super(c);}
        protected void onDraw(Canvas c){c.save();c.scale(getWidth()/312f,getHeight()/145f);p.setColor(0xff071113);c.drawOval(18,107,299,140,p);
        Path body=new Path();body.moveTo(12,89);body.quadTo(17,69,52,65);body.lineTo(95,22);body.quadTo(105,14,122,14);body.lineTo(227,16);body.quadTo(254,21,269,53);body.lineTo(296,74);body.lineTo(300,111);body.lineTo(14,111);body.close();
        p.setShader(new LinearGradient(0,15,0,114,new int[]{0xfff1f3f5,0xffb0bbc4,0xff53616a},null,Shader.TileMode.CLAMP));c.drawPath(body,p);p.setShader(null);
        p.setColor(0xff16303a);Path window=new Path();window.moveTo(65,64);window.lineTo(104,27);window.lineTo(141,27);window.lineTo(139,64);window.close();c.drawPath(window,p);c.drawRoundRect(150,27,209,65,4,4,p);Path back=new Path();back.moveTo(219,27);back.lineTo(243,31);back.lineTo(263,64);back.lineTo(219,64);back.close();c.drawPath(back,p);
        p.setColor(0xff20282b);c.drawRoundRect(14,84,51,103,4,4,p);p.setColor(0xffd8f6ff);c.drawRoundRect(17,73,57,83,4,4,p);
        for(int x:new int[]{69,246}){p.setColor(0xff070a0d);c.drawCircle(x,110,23,p);p.setColor(0xffa7b4bc);c.drawCircle(x,110,15,p);p.setColor(0xff46545e);c.drawCircle(x,110,8,p);}
        c.restore();}
    }
}
