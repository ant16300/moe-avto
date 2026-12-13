package ru.ant16300.moeavto;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.View;


/** Original bundled body-type illustrations, not exact manufacturer images. */
final class GarageArtwork extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int profile;
    private final boolean dark;
    private float glow;
    private android.animation.ValueAnimator animator;
    boolean hasLamps() { return profile != 8; }
    void flash() {
        if(!hasLamps() || !android.animation.ValueAnimator.areAnimatorsEnabled()) return;
        if(animator != null) animator.cancel();
        animator=android.animation.ValueAnimator.ofFloat(0f,1f);
        animator.setDuration(1100);
        animator.setInterpolator(new android.view.animation.LinearInterpolator());
        animator.addUpdateListener(a->{glow=HeadlightPhoto.intensity((Float)a.getAnimatedValue());invalidate();});
        animator.start();
    }
    @Override protected void onDetachedFromWindow(){if(animator!=null){animator.cancel();animator=null;}glow=0;super.onDetachedFromWindow();}

    static final String BODY_KEY="artworkBody";
    static final String[] BODY_NAMES={"Автоматически","Седан","Хэтчбек","Универсал","Лифтбек","Кроссовер","Внедорожник","Пикап","Минивэн","Купе","Фургон"};
    private static final String[] BODY_IDS={"","sedan","hatch","estate","fastback","crossover","suv","pickup","minivan","coupe","van"};
    private static final int[] BODY_PROFILES={-1,0,9,4,17,10,11,12,13,14,18};
    static String bodyId(int position){return position>=0&&position<BODY_IDS.length?BODY_IDS[position]:"";}
    // The form's persisted bodyType is authoritative; legacy artwork metadata
    // must not override a user-selected vehicle body.
    static String selectedBodyId(String bodyType){
        if("Кабриолет".equals(bodyType))return "coupe";
        return bodyId(java.util.Arrays.asList(BODY_NAMES).indexOf(bodyType));
    }
    static GarageArtwork forVehicle(Context context,org.json.JSONObject vehicle,boolean dark){
        return new GarageArtwork(context,vehicle.optString("name"),vehicle.optInt("year"),
            vehicle.optString("type"),dark,selectedBodyId(vehicle.optString("bodyType")));
    }
    static int bodyPosition(String id){for(int i=1;i<BODY_IDS.length;i++)if(BODY_IDS[i].equals(id))return i;return 0;}
    static int resolvedProfile(String name,int year,String type,String bodyId){
        int automatic=profile(name,year,type);
        if(automatic==6||automatic==7||automatic==8)return automatic;
        int choice=bodyPosition(bodyId);
        return choice==0?automatic:BODY_PROFILES[choice];
    }

    private final int fascia;
    private final int geometry;
    // Only select model-specific geometry for known generation and body.
    // Unknown or contradictory metadata keeps the honest generic illustration.
    static int modelGeometry(String name,int year,String bodyId){
        String n=" "+VehiclePhotos.normalize(name==null?"":name)+" ";
        boolean automatic=bodyId==null||bodyId.isEmpty();
        boolean kalina=words(n,"lada kalina 2","lada kalina 2192","lada kalina ii")
            ||words(n,"lada kalina")&&year>=2013&&year<=2018;
        boolean hatch="hatch".equals(bodyId)||automatic&&words(n,"2192","хэтчбек","hatchback");
        if(kalina&&year>=2013&&year<=2018&&hatch&&!words(n,"2194","cross","универсал","wagon","estate"))return 1;
        if(words(n,"geely monjaro")&&year>=2021&&year<=2024&&(automatic||"crossover".equals(bodyId)||"suv".equals(bodyId)))return 2;
        return 0;
    }
    static float modelWheelbaseRatio(int geometry){
        return geometry==1?2476f/3893f:geometry==2?2845f/4770f:0f;
    }
    static float modelHeightRatio(int geometry){
        return geometry==1?1500f/3893f:geometry==2?1689f/4770f:0f;
    }
    private float frontAxle(){
        // Kalina's documented front overhang is 774 mm; Monjaro's
        // overhang distribution here is illustrative, not measured.
        return geometry==1?12+264*774f/3893f:geometry==2?64:60;
    }
    private float rearAxle(){
        return geometry==0?223:frontAxle()+264*modelWheelbaseRatio(geometry);
    }
    GarageArtwork(Context context, String name, int year, String type, boolean dark) {
        this(context,name,year,type,dark,"");
    }
    GarageArtwork(Context context,String name,int year,String type,boolean dark,String bodyId) {
        super(context);
        this.dark=dark;
        this.profile=resolvedProfile(name,year,type,bodyId);
        this.fascia=frontStyle(name,year);
        this.geometry=(profile==6||profile==7||profile==8)?0:modelGeometry(name,year,bodyId);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    // A compact set of original visual motifs, not manufacturer drawings.
    static int frontStyle(String name,int year){
        String n=" "+VehiclePhotos.normalize(name==null?"":name)+" ";
        if(words(n,"lada kalina 2","lada kalina 2192","lada kalina 2194")||words(n,"lada kalina")&&year>=2013)return 1;
        if(words(n,"lada vesta")&&(year>=2023||words(n,"ng","нг")))return 2;
        if(words(n,"geely monjaro"))return 3;
        if(words(n,"toyota camry")){
            if(words(n,"xv80")||year>=2024&&!words(n,"xv40","xv50","xv70"))return 4;
            if(words(n,"xv70")||year>=2017&&!words(n,"xv40","xv50"))return 5;
            return 6;
        }
        if(words(n,"bmw"))return 7;
        if(words(n,"audi"))return 8;
        if(words(n,"mercedes","mercedes benz"))return 9;
        if(words(n,"volkswagen"))return 10;
        if(words(n,"kia"))return 11;
        if(words(n,"hyundai"))return 12;
        if(words(n,"haval","chery","geely"))return 13;
        if(words(n,"lada 2105","lada 2107","lada 2104","lada niva","lada 2121"))return 14;
        if(words(n,"lada 2101","lada 2102","lada 2103","lada 2106"))return 15;
        if(words(n,"tesla","byd seal","byd dolphin"))return 16;
        return 0;
    }

    // Profiles preserve existing numbers; new shapes are shared by related model families.
    // 0 sedan, 1 Vesta, 2 Granta, 3 classic off-road, 4 estate, 5 Vesta NG,
    // 6 truck, 7 motorcycle, 8 trailer, 9 hatchback, 10 crossover, 11 box SUV,
    // 12 pickup, 13 minivan, 14 coupe, 15 Kalina, 16 Monjaro, 17 fastback, 18 van.
    private static boolean words(String n,String... names) {
        for(String name:names)if(n.contains(" "+name+" "))return true;
        return false;
    }
    static int profile(String name, int year, String type) {
        if ("Грузовой".equals(type)) return 6;
        if ("Мотоцикл".equals(type)) return 7;
        if ("Прицеп".equals(type)) return 8;
        String n=" "+VehiclePhotos.normalize(name==null?"":name)+" ";
        boolean lada=words(n,"lada");
        if(lada && words(n,"vesta"))
            return words(n,"sw","универсал","wagon")?4:(year>=2023||words(n,"ng","нг")?5:1);
        if(lada && words(n,"granta"))return words(n,"liftback","лифтбек")?17:words(n,"универсал","wagon")?4:2;
        if(lada && words(n,"kalina"))return words(n,"универсал","wagon")?4:15;
        if(lada && words(n,"niva","нива","4x4","2121","2131"))return words(n,"travel","тревел")?10:3;
        if(words(n,"chevrolet niva","chevrolet нива","шевроле нива"))return 3;
        if(words(n,"geely monjaro"))return 16;
        if(words(n,"lada 2102","lada 2104","lada largus"))return 4;
        if(words(n,"lada 2101","lada 2103","lada 2105","lada 2106","lada 2107","lada 21099","lada 2110","lada 2115","lada priora","лада приора"))return 2;
        if(words(n,"lada 2111"))return 4;
        if(words(n,"lada 2112"))return 9;
        if(words(n,"pickup","пикап","hilux","amarok","navara","l200","ranger","tundra","f 150","ram 1500","d max","poer","tacoma"))return 12;
        if(words(n,"minivan","минивэн","alphard","sienna","odyssey","carnival","sharan","touran","zafira","serena","v class","stepwgn"))return 13;
        if(words(n,"фургон","van","sprinter","transit","ducato","crafter","gazelle","газель","соболь","boxer","jumper","hiace","kangoo"))return 18;
        if(words(n,"land cruiser","landcruiser","prado","patrol","defender","g class","g wagen","wrangler","jimny","patriot","патриот","hunter","хантер","tank 300","tank 500","uaz","уаз"))return 11;
        if(words(n,"универсал","wagon","estate","variant","avant","touring","sw","combi","kombi","outback"))return 4;
        if(words(n,"купе","coupe","cabriolet","кабриолет","911","cayman","mustang","camaro","mx 5","brz","supra","tt","corvette"))return 14;
        if(words(n,"liftback","лифтбек","fastback","octavia","superb","arteon","stinger","model 3","model s","a7"))return 17;
        if(words(n,"кроссовер","suv","внедорожник","tiguan","touareg","duster","jolion","джолион","sportage","спортаж","tucson","tucson","туссан","creta","крета","seltos","sorento","santa fe","rav4","rav 4","cr v","crv","hr v","cx 5","cx 3","cx 30","cx 9","qashqai","x trail","juke","x1","x2","x3","x4","x5","x6","x7","q2","q3","q5","q7","q8","kodiaq","karoq","tiggo","atlas","coolray","tugella","haval f7","haval h6","outlander","asx","forester","crosstrek","vitara","kaptur","captur","arkana","model y","model x","atto 3"))return 10;
        if(words(n,"хэтчбек","hatchback","golf","polo","fabia","ibiza","clio","sandero","yaris","fit","jazz","swift","micra","note","picanto","ceed","i20","i30","a class","mini","208","308","corsa","fiesta","matiz","spark","lada 2108","lada 2109","lada 2114","lada 2113"))return 9;
        // Ambiguous names default to sedan rather than guessing an exact body.
        return 0;
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        // Give the dimension-based profiles room for their actual height.
        float drawingHeight=geometry==0?106f:120f;
        float scale=Math.min(getWidth()/284f,getHeight()/drawingHeight);
        c.save();
        c.translate((getWidth()-284f*scale)/2f,(getHeight()-drawingHeight*scale)/2f);
        c.scale(scale,scale);
        if(geometry!=0)c.translate(0,10);
        paint.setShader(new android.graphics.RadialGradient(142,94,1f,
            new int[]{dark?0x99101820:0x66526970,0x00000000},
            null,Shader.TileMode.CLAMP));
        c.save();c.translate(142,94);c.scale(137,9);c.translate(-142,-94);
        c.drawCircle(142,94,1f,paint);c.restore();paint.setShader(null);
        int color = 0xffc1cbd2;
        Path body = new Path();
        Path glass = new Path();
        if (profile == 7) {
            wheel(c, 79, 76); wheel(c, 205, 76);
            paint.setColor(color);
            paint.setStrokeWidth(5);
            c.drawLine(79, 76, 126, 46, paint); c.drawLine(126, 46, 161, 76, paint);
            c.drawLine(79, 76, 161, 76, paint); c.drawLine(161, 76, 191, 39, paint);
            c.drawLine(190, 39, 205, 76, paint); c.drawLine(181, 35, 202, 35, paint);
            c.drawRoundRect(112, 42, 168, 55, 5, 5, paint);
        } else if (profile == 8) {
            paint.setColor(color);
            c.drawRoundRect(42, 38, 209, 77, 5, 5, paint);
            paint.setStrokeWidth(4); c.drawLine(208, 73, 247, 80, paint);
            wheel(c, 120, 78);
        } else {
            body.moveTo(12, 72);
            if (profile == 6) {
                body.lineTo(13, 46); body.lineTo(34, 20); body.lineTo(93, 20);
                body.lineTo(93, 9); body.lineTo(253, 9); body.lineTo(263, 79);
                glass.moveTo(27, 47); glass.lineTo(45, 25); glass.lineTo(80, 25); glass.lineTo(80, 47);
            } else if (geometry==1) {
                // Kalina II 2192: short rear overhang, rounded hatch,
                // steep rear window, rising bonnet and tall cabin.
                float roof=79+17*1.21f-264*modelHeightRatio(geometry);
                body.lineTo(13,57);body.quadTo(17,48,38,44);
                body.lineTo(88,39);body.quadTo(110,roof+3,133,roof);
                body.quadTo(185,roof-1,230,roof+4);
                body.quadTo(247,roof+10,259,30);
                body.quadTo(273,45,276,65);body.lineTo(272,82);
                glass.moveTo(94,39);glass.quadTo(116,roof+9,138,roof+6);
                glass.lineTo(222,roof+9);glass.quadTo(239,roof+13,250,33);
                glass.lineTo(244,39);
            } else if (geometry==2) {
                // Monjaro I: long level hood, long roof and squared tail.
                float roof=77+17*1.21f-264*modelHeightRatio(geometry);
                body.lineTo(12,53);body.quadTo(15,44,30,42);
                body.lineTo(77,39);body.quadTo(92,roof,126,roof);
                body.lineTo(226,roof);body.quadTo(248,roof+2,256,32);
                body.lineTo(268,43);body.quadTo(275,48,276,68);
                body.lineTo(272,82);
                glass.moveTo(82,39);glass.quadTo(100,roof+5,127,roof+5);
                glass.lineTo(224,roof+5);glass.quadTo(243,roof+6,250,34);
                glass.lineTo(252,39);
            } else if (profile==10||profile==11||profile==16) {
                // Taller body, shorter overhangs, pronounced hood and larger
                // wheel arches distinguish an original SUV illustration.
                boolean boxy=profile==11;
                body.lineTo(12,53);
                body.quadTo(13,44,28,42);
                body.lineTo(62,40);
                body.quadTo(77,boxy?8:12,113,boxy?8:12);
                body.lineTo(boxy?229:215,boxy?8:12);
                body.quadTo(239,boxy?9:14,251,boxy?26:33);
                body.lineTo(268,43);
                body.quadTo(275,50,275,68);
                body.lineTo(270,78);
                body.lineTo(19,78);
                glass.moveTo(67,40);
                glass.quadTo(85,boxy?13:17,113,boxy?13:17);
                glass.lineTo(boxy?227:214,boxy?13:17);
                glass.quadTo(232,boxy?14:19,244,36);
                glass.lineTo(67,40);
            } else {
                float roof=profile==14?35:profile==11||profile==18?9:profile==13?13:profile==3?20:profile==10||profile==16?17:profile==12?19:profile==2||profile==15?30:25;
                float back=profile==12?155:profile==11||profile==18?246:profile==13?235:profile==3||profile==4||profile==10||profile==16?210:profile==9||profile==15?202:profile==2?170:181;
                float lip=profile==5?41:profile==11||profile==12?39:profile==16?40:profile==10?43:profile==18||profile==13?45:49;
                float rear=profile==11||profile==18?266:profile==13?258:profile==3||profile==4||profile==10||profile==16?243:profile==9||profile==15?240:222;
                float frontGlass=profile==18||profile==13?60:74;
                body.quadTo(13,56,32,lip);
                body.lineTo(frontGlass-10,46);
                body.quadTo(frontGlass+17,roof,120,roof);
                body.lineTo(back,roof);
                if(profile==12){body.lineTo(169,50);body.lineTo(268,50);body.lineTo(276,74);}
                else if(profile==17||profile==14){body.quadTo(back+15,roof+4,251,54);body.quadTo(274,57,276,74);}
                else{body.quadTo(back+13,roof,rear,47);body.quadTo(274,49,276,74);}
                body.lineTo(268,82);
                glass.moveTo(frontGlass,45);glass.quadTo(frontGlass+25,roof+4,121,roof+4);
                glass.lineTo(back,roof+4);
                if(profile==12)glass.lineTo(162,45);
                else glass.quadTo(back+8,roof+4,rear-8,45);
            }
            body.lineTo(19, 82); body.close(); glass.close();
            paint.setShader(new LinearGradient(0, 12, 0, 85,
                new int[]{0xffffffff,0xfff1f5f7,0xffdce4e9,0xffaebdc6,0xff778b97},
                new float[]{0f,.35f,.59f,.83f,1f}, Shader.TileMode.CLAMP));
            c.drawPath(body, paint);
            paint.setShader(null);
            c.save();c.clipPath(body);
            // Lower body shading and the reflected shoulder line belong to
            // the original drawing; they do not represent a particular make.
            paint.setShader(new LinearGradient(0,60,0,84,
                new int[]{0x00ffffff,0x3394a8b5,0x66485e6a},null,Shader.TileMode.CLAMP));
            c.drawRect(10,60,278,85,paint);
            paint.setShader(null);
            // Sculpted shoulder and lower door surfaces, clipped to the body.
            if(profile!=6){
                Path shoulder=new Path();
                shoulder.moveTo(20,54);shoulder.cubicTo(63,49,94,49,128,50);
                shoulder.cubicTo(174,51,219,47,270,53);
                shoulder.lineTo(270,61);shoulder.cubicTo(214,55,174,59,126,58);
                shoulder.cubicTo(81,58,50,59,20,60);shoulder.close();
                paint.setShader(new LinearGradient(0,49,0,62,
                    new int[]{0x88ffffff,0x33ffffff,0x008fa5b1,0x33738b98},
                    null,Shader.TileMode.CLAMP));
                c.drawPath(shoulder,paint);paint.setShader(null);
                Path sill=new Path();
                sill.moveTo(25,70);sill.quadTo(140,67,259,70);
                sill.lineTo(259,78);sill.quadTo(140,76,25,78);sill.close();
                paint.setShader(new LinearGradient(0,68,0,79,
                    new int[]{0x00768a96,0x39768a96,0x778497a3},
                    null,Shader.TileMode.CLAMP));
                c.drawPath(sill,paint);paint.setShader(null);
            }
            c.restore();
            paint.setShader(new LinearGradient(0,12,0,47,
                new int[]{0xff829da9,0xff46616e,0xff203742},
                null,Shader.TileMode.CLAMP));
            c.drawPath(glass, paint);
            paint.setShader(null);
            if (profile != 6) {
                c.save();c.clipPath(glass);
                paint.setColor(0xff263b46);paint.setStrokeWidth(4);
                c.drawLine(139,8,136,47,paint);
                if(profile!=14&&profile!=12){
                    paint.setStrokeWidth(2.5f);c.drawLine(201,8,197,47,paint);
                }
                paint.setColor(0x35ffffff);paint.setStrokeWidth(2);
                c.drawLine(62,43,123,12,paint);
                c.restore();
                // Body crease, handles and rocker give the outline a more car-like appearance.
                if(isTallUtility()){
                    c.save();c.clipPath(body);
                    paint.setColor(0xff455762);
                    c.drawRect(10,73,276,83,paint);
                    paint.setColor(0xffadbbc3);
                    c.drawRect(84,74,198,76,paint);
                    c.restore();
                }
                c.save();c.clipPath(body);
                float bottom=isTallUtility()?72:76;
                paint.setColor(0xff8e9da6);paint.setStrokeWidth(.8f);
                Path frontDoor=new Path();
                frontDoor.moveTo(139,45);frontDoor.lineTo(139,bottom-3);
                frontDoor.quadTo(138,bottom,134,bottom);frontDoor.lineTo(91,bottom);
                frontDoor.quadTo(84,bottom-1,83,bottom-9);
                frontDoor.lineTo(82,49);
                paint.setStyle(Paint.Style.STROKE);c.drawPath(frontDoor,paint);
                if(profile!=14&&profile!=12){
                    Path rearDoor=new Path();
                    rearDoor.moveTo(197,45);rearDoor.lineTo(202,bottom-10);
                    rearDoor.quadTo(200,bottom,193,bottom);
                    rearDoor.lineTo(142,bottom);
                    c.drawPath(rearDoor,paint);
                }
                paint.setStyle(Paint.Style.FILL);
                handle(c,126,54);
                if(profile!=14&&profile!=12)handle(c,181,54);
                // Side mirror with a white upper shell and dark support.
                float mirrorX=(profile==13||profile==18)?60:76;
                float mirrorY=isTallUtility()?40:45;
                paint.setColor(0xff455762);
                c.drawRoundRect(mirrorX,mirrorY+2,mirrorX+10,mirrorY+7,2,2,paint);
                paint.setShader(new LinearGradient(0,mirrorY-4,0,mirrorY+5,
                    new int[]{0xfffefefe,0xffdce5eb,0xff899da9},null,Shader.TileMode.CLAMP));
                c.drawRoundRect(mirrorX-7,mirrorY-4,mirrorX+9,mirrorY+4,3,3,paint);
                paint.setShader(null);
                c.restore();
                paint.setColor(0xff293c47);
                c.drawRoundRect(15,lampY()+5,36,lampY()+13,3,3,paint);
                if(fascia==3||fascia==7||fascia==13){
                    paint.setColor(0xff9caeb7);paint.setStrokeWidth(1);
                    for(int i=0;i<4;i++)c.drawLine(18+i*5,lampY()+6,18+i*5,lampY()+12,paint);
                }else if(fascia!=16){
                    paint.setColor(0xff9caeb7);paint.setStrokeWidth(1);
                    c.drawLine(17,lampY()+8,34,lampY()+8,paint);
                    c.drawLine(17,lampY()+11,34,lampY()+11,paint);
                }
                paint.setColor(0xfff0f9fc);
                c.drawPath(lampPath(),paint);
                paint.setColor(0xffb33e3d);
                if(geometry==1){
                    // The hatchback's rear lamp follows the rear pillar,
                    // unlike the horizontal lamps of the SUV illustration.
                    Path rearLamp=new Path();
                    rearLamp.moveTo(257,32);rearLamp.quadTo(266,42,270,55);
                    rearLamp.lineTo(264,56);rearLamp.quadTo(260,42,252,35);
                    rearLamp.close();c.drawPath(rearLamp,paint);
                }else c.drawRoundRect(250,56,270,61,2,2,paint);
            }
            c.save();c.clipPath(body);
            paint.setColor(0xff536873);
            float wheelY=isTallUtility()?77:79;
            float archRadius=isTallUtility()||geometry==1?24:20;
            c.drawCircle(frontAxle(),wheelY,archRadius,paint);c.drawCircle(rearAxle(),wheelY,archRadius,paint);
            c.restore();
            if(isTallUtility()||geometry==1){
                largeWheel(c,frontAxle(),wheelY);largeWheel(c,rearAxle(),wheelY);
            }else{
                wheel(c,frontAxle(),wheelY);wheel(c,rearAxle(),wheelY);
            }
        }
        // Illustrative lights on the drawing, not claimed as the real model geometry.
        if (hasLamps()) {
            float x=profile==7?202:profile==6?23:18+lampWidth()/2;
            float y=profile==7?36:profile==6?56:lampY();
            if(profile==6||profile==7){paint.setColor(0xffdce7e9);c.drawRoundRect(x-5,y-3,x+5,y+3,2,2,paint);}
            if(glow>0){
                float radius=28;
                paint.setColor(0xffffffff);
                paint.setShader(new android.graphics.RadialGradient(x,y,radius,new int[]{0xfffff9e9,0x55e6f4ff,0x00e6f4ff},new float[]{0f,.35f,1f},Shader.TileMode.CLAMP));
                paint.setAlpha(Math.round(glow*220));c.drawCircle(x,y,radius,paint);
                paint.setShader(null);paint.setColor(0xfffff9e9);paint.setAlpha(Math.round(glow*225));
                float half=profile==6||profile==7?5:lampWidth()/2;
                if(profile==6||profile==7)c.drawRoundRect(x-half,y-2,x+half,y+2,2,2,paint);
                else c.drawPath(lampPath(),paint);
                paint.setAlpha(255);
            }
        }
        c.restore();
    }

    private void handle(Canvas c,float x,float y){
        paint.setColor(0xff778d99);
        c.drawRoundRect(x,y-1,x+11,y+2,1.5f,1.5f,paint);
        paint.setColor(0xffe6edf1);paint.setStrokeWidth(.9f);
        c.drawLine(x+1,y-1,x+10,y-1,paint);
    }

    private boolean isTallUtility(){return geometry==2||profile==10||profile==11||profile==16;}
    private void largeWheel(Canvas canvas,float x,float y){
        canvas.save();
        canvas.scale(1.21f,1.21f,x,y);
        wheel(canvas,x,y);
        canvas.restore();
    }

    private float lampY(){if(geometry==1)return 51;if(geometry==2)return 49;return profile==5||profile==16||profile==11||profile==12?49:profile==10?51:56;}
    private float lampWidth(){
        if(fascia==14||fascia==15)return 13;
        if(fascia==2||fascia==3||fascia==4||fascia==12||fascia==16)return 30;
        return profile==3||profile==11?11:profile==5||profile==16?30:profile==15?18:23;
    }
    private Path lampPath(){
        float x=18,y=lampY(),w=lampWidth();
        Path p=new Path();
        if(fascia==15||profile==3){
            p.addOval(x,y-4,x+w,y+4,Path.Direction.CW);
        }else if(fascia==14){
            p.addRect(x,y-3,x+w,y+3,Path.Direction.CW);
        }else if(fascia==2||fascia==4||fascia==8||fascia==12||fascia==16){
            p.moveTo(x,y+2);p.lineTo(x+2,y-2);p.lineTo(x+w,y-4);p.lineTo(x+w-4,y);p.close();
        }else if(fascia==3||fascia==7||fascia==10||fascia==11||fascia==13){
            p.moveTo(x,y-3);p.lineTo(x+w,y-2);p.lineTo(x+w-4,y+2);p.lineTo(x+3,y+3);p.close();
        }else{
            p.moveTo(x,y+2);p.quadTo(x,y-3,x+5,y-3);p.lineTo(x+w,y-4);p.quadTo(x+w-2,y+2,x+2,y+3);p.close();
        }
        return p;
    }

    private void wheel(Canvas canvas, float x, float y) {
        paint.setShader(new LinearGradient(x,y-17,x,y+17,
            new int[]{0xff41525d,0xff152027,0xff0a131a},null,Shader.TileMode.CLAMP));
        canvas.drawCircle(x,y,17,paint);
        paint.setShader(null);
        paint.setColor(0xff6d818d);canvas.drawCircle(x,y,12,paint);
        paint.setColor(0xff263942);canvas.drawCircle(x,y,10.5f,paint);
        paint.setColor(0xffc7d4da);paint.setStrokeWidth(2.1f);
        for(int i=0;i<5;i++){
            double angle=i*Math.PI*2/5-Math.PI/2;
            canvas.drawLine(x+(float)Math.cos(angle)*3,y+(float)Math.sin(angle)*3,
                x+(float)Math.cos(angle)*9,y+(float)Math.sin(angle)*9,paint);
        }
        paint.setColor(0xff9fb0b9);canvas.drawCircle(x,y,3.8f,paint);
        paint.setColor(0xff3e5560);canvas.drawCircle(x,y,1.9f,paint);
    }
}
