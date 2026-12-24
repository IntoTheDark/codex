package deco;

import java.nio.file.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

record Plan(String name, String category, List<Cell> cells, BlockPos size) {
    record Cell(BlockPos pos, BlockState state) {}

    List<Cell> at(BlockPos origin, Rotation rotation) {
        return cells.stream().map(c -> new Cell(origin.offset(c.pos.rotate(rotation)),
                c.state.rotate(rotation))).toList();
    }

    static int packed(long[] words, int bits, int i) {
        int bit = i * bits, index = bit / 64, shift = bit % 64;
        long value = words[index] >>> shift;
        if (shift + bits > 64) value |= words[index + 1] << (64 - shift);
        return (int)(value & ((1L << bits) - 1));
    }

    static int num(CompoundTag t, String key) {
        return t.getInt(key).orElseThrow();
    }

    static List<BlockState> palette(ListTag tags) {
        if (tags.isEmpty() || tags.size() > 65536) throw new IllegalArgumentException("调色板无效");
        List<BlockState> states = new ArrayList<>();
        for (int i = 0; i < tags.size(); i++) {
            var tag = tags.getCompound(i).orElseThrow();
            var id = Identifier.parse(tag.getStringOr("id", tag.getStringOr("Name", "")));
            if (!BuiltInRegistries.BLOCK.containsKey(id)) throw new IllegalArgumentException("未知方块 " + id);
            var properties = tag.getCompound("properties").orElseGet(() -> tag.getCompoundOrEmpty("Properties"));
            var normalized = new CompoundTag();
            normalized.putString("id",id.toString());
            normalized.put("properties",properties);
            var state = NbtUtils.readBlockState(BuiltInRegistries.BLOCK, normalized);
            for (String key : properties.keySet()) {
                var prop = state.getBlock().getStateDefinition().getProperty(key);
                if (prop == null || !state.getValue(prop).equals(prop.getValue(properties.getStringOr(key,"")).orElseThrow()))
                    throw new IllegalArgumentException("方块属性无效 " + id);
            }
            states.add(state);
        }
        return states;
    }

    static void add(Map<BlockPos,BlockState> map, int x, int y, int z, BlockState state) {
        if (state.isAir()) return;
        if (Math.max(Math.abs((long)x), Math.max(Math.abs((long)y), Math.abs((long)z))) > 1000000
                || map.size() >= 2048 || map.putIfAbsent(new BlockPos(x,y,z), state) != null)
            throw new IllegalArgumentException("坐标越界、重叠或超过 2048 方块");
    }

    static Plan read(Path file) throws Exception {
        var root = NbtIo.readCompressed(file, NbtAccounter.create(16L << 20));
        var map = new LinkedHashMap<BlockPos,BlockState>();
        if (root.contains("Regions")) {
            var regions = root.getCompoundOrEmpty("Regions");
            long budget = 1000000;
            for (String key : regions.keySet()) {
                var region = regions.getCompound(key).orElseThrow();
                var p = region.getCompoundOrEmpty("Position");
                var s = region.getCompoundOrEmpty("Size");
                int x = num(s,"x"), y = num(s,"y"), z = num(s,"z");
                for (int v : new int[]{x,y,z}) if (v == 0 || Math.abs((long)v)>256) throw new IllegalArgumentException("区域过大");
                int dx = num(p,"x")+Math.min(0,x+1), dy = num(p,"y")+Math.min(0,y+1), dz = num(p,"z")+Math.min(0,z+1);
                var states = palette(region.getListOrEmpty("BlockStatePalette"));
                long[] words = region.getLongArray("BlockStates").orElseThrow();
                int bits = Math.max(2,32-Integer.numberOfLeadingZeros(states.size()-1));
                int volume = Math.abs(x*y*z);
                if ((budget -= volume)<0) throw new IllegalArgumentException("体积过大");
                for (int i=0;i<volume;i++)
                    add(map, dx+i%Math.abs(x), dy+i/Math.abs(x*z), dz+i/Math.abs(x)%Math.abs(z),
                            states.get(packed(words,bits,i)));
            }
        } else {
            var states = palette(root.getListOrEmpty("palette"));
            for (var t : root.getListOrEmpty("blocks")) {
                var b = (CompoundTag)t;
                var p = b.getListOrEmpty("pos");
                add(map,p.getInt(0).orElseThrow(),p.getInt(1).orElseThrow(),p.getInt(2).orElseThrow(),states.get(num(b,"state")));
            }
        }
        if (map.isEmpty()) throw new IllegalArgumentException("空蓝图");
        var min = map.keySet().iterator().next();
        var max = min;
        for (var p : map.keySet()) {
            min = new BlockPos(Math.min(min.getX(),p.getX()),Math.min(min.getY(),p.getY()),Math.min(min.getZ(),p.getZ()));
            max = new BlockPos(Math.max(max.getX(),p.getX()),Math.max(max.getY(),p.getY()),Math.max(max.getZ(),p.getZ()));
        }
        var size = max.subtract(min).offset(1,1,1);
        if (Math.max(size.getX(),Math.max(size.getY(),size.getZ()))>64) throw new IllegalArgumentException("跨度超过 64");
        var pivot = min.offset((size.getX()-1)/2,0,(size.getZ()-1)/2);
        var cells = map.entrySet().stream().map(e -> new Cell(e.getKey().subtract(pivot),e.getValue()))
                .sorted(Comparator.comparingInt(c -> c.pos.getY())).toList();
        String name = file.getFileName().toString();
        return new Plan(name.substring(0,name.lastIndexOf('.')),file.getParent().getFileName().toString(),cells,size);
    }
}
