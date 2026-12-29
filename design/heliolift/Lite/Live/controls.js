(async function(){
  'use strict';
  const $=id=>document.getElementById(id), all=selector=>Array.from(document.querySelectorAll(selector));
  const data=JSON.parse($('assets').textContent);
  const canvas=$('view'), hint=$('hint'), message=$('message');
  const atlas=new Image();
  let scene,geo,tier,custom=false, parts=[true,true,true],lost=false;
  let watch=null,generation=0,busy=false,notifyTimer;
  let moving=!matchMedia('(prefers-reduced-motion: reduce)').matches;
  let orbit=false,dirty=true,frame=0,elapsed=0,last=0,due=0,avg=0,nsamples=0;
  let az,el,roll,focus,span,quality=1.26;
  let preset='wide';
  const clamp=(v,lo,hi)=>Math.max(lo,Math.min(hi,v));
  const keyColor={Standard:'#ffc575',AB:'#7ed6ff',O:'#b7b0ff'};
  const fmt=n=>n.toLocaleString('en-US');
  function tell(str){
    message.textContent=str; message.hidden=false;
    clearTimeout(notifyTimer);
    notifyTimer=setTimeout(()=>message.hidden=true,4400);
  }
  function request(){
    dirty=true;
    if(!frame && !document.hidden && !lost && scene && geo) frame=requestAnimationFrame(tick);
  }
  function viewMatrix(){
    const a=Math.sin(az),b=Math.cos(az),s=Math.sin(el),c=Math.cos(el);
    const x=[a,0,-b], y=[-b*s,c,-a*s], z=[b*c,s,a*c];
    const C=Math.cos(roll),S=Math.sin(roll);
    return x.flatMap((v,i)=>[v*C+y[i]*S,y[i]*C-v*S,z[i]]);
  }
  function press(button,on){button.setAttribute('aria-pressed',String(on));}
  function motion(next){
    moving=next;
    $('motion').setAttribute('aria-label',moving?'暂停动画':'播放动画');
    $('motion').querySelector('use').setAttribute('href',moving?'#pause':'#play');
    last=0;request();
  }
  function revolve(on){
    orbit=on;press($('orbitToggle'),on);
    if(on&&!moving)motion(true);
    request();
  }
  function findRing(cells,origin,belt,key){
    // A collector cluster alone can contain thousands of blocks. Only offer
    // the equatorial close-up if its target actually contains a length of rail.
    const lon=key==='Standard'?Math.PI/4:Math.PI/6;
    for(const a of [lon,lon+Math.PI/2,-lon,lon+Math.PI,lon-Math.PI/2]){
      const x=belt*Math.cos(a)+origin[0],z=belt*Math.sin(a)+origin[2];
      let hits=0;
      for(let i=0;i<cells.length;i+=4){
        if((cells[i]-x)**2+(cells[i+1]-origin[1])**2+(cells[i+2]-z)**2<36 && ++hits>=65)return a;
      }
    }
    return null;
  }
  function fitImport(){
    const [lo,hi]=geo.bounds;
    const diam=hi.map((n,i)=>n-lo[i]+1);
    if(Math.min(...diam)*3<Math.max(...diam)){
      const axis=diam.indexOf(Math.min(...diam));
      az=axis===0?0:Math.PI/2;
      el=axis===1?Math.PI/2:0;roll=0;
    }
    const m=viewMatrix(), cells=geo.cells;
    focus=lo.map((n,i)=>(hi[i]+n)/2-geo.origin[i]);
    // Project the actual occupied cells, including the full support of the
    // unit cube. A bounding sphere wastes most of the view on thin panels.
    let extent=0;
    for(let k=0;k<2;k++){
      const half=(Math.abs(m[k])+Math.abs(m[k+3])+Math.abs(m[k+6]))/2;
      for(let i=0;i<cells.length;i+=4){
        const d=m[k]*(cells[i]-focus[0]-geo.origin[0])+m[k+3]*(cells[i+1]-focus[1]-geo.origin[1])
              +m[k+6]*(cells[i+2]-focus[2]-geo.origin[2]);
        extent=Math.max(extent,Math.abs(d)+half);
      }
    }
    span=Math.max(3,extent*2.46);
  }
  function shot(label) {
    const R=geo.belt;
    focus=[0,0,0];revolve(false);
    if(label==='ring'){
      const lon=geo.ring;
      az=lon+.21;el=.4;roll=-.13;
      focus=[R*Math.cos(lon),0,R*Math.sin(lon)];span=23;
    }else if(label==='beam' && geo.beams.length){
      const {start,end}=geo.beams[0];
      const dir=end.map((n,i)=>n-start[i]);
      focus=start.map((n,i)=>(n+end[i])/2-geo.origin[i]);
      az=Math.abs(dir[1])>1?.21:Math.atan2(dir[2],dir[0])+1.35;
      el=.29;roll=-.43;span=Math.max(23,Math.hypot(...dir)*1.64);
    }else if(label==='shield'){
      az=geo.tier==='Standard'?Math.PI/4:Math.PI/6;
      el=.48;roll=-.2;span=geo.ball*1.02;
      focus=[geo.ball*Math.cos(az)*.88,geo.ball*.46,geo.ball*Math.sin(az)*.88];
    }else{
      label='wide';
      az=.14;el=.63;roll=-.995;
      span=R*2.83;
      if(custom)fitImport();
    }
    preset=label;
    all('[data-shot]').forEach(b=>press(b,b.dataset.shot===label));
    request();
  }
  function free(){
    preset=null;
    revolve(false);
    all('[data-shot]').forEach(b=>press(b,false));
  }
  function number(id){return Number($(id).value)/100;}
  function paint(w,h,ss,exporting=false) {
    const lit=+$('shader').checked;
    const inset=preset==='wide'&&!document.body.classList.contains('clean')&&!exporting?
       Math.min(.37,Math.max(0,99/Math.max(1,canvas.clientHeight)-.18)):0;
    const height=span*Math.max(1,h/w)/(1-inset);
    scene.render({view:viewMatrix(),focus,span:[height*w/h,height],time:elapsed,
      power:lit*number('power'),grid:lit*number('grid'),rails:lit*number('rails'),
      bloom:lit*number('bloom'),exposure:number('exposure')*1.43,lit},w,h,ss);
  }
  function tick(now){
    frame=0;
    if(lost||!geo||document.hidden)return;
    const animate=moving&&(orbit||($('shader').checked&&(
      (geo.beams.length>0&&number('power')>0)||(geo.grid&&number('grid')>0)||(geo.rails&&number('rails')>0))));
    // Limit GPU work on high-refresh monitors. Never delay a direct input
    // or redraw a stationary scene when the active material has no animation.
    const period=1000/($('quality').value==='low'?30:60);
    if(animate&&!dirty&&now+.4<due){frame=requestAnimationFrame(tick);return;}
    if(!last||dirty||now-due>period)due=now;
    due+=period;
    const dt=last?Math.min(250,Math.max(0,now-last)):0;last=now;
    if(animate){
      elapsed=(elapsed+dt*.001)%18;
      if(orbit) az+=dt*.00016;
      if(dt>1 && $('quality').value==='auto'){
        avg+=dt;nsamples++;
        if(nsamples===40){
          const ms=avg/nsamples;
          quality=clamp(quality*(ms>39?.82:ms<21?1.08:1),.68,1.55);
          avg=nsamples=0;
        }
      }
    }
    if(dirty||animate){
      const q=$('quality').value;
      const scale=q==='fine'?1.85:q==='low'?.76:quality;
      const w=Math.max(canvas.clientWidth,1),h=Math.max(canvas.clientHeight,1);
      const px=Math.min(devicePixelRatio,2,scene.limit/Math.max(w,h),Math.sqrt(3200000/(w*h)));
      const ss=Math.min(scale,scene.limit/(px*Math.max(w,h)),Math.sqrt(6600000/(w*h))/px);
      try {paint(Math.max(96,Math.round(w*px)),Math.max(96,Math.round(h*px)),ss);}
      catch(e){failure(e);return;}
      dirty=false;
    }
    if(animate)frame=requestAnimationFrame(tick);
    else last=0;
  }
  function builtin(key){
    const spec=data.tiers[key], raw=atob(spec.cells);
    const out=new Int32Array(raw.length);
    let offset=0,n=0;
    for(const [index,count] of (spec.parts||[raw.length/4]).entries()){
      const end=offset+count*4;
      if(key!=='O'||parts[index]){
        for(let i=offset;i<end;i++) out[n++]=raw.charCodeAt(i)-(i%4===3?0:128);
      }
      offset=end;
    }
    return out.subarray(0,n);
  }
  function load(cells,name='',keep=false){
    const m=helioSurfaces(cells,data),p=helioPorts(cells,data);
    const spec=data.tiers[p.tier], count=cells.length/4;
    const next={...m,...p,cells,ball:spec.ball,belt:spec.belt,tint:spec.tint,
      ring:findRing(cells,p.origin,spec.belt,p.tier)};
    scene.setGeometry(next);
    custom=!!name;tier=p.tier;geo=next;
    message.hidden=true;
    $('total').textContent=fmt(count);
    $('linked').textContent=fmt(geo.linked);
    $('channels').textContent=geo.beams.length+' / '+spec.beams.length;
    $('channels').title='通畅光路 / 设计光路';
    $('classLabel').textContent=custom?'LOCAL':({O:'O CLASS',AB:'A / B',Standard:'F / G / K / M'})[tier];
    document.body.style.setProperty('--ice',keyColor[tier]);
    $('layers').hidden=custom||tier!=='O';
    $('external').hidden=!custom;$('filename').textContent=name;
    $('stopWatch').hidden=!watch;
    all('[data-tier]').forEach(b=>press(b,!custom&&b.dataset.tier===tier));
    all('[data-part]').forEach((b,i)=>press(b,parts[i]));
    const showRing=geo.ring!==null;
    for(const b of all('[data-shot]')){
      const s=b.dataset.shot;
      b.disabled=s==='beam'?!p.beams.length:s==='shield'?!p.shell:s==='ring'?!showRing:false;
      if(b.disabled&&b.getAttribute('aria-pressed')==='true')keep=false;
    }
    if(!keep)shot('wide');
    else if(preset && custom && !orbit)shot(preset);
    else if(!preset && custom){
      const m=viewMatrix(), cells=geo.cells;
      const aspect=canvas.clientWidth/Math.max(canvas.clientHeight,1);
      const halfX=span*Math.max(1,aspect)/2+1,halfY=span*Math.max(1,1/aspect)/2+1;
      let inside=false;
      for(let i=0;i<cells.length;i+=4){
        const x=cells[i]-geo.origin[0]-focus[0],y=cells[i+1]-geo.origin[1]-focus[1],z=cells[i+2]-geo.origin[2]-focus[2];
        if(Math.abs(m[0]*x+m[3]*y+m[6]*z)<halfX && Math.abs(m[1]*x+m[4]*y+m[7]*z)<halfY){inside=true;break;}
      }
      if(!inside)shot('wide');
    }
    hint.hidden=true;request();
  }
  function unwatch(){
    generation++;watch=null;
    $('stopWatch').hidden=true;
    $('fileNote').textContent=window.showOpenFilePicker?'点「载入蓝图」可跟随另存文件。拖入蓝图可查看单次快照。':'可拖入举星者专用蓝图，文件仅在本机读取。';
  }
  function openTier(key){
    unwatch();parts=[true,true,true];load(builtin(key));
  }
  function failure(e){
    hint.hidden=false;hint.textContent=e.message||'无法初始化预览';
    console.error(e);
  }
  async function importFile(file,handle=null){
    const id=++generation;
    try{
      if(!/\.litematic$/i.test(file.name)) throw Error('请选择 .litematic 格式的举星者专用蓝图。');
      const result=await readHeliolift(file,data.faces);
      if(id!==generation)return;
      watch=handle?{handle,stamp:file.lastModified,size:file.size}:null;
      load(result.cells,file.name);
      $('fileNote').textContent=watch?'正在跟随已选文件。Builder 保存后，预览会读取新版本。':'当前显示本地快照。可重新拖入保存后的蓝图。';
      tell(watch?'已载入，保存后将自动刷新。':'已载入本地蓝图。');
    }catch(e){if(id===generation)tell(e.message);}
  }
  async function reread(){
    if(!watch||busy||document.hidden||lost)return;
    const id=generation,ref=watch;
    busy=true;
    try{
      const file=await ref.handle.getFile();
      if(ref.stamp===file.lastModified&&ref.size===file.size)return;
      const result=await readHeliolift(file,data.faces);
      if(ref!==watch||id!==generation)return;
      load(result.cells,file.name,true);
      ref.stamp=file.lastModified;ref.size=file.size;ref.failures=0;
      tell('已同步保存的蓝图。');
    }catch(e){
      if(id!==generation||ref!==watch)return;
      // A writer may still be replacing the file. Keep the last good frame.
      ref.failures=(ref.failures||0)+1;
      if(ref.failures>=3){
        unwatch();
        tell('已停止跟随，保留上次画面。请确认文件完整后重新载入。');
      }
    }finally{busy=false;}
  }
  const pointers=new Map();
  function spread(){
    const [a,b]=[...pointers.values()];
    return Math.max(3,Math.hypot(a.x-b.x,a.y-b.y));
  }
  function zoom(ratio){if(preset)free();span=clamp(span*ratio,3,980);request();}
  function turn(dx,dy){
    free();
    az-=dx*.0065;el=clamp(el+dy*.0065,-1.56,1.56);
  }
  function pan(dx,dy){
    const m=viewMatrix(),k=span/Math.max(1,Math.min(canvas.clientWidth,canvas.clientHeight));
    focus=focus.map((x,i)=>clamp(x+k*(dy*m[i*3+1]-dx*m[i*3]),-520,520));
    free();
  }
  function clean(next){
    document.body.classList.toggle('clean',next);
    canvas.focus({preventScroll:true});request();
  }
  function setup(){
    const normalise=r=>{
      r.style.setProperty('--value',((r.value-r.min)/(r.max-r.min)*100)+'%');
      r.nextElementSibling.value=r.value+'%';
      request();
    };
    for(const r of all('[type=range]')){
      r.oninput=()=>normalise(r);normalise(r);
    }
    $('defaults').onclick=()=>{
      for(const r of all('[type=range]')){r.value=r.defaultValue;normalise(r);}
      $('shader').checked=true;$('effects').disabled=false;
      $('quality').value='auto';quality=1.26;
    };
    $('quality').onchange=()=>{avg=nsamples=0;request();};
    $('shader').onchange=()=>{$('effects').disabled=!$('shader').checked;request();};
    all('[data-tier]').forEach(b=>b.onclick=()=>openTier(b.dataset.tier));
    all('[data-shot]').forEach(b=>b.onclick=()=>shot(b.dataset.shot));
    all('[data-part]').forEach((b,i)=>b.onclick=()=>{
      if(parts[i] && parts.filter(Boolean).length===1){tell('请至少保留一个分件。');return;}
      parts[i]=!parts[i];load(builtin('O'),'',true);
    });
    $('open').onclick=async()=>{
      if(!window.showOpenFilePicker){$('file').click();return;}
      try{
        const [handle]=await window.showOpenFilePicker({multiple:false,types:[{
          description:'举星者蓝图',accept:{'application/octet-stream':['.litematic']}}]});
        await importFile(await handle.getFile(),handle);
      }catch(e){
        if(e.name!=='AbortError')$('file').click();
      }
    };
    $('file').onchange=e=>{const f=e.target.files[0];if(f)importFile(f);e.target.value='';};
    $('stopWatch').onclick=()=>{unwatch();tell('跟随已停止，当前画面已保留。');};
    setInterval(reread,1400);
    $('motion').onclick=()=>motion(!moving);
    $('orbitToggle').onclick=()=>revolve(!orbit);
    $('reset').onclick=()=>shot('wide');
    $('immersive').onclick=()=>clean(true);
    $('return').onclick=()=>clean(false);
    $('save').onclick=()=>{
      const ratio=canvas.clientWidth/Math.max(1,canvas.clientHeight);
      const limit=Math.min(scene.limit,2560);
      const w=Math.round(limit*Math.min(ratio,1)), h=Math.round(limit/Math.max(ratio,1));
      const tag=tier;
      paint(w,h,Math.min(1.45,scene.limit/limit,Math.sqrt(8900000/(w*h))),true);
      canvas.toBlob(blob=>{
        if(!blob){tell('画面保存失败。');return;}
        const a=document.createElement('a');
        a.download='Heliolift-'+tag+'.png';a.href=URL.createObjectURL(blob);a.click();
        setTimeout(()=>URL.revokeObjectURL(a.href),10000);
      });
      request();
    };
    canvas.onpointerdown=e=>{
      canvas.setPointerCapture(e.pointerId);
      pointers.set(e.pointerId,{x:e.clientX,y:e.clientY,move:e.button!==0||e.shiftKey});
    };
    canvas.onpointermove=e=>{
      const p=pointers.get(e.pointerId);if(!p)return;
      const dx=e.clientX-p.x,dy=e.clientY-p.y;
      const before=pointers.size===2?spread():0;
      p.x=e.clientX;p.y=e.clientY;
      if(before)zoom(before/spread());
      else if(p.move)pan(dx,dy);
      else if(dx||dy)turn(dx,dy);
    };
    canvas.onpointerup=canvas.onpointercancel=canvas.onlostpointercapture=e=>pointers.delete(e.pointerId);
    canvas.onwheel=e=>{e.preventDefault();zoom(Math.exp(clamp(e.deltaY*(e.deltaMode?14:1)*.0013,-.4,.4)));};
    canvas.oncontextmenu=e=>e.preventDefault();
    canvas.ondblclick=()=>shot('wide');
    window.onkeydown=e=>{
      if(e.altKey||e.metaKey||e.ctrlKey)return;
      if(e.target.matches('input,select,button') && !['h','H','Escape'].includes(e.key))return;
      const actions={
        ' ':()=>motion(!moving),Home:()=>shot('wide'),'+':()=>zoom(.84),'=':()=>zoom(.84),'-':()=>zoom(1.19),
        h:()=>clean(!document.body.classList.contains('clean')),Escape:()=>clean(false),
        ArrowRight:()=>turn(-14,0),ArrowLeft:()=>turn(14,0),ArrowDown:()=>turn(0,-14),ArrowUp:()=>turn(0,14)
      };
      const act=actions[e.key==='H'?'h':e.key];if(typeof act==='function'){e.preventDefault();act();}
    };
    window.ondragover=e=>{e.preventDefault();$('drop').hidden=false;};
    window.ondragleave=e=>{if(!e.relatedTarget)$('drop').hidden=true;};
    window.ondrop=e=>{e.preventDefault();$('drop').hidden=true;if(e.dataTransfer.files.length)importFile(e.dataTransfer.files[0]);};
    new ResizeObserver(request).observe(canvas);
    document.onvisibilitychange=()=>{
      last=0;
      if(document.hidden){cancelAnimationFrame(frame);frame=0;}
      else{request();reread();}
    };
    canvas.addEventListener('webglcontextlost',e=>{
      e.preventDefault();lost=true;cancelAnimationFrame(frame);frame=0;hint.hidden=false;hint.textContent='正在等待图形上下文恢复…';
    });
    canvas.addEventListener('webglcontextrestored',()=>{
      try{scene=new HelioScene(canvas,data.sources,atlas);scene.setGeometry(geo);lost=false;hint.hidden=true;request();}
      catch(e){failure(e);}
    });
  }
  try{
    atlas.src='data:image/png;base64,'+data.atlas;
    await atlas.decode();
    scene=new HelioScene(canvas,data.sources,atlas);
    setup();openTier('O');motion(moving);
  }catch(e){failure(e);}
})();
