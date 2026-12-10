package com.dishanhai.gt_shanhai.common.machine.chaos;

import com.dishanhai.gt_shanhai.api.structure.GTStructureNative;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.UUID;

/** A sealed v1 sky timeline and five optical poses. Not a machine, player, or renderer state. */
public final class ChaosSkyPlan {
    public static final int VERSION = 1;
    public static final int MODE_PERSONAL = 1, MODE_LEGACY = 2;
    static final int WORDS = 49;
    private static final int FADE_TICKS = 24;
    private static final String[] TYPES = {"quasar", "hole", "magnetar", "remnant", "lens"};
    private static final double[] BASE = {.115, .130, .102, .124, .108};
    private static final double[] SUPPORT = {1.30, 1.18, 1.16, 1.10, .94};
    private static final double[][] FIELDS = {{97,-13.5}, {305,35}, {156,-60}, {266,-28}};
    private static final double[][] SLOTS = {{-.33,.184}, {.34,.184}, {.331,-.146}, {.02,-.242}, {-.344,-.155}};
    private static final double TAN_VERTICAL = StrictMath.tan(23.0 * Math.PI / 180.0);
    private static final int POSE_SCALE = 100_000_000;
    private final int[] words;
    private final Pose[] poses = new Pose[5];
    private final boolean nativeUsed;
    private final long epoch, survey, acquire, deep;

    public record Pose(float x, float y, float z, float tanRadius, int phaseMillis) {}

    private ChaosSkyPlan(int[] words, boolean nativeUsed) {
        this.words = words;
        this.nativeUsed = nativeUsed;
        epoch = wide(words,42);
        survey = wide(words,27);
        acquire = wide(words,29);
        deep = wide(words,31);
        for (int i=0;i<poses.length;i++) {
            int at=7+4*i;
            poses[i]=new Pose(words[at]/(float)POSE_SCALE,words[at+1]/(float)POSE_SCALE,
                    words[at+2]/(float)POSE_SCALE,words[at+3]/(float)POSE_SCALE,words[44+i]);
        }
    }

    static ChaosSkyPlan create(Path directory, long universe, long origin, String dimension, long epoch, long first, boolean preferNative) {
        requireTimes(epoch,first);
        long hash=fnv(dimension);
        int[] nativeWords=preferNative ? GTStructureNative.chaosSkyPlan(directory,universe,origin,hash,epoch,first) : null;
        if (valid(nativeWords) && wide(nativeWords,42)==epoch) return new ChaosSkyPlan(nativeWords,true);
        return new ChaosSkyPlan(javaWords(universe,origin,hash,epoch,first),false);
    }

    /** Client-side restoration of a detached, authorized payload, without calling JNI on every frame. */
    public static ChaosSkyPlan decode(int[] payload) {
        if (!valid(payload)) return null;
        return new ChaosSkyPlan(payload.clone(),false);
    }

    public int[] encode() { return words.clone(); }
    public long seed() { return wide(words,2); }
    public int field() { return words[1]; }
    public double ra() { return words[4]/1e6; }
    public double dec() { return words[5]/1e6; }
    public Pose pose(int type) { return poses[type]; }
    public boolean nativeUsed() { return nativeUsed; }
    public long epoch() { return epoch; }
    public long survey() { return survey; }
    public long acquire() { return acquire; }
    public long deep() { return deep; }
    public int dwellTicks() { return words[33]; }
    public int stage(long tick) { return tick<survey ? 0 : tick<acquire ? 1 : tick<deep ? 2 : 3; }

    /** Intended roster. An outgoing member reaches zero before its replacement can be drawn. */
    public int roster(long tick) {
        int stage=stage(tick);
        return stage<3 ? words[34+stage] : matureMask((tick-deep)/dwellTicks());
    }

    public float visibility(int type, long tick, boolean reducedMotion) {
        int bit=1<<type;
        int stage=stage(tick), target=roster(tick);
        if (reducedMotion || stage==0) return (target&bit)==0 ? 0f : 1f;
        long elapsed;
        int previous;
        if (stage==3) {
            long turn=(tick-deep)/dwellTicks();
            elapsed=(tick-deep)%dwellTicks();
            previous=turn==0 ? words[36] : matureMask(turn-1);
        } else {
            elapsed=tick-(stage==1 ? survey : acquire);
            previous=words[33+stage];
        }
        boolean was=(previous&bit)!=0, now=(target&bit)!=0;
        if (was && now) return 1f;
        if (was) return 1f-fade(elapsed);
        if (!now) return 0f;
        return fade(elapsed-((previous & ~target)!=0 ? FADE_TICKS : 0));
    }

    private int matureMask(long turn) { return words[37+(int)(turn%5)]; }
    private static float fade(long elapsed) {
        float t=Math.clamp(elapsed/(float)FADE_TICKS,0f,1f);
        return t*t*(3f-2f*t);
    }

    private static boolean valid(int[] w) {
        if (w==null || w.length!=WORDS || w[0]!=VERSION || w[1]<0 || w[1]>=FIELDS.length
                || w[4]<0 || w[4]>=360_000_000 || w[5]<-70_000_000 || w[5]>70_000_000
                || w[6]<1 || w[6]>13 || w[33]<660 || w[33]>1020 || w[34]!=0) return false;
        long age=wide(w,42), a=wide(w,27), b=wide(w,29), c=wide(w,31);
        if (age<0 || age>Long.MAX_VALUE-4096 || a<age+40 || a>age+60 || b<a+80 || b>age+520
                || c<b+200 || c>age+1480) return false;
        for (int i=0;i<5;i++) {
            int at=7+4*i;
            double x=w[at]/(double)POSE_SCALE, y=w[at+1]/(double)POSE_SCALE, z=w[at+2]/(double)POSE_SCALE;
            if (Math.abs(x*x+y*y+z*z-1)>1e-6 || w[at+3]<=0 || w[at+3]>=POSE_SCALE/5
                    || w[44+i]<0 || w[44+i]>=240_000) return false;
        }
        if ((w[35]&w[36])!=w[35] || (w[36]&w[37])!=w[36]) return false;
        int all=0;
        for (int i=35;i<42;i++) {
            int mask=w[i], count=Math.min(i-34,3);
            if ((mask&~31)!=0 || Integer.bitCount(mask)!=count) return false;
            if (i>=37) {
                all|=mask;
                if (Integer.bitCount(mask & w[37+(i-36)%5])!=2) return false;
            }
        }
        return all==31;
    }

    private static long wide(int[] w,int at) { return (long)w[at]<<32 | Integer.toUnsignedLong(w[at+1]); }
    private static void putLong(int[] w,int at,long value) { w[at]=(int)(value>>>32); w[at+1]=(int)value; }
    private static void requireTimes(long epoch,long first) {
        if (epoch<0 || epoch>Long.MAX_VALUE-4096 || (first!=-1 && first<epoch)) {
            throw new IllegalArgumentException("Invalid Chaos sky observation clock");
        }
    }

    private static long mix(long n) {
        n=(n^(n>>>30))*0xbf58476d1ce4e5b9L;
        n=(n^(n>>>27))*0x94d049bb133111ebL;
        return n^(n>>>31);
    }
    static long personalUniverse(long universe, UUID viewer) {
        long high = mix(viewer.getMostSignificantBits() ^ 0xf44c9321f578cba7L);
        long low = mix(viewer.getLeastSignificantBits() ^ 0x3cfb9645eccf14a7L);
        return mix(universe ^ high ^ Long.rotateLeft(low, 29));
    }
    static long layoutSeed(long universe, long origin, long dimensionHash) {
        return mix(universe^mix(origin)^dimensionHash^fnv("gtsh:chaos-sky/layout-v1"));
    }
    static long fnv(String name) {
        long hash=0xcbf29ce484222325L;
        for (byte b:name.getBytes(StandardCharsets.UTF_8)) hash=(hash^Byte.toUnsignedInt(b))*0x100000001b3L;
        return hash;
    }
    private static long keyed(long seed,String key) { return mix(seed^fnv(key)); }
    private static double unit(long seed,String key) { return (keyed(seed,key)>>>11)*0x1.0p-53; }
    private static long sample(long seed,String key,int lo,int hi) {
        return lo+(long)((hi-lo+1)*unit(seed,key));
    }
    private static int quant(double n,double unit) { return (int)StrictMath.floor(n*unit+.5); }
    private static long sat(long x,int delta) { return x>Long.MAX_VALUE-delta ? Long.MAX_VALUE : x+delta; }
    private static double angle(double cosine) { return StrictMath.acos(Math.clamp(cosine,-1.,1.)); }
    private static Integer[] order(long seed,String label) {
        Long[] keys=new Long[5];
        for (int i=0;i<keys.length;i++) keys[i]=keyed(seed,label+"."+TYPES[i]);
        var ids=new Integer[]{0,1,2,3,4};
        // Object sort is stable, so equal keys retain canonical type order.
        Arrays.sort(ids,(a,b)->Long.compareUnsigned(keys[a],keys[b]));
        return ids;
    }

    private static boolean fits(double[][] poses) {
        for (int i=0;i<poses.length;i++) {
            double[] p=poses[i];
            double radius=StrictMath.atan(p[3]*SUPPORT[i]), s=StrictMath.sin(radius), z=p[2], base=z*z-s*s;
            for (int axis=0;axis<2;axis++) {
                double x=p[axis], lim=TAN_VERTICAL*(axis==0 ? 4./3. : 1.);
                double extent=s*StrictMath.sqrt(x*x+base);
                if (Math.max(Math.abs((x*z-extent)/base),Math.abs((x*z+extent)/base))>lim-.017) return false;
            }
            if (angle(z)<radius+.10) return false;
            for (int j=0;j<i;j++) {
                double[] q=poses[j];
                double dot=p[0]*q[0]+p[1]*q[1]+p[2]*q[2];
                if (angle(dot)<radius+StrictMath.atan(q[3]*SUPPORT[j])+.025) return false;
            }
        }
        return true;
    }

    /** Same v1 format and constants as native/gtbss/src/chaos_sky.rs. */
    static int[] javaWords(long universe,long origin,long dimensionHash,long epoch,long first) {
        requireTimes(epoch,first);
        long seed=layoutSeed(universe,origin,dimensionHash);
        int field=(int)Long.remainderUnsigned(keyed(seed,"field.index"),FIELDS.length);
        double ra=FIELDS[field][0]+8.*(unit(seed,"field.ra")-.5), dec=FIELDS[field][1]+5.*(unit(seed,"field.dec")-.5);
        double a=StrictMath.toRadians(ra), b=StrictMath.toRadians(dec);
        double sa=StrictMath.sin(a), ca=StrictMath.cos(a), sb=StrictMath.sin(b), cb=StrictMath.cos(b);
        double[] center={ca*cb,sa*cb,sb}, east={sa,-ca,0.}, north={-ca*sb,-sa*sb,cb};

        var slots=order(seed,"slot");
        double[][] poses=new double[5][4];
        int attempts=0;
        for (int attempt=0;attempt<=12;attempt++) {
            for (int k=0;k<slots.length;k++) {
                int i=slots[k];
                double x=SLOTS[k][0], y=SLOTS[k][1], scale=BASE[i]*.77;
                if (attempt<12) {
                    String label="pose."+TYPES[i]+"."+attempt;
                    x+=.048*(unit(seed,label+".x")-.5);
                    y+=.037*(unit(seed,label+".y")-.5);
                    scale=BASE[i]*(.86+.17*unit(seed,label+".size"));
                }
                double length=StrictMath.sqrt(x*x+y*y+1.);
                poses[i][0]=x/length; poses[i][1]=y/length; poses[i][2]=1./length; poses[i][3]=scale;
            }
            if (fits(poses)) { attempts=attempt+1; break; }
        }
        if (attempts==0) throw new IllegalStateException("No certified Chaos sky layout");

        int[] w=new int[WORDS];
        w[0]=VERSION; w[1]=field; putLong(w,2,seed);
        w[4]=quant(ra,1e6); w[5]=quant(dec,1e6); w[6]=attempts;
        for (int i=0;i<poses.length;i++) {
            double[] p=poses[i];
            for (int j=0;j<3;j++) w[7+4*i+j]=quant(p[0]*east[j]+p[1]*north[j]+p[2]*center[j],POSE_SCALE);
            w[10+4*i]=quant(p[3],POSE_SCALE);
            w[44+i]=(int)sample(seed,"phase."+TYPES[i],0,239_999);
        }
        long survey=epoch+sample(seed,"stage.survey",40,60);
        long acquire=epoch+sample(seed,"stage.acquire",360,520);
        long deep=epoch+sample(seed,"stage.deep",1080,1480);
        if (first>=0) {
            acquire=Math.max(survey+80,Math.min(acquire,sat(first,60)));
            deep=Math.max(acquire+200,Math.min(deep,sat(first,420)));
        }
        putLong(w,27,survey); putLong(w,29,acquire); putLong(w,31,deep);
        w[33]=(int)sample(seed,"stage.hold",660,1020);
        var roster=order(seed,"order");
        w[35]=1<<roster[0]; w[36]=w[35] | 1<<roster[1];
        for (int k=0;k<5;k++) w[37+k]=(1<<roster[k]) | (1<<roster[(k+1)%5]) | (1<<roster[(k+2)%5]);
        putLong(w,42,epoch);
        return w;
    }
}
