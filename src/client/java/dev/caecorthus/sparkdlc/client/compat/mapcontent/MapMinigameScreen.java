package dev.caecorthus.sparkdlc.client.compat.mapcontent;

import dev.caecorthus.sparkdlc.compat.mapcontent.task.*;
import dev.caecorthus.sparkdlc.mapedit.MapTaskConfiguration;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/** Native puzzle view. All progress and rewards are acknowledged by the server. */
public final class MapMinigameScreen extends Screen {
    private MapMinigameStateS2CPacket packet;
    private int selected=-1,direction,sentDirection,desiredPan=120;
    private boolean pending;
    private MapMinigameScreen(MapMinigameStateS2CPacket packet){super(tr("title"));this.packet=packet;}
    private static Text tr(String key,Object...args){
        if(key.startsWith("game."))key="title."+key.substring(5);
        key=switch(key){case "title"->"title.generic";case "configuration"->"title.configure";case "marker"->"configure_marker_state";case "math_progress"->"progress";case "cooking_hint"->"cooking_pan";default->key;};
        return Text.translatable("screen.sparkdlc.minigame."+key,args);
    }
    public static void accept(MapMinigameStateS2CPacket packet){
        var client=MinecraftClient.getInstance();
        if(packet.state().getBoolean("open")){client.setScreen(new MapMinigameScreen(packet));return;}
        if(client.currentScreen instanceof MapMinigameScreen view&&view.packet.session().equals(packet.session())&&packet.sequence()>=view.packet.sequence()){
            view.packet=packet;view.pending=false;if(view.direction!=0)view.desiredPan=packet.state().getInt("pan");view.rebuild();
        }
    }
    private int left(){return width/2-180;}
    private int top(){return Math.max(4,height/2-120);}
    private String status(){return packet.state().getString("status");}
    private boolean playing(){return status().equals("playing");}
    private void button(int x,int y,int w,Text text,Runnable action){addDrawableChild(ButtonWidget.builder(text,b->action.run()).dimensions(x,y,w,20).build());}
    @Override protected void init(){rebuild();}
    private void rebuild(){
        clearChildren();if(client==null)return;int x=left(),y=top();var s=packet.state();
        if(s.getBoolean("editing")){
            for(int i=0;i<MapTaskConfiguration.MINIGAMES.size();i++){final int game=i;button(x+12+i*112,y+72,108,tr("game."+MapTaskConfiguration.MINIGAMES.get(i)),()->send("configure",game,s.getBoolean("IsTaskMarker")?1:0));}
            button(x+12,y+105,330,tr("marker",s.getBoolean("IsTaskMarker")?tr("on"):tr("off")),()->send("configure",Math.max(0,MapTaskConfiguration.MINIGAMES.indexOf(s.getString("MinigameId"))),s.getBoolean("IsTaskMarker")?0:1));
        }else if(playing()&&s.getString("type").equals("math")){
            int[] choices=s.getIntArray("choices");for(int i=0;i<choices.length;i++){final int answer=i;button(x+18+i%2*170,y+96+i/2*32,154,Text.literal(Integer.toString(choices[i])),()->send("choose",answer,0));}
        }
        button(x+120,y+208,120,tr(playing()||s.getBoolean("editing")?"cancel":"back"),this::close);
    }
    private void send(String action,int a,int b){if(client==null||client.world==null||pending)return;ClientPlayNetworking.send(new MapMinigameActionC2SPacket(packet.session(),packet.pos(),packet.sequence(),action,a,b));pending=true;if(action.equals("pan"))sentDirection=b;}
    @Override public void tick(){
        if(client==null||client.player==null||client.world==null){close();return;}
        if(playing()&&packet.state().getString("type").equals("cooking")&&!pending&&(direction!=sentDirection||direction==0&&Math.abs(desiredPan-packet.state().getInt("pan"))>2))send("pan",direction==0?desiredPan:packet.state().getInt("pan"),direction);
    }
    // The puzzle draws its own scrim; the inherited blur would also blur its text and game pieces.
    @Override public void renderBackground(DrawContext c,int mx,int my,float delta) { }
    @Override public void render(DrawContext c,int mx,int my,float delta){
        c.fill(0,0,width,height,0xA0000000);int x=left(),y=top();c.fill(x,y,x+360,y+236,0xFF222222);c.drawCenteredTextWithShadow(textRenderer,title,width/2,y+12,0xFFE0CC86);var s=packet.state();
        if(s.getBoolean("editing")){c.drawCenteredTextWithShadow(textRenderer,tr("configuration"),width/2,y+36,0xFFFFFFFF);c.drawCenteredTextWithShadow(textRenderer,Text.literal(s.getString("MinigameId")),width/2,y+54,0xFFBBBBBB);}
        else if(!playing()){c.drawCenteredTextWithShadow(textRenderer,tr("result."+status()),width/2,y+85,0xFFFFFFFF);c.drawCenteredTextWithShadow(textRenderer,tr("tokens",s.getInt("tokens")),width/2,y+112,0xFFE0CC86);}
        else{String type=s.getString("type");c.drawCenteredTextWithShadow(textRenderer,tr("game."+type),width/2,y+30,0xFFFFFFFF);
            if(type.equals("math")){c.drawCenteredTextWithShadow(textRenderer,Text.literal(s.getInt("left")+(s.getBoolean("subtract")?" − ":" + ")+s.getInt("right")+" = ?"),width/2,y+65,0xFFFFFFFF);c.drawCenteredTextWithShadow(textRenderer,tr("math_progress",s.getInt("correct"),s.getInt("wrong")),width/2,y+177,0xFFBBBBBB);}
            else if(type.equals("color_sort")){int[] tubes=s.getIntArray("tubes");for(int t=0;t<6;t++){int tx=x+18+t*55;c.fill(tx-2,y+57,tx+42,y+166,selected==t?0xFFE0CC86:0xFF666666);c.fill(tx,y+59,tx+40,y+164,0xFF161616);for(int l=0;l<4;l++){int color=tubes.length>t*4+l?tubes[t*4+l]:-1;if(color>=0)c.fill(tx+3,y+160-(l+1)*24,tx+37,y+158-l*24,color(color));}}c.drawCenteredTextWithShadow(textRenderer,tr("sort_hint"),width/2,y+180,0xFFBBBBBB);}
            else if(type.equals("cooking")){int gy=y+12;c.fill(x+2,gy+38,x+358,gy+180,0xFF151515);for(var tag:s.getList("foods",10)){var food=(NbtCompound)tag;int fx=food.getInt("x"),fy=(int)food.getDouble("y");if(fy>=28&&fy<156)c.fill(x+fx,gy+fy,x+fx+24,gy+fy+24,color(food.getInt("type")));}int pan=s.getInt("pan");c.fill(x+pan,gy+138,x+pan+80,gy+147,0xFFE0CC86);c.fill(x+12,y+41,x+23,y+52,color(s.getInt("target")));c.drawTextWithShadow(textRenderer,tr("cooking_progress",s.getInt("correct")),x+30,y+42,0xFFFFFFFF);c.drawCenteredTextWithShadow(textRenderer,tr("cooking_hint"),width/2,y+192,0xFFBBBBBB);}
        }super.render(c,mx,my,delta);
    }
    private static int color(int i){return new int[]{0xFFE45D58,0xFF5D8FE4,0xFF71BB76,0xFFE5C65C,0xFFAA77DD}[Math.floorMod(i,5)];}
    @Override public boolean mouseClicked(double mx,double my,int button){
        if(button==0&&playing()){String type=packet.state().getString("type");if(type.equals("color_sort")&&my>=top()+57&&my<top()+166){int tube=(int)(mx-left()-18)/55;if(mx>=left()+18&&tube>=0&&tube<6){if(selected<0)selected=tube;else{if(selected!=tube)send("pour",selected,tube);selected=-1;}return true;}}if(type.equals("cooking")&&my>=top()+50&&my<top()+192){direction=0;desiredPan=Math.max(0,Math.min(280,(int)mx-left()-40));send("pan",desiredPan,0);return true;}}return super.mouseClicked(mx,my,button);
    }
    @Override public boolean keyPressed(int key,int scan,int modifiers){if(playing()&&packet.state().getString("type").equals("cooking")&&(key==GLFW.GLFW_KEY_LEFT||key==GLFW.GLFW_KEY_RIGHT)){direction=key==GLFW.GLFW_KEY_LEFT?-1:1;send("pan",packet.state().getInt("pan"),direction);return true;}return super.keyPressed(key,scan,modifiers);}
    @Override public boolean keyReleased(int key,int scan,int modifiers){if(key==GLFW.GLFW_KEY_LEFT||key==GLFW.GLFW_KEY_RIGHT){direction=0;desiredPan=packet.state().getInt("pan");send("pan",desiredPan,0);return true;}return super.keyReleased(key,scan,modifiers);}
    @Override public void close(){if(client!=null){if(client.world!=null&&ClientPlayNetworking.canSend(MapMinigameActionC2SPacket.ID))ClientPlayNetworking.send(new MapMinigameActionC2SPacket(packet.session(),packet.pos(),packet.sequence(),"cancel",0,0));client.setScreen(null);}}
    @Override public boolean shouldPause(){return false;}
}
