// Fixed artistic object directions in the same celestial frame as the HYG sky.
// Their angular radii are deliberately enlarged for the terminal, not physical measurements.
const vec4 SKY_QUASAR = vec4(-.40540284,.91390858,-.02048529,.115);
const vec4 SKY_HOLE = vec4(.14594229,.96740486,-.20695091,.130);
const vec4 SKY_PULSAR = vec4(.12994641,.88051448,-.45585982,.102);
const vec4 SKY_SUPERNOVA = vec4(-.37413948,.83117337,-.41130339,.124);
const vec4 SKY_LENS = vec4(.20199461,.97936864,-.00593710,.108);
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
    if (dot(ray,SKY_HOLE.xyz) > .998) {
        transmission *= 1.0-skyOccultation(skyPlane(ray,SKY_HOLE),SKY_HOLE_SHADOW);
    }
    if (dot(ray,SKY_PULSAR.xyz) > .998) {
        transmission *= 1.0-skyOccultation(skyPlane(ray,SKY_PULSAR),SKY_PULSAR_SURFACE);
    }
    return transmission;
}
