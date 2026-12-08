package com.dishanhai.gt_shanhai.common.machine.chaos;

import net.minecraft.core.BlockPos;
import java.util.Comparator;
import java.util.List;

/** Stable archive coordinates and the same bit mapping as the authoritative availability scan. */
public final class OrbitalTerminalTopology {
    public record Part(String id,String group,BlockPos offset,String module,int matrices,String field,int bit){}
    private static final class Holder {
        static final List<Part> PARTS=OrbitalTopology.blueprint().anchors.entrySet().stream().map(e->{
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
            case "shell"-> data.contains("dysonActive")?data.getInt("dysonActive"):-1;
            case "node"->data.contains("dysonActive")?OrbitalDysonNetwork.receivingNodes(data.getInt("dysonActive")):-1;
            case "capture","decomposer"->data.contains("captureWorkingMask")?data.getInt("captureWorkingMask"):-1;
            default->-1;
        };
    }
    public static BlockPos offset(){return OrbitalTopology.controllerOffset();}
    public static List<Part> parts(){return Holder.PARTS;}
    public static BlockPos origin(BlockPos controller){return controller.subtract(OrbitalTopology.controllerOffset());}
}
