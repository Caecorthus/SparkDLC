package dev.caecorthus.sparkdlc.client.mapedit;

import dev.caecorthus.sparkdlc.mapedit.net.MapTaskPointPackets;
import dev.caecorthus.sparkdlc.mapedit.MapTaskConfiguration;
import java.util.*;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ConfirmScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

/** Owner-only point catalogue for the current real editor copy; no world writes on the client. */
public final class MapTaskPointClient {
    private static final String KEY="screen.sparkdlc.mapedit.task_points.";
    private static final String[] KINDS = java.util.stream.Stream.concat(
            java.util.stream.Stream.concat(java.util.stream.Stream.of("transport_start", "transport_end"),
                    // Every other scene task is served by one point whose kind is its own key. / 其余场景任务各由
                    // 一个点位承担，点位类型即其键名。
                    MapTaskConfiguration.Feature.SCENE.stream().filter(f -> f != MapTaskConfiguration.Feature.TRANSPORT).map(f -> f.key)),
            MapTaskConfiguration.MINIGAMES.stream().map(game -> "minigame:" + game)).toArray(String[]::new);
    private static MapTaskPointPackets.State state;
    private static long request=1,deadline;
    private static boolean pending, timedOut;
    public static boolean scanComplete(){return valid() && state!=null && state.info().getBoolean("complete");}
    public static String message(){return state==null?"":state.info().getString("message");}
    private MapTaskPointClient() { }
    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(MapTaskPointPackets.State.ID,(packet,context)->context.client().execute(()->accept(packet)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->clear());
    }
    public static void clear(){state=null;pending=false;timedOut=false;}
    public static List<MapTaskPointPackets.Point> points(){
        if(!valid() || state==null || !state.map().equals(MapEditClientState.sessionMap()) || !state.world().equals(MinecraftClient.getInstance().world.getRegistryKey().getValue()))return List.of();
        var result=new ArrayList<MapTaskPointPackets.Point>();
        for(var raw:state.info().getList("points",10)) {var tag=(net.minecraft.nbt.NbtCompound)raw;result.add(new MapTaskPointPackets.Point(tag.getString("kind"),BlockPos.fromLong(tag.getLong("pos")),tag.getInt("stamp")));}
        return List.copyOf(result);
    }
    public static List<BlockPos> previewTargets(){
        var client=MinecraftClient.getInstance();
        if(!valid() || !MapEditClientState.previewEnabled())return List.of();
        return points().stream().map(MapTaskPointPackets.Point::pos).filter(client.world::isChunkLoaded).limit(64).toList();
    }
    private static boolean valid(){var c=MinecraftClient.getInstance();return c.player!=null && c.world!=null && MapEditClientState.toolsActive() && MapEditClientState.hasSession() && MapEditClientState.inSessionWorld(c.world.getRegistryKey());}
    private static void accept(MapTaskPointPackets.State packet){
        var c=MinecraftClient.getInstance();
        if(!valid() || packet.request()!=request || !packet.map().equals(MapEditClientState.sessionMap()) || !packet.world().equals(c.world.getRegistryKey().getValue()))return;
        state=packet;pending=false;timedOut=false;
        if(c.currentScreen instanceof PointScreen screen)screen.rebuild();
    }
    public static void open(Screen parent){if(!valid())return;clear();MinecraftClient.getInstance().setScreen(new PointScreen(parent));send(MapTaskPointPackets.QUERY,null,"",false);}
    private static void send(int action,MapTaskPointPackets.Point point,String kind,boolean confirmed){
        var c=MinecraftClient.getInstance();if(!valid() || !ClientPlayNetworking.canSend(MapTaskPointPackets.Action.ID))return;
        request++;pending=true;timedOut=false;deadline=System.currentTimeMillis()+15000;
        ClientPlayNetworking.send(new MapTaskPointPackets.Action(MapEditClientState.sessionMap(),c.world.getRegistryKey().getValue(),request,action,point==null?BlockPos.ORIGIN:point.pos(),point==null?kind:point.kind(),point==null?0:point.stamp(),confirmed));
    }
    private static Text tr(String key,Object... args){return Text.translatable(KEY+key,args);}
    private static Text kind(String key){return tr("kind."+key.replace(':','_'));}
    private static final class PointScreen extends Screen {
        private final Screen parent;
        private String addKind="pray";
        private MapTaskPointPackets.Point selected;
        private int page;
        PointScreen(Screen parent){super(tr("title"));this.parent=parent;}
        private int w(){return Math.min(480,Math.max(220,width-24));}
        private int x(){return (width-w())/2;}
        private int h(){return height-16;}
        private int count(){return Math.max(1,(h()-122)/22);}
        @Override protected void init(){rebuild();}
        private void button(int x,int y,int w,Text text,Runnable action,boolean active){var b=ButtonWidget.builder(text,ignored->action.run()).dimensions(x,y,w,20).build();b.active=active;addDrawableChild(b);}
        private void rebuild(){
            clearChildren();if(client==null)return;var all=points();int x=x()+10,w=w()-20;int top=8;
            page=Math.max(0,Math.min(page,Math.max(0,(all.size()-1)/count())));
            button(x,top+24,w-120,kind(addKind),()->client.setScreen(new KindScreen(this)),!pending);
            button(x+w-114,top+24,54,tr("add"),()->send(MapTaskPointPackets.ADD,null,addKind,false),!pending);
            button(x+w-54,top+24,54,tr("refresh"),()->send(MapTaskPointPackets.QUERY,null,"",false),!pending);
            int first=page*count();
            for(int i=first;i<Math.min(all.size(),first+count());i++){var point=all.get(i);addDrawableChild(new PointRow(x,top+68+(i-first)*22,w,point));}
            int bw=(w-8)/3,actions=top+h()-50;
            button(x,actions,bw,tr("locate"),()->send(MapTaskPointPackets.LOCATE,selected,"",false),selected!=null&&!pending);
            button(x+bw+4,actions,bw,tr("remove"),()->{var point=selected;client.setScreen(new ConfirmScreen(ok->{client.setScreen(this);if(ok)send(MapTaskPointPackets.REMOVE,point,"",true);},tr("remove_title"),tr("remove_confirm",position(point.pos()))));},selected!=null&&!pending);
            button(x+2*(bw+4),actions,w-2*(bw+4),tr("preview",Text.translatable("screen.sparkdlc.mapedit.atrium.state."+(MapEditClientState.previewEnabled()?"on":"off"))),()->{MapEditClientState.togglePreview();rebuild();},true);
            button(x,top+h()-26,58,tr("previous"),()->{page--;rebuild();},page>0);
            button(x+(w-96)/2,top+h()-26,96,tr("back"),this::close,true);
            button(x+w-58,top+h()-26,58,tr("next"),()->{page++;rebuild();},first+count()<all.size());
        }
        @Override public void tick(){if(!valid()){clear();close();return;}if(pending&&System.currentTimeMillis()>deadline){pending=false;timedOut=true;rebuild();}}
        @Override public void renderBackground(DrawContext c,int mx,int my,float delta){}
        @Override public void render(DrawContext c,int mx,int my,float delta){
            c.fill(0,0,width,height,0x88000000);c.fill(x(),8,x()+w(),height-8,0xFF202020);
            c.drawCenteredTextWithShadow(textRenderer,title,width/2,16,0xFFE0CC86);
            Text status;
            if(pending)status=tr("waiting");
            else if(timedOut)status=tr("timeout");
            else if(state==null)status=tr("empty");
            else {var info=state.info();String message=info.getString("message");status=message.isEmpty()?tr("status",points().size(),info.getInt("scanned"),info.getInt("total")):tr("result."+message);}
            c.drawTextWithShadow(textRenderer,textRenderer.trimToWidth(status.getString(),w()-20),x()+10,58,0xFFAAAAAA);
            if(points().isEmpty()&&!pending)c.drawTextWithShadow(textRenderer,tr("loaded_hint"),x()+10,80,0xFF999999);
            super.render(c,mx,my,delta);
        }
        @Override public void close(){if(client!=null)client.setScreen(valid()?parent:null);}
        @Override public boolean shouldPause(){return false;}
        private final class PointRow extends ClickableWidget {
            private final MapTaskPointPackets.Point point;
            PointRow(int x,int y,int w,MapTaskPointPackets.Point p){super(x,y,w,20,kind(p.kind()).copy().append("  "+position(p.pos())));point=p;}
            @Override protected void renderWidget(DrawContext c,int mx,int my,float delta){
                boolean chosen=selected!=null&&selected.pos().equals(point.pos());
                if(chosen||isHovered())c.fill(getX(),getY(),getX()+getWidth(),getY()+getHeight(),chosen?0xFF3B382A:0xFF2C2C2C);
                c.drawTextWithShadow(textRenderer,textRenderer.trimToWidth(getMessage().getString(),getWidth()-12),getX()+6,getY()+6,chosen?0xFFE0CC86:0xFFCCCCCC);
            }
            @Override public void onClick(double x,double y){selected=point;rebuild();}
            @Override protected void appendClickableNarrations(NarrationMessageBuilder b){appendDefaultNarrations(b);}
        }
    }
    private static String position(BlockPos p){return p.getX()+", "+p.getY()+", "+p.getZ();}
    private static final class KindScreen extends Screen {
        private final PointScreen parent;
        private int page;
        KindScreen(PointScreen p){super(tr("choose_kind"));parent=p;}
        @Override protected void init(){
            int w=Math.min(400,width-24),x=(width-w)/2;
            int size=Math.max(1,(height-76)/26)*2, pages=(KINDS.length+size-1)/size;
            page=Math.min(page,pages-1);
            for(int i=0;i<size && page*size+i<KINDS.length;i++) {
                String value=KINDS[page*size+i];
                addDrawableChild(ButtonWidget.builder(kind(value),b->{parent.addKind=value;client.setScreen(parent);})
                        .dimensions(x+i%2*(w/2+2),44+i/2*26,w/2-2,20).build());
            }
            if(pages>1) {
                addDrawableChild(ButtonWidget.builder(Text.literal("<"), b->{page--;clearAndInit();})
                        .dimensions(width/2-80,height-28,24,20).build()).active=page>0;
                addDrawableChild(ButtonWidget.builder(Text.literal(">"), b->{page++;clearAndInit();})
                        .dimensions(width/2+56,height-28,24,20).build()).active=page+1<pages;
            }
            addDrawableChild(ButtonWidget.builder(tr("back"),b->close()).dimensions(width/2-48,height-28,96,20).build());
        }
        @Override public void renderBackground(DrawContext c,int x,int y,float d){}
        @Override public void render(DrawContext c,int mx,int my,float d){c.fill(0,0,width,height,0xDD181818);c.drawCenteredTextWithShadow(textRenderer,title,width/2,16,0xFFE0CC86);super.render(c,mx,my,d);}
        @Override public void close(){client.setScreen(parent);}
        @Override public boolean shouldPause(){return false;}
    }
}
