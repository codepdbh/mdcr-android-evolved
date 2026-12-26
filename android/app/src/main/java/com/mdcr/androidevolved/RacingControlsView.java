package com.mdcr.androidevolved;

import android.content.Context;
import android.content.SharedPreferences;
import android.app.AlertDialog;
import android.widget.EditText;
import android.widget.Toast;
import org.json.JSONObject;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import java.util.ArrayList;
import java.util.HashMap;

/**
 * On-screen controls drawn as icons, in the style of the MW port: round buttons, pedals and a steering
 * stick, no captions. One surface tracks independent fingers so steering and pedals can be held together.
 */
final class RacingControlsView extends View {
    /** The Xbox pad: 0-7 its analog buttons (A B X Y BLACK WHITE LT RT), 8-15 its digital ones. */
    interface Pad { void button(int code, boolean down); void steer(float x, boolean ramp); }
    static final String PREFS = "touch_layouts_v1";
    static final int A = 0, B = 1, X = 2, Y = 3, BLACK = 4, WHITE = 5, LT = 6, RT = 7,
            UP = 8, DOWN = 9, LEFT = 10, RIGHT = 11, START = 12, BACK = 13, LS = 14, RS = 15, STEER_LEFT = 16, STEER_RIGHT = 17;
    // Special controls that are no pad button.
    private static final int MODE = -1, STICK = -3, EDIT = -5;
    private static final int ROUND = 0, PEDAL = 1, WHEEL = 2;
    private final Pad pad;
    private final Runnable configureTilt, quit, toggleFps, padMap;
    private boolean steerLeft, steerRight, flip, haptic, mapTop, wide;
    private String style;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final ArrayList<Control> controls = new ArrayList<>();
    private final HashMap<Integer, Control> fingers = new HashMap<>();
    private boolean racing;
    private boolean lastGameMode;
    private boolean editing;
    private boolean hiddenByGamepad;
    private boolean gamepadConnected;
    private Control selected;
    private int dragPointer = -1;
    private float dragX, dragY;
    private final SharedPreferences layouts;
    private float scale;
    private static final int ACCENT = Color.rgb(255, 75, 62);
    private static final class Control {
        final RectF area;
        final String icon;
        final int scan, shape, color;
        final RectF original;
        String id;
        int held;
        float steering;
        Control(float x, float y, float w, float h, int shape, String icon, int scan, int color) {
            area = new RectF(x, y, x+w, y+h); original=new RectF(area); this.shape=shape; this.icon=icon; this.scan=scan; this.color=color;
        }
    }
    RacingControlsView(Context context, Pad pad, Runnable configureTilt, Runnable quit, Runnable toggleFps, Runnable padMap) {
        super(context); this.pad=pad;
        layouts=GameOptions.touch(context);this.padMap=padMap;
        mapTop=GameOptions.mapOnTop(context);wide=GameOptions.get(context,GameOptions.WIDE).equals("1");
        this.configureTilt=configureTilt;this.quit=quit;this.toggleFps=toggleFps;
        setContentDescription("Controles del juego");
        setHapticFeedbackEnabled(true);
        line.setStyle(Paint.Style.STROKE);line.setStrokeCap(Paint.Cap.ROUND);line.setStrokeJoin(Paint.Join.ROUND);
        text.setTextAlign(Paint.Align.CENTER);text.setTypeface(Typeface.create("sans-serif-condensed",Typeface.BOLD));
    }
    private void add(float x, float y, float size, String icon, int scan) {add(x,y,size,size,ROUND,icon,scan,0);}
    private void add(float x, float y, float w, float h, int shape, String icon, int scan, int color) {
        Control c=new Control(x,y,w,h,shape,icon,scan,color);
        // v3: the layout with the map on top; positions saved for the one before do not apply.
        c.id="v3."+(racing?"race."+style+(flip?".flip.":"."):"menu.")+scan;
        if(racing&&!editing&&layouts.getBoolean("hide."+scan,false))return;
        float factor=layouts.getFloat(c.id+".size",1);
        float cx=layouts.getFloat(c.id+".x",c.area.centerX()/(getWidth()/scale))*(getWidth()/scale);
        float cy=layouts.getFloat(c.id+".y",c.area.centerY()/(getHeight()/scale))*(getHeight()/scale);
        c.area.set(cx-w*factor/2,cy-h*factor/2,cx+w*factor/2,cy+h*factor/2);
        clamp(c);controls.add(c);
    }
    /** x, or its mirror image when the steering is on the right. */
    private float side(float x,float width,float w) {return flip?w-x-width:x;}
    /** Where the map ends on the screen, in pixels: the picture is centred, 16:9 or 4:3. */
    private float mapRight() {
        float pw=Math.min(getWidth(),getHeight()*(wide?16f/9:4f/3));
        return (getWidth()-pw)/2+pw*(GameOptions.MAP_X+GameOptions.MAP_SIZE)/720;
    }
    /** Alpha goes to each brush: no off-screen buffer for the whole screen. */
    @Override public boolean hasOverlappingRendering() {return false;}
    private void clamp(Control c) {
        float w=getWidth()/scale,h=getHeight()/scale;
        float dx=c.area.left<4?4-c.area.left:c.area.right>w-4?w-4-c.area.right:0;
        float dy=c.area.top<4?4-c.area.top:c.area.bottom>h-4?h-4-c.area.bottom:0;
        c.area.offset(dx,dy);
    }
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh) { layoutControls(); }
    void setGameMode(boolean driving) {
        if(editing||lastGameMode==driving)return;
        lastGameMode=driving;racing=driving;layoutControls();
    }
    boolean isDriving() {return racing&&!editing&&!hiddenByGamepad;}
    boolean tilting() {return style!=null&&style.equals("tilt");}
    void relayout() {layoutControls();}
    /** The pad was used while the controls were showing after a touch: get out of the way again. */
    void gamepadUsed() {
        if(!gamepadConnected||hiddenByGamepad||editing)return;
        releaseAll();hiddenByGamepad=true;invalidate();
    }
    /** A physical gamepad is connected: get out of the way until the screen is touched. */
    void setGamepadConnected(boolean connected) {
        if(gamepadConnected==connected)return;
        gamepadConnected=connected;
        hiddenByGamepad=connected&&!editing;
        releaseAll();
    }
    private void layoutControls() {
        releaseAll(); controls.clear();selected=null;dragPointer=-1;
        if(getWidth()==0)return;
        style=GameOptions.get(getContext(),GameOptions.STEER);flip=GameOptions.get(getContext(),GameOptions.SIDE).equals("right");
        haptic=GameOptions.get(getContext(),GameOptions.HAPTIC).equals("1");
        setAlpha(editing?1:Float.parseFloat(GameOptions.get(getContext(),GameOptions.ALPHA)));
        scale=Math.min(getResources().getDisplayMetrics().density, getWidth()/820f)*Float.parseFloat(GameOptions.get(getContext(),GameOptions.SIZE));
        float w=getWidth()/scale, h=getHeight()/scale, bottom=h-20;
        add(w-62,16,46,"settings",EDIT);
        add(w-118,16,46,racing?"menu":"wheel",MODE);
        if(racing) {
            // Right of the map when it is on top, so nothing covers it.
            float tx=mapTop?Math.max(16,mapRight()/scale+10):16,ts=46;
            add(tx,16,ts,"pause",START);
            add(tx+54,16,ts,"map",BACK);        // navigation system
            add(tx+108,16,ts,"camera",BLACK);
            add(tx+162,16,ts,"lights",WHITE);
            add(tx+216,16,ts,"lookBack",Y);
            float row;                          // the d-pad's row, just above the steering
            if(style.equals("arrows")) {
                float d=112;row=bottom-d-58;
                add(side(20,2*d+14,w),bottom-d,d,"left",STEER_LEFT);
                add(side(20,2*d+14,w)+d+14,bottom-d,d,"right",STEER_RIGHT);
            } else if(style.equals("wheel")) {
                row=bottom-222;add(side(22,164,w),bottom-164,164,164,WHEEL,"stick",STICK,0);
            } else row=bottom-44;
            add(side(w-110,90,w),bottom-154,90,154,PEDAL,"gas",RT,0xFF1E7A4A);
            add(side(w-206,82,w),bottom-110,82,110,PEDAL,"brake",LT,0xFF8A2A2A);
            add(side(w-292,72,w),bottom-74,72,"handbrake",A);
            add(side(w-94,70,w),bottom-236,70,"nitro",X);
            add(side(w-180,64,w),bottom-192,64,"weight",B);
            add(side(w-262,60,w),bottom-156,60,"ability",LS);
            // d-pad: radar, hydraulics and music
            float rx=side(20,194,w);
            add(rx,row,44,"dpadLeft",LEFT);
            add(rx+50,row,44,"dpadUp",UP);
            add(rx+100,row,44,"dpadDown",DOWN);
            add(rx+150,row,44,"music",RIGHT);
        } else {
            float d=62,cx=24+d*1.5f,cy=bottom-d*1.5f;
            add(cx-d/2,cy-d*1.5f,d,"up",UP);
            add(cx-d/2,cy+d*.5f,d,"down",DOWN);
            add(cx-d*1.5f,cy-d/2,d,"left",LEFT);
            add(cx+d*.5f,cy-d/2,d,"right",RIGHT);
            add(24,bottom-262,60,42,ROUND,"LT",LT,0);
            add(152,bottom-262,60,42,ROUND,"RT",RT,0);
            float ax=w-126,ay=bottom-126,b=66;     // the Xbox diamond
            add(ax-b/2,ay+60-b/2,b,"A",A);
            add(ax+60-b/2,ay-b/2,b,"B",B);
            add(ax-60-b/2,ay-b/2,b,"X",X);
            add(ax-b/2,ay-60-b/2,b,"Y",Y);
            add(w-292,bottom-46,46,"white",WHITE);
            add(w-344,bottom-46,46,"black",BLACK);
            add(w/2-70,bottom-46,58,46,ROUND,"BACK",BACK,0);
            add(w/2+12,bottom-46,58,46,ROUND,"START",START,0);
        }
        invalidate();
    }

    // ---- Drawing -----------------------------------------------------------------------------------------

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if(hiddenByGamepad&&!editing)return;
        canvas.save(); canvas.scale(scale,scale);
        if(editing)canvas.drawColor(0x55000000);
        for(Control c:controls)drawControl(canvas,c);
        if(editing) {
            float w=getWidth()/scale;
            drawToolbarButton(canvas,new RectF(w/2-250,18,w/2-150,58),"RESTABLECER");
            drawToolbarButton(canvas,new RectF(w/2-142,18,w/2-102,58),"−");
            drawToolbarButton(canvas,new RectF(w/2-94,18,w/2-54,58),"+");
            drawToolbarButton(canvas,new RectF(w/2-46,18,w/2+58,58),"GUARDAR");
            drawToolbarButton(canvas,new RectF(w/2+66,18,w/2+170,58),"CANCELAR");
            if(racing)drawToolbarButton(canvas,new RectF(w/2-110,70,w/2+110,106),"Arrastra los botones para moverlos");
        }
        canvas.restore();
    }
    private void drawControl(Canvas canvas,Control c) {
        boolean on=c.held>0, picked=editing&&c==selected;
        float cx=c.area.centerX(),cy=c.area.centerY(),r=Math.min(c.area.width(),c.area.height())/2;
        int ink=on?ACCENT:0xE6FFFFFF;
        line.setStrokeWidth(Math.max(1.6f,r*.06f));
        if(c.shape==PEDAL) {
            float corner=c.area.width()*.28f;
            fill.setColor(on?0xD0E03226:(c.color&0x00FFFFFF)|0x99000000);
            canvas.drawRoundRect(c.area,corner,corner,fill);
            line.setColor(picked?0xFFFFCF69:on?0xFFFFB3AC:0x99FFFFFF);
            canvas.drawRoundRect(c.area,corner,corner,line);
            // Grip ridges like a real pedal, then the direction it drives.
            line.setColor(on?0xFFFFD9D5:0x66FFFFFF);
            float span=c.area.width()*.28f;
            for(int i=0;i<4;++i){float y=c.area.top+c.area.height()*(.52f+i*.11f);canvas.drawLine(cx-span,y,cx+span,y,line);}
            line.setColor(ink);line.setStrokeWidth(Math.max(2.4f,c.area.width()*.06f));
            chevron(canvas,cx,c.area.top+c.area.height()*.27f,c.area.width()*.22f,c.icon.equals("gas"));
            return;
        }
        fill.setColor(0x55000000);canvas.drawCircle(cx,cy+r*.06f,r,fill);
        fill.setColor(on?0xD0E03226:0x8C141C26);canvas.drawCircle(cx,cy,r,fill);
        int ring=faceColor(c);
        line.setColor(picked?0xFFFFCF69:on?0xFFFFB3AC:ring!=0?ring:0x8CFFFFFF);
        canvas.drawCircle(cx,cy,r-line.getStrokeWidth()/2,line);
        if(c.shape==WHEEL) {
            fill.setColor(on?ACCENT:0xCC3A4654);
            float knob=r*.4f,kx=cx+c.steering*(r-knob);
            canvas.drawCircle(kx,cy,knob,fill);line.setColor(0xB3FFFFFF);canvas.drawCircle(kx,cy,knob,line);
            line.setColor(0x80FFFFFF);chevronSide(canvas,cx-r*.78f,cy,r*.12f,true);chevronSide(canvas,cx+r*.78f,cy,r*.12f,false);
            return;
        }
        line.setColor(ink);fill.setColor(ink);line.setStrokeWidth(Math.max(2.2f,r*.1f));
        drawIcon(canvas,c,cx,cy,r,on);
    }
    private int faceColor(Control c) {
        if(c.icon.length()!=1)return 0;
        return c.scan==A?0xff74df8e:c.scan==B?0xffff7f86:c.scan==X?0xff80b8ff:c.scan==Y?0xffffd778:0;
    }
    private void drawIcon(Canvas canvas,Control c,float cx,float cy,float r,boolean on) {
        float s=r*.42f;
        switch(c.icon) {
            case "up": chevron(canvas,cx,cy,s,true);break;
            case "down": chevron(canvas,cx,cy,s,false);break;
            case "left": chevronSide(canvas,cx,cy,s,true);break;
            case "right": chevronSide(canvas,cx,cy,s,false);break;
            case "shiftUp": chevron(canvas,cx,cy-s*.3f,s*.8f,true);chevron(canvas,cx,cy+s*.35f,s*.8f,true);break;
            case "shiftDown": chevron(canvas,cx,cy-s*.35f,s*.8f,false);chevron(canvas,cx,cy+s*.3f,s*.8f,false);break;
            case "pause":
                canvas.drawRoundRect(cx-s*.6f,cy-s*.7f,cx-s*.18f,cy+s*.7f,s*.12f,s*.12f,fill);
                canvas.drawRoundRect(cx+s*.18f,cy-s*.7f,cx+s*.6f,cy+s*.7f,s*.12f,s*.12f,fill);break;
            case "settings":
                for(int i=-1;i<=1;++i){float y=cy+i*s*.62f,k=cx+(i==0?s*.35f:-s*.35f);
                    canvas.drawLine(cx-s*.85f,y,cx+s*.85f,y,line);canvas.drawCircle(k,y,s*.22f,fill);}break;
            case "menu":
                for(int i=0;i<4;++i){float x=cx+(i%2==0?-s*.5f:s*.5f),y=cy+(i<2?-s*.5f:s*.5f);
                    canvas.drawRoundRect(x-s*.36f,y-s*.36f,x+s*.36f,y+s*.36f,s*.1f,s*.1f,fill);}break;
            case "wheel":
                canvas.drawCircle(cx,cy,s*.9f,line);canvas.drawCircle(cx,cy,s*.2f,fill);
                canvas.drawLine(cx-s*.9f,cy,cx+s*.9f,cy,line);canvas.drawLine(cx,cy,cx,cy+s*.9f,line);break;
            case "camera":
                canvas.drawRoundRect(cx-s*.85f,cy-s*.45f,cx+s*.85f,cy+s*.6f,s*.2f,s*.2f,line);
                canvas.drawRect(cx-s*.35f,cy-s*.7f,cx+s*.1f,cy-s*.45f,fill);canvas.drawCircle(cx,cy+s*.08f,s*.3f,line);break;
            case "handbrake":
                canvas.drawCircle(cx,cy,s*.62f,line);
                canvas.drawArc(cx-s*.95f,cy-s*.95f,cx+s*.95f,cy+s*.95f,130,100,false,line);
                canvas.drawArc(cx-s*.95f,cy-s*.95f,cx+s*.95f,cy+s*.95f,-50,100,false,line);
                glyph(canvas,"P",cx,cy,s*.9f,on);break;
            case "nitro": glyph(canvas,"N₂O",cx,cy,s*.9f,on);break;
            case "accept":
                path.reset();path.moveTo(cx-s*.7f,cy);path.lineTo(cx-s*.15f,cy+s*.55f);path.lineTo(cx+s*.75f,cy-s*.5f);
                canvas.drawPath(path,line);break;
            case "map":
                path.reset();path.moveTo(cx-s*.9f,cy-s*.55f);path.lineTo(cx-s*.3f,cy-s*.8f);path.lineTo(cx+s*.3f,cy-s*.55f);
                path.lineTo(cx+s*.9f,cy-s*.8f);path.lineTo(cx+s*.9f,cy+s*.55f);path.lineTo(cx+s*.3f,cy+s*.8f);
                path.lineTo(cx-s*.3f,cy+s*.55f);path.lineTo(cx-s*.9f,cy+s*.8f);path.close();canvas.drawPath(path,line);
                canvas.drawLine(cx-s*.3f,cy-s*.8f,cx-s*.3f,cy+s*.55f,line);canvas.drawLine(cx+s*.3f,cy-s*.55f,cx+s*.3f,cy+s*.8f,line);break;
            case "sms":
                canvas.drawRoundRect(cx-s*.9f,cy-s*.7f,cx+s*.9f,cy+s*.4f,s*.25f,s*.25f,line);
                path.reset();path.moveTo(cx-s*.45f,cy+s*.4f);path.lineTo(cx-s*.6f,cy+s*.85f);path.lineTo(cx-s*.05f,cy+s*.4f);
                canvas.drawPath(path,line);
                for(int dot=-1;dot<=1;++dot)canvas.drawCircle(cx+dot*s*.4f,cy-s*.15f,s*.1f,fill);break;
            case "reset":
                canvas.drawArc(cx-s*.75f,cy-s*.75f,cx+s*.75f,cy+s*.75f,-60,290,false,line);
                path.reset();path.moveTo(cx+s*.2f,cy-s*.95f);path.lineTo(cx+s*.55f,cy-s*.62f);path.lineTo(cx+s*.08f,cy-s*.42f);
                canvas.drawPath(path,line);break;
            case "back":
                canvas.drawLine(cx-s*.5f,cy-s*.5f,cx+s*.5f,cy+s*.5f,line);canvas.drawLine(cx+s*.5f,cy-s*.5f,cx-s*.5f,cy+s*.5f,line);break;
            case "lights":
                canvas.drawArc(cx-s*.75f,cy-s*.65f,cx+s*.35f,cy+s*.65f,-90,-180,true,line);
                for(int i=-1;i<=1;++i)canvas.drawLine(cx+s*.05f,cy+i*s*.45f,cx+s*.85f,cy+i*s*.45f,line);break;
            case "lookBack":
                canvas.drawArc(cx-s*.7f,cy-s*.5f,cx+s*.5f,cy+s*.7f,-90,180,false,line);
                canvas.drawLine(cx-s*.1f,cy-s*.5f,cx-s*.75f,cy-s*.5f,line);chevronSide(canvas,cx-s*.65f,cy-s*.5f,s*.35f,true);break;
            case "weight":                       // the car up on two wheels
                canvas.save();canvas.rotate(-24,cx,cy);canvas.drawRoundRect(cx-s*.85f,cy-s*.35f,cx+s*.85f,cy+s*.25f,s*.2f,s*.2f,line);
                canvas.drawCircle(cx-s*.5f,cy+s*.35f,s*.2f,fill);canvas.drawCircle(cx+s*.5f,cy+s*.35f,s*.2f,fill);canvas.restore();break;
            case "ability":
                path.reset();path.moveTo(cx+s*.2f,cy-s*.95f);path.lineTo(cx-s*.55f,cy+s*.12f);path.lineTo(cx-s*.02f,cy+s*.12f);
                path.lineTo(cx-s*.2f,cy+s*.95f);path.lineTo(cx+s*.55f,cy-s*.12f);path.lineTo(cx+s*.02f,cy-s*.12f);path.close();canvas.drawPath(path,fill);break;
            case "music": case "dpadLeft":{
                boolean next=c.icon.equals("music");glyph(canvas,"♪",cx+(next?-s*.35f:s*.35f),cy,s*1.7f,on);
                chevronSide(canvas,cx+(next?s*.65f:-s*.65f),cy,s*.32f,!next);break;}
            case "dpadUp": chevron(canvas,cx,cy,s*.8f,true);break;
            case "dpadDown": chevron(canvas,cx,cy,s*.8f,false);break;
            case "white": fill.setColor(0xE6FFFFFF);canvas.drawCircle(cx,cy,s,fill);break;
            case "black": fill.setColor(0xFF08080A);canvas.drawCircle(cx,cy,s,fill);canvas.drawCircle(cx,cy,s,line);break;
            default: {
                int color=faceColor(c);
                glyph(canvas,c.icon,cx,cy,r*(c.icon.length()==1?1.0f:c.icon.length()==2?.8f:.55f),on,color!=0&&!on?color:0);
            }
        }
    }
    private void chevron(Canvas canvas,float x,float y,float s,boolean up) {
        float d=up?-1:1;path.reset();path.moveTo(x-s,y-d*s*.45f);path.lineTo(x,y+d*s*.45f);path.lineTo(x+s,y-d*s*.45f);
        canvas.drawPath(path,line);
    }
    private void chevronSide(Canvas canvas,float x,float y,float s,boolean left) {
        float d=left?-1:1;path.reset();path.moveTo(x-d*s*.45f,y-s);path.lineTo(x+d*s*.45f,y);path.lineTo(x-d*s*.45f,y+s);
        canvas.drawPath(path,line);
    }
    private void glyph(Canvas canvas,String value,float x,float y,float size,boolean on) {glyph(canvas,value,x,y,size,on,0);}
    private void glyph(Canvas canvas,String value,float x,float y,float size,boolean on,int color) {
        text.setTextSize(size);text.setColor(color!=0?color:on?ACCENT:0xF0FFFFFF);
        canvas.drawText(value,x,y-(text.ascent()+text.descent())/2,text);
    }
    private void drawToolbarButton(Canvas canvas,RectF area,String label) {
        fill.setColor(0xE014202C);canvas.drawRoundRect(area,12,12,fill);
        text.setColor(ACCENT);text.setTextSize(label.length()>2?12:24);
        canvas.drawText(label,area.centerX(),area.centerY()-(text.ascent()+text.descent())/2,text);
    }

    // ---- Editor ------------------------------------------------------------------------------------------

    private void resizeSelected(float change) {
        if(selected==null)return;
        float factor=Math.max(.55f,Math.min(2.5f,selected.area.width()/selected.original.width()+change));
        float cx=selected.area.centerX(),cy=selected.area.centerY();
        float w=selected.original.width()*factor,h=selected.original.height()*factor;
        selected.area.set(cx-w/2,cy-h/2,cx+w/2,cy+h/2);clamp(selected);
    }
    private void saveLayout() {
        SharedPreferences.Editor save=layouts.edit();
        for(Control c:controls)save.putFloat(c.id+".x",c.area.centerX()/(getWidth()/scale))
                .putFloat(c.id+".y",c.area.centerY()/(getHeight()/scale))
                .putFloat(c.id+".size",c.area.width()/c.original.width());
        save.apply();
    }
    private boolean editTouch(MotionEvent e) {
        int action=e.getActionMasked(),index=e.getActionIndex();
        float x=e.getX(index)/scale,y=e.getY(index)/scale,w=getWidth()/scale;
        if(action==MotionEvent.ACTION_DOWN) {
            if(y>=18&&y<=58) {
                boolean handled=true;
                if(x>=w/2-250&&x<=w/2-150) {for(Control c:controls)c.area.set(c.original);selected=null;}
                else if(x>=w/2-142&&x<=w/2-102)resizeSelected(-.1f);
                else if(x>=w/2-94&&x<=w/2-54)resizeSelected(.1f);
                else if(x>=w/2-46&&x<=w/2+58) {saveLayout();editing=false;layoutControls();}
                else if(x>=w/2+66&&x<=w/2+170) {editing=false;layoutControls();}
                else handled=false;
                if(handled) {invalidate();return true;}
            }
            selected=hit(e.getX(index),e.getY(index));
            dragPointer=e.getPointerId(index);dragX=x;dragY=y;
        } else if(action==MotionEvent.ACTION_MOVE&&selected!=null&&dragPointer>=0) {
            int i=e.findPointerIndex(dragPointer);
            if(i>=0) {x=e.getX(i)/scale;y=e.getY(i)/scale;selected.area.offset(x-dragX,y-dragY);clamp(selected);dragX=x;dragY=y;}
        } else if(action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_UP||
                (action==MotionEvent.ACTION_POINTER_UP&&e.getPointerId(index)==dragPointer))dragPointer=-1;
        invalidate();return true;
    }
    private void showOptions() {
        ArrayList<String> names=new ArrayList<>();ArrayList<Runnable> actions=new ArrayList<>();
        for(GameOptions.Option o:GameOptions.CONTROLS) {
            names.add(o.title+": "+o.label(GameOptions.get(getContext(),o.key)));actions.add(()->choose(o));
        }
        names.add("Mover y cambiar el tamaño de cada botón");actions.add(()->{releaseAll();editing=true;layoutControls();});
        names.add("Mostrar u ocultar botones");actions.add(this::chooseHidden);
        names.add("Ajustar la inclinación");actions.add(configureTilt);
        names.add("Mando físico: asignar botones");actions.add(padMap);
        names.add("Mostrar u ocultar FPS");actions.add(toggleFps);
        names.add("Guardar diseño con nombre");actions.add(this::saveNamedLayout);
        names.add("Cargar diseño guardado");actions.add(this::loadNamedLayout);
        names.add("Restablecer posiciones");actions.add(()->{resetPositions(getContext());layoutControls();});
        names.add("Salir del juego");actions.add(quit);
        new AlertDialog.Builder(getContext()).setTitle("Opciones de controles")
                .setItems(names.toArray(new String[0]),(dialog,which)->actions.get(which).run()).setNegativeButton("Cerrar",null).show();
    }
    private void choose(GameOptions.Option o) {
        int checked=java.util.Arrays.asList(o.values).indexOf(GameOptions.get(getContext(),o.key));
        new AlertDialog.Builder(getContext()).setTitle(o.title).setSingleChoiceItems(o.labels,checked,(dialog,which)->{
            GameOptions.set(getContext(),o.key,o.values[which]);dialog.dismiss();layoutControls();
            if(o.key.equals(GameOptions.STEER)&&o.values[which].equals("tilt"))configureTilt.run();
        }).setNegativeButton("Cancelar",null).show();
    }
    private void chooseHidden() {
        String[] names={"Pausa","Mapa de la ciudad","Cámara","Luces","Mirar atrás","Nitro","Peso a dos ruedas","Habilidad especial","Freno de mano",
                "Música anterior","Cruceta arriba","Cruceta abajo","Música siguiente"};
        int[] codes={START,BACK,BLACK,WHITE,Y,X,B,LS,A,LEFT,UP,DOWN,RIGHT};
        boolean[] shown=new boolean[codes.length];
        for(int i=0;i<codes.length;++i)shown[i]=!layouts.getBoolean("hide."+codes[i],false);
        new AlertDialog.Builder(getContext()).setTitle("Botones visibles al conducir")
                .setMultiChoiceItems(names,shown,(dialog,which,on)->shown[which]=on)
                .setPositiveButton("Guardar",(dialog,which)->{
                    SharedPreferences.Editor save=layouts.edit();
                    for(int i=0;i<codes.length;++i)save.putBoolean("hide."+codes[i],!shown[i]);
                    save.commit();layoutControls();
                }).setNegativeButton("Cancelar",null).show();
    }
    /** Every button back to its place; the options, the saved designs and the pad's buttons stay. */
    static void resetPositions(Context context) {
        SharedPreferences prefs=GameOptions.touch(context);SharedPreferences.Editor save=prefs.edit();
        for(String key:prefs.getAll().keySet())if(key.matches("(v[0-9]+|hide)\\..*"))save.remove(key);
        save.commit();
    }
    private void saveNamedLayout() {
        EditText name=new EditText(getContext());name.setSingleLine();name.setHint("Nombre del layout");
        name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(24)});
        AlertDialog dialog=new AlertDialog.Builder(getContext()).setTitle("Guardar diseño de "+(racing?"conducción":"menú"))
                .setView(name).setPositiveButton("Guardar",null).setNegativeButton("Cancelar",null).create();
        dialog.setOnShowListener(ignored->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String value=name.getText().toString().trim();if(value.isEmpty()) {name.setError("Escribe un nombre");return;}
            try {
                JSONObject data=new JSONObject();data.put("style",style);data.put("side",flip?"right":"left");
                for(Control c:controls) {JSONObject item=new JSONObject();
                    item.put("x",c.area.centerX()/(getWidth()/scale));item.put("y",c.area.centerY()/(getHeight()/scale));
                    item.put("size",c.area.width()/c.original.width());data.put(c.id,item);}
                layouts.edit().putString("preset."+(racing?"race.":"menu.")+value,data.toString()).apply();
                saveLayout();Toast.makeText(getContext(),"Layout guardado: "+value,Toast.LENGTH_SHORT).show();dialog.dismiss();
            }catch(org.json.JSONException exception) {name.setError("No se pudo guardar el layout");}
        }));dialog.show();
    }
    private void loadNamedLayout() {
        String prefix="preset."+(racing?"race.":"menu.");ArrayList<String> names=new ArrayList<>();
        for(String key:layouts.getAll().keySet())if(key.startsWith(prefix))names.add(key.substring(prefix.length()));
        java.util.Collections.sort(names);
        if(names.isEmpty()) {Toast.makeText(getContext(),"Todavía no hay layouts guardados para este modo",Toast.LENGTH_SHORT).show();return;}
        new AlertDialog.Builder(getContext()).setTitle("Cargar layout").setItems(names.toArray(new String[0]),(dialog,which)->{
            try {
                JSONObject data=new JSONObject(layouts.getString(prefix+names.get(which),"{}"));
                SharedPreferences.Editor save=layouts.edit().putString(GameOptions.STEER,data.getString("style")).putString(GameOptions.SIDE,data.optString("side","left"));
                java.util.Iterator<String> ids=data.keys();while(ids.hasNext()) {String id=ids.next();if(id.equals("style")||id.equals("side"))continue;
                    JSONObject item=data.getJSONObject(id);save.putFloat(id+".x",(float)item.getDouble("x"))
                            .putFloat(id+".y",(float)item.getDouble("y")).putFloat(id+".size",(float)item.getDouble("size"));}
                save.commit();layoutControls();
            }catch(org.json.JSONException exception) {Toast.makeText(getContext(),"No se pudo cargar el layout",Toast.LENGTH_SHORT).show();}
        }).setNegativeButton("Cancelar",null).show();
    }

    // ---- Input -------------------------------------------------------------------------------------------

    /** The control under a point; round controls use their circle, with a little slack. */
    private Control hit(float x,float y) {
        x/=scale;y/=scale;Control best=null;double bestDistance=Double.MAX_VALUE;
        for(Control c:controls) {
            float cx=c.area.centerX(),cy=c.area.centerY();
            double d;
            if(c.shape==PEDAL) {
                if(Math.abs(x-cx)>c.area.width()*.56f||Math.abs(y-cy)>c.area.height()*.56f)continue;
                d=Math.hypot((x-cx)/c.area.width(),(y-cy)/c.area.height());
            } else {
                float r=Math.min(c.area.width(),c.area.height())/2;
                d=Math.hypot(x-cx,y-cy)/r;if(d>(c.shape==WHEEL?1.15:1.12))continue;
            }
            if(d<bestDistance){bestDistance=d;best=c;}
        }
        return best;
    }
    private void press(int code,boolean down) {
        if(code==STEER_LEFT||code==STEER_RIGHT) {
            if(code==STEER_LEFT)steerLeft=down;else steerRight=down;
            pad.steer((steerRight?1:0)-(steerLeft?1:0),true);
        } else pad.button(code,down);
    }
    private void hold(Control c) {
        if(c==null||++c.held!=1)return;
        if(c.scan>=0)press(c.scan,true);
        if(haptic)performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
    }
    private void release(Control c) { if(c!=null && --c.held==0) {
        if(c.scan>=0)press(c.scan,false);
        else if(c.scan==STICK) {c.steering=0;pad.steer(0,true);}
    } }
    private void steer(Control c,float x) {
        float s=Math.max(-1,Math.min(1,(x/scale-c.area.centerX())/(c.area.width()*.42f)));
        c.steering=s;float dead=.05f,m=Math.max(0,(Math.abs(s)-dead)/(1-dead));
        pad.steer(Math.signum(s)*(float)Math.pow(m,1.25),false);   // finer near the centre
    }
    /** Releases fingers the event no longer carries (their ACTION_POINTER_UP never arrived). */
    private void releaseLiftedFingers(MotionEvent e) {
        java.util.Iterator<java.util.Map.Entry<Integer,Control>> it=fingers.entrySet().iterator();
        while(it.hasNext()) {
            java.util.Map.Entry<Integer,Control> finger=it.next();
            if(e.findPointerIndex(finger.getKey())<0){release(finger.getValue());it.remove();}
        }
    }
    void releaseAll() { for(Control c:fingers.values()) release(c); fingers.clear(); invalidate(); }
    @Override public boolean onTouchEvent(MotionEvent e) {
        if(editing)return editTouch(e);
        int action=e.getActionMasked(),index=e.getActionIndex(),id=e.getPointerId(index);
        if(hiddenByGamepad) {
            if(action==MotionEvent.ACTION_DOWN){hiddenByGamepad=false;invalidate();}
            return true;
        }
        if(action==MotionEvent.ACTION_CANCEL) { releaseAll(); return true; }
        // A new gesture means no finger is down: anything still held lost its
        // ACTION_UP (edge gestures, palm rejection, overlays) and would stay
        // pressed forever, e.g. the left arrow steering by itself.
        if(action==MotionEvent.ACTION_DOWN)releaseAll();
        else releaseLiftedFingers(e);
        if(action==MotionEvent.ACTION_DOWN||action==MotionEvent.ACTION_POINTER_DOWN) {
            Control c=hit(e.getX(index),e.getY(index));if(c!=null&&c.scan==STICK&&c.held>0)c=null;
            release(fingers.put(id,c));hold(c);if(c!=null&&c.scan==STICK)steer(c,e.getX(index));
        } else if(action==MotionEvent.ACTION_MOVE) {
            for(int i=0;i<e.getPointerCount();++i) {
                int pointer=e.getPointerId(i);
                Control old=fingers.get(pointer),next=hit(e.getX(i),e.getY(i));
                if(old!=null&&old.scan==STICK) {steer(old,e.getX(i));continue;}
                // Menu-style buttons do not slide; pedals and arrows follow the thumb.
                if(old!=null&&old.scan<0)continue;
                if(next!=null&&(next.scan==STICK&&next.held>0||next.scan<0&&next.scan!=STICK))next=null;
                if(old!=next) {release(old);fingers.put(pointer,next);hold(next);if(next!=null&&next.scan==STICK)steer(next,e.getX(i));}
            }
        } else if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_POINTER_UP) {
            Control c=fingers.remove(id); release(c);
            if(c!=null && c==hit(e.getX(index),e.getY(index))) {
                if(c.scan==MODE) {racing=!racing;layoutControls();}
                else if(c.scan==EDIT) {releaseAll();showOptions();}
                performClick();
            }
            if(action==MotionEvent.ACTION_UP)releaseAll();  // the last finger left
        }
        // A held finger reports a move every few ms: redraw only when a control looks different.
        int look=look();if(look!=drawnLook||action!=MotionEvent.ACTION_MOVE){drawnLook=look;invalidate();}
        return true;
    }
    private int drawnLook;
    /** What the picture depends on: who is held, and the wheel's position to 1/40 of its travel. */
    private int look() {
        int h=0;
        for(Control c:fingers.values())h=h*31+(c==null?0:System.identityHashCode(c)+Math.round(c.steering*40));
        return h;
    }
    @Override public boolean performClick() { super.performClick();return true; }
}
