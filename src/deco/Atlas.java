package deco;

import java.nio.file.*;
import java.util.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;

class Atlas extends Screen {
    static final Path ROOT = FabricLoader.getInstance().getConfigDir().resolve("decoration/blueprints");
    private final List<Plan> all = new ArrayList<>();
    private final List<String> tabs = new ArrayList<>(List.of("全部"));
    private List<Plan> visible = List.of();
    private int x,y,page,tab,errors;
    private Plan selected;
    private EditBox search;
    private boolean materials;
    private final Map<Plan,List<Plan.Cell>> sorted = new HashMap<>();

    Atlas() {
        super(Component.literal("装修图鉴"));
        try {
            boolean firstOpen = Files.notExists(ROOT);
            Files.createDirectories(ROOT);
            if (firstOpen) {
                try (var example = Atlas.class.getResourceAsStream("/examples/橡木餐桌.nbt")) {
                    if (example != null) Files.copy(example,ROOT.resolve("橡木餐桌.nbt"));
                }
            }
            try (var files = Files.walk(ROOT,5)) {
                for (var file : files.filter(Files::isRegularFile).sorted().toList()) {
                    String path = file.toString().toLowerCase(Locale.ROOT);
                    if (!path.endsWith(".nbt") && !path.endsWith(".litematic")) continue;
                    try {
                        var plan = Plan.read(file);
                        all.add(plan);
                        if (!tabs.contains(plan.category())) tabs.add(plan.category());
                    } catch (Exception ex) {
                        errors++;
                        System.err.println("蓝图读取失败 "+file+" "+ex);
                    }
                }
            }
        } catch (Exception ex) {
            errors++;
            System.err.println(ex);
        }
    }

    @Override protected void init() {
        x=(width-306)/2;
        y=(height-204)/2+22;
        search = addRenderableWidget(new EditBox(font,x+74,y+7,102,14,Component.literal("搜索")));
        search.setHint(Component.literal("搜索蓝图"));
        search.setResponder(s -> filter());
        filter();
    }

    private void filter() {
        visible = all.stream().filter(p -> tab==0 || p.category().equals(tabs.get(tab)))
                .filter(p -> p.name().toLowerCase(Locale.ROOT).contains(search.getValue().toLowerCase(Locale.ROOT))).toList();
        page = 0;
        selectFirst();
    }

    private void selectFirst() {
        selected = visible.isEmpty() ? null : visible.get(page*12);
        materials = false;
    }

    private void panel(GuiGraphicsExtractor g,int a,int b,int w,int h,int color,boolean inset) {
        int light = inset ? 0xff444444 : -1;
        int dark = inset ? -1 : 0xff555555;
        g.fill(a,b,a+w,b+h,dark);
        g.fill(a,b,a+w-1,b+h-1,light);
        g.fill(a+1,b+1,a+w-1,b+h-1,color);
    }

    private void label(GuiGraphicsExtractor g,String name,int cx,int top,int max) {
        var text = font.plainSubstrByWidth(name,max);
        g.text(font,text,cx-font.width(text)/2,top,0xff24201d,false);
    }

    private void model(GuiGraphicsExtractor g, Plan p,int cx,int cy,int span) {
        var list = sorted.computeIfAbsent(p,k -> k.cells().stream().sorted(Comparator.comparingInt(c ->
                c.pos().getX()+c.pos().getZ()+c.pos().getY())).toList());
        var size = p.size();
        float scale = span / Math.max(8f*(size.getX()+size.getZ()),4f*(size.getX()+size.getZ())+8f*size.getY());
        int step = Math.max(1,(list.size()+255)/256);
        for (int i=0;i<list.size();i+=step) {
            var c = list.get(i);
            float u = c.pos().getX()-(size.getX()%2==0?.5f:0);
            float v = c.pos().getZ()-(size.getZ()%2==0?.5f:0);
            float h = c.pos().getY()-(size.getY()-1)*.5f;
            g.pose().pushMatrix();
            g.pose().translate(cx+scale*((u-v)*6-8),cy+scale*((u+v)*3-h*8-8));
            g.pose().scale(scale,scale);
            g.item(new ItemStack(c.state().getBlock()),0,0);
            g.pose().popMatrix();
        }
    }

    private void button(GuiGraphicsExtractor g,int a,int b,int w,String text) {
        boolean hover = inside(g.mouseX(),g.mouseY(),a,b,w,16);
        panel(g,a,b,w,16,hover ? 0xff879b66 : 0xff747474,false);
        g.text(font,text,a+(w-font.width(text))/2,b+4,-1);
    }

    private int firstTab() { return Math.max(0,Math.min(tab-2,tabs.size()-5)); }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        panel(g,x-1,y-1,308,184,0xff111111,true);
        panel(g,x,y,306,182,0xffc6c6c6,false);
        for (int i=firstTab();i<Math.min(firstTab()+5,tabs.size());i++) {
            int a=x+(i-firstTab())*54;
            panel(g,a,y-21,53,22,i==tab?0xffc6c6c6:0xff999999,false);
            g.item(new ItemStack(i==0?Items.BOOK:Items.CHEST),a+2,y-19);
            label(g,tabs.get(i),a+35,y-14,32);
        }
        button(g,x+272,y-18,32,"刷新");
        label(g,"装修图鉴",x+36,y+10,65);
        label(g,errors==0?"蓝图 "+all.size():"读取失败 "+errors,x+242,y+10,112);
        for (int i=0;i<12;i++) {
            int a=x+7+i%4*43,b=y+25+i/4*44;
            int index=page*12+i;
            boolean hover=inside(g.mouseX(),g.mouseY(),a,b,41,42);
            panel(g,a,b,41,42,hover?0xffbbbbbb:0xff939393,true);
            if (index>=visible.size()) continue;
            var p=visible.get(index);
            if (selected==p) panel(g,a+1,b+1,39,40,0xffb3b3ae,false);
            model(g,p,a+20,b+15,26);
            label(g,p.name(),a+20,b+30,39);
        }
        button(g,x+8,y+159,22,"<");
        button(g,x+153,y+159,22,">");
        label(g,(page+1)+" / "+Math.max(1,(visible.size()+11)/12),x+91,y+163,100);
        panel(g,x+182,y+25,117,100,0xff929292,true);
        if (selected!=null) {
            if (materials) {
                var counts=new LinkedHashMap<String,Integer>();
                for (var c:selected.cells()) counts.merge(c.state().getBlock().getName().getString(),1,Integer::sum);
                int row=0;
                for (var e:counts.entrySet()) {
                    if (row==8) { label(g,"… 共 "+counts.size()+" 种",x+240,y+112,110); break; }
                    label(g,e.getKey()+" × "+e.getValue(),x+240,y+30+row++*10,110);
                }
            } else model(g,selected,x+240,y+75,90);
            label(g,selected.name(),x+240,y+129,115);
            var s=selected.size();
            label(g,s.getX()+" × "+s.getY()+" × "+s.getZ(),x+240,y+142,115);
            button(g,x+182,y+159,56,materials?"预览":"材料清单");
            button(g,x+242,y+159,57,"开始放置");
        } else {
            label(g,"未找到蓝图",x+240,y+53,110);
            label(g,"config/decoration/",x+240,y+71,114);
            label(g,"blueprints/",x+240,y+83,110);
        }
        super.extractRenderState(g);
    }

    private static boolean inside(double mx,double my,int a,int b,int w,int h) {
        return mx>=a && mx<a+w && my>=b && my<b+h;
    }

    @Override public boolean mouseClicked(MouseButtonEvent e,boolean twice) {
        if (!e.isLeftMouse()) return super.mouseClicked(e,twice);
        double a=e.x()-x,b=e.y()-y;
        if (inside(a,b,272,-18,32,16)) { minecraft.gui.setScreen(new Atlas()); return true; }
        if (inside(a,b,0,-21,270,21)) {
            int i=firstTab()+(int)a/54;
            if (i<tabs.size()) { tab=i; filter(); }
            return true;
        }
        if (inside(a,b,7,25,172,132)) {
            int i=page*12+((int)b-25)/44*4+((int)a-7)/43;
            if (i<visible.size()) {
                selected=visible.get(i);
                materials=false;
                if (twice) start();
            }
            return true;
        }
        if (inside(a,b,8,159,22,16) && page>0) { page--; selectFirst(); return true; }
        if (inside(a,b,153,159,22,16) && (page+1)*12<visible.size()) { page++; selectFirst(); return true; }
        if (selected!=null && inside(a,b,182,159,56,16)) { materials=!materials; return true; }
        if (selected!=null && inside(a,b,242,159,57,16)) { start(); return true; }
        return super.mouseClicked(e,twice);
    }

    private void start() {
        Deco.begin(selected);
        onClose();
    }
}
