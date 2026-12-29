package com.dishanhai.gt_shanhai.common.machine.chaos;

import net.minecraft.core.BlockPos;
import java.util.Comparator;
import java.util.List;

/** Stable archive coordinates and the same bit mapping as the authoritative availability scan. */
public final class OrbitalTerminalTopology {
    public record Part(String id,String group,BlockPos offset,String module,int matrices,String field,int bit){}
    private static final class Holder {
        static final List<Part> LEGACY = parts(OrbitalLayout.LEGACY);
    }
    private static final class RiftHolder {
        static final List<Part> RIFT = parts(OrbitalLayout.RIFT);
    }
    private static List<Part> parts(OrbitalLayout layout) {
        return layout.topology().anchors.entrySet().stream().map(e->{
            var a=e.getValue();var m=OrbitalTopology.Marker.read(e.getKey(),a);
            String fld=m==null?null:switch(m.group()){
                case NODE->"nodeMask";case EXTRACTOR->"extractorMask";case RING->"ringMask";case SHELL->"shellMask";
                case CLUSTER->"clusterMask";case CAPTURE,DECOMPOSER->"captureMask";};
            return new Part(e.getKey(),e.getKey().split("_",2)[0],a.offset(),a.module(),a.matrices(),fld,m==null?-1:m.bit());
        }).sorted(Comparator.comparing(Part::group).thenComparing(Part::id)).toList();
    }
    public record Route(int bit,int node,BlockPos source,BlockPos target) {}
    private static final class Routes {
        static final List<Route> LINKS=OrbitalDysonNetwork.links().stream().map(l->new Route(l.shell(),l.node(),BlockPos.containing(l.start()),BlockPos.containing(l.end()))).toList();
    }
    public static List<Route> routes(){return Routes.LINKS;}
    public static int activeMask(Part part,net.minecraft.nbt.CompoundTag data){
        return switch(part.group()){
            case "extractor" -> data.contains("extractorWorkingMask", net.minecraft.nbt.Tag.TAG_INT)
                    ? data.getInt("extractorWorkingMask") : 0;
            case "cluster" -> data.contains("clusterWorkingMask", net.minecraft.nbt.Tag.TAG_INT)
                    ? data.getInt("clusterWorkingMask") : 0;
            case "shell"-> data.contains("dysonActive")?data.getInt("dysonActive"):-1;
            case "node"->data.contains("dysonActive")?OrbitalDysonNetwork.receivingNodes(data.getInt("dysonActive")):-1;
            case "capture","decomposer"->data.contains("captureWorkingMask")?data.getInt("captureWorkingMask"):-1;
            default->-1;
        };
    }
    public static BlockPos offset(){return offset(false);}
    public static BlockPos offset(boolean rift){return (rift ? OrbitalLayout.RIFT : OrbitalLayout.LEGACY).controller();}
    public static List<Part> parts(){return parts(false);}
    public static List<Part> parts(boolean rift){return rift ? RiftHolder.RIFT : Holder.LEGACY;}
    public static boolean isRift(net.minecraft.nbt.CompoundTag data){
        var layout = data == null ? null : OrbitalLayout.find(data.getString("layout"));
        return layout != null && layout.rift();
    }
    public static boolean isLegacy(net.minecraft.nbt.CompoundTag data) {
        return data != null && OrbitalLayout.LEGACY.preset.equals(data.getString("layout"));
    }
    public static boolean isSealed(net.minecraft.nbt.CompoundTag data){
        return data != null && OrbitalLayout.SEALED.preset.equals(data.getString("layout"));
    }
    public static BlockPos origin(BlockPos controller){return OrbitalLayout.LEGACY.origin(controller);}
    public static BlockPos origin(BlockPos controller, net.minecraft.nbt.CompoundTag data){
        if (data != null && data.contains("origin", net.minecraft.nbt.Tag.TAG_LONG))
            return BlockPos.of(data.getLong("origin"));
        return (isRift(data) ? OrbitalLayout.RIFT : OrbitalLayout.LEGACY).origin(controller, OrbitalOrientation.read(data));
    }
}
