#version 150
#moj_import <fog.glsl>
#moj_import <gt_shanhai:stellar_material.glsl>
#moj_import <gt_shanhai:stellar_animation.glsl>
#moj_import <gt_shanhai:stellar_radiance.glsl>
#moj_import <gt_shanhai:stellar_irradiance.glsl>

uniform sampler2D Sampler0, MaterialSprites;
uniform float FogStart, FogEnd;
uniform vec4 FogColor;
uniform vec4 MaterialMotion, MaterialOptions, MaterialSignal;
uniform vec3 MaterialTimeline;

in vec2 materialPoint;
in float vertexDistance;
in vec3 localPosition;
in vec3 localView;
flat in vec4 material;
flat in vec4 optic;
flat in vec2 animationRing;
out vec4 fragColor;

void main() {
    vec3 normal = normalize(cross(dFdx(localPosition), dFdy(localPosition)));
    int role = int(material.x), face = int(material.y);
    float light = face == 3 ? 1.18 : face == 2 ? .62 : face == 0 || face == 5 ? 1.04 : .81;
    vec2 dx = dFdx(materialPoint), dy = dFdy(materialPoint);
    vec2 width = abs(dx) + abs(dy);
    float footprint = max(width.x, width.y);
    vec2 uv = fract(materialPoint);
    ivec2 pixel = stellarPixel(uv);
    float quality = MaterialOptions.z;
    float grade = quality > 2.5 ? floor(material.z) + stellarReveal(pixel, fract(material.z))
            : quality > .5 ? round(material.z) : MaterialTimeline.y;
    int tier = int(grade);
    vec3 metal = stellarDistanceColor(grade, role);
    float fine = 1.0 - smoothstep(.38, 1.04, footprint);
    if (fine > .001) {
        int row = tier - 1;
        vec3 base = stellarTile(Sampler0, MaterialSprites, ivec2(2 * role, row), uv, dx, dy).rgb;
        metal = mix(metal, base, fine);
    }
    if (optic.w > .5 && face == 3) {
        // Short pixel stencil for inspection bay identification, faded before it aliases.
        if (pixel.y == 10 && pixel.x >= 5 && pixel.x <= 11) {
            float code = float((int(optic.x) >> (pixel.x - 5)) & 1);
            metal = mix(metal, vec3(.57, .65, .58), code * .32 * (1.0 - smoothstep(.028, .067, footprint)));
        }
    }
    vec4 mask = vec4(0.0);
    if (quality > .5 && MaterialOptions.x > .001 && role >= 3 && fine > .001) {
        mask = stellarTile(Sampler0, MaterialSprites, ivec2(role * 2, tier + 3), uv, dx, dy);
    }
    vec4 options = MaterialOptions;
    options.y = max(options.y, optic.y);
    vec4 motion = MaterialMotion;
    motion.z = min(motion.z, .2 + .8 * material.w);
    vec3 energy = mix(stellarEnergy(grade), vec3(.92, .32, .15), options.y);
    float signal = 0.0;
    if (mask.a > .001) {
        signal = grade < 1.5 ? stellarSampleSignal(role, grade, pixel, mask.a, 0.0, animationRing, motion,
                options, MaterialSignal) : stellarNetwork(role, grade, pixel, mask, 0.0, animationRing, motion,
                options, MaterialSignal);
        signal = fine * MaterialOptions.x * signal + mask.a * optic.z * .27;
    }
    vec3 color = mix(metal * light, energy, min(.72, signal));
    color = stellarReceiver(color, localPosition, normal, localView, material.w);
    vec3 fog = StellarLinear > .5 ? stellarDecode(FogColor.rgb) : FogColor.rgb;
    fragColor = linear_fog(vec4(color, 1.0), vertexDistance, FogStart, FogEnd, vec4(fog, FogColor.a));
}
