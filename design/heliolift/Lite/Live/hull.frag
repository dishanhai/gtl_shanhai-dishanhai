#version 300 es
precision highp float;
precision highp int;
uniform sampler2D panels;
uniform mat3 view;
uniform vec3 tint;
uniform float time, ball, belt, grid, rails, lit;
in vec2 uv;
in vec3 pos;
flat in vec3 normal;
flat in vec2 tile;
flat in int family;
flat in float shade;
out vec4 light;

// Clamp each mip independently inside its own tile. The closest view retains the
// hand-pixelled edges; in the distance the 1 x 1 mip never includes a neighbour.
vec3 atLevel(float level) {
    float margin=.5*exp2(level)/16.;
    vec2 p=(tile+clamp(uv,margin,1.-margin))*16./vec2(textureSize(panels,0));
    return textureLod(panels,p,level).rgb;
}
vec3 material(){
    vec2 d=max(abs(dFdx(uv)),abs(dFdy(uv)))*16.;
    float lod=clamp(log2(max(.001,max(d.x,d.y)))-.26,0.,4.);
    if(lod==0.) return texelFetch(panels,ivec2(tile*16.+clamp(uv*16.,0.,15.999)),0).rgb;
    return mix(atLevel(floor(lod)),atLevel(ceil(lod)),fract(lod));
}

void main(){
    vec3 base=material();
    vec3 albedo=base*base;
    float r=max(length(pos),.001);
    vec3 rad=pos/r, vp=view*rad, n=view*normal;
    vec3 key=normalize(vec3(-.52,.78,.28));
    float diffuse=max(0.,dot(n,key));
    float fall=smoothstep(-.95,.9,dot(vp,key));
    float rim=pow(clamp(1.-abs(vp.z),0.,1.),2.3);
    float reflected=max(0.,dot(-rad,normal));
    float highlight=pow(max(0.,dot(n,normalize(key+vec3(0,0,1)))),12.);
    vec3 paint=albedo*(.33+.7*max(0.,n.z)+.26*diffuse)*shade;
    vec3 hull=albedo*(.10+.9*diffuse+.24*fall+.29*max(0.,n.z))*shade;
    hull+=base*tint*(.032+.44*reflected*reflected)*shade;
    hull+=albedo*vec3(.28,.074,.068)*max(0.,dot(n,vec3(.2,-.84,-.08)));
    hull+=base*(.16+.22*base.b)*highlight;
    float clock=time*.3490658504;
    float travel=dot(pos,vec3(.041,-.059,.062));
    if(family>=11 && family<=17){
        vec3 lamp=mix(tint,vec3(1.),.12);
        float wave=.5+.5*sin(travel-3.*clock);
        float front=pow(wave,5.);
        hull=albedo*(.26+.31*fall+.27*diffuse)*vec3(.73,.82,1.);
        hull+=tint*(.16*rim+grid*(.009*wave+.021*front+.18*rim*rim));
        if(family>=14){
            float node=family==17 ? 1.65:1.;
            float energy=.53+.44*fall+2.8*rim+.32*wave+1.24*front;
            hull=mix(albedo*(.44+.21*fall),albedo*lamp*node*1.82*energy,grid);
        }
    }
    if(family==6 || family==7 || family==10){
        float theta=atan(pos.z+.0001,pos.x);
        float along=abs(pos.y)<5. ? theta:atan(pos.y,length(pos.xz)+.0001);
        float lead=.5+.5*cos(8.*along-7.*clock);
        float pulse=pow(lead,12.);
        if(family==10){
            hull+=albedo*vec3(1.6,2.,3.6)*(.55+rails*(.33+.68*pulse));
        } else {
            float red=albedo.r*max(.03,1.-1.32*base.b);
            hull+=red*vec3(2.9,.027,.09)*(.17+rails*(.57+1.94*pulse))*(family==7?1.:.72);
            hull+=albedo*vec3(.48,.17,.2)*pulse*rails;
        }
    }
    if(family==9) hull+=albedo*vec3(5.,2.76,1.9);
    // Store square-root HDR in a filterable RGBA8 target (also works without
    // EXT_color_buffer_float). Alpha is solid coverage, never beam intensity.
    light=vec4(sqrt(max(mix(paint,hull,lit),vec3(0.))/12.),1.);
}
