// ASTERIA terminal study. All geometry and tiles come from the shipped face tables.
(() => {
    'use strict';
    const names = ['equator', 'oblique', 'capture', 'asteroid', 'equator_glass', 'bridge', 'windows'];
    const normals = [[0,0,1],[1,0,0],[0,0,-1],[-1,0,0],[0,1,0],[0,-1,0]];
    const polar = [-.70062927, .5, -.50903696];
    const emitters = new Set([2, 10, 15, 18, 30]);
    const sockets = [[89,19,-104],[93,96,-33],[42,118,57],[-33,70,114],
                     [-89,-19,104],[-93,-96,33],[-42,-118,-57],[33,-70,-114]];
    const seams = [[-7,5,32],[19,3,15],[-6,10,-3],[-24,-9,4],[1,11,-12],[15,-11,2],
                   [-2,16,-13],[10,-15,1],[-7,26,-8],[1,21,-20],[0,0,0]];
    const presets = {
        all:      {yaw: 18, pitch: 25, parts: [0,1,2,5,3,4,6]},
        ore:      {yaw: 18, pitch: 25, parts: [3]},
        equator:  {yaw: 18, pitch: 42, parts: [0,2,4]},
        oblique:  {yaw: -92, pitch: 42, parts: [1]},
        bridge:   {yaw: 21, pitch: 14, parts: [5,6]}
    };

    const radians = Math.PI / 180;
    const {sin, cos, min, max, abs, sqrt} = Math;
    const clamp = (v, lo=0, hi=1) => max(lo, min(hi, v));
    function smooth(a,b,t) {
        const u = clamp((t-a)/(b-a));
        return u*u*(3-2*u);
    }
    const dot = (a,b) => a[0]*b[0]+a[1]*b[1]+a[2]*b[2];
    function rotation([x,y,z], angle) {
        const s = sin(angle), c = cos(angle), t = 1-c;
        return new Float32Array([
            c+x*x*t, y*x*t+z*s, z*x*t-y*s, 0,
            x*y*t-z*s, c+y*y*t, z*y*t+x*s, 0,
            x*z*t+y*s, y*z*t-x*s, c+z*z*t, 0, 0,0,0,1
        ]);
    }
    const identity = rotation([0,1,0], 0);
    function transform(m, [x,y,z]) {
        return [m[0]*x+m[4]*y+m[8]*z+m[12], m[1]*x+m[5]*y+m[9]*z+m[13], m[2]*x+m[6]*y+m[10]*z+m[14]];
    }

    function camera(focus, yaw, pitch, zoom, aspect) {
        const x = yaw*radians, y = pitch*radians;
        const right = [cos(x),0,-sin(x)], up = [-sin(x)*sin(y),cos(y),-cos(x)*sin(y)];
        const back = [sin(x)*cos(y),sin(y),cos(x)*cos(y)];
        const target = focus === 'bridge' ? [0,-4,141] : [0,0,0];
        const view = new Float32Array([
            right[0],up[0],back[0],0, right[1],up[1],back[1],0, right[2],up[2],back[2],0,
            -dot(right,target), -dot(up,target), -500-dot(back,target), 1
        ]);
        // Project each inclined annulus onto the camera axes. Fit tall and narrow panels too.
        function extent(v) {
            const q = clamp(abs(dot(polar,v)));
            const outer = 172*sqrt(1-q*q) + 12*q;
            const main = 129*sqrt(max(0,1-v[1]*v[1])) + 23*abs(v[1]);
            const bridge = 23*abs(v[0])+13*abs(v[1])+10*abs(v[2]);
            switch (focus) {
                case 'bridge': return max(bridge,16);
                case 'ore': return 36;
                case 'equator': return max(main,75);
                case 'oblique': return max(outer,80);
                default: return max(main,outer,abs(dot(v,[0,-4,141]))+bridge);
            }
        }
        const half = max(extent(up), extent(right)/aspect)/(.89*zoom);
        const projection = new Float32Array([
            1/(aspect*half),0,0,0, 0,1/half,0,0, 0,0,-.002,0, 0,0,-1,1
        ]);
        return {view, projection, back, half};
    }

    function bytes(file) {
        const source = window.ASSET[file];
        if (!source) throw new Error('Missing ASTERIA asset ' + file);
        if (Uint8Array.fromBase64) return Uint8Array.fromBase64(source);
        const s = atob(source), data = new Uint8Array(s.length);
        for (let i=0; i<s.length; i++) data[i] = s.charCodeAt(i);
        return data;
    }
    async function table(name) {
        const stream = new Blob([bytes(name+'.bin.gz')]).stream().pipeThrough(new DecompressionStream('gzip'));
        const raw = new DataView(await new Response(stream).arrayBuffer());
        const body = name === 'depletion', count = raw.getUint32(4);
        if (raw.getUint32(0) !== (body ? 0x41534431 : 0x41535231) ||
            !count || count > (body ? 96**3 : 512000) || raw.byteLength !== 8+count*(body ? 6 : 16))
            throw new Error('Invalid ASTERIA table ' + name);
        return raw;
    }

    // The same grid traversal and vein priority as AsteriaBody.first and AsteriaBeams.aim.
    function targeting(raw) {
        const grid = new Uint32Array(96**3);
        const address = ([x,y,z]) => ((x+48)*96+y+48)*96+z+48;
        for (let i=8; i<raw.byteLength; i+=6) {
            const index = address([raw.getInt8(i),raw.getInt8(i+1),raw.getInt8(i+2)]);
            grid[index] = raw.getUint16(i+4) | raw.getUint8(i+3)<<16;
        }
        const veins = new Set([1,3,16,17,28]);
        function first(source, aim, cut) {
            const delta = aim.map((v,i) => v-source[i]);
            const p = source.map(Math.round), step = delta.map(Math.sign);
            const hop = delta.map(d => abs(1/d));
            const boundary = delta.map((d,i) => d ? (p[i]+.5*step[i]-source[i])/d : Infinity);
            let t = 0;
            for (let n=0; n<480 && t<=1.5; n++) {
                if (max(abs(p[0]),abs(p[1]),abs(p[2]))<48) {
                    const cell = grid[address(p)];
                    if ((cell&65535)>cut) return {
                        point: source.map((v,i) => v+t*delta[i]), vein: veins.has(cell>>>16)
                    };
                }
                t = min(...boundary);
                for (let k=0; k<3; k++) if (boundary[k]<=t) {
                    p[k] += step[k];
                    boundary[k] += hop[k];
                }
            }
            return null;
        }
        return (source, id, cut) => {
            if (cut>=65535) return null;
            const u = cut/65535, start = u<.36 ? 0 : u<.7 ? 3 : u<.9 ? 6 : 8;
            const sweep = 4.2*sin(u*22+id*2.4), [x,y,z] = seams[start+id%(start>=6 ? 2 : 3)];
            let hit = first(source,[x+sweep,y+.48*sweep,z],cut);
            for (let i=start; i<seams.length && !hit?.vein; i++) {
                const other = first(source,seams[i],cut);
                if (!other) continue;
                if (!hit || (other.vein && other.point.reduce((d,v,k)=>d+(v-hit.point[k])**2,0)<64)) hit = other;
                if (i>=start+2) break;
            }
            return hit?.point;
        };
    }

    const glsl = '#version 300 es\nprecision highp float;\nprecision highp int;\nprecision highp usampler2D;\n';
    function shaderSource(file) {
        const src = new TextDecoder().decode(bytes(file)).replace(/^#version 150/,glsl);
        // Batch indexed quads instead of asking software WebGL to emulate 800k tiny instances.
        return src.replaceAll('gl_InstanceID','(gl_VertexID >> 2)')
                  .replace('gl_VertexID >> 1,', '(gl_VertexID >> 1) & 1,');
    }
    function program(gl, vert, frag) {
        const linked = gl.createProgram();
        try {
            for (const [type,src] of [[gl.VERTEX_SHADER,vert],[gl.FRAGMENT_SHADER,frag]]) {
                const shader = gl.createShader(type);
                gl.shaderSource(shader, src);
                gl.compileShader(shader);
                gl.attachShader(linked, shader);
                gl.deleteShader(shader);
                if (!gl.getShaderParameter(shader,gl.COMPILE_STATUS)) throw new Error(gl.getShaderInfoLog(shader));
            }
            gl.linkProgram(linked);
            if (!gl.getProgramParameter(linked,gl.LINK_STATUS)) throw new Error(gl.getProgramInfoLog(linked));
            return linked;
        } catch (e) {
            gl.deleteProgram(linked);
            throw e;
        }
    }
    function texture(gl) {
        const tex = gl.createTexture();
        gl.bindTexture(gl.TEXTURE_2D,tex);
        gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_MIN_FILTER,gl.NEAREST);
        gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_MAG_FILTER,gl.NEAREST);
        return tex;
    }
    function mesh(gl, raw, part) {
        const count = raw.getUint32(4), height = Math.ceil(count/1024);
        const words = new Uint32Array(height*4096);
        for (let i=0; i<count*4; i++) words[i] = raw.getUint32(8+i*4);
        const tex = texture(gl), buffer = gl.createBuffer();
        gl.texImage2D(gl.TEXTURE_2D,0,gl.RGBA32UI,1024,height,0,gl.RGBA_INTEGER,gl.UNSIGNED_INT,words);
        const groups = [], indices = new Uint32Array(count*6+(part===3 ? 0 : 6*count));
        let lastCut = -1, size = 0;
        function quad(i) {
            const a = i*4;
            indices[size++] = a; indices[size++] = a+1; indices[size++] = a+2;
            indices[size++] = a+2; indices[size++] = a+1; indices[size++] = a+3;
        }
        function fill(cut) {
            size = 0;
            groups.length = 0;
            if (part===3) {
                for (let i=0; i<count; i++) {
                    const span = words[4*i+3];
                    if ((span>>>16)>cut) break;
                    if ((span&65535)>cut) quad(i);
                }
                groups.push({start:0,length:size});
            } else {
                // Orthographic projection permits skipping entire back-facing directions.
                for (let f=0; f<7; f++) {
                    const start = size;
                    for (let i=0; i<count; i++) {
                        const v = words[4*i+1];
                        if (f===6 ? emitters.has(v&255) : ((v>>>8)&255)===f) quad(i);
                    }
                    groups.push({start,length:size-start});
                }
            }
            gl.bufferData(gl.ELEMENT_ARRAY_BUFFER,indices.subarray(0,size),part===3 ? gl.DYNAMIC_DRAW : gl.STATIC_DRAW);
            lastCut = cut;
        }
        return {
            draw(turn,back,cut,glow) {
                gl.bindTexture(gl.TEXTURE_2D,tex);
                gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER,buffer);
                if (lastCut<0 || (part===3 && lastCut!==cut)) fill(cut);
                for (let f=0; f<groups.length; f++) {
                    if ((f===6)!==glow || (part!==3 && f<6 && dot(transform(turn,normals[f]),back)<=0)) continue;
                    const {start,length} = groups[f];
                    if (length) gl.drawElements(gl.TRIANGLES,length,gl.UNSIGNED_INT,start*4);
                }
            },
            dispose() { gl.deleteTexture(tex); gl.deleteBuffer(buffer); }
        };
    }

    // Eye-space ribbons use the same depth buffer as the two rings and ore surface.
    function fluxBatch(gl) {
        const fx = program(gl,glsl+`
layout(location=0) in vec3 p;
layout(location=1) in vec2 offset;
layout(location=2) in vec4 color;
out vec2 uv;
out vec4 tint;
uniform mat4 projection;
void main(){gl_Position=projection*vec4(p,1.);uv=offset;tint=color;}
`,glsl+`
in vec2 uv;
in vec4 tint;
out vec4 fragColor;
void main(){
    float d=dot(uv,uv);
    float pixel=max(length(dFdx(uv)),length(dFdy(uv)));
    float width=sqrt(.009+.14*pixel*pixel);
    float core=exp2(-d/(width*width))*.099/width;
    vec3 white=mix(tint.rgb,vec3(1.,.976,1.),.76);
    vec3 light=white*.95*core+tint.rgb*(.43*exp2(-d*19.)+.16*exp2(-d*4.8));
    // On a transparent canvas the halo's coverage must vanish with its radiance.
    // A constant alpha along the ribbon would cover the stars with a dark stroke.
    vec3 radiance=light*tint.a*(1.-smoothstep(.52,1.,d));
    fragColor=vec4(radiance,max(radiance.r,max(radiance.g,radiance.b)));
}
`);
        const projection = gl.getUniformLocation(fx,'projection');
        const vao = gl.createVertexArray(), buffer = gl.createBuffer();
        gl.bindVertexArray(vao);
        gl.bindBuffer(gl.ARRAY_BUFFER,buffer);
        for (const [i,n,offset] of [[0,3,0],[1,2,12],[2,4,20]]) {
            gl.enableVertexAttribArray(i);
            gl.vertexAttribPointer(i,n,gl.FLOAT,false,36,offset);
        }
        gl.bindVertexArray(null);
        const data = new Float32Array(1200*6*9);
        let cursor = 0;
        function vertex(p,x,y,u,v,color,alpha) {
            data[cursor++] = p[0]+x; data[cursor++] = p[1]+y; data[cursor++] = p[2];
            data[cursor++] = u; data[cursor++] = v;
            data[cursor++] = color[0]; data[cursor++] = color[1]; data[cursor++] = color[2];
            data[cursor++] = alpha;
        }
        function flare(p,r,color,alpha) {
            for (const [x,y] of [[-1,-1],[-1,1],[1,-1],[1,-1],[-1,1],[1,1]])
                vertex(p,x*r,y*r,x,y,color,alpha);
        }
        function ribbon(points,r,color) {
            let dx=0,dy=0;
            for (let i=0; i<points.length; i++) {
                const a = points[max(0,i-1)], b = points[min(points.length-1,i+1)], p = points[i];
                const x = a[1]-b[1], y = b[0]-a[0], s = r/max(.00001,Math.hypot(x,y));
                const nx = x*s, ny = y*s;
                if (i>0 && max(a[3],p[3])>.001) {
                    vertex(a,dx,dy,1,0,color,a[3]);
                    vertex(a,-dx,-dy,-1,0,color,a[3]);
                    vertex(p,nx,ny,1,0,color,p[3]);
                    vertex(p,nx,ny,1,0,color,p[3]);
                    vertex(a,-dx,-dy,-1,0,color,a[3]);
                    vertex(p,-nx,-ny,-1,0,color,p[3]);
                }
                dx=nx; dy=ny;
            }
        }
        return {
            flare, ribbon,
            draw(matrix) {
                if (!cursor) return;
                gl.useProgram(fx);
                gl.uniformMatrix4fv(projection,false,matrix);
                gl.bindVertexArray(vao);
                gl.bindBuffer(gl.ARRAY_BUFFER,buffer);
                gl.bufferData(gl.ARRAY_BUFFER,data.subarray(0,cursor),gl.STREAM_DRAW);
                gl.drawArrays(gl.TRIANGLES,0,cursor/9);
                gl.bindVertexArray(null);
                cursor=0;
            },
            dispose() { gl.deleteBuffer(buffer); gl.deleteVertexArray(vao); gl.deleteProgram(fx); }
        };
    }

    function beams(fx, aim, frame, camera, focus) {
        const {cut,laser,gate,phase,equator,oblique,clock} = frame;
        const hits = new Float32Array(32);
        const eye = p => transform(camera.view,p);
        if (laser>0 && focus!=='bridge' && focus!=='equator') {
            sockets.forEach((socket,i) => {
                const source = transform(oblique,socket);
                const strength = laser*smooth(52,76,abs(source[1]));
                if (!strength) return;
                const hit = aim(source,i,cut);
                if (!hit) return;
                hits.set([...hit,strength],4*i);
                const a=eye(source), b=eye(hit);
                fx.ribbon([[...a,strength],[...b,strength]],1.92,[.65,.42,1]);
                fx.flare(a,4.7,[.73,.42,1],strength);
                fx.flare(b,3.5,[1,.48,.1],strength);
            });
        }
        if (!gate || focus==='bridge' || focus==='oblique') return hits;
        const t = clock*.05;
        function flow(path) {
            const u = phase-.105*path;
            return smooth(.115,.153,u)*(1-smooth(.8,.855,u));
        }
        for (let side=0; side<2; side++) {
            const sign = side ? 1 : -1;
            const mouth = transform(equator,side ? [62,29,77] : [-15,29,98]);
            const from = aim(mouth,side,cut) || [0,0,0];
            const start = [from[0]+11*sign,from[1]+10,from[2]+23], top = [mouth[0],42,mouth[2]];
            for (let lane=0; lane<3; lane++) {
                const points=[];
                for (let i=0; i<=60; i++) {
                    const u=i/60, h=min(1,u*1.25), a=1-h;
                    const p=from.map((v,k)=>v*a**3+3*a*a*h*start[k]+3*a*h*h*top[k]+h**3*mouth[k]);
                    const spread=.96*sin(u*Math.PI), wave=lane*2.094+u*14-t*4.4;
                    p[0]+=spread*cos(wave);
                    p[1]+=spread*sin(wave)-max(0,u-.8)*97;
                    p[2]+=.5*spread*sin(wave);
                    points.push([...eye(p),flow(.62*u)*smooth(.025,.23,u)*(lane ? .44 : .67)]);
                }
                fx.ribbon(points,1.55,lane ? [.55,.34,1] : [.8,.66,1]);
            }
            const feed = eye([mouth[0],9.6,mouth[2]]);
            fx.flare(feed,4.7,[.7,.46,1],.65*flow(.62));
            for (let i=0; i<4; i++) {
                const points = [[...feed,.18*flow(.62)]];
                for (let k=0; k<=46; k++) {
                    const v=k/46, branch=i>>1;
                    const az=(15+sign*(24+(branch ? 22.4 : -24)*v))*radians;
                    const wave=v*9.4-t*3.9+(i%2)*Math.PI+branch, r=119+1.45*cos(wave);
                    const p=transform(equator,[r*sin(az),9.92+2.1*sin(wave),r*cos(az)]);
                    const gain=flow(.62+.38*v)*(.84+.16*sin(v*24-t*14));
                    points.push([...eye(p),gain*(.18+.53*smooth(0,.13,v))]);
                }
                fx.ribbon(points,2.2,i%2 ? [.55,.27,1] : [.77,.53,1]);
            }
        }
        return hits;
    }

    window.mountOrbit = async function mountOrbit(canvas,onZoom=()=>{}) {
        const gl = canvas.getContext('webgl2',{alpha:true,antialias:true,premultipliedAlpha:true,depth:true});
        if (!gl) throw new Error('WebGL 2 unavailable');
        const ext=gl.getExtension('WEBGL_debug_renderer_info');
        const software=/swiftshader|llvmpipe|software|basic render|lavapipe/i.test(
            ext ? gl.getParameter(ext.UNMASKED_RENDERER_WEBGL) : gl.getParameter(gl.RENDERER));
        const [raw,body,image] = await Promise.all([
            Promise.all(names.map(table)), table('depletion'),
            createImageBitmap(new Blob([bytes('atlas.png')],{type:'image/png'}),
                              {premultiplyAlpha:'none',colorSpaceConversion:'none'})
        ]);
        const main = program(gl,shaderSource('asteria.vsh'),shaderSource('asteria.fsh'));
        const uniforms = Object.fromEntries(['Atlas','Faces','ModelViewMat','ProjMat','Rotation','Work','HitsA','HitsB','Part']
            .map(name=>[name,gl.getUniformLocation(main,name)]));
        const aim = targeting(body), fx = fluxBatch(gl);
        const atlas = texture(gl);
        gl.texImage2D(gl.TEXTURE_2D,0,gl.RGBA,gl.RGBA,gl.UNSIGNED_BYTE,image);
        image.close();
        gl.activeTexture(gl.TEXTURE1);
        const parts=raw.map((data,i)=>mesh(gl,data,i));
        gl.useProgram(main);
        gl.uniform1i(uniforms.Atlas,0);
        gl.uniform1i(uniforms.Faces,1);
        gl.enable(gl.DEPTH_TEST);
        gl.depthFunc(gl.LEQUAL);
        gl.clearColor(0,0,0,0);

        const state={focus:'all',zoom:1,power:0,phase:0,spin:false,reduced:false};
        let yaw=18, pitch=25, ticks=0, drag=null, active=true;
        let raf=0, previous=0, dirty=true, stopped=false;
        function render() {
            const width=canvas.clientWidth, height=canvas.clientHeight;
            if (!width || !height) return;
            const budget=software ? (drag ? 420000 : 900000) : 1700000;
            const ratio=min(max(devicePixelRatio||1,1.5),2,sqrt(budget/(width*height)));
            const w=max(1,Math.floor(width*ratio)), h=max(1,Math.floor(height*ratio));
            if (canvas.width!==w || canvas.height!==h) { canvas.width=w; canvas.height=h; }
            gl.viewport(0,0,w,h);
            const {phase,power,reduced,zoom,focus}=state;
            const pose=camera(focus,yaw,pitch,zoom,w/h);
            const clock=reduced ? 0 : ticks;
            const frame={
                clock, phase,
                cut:Math.floor(65535*clamp((phase-.08)/.775)),
                power:power*smooth(0,.065,phase)*(1-smooth(.855,1,phase)),
                laser:power*smooth(.022,.074,phase)*(1-smooth(.822,.855,phase)),
                gate:power*smooth(.06,.155,phase)*(1-smooth(.93,1,phase)),
                equator:rotation([0,1,0],clock*radians*.1),
                oblique:rotation(polar,-clock*radians*.25)
            };
            const hits=beams(fx,aim,frame,pose,focus);
            gl.depthMask(true);
            gl.clear(gl.COLOR_BUFFER_BIT|gl.DEPTH_BUFFER_BIT);
            gl.useProgram(main);
            const mat=(name,m)=>gl.uniformMatrix4fv(uniforms[name],false,m);
            mat('ModelViewMat',pose.view);
            mat('ProjMat',pose.projection);
            mat('HitsA',hits.subarray(0,16));
            mat('HitsB',hits.subarray(16));
            gl.uniform4f(uniforms.Work,clock,frame.cut,frame.power,frame.gate);
            const visible=presets[focus].parts;
            function draw(i,glow=false) {
                if (i===3 && frame.cut===65535) return;
                const turn=i===1 ? frame.oblique : [0,2,4].includes(i) ? frame.equator : identity;
                gl.uniform1i(uniforms.Part,i+(glow ? 8 : 0));
                mat('Rotation',turn);
                parts[i].draw(turn,pose.back,frame.cut,glow);
            }
            gl.enable(gl.CULL_FACE);
            gl.disable(gl.BLEND);
            for (const i of visible) if (i!==4 && i!==6) draw(i);
            gl.depthMask(false);
            gl.disable(gl.CULL_FACE);
            gl.enable(gl.BLEND);
            gl.blendFunc(gl.ONE,gl.ONE); // Flux outputs premultiplied radiance.
            fx.draw(pose.projection);
            gl.useProgram(main);
            gl.enable(gl.CULL_FACE);
            gl.blendFuncSeparate(gl.SRC_ALPHA,gl.ONE_MINUS_SRC_ALPHA,gl.ONE,gl.ONE_MINUS_SRC_ALPHA);
            for (const i of visible) if (i===4 || i===6) draw(i);
            gl.disable(gl.CULL_FACE);
            gl.blendFuncSeparate(gl.SRC_ALPHA,gl.ONE,gl.ONE,gl.ONE); // Emitter textures use straight alpha.
            for (const i of visible) if (i<3 || i===5) draw(i,true);
        }

        function queue() {
            if (!raf && !stopped && active && !document.hidden) raf=requestAnimationFrame(frame);
        }
        function invalidate() { dirty=true; queue(); }
        function frame(now) {
            raf=0;
            if (stopped || !active || document.hidden) return;
            const spin=state.spin && state.power && !state.reduced && !software && !drag;
            if (now-previous >= (software ? 110 : 1000/26) || !previous) {
                if (spin && previous) ticks=(ticks+min(100,now-previous)*.02)%57600;
                previous=now;
                dirty=false;
                render();
            }
            if (spin || dirty) queue();
        }
        const listeners=new AbortController();
        const listen=(target,event,fn,options={})=>target.addEventListener(event,fn,{...options,signal:listeners.signal});
        const oldTouch=canvas.style.touchAction;
        canvas.style.touchAction='none';
        listen(canvas,'pointerdown',e=>{
            if (e.button!==0 || drag) return;
            drag={id:e.pointerId,x:e.clientX,y:e.clientY,yaw,pitch};
            canvas.setPointerCapture(e.pointerId);
        });
        listen(canvas,'pointermove',e=>{
            if (e.pointerId!==drag?.id) return;
            yaw=drag.yaw-(e.clientX-drag.x)*.42;
            pitch=clamp(drag.pitch+(e.clientY-drag.y)*.36,-89,89);
            invalidate();
        });
        listen(canvas,'lostpointercapture',e=>{
            if (e.pointerId===drag?.id) { drag=null; invalidate(); }
        });
        function scale(value) {
            state.zoom=clamp(value,.6,2);
            onZoom(state.zoom);
            invalidate();
        }
        listen(canvas,'wheel',e=>{
            e.preventDefault();
            const delta=e.deltaY*(e.deltaMode===1 ? 16 : e.deltaMode===2 ? canvas.clientHeight : 1);
            scale(state.zoom*Math.exp(-clamp(delta,-250,250)*.0013));
        },{passive:false});
        listen(canvas,'keydown',e=>{
            if (e.key==='ArrowLeft') yaw-=7;
            else if (e.key==='ArrowRight') yaw+=7;
            else if (e.key==='ArrowUp') pitch=min(89,pitch+5);
            else if (e.key==='ArrowDown') pitch=max(-89,pitch-5);
            else if (e.key==='+' || e.key==='=') scale(state.zoom+.1);
            else if (e.key==='-') scale(state.zoom-.1);
            else if (e.key==='Home') reset();
            else return;
            e.preventDefault();
            invalidate();
        });
        listen(document,'visibilitychange',()=>{ previous=0; invalidate(); });
        const resize=new ResizeObserver(invalidate);
        resize.observe(canvas);
        const visibility=new IntersectionObserver(entries=>{
            active=entries[0].isIntersecting;
            if (active) invalidate();
        });
        visibility.observe(canvas);
        function home() {
            if (drag && canvas.hasPointerCapture(drag.id)) canvas.releasePointerCapture(drag.id);
            drag=null;
            ({yaw,pitch}=presets[state.focus]);
        }
        function reset() {
            home();
            ticks=0;
            scale(1);
        }
        function set(next) {
            const focus=state.focus;
            let changed=false;
            for (const key of Object.keys(state)) {
                if (!(key in next) || next[key]===state[key]) continue;
                state[key]=next[key];
                changed=true;
            }
            if (!changed) return;
            state.phase=clamp(state.phase);
            state.zoom=clamp(state.zoom,.6,2);
            if (focus!==state.focus) home();
            invalidate();
        }
        function dispose() {
            if (stopped) return;
            stopped=true;
            home();
            cancelAnimationFrame(raf);
            listeners.abort();
            resize.disconnect();
            visibility.disconnect();
            canvas.style.touchAction=oldTouch;
            for (const part of parts) part.dispose();
            fx.dispose();
            gl.deleteTexture(atlas);
            gl.deleteProgram(main);
        }
        queue();
        return {set,reset,dispose,software};
    };
})();
