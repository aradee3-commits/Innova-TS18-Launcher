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
import org.osmdroid.config.Configuration;
import org.osmdroid.views.MapView;
import org.osmdroid.tileprovider.tilesource.XYTileSource;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay;
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider;

public class MainActivity extends Activity {
    private android.content.SharedPreferences prefs;
    private FrameLayout root;
    private float sx=1, sy=1;
    private int accent;
    private Bitmap scenePhoto, carPhoto, skinOriginal, skinTinted;
    private int skinTintAccent;
    private boolean skinReady;
    private static final int PICK_SCENE=301, PICK_CAR=302, MAP_PERMISSION=303, IMAGE_PERMISSION=304;
    private int pendingImageRequest=PICK_CAR;
    private MapView mapView;
    private MyLocationNewOverlay locationOverlay;
    private GeoPoint mapCenter=new GeoPoint(24.0,45.0);
    private double mapZoom=5.0, preferredMapZoom=17.0;
    private boolean headingUp=true, firstMapFix=false, mapZoomPending=false;
    private float mapHeading=0f;
    private long lastHeadingFix=0L;
    private final Runnable saveMapZoomTask=()->{
        if(mapView!=null&&firstMapFix&&!mapZoomPending){
            double z=mapView.getZoomLevelDouble();
            if(z>=3&&z<=19){preferredMapZoom=z;prefs.edit().putFloat("mapPreferredZoom",(float)z).apply();}
        }
    };
    private boolean resumed;
    private boolean followLocation;
    private TextView mapStatus;
    private TextView clock,date,track,artist,source,elapsed,total,play;
    private ImageView album;
    private SeekBar seek;
    private boolean dragging;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private MediaController controller;
    private long lastSnapshotWrite=0, restoreUntil=0, lastSnapshotPosition=-1;
    private boolean restorePending=false;
    private String lastSnapshotIdentity="";
    private int lastSnapshotState=-1;
    private final String[] defaultApps={"com.android.chrome","com.google.android.youtube"};
    private final String[] defaultLabels={"المتصفح","YouTube"};
    private final String[] defaultSymbols={"◎","▶"};
    private final Runnable refresh=new Runnable(){public void run(){update();handler.postDelayed(this,1000);}};
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        if(b!=null)pendingImageRequest=b.getInt("pendingImageRequest",PICK_CAR);
        prefs=getSharedPreferences("innova_layout",MODE_PRIVATE);
        // Switch the navigation shortcut to Google Maps on the first launch of v0.6.2.
        // Later choices made in Settings remain persistent.
        if(!prefs.getBoolean("navDefaultGoogleV062",false)){
            prefs.edit().putString("nav","com.google.android.apps.maps").putBoolean("navDefaultGoogleV062",true).apply();
        }
        accent=prefs.getInt("accent",0xff28ed70);
        restorePending=prefs.getBoolean("resumeAudio",false)&&prefs.getBoolean("lastMediaPlaying",false);
        restoreUntil=SystemClock.elapsedRealtime()+60000;
        loadScene();
        loadSkin();
        followLocation=prefs.getBoolean("mapFollow",hasLocation());
        headingUp=prefs.getBoolean("mapHeadingUp",true);
        preferredMapZoom=Math.max(3,Math.min(19,prefs.getFloat("mapPreferredZoom",17f)));
        recordLaunch("onCreate",getIntent());
        setupMapConfig();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        root=new FrameLayout(this);
        root.setBackgroundColor(0xff020a0b);
        setContentView(root);
        root.addOnLayoutChangeListener((v,l,t,r,bot,ol,ot,or,ob)->{
            if(r-l!=or-ol || bot-t!=ob-ot) root.post(()->build());
        });
    }
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);recordLaunch("onNewIntent",intent);}
    @Override protected void onResume(){super.onResume();resumed=true;if(mapView!=null){mapView.onResume();if(followLocation&&hasLocation())startLocation();}handler.removeCallbacks(refresh);handler.post(refresh);}
    @Override protected void onPause(){saveMediaSnapshot(current(),true);handler.removeCallbacks(saveMapZoomTask);saveMapZoomTask.run();resumed=false;if(locationOverlay!=null)locationOverlay.disableMyLocation();if(mapView!=null)mapView.onPause();handler.removeCallbacks(refresh);super.onPause();}
    @Override protected void onDestroy(){handler.removeCallbacks(refresh);releaseMap();super.onDestroy();}
    private void add(FrameLayout parent,View v,int x,int y,int w,int h){
        FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(Math.max(1,Math.round(w*sx)),Math.max(1,Math.round(h*sy)));
        p.leftMargin=Math.round(x*sx);p.topMargin=Math.round(y*sy);
        parent.addView(v,p);
    }
    private Drawable panel(boolean solid){return new NeonPanel(accent,sy);}
    private static class NeonPanel extends Drawable{
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.DITHER_FLAG);
        final int a;final float u;
        NeonPanel(int color,float unit){a=color|0xff000000;u=unit;}
        private int alpha(int n){return (a&0xffffff)|(n<<24);}
        private int mix(int other,float t){return Color.rgb((int)(Color.red(a)*(1-t)+Color.red(other)*t),(int)(Color.green(a)*(1-t)+Color.green(other)*t),(int)(Color.blue(a)*(1-t)+Color.blue(other)*t));}
        private void shader(Shader shader,Paint.Style style,float width){
            p.setShader(null);p.setColor(Color.WHITE);p.setAlpha(255);p.setStyle(style);p.setStrokeWidth(width);p.setShader(shader);
        }
        private void flat(int color,Paint.Style style,float width){p.setShader(null);p.setColor(color);p.setStyle(style);p.setStrokeWidth(width);}
        public void draw(Canvas c){
            Rect bounds=getBounds();float w=bounds.width(),h=bounds.height();if(w<8||h<8)return;
            c.save();c.translate(bounds.left,bounds.top);
            float unit=Math.max(.5f,Math.min(u,Math.min(w,h)/28f));
            float inset=8*unit,r=Math.min(31*unit,Math.min(w,h)*.32f);
            RectF b=new RectF(inset,inset,w-inset,h-inset);
            if(b.width()<=0||b.height()<=0){c.restore();return;}
            // Reset paint opacity before every gradient. Glow opacity must never leak into the panel fill.
            for(int k=10;k>=1;k--){
                flat(alpha(8+(10-k)*4),Paint.Style.STROKE,k*1.8f*unit);
                c.drawRoundRect(b,r,r,p);
            }
            flat(0xff020907,Paint.Style.FILL,0);c.drawRoundRect(b,r,r,p);
            shader(new LinearGradient(0,b.top,0,b.bottom,new int[]{mix(0xff071512,.84f),mix(0xff020b08,.96f),0xff010906,mix(0xff05130b,.86f)},new float[]{0,.27f,.72f,1},Shader.TileMode.CLAMP),Paint.Style.FILL,0);
            c.drawRoundRect(b,r,r,p);
            Path clip=new Path();clip.addRoundRect(b,r,r,Path.Direction.CW);c.save();c.clipPath(clip);
            // Convex glass highlight fading from upper left.
            Path gloss=new Path();gloss.moveTo(b.left,b.top);gloss.lineTo(w*.86f,b.top);
            gloss.cubicTo(w*.46f,h*.10f,w*.20f,h*.30f,b.left,h*.58f);gloss.close();
            shader(new LinearGradient(0,0,w*.68f,h*.57f,new int[]{0xafffffff,0x38e5fff1,0x00ffffff},new float[]{0,.28f,1},Shader.TileMode.CLAMP),Paint.Style.FILL,0);
            c.drawPath(gloss,p);
            // Two luminous ribbons sweep up along the lower right corner.
            Path ribbon=new Path();ribbon.moveTo(b.left,h*.72f);ribbon.cubicTo(w*.27f,h*1.04f,w*.71f,h*.94f,b.right,h*.48f);
            ribbon.lineTo(b.right,b.bottom);ribbon.lineTo(b.left,b.bottom);ribbon.close();
            shader(new LinearGradient(0,h*.65f,w,h,new int[]{alpha(15),alpha(45),alpha(190)},new float[]{0,.48f,1},Shader.TileMode.CLAMP),Paint.Style.FILL,0);c.drawPath(ribbon,p);
            Path sweep=new Path();sweep.moveTo(b.left,h*.73f);sweep.cubicTo(w*.27f,h*1.04f,w*.71f,h*.94f,b.right,h*.48f);
            shader(new LinearGradient(0,0,w,h,new int[]{alpha(25),alpha(100),mix(Color.WHITE,.35f)},null,Shader.TileMode.CLAMP),Paint.Style.STROKE,2.5f*unit);c.drawPath(sweep,p);
            Path sweep2=new Path();sweep2.moveTo(b.left,h*.81f);sweep2.cubicTo(w*.29f,h*1.05f,w*.76f,h*.97f,b.right,h*.60f);
            flat(alpha(130),Paint.Style.STROKE,1.3f*unit);c.drawPath(sweep2,p);
            // Bright spot below the glass, keeping the middle dark for text.
            shader(new RadialGradient(w*.90f,h*.98f,Math.max(1,h*.45f),new int[]{alpha(150),alpha(50),alpha(0)},null,Shader.TileMode.CLAMP),Paint.Style.FILL,0);c.drawRect(b,p);
            c.restore();
            flat(alpha(210),Paint.Style.STROKE,3.5f*unit);c.drawRoundRect(b,r,r,p);
            RectF inner=new RectF(b);inner.inset(3.2f*unit,3.2f*unit);
            if(inner.width()>0&&inner.height()>0){
                shader(new LinearGradient(0,0,w,h,new int[]{0xfff1fff7,mix(Color.WHITE,.45f),alpha(100),mix(Color.WHITE,.18f),0xffecfff3},new float[]{0,.17f,.52f,.84f,1},Shader.TileMode.CLAMP),Paint.Style.STROKE,1.55f*unit);
                c.drawRoundRect(inner,Math.max(1,r-3*unit),Math.max(1,r-3*unit),p);
            }
            // Concentrated neon highlights on the rim rather than one flat line.
            for(int side=0;side<2;side++){
                float cx=side==0?w*.20f:w*.80f,cy=side==0?b.top:b.bottom;
                float rr=Math.max(1,Math.min(w*.30f,h*.37f));
                shader(new RadialGradient(cx,cy,rr,new int[]{0xfaffffff,alpha(245),alpha(0)},new float[]{0,.22f,1},Shader.TileMode.CLAMP),Paint.Style.STROKE,3.3f*unit);
                c.drawRoundRect(b,r,r,p);
            }
            p.setShader(null);p.setAlpha(255);c.restore();
        }
        public void setAlpha(int a){}public void setColorFilter(ColorFilter f){}public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
    private Drawable playRing(){
        return new Drawable(){
            final Paint p=new Paint(3);
            public void draw(Canvas c){
                Rect b=getBounds();float cx=b.exactCenterX(),cy=b.exactCenterY(),r=Math.min(b.width(),b.height())*.39f;
                p.setShader(null);p.setStyle(Paint.Style.STROKE);
                for(int i=7;i>=1;i--){p.setStrokeWidth(i*2*sy);p.setColor((accent&0xffffff)|((12+(7-i)*6)<<24));c.drawCircle(cx,cy,r,p);}
                p.setStyle(Paint.Style.FILL);p.setColor(Color.WHITE);p.setShader(new RadialGradient(cx,cy,Math.max(1,r),new int[]{0xff16332a,0xff020b08},null,Shader.TileMode.CLAMP));c.drawCircle(cx,cy,r,p);
                p.setShader(null);p.setColor(accent);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3*sy);c.drawCircle(cx,cy,r,p);
                p.setColor(0xffedfff6);p.setStrokeWidth(1.1f*sy);c.drawCircle(cx,cy,r-3*sy,p);p.setStyle(Paint.Style.FILL);
            }
            public void setAlpha(int a){}public void setColorFilter(ColorFilter f){}public int getOpacity(){return PixelFormat.TRANSLUCENT;}
        };
    }
    private TextView musicButton(FrameLayout f,String title,int x,int y,int w,int h,Runnable action){
        TextView v=label(f,title,x,y,w,h,32,Color.WHITE,true);v.setOnClickListener(z->action.run());return v;
    }
    private int blend(int a,int b,float f){return Color.rgb((int)(Color.red(a)*(1-f)+Color.red(b)*f),(int)(Color.green(a)*(1-f)+Color.green(b)*f),(int)(Color.blue(a)*(1-f)+Color.blue(b)*f));}
    private FrameLayout box(int x,int y,int w,int h){FrameLayout f=new FrameLayout(this);if(!skinReady)f.setBackground(panel(true));add(root,f,x,y,w,h);return f;}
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
        releaseMap();
        sx=root.getWidth()/1280f;sy=root.getHeight()/720f;root.removeAllViews();
        if(scenePhoto!=null){
            ImageView wallpaper=new ImageView(this);wallpaper.setScaleType(ImageView.ScaleType.CENTER_CROP);wallpaper.setImageBitmap(scenePhoto);
            add(root,wallpaper,0,0,1280,720);
            View shade=new View(this);shade.setBackgroundColor(prefs.getInt("wallDim",65)<<24);add(root,shade,0,0,1280,720);
        }
        skinReady=skinOriginal!=null;
        if(!skinReady)add(root,new Scenery(this),0,0,1280,720);
        if(skinReady){
            // Live map is under the decorative PNG; the transparent opening reveals it.
            FrameLayout mapHost=new FrameLayout(this);
            add(root,mapHost,79,67,568,582);
            makeMap(mapHost);
            ImageView skin=new ImageView(this);
            skin.setScaleType(ImageView.ScaleType.FIT_XY);
            skin.setImageBitmap(skinForAccent());
            skin.setClickable(false);skin.setFocusable(false);
            skin.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            add(root,skin,0,0,1280,720);
        }
        label(root,"⌂",18,4,48,44,32,Color.WHITE,true).setOnClickListener(v->update());
        label(root,"Innova TS18",75,4,220,44,22,Color.WHITE,true);
        label(root,"الواجهة الرئيسية",1015,4,240,44,21,Color.WHITE,true);
        FrameLayout rail=box(9,80,72,566);
        railButton(rail,"▦",8,60,56,60,()->showAppGrid(null)).setContentDescription("التطبيقات");
        railButton(rail,"◇",8,144,56,60,()->openNavigation()).setContentDescription("فتح الملاحة");
        railButton(rail,"♫",8,228,56,60,()->musicChoice()).setContentDescription("الموسيقى");
        railButton(rail,"▣",8,312,56,60,()->openProjection()).setContentDescription("ربط الجوال");
        railButton(rail,"⚙",8,455,56,66,()->settingsMenu()).setContentDescription("الإعدادات");
        FrameLayout nav=box(79,67,568,582);
        label(nav,"الملاحة   ◇",30,29,508,53,34,Color.WHITE,true);
        if(!skinReady)makeMap(nav);
        control(nav,"موقعي",27,516,160,43,()->requestMapLocation());
        TextView balady=control(nav,"فتح خرائط",196,516,338,43,()->openNavigation());
        balady.setOnLongClickListener(v->{pick("nav","اختيار تطبيق الملاحة",null);return true;});
        FrameLayout car=box(929,80,339,169);
        car.setClipChildren(true);
        if(carPhoto!=null){
            ImageView image=new ImageView(this);image.setImageBitmap(carPhoto);image.setScaleType(prefs.getBoolean("carFill",false)?ImageView.ScaleType.CENTER_CROP:ImageView.ScaleType.FIT_CENTER);
            FrameLayout.LayoutParams cp=new FrameLayout.LayoutParams(-1,-1);cp.setMargins(Math.round(12*sx),Math.round(12*sy),Math.round(12*sx),Math.round(12*sy));car.addView(image,cp);
            float scale=prefs.getInt("carSize",100)/100f;
            image.setScaleX(scale);image.setScaleY(scale);
            image.setTranslationX(prefs.getInt("carX",0)*sx);image.setTranslationY(prefs.getInt("carY",0)*sy);
        }else{
            add(car,new ToyotaBadge(this),46,10,254,149);
        }
        car.setOnClickListener(v->chooseImage(PICK_CAR));
        clock=label(root,"--:--",653,76,274,103,84,Color.WHITE,true);
        clock.setShadowLayer(5*sy,0,3*sy,0xff02090b);
        date=label(root,"",652,179,274,44,22,Color.WHITE,false);
        date.setShadowLayer(4*sy,0,2*sy,0xff02090b);
        FrameLayout music=box(651,261,400,230);
        album=new ImageView(this);album.setScaleType(ImageView.ScaleType.CENTER_CROP);add(music,album,20,19,66,66);
        source=label(music,"الموسيقى ▾",92,12,287,38,27,Color.WHITE,true);
        source.setOnClickListener(v->musicChoice());
        album.setOnClickListener(v->musicChoice());
        track=label(music,"اختر منصة الموسيقى",92,49,287,30,20,Color.WHITE,false);
        artist=label(music,"",92,79,287,25,17,0xffd7ece1,false);
        track.setOnClickListener(v->musicChoice());
        elapsed=label(music,"--:--",13,108,51,30,16,Color.WHITE,false);
        total=label(music,"--:--",337,108,51,30,16,Color.WHITE,false);
        seek=new SeekBar(this);seek.setMax(1000);
        seek.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));seek.setThumbTintList(android.content.res.ColorStateList.valueOf(accent));
        add(music,seek,64,108,273,30);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int p,boolean user){}
            public void onStartTrackingTouch(SeekBar s){dragging=true;}
            public void onStopTrackingTouch(SeekBar s){dragging=false;MediaController c=current();long d=duration(c);if(c!=null&&d>0&&supports(c,PlaybackState.ACTION_SEEK_TO))c.getTransportControls().seekTo(d*s.getProgress()/1000L);else notice("المنصة لا تدعم تغيير الموضع");}
        });
        musicButton(music,"−15",16,151,65,65,()->transport(0));
        musicButton(music,"|◀",88,151,65,65,()->transport(1));
        play=musicButton(music,"▶",161,145,78,76,()->transport(2));play.setBackground(playRing());
        musicButton(music,"▶|",247,151,65,65,()->transport(3));
        musicButton(music,"+15",319,151,65,65,()->transport(4));
        FrameLayout phone=box(1058,261,210,230);
        String projection=detectProjectionPackage();
        Drawable projectionIcon=appIcon(projection);
        if(projectionIcon!=null){ImageView iv=new ImageView(this);iv.setImageDrawable(projectionIcon);iv.setScaleType(ImageView.ScaleType.FIT_CENTER);add(phone,iv,67,30,76,76);}
        else add(phone,new ProjectionBadge(this),57,21,96,96);
        label(phone,"Android Auto",12,115,186,40,23,Color.WHITE,true);
        label(phone,appLabel(projection,"ربط الجوال"),12,155,186,38,20,0xffd8eee3,false);
        phone.setOnClickListener(v->openProjection());
        phone.setOnLongClickListener(v->{pick("projection","اختيار تطبيق ربط الهاتف",null);return true;});
        dock(660,1,"التطبيقات","▦",null);
        for(int i=0;i<2;i++)dock(861+201*i,i+2,defaultLabels[i],defaultSymbols[i],prefs.getString("slot"+i,defaultApps[i]));
        update();
    }
    private void dock(int x,int index,String title,String symbol,String pkg){
        FrameLayout f=box(x,517,191,109);
        Drawable icon=appIcon(pkg);
        if(icon!=null){ImageView iv=new ImageView(this);iv.setImageDrawable(icon);add(f,iv,75,14,42,42);}
        else label(f,symbol,10,10,178,48,34,Color.WHITE,true);
        label(f,appLabel(pkg,title),5,62,181,35,20,Color.WHITE,true);
        if(index==0)f.setOnClickListener(v->settingsMenu());
        else if(index==1)f.setOnClickListener(v->showAppGrid(null));
        else{
            int slot=index-2;
            f.setOnClickListener(v->{String p=prefs.getString("slot"+slot,defaultApps[slot]);if(!launch(p))showAppGrid("slot"+slot);});
            f.setOnLongClickListener(v->{showAppGrid("slot"+slot);return true;});
        }
    }
    private TextView railButton(FrameLayout f,String title,int x,int y,int w,int h,Runnable action){
        TextView v=label(f,title,x,y,w,h,33,Color.WHITE,true);v.setOnClickListener(z->action.run());return v;
    }
    private void loadSkin(){
        try(java.io.InputStream in=getAssets().open("neon_overlay.png")){
            Bitmap b=BitmapFactory.decodeStream(in);
            if(b!=null&&b.getWidth()==1280&&b.getHeight()==720&&b.hasAlpha())skinOriginal=b;
        }catch(Exception ignored){}
    }
    private Bitmap skinForAccent(){
        if(skinOriginal==null)return null;
        if(skinTinted!=null&&skinTintAccent==accent)return skinTinted;
        int w=skinOriginal.getWidth(),h=skinOriginal.getHeight();
        int[] pixels=new int[w*h];skinOriginal.getPixels(pixels,0,w,0,0,w,h);
        float[] target=new float[3],hsv=new float[3];Color.colorToHSV(accent,target);
        for(int i=0;i<pixels.length;i++){
            int c=pixels[i],a=Color.alpha(c);if(a==0)continue;
            Color.colorToHSV(c,hsv);
            // Hue change limited to the green/cyan artwork. Neutral white highlights and alpha are untouched.
            if(hsv[0]<65||hsv[0]>180||hsv[1]<.12f)continue;
            float originalHue=hsv[0],sat=hsv[1];
            hsv[0]=(target[0]+(originalHue-120f)*.24f+360f)%360f;
            hsv[1]=sat*target[1];
            pixels[i]=Color.HSVToColor(a,hsv);
        }
        skinTinted=Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888);skinTintAccent=accent;
        return skinTinted;
    }
    private void notice(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    private Bitmap loadPrivateImage(String name){
        try(java.io.InputStream in=openFileInput(name)){return BitmapFactory.decodeStream(in);}catch(Exception e){return null;}
    }
    private void loadScene(){
        scenePhoto=loadPrivateImage("wallpaper.jpg");
        if(scenePhoto==null){try(java.io.InputStream in=getAssets().open("default_wallpaper.jpg")){scenePhoto=BitmapFactory.decodeStream(in);}catch(Exception ignored){}}
        carPhoto=loadPrivateImage("car.png");
        if(carPhoto==null){try(java.io.InputStream in=getAssets().open("default_toyota.png")){carPhoto=BitmapFactory.decodeStream(in);}catch(Exception ignored){}}
    }
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);
        out.putInt("pendingImageRequest",pendingImageRequest);
    }
    private void chooseImage(int request){
        pendingImageRequest=request;
        String[] options={"اختيار من الملفات","اختيار من المعرض","معرض الصور الداخلي (بدون مدير ملفات)"};
        new AlertDialog.Builder(this).setTitle(request==PICK_CAR?"اختيار سيارة أو شعار":"اختيار الخلفية")
            .setItems(options,(d,w)->{
                if(w==2){localGallery(request);return;}
                if(w==0){
                    if(openPicker(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE),request))return;
                    if(openPicker(new Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE),request))return;
                }else{
                    if(Build.VERSION.SDK_INT>=33&&openPicker(new Intent("android.provider.action.PICK_IMAGES").setType("image/*"),request))return;
                    if(openPicker(new Intent(Intent.ACTION_PICK,android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI).setType("image/*"),request))return;
                    if(openPicker(new Intent(Intent.ACTION_GET_CONTENT).setType("image/*"),request))return;
                }
                localGallery(request);
            }).setNegativeButton("إلغاء",null).show();
    }
    private boolean openPicker(Intent intent,int request){
        try{
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivityForResult(intent,request);
            return true;
        }catch(Exception e){return false;}
    }
    private void localGallery(int request){
        pendingImageRequest=request;
        if(checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE)!=PackageManager.PERMISSION_GRANTED){
            new AlertDialog.Builder(this).setTitle("قراءة الصور من الجهاز")
            .setMessage("يحتاج المعرض الداخلي إلى إذن قراءة الصور لاختيار الخلفية أو الشعار. لا تُرسل الصور إلى الإنترنت.")
            .setPositiveButton("متابعة",(d,w)->requestPermissions(new String[]{android.Manifest.permission.READ_EXTERNAL_STORAGE},IMAGE_PERMISSION))
            .setNegativeButton("إلغاء",null).show();
            return;
        }
        showLocalGallery(request);
    }
    private void showLocalGallery(int request){
        final android.net.Uri collection=android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
        final String idColumn=android.provider.MediaStore.Images.Media._ID;
        final String nameColumn=android.provider.MediaStore.Images.Media.DISPLAY_NAME;
        final ArrayList<android.net.Uri> uris=new ArrayList<>();
        final ArrayList<String> names=new ArrayList<>();
        try(android.database.Cursor c=getContentResolver().query(collection,new String[]{idColumn,nameColumn},null,null,android.provider.MediaStore.Images.Media.DATE_ADDED+" DESC")){
            if(c!=null)while(c.moveToNext()&&uris.size()<500){
                uris.add(ContentUris.withAppendedId(collection,c.getLong(0)));
                String name=c.getString(1);names.add(name==null?"صورة "+uris.size():name);
            }
        }catch(Exception e){notice("تعذر قراءة معرض الصور");return;}
        if(uris.isEmpty()){
            new AlertDialog.Builder(this).setTitle("لم يتم العثور على صور")
            .setMessage("انسخ الصورة من الفلاشة إلى مجلد Pictures أو DCIM في ذاكرة الشاشة عبر مدير الملفات، ثم افتح المعرض الداخلي مرة أخرى. قد تحتاج إلى انتظار فهرسة الصورة.")
            .setPositiveButton("موافق",null).show();return;
        }
        new AlertDialog.Builder(this).setTitle("صور الجهاز")
            .setItems(names.toArray(new String[0]),(d,w)->importImage(request,uris.get(w)))
            .setNegativeButton("إلغاء",null).show();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if((request!=PICK_SCENE&&request!=PICK_CAR)||result!=RESULT_OK||data==null)return;
        android.net.Uri uri=data.getData();
        if(uri==null&&data.getClipData()!=null&&data.getClipData().getItemCount()>0)uri=data.getClipData().getItemAt(0).getUri();
        if(uri==null){notice("لم يرجع مدير الملفات صورة");return;}
        importImage(request,uri);
    }
    private void importImage(int request,android.net.Uri uri){
        try{
            BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;
            try(java.io.InputStream in=getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(in,null,bounds);}
            if(bounds.outWidth<=0||bounds.outHeight<=0)throw new java.io.IOException("Invalid image");
            BitmapFactory.Options o=new BitmapFactory.Options();o.inSampleSize=1;
            int max=request==PICK_CAR?1000:1920;
            while(Math.max(bounds.outWidth,bounds.outHeight)/o.inSampleSize>max)o.inSampleSize*=2;
            Bitmap image;
            try(java.io.InputStream in=getContentResolver().openInputStream(uri)){image=BitmapFactory.decodeStream(in,null,o);}
            if(image==null)throw new java.io.IOException("Invalid image");
            String name=request==PICK_CAR?"car.png":"wallpaper.jpg";
            android.util.AtomicFile file=new android.util.AtomicFile(new java.io.File(getFilesDir(),name));
            java.io.FileOutputStream out=file.startWrite();
            try{
                if(!image.compress(request==PICK_CAR?Bitmap.CompressFormat.PNG:Bitmap.CompressFormat.JPEG,93,out))throw new java.io.IOException("Save failed");
                file.finishWrite(out);
            }catch(Exception e){file.failWrite(out);throw e;}
            if(request==PICK_CAR)prefs.edit().putInt("carSize",100).putInt("carX",0).putInt("carY",0).apply();
            loadScene();build();notice(request==PICK_CAR?"تم حفظ الصورة":"تم حفظ الخلفية");
        }catch(Exception e){notice("تعذر تحميل الصورة");}
    }
    private void imageSlider(String title,String key,int min,int max,int initial){
        LinearLayout ll=new LinearLayout(this);ll.setOrientation(1);ll.setPadding(24,16,24,16);
        TextView value=new TextView(this);value.setTextColor(Color.WHITE);ll.addView(value);
        SeekBar bar=new SeekBar(this);bar.setMax(max-min);bar.setProgress(prefs.getInt(key,initial)-min);
        value.setText(String.valueOf(bar.getProgress()+min));ll.addView(bar);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int p,boolean user){value.setText(String.valueOf(p+min));}
            public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}
        });
        new AlertDialog.Builder(this).setTitle(title).setView(ll).setPositiveButton("حفظ",(d,w)->{prefs.edit().putInt(key,bar.getProgress()+min).apply();build();}).setNegativeButton("إلغاء",null).show();
    }
    private void visualMenu(){
        String[] items={"اختيار خلفية","استعادة الخلفية الافتراضية","تعتيم الخلفية","اختيار صورة سيارة / شعار PNG","حذف صورة السيارة","حجم الصورة (%)","موضع الصورة أفقيًا","موضع الصورة رأسيًا","طريقة عرض الصورة: احتواء / ملء","إعادة ضبط حجم وموضع الصورة"};
        new AlertDialog.Builder(this).setTitle("تخصيص المظهر").setItems(items,(d,w)->{switch(w){
            case 0:chooseImage(PICK_SCENE);break;
            case 1:deleteFile("wallpaper.jpg");loadScene();build();break;
            case 2:imageSlider("تعتيم الخلفية","wallDim",0,210,100);break;
            case 3:chooseImage(PICK_CAR);break;
            case 4:deleteFile("car.png");loadScene();build();break;
            case 5:imageSlider("حجم الصورة (%)","carSize",45,150,100);break;
            case 6:imageSlider("موضع الصورة أفقيًا","carX",-60,60,0);break;
            case 7:imageSlider("موضع الصورة رأسيًا","carY",-30,30,0);break;
            case 8:new AlertDialog.Builder(this).setTitle("طريقة العرض").setSingleChoiceItems(new String[]{"احتواء الصورة بالكامل","ملء الإطار مع القص"},prefs.getBoolean("carFill",false)?1:0,(dialog,which)->{prefs.edit().putBoolean("carFill",which==1).apply();dialog.dismiss();build();}).setNegativeButton("إلغاء",null).show();break;
            case 9:prefs.edit().putInt("carSize",100).putInt("carX",0).putInt("carY",0).putBoolean("carFill",false).apply();build();break;
        }}).setNegativeButton("إغلاق",null).show();
    }
    private void setupMapConfig(){
        java.io.File base=new java.io.File(getCacheDir(),"osm");
        java.io.File tiles=new java.io.File(base,"tiles");tiles.mkdirs();
        Configuration.getInstance().setOsmdroidBasePath(base);
        Configuration.getInstance().setOsmdroidTileCache(tiles);
        Configuration.getInstance().setUserAgentValue("InnovaTS18Launcher/0.5 (https://github.com/aradee3-commits/Innova-TS18-Launcher)");
        Configuration.getInstance().setTileFileSystemCacheMaxBytes(100L*1024*1024);
        Configuration.getInstance().setTileFileSystemCacheTrimBytes(80L*1024*1024);
    }
    private void makeMap(FrameLayout nav){
        try{
            mapView=new MapView(this);
            mapView.setTileSource(new XYTileSource("OSMStandard",0,19,256,".png",new String[]{"https://tile.openstreetmap.org/"},"© OpenStreetMap contributors"));
            mapView.setMultiTouchControls(true);
            mapView.setMapOrientation(headingUp?mapHeading:0f);
            mapView.setMinZoomLevel(3.0);mapView.setMaxZoomLevel(19.0);
            mapView.getController().setZoom(mapZoom);
            mapView.getController().setCenter(mapCenter);
            add(nav,mapView,17,88,539,406);
            View strip=new View(this);strip.setBackgroundColor(0xff06130d);add(nav,strip,17,494,539,67);
            mapStatus=label(nav,"© OpenStreetMap contributors",21,494,531,23,15,Color.WHITE,false);
            mapStatus.setContentDescription("حقوق الخريطة OpenStreetMap");
            mapStatus.setOnClickListener(v->{try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("https://www.openstreetmap.org/copyright")));}catch(Exception e){}});
            GpsMyLocationProvider gps=new GpsMyLocationProvider(this);
            gps.addLocationSource(android.location.LocationManager.NETWORK_PROVIDER);
            final MapView targetMap=mapView;
            locationOverlay=new MyLocationNewOverlay(gps,mapView){
                @Override public void onLocationChanged(final android.location.Location fix,org.osmdroid.views.overlay.mylocation.IMyLocationProvider provider){
                    super.onLocationChanged(fix,provider);
                    if(fix==null)return;
                    final android.location.Location copy=new android.location.Location(fix);
                    handler.post(()->applyMapFix(targetMap,copy));
                }
            };
            locationOverlay.setDirectionArrow(makeLocationArrow(false),makeLocationArrow(true));
            mapView.getOverlays().add(locationOverlay);
            mapView.addMapListener(new org.osmdroid.events.MapListener(){
                @Override public boolean onScroll(org.osmdroid.events.ScrollEvent e){return false;}
                @Override public boolean onZoom(org.osmdroid.events.ZoomEvent e){
                    if(firstMapFix&&!mapZoomPending){handler.removeCallbacks(saveMapZoomTask);handler.postDelayed(saveMapZoomTask,700);}
                    return false;
                }
            });
            if(resumed){mapView.onResume();if(followLocation&&hasLocation())startLocation();}
        }catch(Exception e){
            releaseMap();
            label(nav,"الخريطة غير متاحة على هذا النظام",12,190,522,90,23,Color.WHITE,true);
            label(nav,"استخدم زر فتح خرائط",12,290,522,75,21,Color.WHITE,false);
        }
    }
    private Bitmap makeLocationArrow(boolean arrow){
        Bitmap b=Bitmap.createBitmap(64,64,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(b);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.WHITE);p.setStyle(Paint.Style.FILL);
        if(!arrow){c.drawCircle(32,32,15,p);p.setColor(0xff168dff);c.drawCircle(32,32,11,p);}
        else{
            Path shape=new Path();shape.moveTo(32,5);shape.lineTo(55,55);shape.lineTo(32,44);shape.lineTo(9,55);shape.close();
            p.setColor(0xff168dff);c.drawPath(shape,p);p.setColor(Color.WHITE);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3.5f);p.setStrokeJoin(Paint.Join.ROUND);c.drawPath(shape,p);
        }
        return b;
    }
    private void applyMapFix(MapView target,android.location.Location fix){
        if(target!=mapView||!resumed||!followLocation)return;
        long age=SystemClock.elapsedRealtimeNanos()-fix.getElapsedRealtimeNanos();
        if(age<0||age>30000000000L||!fix.hasAccuracy()||fix.getAccuracy()>100f)return;
        if(!firstMapFix){
            firstMapFix=true;mapZoomPending=true;
            target.getController().setZoom(preferredMapZoom);
            mapZoomPending=false;
        }
        if(headingUp&&locationOverlay!=null&&locationOverlay.isFollowLocationEnabled()&&fix.hasBearing()&&fix.hasSpeed()&&fix.getSpeed()>=2.5f&&fix.getAccuracy()<=35f){
            if(Build.VERSION.SDK_INT>=26&&fix.hasBearingAccuracy()&&fix.getBearingAccuracyDegrees()>35f)return;
            long now=SystemClock.elapsedRealtime();
            if(now-lastHeadingFix<500)return;
            float wanted=(360f-fix.getBearing())%360f;
            float delta=(wanted-mapHeading+540f)%360f-180f;
            if(lastHeadingFix==0||Math.abs(delta)>5f){
                mapHeading=lastHeadingFix==0?wanted:(mapHeading+delta*.45f+360f)%360f;
                target.setMapOrientation(mapHeading);
            }
            lastHeadingFix=now;
        }
    }
    private void releaseMap(){
        if(mapView!=null){
            handler.removeCallbacks(saveMapZoomTask);saveMapZoomTask.run();
            try{
                org.osmdroid.api.IGeoPoint center=mapView.getMapCenter();
                if(center!=null)mapCenter=new GeoPoint(center.getLatitude(),center.getLongitude());
                mapZoom=mapView.getZoomLevelDouble();
                if(locationOverlay!=null)locationOverlay.disableMyLocation();
                mapView.onPause();mapView.onDetach();
            }catch(Exception ignored){}
        }
        mapView=null;locationOverlay=null;mapStatus=null;
    }
    private boolean hasLocation(){
        return checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED||
               checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED;
    }
    private void requestMapLocation(){
        if(mapView==null){notice("الخريطة غير متاحة");return;}
        if(!hasLocation()){
            new AlertDialog.Builder(this).setTitle("عرض موقعك على الخريطة")
            .setMessage("يستخدم التطبيق الموقع أثناء ظهور الواجهة فقط. يطلب خريطة المنطقة من OpenStreetMap عبر الإنترنت. يمكنك رفض الإذن واستخدام الخريطة دون موقعك.")
            .setPositiveButton("متابعة",(d,w)->requestPermissions(new String[]{android.Manifest.permission.ACCESS_FINE_LOCATION,android.Manifest.permission.ACCESS_COARSE_LOCATION},MAP_PERMISSION))
            .setNegativeButton("إلغاء",null).show();return;
        }
        followLocation=true;prefs.edit().putBoolean("mapFollow",true).commit();
        startLocation();
        if(firstMapFix&&mapView!=null){mapZoomPending=true;mapView.getController().setZoom(preferredMapZoom);mapZoomPending=false;}
    }
    private void startLocation(){
        if(locationOverlay==null||!hasLocation()||!resumed)return;
        try{
            if(locationOverlay.enableMyLocation()){
                locationOverlay.enableFollowLocation();
                android.location.Location last=locationOverlay.getLastFix();if(last!=null)applyMapFix(mapView,last);
            }else notice("تحقق من تشغيل الموقع GPS");
        }catch(Exception e){notice("تعذر الحصول على الموقع");}
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(request,permissions,grants);
        if(request==IMAGE_PERMISSION){
            if(checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE)==PackageManager.PERMISSION_GRANTED)showLocalGallery(pendingImageRequest);
            else notice("لم يتم السماح بقراءة الصور؛ جرّب الاختيار من الملفات");
            return;
        }
        if(request==MAP_PERMISSION){if(hasLocation()){followLocation=true;prefs.edit().putBoolean("mapFollow",true).apply();startLocation();}else notice("يمكن استخدام الخريطة دون إذن الموقع");}
    }
    private void stopLocation(){followLocation=false;prefs.edit().putBoolean("mapFollow",false).commit();if(locationOverlay!=null){locationOverlay.disableFollowLocation();locationOverlay.disableMyLocation();}}
    private void mapDisplaySettings(){
        String[] choices={"اتجاه الحركة أعلى الخريطة","الشمال أعلى الخريطة","استعادة تقريب الشوارع (17)"};
        new AlertDialog.Builder(this).setTitle("عرض الخريطة").setItems(choices,(d,w)->{
            if(w==2){preferredMapZoom=17; prefs.edit().putFloat("mapPreferredZoom",17f).commit();if(mapView!=null&&firstMapFix){mapZoomPending=true;mapView.getController().setZoom(17.0);mapZoomPending=false;}return;}
            headingUp=w==0;prefs.edit().putBoolean("mapHeadingUp",headingUp).commit();lastHeadingFix=0;
            if(mapView!=null&&!headingUp){mapHeading=0;mapView.setMapOrientation(0f);}
        }).setNegativeButton("إغلاق",null).show();
    }
    private void recordLaunch(String event,Intent intent){
        if(prefs==null)return;
        String action=intent==null||intent.getAction()==null?"—":intent.getAction();
        String kind=intent!=null&&intent.hasCategory(Intent.CATEGORY_HOME)?"HOME":intent!=null&&intent.hasCategory(Intent.CATEGORY_LAUNCHER)?"LAUNCHER":"other";
        prefs.edit().putString("lastLaunchEvent",event+" / "+kind+" / "+action).putLong("lastLaunchTime",System.currentTimeMillis()).apply();
    }
    private void startupDiagnostics(){
        String home="غير معروف";
        try{
            Intent i=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            ResolveInfo info=getPackageManager().resolveActivity(i,PackageManager.MATCH_DEFAULT_ONLY);
            if(info!=null)home=info.loadLabel(getPackageManager()).toString();
        }catch(Exception ignored){}
        long boot=prefs.getLong("lastBootBroadcast",0),launch=prefs.getLong("lastLaunchTime",0);
        java.text.DateFormat df=new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.US);
        String msg="الواجهة الافتراضية: "+home+"\nآخر إشارة إقلاع: "+(boot==0?"لم تسجل بعد":df.format(new Date(boot)))+"\nآخر استدعاء للواجهة: "+(launch==0?"—":df.format(new Date(launch)))+"\n"+prefs.getString("lastLaunchEvent","—")+"\nلا يجبر التطبيق نفسه على الظهور فوق واجهات النظام.";
        new AlertDialog.Builder(this).setTitle("تشخيص بدء التشغيل").setMessage(msg).setPositiveButton("إغلاق",null).show();
    }
    private void openNavigation(){
        String selected=prefs.getString("nav","com.google.android.apps.maps");
        if(launch(selected))return;
        if(!selected.equals("com.google.android.apps.maps")&&launch("com.google.android.apps.maps"))return;
        new AlertDialog.Builder(this).setTitle("فتح خرائط")
            .setMessage("تعذر فتح تطبيق الخرائط. تحقق من تثبيت Google Maps أو اختر تطبيق ملاحة آخر من الإعدادات.")
            .setPositiveButton("اختيار تطبيق",(d,w)->pick("nav","اختيار تطبيق الملاحة",null))
            .setNegativeButton("إغلاق",null).show();
    }
    private List<ResolveInfo> installedLaunchers(){
        Intent i=new Intent(Intent.ACTION_MAIN);i.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> all=getPackageManager().queryIntentActivities(i,0);
        List<ResolveInfo> apps=new ArrayList<>();
        Set<String> seen=new HashSet<>();
        for(ResolveInfo a:all){
            if(a.activityInfo==null||!a.activityInfo.enabled||!a.activityInfo.exported)continue;
            String pkg=a.activityInfo.packageName;
            if(pkg.equals(getPackageName())||!seen.add(pkg))continue;
            apps.add(a);
        }
        apps.sort((a,b)->String.CASE_INSENSITIVE_ORDER.compare(a.loadLabel(getPackageManager()).toString(),b.loadLabel(getPackageManager()).toString()));
        return apps;
    }
    private int projectionScore(ResolveInfo info){
        String pkg=info.activityInfo.packageName.toLowerCase(Locale.ROOT);
        String label=info.loadLabel(getPackageManager()).toString().toLowerCase(Locale.ROOT).replaceAll("[\\s_\\-]","");
        if(pkg.equals("com.google.android.projection.gearhead")||pkg.startsWith("com.google.android."))return 0;
        String[] names={"tlink","zlink","autokit","carletter","speedplay","carbitlink","phonelink","carplay","easyconnect","carlink"};
        int score=0;
        for(int i=0;i<names.length;i++){
            String n=names[i];int rank=100-i*5;
            if(label.equals(n)||label.matches(java.util.regex.Pattern.quote(n)+"[0-9]+"))score=Math.max(score,rank+20);
            else if(pkg.contains(n)||label.startsWith(n))score=Math.max(score,rank);
        }
        boolean system=(info.activityInfo.applicationInfo.flags&(ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))!=0;
        if(system&&(label.equals("androidauto")||label.equals("ربطالجوال")||label.equals("ربطالهاتف")||label.equals("رابطالهاتف")||label.equals("airplay")||label.equals("انعكاسالشاشة")))score=Math.max(score,60);
        if(score>0&&system)score+=15;
        return score;
    }
    private String detectProjectionPackage(){
        String saved=prefs.getString("projection","");
        if(!saved.isEmpty()&&getPackageManager().getLaunchIntentForPackage(saved)!=null)return saved;
        String best="";int score=0;
        for(ResolveInfo a:installedLaunchers()){
            int candidate=projectionScore(a);
            if(candidate>score){score=candidate;best=a.activityInfo.packageName;}
        }
        return best;
    }
    private void openProjection(){
        String pkg=detectProjectionPackage();
        if(!pkg.isEmpty()&&launch(pkg)){
            prefs.edit().putString("projection",pkg).apply();
            return;
        }
        notice("لم يتم العثور على تطبيق ربط جوال متوافق. تحقق من تطبيق الربط الأصلي للشاشة.");
    }
    private boolean launchEntry(ResolveInfo entry){
        try{
            Intent i=new Intent(Intent.ACTION_MAIN);
            i.addCategory(Intent.CATEGORY_LAUNCHER);
            i.setComponent(new ComponentName(entry.activityInfo.packageName,entry.activityInfo.name));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            startActivity(i);return true;
        }catch(Exception e){return false;}
    }
    private void gridAdd(FrameLayout f,View v,int x,int y,int w,int h){
        float gx=f.getWidth()/1280f,gy=f.getHeight()/720f;
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(Math.max(1,Math.round(w*gx)),Math.max(1,Math.round(h*gy)));
        lp.leftMargin=Math.round(x*gx);lp.topMargin=Math.round(y*gy);lp.gravity=Gravity.TOP|Gravity.LEFT;
        f.addView(v,lp);
    }
    private TextView gridText(FrameLayout f,String title,int x,int y,int w,int h,float size,boolean bold){
        TextView v=new TextView(this);v.setText(title);v.setTextColor(Color.WHITE);v.setGravity(Gravity.CENTER);
        v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,size*f.getHeight()/720f);
        if(bold)v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        v.setMaxLines(2);v.setEllipsize(TextUtils.TruncateAt.END);gridAdd(f,v,x,y,w,h);return v;
    }
    private class SwipeGrid extends FrameLayout{
        float downX,downY;
        boolean swiping;
        final int slop;
        final int minSwipe;
        java.util.function.IntConsumer pageChange;
        SwipeGrid(Context context){
            super(context);
            slop=ViewConfiguration.get(context).getScaledTouchSlop();
            minSwipe=Math.round(48*getResources().getDisplayMetrics().density);
        }
        private void begin(MotionEvent e){downX=e.getX();downY=e.getY();swiping=false;}
        @Override public boolean onInterceptTouchEvent(MotionEvent e){
            int action=e.getActionMasked();
            if(action==MotionEvent.ACTION_DOWN){begin(e);return false;}
            if(action==MotionEvent.ACTION_MOVE){
                float dx=e.getX()-downX,dy=e.getY()-downY;
                if(Math.abs(dx)>slop&&Math.abs(dx)>Math.abs(dy)*1.3f){
                    swiping=true;return true;
                }
            }
            return swiping;
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            int action=e.getActionMasked();
            if(action==MotionEvent.ACTION_DOWN){begin(e);return true;}
            if(action==MotionEvent.ACTION_MOVE){
                float dx=e.getX()-downX,dy=e.getY()-downY;
                if(Math.abs(dx)>slop&&Math.abs(dx)>Math.abs(dy)*1.3f)swiping=true;
                return true;
            }
            if(action==MotionEvent.ACTION_UP){
                float dx=e.getX()-downX,dy=e.getY()-downY;
                if(swiping&&Math.abs(dx)>=minSwipe&&Math.abs(dx)>Math.abs(dy)*1.3f&&pageChange!=null){
                    pageChange.accept(dx<0?1:-1);
                }
                swiping=false;return true;
            }
            if(action==MotionEvent.ACTION_CANCEL)swiping=false;
            return true;
        }
    }
    private void showAppGrid(String slotKey){
        List<ResolveInfo> apps=installedLaunchers();
        if(apps.isEmpty()){notice("لا توجد تطبيقات متاحة");return;}
        final Dialog dialog=new Dialog(this,android.R.style.Theme_Material_NoActionBar_Fullscreen);
        final SwipeGrid page=new SwipeGrid(this);
        page.setBackgroundColor(0xff07100e);
        page.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        dialog.setContentView(page);
        final int[] index={0};
        final int pageCount=(apps.size()+7)/8;
        Runnable render=new Runnable(){
            public void run(){
                if(page.getWidth()<1||page.getHeight()<1)return;
                page.removeAllViews();
                if(scenePhoto!=null){
                    ImageView bg=new ImageView(MainActivity.this);bg.setImageBitmap(scenePhoto);bg.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    gridAdd(page,bg,0,0,1280,720);
                    View dim=new View(MainActivity.this);dim.setBackgroundColor(0xd9000908);gridAdd(page,dim,0,0,1280,720);
                }
                gridText(page,slotKey==null?"التطبيقات":"اختيار تطبيق مفضل",250,8,780,62,34,true);
                TextView close=gridText(page,"رجوع  ↩",20,12,205,56,25,true);
                close.setBackground(new NeonPanel(accent,page.getHeight()/720f));
                close.setOnClickListener(v->dialog.dismiss());
                for(int n=0;n<8;n++){
                    int pos=index[0]*8+n;if(pos>=apps.size())break;
                    ResolveInfo item=apps.get(pos);
                    int col=n%4,row=n/4,x=20+312*col,y=85+245*row;
                    FrameLayout tile=new FrameLayout(MainActivity.this);
                    tile.setBackground(new NeonPanel(accent,page.getHeight()/720f));
                    gridAdd(page,tile,x,y,304,232);
                    float gx=page.getWidth()/1280f,gy=page.getHeight()/720f;
                    ImageView icon=new ImageView(MainActivity.this);
                    icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    try{icon.setImageDrawable(item.loadIcon(getPackageManager()));}catch(Exception ignored){}
                    int iconSize=Math.round(112*Math.min(gx,gy));
                    FrameLayout.LayoutParams ip=new FrameLayout.LayoutParams(iconSize,iconSize,Gravity.TOP|Gravity.CENTER_HORIZONTAL);
                    ip.topMargin=Math.round(26*gy);tile.addView(icon,ip);
                    TextView name=new TextView(MainActivity.this);
                    name.setText(item.loadLabel(getPackageManager()));name.setTextColor(Color.WHITE);name.setGravity(Gravity.CENTER);
                    name.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,26*gy);name.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
                    name.setMaxLines(2);name.setEllipsize(TextUtils.TruncateAt.END);
                    FrameLayout.LayoutParams np=new FrameLayout.LayoutParams(-1,Math.round(67*gy),Gravity.BOTTOM);
                    np.setMargins(Math.round(12*gx),0,Math.round(12*gx),Math.round(14*gy));tile.addView(name,np);
                    tile.setContentDescription(item.loadLabel(getPackageManager()));
                    tile.setOnClickListener(v->{
                        if(slotKey!=null){prefs.edit().putString(slotKey,item.activityInfo.packageName).apply();dialog.dismiss();build();}
                        else {dialog.dismiss();if(!launchEntry(item))notice("تعذر فتح التطبيق");}
                    });
                }
                // Page indicators are visual only. A horizontal swipe changes pages,
                // including when it starts on an app tile.
                int dots=Math.min(pageCount,12);
                int currentDot=pageCount<=12?index[0]:Math.round(index[0]*11f/(pageCount-1));
                int spacing=28,startX=640-(dots*spacing)/2;
                for(int k=0;k<dots;k++){
                    View dot=new View(MainActivity.this);
                    GradientDrawable shape=new GradientDrawable();
                    shape.setShape(GradientDrawable.OVAL);
                    shape.setColor(k==currentDot?accent:0xff626c68);
                    dot.setBackground(shape);
                    int d=k==currentDot?15:10;
                    gridAdd(page,dot,startX+k*spacing+(spacing-d)/2,619+(15-d)/2,d,d);
                }
                gridText(page,(index[0]+1)+" / "+pageCount,460,638,360,42,23,true);
            }
        };
        page.pageChange=direction->{
            int target=Math.max(0,Math.min(pageCount-1,index[0]+direction));
            if(target!=index[0]){
                index[0]=target;
                render.run();
                page.animate().cancel();
                page.setAlpha(.72f);page.animate().alpha(1f).setDuration(130).start();
            }
        };
        page.addOnLayoutChangeListener((v,l,t,rr,b,ol,ot,or,ob)->{if(rr-l!=or-ol||b-t!=ob-ot)page.post(render);});
        dialog.show();
        if(dialog.getWindow()!=null){
            dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
            dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT);
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(0xff07100e));
        }
        page.post(render);
    }
    private void setAccent(int c){
        boolean saved=prefs.edit().putInt("accent",c).commit();
        accent=c;skinTinted=null;build();
        notice(saved?"تم حفظ لون الواجهة":"تعذر حفظ اللون في ذاكرة الشاشة");
    }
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
            if("@auto".equals(p)){restorePending=false;prefs.edit().remove("music").commit();update();return;}
            if(key!=null){if("music".equals(key)){restorePending=false;prefs.edit().putString(key,p).commit();}else prefs.edit().putString(key,p).apply();build();}
            if(key==null||!key.startsWith("slot")){if(!launch(p))notice("تعذر فتح التطبيق");}
        }).setNegativeButton("إلغاء",null).show();
    }
    private void openSettings(String action){try{startActivity(new Intent(action));}catch(Exception e){notice("الخيار غير متاح على هذا النظام");}}
    private void settingsMenu(){String[] options={"إعدادات أندرويد","تغيير الواجهة الافتراضية","إذن التحكم بالموسيقى (الوصول للإشعارات)","اختيار تطبيق الملاحة","اختيار تطبيق ربط الهاتف","ترتيب التطبيقين المفضلين","اختيار لون مخصص","تخصيص الخلفية والسيارة","إيقاف تتبع الموقع","استئناف الصوت عند تشغيل الشاشة","عرض الخريطة","تشخيص بدء التشغيل"};
        new AlertDialog.Builder(this).setTitle("الإعدادات").setItems(options,(d,w)->{switch(w){case 0:openSettings(Settings.ACTION_SETTINGS);break;case 1:openSettings(Settings.ACTION_HOME_SETTINGS);break;case 2:openSettings(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);break;case 3:pick("nav","اختيار الملاحة",null);break;case 4:pick("projection","اختيار تطبيق ربط الهاتف",null);break;case 5:reorder();break;case 6:customColor();break;case 7:visualMenu();break;case 8:stopLocation();break;case 9:resumeAudioSetting();break;case 10:mapDisplaySettings();break;case 11:startupDiagnostics();break;}}).setNegativeButton("إغلاق",null).show();}
    private void reorder(){String[] n=new String[2];for(int i=0;i<2;i++)n[i]=appLabel(prefs.getString("slot"+i,defaultApps[i]),defaultLabels[i]);new AlertDialog.Builder(this).setTitle("اختر الخانة الأولى").setItems(n,(d,a)->new AlertDialog.Builder(this).setTitle("تبديلها مع").setItems(n,(d2,b)->{String p=prefs.getString("slot"+a,defaultApps[a]),q=prefs.getString("slot"+b,defaultApps[b]);prefs.edit().putString("slot"+a,q).putString("slot"+b,p).apply();build();}).show()).show();}
    private void resumeAudioSetting(){
        new AlertDialog.Builder(this).setTitle("استئناف الصوت")
            .setMessage("عند تشغيل اللانشر، يحاول استئناف آخر مقطع كان يعمل إذا أعاد تطبيق الموسيقى نفس جلسة المقطع وأتاح التحكم بها. لا يفتح أي تطبيق تلقائيا عند الإقلاع.")
            .setPositiveButton("تفعيل",(d,w)->{if(prefs.edit().putBoolean("resumeAudio",true).commit())notice("تم تفعيل الاستئناف التلقائي");else notice("تعذر حفظ الإعداد");})
            .setNeutralButton("إيقاف",(d,w)->{restorePending=false;prefs.edit().putBoolean("resumeAudio",false).commit();notice("تم إيقاف الاستئناف التلقائي");})
            .setNegativeButton("إلغاء",null).show();
    }
    private String mediaIdentity(MediaMetadata m){
        if(m==null)return "";
        String id=metadata(m,MediaMetadata.METADATA_KEY_MEDIA_ID,"");
        if(!id.isEmpty())return "id:"+id;
        String t=metadata(m,MediaMetadata.METADATA_KEY_TITLE,""),a=metadata(m,MediaMetadata.METADATA_KEY_ARTIST,"");
        long d=m.getLong(MediaMetadata.METADATA_KEY_DURATION);
        return !t.isEmpty()&&!a.isEmpty()&&d>0?"meta:"+t+"|"+a+"|"+d:"";
    }
    private void saveMediaSnapshot(MediaController c,boolean force){
        if(c==null||restorePending)return;
        try{
            MediaMetadata m=c.getMetadata();PlaybackState state=c.getPlaybackState();
            if(m==null||state==null)return;
            int st=state.getState();
            if(st!=PlaybackState.STATE_PLAYING&&st!=PlaybackState.STATE_PAUSED)return;
            String title=metadata(m,MediaMetadata.METADATA_KEY_TITLE,"");
            if(title.isEmpty())return;
            String identity=mediaIdentity(m);
            String fingerprint=c.getPackageName()+"|"+identity+"|"+title;
            long now=SystemClock.elapsedRealtime(),pos=position(c);
            boolean same=fingerprint.equals(lastSnapshotIdentity)&&st==lastSnapshotState;
            if(!force&&same&&now-lastSnapshotWrite<8000)return;
            if(!force&&same&&st==PlaybackState.STATE_PAUSED&&pos==lastSnapshotPosition)return;
            android.content.SharedPreferences.Editor edit=prefs.edit()
                .putString("lastMediaPackage",c.getPackageName())
                .putString("lastMediaIdentity",identity)
                .putString("lastMediaTitle",title)
                .putString("lastMediaArtist",metadata(m,MediaMetadata.METADATA_KEY_ARTIST,""))
                .putLong("lastMediaPosition",pos)
                .putLong("lastMediaDuration",duration(c))
                .putBoolean("lastMediaPlaying",st==PlaybackState.STATE_PLAYING);
            if(force)edit.commit();else edit.apply();
            lastSnapshotWrite=now;lastSnapshotIdentity=fingerprint;lastSnapshotState=st;lastSnapshotPosition=pos;
        }catch(Exception ignored){}
    }
    private boolean canShowSavedMedia(String selected){
        String pkg=prefs.getString("lastMediaPackage","");
        return !pkg.isEmpty()&&(selected.isEmpty()||selected.equals(pkg));
    }
    private boolean restoreSameMedia(MediaController c){
        if(c==null)return false;
        String saved=prefs.getString("lastMediaIdentity","");
        if(saved.isEmpty()||!saved.equals(mediaIdentity(c.getMetadata()))||!c.getPackageName().equals(prefs.getString("lastMediaPackage","")))return false;
        PlaybackState state=c.getPlaybackState();if(state==null)return false;
        if(state.getState()==PlaybackState.STATE_PLAYING)return true;
        if(state.getState()!=PlaybackState.STATE_PAUSED&&state.getState()!=PlaybackState.STATE_STOPPED)return false;
        if(!supports(c,PlaybackState.ACTION_PLAY)&&!supports(c,PlaybackState.ACTION_PLAY_PAUSE))return false;
        try{
            long pos=prefs.getLong("lastMediaPosition",0),d=duration(c);
            if(d>0&&pos>5000&&pos<d&&position(c)<2000&&supports(c,PlaybackState.ACTION_SEEK_TO))c.getTransportControls().seekTo(pos);
            c.getTransportControls().play();return true;
        }catch(Exception e){return false;}
    }
    private void maybeResumeMedia(MediaController c){
        if(!restorePending||!resumed)return;
        if(SystemClock.elapsedRealtime()>restoreUntil){restorePending=false;return;}
        if(c==null)return;
        String saved=prefs.getString("lastMediaIdentity","");
        if(saved.isEmpty()){restorePending=false;return;}
        if(!c.getPackageName().equals(prefs.getString("lastMediaPackage",""))||!saved.equals(mediaIdentity(c.getMetadata())))return;
        if(restoreSameMedia(c)){restorePending=false;lastSnapshotWrite=SystemClock.elapsedRealtime();}
    }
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
        controller=current();maybeResumeMedia(controller);saveMediaSnapshot(controller,false);MediaMetadata m=controller==null?null:controller.getMetadata();PlaybackState p=controller==null?null:controller.getPlaybackState();
        String selected=prefs.getString("music","");
        boolean cached=controller==null&&canShowSavedMedia(selected);
        String shownPackage=controller!=null?controller.getPackageName():cached?prefs.getString("lastMediaPackage",""):selected;
        source.setText(appLabel(shownPackage,"الموسيقى")+" ▾");
        track.setText(cached?prefs.getString("lastMediaTitle","آخر مقطع"):metadata(m,MediaMetadata.METADATA_KEY_TITLE,"اختر منصة أو شغّل مقطعاً"));
        artist.setText(cached?"آخر مقطع محفوظ • اضغط تشغيل":metadata(m,MediaMetadata.METADATA_KEY_ARTIST,controller==null?"لا توجد جلسة وسائط متاحة":""));
        Bitmap b=m==null?null:m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);if(b==null&&m!=null)b=m.getBitmap(MediaMetadata.METADATA_KEY_ART);
        if(b!=null)album.setImageBitmap(b);else{Drawable d=appIcon(shownPackage);if(d==null)d=getDrawable(com.innova.ts18.launcher.R.drawable.launcher_icon);album.setImageDrawable(d);}
        long dur=cached?prefs.getLong("lastMediaDuration",0):duration(controller),pos=cached?prefs.getLong("lastMediaPosition",0):position(controller);
        elapsed.setText(controller==null&&!cached?"--:--":fmt(pos));total.setText(dur==0?"--:--":fmt(dur));
        seek.setEnabled(dur>0&&supports(controller,PlaybackState.ACTION_SEEK_TO));
        if(!dragging)seek.setProgress(dur>0?(int)Math.min(1000,pos*1000/dur):0);
        play.setText(p!=null&&p.getState()==PlaybackState.STATE_PLAYING?"Ⅱ":"▶");
    }
    private void transport(int a){
        restorePending=false;
        MediaController c=current();
        if(c==null){
            if(a==2){
                String pkg=prefs.getString("music","");
                if(pkg.isEmpty())pkg=prefs.getString("lastMediaPackage","");
                if(!pkg.isEmpty()&&launch(pkg)){notice("استأنف المقطع من تطبيق الموسيقى إذا لم يبدأ تلقائيا");return;}
                musicChoice();return;
            }
            notice("لا توجد جلسة تشغيل؛ اضغط تشغيل لفتح منصة الموسيقى");return;
        }
        MediaController.TransportControls t=c.getTransportControls();
        try{switch(a){
        case 0:case 4:if(supports(c,PlaybackState.ACTION_SEEK_TO)){long d=duration(c);long pos=Math.max(0,position(c)+(a==0?-15000:15000));t.seekTo(d>0?Math.min(d,pos):pos);}else notice("التقديم والتأخير غير مدعومين");break;
        case 1:if(supports(c,PlaybackState.ACTION_SKIP_TO_PREVIOUS))t.skipToPrevious();else notice("السابق غير مدعوم");break;
        case 2:if(c.getPlaybackState()!=null&&c.getPlaybackState().getState()==PlaybackState.STATE_PLAYING)t.pause();else t.play();break;
        case 3:if(supports(c,PlaybackState.ACTION_SKIP_TO_NEXT))t.skipToNext();else notice("التالي غير مدعوم");break;
        }}catch(Exception e){notice("تعذر التحكم بالمنصة");}
    }
    private class ToyotaBadge extends View{
        final Paint p=new Paint(3);ToyotaBadge(Context c){super(c);}
        protected void onDraw(Canvas c){
            c.save();c.scale(getWidth()/254f,getHeight()/149f);
            p.setColor(Color.WHITE);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(7);
            p.setShader(new LinearGradient(0,12,0,112,new int[]{0xffffffff,0xffc5cdd0,0xff69797e,0xfff2f5f5},null,Shader.TileMode.CLAMP));
            c.drawOval(40,7,214,107,p);c.drawOval(40,8,214,64,p);c.drawOval(103,9,151,106,p);
            p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(0xffed2736);p.setTextSize(29);p.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));p.setTextAlign(Paint.Align.CENTER);c.drawText("TOYOTA",127,139,p);c.restore();
        }
    }
    private class ProjectionBadge extends View{
        final Paint p=new Paint(3);ProjectionBadge(Context c){super(c);}
        protected void onDraw(Canvas c){c.save();c.scale(getWidth()/96f,getHeight()/96f);
            Path a=new Path();a.moveTo(48,7);a.lineTo(89,76);a.lineTo(48,61);a.lineTo(7,76);a.close();p.setColor(0xff279bff);c.drawPath(a,p);
            a.reset();a.moveTo(48,38);a.lineTo(68,79);a.lineTo(48,69);a.lineTo(28,79);a.close();p.setColor(Color.WHITE);c.drawPath(a,p);c.restore();}
    }
    private class Scenery extends View{
        final Paint p=new Paint(3);Scenery(Context c){super(c);}
        protected void onDraw(Canvas c){
            c.save();c.scale(getWidth()/1280f,getHeight()/720f);
            if(scenePhoto==null){
                p.setShader(new LinearGradient(0,0,0,390,new int[]{0xff192d45,0xff6f5260,0xffb17f62,0xff102329},null,Shader.TileMode.CLAMP));c.drawRect(0,0,1280,390,p);p.setShader(null);
                Path m=new Path();m.moveTo(0,270);m.lineTo(120,155);m.lineTo(230,205);m.lineTo(425,69);m.lineTo(590,230);m.lineTo(735,114);m.lineTo(890,217);m.lineTo(1050,160);m.lineTo(1280,250);m.lineTo(1280,720);m.lineTo(0,720);m.close();p.setColor(0xff10292d);c.drawPath(m,p);
                Path road=new Path();road.moveTo(0,720);road.cubicTo(510,440,1310,460,950,335);road.cubicTo(1370,450,1240,570,1040,720);road.close();p.setColor(0xff394144);c.drawPath(road,p);
            }
            p.setStyle(Paint.Style.STROKE);
            Path edge=new Path();edge.moveTo(6,52);edge.cubicTo(5,22,100,61,250,54);edge.cubicTo(420,45,400,9,575,9);edge.moveTo(1274,52);edge.cubicTo(1240,62,1080,55,970,55);edge.cubicTo(900,55,850,8,790,8);
            edge.moveTo(7,100);edge.cubicTo(3,270,4,570,14,627);edge.cubicTo(20,699,118,711,235,711);edge.lineTo(1050,711);edge.cubicTo(1180,711,1272,680,1274,600);
            for(int k=7;k>=1;k--){p.setStrokeWidth(k*3f);p.setColor((accent&0xffffff)|((8+(7-k)*5)<<24));c.drawPath(edge,p);}
            p.setStrokeWidth(3.5f);p.setColor(accent);c.drawPath(edge,p);
            p.setColor(Color.WHITE);p.setShader(new LinearGradient(0,0,1280,720,new int[]{0xffe9fff0,accent,0xffbaffd4,accent,0xffe9fff0},null,Shader.TileMode.CLAMP));p.setStrokeWidth(1.3f);c.drawPath(edge,p);p.setShader(null);
            p.setStyle(Paint.Style.FILL);c.restore();
        }
    }
}
