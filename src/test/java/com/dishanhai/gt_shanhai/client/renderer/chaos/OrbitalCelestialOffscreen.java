package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.FloatBuffer;
import java.nio.file.Path;
import java.util.SplittableRandom;
import org.joml.Vector3f;
import org.joml.Vector4f;
import static org.lwjgl.opengl.GL33C.*;

/** Linear test targets and the same display transfer as the production LDR pocket. */
final class OrbitalCelestialOffscreen {
    private OrbitalCelestialOffscreen() {}

    static void linear(TextureTarget target) {
        RenderSystem.bindTexture(target.getColorTextureId());
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA16F, target.width, target.height, 0, GL_RGBA, GL_FLOAT, 0L);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        target.bindWrite(true);
        if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) throw new AssertionError("float target");
    }

    static void background(TextureTarget scene, OrbitalCelestialFrame frame, FloatBuffer pixels,
                                   boolean chart, boolean galaxy) {
        background(scene,frame,pixels,chart,galaxy?new Vector3f():null,frame.radius());
    }

    static void background(TextureTarget scene, OrbitalCelestialFrame frame, FloatBuffer pixels,
                           boolean chart,Vector3f lens,float sourceScale) {
        int w = scene.width, h = scene.height;
        var data = new float[w * h * 4];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int i = (y*w+x)*4;
            float cloud = (float) Math.exp(-Math.pow((y / (double) h - .43 - .19 * x / w) * 10, 2));
            boolean line = chart && (x%24 == 0 || y%24 == 0);
            data[i] = .0022f + .0018f*cloud + (line ? .085f : 0);
            data[i+1] = .0032f + .0017f*cloud + (line ? .12f : 0);
            data[i+2] = .0075f + .007f*cloud + (line ? .18f : 0);
            data[i+3] = 1;
        }
        var random = new SplittableRandom(frame.seed());
        var p = new Vector4f();
        for (int i = 0; i < 18_000; i++) {
            double a = random.nextDouble(Math.PI * 2), z = random.nextDouble(-1, 1), radial = Math.sqrt(1-z*z);
            float flux = (float) (.08 + .70 * Math.pow(random.nextDouble(), 6));
            float tint = (float) random.nextDouble();
            frame.localToClip().transform(p.set((float)(180*radial*Math.cos(a)), (float)(180*z), (float)(180*radial*Math.sin(a)), 1));
            if (p.w <= 0 || Math.abs(p.x) >= p.w || Math.abs(p.y) >= p.w) continue;
            float px=(.5f+.5f*p.x/p.w)*w, py=(.5f+.5f*p.y/p.w)*h;
            for(int dy=-1;dy<=1;dy++) for(int dx=-1;dx<=1;dx++) {
                int x=(int)px+dx, y=(int)py+dy;
                if (x<0 || y<0 || x>=w || y>=h) continue;
                float weight=flux*(float)Math.exp(-2.9*((x+.5-px)*(x+.5-px)+(y+.5-py)*(y+.5-py)));
                int k=(y*w+x)*4;
                data[k]+=weight*(.65f+.35f*tint); data[k+1]+=weight*.8f; data[k+2]+=weight*(1-.26f*tint);
            }
        }
        if (lens!=null) addReferenceGalaxy(frame,data,w,h,lens,sourceScale);
        pixels.clear(); pixels.put(data).flip();
        RenderSystem.bindTexture(scene.getColorTextureId());
        glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, w, h, GL_RGBA, GL_FLOAT, pixels);
        scene.bindWrite(true);
        RenderSystem.depthMask(true); glClearDepth(1); glClear(GL_DEPTH_BUFFER_BIT);
    }

    /** A fixed inclined spiral behind the core, entirely inside the optical domain. */
    private static void addReferenceGalaxy(OrbitalCelestialFrame frame,float[] data,int width,int height,
                                           Vector3f anchor,float scale) {
        var right = frame.localToView().positiveX(new Vector3f());
        var up = frame.localToView().positiveY(new Vector3f());
        var back = frame.localToView().positiveZ(new Vector3f());
        var centre = new Vector3f(anchor).fma(-.51f*scale,back).fma(.21f*scale,right).fma(.045f*scale,up);
        var major = new Vector3f(right).mul(.94f).fma(.34f, up).normalize();
        var minor = new Vector3f(major).cross(back).normalize().mul(.57f).fma(.82f, back).normalize();
        var normal = new Vector3f(major).cross(minor);
        var origin = new Vector3f();
        var dir = new Vector3f();
        for (int y=0; y<height; y++) for (int x=0; x<width; x++) {
            float nx=2*(x+.5f)/width-1, ny=2*(y+.5f)/height-1;
            frame.clipToLocal().transformProject(origin.set(nx,ny,-1));
            frame.clipToLocal().transformProject(dir.set(nx,ny,.5f)).sub(origin).normalize();
            float denominator = dir.dot(normal);
            if (Math.abs(denominator) < .001f) continue;
            float t = (centre.dot(normal) - origin.dot(normal))/denominator;
            if (t <= 0) continue;
            origin.fma(t, dir).sub(centre);
            double a = origin.dot(major)/(.29*scale), b = origin.dot(minor)/(.29*scale);
            double r = Math.hypot(a,b);
            if (r > 1.24) continue;
            double theta=Math.atan2(b,a), winding=2*theta-5.3*Math.log1p(3*r);
            double arm=Math.exp(-Math.pow(3.0*Math.sin(winding*.5),2));
            double dust=1-.79*Math.exp(-Math.pow(4.0*Math.sin(winding*.5+.34),2));
            double disc=Math.exp(-2.9*r*r)*Math.min(1,(1.24-r)*3.5)*dust;
            double nucleus=Math.exp(-55*r*r), knots=.74+.26*Math.cos(31*a+17*b)*Math.cos(14*a-37*b);
            int i=4*(y*width+x);
            data[i] += (float)(.31*nucleus+disc*(.023+.11*arm*knots));
            data[i+1] += (float)(.21*nucleus+disc*(.032+.14*arm*knots));
            data[i+2] += (float)(.09*nucleus+disc*(.062+.25*arm*knots));
        }
    }

    static int[] read(TextureTarget target, FloatBuffer pixels) {
        int w=target.width, h=target.height;
        pixels.clear(); glBindFramebuffer(GL_READ_FRAMEBUFFER,target.frameBufferId);
        glReadPixels(0,0,w,h,GL_RGBA,GL_FLOAT,pixels);
        var color=new int[w*h];
        for(int y=0;y<h;y++) for(int x=0;x<w;x++) {
            int k=4*(y*w+x);
            float r=pixels.get(k), g=pixels.get(k+1), b=pixels.get(k+2);
            float peak=Math.max(r,Math.max(g,b));
            if(!Float.isFinite(peak) || peak<0) throw new AssertionError("Invalid radiance");
            double shoulder=Math.max(0,peak-.42);
            double factor=(1-Math.exp(-1.52*Math.min(peak,.42))+.52*shoulder/(.65+shoulder))/Math.max(peak,.000001);
            color[(h-1-y)*w+x]=display(r*factor)<<16 | display(g*factor)<<8 | display(b*factor);
        }
        return color;
    }

    private static int display(double linear) {
        double srgb = linear<=.0031308 ? 12.92*linear : 1.055*Math.pow(linear,1/2.4)-.055;
        return (int)Math.round(255*Math.clamp(srgb,0,1));
    }

    static void save(Path path,int width,int height,int[] colors) throws Exception {
        var image=new BufferedImage(width,height,BufferedImage.TYPE_INT_RGB);
        image.setRGB(0,0,width,height,colors,0,width);
        ImageIO.write(image,"PNG",path.toFile());
    }
}
