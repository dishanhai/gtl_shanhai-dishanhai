package com.dishanhai.gt_shanhai.common.machine.chaos;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.concurrent.CompletableFuture;

/** Surface LOD derived once from the same decoded predicate grid used to build the machine.
 * No level, block entity, GPU object or player is retained by this immutable CPU cache. */
public final class OrbitalTerminalMesh {
    public record Surface(int step,int side,int half,int[] faces,byte[] materials,short[] owners,String[] palette,String[] modules,int[][][] slices,int blocks) {}
    public record Hit(int cell,int module,double x,double y,double z) {}
    /** First held cell of the actual rendered LOD mesh. At most three grid axes per step, on pointer release only. */
    public static Hit hit(Surface s,double ox,double oy,double oz,double ex,double ey,double ez,int layer,int onlyModule){
        return hit(s,ox,oy,oz,ex,ey,ez,layer,onlyModule,-1);
    }
    public static Hit hit(Surface s,double ox,double oy,double oz,double ex,double ey,double ez,int layer,int onlyModule,int skip){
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
            if(s.materials[id]!=0&&s.owners[id]!=skip&&(layer!=1||y>=half)&&(layer!=2||z>=half)&&(onlyModule<0||s.owners[id]==onlyModule))
                return new Hit(id,s.owners[id],ox+first*delta[0],oy+first*delta[1],oz+first*delta[2]);
            first=Math.min(next[0],Math.min(next[1],next[2]));
            for(int k=0;k<3;k++)if(next[k]<=first+1e-11){cell[k]+=sign[k];next[k]+=stride[k];}
        }
        return null;
    }
    private static final class Holder {
        static final CompletableFuture<Surface> MESH=CompletableFuture.supplyAsync(()->surface(ChaosConstruction.orbitalStructure(),2));
    }
    private static final class RiftHolder {
        static final CompletableFuture<Surface> MESH=CompletableFuture.supplyAsync(()->surface(
                ChaosConstruction.orbitalStructure(OrbitalLayout.RIFT),2));
    }
    private static final class SealedHolder {
        static final CompletableFuture<Surface> MESH=CompletableFuture.supplyAsync(()->surface(
                ChaosConstruction.orbitalStructure(OrbitalLayout.SEALED),2));
    }
    private OrbitalTerminalMesh(){}
    public static CompletableFuture<Surface> request(){return request(false);}
    public static CompletableFuture<Surface> request(boolean rift){return request(rift, false);}
    public static CompletableFuture<Surface> request(boolean rift, boolean sealed){
        return sealed ? SealedHolder.MESH : rift ? RiftHolder.MESH : Holder.MESH;
    }
    static Surface surface(ChaosStructure source,int step){
        int half=Math.floorDiv(source.radius,step)+2,side=2*half+1;
        byte[] cells=new byte[side*side*side];short[] owners=new short[cells.length];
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
                if(cells[i]==0){cells[i]=(byte)mat;owners[i]=(short)ChaosStructure.Section.part(e);}
                blocks++;
            }
        }
        int[] dirs={-1,1,-side,side,-side*side,side*side};
        // [whole, upper Y, back Z] x [whole archive, modules...]; the cut plane emits new faces.
        int[][][] slices=new int[3][][];
        for(int layer=0;layer<3;layer++){
            var whole=new IntArrayList();var parts=new IntArrayList[source.parts.length];
            for(int m=0;m<parts.length;m++)parts[m]=new IntArrayList();
            for(int i=0;i<cells.length;i++)if(cells[i]!=0){
                int v=layer==1?i/side%side:layer==2?i/(side*side):half;
                if(v<half)continue;
                for(int f=0;f<6;f++){
                    int neighbor=i+dirs[f],packed=(i<<3)|f;
                    if(cells[neighbor]==0||v==half&&(layer==1&&f==2||layer==2&&f==4)){
                        whole.add(packed);parts[owners[i]].add(packed);
                    }else if(owners[i]!=owners[neighbor])parts[owners[i]].add(packed);
                }
            }
            int[][] group=slices[layer]=new int[parts.length+1][];group[0]=whole.toIntArray();
            for(int m=0;m<parts.length;m++)group[m+1]=parts[m].toIntArray();
        }
        return new Surface(step,side,half,slices[0][0],cells,owners,source.palette.clone(),source.parts.clone(),slices,blocks);
    }
}
