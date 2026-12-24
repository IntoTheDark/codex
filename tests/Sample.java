package deco;

import java.nio.file.*;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.world.level.block.*;

public class Sample {
    static CompoundTag vec(int x,int y,int z) {
        var v = new CompoundTag();
        v.putInt("x",x); v.putInt("y",y); v.putInt("z",z);
        return v;
    }
    static ListTag xyz(int x,int y,int z) {
        var list = new ListTag();
        for (int i : new int[]{x,y,z}) list.add(IntTag.valueOf(i));
        return list;
    }
    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var table = new CompoundTag();
        var palette = new ListTag();
        for (String name : new String[]{"spruce_fence","oak_slab"}) {
            var tag = new CompoundTag();
            tag.putString("id","minecraft:"+name);
            palette.add(tag);
        }
        table.put("palette",palette);
        table.put("size",xyz(3,2,2));
        var blocks = new ListTag();
        for(int x=0;x<3;x++) for(int y=0;y<2;y++) for(int z=0;z<2;z++) {
            if (x==1 && y==0) continue;
            var b = new CompoundTag();
            b.put("pos",xyz(x,y,z)); b.putInt("state",y); blocks.add(b);
        }
        table.put("blocks",blocks);
        table.putInt("DataVersion",SharedConstants.getCurrentVersion().dataVersion().version());
        var path = Path.of("build/table.nbt");
        NbtIo.writeCompressed(table,path);
        var plan = Plan.read(path);
        assert plan.cells().size()==10;
        assert plan.size().equals(new BlockPos(3,2,2));
        var pos = new BlockPos(5,6,7);
        for (var r : Rotation.values()) {
            var placed = plan.at(pos,r);
            assert placed.size()==10;
            assert placed.getFirst().pos().equals(pos.offset(new BlockPos(-1,0,0).rotate(r)));
        }
        var vanilla = Path.of("build/vanilla.nbt");
        try (var stream = Sample.class.getResourceAsStream("/data/minecraft/structure/abandoned_camp/camp/bamboo_jungle/campsite_bamboo_jungle_1.nbt")) {
            Files.copy(stream,vanilla,StandardCopyOption.REPLACE_EXISTING);
        }
        assert !Plan.read(vanilla).cells().isEmpty();
        var litematic = new CompoundTag();
        for (var entry : palette) {
            var tag = (CompoundTag)entry;
            tag.putString("Name",tag.getStringOr("id",""));
            tag.remove("id");
        }
        var regions = new CompoundTag();
        litematic.put("Regions",regions);
        for(int i=0;i<2;i++) {
            var region = new CompoundTag();
            regions.put("test"+i,region);
            region.put("Size",vec(-3,1,1)); region.put("Position",vec(2,0,i));
            region.put("BlockStatePalette",palette);
            region.putLongArray("BlockStates",new long[]{4});
        }
        var other = Path.of("build/test.litematic");
        NbtIo.writeCompressed(litematic,other);
        var l = Plan.read(other);
        assert l.cells().size()==6 && l.size().equals(new BlockPos(3,1,2));
        assert l.cells().get(1).state().is(Blocks.OAK_SLAB);
        assert Plan.packed(new long[]{1L<<63,2},3,21)==5;
        regions.getCompoundOrEmpty("test1").putLongArray("BlockStates",new long[0]);
        NbtIo.writeCompressed(litematic,other);
        try { Plan.read(other); throw new AssertionError(); } catch(IndexOutOfBoundsException expected) {}
        System.out.println("PASS: compressed NBT, rotations, multi-region Litematic, signed size, bit boundary, truncation");
    }
}
