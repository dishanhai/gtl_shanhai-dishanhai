#version 150
#moj_import <gt_shanhai:chaos_sky_objects.glsl>
in vec3 Position;
in vec2 UV0;
uniform vec4 SkyCamera;
uniform vec2 SkyOptics;
uniform float PointScale;
uniform float SkyLight;
out vec3 Color;
out float Flux;
out float Bright;
out float Support;

void main() {
    vec3 center = vec3(SkyCamera.xy * SkyCamera.z, SkyCamera.w);
    vec3 east = vec3(-SkyCamera.y, SkyCamera.x, 0.0);
    vec3 north = cross(center, east);
    float z = dot(Position, center);
    vec2 t = SkyOptics.x * vec2(SkyOptics.y, 1.0);
    gl_Position = z > 0.0 ? vec4(-dot(Position,east)/t.x, dot(Position,north)/t.y, 0.0, z)
                          : vec4(2.0, 2.0, 2.0, 1.0);
    float m = UV0.x, bv = UV0.y;
    Bright = 1.0 - smoothstep(-.45, 2.65, m);
    float sizeBand = 1.0 - smoothstep(2.0, 6.9, m);
    Support = (2.42 + 1.75*sizeBand + 9.50*Bright);
    gl_PointSize = 2.0*Support*PointScale;
    // Photographic magnitude compressed for display; no synthetic stars or time-varying flux.
    Flux = SkyLight*min(1.40, .76*exp2(-.62*(m-4.0)));
    // A mild photographic lift makes measured dim groups on the plane easier to read. Bright optical wings do not change.
    float galLat = dot(Position, vec3(-.86766615,-.19807637,.45598378));
    Flux *= 1.0 + .11*exp2(-95.0*galLat*galLat)*smoothstep(4.7,7.25,m);
    Flux *= skyCatalogTransmission(Position);
    vec3 cold = vec3(.62,.78,1.0);
    vec3 paper = vec3(.92,.95,1.0);
    vec3 amber = vec3(1.0,.68,.43);
    Color = bv < -32.0 ? paper : mix(mix(cold,paper,smoothstep(-.30,.58,bv)),
                                      amber,smoothstep(.53,1.75,bv));
}
