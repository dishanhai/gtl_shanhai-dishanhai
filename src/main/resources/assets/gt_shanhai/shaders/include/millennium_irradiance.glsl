// One column per visible light. Positions are relative to the camera, in block units.
uniform int LightCount;
uniform mat4 ClipToWorld, LightCenters, LightTracks, LightAxes;
uniform vec4 LightFog; // fog start, end, shape, daylight

// Use the neighbour nearer in depth on each axis. Do not form a normal across a silhouette.
float slopeAt(ivec2 pixel, ivec2 axis, ivec2 limit, float z) {
    ivec2 lo = pixel-axis, hi = pixel+axis;
    float a = any(lessThan(lo,ivec2(0))) ? 1. : z-texelFetch(SceneDepth,lo,0).r;
    float b = any(greaterThan(hi,limit)) ? 1. : texelFetch(SceneDepth,hi,0).r-z;
    return abs(a) < abs(b) ? a : b;
}

// The same 64³ volume as the mirrors. Only trace contact shadows close to the observer.
// Ease out before the moving edge of the probe; unknown cells must not turn into walls.
float visibility(vec3 origin, vec3 toward, float distanceToLight, float weight) {
    if (weight <= 0.) return 1.;
    // Fixed, independent reads let the GPU issue the eight texture requests together.
    // weight > 0 guarantees at least eight cells before the probe boundary.
    float shadow = 0.;
    for (int i=0; i<8; i++) {
        float travel = .92*float(i+1);
        ivec3 c = ivec3(origin+toward*travel);
        float solid = volumeCell(c.x + 64*c.y + 4096*c.z).a;
        if (travel < distanceToLight && solid > 0.)
            shadow = max(shadow,.93-.46*smoothstep(4.,8.,travel));
    }
    return 1.-weight*shadow;
}

vec3 incidentLight(int i, vec3 pos, vec3 n, vec3 origin, float weight) {
    vec4 center = LightCenters[i], track = LightTracks[i], axis = LightAxes[i];
    vec3 local = pos-center.xyz;
    float r2 = dot(local,local);
    if (r2 >= 208.*208. || r2 < .01) return vec3(0.);
    float r = sqrt(r2);
    vec3 ray = -local/r;
    vec3 light = vec3(0.);
    float incidence = dot(n,ray);
    if (incidence > 0.) {
        // The open half of the outer shell admits direct light; the panels still scatter some.
        float open = smoothstep(-.22,.22,-dot(ray,axis.xyz));
        float through = 1.-.64*(1.-open)*smoothstep(116.,122.,r);
        float power = .39*through*(1.-smoothstep(130.,208.,r))/(1.+r2*.000048);
        vec3 hue = stellarHue(center.w,axis.w);
        if (track.w > 0.) hue = mix(hue,stellarHue(center.w+1.,axis.w),track.w);
        light = mix(hue,vec3(1.),.16)*power*incidence*visibility(origin,ray,r,weight);
    }
    // The four diagonal relays carry two coils each. Their 15-block lobes
    // never overlap, so fold into one octant instead of tracing eight lights.
    if (center.w >= 5. && abs(abs(local.y)-15.5) < 15.) {
        vec2 quadrant = step(vec2(0.),local.xz)*2.-1.;
        vec2 delta = quadrant*(154.*.70710678)-local.xz;
        float height = sign(local.y)*15.5;
        vec3 toCoil = vec3(delta.x,height-local.y,delta.y);
        float d2 = dot(toCoil,toCoil);
        float facing = dot(n,toCoil);
        if (d2 < 225. && facing > 0.) {
            // 15 fixture cycles in 1800 ticks match the 120-tick guide sweep.
            float az = atan(dot(quadrant,vec2(track.y,-track.x)),dot(quadrant,track.xy));
            float pulse = track.z < 0. ? .45 : .5+.5*cos(track.z-az-.33*abs(height));
            float d = sqrt(max(.01,d2));
            float power = (.45+.32*pulse)*(1.-smoothstep(7.,15.,d))/(1.+.029*d2);
            light += relayLight(pulse)*power*(facing/d)*visibility(origin,toCoil/d,d,weight);
        }
    }
    // Closest point on the stationary blue guide. The ramp and crest use the
    // controller's local +X and clockwise winding, independent of camera yaw.
    if (center.w >= 5. && abs(local.y+5.5) < 32.) {
        float radial = length(local.xz);
        if (abs(radial-guideRadius) < 26.) {
            vec2 dir = local.xz/radial;
            float angle = atan(dot(dir,vec2(track.y,-track.x)),dot(dir,track.xy));
            vec3 toPipe = vec3(dir.x*guideRadius,guideHeight(angle),dir.y*guideRadius)-local;
            // A wall cutting across the tube sees a length of it, even where the
            // closest point is exactly tangent to the wall. Sample the exposed side.
            vec2 tangent = vec2(dir.y,-dir.x);
            toPipe.xz += tangent*dot(n.xz,tangent)*3.;
            float d2 = dot(toPipe,toPipe);
            float facing = dot(n,toPipe);
            if (d2 < 26.*26. && facing > 0.) {
                float d = sqrt(max(.01,d2));
                float crest = track.z < 0. ? .36 : conduitPower(angle,track.z);
                float spill = (1.-smoothstep(12.,26.,d))/(1.+d2*.021);
                light += guideLight(crest)*spill*(facing/d)*visibility(origin,toPipe/d,d,weight);
            }
        }
    }
    return light;
}

vec3 receiverLight(float z, vec2 px, vec2 slope, float coverage) {
    vec4 h = ClipToWorld*vec4(uv*2.-1.,z*2.-1.,1.);
    if (h.w <= .00001) return vec3(0.);
    vec3 pos = h.xyz/h.w;
    float distanceToEye = LightFog.z > .5 ? max(length(pos.xz),abs(pos.y)) : length(pos);
    float air = LightFog.y > LightFog.x ? 1.-smoothstep(LightFog.x,LightFog.y,distanceToEye) : 1.;
    // Fogged opaque surfaces still own depth. Their stored coverage is at least air,
    // unlike a transparent shield with terrain behind it. Allow for the half-float target.
    if (air <= 0. || (coverage > 0. && coverage >= air-.01)) return vec3(0.);

    ivec2 pixel = ivec2(gl_FragCoord.xy), limit = textureSize(Radiance,0)-1;
    // Flat surfaces can reuse the fragment quad. Only silhouettes need adjacent depth reads.
    float threshold = .015*(1.-z);
    float dx = abs(slope.x) < threshold ? slope.x : slopeAt(pixel,ivec2(1,0),limit,z);
    float dy = abs(slope.y) < threshold ? slope.y : slopeAt(pixel,ivec2(0,1),limit,z);
    if (max(abs(dx),abs(dy)) > .12*(1.-z)) return vec3(0.);
    // Differentiate the homogeneous projection. The common positive scale cancels.
    vec4 x = ClipToWorld[0]*px.x+ClipToWorld[2]*dx;
    vec4 y = ClipToWorld[1]*px.y+ClipToWorld[2]*dy;
    vec3 n = normalize(cross(x.xyz-pos*x.w,y.xyz-pos*y.w));
    vec3 origin = pos+ProbeBasis[3].xyz+n*.09;
    vec3 edge = abs(origin-32.);
    float weight = ProbeSky.w < 1.5 ? 0. : 1.-smoothstep(17.,24.,max(edge.x,max(edge.y,edge.z)));
    vec3 sum = vec3(0.);
    for (int i=0; i<LightCount; i++) sum += incidentLight(i,pos,n,origin,weight);
    // Bounded highlights on overlapping installations. Keep the destination's alpha and detail.
    sum *= air*mix(1.24,.32,LightFog.w);
    return sum/(1.+1.18*sum);
}
