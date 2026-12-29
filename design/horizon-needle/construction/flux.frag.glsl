#version 300 es
precision highp float;
precision highp int;
uniform highp sampler2D tDepth, tGuide;
uniform vec2 uResolution;
uniform vec3 uLens;
uniform bool uDither;
in vec2 local;
in vec3 tint;
in float footprint;
flat in int style;
out vec4 outLight;

void main(){
    // Depth is sampled from the supersampled opaque scene. Light never writes depth.
    float z=texture(tDepth,gl_FragCoord.xy/uResolution).r;
    if (gl_FragCoord.z>z+.000025) discard;
    vec3 light;
    if(style==0){
        float q=local.x*local.x;
        float core=exp2(-2.48*q);
        light=tint*(core+.13*exp2(-.26*q));
        light+=vec3(.16,.19,.22)*tint.b*core*core;
    } else if(style==1){
        float core=exp2(-5.6*local.x*local.x-10.*local.y*local.y);
        light=tint*core;
    } else {
        vec2 v=abs(local);
        float r=length(v);
        float d=max(.0028,.55/footprint);
        float line=exp2(-v.y*v.y/(d*d)-6.*v.x);
        float crossbeam=exp2(-v.x*v.x/(d*d)-10.*v.y);
        float ray=exp2(-abs(v.x-v.y)*.79/d-12.*r);
        float core=exp2(-r*r*1560.);
        float halo=.19*exp2(-r*r*96.)+.025*exp2(-r*r*12.);
        float spikes=.36*line+.26*crossbeam+.17*ray;
        light=tint*(halo+spikes)+vec3(.96,.99,1.)*tint.b*core;
        if(style==3) light+=vec3(.08,.24,.75)*tint.b*exp2(-v.y*118.-v.x*3.);
        light*=1.-smoothstep(.7,1.,r);
        float aperture=length(gl_FragCoord.xy-uLens.xy)/uLens.z;
        float shadow=texture(tGuide,gl_FragCoord.xy/uResolution).a;
        light*=mix(1.,smoothstep(.67,.95,aperture),shadow);
    }
    if(uDither){
        float rnd=fract(52.982*fract(dot(gl_FragCoord.xy,vec2(.06711056,.00583715))));
        light+=vec3((rnd-.5)/255.);
    }
    outLight=vec4(light,0.);
}
