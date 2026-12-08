#version 150

#moj_import <gt_shanhai:chaos_color.glsl>
#moj_import <gt_shanhai:chaos_pocket_ray.glsl>

uniform int CompatibilityDepth;
uniform vec4 CopyRect;
uniform sampler2D SceneDepth;

uniform sampler2D Atlas;
uniform int Field;
uniform int LinearTarget;
uniform int DebugView;
uniform float Daylight;
in vec2 uv;
in vec2 maskUV;
in vec3 normal;
in vec3 tangent;
in vec3 local;
in float signal;
flat in float phase;
flat in float energyCore;
in vec3 towardEye;
out vec4 fragColor;

vec3 shadedCoat(vec3 coat, vec3 n) {
    vec3 light = normalize(vec3(-.37,.84,.39));
    float diffuse = max(dot(n,light),0.);
    float fill = max(dot(n,normalize(vec3(.69,.33,-.64))),0.);
    vec3 halfAngle = normalize(light + normalize(towardEye));
    float brushing = pow(abs(dot(normalize(tangent),halfAngle)),8.);
    float highlight = pow(max(dot(n,halfAngle),0.),14.);
    vec3 metal = coat*(.69 + .49*diffuse + .22*fill)
               + vec3(.046,.051,.058) + (.025+.12*brushing)*highlight;
    return metal * Daylight;
}

void main() {
    if (CompatibilityDepth != 0 && pocketDepthHole(SceneDepth, gl_FragCoord.xy, CopyRect, gl_FragCoord.z)) discard;
    vec3 n = normalize(normal);
    if (Field == 1) {
        vec3 radiance;
        if (energyCore > .5) {
            vec3 p = normalize(local);
            float band = pow(.5 + .5 * cos(28.0*p.y + 7.0*p.x*p.z - 6.283185*phase), 6.0);
            float cells = .5 + .5 * cos(dot(p, vec3(24.0,17.0,21.0)));
            vec3 platinum = mix(chaosLinear(vec3(1.0,.72,.36)), chaosLinear(vec3(1.0,.97,.89)), .32 + .68 * band);
            radiance = platinum * (1.03 + .44*band) * signal * (.38 + .48*band + .09*cells);
        } else {
            vec4 mask = texture(Atlas,maskUV);
            float wave = .79 + .21*cos(6.283185*(local.x*1.6 + local.z*.31 - phase));
            float power = mask.a * signal * wave;
            if (power < .01) discard;
            // The block atlas stores sRGB RGB and linear coverage.
            radiance = chaosLinear(mask.rgb) * (1.3 * .85 * power);
        }
        vec3 contribution = radiance;
        if (LinearTarget == 0) {
            // Estimate the local opaque coat under this offset surface. The direct blend
            // adds only the display difference produced by the HDR exposure curve.
            vec3 coat = clamp(shadedCoat(texture(Atlas,uv).rgb, n), 0.0, 1.0);
            vec3 base = chaosLinear(coat);
            vec3 headroom = 1.0 - base;
            vec3 exposed = base + headroom * (1.0 - exp(-radiance / max(vec3(.19), headroom)));
            contribution = max(chaosDisplay(exposed) - coat, vec3(0.0));
        }
        // Coverage is already in the radiance. The additive pass preserves destination alpha.
        fragColor = vec4(contribution, 1.0);
    } else {
        vec3 coat = texture(Atlas,uv).rgb;
        if (DebugView == 2) fragColor = vec4(coat,1.);
        else if (DebugView == 3) fragColor = vec4(n*.5+.5,1.);
        else if (DebugView == 4) {
            float nearWeight = 1.0 / (1.0 + length(towardEye)*.022);
            fragColor = vec4(vec3(nearWeight),1.);
        } else if (DebugView == 5) fragColor = vec4(.74,.85,.94,1.);
        else fragColor = vec4(shadedCoat(coat, n),1.);
    }
}
