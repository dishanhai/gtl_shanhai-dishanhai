"""Offline orbit camera. Draw only exposed faces decoded from the delivered Litematic."""
import math
import sys
import subprocess
import numpy as np
import moderngl as gl
from PIL import Image
from construct import TYPES,CACHE,read_grid
from materials import M,OUT,PACK,BASE,FACES

VERT = """#version 330
uniform mat3 camera;
uniform vec2 span;
uniform vec3 target;
in vec4 cell;
in vec4 surface;
out vec2 texUV;
out vec3 position;
flat out vec3 normal;
flat out float ao;
flat out int id;
flat out int layer;
void main(){
    int k = gl_VertexID;
    vec2 u = vec2(k%2,k/2);
    texUV = u;
    layer = int(cell.w)-1;
    id = 1 + layer % """ + str(len(FACES)) + """;
    ao = surface.w;
    vec3 n = surface.xyz;
    vec3 right = n.y==0. ? vec3(n.z,0.,-n.x) : vec3(1,0,0);
    vec3 down = cross(right,n);
    position = cell.xyz + n*.5 + right*(u.x-.5) + down*(u.y-.5);
    normal = n;
    vec3 view = camera*(position-target);
    gl_Position = vec4(view.xy/span*2., -view.z/520., 1.);
}"""

FRAG = """#version 330
uniform sampler2DArray tiles;
const int family[] = int[](""" + ','.join(map(str, BASE)) + """);
uniform mat3 camera;
uniform vec3 tint;
uniform float radius;
uniform float clock;
in vec2 texUV;
in vec3 position;
flat in vec3 normal;
flat in float ao;
flat in int id;
flat in int layer;
out vec4 light;
void main(){
    vec3 p = position;
    vec3 n = normalize(p);
    vec3 v = camera*n;
    float r = length(p);
    vec3 col = texture(tiles,vec3(texUV,float(layer)), -0.38).rgb;
    vec3 N = camera*normal;
    vec3 sun = normalize(vec3(-.55,.85,.15));
    float facing = .45+.55*dot(N,sun);
    float fall = smoothstep(-1.,1.,dot(v,sun));
    float lightLevel = (.15+1.08*facing+.31*fall)*ao;
    vec3 c = col*col*lightLevel;
    float nearfield = max(0.,1.-(r-radius)/60.);
    float reflected = pow(max(0.,dot(-n,normal)),2.);
    c += col*(.012+.15*nearfield+reflected*.56)*tint;
    c += col*vec3(.18,.045,.06)*max(0.,dot(N,vec3(.3,-.9,-.1)));
    if(id>=11 && id<=17){
        float rim = pow(1.-abs(v.z),2.);
        float shade = .22+.44*fall+.37*facing;
        c = col*col*shade*vec3(.8,.82,1.) + tint*rim*.24;
        if(id>=14){
           float wave=sin(dot(p,vec3(.034,-.052,.063))+clock*2.);
           float hot = (.82+.42*wave+.5*fall+rim*3.) * (id==17 ? 2.65:1.45);
           c = col*col*tint*hot;
        }
    }
    if(family[id]==6 || family[id]==7){
        c += col.r*col.r*vec3(1.6,.029,.066)*(family[id]==7 ? .85:.42);
    }
    if(id==10) c += col*col*vec3(2.25,2.8,5.);
    if(id==9) c += col*col*vec3(6.,3.8,3.0);
    if(id==8 || id==20){
        float spark = pow(.5+.5*cos((r-radius)*.48-clock*6.),5.);
        c += vec3(4.3,.075,.12) + vec3(3.,1.,.5)*(spark+float(id==8));
    }
    light = vec4(c,1.);
}"""
QUAD = """#version 330
out vec2 uv;
void main(){
    uv=vec2(gl_VertexID%2,gl_VertexID/2);
    gl_Position=vec4(2.*uv-1.,0.,1.);
}"""
SKY = """#version 330
uniform vec2 span;
in vec2 uv;
out vec4 color;
float hash21(vec2 v){
    vec3 p=fract(vec3(v.xyx)*vec3(.1031,.1030,.0973));
    p+=dot(p,p.yzx+33.33);
    return fract((p.x+p.y)*p.z);
}
float noise(vec2 p){
    vec2 i=floor(p), u=fract(p);
    u=u*u*(3.-2.*u);
    return mix(mix(hash21(i),hash21(i+vec2(1,0)),u.x),
               mix(hash21(i+vec2(0,1)),hash21(i+1.),u.x),u.y);
}
float fbm(vec2 p){
    float w=.53,t=0.;
    for(int i=0;i<8;i++){
        t+=w*noise(p);
        p=mat2(1.61,-1.21,1.21,1.61)*p+vec2(8.27,13.52);
        w*=.515;
    }
    return t;
}
vec3 stars(vec2 p,float density,float width){
    vec2 id=floor(p);
    float h=hash21(id);
    if(h>density) return vec3(0.);
    vec2 c=vec2(hash21(id+15.67),hash21(id+8.91))*.76+.12;
    vec2 d=(fract(p)-c)/width;
    float e=dot(d,d);
    float k=pow(hash21(id+8.1),6.);
    float a=(.06+3.2*k)*exp(-e*1.65)+.026*k*exp(-e*.045);
    a+=.04*k*exp(-50.*abs(d.x*d.y)-e*.015);
    return a*mix(vec3(.52,.65,1.),vec3(1.,.83,.74),hash21(id+6.71));
}
void main(){
    vec2 p = (uv-.5)*vec2(span.x/span.y,1.);
    float dust=fbm(p*4.9+vec2(17.3,2.));
    float f=fbm(p*5.7+dust*vec2(2.4,1.9));
    float band=p.y-p.x*.27+.085+.38*(f-.5);
    float sheet=exp(-band*band*17.)*pow(max(0.,dust+.95*f-.45),3.);
    vec3 blue=mix(vec3(.018,.076,.36),vec3(.105,.016,.192),smoothstep(-.58,.44,p.x+f*.5-.2));
    vec3 c=vec3(.0011,.0013,.006)+blue*sheet+vec3(.016,.016,.063)*pow(dust,4.);
    c+=vec3(.025,.016,.065)*exp(-6.*dot(p,p));
    c+=stars(p*245.,.065,.155)+stars(p*90.,.12,.061)+stars(p*35.,.056,.043);
    color=vec4(c,1.);
}"""
POST = """#version 330
uniform vec2 span;
uniform vec3 target;
uniform mat3 camera;
uniform vec3 tint;
uniform float radius;
uniform sampler2D scene;
uniform sampler2D sky;
in vec2 uv;
out vec4 outColor;
vec3 glow(float level){
    vec2 d = exp2(level)*.64/vec2(textureSize(scene,0));
    vec3 a = textureLod(scene,uv+d,level).rgb;
    a+=textureLod(scene,uv-d,level).rgb;
    a+=textureLod(scene,uv+d*vec2(-1,1),level).rgb;
    a+=textureLod(scene,uv+d*vec2(1,-1),level).rgb;
    return a*.25;
}
void main(){
    vec4 sample0=textureLod(scene,uv,0.);
    vec2 p = (uv-.5)*span+(camera*target).xy;
    float r = length(p)/radius;
    vec3 bg=texture(sky,uv).rgb;
    bg+=tint*(.23*exp(-10.*abs(r-1.))+.023*exp(-3.*abs(r-1.)));
    vec3 c = sample0.rgb + bg*(1.-sample0.a);
    vec3 b = .27*glow(1.)+.20*glow(2.)+.21*glow(3.)+.21*glow(4.)+.19*glow(5.)+.14*glow(6.);
    c+=b*vec3(.32,.27,.44);
    float vig=1.-.4*dot(uv-.5,uv-.5);
    c *= vig;
    c = 1.-exp(-1.37*c);
    outColor=vec4(pow(max(c,0.),vec3(.59,.587,.568)),1.);
}"""


def faces(name):
    a = read_grid(name,name)
    xyz = np.stack(np.nonzero(a),axis=1)
    axes = np.vstack([np.eye(3,dtype=int),-np.eye(3,dtype=int)])
    chunks = []
    for n in axes:
        pos = xyz[a[tuple((xyz+n).T)]==0]
        count = np.zeros(len(pos))
        for side in axes[axes@n==0]:
            count += (a[tuple((pos+n+side).T)]>0)
        chunks.append(np.column_stack((pos-len(a)//2,a[tuple(pos.T)],np.broadcast_to(n,pos.shape),1.-.13*count)))
    return np.concatenate(chunks).astype('f4')


class Stage:
    def __init__(self, name, size, ss=1):
        self.name = name
        self.w,self.h = size
        self.R = TYPES[name][1]
        self.ctx = ctx = gl.create_standalone_context(require=330)
        self.planet = ctx.program(vertex_shader=VERT,fragment_shader=FRAG)
        self.post = ctx.program(vertex_shader=QUAD,fragment_shader=POST)
        self.sky = ctx.program(vertex_shader=QUAD,fragment_shader=SKY)
        textures = b''.join(Image.open(PACK/'assets/gt_shanhai/textures/block'/('heliolift_'+m[0]+'.png')).tobytes() for m in M)
        self.tiles = ctx.texture_array((16,16,len(M)),3,textures)
        self.tiles.build_mipmaps()
        self.tiles.filter = (gl.LINEAR_MIPMAP_LINEAR,gl.NEAREST)
        self.buffer = ctx.buffer(faces(name))
        self.object = ctx.vertex_array(self.planet,[(self.buffer,'4f 4f /i','cell','surface')])
        self.composite = ctx.vertex_array(self.post,[])
        self.cosmos = ctx.vertex_array(self.sky,[])
        big = (self.w*ss,self.h*ss)
        self.surface = ctx.texture(big,4,dtype='f2')
        self.surface.repeat_x = self.surface.repeat_y = False
        self.scene = ctx.framebuffer([self.surface],ctx.depth_renderbuffer(big))
        self.bg = ctx.texture(size,4,dtype='f2')
        self.field = ctx.framebuffer([self.bg])
        self.field.use()
        self.sky['span'].value = size
        self.cosmos.render(gl.TRIANGLE_STRIP,vertices=4)
        self.final = ctx.framebuffer([ctx.texture(size,4)])
        self.post['scene'].value = 1
        self.post['sky'].value = 2
        self.bg.use(2)
        for prog in (self.planet,self.post):
            prog['radius'].value = TYPES[name][0]
            prog['tint'].value = {'O':(.58,.5,1.),'Standard':(1.,.64,.28),'AB':(.32,.73,1.)}[name]

    def render(self,az=8,el=36,roll=-57,zoom=2.43,target=(0,0,0),angle=0):
        az,el,roll = np.radians((az,el,roll))
        x = np.array([np.sin(az),0,-np.cos(az)])
        z = np.array([np.cos(az)*np.cos(el),np.sin(el),np.sin(az)*np.cos(el)])
        y = np.cross(z,x)
        c,s = np.cos(roll),np.sin(roll)
        mat = np.stack((x*c+y*s,y*c-x*s,z)).T.astype('f4')
        for prog in (self.planet,self.post):
            prog['camera'].write(mat.tobytes())
            prog['span'].value = (zoom*self.R*self.w/self.h,zoom*self.R)
            prog['target'].value = target
        self.planet['clock'].value = angle
        self.scene.use()
        self.ctx.enable(gl.DEPTH_TEST)
        self.ctx.clear(0,0,0,0)
        self.tiles.use(0)
        self.object.render(gl.TRIANGLE_STRIP,vertices=4,instances=self.buffer.size//32)
        self.ctx.disable(gl.DEPTH_TEST)
        self.surface.build_mipmaps(0,7)
        self.surface.use(1)
        self.final.use()
        self.composite.render(gl.TRIANGLE_STRIP,vertices=4)
        return self.final.read(components=3,alignment=1)

    def still(self, path, **pose):
        raw = self.render(**pose)
        Image.frombytes('RGB',(self.w,self.h),raw,'raw','RGB',0,-1).save(path)

    def movie(self):
        import imageio_ffmpeg as ffmpeg
        frames = 540
        args = [ffmpeg.get_ffmpeg_exe(),'-hide_banner','-loglevel','error','-y','-f','rawvideo',
                '-pix_fmt','rgb24','-s',f'{self.w}x{self.h}','-r','30','-i','-','-vf','vflip',
                '-an','-c:v','libx264','-threads','6','-crf','16','-preset','fast','-pix_fmt','yuv420p',
                '-movflags','+faststart',str(OUT/'Orbit.mp4')]
        with subprocess.Popen(args,stdin=subprocess.PIPE) as enc:
            for i in range(frames):
                theta = 2*math.pi*i/frames
                enc.stdin.write(self.render(8+math.degrees(theta),36+22*math.sin(theta),
                                            -57-12*math.sin(theta),angle=theta))
                if i%90==0:
                    print(i,flush=True)
            enc.stdin.close()
            if enc.wait():
                raise RuntimeError('encoder failed')


if __name__=='__main__':
    name = sys.argv[1]
    mode = sys.argv[2] if len(sys.argv)>2 else 'still'
    if mode=='movie':
        Stage(name,(1920,1080),2).movie()
    elif mode=='probe':
        CACHE.mkdir(parents=True,exist_ok=True)
        stage=Stage(name,(960,800))
        for k,(az,el,roll) in enumerate([(8,36,-57),(5,40,-56),(5,45,-53),(10,48,-48),(4,35,117),(14,42,125)]):
            stage.still(CACHE/f'pose{k}.png',az=az,el=el,roll=roll)
    else:
        stage=Stage(name,(2400,1920),2)
        stage.still(OUT/(name+'.png'))
        if name=='O':
            stage.still(OUT/'Collector.png',az=55,el=18,roll=32,zoom=.74,target=(136,0,0))
