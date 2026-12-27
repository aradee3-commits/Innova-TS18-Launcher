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
import com.google.android.gms.maps.MapView;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.CameraPosition;

public class MainActivity extends Activity {
    private android.content.SharedPreferences prefs;
    private FrameLayout root;
    private float sx=1, sy=1;
    private int accent;
    private Bitmap scenePhoto, carPhoto;
    private static final int PICK_SCENE=301, PICK_CAR=302, MAP_PERMISSION=303, IMAGE_PERMISSION=304;
    private int pendingImageRequest=PICK_CAR;
    private MapView mapView;
    private GoogleMap googleMap;
    private CameraPosition mapCamera=new CameraPosition(new LatLng(24.0,45.0),5f,0f,0f);
    private boolean mapStarted;
    private boolean activityStarted;
    private boolean resumed;
    private boolean followLocation;
    private TextView clock,date,track,artist,source,elapsed,total,play;
    private ImageView album;
    private SeekBar seek;
    private boolean dragging;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private MediaController controller;
    private final String[] defaultApps={"com.android.chrome",""};
    private final String[] defaultLabels={"المتصفح","اختصار"};
    private final String[] defaultSymbols={"◎","+"};
    private final Runnable refresh=new Runnable(){public void run(){update();handler.postDelayed(this,1000);}};
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        if(b!=null)pendingImageRequest=b.getInt("pendingImageRequest",PICK_CAR);
        prefs=getSharedPreferences("innova_layout",MODE_PRIVATE);
        accent=prefs.getInt("accent",0xff28ed70);
        loadScene();
        followLocation=prefs.getBoolean("mapFollow",false);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        root=new FrameLayout(this);
        root.setBackgroundColor(0xff020a0b);
        setContentView(root);
        root.addOnLayoutChangeListener((v,l,t,r,bot,ol,ot,or,ob)->{
            if(r-l!=or-ol || bot-t!=ob-ot) root.post(()->build());
        });
    }
    @Override protected void onStart(){super.onStart();activityStarted=true;if(mapView!=null&&!mapStarted){mapView.onStart();mapStarted=true;}}
    @Override protected void onResume(){super.onResume();resumed=true;if(mapView!=null){mapView.onResume();if(followLocation&&hasLocation())startLocation();}handler.removeCallbacks(refresh);handler.post(refresh);}
    @Override protected void onPause(){if(googleMap!=null){try{googleMap.setMyLocationEnabled(false);}catch(Exception ignored){}}if(mapView!=null)mapView.onPause();resumed=false;handler.removeCallbacks(refresh);super.onPause();}
    @Override protected void onStop(){if(mapView!=null&&mapStarted){mapView.onStop();mapStarted=false;}activityStarted=false;super.onStop();}
    @Override public void onLowMemory(){super.onLowMemory();if(mapView!=null)mapView.onLowMemory();}
    @Override protected void onDestroy(){handler.removeCallbacks(refresh);releaseMap();super.onDestroy();}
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
        releaseMap();
        sx=root.getWidth()/1280f;sy=root.getHeight()/720f;root.removeAllViews();
        if(scenePhoto!=null){
            ImageView wallpaper=new ImageView(this);wallpaper.setScaleType(ImageView.ScaleType.CENTER_CROP);wallpaper.setImageBitmap(scenePhoto);
            add(root,wallpaper,0,0,1280,720);
            View shade=new View(this);shade.setBackgroundColor(prefs.getInt("wallDim",100)<<24);add(root,shade,0,0,1280,720);
        }
        add(root,new Scenery(this),0,0,1280,720);
        label(root,"⌂",24,4,55,47,35,Color.WHITE,true).setOnClickListener(v->update());
        label(root,"Innova TS18",86,4,240,47,21,0xffbdd0cf,false);
        label(root,"الواجهة الرئيسية",925,4,320,47,24,Color.WHITE,true);
        FrameLayout nav=box(30,66,565,628);
        label(nav,"Google Maps",18,4,527,42,28,Color.WHITE,true);
        makeMap(nav);
        control(nav,"موقعي",12,565,170,50,()->requestMapLocation());
        control(nav,"فتح Google Maps",190,565,363,50,()->openGoogleMaps());
        FrameLayout car= new FrameLayout(this);
        car.setClipChildren(true);add(root,car,930,66,320,147);
        if(carPhoto!=null){
            ImageView image=new ImageView(this);image.setImageBitmap(carPhoto);image.setScaleType(prefs.getBoolean("carFill",false)?ImageView.ScaleType.CENTER_CROP:ImageView.ScaleType.FIT_CENTER);
            FrameLayout.LayoutParams cp=new FrameLayout.LayoutParams(-1,-1);car.addView(image,cp);
            float scale=prefs.getInt("carSize",100)/100f;
            image.setScaleX(scale);image.setScaleY(scale);
            image.setTranslationX(prefs.getInt("carX",0)*sx);image.setTranslationY(prefs.getInt("carY",0)*sy);
        }else{
            label(car,"INNOVA",0,30,320,72,42,Color.WHITE,true);
            label(car,"اضغط لاختيار صورة أو شعار",0,105,320,32,17,Color.WHITE,false);
        }
        car.setOnClickListener(v->chooseImage(PICK_CAR));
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
        String projection=prefs.getString("projection","");
        Drawable projectionIcon=appIcon(projection);
        if(projectionIcon!=null){ImageView iv=new ImageView(this);iv.setImageDrawable(projectionIcon);iv.setScaleType(ImageView.ScaleType.FIT_CENTER);add(phone,iv,64,30,66,66);}
        else label(phone,"▣",8,20,178,86,60,accent,true);
        label(phone,"Android Auto",4,108,186,48,22,Color.WHITE,true);
        label(phone,appLabel(projection,"ربط الجوال"),8,160,178,36,17,0xffb3cccc,false);
        phone.setOnClickListener(v->openProjection());
        phone.setOnLongClickListener(v->{pick("projection","اختيار تطبيق ربط الهاتف (ZLink / TLink / AutoKit)",null);return true;});
        dock(607,0,"الإعدادات","⚙",null);
        dock(770,1,"التطبيقات","▦",null);
        for(int i=0;i<2;i++)dock(933+163*i,i+2,defaultLabels[i],defaultSymbols[i],prefs.getString("slot"+i,defaultApps[i]));
        FrameLayout colors=box(607,594,643,100);
        label(colors,"لون الواجهة",8,5,170,33,20,Color.WHITE,true);
        control(colors,"◉",179,5,54,32,()->customColor());
        int[] palette={0xff28ed70,0xff168dff,0xffae47ff,0xffff3555,0xffff951c,0xffffd21f,0xff25d9e8};
        for(int i=0;i<palette.length;i++){
            int c=palette[i];TextView t=label(colors,c==accent?"✓":"",28+i*85,48,42,42,23,Color.WHITE,true);
            GradientDrawable d=new GradientDrawable();d.setShape(GradientDrawable.OVAL);d.setColor(c);d.setStroke(2,0xffe0eeee);t.setBackground(d);t.setContentDescription("تغيير لون الواجهة");t.setOnClickListener(v->setAccent(c));
        }
        update();
    }
    private void dock(int x,int index,String title,String symbol,String pkg){
        FrameLayout f=box(x,475,154,100);
        Drawable icon=appIcon(pkg);
        if(icon!=null){ImageView iv=new ImageView(this);iv.setImageDrawable(icon);add(f,iv,58,8,38,38);}
        else label(f,symbol,8,5,138,48,34,Color.WHITE,true);
        label(f,appLabel(pkg,title),4,54,146,35,19,Color.WHITE,true);
        if(index==0)f.setOnClickListener(v->settingsMenu());
        else if(index==1)f.setOnClickListener(v->pick(null,"التطبيقات المثبتة",null));
        else{
            int slot=index-2;
            f.setOnClickListener(v->{String p=prefs.getString("slot"+slot,defaultApps[slot]);if(!launch(p))pick("slot"+slot,"اختيار التطبيق المفضل",null);});
            f.setOnLongClickListener(v->{pick("slot"+slot,"استبدال التطبيق المفضل",null);return true;});
        }
    }
    private void notice(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    private Bitmap loadPrivateImage(String name){
        try(java.io.InputStream in=openFileInput(name)){return BitmapFactory.decodeStream(in);}catch(Exception e){return null;}
    }
    private void loadScene(){
        scenePhoto=loadPrivateImage("wallpaper.jpg");
        carPhoto=loadPrivateImage("car.png");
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
    private boolean mapsConfigured(){
        try{
            ApplicationInfo info=getPackageManager().getApplicationInfo(getPackageName(),PackageManager.GET_META_DATA);
            String key=info.metaData==null?null:info.metaData.getString("com.google.android.geo.API_KEY");
            return key!=null&&!key.trim().isEmpty()&&!key.equals("NOT_CONFIGURED");
        }catch(Exception e){return false;}
    }
    private void openGoogleMaps(){
        if(!launch("com.google.android.apps.maps"))notice("تطبيق Google Maps غير مثبت أو غير متاح على الشاشة");
    }
    private void openProjection(){
        String selected=prefs.getString("projection","");
        if(launch(selected))return;
        pick("projection","اختر تطبيق ربط الهاتف المثبت على الشاشة",null);
    }
    private void mapFallback(FrameLayout nav,String message){
        label(nav,"Google Maps",10,155,545,70,42,Color.WHITE,true);
        TextView hint=label(nav,message,22,235,521,105,23,0xffb3cccc,false);
        hint.setMaxLines(3);hint.setEllipsize(null);
        control(nav,"فتح التطبيق الأصلي",65,367,435,66,()->openGoogleMaps());
    }
    private void makeMap(FrameLayout nav){
        if(!mapsConfigured()){mapFallback(nav,"الخريطة داخل الإطار تحتاج تفعيل Maps SDK ومفتاح Google مخصصًا للتطبيق");return;}
        if(com.google.android.gms.common.GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(this)!=com.google.android.gms.common.ConnectionResult.SUCCESS){
            mapFallback(nav,"خدمات Google Play غير متاحة؛ استخدم التطبيق الأصلي");return;
        }
        try{
            MapView created=new MapView(this);
            mapView=created;
            created.onCreate(null);
            add(nav,created,12,49,541,503);
            created.getMapAsync(map->{
                if(mapView!=created)return;
                googleMap=map;
                map.moveCamera(CameraUpdateFactory.newCameraPosition(mapCamera));
                map.getUiSettings().setZoomControlsEnabled(true);
                map.getUiSettings().setMapToolbarEnabled(true);
                if(resumed&&followLocation&&hasLocation())startLocation();
            });
            if(activityStarted){created.onStart();mapStarted=true;}
            if(resumed)created.onResume();
        }catch(Exception e){
            MapView failed=mapView;releaseMap();if(failed!=null)nav.removeView(failed);
            mapFallback(nav,"تعذر تشغيل خرائط Google داخل الإطار");
        }
    }
    private void releaseMap(){
        if(mapView!=null){
            try{
                if(googleMap!=null){mapCamera=googleMap.getCameraPosition();try{googleMap.setMyLocationEnabled(false);}catch(Exception ignored){}}
                if(resumed)mapView.onPause();
                if(mapStarted)mapView.onStop();
                mapView.onDestroy();
            }catch(Exception ignored){}
        }
        mapView=null;googleMap=null;mapStarted=false;
    }
    private boolean hasLocation(){
        return checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED||
               checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED;
    }
    private void requestMapLocation(){
        if(googleMap==null){notice("الخريطة داخل الإطار غير متاحة؛ افتح Google Maps");return;}
        if(!hasLocation()){
            new AlertDialog.Builder(this).setTitle("عرض موقعك على الخريطة")
            .setMessage("يستخدم التطبيق الموقع أثناء ظهور الواجهة فقط لعرضه في خرائط Google. يمكنك رفض الإذن واستخدام الخريطة دون موقعك.")
            .setPositiveButton("متابعة",(d,w)->requestPermissions(new String[]{android.Manifest.permission.ACCESS_FINE_LOCATION,android.Manifest.permission.ACCESS_COARSE_LOCATION},MAP_PERMISSION))
            .setNegativeButton("إلغاء",null).show();return;
        }
        followLocation=true;prefs.edit().putBoolean("mapFollow",true).apply();startLocation();
    }
    private void startLocation(){
        if(googleMap==null||!hasLocation()||!resumed)return;
        try{
            googleMap.setMyLocationEnabled(true);
            googleMap.getUiSettings().setMyLocationButtonEnabled(true);
        }catch(Exception e){notice("تعذر عرض الموقع");}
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
    private void stopLocation(){followLocation=false;prefs.edit().putBoolean("mapFollow",false).apply();if(googleMap!=null){try{googleMap.setMyLocationEnabled(false);}catch(Exception ignored){}}}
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
    private void settingsMenu(){String[] options={"إعدادات أندرويد","تغيير الواجهة الافتراضية","إذن التحكم بالموسيقى (الوصول للإشعارات)","فتح Google Maps","اختيار تطبيق ربط الهاتف","ترتيب التطبيقين المفضلين","اختيار لون مخصص","تخصيص الخلفية والسيارة","إيقاف تتبع الموقع"};
        new AlertDialog.Builder(this).setTitle("الإعدادات").setItems(options,(d,w)->{switch(w){case 0:openSettings(Settings.ACTION_SETTINGS);break;case 1:openSettings(Settings.ACTION_HOME_SETTINGS);break;case 2:openSettings(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);break;case 3:openGoogleMaps();break;case 4:pick("projection","اختيار تطبيق ربط الهاتف",null);break;case 5:reorder();break;case 6:customColor();break;case 7:visualMenu();break;case 8:stopLocation();break;}}).setNegativeButton("إغلاق",null).show();}
    private void reorder(){String[] n=new String[2];for(int i=0;i<2;i++)n[i]=appLabel(prefs.getString("slot"+i,defaultApps[i]),defaultLabels[i]);new AlertDialog.Builder(this).setTitle("اختر الخانة الأولى").setItems(n,(d,a)->new AlertDialog.Builder(this).setTitle("تبديلها مع").setItems(n,(d2,b)->{String p=prefs.getString("slot"+a,defaultApps[a]),q=prefs.getString("slot"+b,defaultApps[b]);prefs.edit().putString("slot"+a,q).putString("slot"+b,p).apply();build();}).show()).show();}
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
        protected void onDraw(Canvas c){c.save();c.scale(getWidth()/1280f,getHeight()/720f);if(scenePhoto==null){p.setShader(new LinearGradient(0,0,0,240,new int[]{0xff051115,0xff19333c,0xff0a1518},null,Shader.TileMode.CLAMP));c.drawRect(0,0,1280,240,p);p.setShader(null);
        Path m=new Path();m.moveTo(0,176);m.lineTo(175,87);m.lineTo(350,147);m.lineTo(620,53);m.lineTo(760,128);m.lineTo(920,91);m.lineTo(1280,170);m.lineTo(1280,240);m.lineTo(0,240);m.close();p.setColor(0xff0d242b);c.drawPath(m,p);}
        p.setStyle(Paint.Style.STROKE);p.setColor(accent);p.setStrokeWidth(3);p.setShadowLayer(12,0,0,accent);Path line=new Path();line.moveTo(0,78);line.cubicTo(300,12,510,87,720,65);line.cubicTo(940,40,1140,90,1280,52);c.drawPath(line,p);line.reset();line.moveTo(0,595);line.cubicTo(320,650,920,590,1280,603);c.drawPath(line,p);p.clearShadowLayer();p.setStyle(Paint.Style.FILL);c.restore();}
    }
}
