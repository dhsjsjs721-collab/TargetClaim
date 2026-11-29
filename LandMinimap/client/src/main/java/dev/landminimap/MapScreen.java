package dev.landminimap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import java.util.*;
final class MapScreen extends Screen {
    // Standard keyboard codes supplied by Minecraft KeyEvent; no direct LWJGL dependency.
    private static final int K_ESCAPE=256,K_ENTER=257,K_TAB=258,K_RIGHT=262,K_LEFT=263,K_DOWN=264,K_UP=265,K_PAGE_UP=266,K_PAGE_DOWN=267,K_HOME=268,K_M=77,K_N=78,K_MINUS=45,K_PLUS=61,K_F=70,K_G=71,K_BACK=259,K_R=82,K_SPACE=32,K_D=68,K_KP_PLUS=334,K_KP_MINUS=333;
    private static final MapRaster RASTER=new MapRaster("world_map");
    private static ViewNavigation.View remembered;
    static void invalidateRaster(){RASTER.invalidate();remembered=null;}
    private enum Tab { MARKS("Метки"),TEAM("Клан"),LAYERS("Слои"),SETTINGS("HUD"); final String name;Tab(String n){name=n;} }
    private record Control(int x,int y,int w,int h,String text,boolean active,boolean enabled,boolean danger,Runnable action){
        boolean hit(double a,double b){return a>=x&&a<x+w&&b>=y&&b<y+h;}
    }
    private record Marker(UUID id,int x,int y,int z,String label,int kind,int color,boolean own,boolean local){}
    private record Label(int x,int y,int w,int h){boolean overlaps(Label b){return x<b.x+b.w&&x+w>b.x&&y<b.y+b.h&&y+h>b.y;}}
    private final List<Control> toolbar=new ArrayList<>(),body=new ArrayList<>();
    private final List<Label> drawnLabels=new ArrayList<>();
    private MapUiLayout layout;
    private double cx,cz,zoom=1,targetZoom=1,targetX,targetZ,downX,downY,velocityX,velocityZ;
    private long motionTime,lastDrag,lastWheel,lastRequest;
    private int lastRequestX,lastRequestZ,lastRequestRadius,lastRequestLayer=Integer.MIN_VALUE;
    private boolean requestPending=true,following,jumping,measuring;
    private Integer measureX,measureZ,endX,endZ;
    private UUID followAlly;
    private String coordinates="";
    private final ViewNavigation.History history=new ViewNavigation.History();
    private long lastClick,noticeUntil;
    private double lastClickX,lastClickY;
    private int layer=LandMinimap.SURFACE,scroll,bodyContent,pingType,focus=-1,filter=0;
    private boolean resetPending,scrollDragging;
    private String lastQuery="";
    private boolean dragging,moved,placing,shared,showPanel=true;
    private String query="",name="Метка",notice="";
    private Tab tab=Tab.MARKS;
    private UUID selectedMark,selectedAlly,confirmDelete;
    private EditBox field;
    private Exploration selectedMap;
    MapScreen(){super(Component.literal("LandMap"));layer=LandMinimap.currentLayer;
        var p=Minecraft.getInstance().player;if(p!=null){cx=targetX=p.getX()/4;cz=targetZ=p.getZ()/4;}
        if(MapSettings.rememberView&&remembered!=null){cx=targetX=remembered.x();cz=targetZ=remembered.z();zoom=targetZoom=remembered.scale();layer=remembered.layer();}
    }
    private ViewNavigation.View current(){return new ViewNavigation.View(cx,cz,zoom,layer);}
    private ViewNavigation.View target(){return new ViewNavigation.View(targetX,targetZ,targetZoom,layer);}
    private void stopFollow(){following=false;followAlly=null;}
    private void stopMotion(){targetX=cx;targetZ=cz;targetZoom=zoom;velocityX=velocityZ=0;motionTime=0;}
    private void go(ViewNavigation.View v,boolean record){
        if(record)history.remember(current());stopFollow();v=ViewNavigation.bounded(v,maxZoom());
        boolean far=ViewNavigation.far(current(),v,layout.mapW(),layout.mapH());
        layer=v.layer();targetX=v.x();targetZ=v.z();targetZoom=v.scale();
        selectedMap=LandMinimap.layerMap(layer);if(!MapSettings.smoothNavigation||far){cx=targetX;cz=targetZ;zoom=targetZoom;}motionTime=System.nanoTime();requestPending=true;
    }
    private void centerPlayer(boolean send){var p=Minecraft.getInstance().player;if(p==null)return;
        if(send)go(new ViewNavigation.View(p.getX()/4,p.getZ()/4,zoom,LandMinimap.currentLayer),true);
        else{cx=targetX=p.getX()/4;cz=targetZ=p.getZ()/4;}
    }
    private void navigateHistory(boolean forward){ViewNavigation.View v=forward?history.forward(current()):history.back(current());if(v!=null)go(v,false);}
    private void toggleFollow(){if(following){stopFollow();stopMotion();flash("Свободный обзор");return;}history.remember(current());following=true;followAlly=null;flash("Камера следует за игроком");}
    private void followSelected(){if(selectedAlly==null)return;var m=LandMinimap.members().stream().filter(v->v.id().equals(selectedAlly)).findFirst().orElse(null);if(m==null){flash("Союзник вне этого мира или недоступен");return;}history.remember(current());following=true;followAlly=m.id();flash("Камера следует за "+m.name());}
    private void startJump(){rememberField();measuring=false;placing=false;jumping=true;showPanel=true;tab=Tab.MARKS;field=null;coordinates="";rebuild();if(field!=null){setFocused(field);field.setFocused(true);}flash("Введите X Z или X Y Z, затем Enter");}
    private void toggleMeasure(){if(measuring){measuring=false;measureX=measureZ=endX=endZ=null;flash("Измерение отключено");return;}if(placing)cancelPlace();if(jumping){jumping=false;field=null;rebuild();}stopFollow();stopMotion();measuring=true;measureX=measureZ=endX=endZ=null;flash("ЛКМ: начальная точка, затем конечная");}
    private void measureAt(double x,double y){int bx=blockX(x),bz=blockZ(y);if(measureX==null||endX!=null){measureX=bx;measureZ=bz;endX=endZ=null;flash("Выберите конечную точку");}else{endX=bx;endZ=bz;flash(String.format(Locale.ROOT,"Расстояние: %.1f б.",Math.hypot((double)endX-measureX,(double)endZ-measureZ)));}}
    private void finishJump(){rememberField();var v=ViewNavigation.parse(coordinates);if(v==null){flash("Формат: X Z или X Y Z (целые числа)");return;}go(new ViewNavigation.View(v.x()/4.0,v.z()/4.0,zoom,v.y()==null?layer:Math.floorDiv(v.y(),16)),true);jumping=false;field=null;rebuild();flash("Координаты: "+v.x()+" / "+v.z());}
    @Override public void onClose(){if(LandMinimap.active(Minecraft.getInstance())&&MapSettings.rememberView)remembered=current();else remembered=null;super.onClose();}
    @Override protected void init(){
        rememberField();layout=MapUiLayout.of(width,height,showPanel);field=null;
        if(layout.panelW()>0&&tab==Tab.MARKS&&(jumping||placing||layout.bodyBottom()-layout.bodyTop()>=rowStep()+28)){
            field=new EditBox(font,layout.panelX()+5,layout.bodyTop()+10,Math.max(12,layout.panelW()-10),16,Component.literal(jumping?"Координаты":placing?"Название":"Поиск меток"));
            field.setMaxLength(placing?24:48);field.setValue(jumping?coordinates:placing?name:query);addRenderableWidget(field);
        }
        zoom=MapGeometry.clamp(zoom,.125,maxZoom());targetZoom=MapGeometry.clamp(targetZoom,.125,maxZoom());scroll=0;focus=-1;prepareView();requestPending=true;
    }
    private void rememberField(){if(field!=null){if(jumping)coordinates=field.getValue();else if(placing)name=field.getValue();else query=field.getValue();}if(!query.equals(lastQuery)){scroll=0;focus=-1;lastQuery=query;}}
    private void rebuild(){clearWidgets();init();}
    private void switchTab(Tab next){rememberField();placing=false;jumping=false;tab=next;confirmDelete=null;resetPending=false;field=null;rebuild();}
    private void togglePanel(){rememberField();showPanel=!showPanel;rebuild();request();}
    private void flash(String s){notice=s;noticeUntil=System.nanoTime()+4_000_000_000L;}
    private double maxZoom(){return Math.max(.125,Math.min(4,500.0/Math.max(layout.mapW(),layout.mapH())));}
    private int radius(){return Math.min(256,Math.max(32,(int)Math.ceil(Math.max(layout.mapW(),layout.mapH())*zoom/2)+2));}
    void prepareView(){if(layout==null||!LandMinimap.active(Minecraft.getInstance()))return;selectedMap=LandMinimap.layerMap(layer);selectedMap.prepare((int)Math.floor(cx),(int)Math.floor(cz),radius(),4);}
    void request(){requestPending=true;}
    private void zoomAt(double x,double y,double factor){
        if(!Double.isFinite(factor)||factor<=0)return;long now=System.nanoTime();if(now-lastWheel>450_000_000L)history.remember(current());lastWheel=now;
        stopFollow();var v=ViewNavigation.anchor(current(),x,y,layout.mapW(),layout.mapH(),targetZoom*factor,maxZoom());
        go(v,false);
    }
    private boolean moving(){return dragging||!ViewNavigation.same(current(),target());}
    private void animate(){
        if(layout==null||!LandMinimap.active(Minecraft.getInstance()))return;
        long now=System.nanoTime();double dt=motionTime==0?.016:(now-motionTime)/1e9;motionTime=now;
        if(!dragging){var v=ViewNavigation.step(current(),target(),dt,MapSettings.smoothNavigation);cx=v.x();cz=v.z();zoom=v.scale();}
    }
    void advance(){
        if(layout==null||!LandMinimap.active(Minecraft.getInstance()))return;
        if(following){
            if(followAlly==null){var p=Minecraft.getInstance().player;if(p!=null){targetX=p.getX()/4;targetZ=p.getZ()/4;if(layer!=LandMinimap.currentLayer){layer=LandMinimap.currentLayer;selectedMap=LandMinimap.layerMap(layer);requestPending=true;}}}
            else{var m=LandMinimap.members().stream().filter(v->v.id().equals(followAlly)).findFirst().orElse(null);if(m==null){stopFollow();stopMotion();flash("Союзник больше недоступен");}else{targetX=m.x()/4;targetZ=m.z()/4;}}
        }
        animate();
        int x=(int)Math.floor(cx),z=(int)Math.floor(cz),r=radius();long now=System.nanoTime();
        boolean changed=requestPending||layer!=lastRequestLayer||Math.abs(x-lastRequestX)>=Math.max(4,r/8)||Math.abs(z-lastRequestZ)>=Math.max(4,r/8)||Math.abs(r-lastRequestRadius)>=8;
        if(LandMinimap.featureReady()&&(lastRequestLayer==Integer.MIN_VALUE||ViewNavigation.requestDue(now,lastRequest,changed))){
            LandMinimap.request(layer,x,z,r);lastRequest=now;lastRequestX=x;lastRequestZ=z;lastRequestRadius=r;lastRequestLayer=layer;requestPending=false;
        }
    }
    private int px(int block){return layout.left()+MapGeometry.pixel(cx,block/4.0,layout.mapW(),zoom);}
    private int py(int block){return layout.top()+MapGeometry.pixel(cz,block/4.0,layout.mapH(),zoom);}
    private int blockX(double pixel){return (int)Math.floor(MapGeometry.cell(cx,pixel-layout.left(),layout.mapW(),zoom)*4);}
    private int blockZ(double pixel){return (int)Math.floor(MapGeometry.cell(cz,pixel-layout.top(),layout.mapH(),zoom)*4);}
    private boolean onLayer(int y){return layer==LandMinimap.SURFACE||Math.floorDiv(y,16)==layer;}
    private void layer(int value){if(value!=layer){measureX=measureZ=endX=endZ=null;go(new ViewNavigation.View(cx,cz,zoom,value),true);}}
    private void stepLayer(int delta){var p=Minecraft.getInstance().player;if(p!=null)layer(layer==LandMinimap.SURFACE?Math.floorDiv(p.blockPosition().getY(),16):Math.max(-256,Math.min(256,layer+delta)));}
    private static String toggle(boolean yes){return yes?" · ВКЛ":" · ВЫКЛ";}
    private void config(Runnable r){r.run();MapSettings.save();}
    private void control(List<Control> list,int x,int y,int w,int h,String text,boolean active,boolean enabled,boolean danger,Runnable action){if(w>0&&h>0)list.add(new Control(x,y,w,h,text,active,enabled,danger,action));}
    private int rowStep(){return layout.rowStep(MapSettings.comfortable);}
    private void row(String text,boolean active,boolean enabled,boolean danger,Runnable r){int y=bodyContent;bodyContent+=rowStep();control(body,layout.panelX()+5,y,layout.panelW()-12,rowStep()-2,text,active,enabled,danger,r);}
    private void pair(String a,boolean aa,Runnable ar,String b,boolean ba,Runnable br){int y=bodyContent;bodyContent+=rowStep();int w=(layout.panelW()-15)/2;control(body,layout.panelX()+5,y,w,rowStep()-2,a,aa,true,false,ar);control(body,layout.panelX()+8+w,y,layout.panelW()-15-w,rowStep()-2,b,ba,true,false,br);}
    private List<Marker> marks(){
        List<Marker> m=new ArrayList<>();if(!LandMinimap.active(Minecraft.getInstance()))return m;
        for(var v:LandMinimap.personal())m.add(new Marker(v.id(),v.x(),v.y(),v.z(),v.label(),0,MapTheme.PERSONAL,true,true));
        for(var v:LandMinimap.shared())m.add(new Marker(v.id(),v.x(),v.y(),v.z(),v.label(),1,MapTheme.TEAM,v.owner().equals(LandMinimap.viewer),false));
        for(var v:LandMinimap.points())m.add(new Marker(null,v.x(),v.y(),v.z(),v.label(),2,OverlayPayload.pointColor(v.kind()),false,false));
        return m;
    }
    private Marker selected(List<Marker> marks){if(selectedMark==null)return null;for(var m:marks)if(selectedMark.equals(m.id))return m;return null;}
    private void locate(Marker m){selectedMark=m.id;confirmDelete=null;go(new ViewNavigation.View(m.x/4.0,m.z/4.0,Math.min(zoom,1),onLayer(m.y)?layer:Math.floorDiv(m.y,16)),true);flash(m.label+" · "+m.x+", "+m.y+", "+m.z);}
    private void beginPlace(){rememberField();measuring=false;jumping=false;stopFollow();stopMotion();placing=true;field=null;confirmDelete=null;rebuild();flash("Выберите точку на карте");}
    private void cancelPlace(){rememberField();placing=false;field=null;rebuild();}
    private void createAt(double x,double y){
        if(!LandMinimap.active(Minecraft.getInstance()))return;
        rememberField();String value=name.strip();
        if(value.isEmpty()||value.length()>24||value.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>96||value.codePoints().anyMatch(Character::isISOControl)){flash("Укажите корректное название");return;}
        int bx=blockX(x),bz=blockZ(y);if(Math.abs((long)bx)>30000000||Math.abs((long)bz)>30000000){flash("Вне границ мира");return;}
        var p=Minecraft.getInstance().player;var terrain=selectedMap==null?null:LandMinimap.terrain(selectedMap,layer,LandMinimap.cell(bx),LandMinimap.cell(bz));
        int by=terrain!=null?terrain.y():layer==LandMinimap.SURFACE?p.blockPosition().getY():layer*16+8;
        if(shared){LandMinimap.action(10,new UUID(0,by),bx,bz,value);flash("Запрос командной метки отправлен");}
        else{UUID id=UUID.randomUUID();if(!LandMinimap.localMarks.add(new TeamPayload.Mark(id,LandMinimap.viewer,bx,by,bz,value))){flash("Не удалось сохранить метку");return;}selectedMark=id;flash("Метка сохранена");}
        if(placing)cancelPlace();
    }
    private void delete(Marker m){
        if(m==null||!m.own||m.id==null)return;
        if(!m.id.equals(confirmDelete)){confirmDelete=m.id;flash("Подтвердите удаление");return;}
        if(m.local){if(!LandMinimap.localMarks.remove(m.id)){flash("Не удалось удалить");return;}flash("Метка удалена");}
        else{LandMinimap.action(ActionPayload.REMOVE,m.id,0,0,"");flash("Запрос удаления отправлен");}
        selectedMark=confirmDelete=null;
    }
    private void send(int op){if(selectedAlly==null||LandMinimap.statuses().stream().noneMatch(s->s.id().equals(selectedAlly))){flash("Выберите доступного союзника");return;}LandMinimap.action(op,selectedAlly,0,0,"");flash("Запрос отправлен");}
    private void buildControls(){
        toolbar.clear();body.clear();bodyContent=0;
        int r=width-6;
        control(toolbar,r-20,6,20,19,"×",false,true,false,()->onClose());r-=23;
        control(toolbar,r-24,6,24,19,showPanel?"<<":">>",showPanel,true,false,this::togglePanel);r-=27;
        control(toolbar,r-26,6,26,19,"Я",false,true,false,()->centerPlayer(true));r-=29;
        if(width>=245){control(toolbar,r-20,6,20,19,"+",false,true,false,()->zoomAt(layout.mapW()/2.0,layout.mapH()/2.0,.8));r-=23;
        control(toolbar,r-20,6,20,19,"−",false,true,false,()->zoomAt(layout.mapW()/2.0,layout.mapH()/2.0,1.25));r-=23;}
        if(width>=600){control(toolbar,r-24,6,24,19,"←",false,history.canBack(),false,()->navigateHistory(false));r-=27;control(toolbar,r-24,6,24,19,"→",false,history.canForward(),false,()->navigateHistory(true));r-=27;control(toolbar,r-24,6,24,19,"F",following,true,false,this::toggleFollow);r-=27;control(toolbar,r-24,6,24,19,"G",jumping,true,false,this::startJump);}
        if(layout.panelW()==0||!LandMinimap.active(Minecraft.getInstance()))return;
        int tw=(layout.panelW()-13)/2,th=layout.tabHeight();
        for(Tab t:Tab.values()){int i=t.ordinal();control(toolbar,layout.panelX()+5+(i%2)*(tw+3),layout.top()+2+(i/2)*(th+2),i%2==0?tw:layout.panelW()-13-tw,th,t.name,tab==t,true,false,()->switchTab(t));}
        switch(tab){
            case MARKS -> {
                if(jumping){row("Перейти",true,true,false,this::finishJump);row("Отмена",false,true,false,()->{jumping=false;field=null;rebuild();});}
                else if(placing){
                    pair("Личная",!shared,()->shared=false,"Клан",shared,()->shared=true);
                    row("Отмена",false,true,false,this::cancelPlace);
                }else{
                    row("+ Новая метка",true,true,false,this::beginPlace);
                    row("Перейти к XYZ",false,true,false,this::startJump);
                    List<Marker> all=marks();Marker m=selected(all);
                    if(m!=null&&m.own)row(m.id.equals(confirmDelete)?"Подтвердить удаление":"Удалить выбранную",false,true,true,()->delete(m));
                    String q=UiRules.normalize(query);
                    row("Фильтр: "+new String[]{"Все","Личные","Клан","Точки"}[filter],filter!=0,true,false,()->{filter=(filter+1)%4;scroll=0;});
                    if(!query.isBlank())row("Очистить поиск",false,true,false,()->{query=lastQuery="";if(field!=null)field.setValue("");scroll=0;});
                    all.stream().filter(v->(filter==0||v.kind==filter-1)&&(q.isEmpty()||UiRules.normalize(v.label).contains(q))).sorted(Comparator.<Marker,String>comparing(v->UiRules.normalize(v.label)).thenComparingInt(v->v.x).thenComparingInt(v->v.z)).forEach(v->row((v.local?"◇ ":v.id!=null?"□ ":"+ ")+v.label,v.id!=null&&v.id.equals(selectedMark),true,false,()->locate(v)));
                    if(all.stream().noneMatch(v->(filter==0||v.kind==filter-1)&&(q.isEmpty()||UiRules.normalize(v.label).contains(q))))row(all.isEmpty()?"Нет меток":"Ничего не найдено",false,false,false,()->{});
                }
            }
            case TEAM -> {
                var statuses=LandMinimap.statuses();if(statuses.stream().noneMatch(s->s.id().equals(selectedAlly)))selectedAlly=statuses.isEmpty()?null:statuses.getFirst().id();
                row("Разведка"+toggle(LandMinimap.sharing()),LandMinimap.sharing(),LandMinimap.featureReady(),false,()->LandMinimap.action(7,ActionPayload.NONE,0,0,LandMinimap.sharing()?"off":"on"));
                var info=statuses.stream().filter(s->s.id().equals(selectedAlly)).findFirst().orElse(null);
                if(info!=null){row(following&&Objects.equals(followAlly,info.id())?"Остановить слежение":"Следить за союзником",following&&Objects.equals(followAlly,info.id()),info.sameWorld(),false,()->{if(following&&Objects.equals(followAlly,info.id())){stopFollow();stopMotion();}else followSelected();});row(info.name()+" · "+Math.round(info.health())+"/"+Math.round(info.max())+" HP",true,false,false,()->{});row("Броня "+info.armor()+" · еда "+info.food(),false,false,false,()->{});row(info.speaking()?"Голос: говорит":"Голос: нет сигнала",info.speaking(),false,false,()->{});}
                row("Запросить инвентарь",false,info!=null,false,()->send(ActionPayload.VIEW));
                row("Разрешить доступ",false,info!=null,false,()->send(ActionPayload.ALLOW));row("Отозвать доступ",false,info!=null,true,()->send(ActionPayload.REVOKE));
                row("Отклонить запрос",false,info!=null,true,()->send(ActionPayload.DENY));
                String[] ping={"Помощь","Опасность","Сюда"};
                row("Сигнал: "+ping[pingType],false,true,false,()->pingType=(pingType+1)%3);
                row("Отправить сигнал",false,true,false,()->LandMinimap.action(9,ActionPayload.NONE,0,0,ping[pingType]));
                for(var s:statuses)row((s.speaking()?"● ":"")+s.name()+(s.sameWorld()?"":" · иной мир"),s.id().equals(selectedAlly),true,false,()->{selectedAlly=s.id();LandMinimap.members().stream().filter(m->m.id().equals(s.id())).findFirst().ifPresent(m->{go(new ViewNavigation.View(m.x()/4,m.z()/4,zoom,onLayer((int)m.y())?layer:Math.floorDiv((int)Math.floor(m.y()),16)),true);});});
            }
            case LAYERS -> {
                row(following?"Остановить слежение":"Следовать за собой",following,true,false,this::toggleFollow);
                row("Предыдущий обзор",false,history.canBack(),false,()->navigateHistory(false));
                row("Следующий обзор",false,history.canForward(),false,()->navigateHistory(true));
                row(measuring?"Завершить измерение":"Измерить расстояние",measuring,true,false,this::toggleMeasure);
                row("Перейти к XYZ",false,true,false,this::startJump);
                row("Поверхность",layer==LandMinimap.SURFACE,true,false,()->layer(LandMinimap.SURFACE));
                row("Мой уровень Y",layer!=LandMinimap.SURFACE,true,false,()->{var p=Minecraft.getInstance().player;if(p!=null)layer(Math.floorDiv(p.blockPosition().getY(),16));});
                pair("Y −",false,()->stepLayer(-1),"Y +",false,()->stepLayer(1));
                for(int i=0;i<3;i++){final int n=i;row(new String[]{"Рельеф","Высота","Биомы"}[i],MapSettings.mode==i,true,false,()->config(()->MapSettings.mode=n));}
                row("Границы"+toggle(MapSettings.zones),MapSettings.zones,true,false,()->config(()->MapSettings.zones=!MapSettings.zones));
                row("Сетка"+toggle(MapSettings.grid),MapSettings.grid,true,false,()->config(()->MapSettings.grid=!MapSettings.grid));
                row("Подписи"+toggle(MapSettings.labels),MapSettings.labels,true,false,()->config(()->MapSettings.labels=!MapSettings.labels));
            }
            case SETTINGS -> {
                row("Миникарта"+toggle(MapSettings.hud),MapSettings.hud,true,false,()->config(()->MapSettings.hud=!MapSettings.hud));
                pair("Круг",MapSettings.circle,()->config(()->MapSettings.circle=true),"Квадрат",!MapSettings.circle,()->config(()->MapSettings.circle=false));
                row("Угол: "+new String[]{"Правый верх","Левый верх","Правый низ","Левый низ"}[MapSettings.corner],false,true,false,()->config(()->MapSettings.corner=(MapSettings.corner+1)%4));
                row("Размер HUD: "+MapSettings.size+" px",false,false,false,()->{});
                pair("Размер −",false,()->config(()->MapSettings.size=Math.max(72,MapSettings.size-12)),"Размер +",false,()->config(()->MapSettings.size=Math.min(180,MapSettings.size+12)));
                row("Охват: "+MapSettings.hudRange*4+" б.",false,true,false,()->config(()->MapSettings.hudRange=MapSettings.hudRange>=144?36:MapSettings.hudRange*2));
                row("Координаты"+toggle(MapSettings.showCoordinates),MapSettings.showCoordinates,true,false,()->config(()->MapSettings.showCoordinates=!MapSettings.showCoordinates));
                row("Автослой"+toggle(MapSettings.autoLayer),MapSettings.autoLayer,true,false,()->config(()->MapSettings.autoLayer=!MapSettings.autoLayer));
                row("Метки 3D"+toggle(LandMinimap.waypoints),LandMinimap.waypoints,true,false,()->config(()->LandMinimap.waypoints=!LandMinimap.waypoints));
                row("Плавность"+toggle(MapSettings.smoothNavigation),MapSettings.smoothNavigation,true,false,()->config(()->MapSettings.smoothNavigation=!MapSettings.smoothNavigation));
                row("Инерция"+toggle(MapSettings.inertia),MapSettings.inertia,true,false,()->config(()->MapSettings.inertia=!MapSettings.inertia));
                row("Запоминать обзор"+toggle(MapSettings.rememberView),MapSettings.rememberView,true,false,()->config(()->MapSettings.rememberView=!MapSettings.rememberView));
                row("GPU"+toggle(MapSettings.gpu),MapSettings.gpu,true,false,()->config(()->MapSettings.gpu=!MapSettings.gpu));
                row("Компас"+toggle(MapSettings.hudCompass),MapSettings.hudCompass,true,false,()->config(()->MapSettings.hudCompass=!MapSettings.hudCompass));
                row("Отступ: "+MapSettings.hudMargin+" px",false,true,false,()->config(()->MapSettings.hudMargin=MapSettings.hudMargin>=24?4:MapSettings.hudMargin+4));
                row("Строки: "+(MapSettings.comfortable?"Крупные":"Компактные"),MapSettings.comfortable,true,false,()->{config(()->MapSettings.comfortable=!MapSettings.comfortable);scroll=0;focus=-1;});
                row("Тень текста"+toggle(MapSettings.textShadow),MapSettings.textShadow,true,false,()->config(()->MapSettings.textShadow=!MapSettings.textShadow));
                row("Контраст"+toggle(MapSettings.highContrast),MapSettings.highContrast,true,false,()->config(()->MapSettings.highContrast=!MapSettings.highContrast));
                row(resetPending?"Подтвердить сброс":"Сброс настроек",false,true,true,()->{if(!resetPending){resetPending=true;flash("Подтвердите сброс");return;}MapSettings.defaults();MapSettings.save();resetPending=false;scroll=0;flash("Настройки восстановлены");});
            }
        }
        scroll=UiRules.scroll(scroll,bodyContent,bodyHeight(),rowStep());
    }
    private int bodyStart(){return layout.bodyTop()+(field!=null?28:0);}
    private int bodyHeight(){return Math.max(0,layout.bodyBottom()-bodyStart());}
    private void scrollAt(double y){int limit=UiRules.limit(bodyContent,bodyHeight(),rowStep());double ratio=MapGeometry.clamp((y-bodyStart())/Math.max(1,bodyHeight()),0,1);scroll=UiRules.scroll((int)Math.round(ratio*limit/rowStep())*rowStep(),bodyContent,bodyHeight(),rowStep());focus=-1;}
    private boolean visible(Control c){int y=bodyStart()+c.y-scroll;return y>=bodyStart()&&y+c.h<=layout.bodyBottom();}
    private Control positioned(Control c){return new Control(c.x,bodyStart()+c.y-scroll,c.w,c.h,c.text,c.active,c.enabled,c.danger,c.action);}
    private List<Control> visibleControls(){List<Control> result=new ArrayList<>(toolbar);for(var c:body)if(visible(c))result.add(positioned(c));return result;}
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical){
        if(layout.panelContains(x,y)){scroll=UiRules.scroll(scroll-(int)Math.signum(vertical)*rowStep(),bodyContent,bodyHeight(),rowStep());focus=-1;return true;}
        if(layout.mapContains(x,y)){zoomAt(x-layout.left(),y-layout.top(),Math.pow(.8,vertical));return true;}return super.mouseScrolled(x,y,horizontal,vertical);
    }
    @Override public boolean mouseClicked(MouseButtonEvent e,boolean twice){
        if(!LandMinimap.active(Minecraft.getInstance()))return super.mouseClicked(e,twice);
        rememberField();buildControls();
        if(e.button()==0&&layout.panelContains(e.x(),e.y())&&e.x()>=layout.panelX()+layout.panelW()-6&&e.y()>=bodyStart()){scrollDragging=true;scrollAt(e.y());return true;}
        if(e.button()==0){for(var c:visibleControls())if(c.hit(e.x(),e.y())){if(field!=null)field.setFocused(false);focus=-1;if(c.enabled)c.action.run();return true;}}
        if(!layout.mapContains(e.x(),e.y()))return super.mouseClicked(e,twice);
        if(e.button()==2){go(new ViewNavigation.View(blockX(e.x())/4.0,blockZ(e.y())/4.0,zoom,layer),true);return true;}
        if(e.button()==0){if(field!=null)field.setFocused(false);focus=-1;stopFollow();stopMotion();dragging=true;moved=false;downX=e.x();downY=e.y();lastDrag=System.nanoTime();return true;}
        if(e.button()==1){
            Marker best=null;double dist=64;for(var m:marks())if(m.id!=null&&onLayer(m.y)){double d=Math.pow(px(m.x)-e.x(),2)+Math.pow(py(m.z)-e.y(),2);if(d<dist){dist=d;best=m;}}
            if(best!=null){switchTab(Tab.MARKS);selectedMark=best.id;confirmDelete=null;showPanel=true;rebuild();flash("Выбрана: "+best.label);}return true;
        }
        return true;
    }
    @Override public boolean mouseDragged(MouseButtonEvent e,double dx,double dy){
        if(scrollDragging&&e.button()==0){scrollAt(e.y());return true;}
        if(dragging&&e.button()==0){if(!moved&&Math.hypot(e.x()-downX,e.y()-downY)>3){history.remember(current());moved=true;dx=e.x()-downX;dy=e.y()-downY;}if(moved){long now=System.nanoTime();double dt=Math.max(.008,(now-lastDrag)/1e9);velocityX=MapGeometry.clamp(-dx*zoom/dt,-zoom*1600,zoom*1600);velocityZ=MapGeometry.clamp(-dy*zoom/dt,-zoom*1600,zoom*1600);lastDrag=now;cx=targetX=MapGeometry.clamp(cx-dx*zoom,-7500000,7500000);cz=targetZ=MapGeometry.clamp(cz-dy*zoom,-7500000,7500000);}return true;}return super.mouseDragged(e,dx,dy);
    }
    @Override public boolean mouseReleased(MouseButtonEvent e){
        if(scrollDragging&&e.button()==0){scrollDragging=false;return true;}
        if(dragging&&e.button()==0){dragging=false;if(!LandMinimap.active(Minecraft.getInstance()))return true;if(moved){lastClick=0;if(MapSettings.inertia&&MapSettings.smoothNavigation&&System.nanoTime()-lastDrag<90_000_000L){targetX=MapGeometry.clamp(cx+velocityX*.09,-7500000,7500000);targetZ=MapGeometry.clamp(cz+velocityZ*.09,-7500000,7500000);}request();return true;}
            if(layout.mapContains(e.x(),e.y())){if(jumping){lastClick=0;return true;}long now=System.nanoTime();if(measuring){measureAt(e.x(),e.y());lastClick=0;}else if(placing){createAt(e.x(),e.y());lastClick=0;}else if(tab==Tab.MARKS&&now-lastClick<350_000_000L&&Math.hypot(e.x()-lastClickX,e.y()-lastClickY)<5){createAt(e.x(),e.y());lastClick=0;}else{lastClick=now;lastClickX=e.x();lastClickY=e.y();}}return true;}return super.mouseReleased(e);
    }
    @Override public boolean keyPressed(KeyEvent e){
        int k=e.key();
        if(k!=K_ESCAPE&&!LandMinimap.active(Minecraft.getInstance()))return super.keyPressed(e);
        if(k==K_ESCAPE){if(measuring){toggleMeasure();return true;}if(jumping){jumping=false;field=null;rebuild();return true;}if(placing){cancelPlace();return true;}if(confirmDelete!=null){confirmDelete=null;return true;}if(resetPending){resetPending=false;return true;}}
        if(field!=null&&field.isFocused()&&k!=K_TAB){if(k==K_ENTER){if(jumping)finishJump();else field.setFocused(false);return true;}return super.keyPressed(e);}
        if(k==K_TAB){rememberField();buildControls();var controls=visibleControls();if(field!=null&&field.isFocused()){field.setFocused(false);focus=-1;}else if(field!=null&&focus==controls.size()-1){focus=-1;setFocused(field);field.setFocused(true);return true;}if(!controls.isEmpty()){for(int i=0;i<controls.size();i++){focus=(focus+1)%controls.size();if(controls.get(focus).enabled)break;}}return true;}
        if(k==K_ENTER&&focus>=0){rememberField();buildControls();var controls=visibleControls();if(focus<controls.size()&&controls.get(focus).enabled)controls.get(focus).action.run();return true;}
        if(k==K_M){onClose();return true;}
        if(k==K_D){toggleMeasure();return true;}
        if(k==K_G){startJump();return true;}
        if(k==K_F){toggleFollow();return true;}
        if(k==K_BACK){navigateHistory(false);return true;}
        if(k==K_R){navigateHistory(true);return true;}
        if(k==K_SPACE){centerPlayer(true);return true;}
        if(k==K_N){showPanel=true;switchTab(Tab.MARKS);beginPlace();return true;}
        if(k==K_MINUS||k==K_PLUS||k==K_KP_PLUS||k==K_KP_MINUS){zoomAt(layout.mapW()/2.0,layout.mapH()/2.0,k==K_PLUS||k==K_KP_PLUS?.8:1.25);return true;}
        if(k==K_HOME){centerPlayer(true);return true;}
        if(k==K_PAGE_UP||k==K_PAGE_DOWN){scroll=UiRules.scroll(scroll+(k==K_PAGE_UP?-1:1)*Math.max(rowStep(),(bodyHeight()/rowStep())*rowStep()),bodyContent,bodyHeight(),rowStep());focus=-1;return true;}
        if(k==K_LEFT||k==K_RIGHT||k==K_UP||k==K_DOWN){go(new ViewNavigation.View(targetX+(k==K_LEFT?-1:k==K_RIGHT?1:0)*layout.mapW()*zoom/5,targetZ+(k==K_UP?-1:k==K_DOWN?1:0)*layout.mapH()*zoom/5,targetZoom,layer),true);return true;}
        return super.keyPressed(e);
    }
    @Override public boolean isPauseScreen(){return false;}
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float delta){
        animate();g.fill(0,0,width,height,MapTheme.BG);rememberField();buildControls();
        g.fill(0,layout.top()-3,width,layout.top()-2,MapTheme.LINE);
        MapTheme.text(g,font,"LANDMAP",6,5,Math.max(0,Math.min(92,width-95)),MapTheme.TEXT);
        MapTheme.text(g,font,LandMinimap.active(Minecraft.getInstance())?"●  Подключено":"●  Нет связи",6,layout.top()==26?14:17,Math.max(0,Math.min(100,width-95)),LandMinimap.active(Minecraft.getInstance())?MapTheme.ACCENT:MapTheme.DANGER);
        if(LandMinimap.active(Minecraft.getInstance())&&selectedMap!=null){
            g.fill(layout.left()-1,layout.top()-1,layout.right()+1,layout.bottom()+1,MapTheme.LINE);
            RASTER.draw(g,selectedMap,layer,cx,cz,zoom,layout.left(),layout.top(),layout.mapW(),layout.mapH(),false,moving());
            drawMap(g,mx,my);
        }else{g.fill(layout.left(),layout.top(),layout.right(),layout.bottom(),MapTheme.FOG);MapTheme.center(g,font,"Нет связи с сервером",layout.left(),layout.top()+layout.mapH()/2,layout.mapW(),MapTheme.MUTED);}
        if(layout.panelW()>0){
            MapTheme.rounded(g,layout.panelX(),layout.top(),layout.panelW(),layout.panelH(),MapTheme.PANEL);
            if(field!=null)MapTheme.text(g,font,jumping?"X Z или X Y Z":placing?"Название новой метки":"Поиск по названию",layout.panelX()+5,layout.bodyTop(),layout.panelW()-10,MapTheme.MUTED);
            int limit=UiRules.limit(bodyContent,bodyHeight(),rowStep());
            if(limit>0&&bodyHeight()>0){int h=Math.max(8,bodyHeight()*bodyHeight()/Math.max(bodyHeight(),bodyContent));int y=bodyStart()+(bodyHeight()-h)*scroll/limit;g.fill(layout.panelX()+layout.panelW()-3,y,layout.panelX()+layout.panelW()-2,y+h,MapTheme.MUTED);}
        }
        String hoverHint=null;int i=0;for(var c:visibleControls()){if(c.hit(mx,my)&&font.width(c.text)>c.w-4)hoverHint=c.text;MapTheme.button(g,font,c.x,c.y,c.w,c.h,c.text,c.active,c.hit(mx,my)||i==focus,c.enabled,c.danger);if(i==focus&&c.enabled)g.fill(c.x+3,c.y+c.h-2,c.x+c.w-3,c.y+c.h-1,MapTheme.ACCENT);i++;}
        if(width>=360&&height>=160){int titleX=115;MapTheme.text(g,font,LandMinimap.layerName(layer),titleX,6,Math.max(0,width-titleX-(width>=600?255:145)),MapTheme.TEXT);MapTheme.text(g,font,LandMinimap.sharing()?"Общая разведка":"Личная разведка",titleX,17,Math.max(0,width-titleX-(width>=600?255:145)),MapTheme.MUTED);}
        super.extractRenderState(g,mx,my,delta);
        g.fill(0,layout.footerTop(),width,height,MapTheme.PANEL);
        String status=System.nanoTime()<noticeUntil?notice:measuring?"Измерение · D — выход":jumping?"Введите координаты и нажмите Enter":placing?"Нажмите на карту для размещения":following?"Слежение · F — свободный обзор":"ЛКМ — движение · колесо — зум · G — XYZ · F — следить";
        if(System.nanoTime()>=noticeUntil&&!placing&&!jumping&&LandMinimap.truncated())status="Общая карта ограничена ближайшими клетками — приблизьте";
        if(hoverHint!=null)status=hoverHint;
        if(!measuring&&!jumping&&!placing&&System.nanoTime()>=noticeUntil&&LandMinimap.sharing()&&!LandMinimap.sharedViewContains(layer,(int)Math.floor(cx),(int)Math.floor(cz),radius()))status="Обновление общей карты…";
        if(selectedMap!=null&&selectedMap.ioFailures()>0)status="Ошибка кеша — исходные файлы сохранены";
        String detail=LandMinimap.layerName(layer)+"  ·  "+String.format(Locale.ROOT,"%.1f б/px",zoom*4)+(following?" · FOLLOW":"");
        if(LandMinimap.active(Minecraft.getInstance())&&layout.mapContains(mx,my)&&selectedMap!=null){
            int bx=blockX(mx),bz=blockZ(my);var t=LandMinimap.terrain(selectedMap,layer,LandMinimap.cell(bx),LandMinimap.cell(bz));
            if(MapSettings.showCoordinates)detail="X "+bx+"  Y "+(t==null?"?":t.y())+"  Z "+bz;
            if(t!=null&&!t.biome().isEmpty()&&System.nanoTime()>=noticeUntil&&!placing&&!jumping&&!measuring)status=t.biome().replace("minecraft:","").replace('_',' ')+(t.water()?" · вода":"");
            if(MapSettings.zones&&System.nanoTime()>=noticeUntil&&!placing&&!jumping&&!measuring)for(var z:LandMinimap.zones())if((layer==LandMinimap.SURFACE||z.y2()>=layer*16&&z.y1()<=layer*16+15)&&bx>=z.x1()&&bx<=z.x2()&&bz>=z.z1()&&bz<=z.z2()){status=z.label();break;}
        }
        if(height<160){MapTheme.text(g,font,System.nanoTime()<noticeUntil||placing||jumping||measuring?status:detail,6,layout.footerTop()+3,width-12,MapTheme.TEXT);}else{MapTheme.text(g,font,detail,6,layout.footerTop()+3,width>=480?width-185:width-12,MapTheme.TEXT);MapTheme.text(g,font,status,6,layout.footerTop()+15,width-12,MapTheme.MUTED);}
        if(LandMinimap.active(Minecraft.getInstance())&&width>=480&&height>=160){int x=width-175,y=layout.footerTop()+3;MapTheme.symbol(g,x,y+4,0,MapTheme.PERSONAL);MapTheme.text(g,font,"Личная",x+7,y,45,MapTheme.MUTED);MapTheme.symbol(g,x+53,y+4,1,MapTheme.TEAM);MapTheme.text(g,font,"Клан",x+60,y,38,MapTheme.MUTED);MapTheme.symbol(g,x+98,y+4,2,MapTheme.ALLY);MapTheme.text(g,font,"Союзник",x+105,y,60,MapTheme.MUTED);}
    }
    private void drawMap(GuiGraphicsExtractor g,int mx,int my){
        int l=layout.left(),t=layout.top(),r=layout.right(),b=layout.bottom();
        if(MapSettings.grid){int step=16;while(step/(4*zoom)<28)step*=2;int x0=Math.floorDiv(blockX(l),step)*step,z0=Math.floorDiv(blockZ(t),step)*step;
            for(int x=x0,n=0;n<128&&px(x)<r;n++,x+=step)if(px(x)>=l)g.fill(px(x),t,px(x)+1,b,0x263f535e);
            for(int z=z0,n=0;n<128&&py(z)<b;n++,z+=step)if(py(z)>=t)g.fill(l,py(z),r,py(z)+1,0x263f535e);}
        if(MapSettings.zones)for(var z:LandMinimap.zones())if(layer==LandMinimap.SURFACE||z.y2()>=layer*16&&z.y1()<=layer*16+15){
            int x1=px(z.x1()),y1=py(z.z1()),x2=px(z.x2()+1),y2=py(z.z2()+1),color=OverlayPayload.zoneColor(z.kind());
            int a=Math.max(l,x1),c=Math.min(r,x2),d=Math.max(t,y1),e=Math.min(b,y2);if(a<c&&d<e)g.fill(a,d,c,e,(color&0xffffff)|0x19000000);
            ZoneDraw.outline(g,l,t,layout.mapW(),layout.mapH(),x1,y1,x2,y2,color);
        }
        drawnLabels.clear();var all=marks();Marker chosen=selected(all);
        if(chosen!=null&&onLayer(chosen.y))mark(g,chosen.x,chosen.z,chosen.label,chosen.kind,chosen.color,true,mx,my);
        for(var s:LandMinimap.members())if(onLayer((int)Math.floor(s.y())))mark(g,(int)Math.floor(s.x()),(int)Math.floor(s.z()),s.name(),2,MapTheme.ALLY,false,mx,my);
        for(var p:LandMinimap.pings())if(onLayer(p.y()))mark(g,p.x(),p.z(),p.label(),3,MapTheme.PING,true,mx,my);
        for(var m:all)if(m!=chosen&&onLayer(m.y))mark(g,m.x,m.z,m.label,m.kind,m.color,false,mx,my);
        var p=Minecraft.getInstance().player;if(p!=null&&onLayer(p.blockPosition().getY())){int x=px(p.blockPosition().getX()),y=py(p.blockPosition().getZ());var edge=ViewNavigation.edge(x,y,l,t,layout.mapW(),layout.mapH(),9);if(edge==null){MapTheme.diamond(g,x,y,6,0xff10171c);MapTheme.player(g,x,y,p.getYRot(),MapTheme.TEXT);}else{MapTheme.diamond(g,edge.x(),edge.y(),6,MapTheme.BG);MapTheme.player(g,edge.x(),edge.y(),edge.yaw(),MapTheme.TEXT);}}
        if(chosen!=null&&onLayer(chosen.y)){var edge=ViewNavigation.edge(px(chosen.x),py(chosen.z),l,t,layout.mapW(),layout.mapH(),9);if(edge!=null){MapTheme.diamond(g,edge.x(),edge.y(),6,MapTheme.BG);MapTheme.player(g,edge.x(),edge.y(),edge.yaw(),chosen.color);}}
        drawMeasurement(g,mx,my);
        MapTheme.rounded(g,l+4,t+4,17,15,0xe818222a);MapTheme.center(g,font,"N",l+4,t+8,17,MapTheme.TEXT);
        int blocks=16;while(blocks/(4*zoom)<25)blocks*=2;int len=(int)Math.round(blocks/(4*zoom));if(len<layout.mapW()-16){int x=l+7,y=b-9;g.fill(x,y,x+len,y+1,MapTheme.TEXT);g.fill(x,y-3,x+1,y+2,MapTheme.TEXT);g.fill(x+len-1,y-3,x+len,y+2,MapTheme.TEXT);MapTheme.text(g,font,blocks+" б.",x,y-12,len+20,MapTheme.TEXT);}
        if(placing&&layout.mapContains(mx,my)&&mx>l+5&&mx<r-5&&my>t+5&&my<b-5){g.fill(mx-5,my,mx+6,my+1,MapTheme.ACCENT);g.fill(mx,my-5,mx+1,my+6,MapTheme.ACCENT);}
    }
    private void drawMeasurement(GuiGraphicsExtractor g,int mx,int my){
        if(!measuring||measureX==null)return;int ex=endX==null?blockX(mx):endX,ez=endZ==null?blockZ(my):endZ;
        int x=px(measureX),y=py(measureZ),a=px(ex),b=py(ez);double dx=(double)a-x,dy=(double)b-y;
        double lo=0,hi=1;double[] origins={x,y},deltas={dx,dy},mins={layout.left(),layout.top()},maxs={layout.right()-1,layout.bottom()-1};boolean visible=true;
        for(int axis=0;axis<2;axis++){if(deltas[axis]==0){if(origins[axis]<mins[axis]||origins[axis]>maxs[axis])visible=false;}else{double u=(mins[axis]-origins[axis])/deltas[axis],v=(maxs[axis]-origins[axis])/deltas[axis];lo=Math.max(lo,Math.min(u,v));hi=Math.min(hi,Math.max(u,v));}}
        if(visible&&lo<=hi){int n=Math.max(1,(int)Math.min(2048,Math.ceil(Math.max(Math.abs(dx),Math.abs(dy))*(hi-lo))));for(int i=0;i<=n;i++){double f=lo+(hi-lo)*i/n;int u=(int)Math.round(x+dx*f),v=(int)Math.round(y+dy*f);if(layout.mapContains(u,v)&&i%4<3)g.fill(u,v,u+1,v+1,MapTheme.ACCENT);}}
        if(layout.mapContains(x,y))MapTheme.symbol(g,x,y,0,MapTheme.ACCENT);if(layout.mapContains(a,b))MapTheme.symbol(g,a,b,0,MapTheme.ACCENT);
        String label=String.format(Locale.ROOT,"%.1f б.",Math.hypot((double)ex-measureX,(double)ez-measureZ));int w=font.width(label)+10;
        if(w<layout.mapW()-8){MapTheme.rounded(g,layout.left()+4,layout.top()+23,w,15,MapTheme.PANEL);MapTheme.center(g,font,label,layout.left()+4,layout.top()+26,w,MapTheme.ACCENT);}
    }
    private void mark(GuiGraphicsExtractor g,int x,int z,String value,int kind,int color,boolean priority,int mx,int my){
        int a=px(x),b=py(z);if(a<layout.left()+5||a>=layout.right()-5||b<layout.top()+5||b>=layout.bottom()-5)return;
        MapTheme.symbol(g,a,b,kind,color);boolean hover=Math.abs(a-mx)<7&&Math.abs(b-my)<7;
        if(!priority&&!hover&&!MapSettings.labels)return;if(drawnLabels.size()>=48&&!hover)return;
        String s=MapTheme.fit(font,value,Math.min(150,layout.mapW()-20));int w=font.width(s)+6;
        int lx=a+6;if(lx+w>=layout.right())lx=a-w-6;int ly=b-5;
        if(lx<layout.left()||ly<layout.top()||ly+13>=layout.bottom())return;
        Label label=new Label(lx,ly,w,13);if(!hover&&drawnLabels.stream().anyMatch(label::overlaps))return;
        drawnLabels.add(label);MapTheme.rounded(g,lx,ly,w,13,0xe51a232b);MapTheme.text(g,font,s,lx+3,ly+3,w-6,color);
    }
}
