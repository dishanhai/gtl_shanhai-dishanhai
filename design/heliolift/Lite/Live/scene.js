// WebGL2 renderer. All textures are embedded. Builder and this view use the
// same 47 stitched layouts; only the GPU addressing and lighting differ.
class HelioScene {
  constructor(canvas, sources, atlas) {
    this.canvas = canvas;
    const gl = canvas.getContext('webgl2', {alpha:false, antialias:false, depth:false,
      preserveDrawingBuffer:false, powerPreference:'high-performance'});
    if (!gl) throw Error('WebGL 2 不可用，请检查浏览器硬件加速。');
    this.gl = gl;
    this.limit = Math.min(4096,gl.getParameter(gl.MAX_RENDERBUFFER_SIZE),gl.getParameter(gl.MAX_TEXTURE_SIZE));
    const compile = (name, type) => {
      const s=gl.createShader(type);
      gl.shaderSource(s,sources[name]);
      gl.compileShader(s);
      if(!gl.getShaderParameter(s,gl.COMPILE_STATUS)) throw Error(name+' '+gl.getShaderInfoLog(s));
      return s;
    };
    const pipeline = (vs,fs) => {
      const p=gl.createProgram();
      for(const s of [compile(vs+'.vert',gl.VERTEX_SHADER),compile(fs+'.frag',gl.FRAGMENT_SHADER)]){
        gl.attachShader(p,s);gl.deleteShader(s);
      }
      gl.linkProgram(p);
      if(!gl.getProgramParameter(p,gl.LINK_STATUS)) throw Error(gl.getProgramInfoLog(p));
      const locations=[];
      for(let i=0; i<gl.getProgramParameter(p,gl.ACTIVE_UNIFORMS); i++){
        const {name,type}=gl.getActiveUniform(p,i);
        locations.push([name,type,gl.getUniformLocation(p,name)]);
      }
      return values=>{
        gl.useProgram(p);
        for(const [key,type,u] of locations){
          const v=values[key];
          if(type===gl.FLOAT) gl.uniform1f(u,v);
          else if(type===gl.FLOAT_VEC2) gl.uniform2fv(u,v);
          else if(type===gl.FLOAT_VEC3) gl.uniform3fv(u,v);
          else if(type===gl.FLOAT_MAT3) gl.uniformMatrix3fv(u,false,v);
          else gl.uniform1i(u,v);
        }
      };
    };
    this.drawHull=pipeline('hull','hull');
    this.drawLift=pipeline('lift','lift');
    this.drawSky=pipeline('quad','deep');
    this.compose=pipeline('quad','compose');
    this.hull=gl.createBuffer();
    this.lift=gl.createBuffer();
    const layout=(buffer,integers)=>{
      const vao=gl.createVertexArray();
      gl.bindVertexArray(vao);
      gl.bindBuffer(gl.ARRAY_BUFFER,buffer);
      for(let i=0;i<2;i++){
        gl.enableVertexAttribArray(i);
        if(integers) gl.vertexAttribIPointer(i,4,gl.SHORT,16,i*8);
        else gl.vertexAttribPointer(i,3,gl.FLOAT,false,24,i*12);
        gl.vertexAttribDivisor(i,1);
      }
      gl.bindVertexArray(null);
      return vao;
    };
    this.solid=layout(this.hull,true);
    this.jet=layout(this.lift,false);
    gl.pixelStorei(gl.UNPACK_COLORSPACE_CONVERSION_WEBGL,gl.NONE);
    this.tiles=this.texture(true,4);
    gl.texImage2D(gl.TEXTURE_2D,0,gl.RGBA8,gl.RGBA,gl.UNSIGNED_BYTE,atlas);
    gl.generateMipmap(gl.TEXTURE_2D);
    this.depth=gl.createRenderbuffer();
    this.main=gl.createFramebuffer();
    this.static=gl.createFramebuffer();
    this.field=this.texture(false,0);
    this.image=this.texture(true,6);
    this.sizeKey='';
  }
  texture(mips, levels) {
    const gl=this.gl, t=gl.createTexture(), target=gl.TEXTURE_2D;
    gl.bindTexture(target,t);
    gl.texParameteri(target,gl.TEXTURE_MIN_FILTER,mips ? gl.LINEAR_MIPMAP_NEAREST : gl.LINEAR);
    gl.texParameteri(target,gl.TEXTURE_MAG_FILTER,gl.LINEAR);
    gl.texParameteri(target,gl.TEXTURE_WRAP_S,gl.CLAMP_TO_EDGE);
    gl.texParameteri(target,gl.TEXTURE_WRAP_T,gl.CLAMP_TO_EDGE);
    gl.texParameteri(target,gl.TEXTURE_MAX_LEVEL,levels);
    return t;
  }
  setGeometry(geo) {
    const gl=this.gl;
    gl.bindBuffer(gl.ARRAY_BUFFER,this.hull);
    gl.bufferData(gl.ARRAY_BUFFER,geo.mesh,gl.STATIC_DRAW);
    gl.bindBuffer(gl.ARRAY_BUFFER,this.lift);
    const beams=geo.beams.flatMap(q=>[...q.start,...q.end]);
    gl.bufferData(gl.ARRAY_BUFFER,new Float32Array(beams.length ? beams : 6),gl.STATIC_DRAW);
    this.geometry=geo;
  }
  resize(w,h,ss) {
    const key=[w,h,ss].join('/');
    if(this.sizeKey===key)return;
    const gl=this.gl;
    this.canvas.width=w;
    this.canvas.height=h;
    const W=Math.min(this.limit,Math.round(w*ss)), H=Math.min(this.limit,Math.round(h*ss));
    this.renderSize=[W,H];
    const attach=(fb,tex,x,y,depth)=>{
      gl.bindFramebuffer(gl.FRAMEBUFFER,fb);
      gl.bindTexture(gl.TEXTURE_2D,tex);
      gl.texImage2D(gl.TEXTURE_2D,0,gl.RGBA8,x,y,0,gl.RGBA,gl.UNSIGNED_BYTE,null);
      gl.framebufferTexture2D(gl.FRAMEBUFFER,gl.COLOR_ATTACHMENT0,gl.TEXTURE_2D,tex,0);
      if(depth){
        gl.bindRenderbuffer(gl.RENDERBUFFER,this.depth);
        gl.renderbufferStorage(gl.RENDERBUFFER,gl.DEPTH_COMPONENT24,x,y);
        gl.framebufferRenderbuffer(gl.FRAMEBUFFER,gl.DEPTH_ATTACHMENT,gl.RENDERBUFFER,this.depth);
      }
      if(gl.checkFramebufferStatus(gl.FRAMEBUFFER)!==gl.FRAMEBUFFER_COMPLETE) throw Error('显存不足，请降低画质。');
    };
    gl.activeTexture(gl.TEXTURE0);
    attach(this.main,this.image,W,H,true);
    attach(this.static,this.field,w,h,false);
    gl.viewport(0,0,w,h);
    gl.disable(gl.DEPTH_TEST);
    gl.disable(gl.CULL_FACE);
    this.drawSky({pixel:[w,h]});
    gl.drawArrays(gl.TRIANGLE_STRIP,0,4);
    this.sizeKey=key;
  }
  render(params,w,h,ss=1) {
    this.resize(w,h,ss);
    const gl=this.gl,geo=this.geometry;
    const props={...params,origin:geo.origin,ball:geo.ball,belt:geo.belt,
      shell:+geo.shell,tint:geo.tint,panels:0,hull:1,sky:2};
    const bind=(unit,tex)=>{
      gl.activeTexture(gl.TEXTURE0+unit);
      gl.bindTexture(gl.TEXTURE_2D,tex);
    };
    gl.bindFramebuffer(gl.FRAMEBUFFER,this.main);
    gl.viewport(0,0,...this.renderSize);
    gl.enable(gl.DEPTH_TEST);
    gl.enable(gl.CULL_FACE);
    gl.frontFace(gl.CW);
    gl.clearColor(0,0,0,0);
    gl.clear(gl.COLOR_BUFFER_BIT|gl.DEPTH_BUFFER_BIT);
    bind(0,this.tiles);
    this.drawHull(props);
    gl.bindVertexArray(this.solid);
    gl.drawArraysInstanced(gl.TRIANGLE_STRIP,0,4,geo.visible);
    gl.disable(gl.CULL_FACE);
    if(props.power>0 && geo.beams.length) {
      gl.depthMask(false);
      gl.enable(gl.BLEND);
      gl.blendFunc(gl.ONE,gl.ONE);
      this.drawLift(props);
      gl.bindVertexArray(this.jet);
      gl.drawArraysInstanced(gl.TRIANGLE_STRIP,0,4,geo.beams.length);
      gl.disable(gl.BLEND);
      gl.depthMask(true);
    }
    gl.bindVertexArray(null);
    gl.disable(gl.DEPTH_TEST);
    gl.bindFramebuffer(gl.FRAMEBUFFER,null);
    gl.viewport(0,0,w,h);
    bind(1,this.image);
    gl.generateMipmap(gl.TEXTURE_2D);
    bind(2,this.field);
    this.compose(props);
    gl.drawArrays(gl.TRIANGLE_STRIP,0,4);
  }
}
