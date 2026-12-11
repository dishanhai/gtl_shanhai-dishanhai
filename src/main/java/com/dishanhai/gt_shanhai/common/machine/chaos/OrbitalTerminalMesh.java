package com.dishanhai.gt_shanhai.common.machine.chaos;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import java.util.BitSet;
import java.util.concurrent.CompletableFuture;
import java.util.function.IntPredicate;

/** Surface LOD derived once from the same decoded predicate grid used to build the machine.
 * No level, block entity, GPU object or player is retained by this immutable CPU cache. */
public final class OrbitalTerminalMesh {
    public static final class Surface {
        private final int step,side,half,blocks;
        private final int[] faces;
        private final byte[] materials;
        private final short[] owners;
        private final String[] palette,modules;
        private final int[][][] slices;
        private final Int2IntOpenHashMap exact;
        public Surface(int step,int side,int half,int[] faces,byte[] materials,short[] owners,String[] palette,
                       String[] modules,int[][][] slices,int blocks) {
            this(step,side,half,faces,materials,owners,palette,modules,slices,blocks,null);
        }
        private Surface(int step,int side,int half,int[] faces,byte[] materials,short[] owners,String[] palette,
                        String[] modules,int[][][] slices,int blocks,Int2IntOpenHashMap exact) {
            this.step=step;this.side=side;this.half=half;this.faces=faces;this.materials=materials;
            this.owners=owners;this.palette=palette;this.modules=modules;this.slices=slices;this.blocks=blocks;this.exact=exact;
        }
        public int step(){return step;}
        public int side(){return side;}
        public int half(){return half;}
        public int[] faces(){return faces;}
        public String[] palette(){return palette;}
        public String[] modules(){return modules;}
        public int[][][] slices(){return slices;}
        public int blocks(){return blocks;}
        byte[] materials(){return materials;}        // Dense, coarse comparisons only.
        public int material(int i){return exact==null?materials[i]&255:exact.get(i)&255;}
        public int owner(int i){return exact==null?owners[i]:exact.get(i)>>>8;}
    }
    public record Hit(int cell,int module,double x,double y,double z) {}
    /** First held cell of the actual rendered LOD mesh. At most three grid axes per step, on pointer release only. */
    public static Hit hit(Surface s,double ox,double oy,double oz,double ex,double ey,double ez,int layer,int onlyModule){
        return hit(s,ox,oy,oz,ex,ey,ez,layer,onlyModule,-1);
    }
    public static Hit hit(Surface s,double ox,double oy,double oz,double ex,double ey,double ez,int layer,int onlyModule,int skip){
        return trace(s,ox,oy,oz,ex,ey,ez,layer,owner->owner!=skip&&(onlyModule<0||owner==onlyModule));
    }
    public static Hit hitSelected(Surface s,double ox,double oy,double oz,double ex,double ey,double ez,
                                  int layer,BitSet modules,int skip){
        return trace(s,ox,oy,oz,ex,ey,ez,layer,owner->owner!=skip&&(modules==null||modules.get(owner)));
    }
    private static Hit trace(Surface s,double ox,double oy,double oz,double ex,double ey,double ez,int layer,IntPredicate visible){
        double[] origin={ox,oy,oz},delta={ex-ox,ey-oy,ez-oz},stride=new double[3],next=new double[3];
        int n=s.side,half=s.half,step=s.step;double first=0,last=1,lo=-half*step,hi=(n-half)*step;
        for(int k=0;k<3;k++){
            if(Math.abs(delta[k])<1e-12){if(origin[k]<lo||origin[k]>=hi)return null;continue;}
            double a=(lo-origin[k])/delta[k],b=(hi-origin[k])/delta[k];first=Math.max(first,Math.min(a,b));last=Math.min(last,Math.max(a,b));
        }
        if(!(last>first))return null;
        int[] cell=new int[3],sign=new int[3];
        for(int k=0;k<3;k++){
            double p=origin[k]+(first+Math.min(1e-8,(last-first)*.5))*delta[k];
            cell[k]=(int)Math.floor(p/step)+half;sign[k]=Double.compare(delta[k],0);
            stride[k]=Math.abs(delta[k])<1e-12?Double.POSITIVE_INFINITY:step/Math.abs(delta[k]);
            next[k]=Double.isInfinite(stride[k])?stride[k]:(((cell[k]-half+(sign[k]>0?1:0))*step)-origin[k])/delta[k];
        }
        for(int iter=0;iter<3*n+3&&first<=last;iter++){
            int x=cell[0],y=cell[1],z=cell[2];if(x<0||y<0||z<0||x>=n||y>=n||z>=n)break;
            int id=x+n*(y+n*z);
            if(s.material(id)!=0&&(layer!=1||y>=half)&&(layer!=2||z>=half)){
                int owner=s.owner(id);
                if(visible.test(owner))
                    return new Hit(id,owner,ox+first*delta[0],oy+first*delta[1],oz+first*delta[2]);
            }
            first=Math.min(next[0],Math.min(next[1],next[2]));
            for(int k=0;k<3;k++)if(next[k]<=first+1e-11){cell[k]+=sign[k];next[k]+=stride[k];}
        }
        return null;
    }

    /** Combine existing module surfaces, dropping shared internal faces without touching the game structure. */
    public static int[] selectedFaces(Surface s,int layer,BitSet modules) {
        if(modules==null)return s.slices[layer][0];
        if(modules.cardinality()==1)return s.slices[layer][modules.nextSetBit(0)+1];
        var faces=new IntArrayList();
        int n=s.side(), plane=n*n;
        int[] delta={-1,1,-n,n,-plane,plane};
        for(int module=modules.nextSetBit(0);module>=0;module=modules.nextSetBit(module+1)) {
            for(int face:s.slices[layer][module+1]) {
                int neighbor=(face>>>3)+delta[face&7];
                if(s.material(neighbor)==0||!modules.get(s.owner(neighbor))
                        ||layer==1&&neighbor/n%n<s.half()||layer==2&&neighbor/plane<s.half()) faces.add(face);
            }
        }
        return faces.toIntArray();
    }
    private record Cached(OrbitalLayout layout, CompletableFuture<Surface> surface) {}
    private static Cached cached;
    private OrbitalTerminalMesh(){}
    public static CompletableFuture<Surface> request(){return request(false);}
    public static CompletableFuture<Surface> request(boolean rift){return request(rift, false);}
    public static synchronized CompletableFuture<Surface> request(boolean rift, boolean sealed){
        var layout=sealed?OrbitalLayout.SEALED:rift?OrbitalLayout.RIFT:OrbitalLayout.LEGACY;
        if(cached==null||layout!=cached.layout)
            cached=new Cached(layout,CompletableFuture.supplyAsync(()->surface(ChaosConstruction.orbitalStructure(layout),1)));
        return cached.surface;
    }
    static Surface surface(ChaosStructure source,int step){
        int half=Math.floorDiv(source.radius,step)+2,side=2*half+1;
        Int2IntOpenHashMap exact=step==1?new Int2IntOpenHashMap(160_000):null;
        byte[] cells=exact==null?new byte[side*side*side]:null;
        short[] owners=exact==null?new short[cells.length]:null;
        var occupied=new IntArrayList(160_000);
        int blocks=0;
        for(var section:source.sections){
            if(section.stage()==ChaosStructure.CLEARANCE)continue;
            for(int e:section.entries()){
                int mat=ChaosStructure.Section.material(e);
                if(mat==0)continue;
                int cell=ChaosStructure.Section.cell(e);
                int x=Math.floorDiv(section.x()*16+(cell&15),step)+half;
                int y=Math.floorDiv(section.y()*16+(cell>>8),step)+half;
                int z=Math.floorDiv(section.z()*16+(cell>>4&15),step)+half;
                int i=x+side*(y+side*z);
                int owner=ChaosStructure.Section.part(e);
                if(exact!=null){
                    if(exact.putIfAbsent(i,mat|(owner<<8))==0)occupied.add(i);
                }else if(cells[i]==0){cells[i]=(byte)mat;owners[i]=(short)owner;occupied.add(i);}
                blocks++;
            }
        }
        int[] dirs={-1,1,-side,side,-side*side,side*side};
        // [whole, upper Y, back Z] x [whole archive, modules...]; the cut plane emits new faces.
        // Iterate actual occupied coordinates once per cut, never the empty enclosing cube.
        occupied.unstableSort(null);
        int[][][] slices=new int[3][][];
        for(int layer=0;layer<3;layer++){
            var whole=new IntArrayList();var parts=new IntArrayList[source.parts.length];
            for(int m=0;m<parts.length;m++)parts[m]=new IntArrayList();
            for(int k=0;k<occupied.size();k++){
                int i=occupied.getInt(k),v=layer==1?i/side%side:layer==2?i/(side*side):half;
                if(v<half)continue;
                int owner=exact==null?owners[i]:exact.get(i)>>>8;
                for(int f=0;f<6;f++){
                    int neighbor=i+dirs[f],packed=(i<<3)|f;
                    int data=exact==null?(cells[neighbor]&255)|(owners[neighbor]<<8):exact.get(neighbor);
                    if((data&255)==0||v==half&&(layer==1&&f==2||layer==2&&f==4)){
                        whole.add(packed);parts[owner].add(packed);
                    }else if(owner!=(data>>>8))parts[owner].add(packed);
                }
            }
            int[][] group=slices[layer]=new int[parts.length+1][];group[0]=whole.toIntArray();
            for(int m=0;m<parts.length;m++)group[m+1]=parts[m].toIntArray();
        }
        return new Surface(step,side,half,slices[0][0],cells,owners,source.palette.clone(),source.parts.clone(),slices,blocks,exact);
    }
}
