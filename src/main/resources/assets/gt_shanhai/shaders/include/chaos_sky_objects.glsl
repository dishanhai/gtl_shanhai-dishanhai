// Fixed artistic object directions in the same celestial frame as the HYG sky.
// Their angular radii are deliberately enlarged for the terminal, not physical measurements.
const vec4 SKY_QUASAR = vec4(-.40540284,.91390858,-.02048529,.115);
const vec4 SKY_HOLE = vec4(.14594229,.96740486,-.20695091,.130);
const vec4 SKY_PULSAR = vec4(.12994641,.88051448,-.45585982,.102);
const vec4 SKY_SUPERNOVA = vec4(-.37413948,.83117337,-.41130339,.124);
const vec4 SKY_LENS = vec4(.20199461,.97936864,-.00593710,.108);
uniform float SkySeeded;
uniform vec4 SkyHolePose;
uniform vec4 SkyPulsarPose;
// One opacity per large object. The catalog and the gas must receive the same weights.
uniform vec4 SkyWeights;

vec4 skyHole() { return SkySeeded > .5 ? SkyHolePose : SKY_HOLE; }
vec4 skyPulsar() { return SkySeeded > .5 ? SkyPulsarPose : SKY_PULSAR; }
vec4 skyWeights() { return SkySeeded > .5 ? SkyWeights : vec4(1.0); }

const float SKY_HOLE_SHADOW = .366;
const float SKY_PULSAR_SURFACE = .303;

// Only evaluated inside a small cone pointing toward the object.
vec3 skyEast(vec3 target) { return normalize(vec3(target.y,-target.x,0.0)); }

vec2 skyPlane(vec3 ray, vec4 target) {
    vec3 east = skyEast(target.xyz);
    return vec2(dot(ray,east),dot(ray,cross(east,target.xyz))) / (target.w*dot(ray,target.xyz));
}

vec3 skyDirection(vec2 p, vec4 target) {
    vec3 east = skyEast(target.xyz);
    return normalize(target.xyz + target.w*(p.x*east+p.y*cross(east,target.xyz)));
}

float skyOccultation(vec2 p, float radius) {
    return 1.0 - smoothstep(.96*radius,1.07*radius,length(p));
}

float skyCatalogTransmission(vec3 ray) {
    float transmission = 1.0;
    vec4 weights = skyWeights();
    vec4 hole = skyHole();
    vec4 pulsar = skyPulsar();
    if (weights.y > 0.0 && dot(ray,hole.xyz) > .998) {
        transmission *= 1.0-weights.y*skyOccultation(skyPlane(ray,hole),SKY_HOLE_SHADOW);
    }
    if (weights.z > 0.0 && dot(ray,pulsar.xyz) > .998) {
        transmission *= 1.0-weights.z*skyOccultation(skyPlane(ray,pulsar),SKY_PULSAR_SURFACE);
    }
    return transmission;
}
