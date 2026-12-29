// A single indexed draw for the complete hull. The GLB is embedded at export time,
// so the preview works over file:// without network access or a permissive local server.
function createFormedRenderer(gl) {
  const source = __SHADERS__;
  const encoded = "__HULL_GLB__";
  const resources = new Map();
  function keep(object,kind) {
    if (!object) throw Error("WebGL allocation failed for "+kind);
    resources.set(object,kind);
    return object;
  }
  function release(object) {
    if (resources.has(object)) {
      gl["delete"+resources.get(object)](object);
      resources.delete(object);
    }
  }
  function dispose() {
    gl.bindFramebuffer(gl.FRAMEBUFFER,null);
    gl.bindVertexArray(null);
    gl.useProgram(null);
    for (const obj of resources.keys()) release(obj);
  }

  // Only decode the exact interleaved, single-buffer, identity-transform profile emitted
  // by geometry.py. A malformed model is rejected before any draw or fallback to blocks.
  function mesh() {
    const data=Uint8Array.from(atob(encoded), c=>c.charCodeAt(0));
    const header=new DataView(data.buffer);
    const u32=i=>header.getUint32(i,true);
    const jsonEnd=20+u32(12), offset=jsonEnd+8;
    if (u32(0)!==0x46546c67 || u32(4)!==2 || u32(8)!==data.length || u32(16)!==0x4e4f534a ||
        u32(jsonEnd+4)!==0x004e4942 || offset+u32(jsonEnd)!==data.length) throw Error("Invalid GLB");
    const doc=JSON.parse(new TextDecoder().decode(data.subarray(20,jsonEnd)));
    const access=i=>doc.accessors[i], view=a=>doc.bufferViews[a.bufferView];
    const begin=a=>offset+view(a).byteOffset+(a.byteOffset||0);
    const shadow=doc.meshes.find(m=>m.name==="Horizon.Shadow");
    const radius=access(shadow.primitives[0].attributes.POSITION).max[0];
    if (!(radius>0 && radius<50)) throw Error("Invalid shadow radius");
    const group=n=> n.startsWith("Wing.") ? 1 : n==="Horizon.Shadow" ? 2 :
      n.startsWith("Dock.") ? 4 :
      n.startsWith("Clamp.") ? 5 : n.startsWith("Needle.") ? 6 : 0;
    const list=doc.meshes.flatMap(m=>m.primitives.map(p=>[p,group(m.name)]));
    const total=list.reduce((s,[p])=>s+access(p.attributes.POSITION).count,0);
    const triangleIndices=list.reduce((s,[p])=>s+access(p.indices).count,0);
    const vertices=new Float32Array(total*9), indices=new Uint32Array(triangleIndices);
    let base=0, start=0;
    for (const [prim,part] of list) {
      const a=prim.attributes, p=access(a.POSITION), n=access(a.NORMAL), t=access(a.TEXCOORD_0);
      const ix=access(prim.indices);
      if (view(p).byteStride!==32 || begin(n)!==begin(p)+12 || begin(t)!==begin(p)+24 ||
          [p,n,t].some(f=>f.componentType!==5126 || f.count!==p.count) ||
          ![5123,5125].includes(ix.componentType) || !doc.materials[prim.material] ||
          prim.material>=16) throw Error("Unsupported hull format");
      const raw=new Float32Array(data.buffer,begin(p),p.count*8);
      const order=ix.componentType===5123 ? new Uint16Array(data.buffer,begin(ix),ix.count) :
                                           new Uint32Array(data.buffer,begin(ix),ix.count);
      for (let j=0; j<p.count; j++) {
        const k=(base+j)*9;
        for (let t=0;t<8;t++) vertices[k+t]=raw[j*8+t];
        vertices[k+8]=prim.material+16*part;
      }
      for (let j=0;j<ix.count;j++) {
        if (order[j]>=p.count) throw Error("Out-of-range GLB index");
        indices[start++]=base+order[j];
      }
      base+=p.count;
    }
    const metal=[],lamp=[];
    for (const m of doc.materials) {
      const p=m.pbrMetallicRoughness;
      metal.push(...p.baseColorFactor.slice(0,3),p.metallicFactor);
      lamp.push(...m.emissiveFactor,p.roughnessFactor);
    }
    const vao=keep(gl.createVertexArray(),"VertexArray");
    gl.bindVertexArray(vao);
    function upload(target,values) {
      gl.bindBuffer(target,keep(gl.createBuffer(),"Buffer"));
      gl.bufferData(target,values,gl.STATIC_DRAW);
    }
    upload(gl.ARRAY_BUFFER,vertices);
    upload(gl.ELEMENT_ARRAY_BUFFER,indices);
    for (const [i,n,k] of [[0,3,0],[1,3,12],[2,2,24],[3,1,32]]) {
      gl.enableVertexAttribArray(i);
      gl.vertexAttribPointer(i,n,gl.FLOAT,false,36,k);
    }
    gl.bindVertexArray(null);
    return {vao,metal,lamp,radius,count:indices.length};
  }

  function program(label,vertex,fragment) {
    const p=keep(gl.createProgram(),"Program");
    for (const [stage,src] of [[gl.VERTEX_SHADER,vertex],[gl.FRAGMENT_SHADER,fragment]]) {
      const shader=keep(gl.createShader(stage),"Shader");
      gl.shaderSource(shader,src);
      gl.compileShader(shader);
      if (!gl.getShaderParameter(shader,gl.COMPILE_STATUS))
        throw Error(label+" / "+gl.getShaderInfoLog(shader));
      gl.attachShader(p,shader);
      release(shader);
    }
    gl.linkProgram(p);
    if (!gl.getProgramParameter(p,gl.LINK_STATUS)) throw Error(label+" / "+gl.getProgramInfoLog(p));
    const uniforms={};
    for (let i=0;i<gl.getProgramParameter(p,gl.ACTIVE_UNIFORMS);i++) {
      const {name}=gl.getActiveUniform(p,i);
      uniforms[name.replace("[0]","")]=gl.getUniformLocation(p,name);
    }
    return {program:p,...uniforms};
  }
  const screenVertex=`#version 300 es
    precision highp float;
    out vec2 uv;
    void main(){
      uv=vec2((gl_VertexID<<1)&2,gl_VertexID&2);
      gl_Position=vec4(uv*2.-1.,0.,1.);
    }`;
  function post(label) {
    const prefix="#version 300 es\nprecision highp float;\nprecision highp int;\n#define "+label+"\n";
    return program(label,screenVertex,prefix+(label==="SKY" ? source.sky+"\n" : "")+source.post);
  }
  const unit=v=>v.map(x=>x/Math.hypot(...v));
  const cross=([x,y,z],[i,j,k])=>[y*k-z*j,z*i-x*k,x*j-y*i];
  const sun=unit([-.46,.85,.42]);
  function lightProjection() {
    const x=unit(cross([0,1,0],sun)), y=cross(sun,x);
    const m=[];
    for(let i=0;i<3;i++) m.push(x[i]/128,y[i]/125,-sun[i]/150,0);
    m.push(-81*m[0],-81*m[1],-81*m[2],1);
    return m;
  }
  function buffer(width,height,colors,depth=false,mips=false,format=gl.RGBA8) {
    const fb=keep(gl.createFramebuffer(),"Framebuffer"), textures=[];
    gl.bindFramebuffer(gl.FRAMEBUFFER,fb);
    const slots=Array.from({length:colors},(_,i)=>gl.COLOR_ATTACHMENT0+i);
    for (let i=0;i<colors+Number(depth);i++) {
      const isDepth=i===colors;
      const tex=keep(gl.createTexture(),"Texture");
      gl.bindTexture(gl.TEXTURE_2D,tex);
      const levels=mips ? 1+Math.floor(Math.log2(Math.max(width,height))) : 1;
      gl.texStorage2D(gl.TEXTURE_2D,levels,isDepth?gl.DEPTH_COMPONENT24:format,width,height);
      const filter=colors===0 || colors===1 ? gl.LINEAR : gl.NEAREST;
      gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_MIN_FILTER,mips?gl.LINEAR_MIPMAP_LINEAR:filter);
      gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_MAG_FILTER,filter);
      gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_WRAP_S,gl.CLAMP_TO_EDGE);
      gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_WRAP_T,gl.CLAMP_TO_EDGE);
      if (!colors) {
        gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_COMPARE_MODE,gl.COMPARE_REF_TO_TEXTURE);
        gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_COMPARE_FUNC,gl.LEQUAL);
      }
      gl.framebufferTexture2D(gl.FRAMEBUFFER,isDepth?gl.DEPTH_ATTACHMENT:slots[i],gl.TEXTURE_2D,tex,0);
      textures.push(tex);
    }
    gl.drawBuffers(colors?slots:[gl.NONE]);
    if (!colors) gl.readBuffer(gl.NONE);
    if(gl.checkFramebufferStatus(gl.FRAMEBUFFER)!==gl.FRAMEBUFFER_COMPLETE)
      throw Error("Framebuffer incomplete "+width+"×"+height);
    return {fb,textures,width,height,free(){release(fb);textures.forEach(release)}};
  }
  function begin(program,target,inputs={}) {
    gl.bindFramebuffer(gl.FRAMEBUFFER,target?.fb??null);
    gl.viewport(0,0,target?.width??gl.drawingBufferWidth,target?.height??gl.drawingBufferHeight);
    gl.useProgram(program.program);
    let i=0;
    for(const [name,texture] of Object.entries(inputs)) {
      gl.activeTexture(gl.TEXTURE0+i);
      gl.bindTexture(gl.TEXTURE_2D,texture);
      gl.uniform1i(program[name],i++);
    }
  }
  function axes(p,camera) {
    gl.uniform3fv(p.uRight,camera.right);
    gl.uniform3fv(p.uUp,camera.up);
    gl.uniform3fv(p.uEye,camera.eye);
  }
  // The default VAO belongs to the instanced voxel renderer. A screen triangle
  // uses gl_VertexID and must never inherit its enabled block attributes.
  const empty=keep(gl.createVertexArray(),"VertexArray");
  function full() {
    gl.bindVertexArray(empty);
    gl.drawArrays(gl.TRIANGLES,0,3);
  }
  function drawMesh(model,shadow=false) {
    gl.enable(gl.DEPTH_TEST);
    gl.depthFunc(gl.LESS);
    gl.depthMask(true);
    gl.enable(gl.CULL_FACE);
    gl.cullFace(gl.BACK);
    gl.clearColor(0,0,0,0);
    gl.clearDepth(1);
    gl.clear(gl.DEPTH_BUFFER_BIT|(shadow?0:gl.COLOR_BUFFER_BIT));
    gl.bindVertexArray(model.vao);
    gl.drawElements(gl.TRIANGLES,model.count,gl.UNSIGNED_INT,0);
    gl.bindVertexArray(null);
    gl.disable(gl.DEPTH_TEST);
    gl.disable(gl.CULL_FACE);
  }

  try {
    const model=mesh();
    const body=program("Hull",source.vertex,source.fragment);
    const flux=program("Flux",source.fluxVertex,source.fluxFragment);
    const sky=post("SKY"), settle=post("RESOLVE"), glow=post("GLOW"), screen=post("PRESENT");
    const shadowPass=program("Shadow",`#version 300 es
      layout(location=0) in vec3 position;
      uniform mat4 uLight;
      void main(){gl_Position=uLight*vec4(position,1.);}`,
      "#version 300 es\nprecision highp float;\nvoid main(){}");
    gl.disable(gl.BLEND);
    gl.disable(gl.SCISSOR_TEST);
    const maxSize=gl.getParameter(gl.MAX_TEXTURE_SIZE);
    // Half precision retains faint flare falloff and dim filaments in linear light.
    // On core WebGL 2, stochastic rounding keeps the 8-bit light target usable.
    const lightFormat=(gl.getExtension("EXT_color_buffer_float") ||
                       gl.getExtension("EXT_color_buffer_half_float")) ? gl.RGBA16F : gl.RGBA8;
    const shadow=buffer(2048,2048,0,true);
    const light=lightProjection();
    begin(shadowPass,shadow);
    gl.uniformMatrix4fv(shadowPass.uLight,false,light);
    gl.enable(gl.POLYGON_OFFSET_FILL);
    gl.polygonOffset(1.05,1.5);
    drawMesh(model,true);
    gl.disable(gl.POLYGON_OFFSET_FILL);

    let fields,plates,galaxy,bloom,filaments;
    let pose="",skyKey="";
    const origin=sphere.map(n=>n+.5);
    function resize(w,h) {
      if (plates && plates.width===w && plates.height===h) return;
      for(const f of [fields,plates,galaxy,bloom,filaments]) f?.free();
      const ss=Math.min(2,Math.max(1,Math.sqrt(5.8e6/(w*h))),maxSize/w,maxSize/h);
      fields=buffer(Math.max(1,Math.round(w*ss)),Math.max(1,Math.round(h*ss)),4,true);
      plates=buffer(w,h,3);
      galaxy=buffer(w,h,1);
      filaments=buffer(w,h,1,false,false,lightFormat);
      bloom=buffer(Math.ceil(w*.5),Math.ceil(h*.5),1,false,true,lightFormat);
      pose=skyKey="";
    }

    function drawFlux(camera,clock,lens,ignition) {
      begin(flux,filaments,{tDepth:fields.textures[4],tGuide:plates.textures[2]});
      gl.clearColor(0,0,0,0);
      gl.clear(gl.COLOR_BUFFER_BIT);
      axes(flux,camera);
      gl.uniform3fv(flux.uOrigin,origin);
      gl.uniform3fv(flux.uLens,lens);
      gl.uniform2fv(flux.uCenter,camera.center);
      gl.uniform2f(flux.uResolution,camera.w,camera.h);
      gl.uniform1f(flux.uPixels,camera.pixels);
      gl.uniform1i(flux.uDither,+(lightFormat===gl.RGBA8));
      gl.uniform1f(flux.uCycle,clock);
      gl.uniform1f(flux.uIgnition,ignition);
      gl.bindVertexArray(empty);
      gl.enable(gl.BLEND);
      gl.blendEquation(gl.FUNC_ADD);
      gl.blendFunc(gl.ONE,gl.ONE);
      gl.uniform1i(flux.uKind,0);
      // Four aft and four forward paths, each with a core and four finer threads.
      gl.drawArraysInstanced(gl.TRIANGLE_STRIP,0,2*97,40);
      gl.uniform1i(flux.uKind,1);
      // Nine fixed emitters, 280 aft and 160 forward moving sparks.
      gl.drawArraysInstanced(gl.TRIANGLE_STRIP,0,4,449);
      gl.disable(gl.BLEND);
    }

    function draw(camera,settings,ignition=1) {
      const {w,h,pixels}=camera;
      resize(w,h);
      gl.bindVertexArray(null);
      gl.disable(gl.BLEND);
      gl.disable(gl.DEPTH_TEST);
      gl.disable(gl.CULL_FACE);
      const frame=[...camera.eye,...camera.right,w,h].join(",");
      const key=[frame,...camera.center,pixels].join(",");
      const skyPose=settings.lens ? key : frame;
      // Same optical centre and radius as the mesh, including pan and DPI.
      const dot=v=>origin.reduce((s,x,i)=>s+x*v[i],0);
      const lens=[.5*w+(dot(camera.right)-camera.center[0])*pixels,
                  .5*h+(dot(camera.up)-camera.center[1])*pixels,pixels*model.radius];
      if (settings.sky && skyKey!==skyPose) {
        begin(sky,galaxy);
        axes(sky,camera);
        gl.uniform1f(sky.uAspect,w/h);
        gl.uniform3f(sky.uLens,lens[0],lens[1],settings.lens?lens[2]:0);
        full();
        skyKey=skyPose;
      }
      if (pose!==key) {
        begin(body,fields,{uShadow:shadow.textures[0]});
        axes(body,camera);
        gl.uniform3fv(body.uOrigin,origin);
        gl.uniform2fv(body.uCenter,camera.center);
        gl.uniform2f(body.uScale,2*pixels/w,2*pixels/h);
        gl.uniform3fv(body.uSun,sun);
        gl.uniformMatrix4fv(body.uLight,false,light);
        gl.uniform4fv(body.alloy,model.metal);
        gl.uniform4fv(body.lamp,model.lamp);
        drawMesh(model);
        const [tAlbedo,tLamp,tNormal,tTrack,tDepth]=fields.textures;
        begin(settle,plates,{tAlbedo,tLamp,tNormal,tDepth,tTrack});
        gl.uniform1f(settle.uPixels,pixels*fields.width/w);
        gl.uniform1f(settle.uSupersample,fields.width/w);
        full();
        pose=key;
      }
      // The static scene and sky need no redraw while the eight-second clock runs.
      const [tSurface,tSignal,tGuide]=plates.textures;
      const tFlux=filaments.textures[0], fx=settings.lights && settings.fx;
      const tGlow=bloom.textures[0], clock=settings.time/8%1;
      if(fx) drawFlux(camera,clock,lens,ignition);
      if(settings.lights) {
        begin(glow,bloom,{tSignal,tGuide,tFlux});
        gl.uniform1i(glow.uFx,+fx);
        gl.uniform1f(glow.uCycle,clock);
        gl.uniform1f(glow.uIgnition,ignition);
        full();
        gl.bindFramebuffer(gl.FRAMEBUFFER,null);
        gl.bindTexture(gl.TEXTURE_2D,tGlow);
        gl.generateMipmap(gl.TEXTURE_2D);
      }
      begin(screen,null,{tSurface,tSignal,tGuide,tFlux,tGlow,tSky:galaxy.textures[0]});
      gl.uniform1i(screen.uFx,+fx);
      gl.uniform3fv(screen.uLens,lens);
      gl.uniform1i(screen.uRefract,+(settings.sky && settings.lens));
      gl.uniform1f(screen.uCycle,clock);
      gl.uniform1f(screen.uIgnition,ignition);
      gl.uniform1i(screen.uSky,+settings.sky);
      gl.uniform1i(screen.uLights,+settings.lights);
      gl.uniform1f(screen.uExposure,settings.exposure);
      gl.uniform1f(screen.uGlowScale,Math.max(0,Math.log2(h/780)));
      full();
      gl.activeTexture(gl.TEXTURE0);
      gl.bindVertexArray(null);
    }
    return {draw,dispose};
  } catch (error) {
    gl.disable(gl.POLYGON_OFFSET_FILL);
    dispose();
    throw error;
  }
}
