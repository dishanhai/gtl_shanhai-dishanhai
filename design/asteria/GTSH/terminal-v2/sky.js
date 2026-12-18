// One triangle, one ink plate. There is deliberately no image, CPU raster or texture path.
(() => {
    'use strict';
    const vertex = `#version 300 es
    void main() {
        gl_Position=vec4(gl_VertexID==1 ? 3. : -1., gl_VertexID==2 ? 3. : -1., 0., 1.);
    }`;
    // Compile just the selected view. Large combined shaders stall ANGLE's D3D compiler.
    const source=`{{firmament}}`;
    const parts=/*__PARTS__*/{};
    const views=['copper','eclipse','aurora','spiral','parallax','nebula','limb','accretion'];
    function link(gl,number) {
        const view=views[number-1];
        const fragment=source.replace('// {{scenes}}',[
            '#define MODE '+number, '#define VIEW '+view,
            number>=5 ? parts.deep : '', parts[view] || ''
        ].join('\n'));
        const program = gl.createProgram();
        try {
            for (const [kind, src] of [[gl.VERTEX_SHADER,vertex],
                    [gl.FRAGMENT_SHADER,fragment]]) {
                const shader = gl.createShader(kind);
                gl.shaderSource(shader,src);
                gl.compileShader(shader);
                gl.attachShader(program,shader);
                gl.deleteShader(shader);
                if (!gl.getShaderParameter(shader,gl.COMPILE_STATUS)) throw Error(gl.getShaderInfoLog(shader));
            }
            gl.linkProgram(program);
            if (!gl.getProgramParameter(program,gl.LINK_STATUS)) throw Error(gl.getProgramInfoLog(program));
            return {program,resolution:gl.getUniformLocation(program,'resolution'),
                    time:gl.getUniformLocation(program,'seconds'),framing:gl.getUniformLocation(program,'framing')};
        } catch(error) {
            gl.deleteProgram(program);
            throw error;
        }
    }

    window.paintSky = canvas => {
        const gl=canvas.getContext('webgl2',{alpha:false,antialias:false,depth:false,stencil:false});
        const popup=document.getElementById('popup');
        const standalone=canvas.hasAttribute('data-plate');
        const media=matchMedia('(prefers-reduced-motion: reduce)');
        const body=document.body;
        const captions=['铜星与弦月','日冕与碎星','冰原极光','旋涡星系',
                        '深空星野','尘埃星云','行星晨昏线','黑洞吸积盘'];
        const fromHash=()=>/^#[1-8]$/.test(location.hash)?Number(location.hash.slice(1)):1;
        let scene=fromHash();
        const cache=new Map();
        function choose(value) {
            if(gl.isContextLost())return;
            if(!cache.has(value))cache.set(value,link(gl,value));
            uniforms=cache.get(value);
            gl.useProgram(uniforms.program);
            scene=value;
            canvas.dataset.scene=String(value);
            if(standalone){
                document.title='裂陨 · '+captions[scene-1];
                canvas.setAttribute('aria-label',captions[scene-1]+'，按 1 至 8 或轻触切换星空');
            }
            stamp=0;
            queue();
        }
        function turn(direction) {
            choose(1+(scene-1+direction+captions.length)%captions.length);
        }
        let run=0, last=0, stamp=0, raf=0, uniforms, resized=true, frozen=media.matches;
        function stop() {
            cancelAnimationFrame(raf);
            raf=last=stamp=0;
        }
        function unavailable(error) {
            stop();
            uniforms=null;
            canvas.hidden=true;
            if(standalone)document.getElementById('unavailable').hidden=false;
            body.dataset.sky='off';
            console.warn('星图不可用',String(error));
        }
        if(!gl){unavailable('WebGL 2 unavailable');return;}
        const debug=gl.getExtension('WEBGL_debug_renderer_info');
        const software=/swiftshader|llvmpipe|software|basic render|lavapipe/i.test(
            gl.getParameter(debug ? debug.UNMASKED_RENDERER_WEBGL : gl.RENDERER));
        function queue() {
            if(!raf && uniforms && !document.hidden && !popup?.open) raf=requestAnimationFrame(frame);
        }
        function frame(now) {
            raf=0;
            if(!uniforms || document.hidden || popup?.open)return;
            if (!frozen && last) run+=Math.min(200,now-last)*.001;
            last=now;
            if(resized || frozen || !stamp || now-stamp>=1000/(software ? 6 : 24)-1){
                if(resized){
                    const w=Math.max(1,canvas.clientWidth), h=Math.max(1,canvas.clientHeight);
                    const scale=Math.min(devicePixelRatio,Math.sqrt((software?455000:3280000)/(w*h)));
                    canvas.width=Math.max(1,Math.round(w*scale));
                    canvas.height=Math.max(1,Math.round(h*scale));
                    gl.viewport(0,0,canvas.width,canvas.height);
                    resized=false;
                }
                gl.uniform2f(uniforms.resolution,canvas.width,canvas.height);
                gl.uniform1f(uniforms.framing,standalone ? 0 : body.classList.contains('wide') ? .45 : 1);
                gl.uniform1f(uniforms.time,run);
                gl.drawArrays(gl.TRIANGLES,0,3);
                stamp=now;
            }
            if(!frozen)queue();
        }
        function init() {
            try {
                cache.clear(); // Context restoration invalidates all program handles.
                body.dataset.sky='shader';
                if(standalone)document.getElementById('unavailable').hidden=true;
                canvas.hidden=false;
                resized=true;
                choose(scene);
            } catch (err){unavailable(err);}
        }
        function sync() {
            frozen=standalone ? media.matches : body.classList.contains('reduced');
            stop();queue();
        }
        new MutationObserver(sync).observe(body,{attributes:true,attributeFilter:['class']});
        if(popup)new MutationObserver(sync).observe(popup,{attributes:true,attributeFilter:['open']});
        if(standalone)media.addEventListener('change',sync);
        new ResizeObserver(()=>{resized=true;queue();}).observe(canvas);
        document.addEventListener('visibilitychange',sync);
        canvas.addEventListener('webglcontextlost',e=>{e.preventDefault();unavailable('WebGL lost');});
        canvas.addEventListener('webglcontextrestored',init);
        window.addEventListener('hashchange',()=>choose(fromHash()));
        document.addEventListener('keydown',event=>{
            if(!uniforms || event.defaultPrevented || event.altKey || event.ctrlKey ||
                event.metaKey || event.shiftKey || event.repeat || popup?.open ||
                event.target.isContentEditable || event.target.matches?.('input:not([type=range]),textarea,select'))return;
            if(/^[1-8]$/.test(event.key))choose(Number(event.key));
            else if(standalone && event.key==='ArrowRight')turn(1);
            else if(standalone && event.key==='ArrowLeft')turn(-1);
            else return;
            event.preventDefault();
        });
        if(standalone)canvas.addEventListener('click',()=>turn(1));
        init();
    };
})();
