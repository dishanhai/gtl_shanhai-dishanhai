// Soft stellar profiles, coloured by temperature. Three independent depth
// layers drift in opposite directions. There are no paper or ink passes here.
vec3 photoStars(vec2 p,float pitch,float mag,float seed) {
    vec2 g=p/pitch;
    vec2 i=floor(g), d=fract(g);
    float code=hash(i+seed);
    vec2 q=(d-.18-.64*vec2(hash(i-seed),hash(i+seed*12.)))*pitch;
    float heat=hash(i+3.14*seed);
    vec3 temp=mix(vec3(1.,.603,.338),vec3(.988,.94,.897),smoothstep(.05,.33,heat));
    temp=mix(temp,vec3(.37,.603,1.),smoothstep(.34,.94,heat));
    float flicker=.87+.13*sin(t*(.74+code)+heat*59.);
    float amplitude=(.24+code*code*(.32+code*code*1.42))*mag*flicker;
    float width=.25+.32*mag+.32*code*code;
    float focus=width*width+.235*px*px;
    float dist=dot(q,q);
    float core=exp(-dist/focus)*width*width/focus;
    float halo=exp(-dist/(focus*10.))*.085+exp(-dist/(focus*72.))*.016;
    return temp*amplitude*(core+halo*smoothstep(.56,1.17,amplitude));
}

vec3 deepStars(vec2 p) {
    vec2 aim=vec2(-1.,.36);
    vec3 sky=vec3(.005,.009,.024);
    sky+=photoStars(p-t*.21*aim,12.5,.56,5.78);
    sky+=photoStars(p-t*.89*aim,31.,.93,71.42);
    sky+=photoStars(p-t*2.14*aim,88.,1.43,15.32);
    return sky;
}

vec3 diffraction(vec2 q,vec3 tint,float power) {
    float r=length(q);
    vec2 crosshair=abs(rot(-.13)*q);
    float streak=exp(-min(crosshair.x,crosshair.y)*1.32-r*.065)*.47;
    float halo=exp(-r*.047)*.12+exp(-r*.207)*.62;
    return tint*(halo+streak+1.94*exp(-r*r*.285))*power;
}

vec3 parallax(vec2 p){
    vec2 q=p-vec2(w*.5,500.);
    float d=length(q);
    float x=q.x+.14*q.y;
    float lane=q.y+.42*q.x+65.*sin(.006*x+.15*sin(t*.12));
    vec2 uv=vec2(x*.003+.0021*t,lane*.006);
    float dust=rough(uv)+.43*rough(uv*3.27+43.);
    float shelf=1.-smoothstep(18.,302.,abs(lane+dust*101.));
    float rift=smoothstep(7.,121.,abs(lane+dust*157.-21.));
    float glow=shelf*rift*sat(.6+.55*dust);
    vec3 c=deepStars(p);
    vec3 haze=mix(vec3(.242,.142,.159),vec3(.106,.17,.323),sat(.53+dust*.27+x*.0014));
    c+=haze*glow*(.38+sat(d*.0013));
    c+=photoStars(p+vec2(.11*t,32.),5.6,.74,62.)*glow;
    // Forward motion is most visible close to the edges of the field.
    vec2 nearField=q*(1.+.023*sin(.19*t))+vec2(1.73*t,.46*t);
    c+=photoStars(nearField,131.,1.82,23.)*smoothstep(143.,420.,d);
    vec2 drift=vec2(11.*sin(.17*t),7.*cos(.18*t));
    c+=diffraction(p-vec2(.212*w,348.)-drift,vec3(.58,.758,1.),1.24);
    c+=diffraction(p-vec2(.679*w,604.)+.64*drift,vec3(.98,.712,.417),.75);
    c+=diffraction(p-vec2(.297*w,733.)-.71*drift,vec3(.77,.829,1.),.55);
    c+=diffraction(p-vec2(.791*w,229.)+drift,vec3(.934,.898,1.),1.);
    return c;
}
