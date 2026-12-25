package com.dishanhai.gt_shanhai.client.gui.editorial;

import com.google.gson.*;
import java.util.*;
import java.util.regex.Pattern;

/** Local editorial asset description; Markdown never supplies a path or shader source. */
public record FigurePlate(Placement placement, int maxWidth, double side, int width, int height, List<Layer> layers, List<Label> labels, String altZh, String altEn) {
    public enum Placement { INLINE, LEFT, RIGHT, UNDERPRINT }
    public record Label(String zh,String hant,String en,double x,double y,boolean right,double rail) {
        public String text(boolean english,boolean trad){return english?en:trad?hant:zh;}
    }
    public enum Blend { NORMAL, MULTIPLY, ADD }
    public enum Mask { NONE, FEATHER }
    public record Layer(String still, String atlas, int columns, int frames, int frameMs, double opacity,
                        Blend blend, Mask mask, double x, double y, double w, double h) {}
    public record Marker(String id, String caption, Placement override) {}
    public record Box(int x, int y, int width, int height, int textLeft, int textRight, int before, int minHeight, boolean underprint) {
        public boolean visible(int offset, int viewportHeight) { return y + height > offset && y < (long) offset + viewportHeight; }
    }
    private static final Pattern ID = Pattern.compile("[a-z][a-z0-9_]{0,47}");
    private static final Pattern ASSET = Pattern.compile("(?:[a-z0-9_]+/){0,4}[a-z0-9_]+\\.(?:png|jpg|jpeg|svg)");
    static boolean validId(String id) {
        return ID.matcher(id).matches();
    }
    public static Marker marker(String line) {
        if (!line.startsWith("{{figure:")) return null;
        int end = line.indexOf("}}", 9);
        if (end < 10 || end > 70) return null;
        String id = line.substring(9, end), caption = line.substring(end + 2).strip();
        Placement override=null;
        int at=id.indexOf('@');
        if(at>=0){
            try{override=Placement.valueOf(id.substring(at+1).toUpperCase(Locale.ROOT));}catch(IllegalArgumentException bad){return null;}
            id=id.substring(0,at);
        }
        return validId(id) && !caption.isEmpty() ? new Marker(id, caption,override) : null;
    }
    public FigurePlate { layers = List.copyOf(layers); labels=List.copyOf(labels); }
    public static FigurePlate parse(String json) {
        if (json.length() > 8192) throw new IllegalArgumentException("Oversize plate");
        JsonObject p = JsonParser.parseString(json).getAsJsonObject();
        if (integer(p, "schema", 0, 1, 1) != 1) throw new IllegalArgumentException("Unknown schema");
        var layers = new ArrayList<Layer>(); var raw = p.getAsJsonArray("layers");
        if (raw.isEmpty() || raw.size() > 4) throw new IllegalArgumentException("Layer count");
        for (var e : raw) {
            var l = e.getAsJsonObject(); String still = path(l.get("still").getAsString());
            String atlas = l.has("atlas") ? path(l.get("atlas").getAsString()) : null;
            int frames = integer(l,"frames",1,1,64), columns = integer(l,"columns",1,1,8);
            if (atlas == null && frames != 1 || columns > frames) throw new IllegalArgumentException("Atlas dimensions");
            layers.add(new Layer(still,atlas,columns,frames,integer(l,"frame_ms",90,40,2000),
                    number(l,"opacity",1,0,1), choice(l,"blend",Blend.NORMAL), choice(l,"mask",Mask.NONE),
                    number(l,"x",0,0,.95),number(l,"y",0,0,.95),number(l,"w",1,.05,1),number(l,"h",1,.05,1)));
        }
        var labels=new ArrayList<Label>();
        if(p.has("labels")){
            var a=p.getAsJsonArray("labels"); if(a.size()>4)throw new IllegalArgumentException("labels");
            for(var e:a){
                var v=e.getAsJsonObject();String zh=text(v,"zh","",18),en=text(v,"en","",30);
                if(zh.isEmpty()||en.isEmpty())throw new IllegalArgumentException("Empty label");
                labels.add(new Label(zh,text(v,"hant",zh,18),en,number(v,"x",.5,0,1),number(v,"y",.5,0,1),
                    v.has("right")&&v.get("right").getAsBoolean(),number(v,"rail",.5,.05,.95)));
            }
        }
        return new FigurePlate(choice(p,"placement",Placement.INLINE),integer(p,"max_width",420,40,640),
                number(p,"side",.45,.25,.60),integer(p,"width",448,16,2048),integer(p,"height",224,16,2048),layers, labels, text(p,"alt_zh","",320),text(p,"alt_en","",420));
    }
    private static String text(JsonObject p,String k,String fallback,int max){
        String s=p.has(k)?p.get(k).getAsString():fallback;
        if(s.length()>max||s.chars().anyMatch(Character::isISOControl))throw new IllegalArgumentException(k);
        return s;
    }
    private static String path(String s) {
        if (s.length()>100 || !ASSET.matcher(s).matches()) throw new IllegalArgumentException("Not a local editorial texture");
        return s;
    }
    private static double number(JsonObject o,String k,double d,double lo,double hi) {
        double v=o.has(k)?o.get(k).getAsDouble():d;
        if (!Double.isFinite(v) || v<lo || v>hi) throw new IllegalArgumentException(k);
        return v;
    }
    private static int integer(JsonObject o,String k,int d,int lo,int hi) {
        double v=number(o,k,d,lo,hi); if (v!=Math.rint(v)) throw new IllegalArgumentException(k);
        return (int)v;
    }
    private static <E extends Enum<E>> E choice(JsonObject p,String k,E fallback) {
        return p.has(k)?Enum.valueOf(fallback.getDeclaringClass(),p.get(k).getAsString().toUpperCase(Locale.ROOT)):fallback;
    }
    /** Reserve space before the host wraps the actual text; never paint over a half-width caption. */
    public Box compose(int left, int top, int available, boolean accessible, Placement override) {
        var placement=override!=null?override:this.placement;
        int w=Math.max(1,available), gap=Math.min(9, w/8);
        boolean aside = (placement==Placement.LEFT || placement==Placement.RIGHT) && w>=224 && !accessible;
        boolean under = placement==Placement.UNDERPRINT && w>=224 && !accessible;
        int iw=Math.min(maxWidth,aside?Math.max(1,(int)(w*side)):w);
        int ih=Math.max(1,(int)Math.round((double)iw*height/width));
        if (ih>172) {iw=Math.max(1,iw*172/ih); ih=172;}
        int x=aside && placement==Placement.LEFT?left:aside || under?left+w-iw:left;
        int l=aside && placement==Placement.LEFT?iw+gap:0;
        int r=aside && placement==Placement.RIGHT?iw+gap:0;
        return new Box(x,top,iw,ih,l,r,aside || under?0:ih+gap,ih+gap,under);
    }
    public static int frame(long elapsed, Layer l, boolean reduce) {
        return reduce ? l.frames()-1 : (int)Math.min(l.frames()-1, Math.max(0,elapsed)/l.frameMs());
    }
}
