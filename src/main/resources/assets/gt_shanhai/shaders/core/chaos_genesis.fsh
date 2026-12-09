#version 150
#moj_import <gt_shanhai:chaos_pocket_ray.glsl>
#moj_import <gt_shanhai:chaos_orbit.glsl>
#moj_import <gt_shanhai:stellar_photosphere.glsl>
uniform sampler2D SceneDepth;
uniform mat4 LocalToClip,ClipToLocal;
uniform vec2 Viewport,CopyUv;
uniform vec4 CopyRect,GenesisState;
uniform int HasSceneDepth,FineStreams;
uniform float PocketRadius,Pixels;
flat in vec4 inlet;
flat in vec4 outlet;
flat in vec4 material;
out vec4 fragColor;

float gaussianPrimitive(float x) {
    return x * inversesqrt(.64 + x*x);
}

void main() {
    vec2 ndc=gl_FragCoord.xy*(2.0/Viewport)-1.0;
    vec3 origin=pocketUnproject(ClipToLocal,ndc,-1.0);
    vec3 ray=normalize(pocketUnproject(ClipToLocal,ndc,.5)-origin);
    float chord;
    vec2 domain=pocketSurfaces(origin,ray,PocketRadius,chord);
    if(chord<=0.0) discard;
    float limit=domain.y;
    if(HasSceneDepth!=0) {
        float depth=texture(SceneDepth,pocketCopyUv(gl_FragCoord.xy,CopyRect,CopyUv,textureSize(SceneDepth,0))).r;
        if(depth<1) limit=min(limit,dot(pocketUnproject(ClipToLocal,ndc,depth*2.0-1.0)-origin,ray));
    }
    vec3 delta=outlet.xyz-inlet.xyz, toStart=origin-inlet.xyz;
    float len=length(delta);
    vec3 axis=len>.0001?delta/len:vec3(0,1,0);
    float align=dot(ray,axis);
    float along=clamp((dot(axis,toStart)-align*dot(ray,toStart))/max(.00001,1.0-align*align),0.0,len);
    vec3 center=inlet.xyz+along*axis;
    float t=dot(center-origin,ray),width=inlet.w;
    vec3 fromAxis=origin+t*ray-center;
    float beamPixel=max(.0001,(LocalToClip*vec4(center,1)).w/Pixels);
    float rough=sqrt(width*width+.48*beamPixel*beamPixel);
    float r2=dot(fromAxis,fromAxis)/(rough*rough);
    if(r2>=11.4) discard;
    // Use a finite depth even down the axis of a filament. Nodes have spherical falloff.
    float stretch=material.w<.5 ? min(1.0 + .5*len/rough, inversesqrt(max(.31,1.0-align*align))) : 1.0;
    float depthScale=rough*stretch;
    float support=sqrt(11.4-r2);
    float nearSection=max(-support,(max(0.0,domain.x)-t)/depthScale);
    float farSection=min(support,(limit-t)/depthScale);
    if(farSection<=nearSection) discard;
    float column=(gaussianPrimitive(farSection)-gaussianPrimitive(nearSection))
                 / max(.0001,2.0*gaussianPrimitive(support));
    float dist=outlet.w+along;
    float x=(GenesisState.z-dist)/1.95;
    float front=exp(-x*x);
    float drift=chaosPhase(GenesisState.x,.46)+GenesisState.y;
    float variation=noise(center*1.58+fromAxis*1.89+GenesisState.y);
    float flux=0.0, veil=exp(-(.28+.48*variation)*r2)*(.28+.88*variation);
    if(material.w<.5) {
        vec3 normal=normalize(cross(axis,abs(axis.z)>.87?vec3(0,1,0):vec3(0,0,1)));
        vec3 across=cross(axis,normal);
        float twist=dist*1.7-drift;
        vec3 offset=width*.81*(normal*sin(twist)+across*cos(twist));
        offset-=ray*dot(ray,offset);
        float core=.21*width,p2=core*core+.36*beamPixel*beamPixel;
        float a=exp(-dot(fromAxis-offset,fromAxis-offset)/p2);
        vec3 other=fromAxis+.68*offset;
        float b=exp(-dot(other,other)/(.68*p2));
        float clump=.60+.40*cos(dist*3.17-drift+.52*sin(dist*.73+GenesisState.y));
        flux=((.31+.71*clump)*a+.37*b)*core*inversesqrt(p2)+(.15+.35*variation)*veil;
        if(FineStreams!=0) {
            float sheathPhase=.65*(dist*1.7-GenesisState.y)-chaosPhase(GenesisState.x,.46*.65)+.87;
            vec3 sheath=width*(1.25*normal*cos(sheathPhase)+1.54*across*sin(sheathPhase));
            sheath-=ray*dot(sheath,ray);
            vec3 fine=fromAxis-sheath;
            flux+=.32*exp(-dot(fine,fine)/(.67*p2))*core*inversesqrt(p2)*(.52+.48*clump);
        }
    } else {
        flux=(.58+1.04*variation)*exp(-4.2*r2)+(.22+.39*variation)*veil;
    }
    vec3 tint=mix(vec3(.25,.46,.77),vec3(.78,.53,.47),.76*material.y);
    tint=mix(tint,vec3(.59,.75,1.0),material.z*.84);
    vec3 light=flux*(tint*.56 + front*vec3(1.0,.78,.53)*1.72);
    float mass=material.x*GenesisState.w*width/rough * column*sqrt(stretch);
    gl_FragDepth=pocketDepth(LocalToClip,origin+ray*(t+depthScale*nearSection));
    fragColor=vec4(light*mass,clamp(mass*(.24*flux+.06*veil),0.0,.89));
}
