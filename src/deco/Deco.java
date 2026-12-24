package deco;

import java.util.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.*;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.*;
import static com.mojang.blaze3d.platform.InputConstants.*;

public class Deco implements ClientModInitializer {
    private static Plan plan;
    private static ClientLevel world;
    private static BlockPos anchor;
    private static Rotation rotation;
    private static boolean locked, conflict, textured = true;
    private static List<Plan.Cell> preview = List.of();

    static void begin(Plan selected) {
        world = Minecraft.getInstance().level;
        rotation = Rotation.NONE;
        locked = false;
        anchor = null;
        preview = List.of();
        plan = selected;
    }

    private static boolean ready(Minecraft mc) {
        return mc.level != null && mc.player != null && mc.gui.screen() == null;
    }

    public static boolean key(int key, boolean repeat) {
        var mc = Minecraft.getInstance();
        if (!ready(mc)) return false;
        if (key == KEY_B) {
            if (!repeat) {
                begin(null);
                mc.gui.setScreen(new Atlas());
            }
            return true;
        }
        if (plan == null) return false;
        switch (key) {
            case KEY_ESCAPE -> begin(null);
            case KEY_R -> { if (!repeat) rotation = rotation.getRotated(Rotation.CLOCKWISE_90); }
            case KEY_G -> { if (!repeat && anchor != null) locked = !locked; }
            case KEY_V -> { if (!repeat) textured = !textured; }
            case KEY_RETURN -> { if (!repeat) place(mc); }
            default -> {
                if (anchor == null) return false;
                var next = switch (key) {
                    case KEY_UP -> anchor.relative(mc.player.getDirection());
                    case KEY_DOWN -> anchor.relative(mc.player.getDirection().getOpposite());
                    case KEY_LEFT -> anchor.relative(mc.player.getDirection().getCounterClockWise());
                    case KEY_RIGHT -> anchor.relative(mc.player.getDirection().getClockWise());
                    case KEY_PAGEUP -> anchor.above();
                    case KEY_PAGEDOWN -> anchor.below();
                    default -> null;
                };
                if (next == null) return false;
                locked = true;
                if (next.closerThan(mc.player.blockPosition(),32)) anchor = next;
            }
        }
        refresh(mc);
        return true;
    }

    public static boolean mouse(int button) {
        var mc = Minecraft.getInstance();
        if (plan == null || !ready(mc) || (button != MOUSE_BUTTON_LEFT && button != MOUSE_BUTTON_RIGHT)) return false;
        if (button == MOUSE_BUTTON_LEFT) begin(null);
        else place(mc);
        return true;
    }

    private static boolean blocked(Level level, Plan.Cell c) {
        var pos = c.pos();
        return !level.isInWorldBounds(pos) || !level.getWorldBorder().isWithinBounds(pos)
                || !level.hasChunkAt(pos) || !level.getBlockState(pos).isAir()
                || !level.getEntities((net.minecraft.world.entity.Entity)null,new AABB(pos),e -> e.isAlive() && !e.isSpectator()).isEmpty();
    }

    private static void refresh(Minecraft mc) {
        if (plan == null) return;
        preview = anchor == null ? List.of() : plan.at(anchor,rotation);
        conflict = preview.stream().anyMatch(c -> blocked(mc.level,c));
    }

    private static void tick(Minecraft mc) {
        if (plan == null) { world = null; return; }
        if (mc.level != world || mc.player == null) { begin(null); return; }
        if (!ready(mc)) return;
        if (!locked) {
            anchor = mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
                    ? hit.getBlockPos().relative(hit.getDirection()) : null;
        }
        refresh(mc);
        try (var ignored = mc.collectPerTickGizmos()) {
            for (var c : preview) {
                boolean bad = conflict && blocked(mc.level,c);
                int color = bad ? 0xffef5544 : locked ? 0xff89cdf8 : 0xff91da68;
                var style = GizmoStyle.strokeAndFill(color,1.5f,(color & 0xffffff) | (textured ? 0x26000000 : 0x78000000));
                var boxes = c.state().getShape(world,c.pos()).toAabbs();
                if (boxes.isEmpty()) Gizmos.cuboid(c.pos(),style);
                for (var box : boxes) Gizmos.cuboid(box.move(c.pos()).inflate(.003),style);
            }
        }
    }

    private static void place(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        if (server == null || server.isPublished() || !mc.player.isCreative()) {
            mc.player.sendSystemMessage(Component.literal("仅限未开放局域网的单人创造模式放置"));
            return;
        }
        if (world != mc.level || preview.isEmpty() || conflict) return;
        var cells = preview;
        var dimension = world.dimension();
        var id = mc.player.getUUID();
        begin(null);
        server.execute(() -> {
            var player = server.getPlayerList().getPlayer(id);
            var level = server.getLevel(dimension);
            if (level == null || player == null || player.level()!=level || !player.isCreative() || server.isPublished()) return;
            for (var c : cells) {
                if (!c.pos().closerThan(player.blockPosition(),96) || blocked(level,c)
                        || !c.state().getBlock().isEnabled(level.enabledFeatures())) {
                    player.sendSystemMessage(Component.literal("放置已取消，请检查位置和距离"));
                    return;
                }
            }
            var written = new ArrayList<Plan.Cell>();
            for (var c : cells) {
                if (!level.getBlockState(c.pos()).isAir() || !level.setBlock(c.pos(),c.state(),2|16)) {
                    for (var old : written) level.removeBlock(old.pos(),false);
                    player.sendSystemMessage(Component.literal("写入失败，已尝试回退"));
                    return;
                }
                written.add(c);
            }
            for (var c : written) level.updateNeighborsAt(c.pos(),c.state().getBlock());
            player.sendSystemMessage(Component.literal("已放置 " + written.size() + " 个方块"));
        });
    }

    @Override public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(Deco::tick);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("deco_atlas","guide"),g -> {
            var mc = Minecraft.getInstance();
            if (plan == null || !ready(mc)) return;
            String status = preview.isEmpty() ? "请指向方块" : conflict ? "位置冲突" : locked ? "已锁定" : "跟随";
            String title = plan.name()+" · "+rotation.ordinal()*90+"° · "+status;
            String help = "R 旋转  G 锁定  V 透视  方向键移动  PgUp/Dn 升降";
            String action = "右键放置 · 左键取消";
            int mid = g.guiWidth()/2;
            g.text(mc.font,title,mid-mc.font.width(title)/2,8,conflict ? 0xffff7766 : -1);
            g.text(mc.font,help,mid-mc.font.width(help)/2,22,-1);
            g.text(mc.font,action,mid-mc.font.width(action)/2,35,-1);
        });
        LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
            var mc = Minecraft.getInstance();
            if (!textured || preview.isEmpty() || mc.level!=world) return;
            var cam = ctx.levelState().cameraRenderState.pos;
            var stack = ctx.poseStack();
            var resolver = new BlockModelResolver(mc.getModelManager());
            var models = new HashMap<net.minecraft.world.level.block.state.BlockState,BlockModelRenderState>();
            for (var c : preview) {
                var model = models.computeIfAbsent(c.state(),state -> {
                    var m = new BlockModelRenderState();
                    resolver.update(m,state,BlockDisplayContext.create());
                    return m;
                });
                stack.pushPose();
                var p = c.pos();
                stack.translate(p.getX()-cam.x,p.getY()-cam.y,p.getZ()-cam.z);
                model.submit(stack,ctx.submitNodeCollector(),0xf000f0,655360,0);
                stack.popPose();
            }
        });
    }
}
