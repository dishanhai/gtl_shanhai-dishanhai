'use strict';
const $=id=>document.getElementById(id);
const app=$('app'), view=$('view'), plate=$('plate'), popup=$('popup');
const icon=k=>`<svg class="ico" viewBox="0 0 24 24" aria-hidden="true">${icons[k]}</svg>`;
document.querySelectorAll('[data-icon]').forEach(i=>i.innerHTML=icon(i.dataset.icon));
$('preview').src=stars[3];
const names={all:'全部支路',g:'发电节料',c:'算力供给',s:'合成效率',x:'三路汇合'};
const label={done:'已研究',ready:'可研究',locked:'待解锁',short:'数据不足'};
const marks={done:'yes',ready:'plus',locked:'locked',short:'clock'};
const num=v=>v.toLocaleString('en-US');
const ids=['g1','g2','g3','g4','c1','c2','c3','c4','s1','s2','s3','s4','x'];
const seen=new Set(['g1','g3','c1']);
const req={g1:['g',4,1],g2:['he',0,4],g3:['o',4,4],c1:['tx',1,1],c2:['g',4,4],c3:['a',0,4],s1:['s',0,1],s2:['d',0,4],s3:['t',0,4]};
const values=[[16384,15360],[15360,13824],[15360,13824],[13824,12288],[256,1024],[1024,8192],[1024,8192],[8192,131072],[100,92],[92,80],[92,80],[4096,3328]];
const titles=['每批燃料','每批氦等离子体','每批氧等离子体','每批燃料','整机算力','发电算力','合成算力','整机算力','每批合成用时','每批合成用时','每批合成用时','每批等离子体'];
const title=id=>words['node.'+id];
const price=id=>id==='x'?144:[0,12,36,36,72][+id[1]];
const parents=id=>id==='x'?['g4','c4','s4']:id[1]==='1'?[]:id[1]==='4'?[id[0]+'2',id[0]+'3']:[id[0]+'1'];
const state=id=>seen.has(id)?'done':parents(id).some(p=>!seen.has(p))||req[id]&&req[id][1]<req[id][2]?'locked':'short';
const starPos=[[480,73],[269,167],[691,167],[480,226],[112,603],[121,351],[346,697],[295,495],[848,603],[614,697],[839,351],[665,495],[480,420]];
const linePos=ids.map((id,i)=>id==='x'?[840,388]:[[78,0],[305,-65],[305,65],[540,0]][i%4].map((v,j)=>j?v+128+260*Math.floor(i/4):v));
let mode='star',selected='c2',filter='all',showPath=true,zoom=1,dx=0,dy=0,fit=1,scale=1;
const pos=id=>(mode==='star'?starPos:linePos)[ids.indexOf(id)];
const color=id=>'var(--'+id[0]+')';
const active=id=>filter==='all'||id==='x'||id[0]===filter;
const renderIcon=(id,hot)=>{
 const a=color(id),done=seen.has(id),ink=hot?a:done?a:'#59708e';
 const radius=id[1]==='4'?8:6;
 const poly=(n,r)=>Array.from({length:n},(_,i)=>[50+r*Math.cos((2*i+(n===8?1:0))*Math.PI/n),50+r*Math.sin((2*i+(n===8?1:0))*Math.PI/n)]).join(' ');
 let focus=hot?`<g class="focusRing" fill="none" stroke="#ffd692" stroke-width="2.6">
 <circle cx="50" cy="50" r="59" stroke-dasharray="36.68 56" transform="rotate(-62 50 50)"/>
 <path d="M50 -16v8M-16 50h8M108 50h8" stroke-width="2"/></g>`:'';
 if(id==='x')return `<img src="${stars[6]}" alt=""><svg class="plate" viewBox="0 0 100 100" fill="none">
 <circle r="46" cx="50" cy="50" stroke="#b3a9ff77" stroke-width=".7"/>
 <g class="spindle"><circle r="49" cx="50" cy="50" stroke="#f6dbff" stroke-width=".9" stroke-dasharray="2 6 25 8 1 12 10 13"/>
 <circle r="41" cx="50" cy="50" stroke="#e6c6ff77" stroke-width="1.7" stroke-dasharray=".5 2"/></g>${focus}</svg>`;
 return `<svg class="plate" viewBox="0 0 100 100">
 <defs><linearGradient id="face${id}" x1="0" y1="0" x2=".3" y2="1"><stop stop-color="${hot?'#34517b':done?'#304255':'#202e44'}"/><stop offset="1" stop-color="#0b1526"/></linearGradient></defs>
 ${hot||done?`<circle class="halo" cx="50" cy="50" r="64" fill="${a}" opacity=".16" style="filter:blur(18px)"/>`:''}
 <polygon points="${poly(radius,51)}" fill="#060f22" stroke="${ink}" stroke-width="${hot?3:1.8}"/>
 <polygon points="${poly(radius,45)}" fill="url(#face${id})" stroke="${ink}" stroke-opacity=".43" stroke-width="1.2"/>
 ${done||hot?`<polygon points="${poly(radius,44)}" fill="${a}" opacity="${hot?.2:.1}"/>`:''}
 ${focus}</svg>${icon(id)}`;
};
function sky(){
 const c=$('space'),w=c.width=2400,h=c.height=1500,ctx=c.getContext('2d');
 let seed=123588;
 const r=()=>((seed=Math.imul(1664525,seed)+1013904223>>>0)/4294967296);
 ctx.fillStyle='#050b18';ctx.fillRect(0,0,w,h);
 function cloud(x,y,b,rgb,a){
  const grad=ctx.createRadialGradient(x,y,0,x,y,b);
  grad.addColorStop(0,`rgba(${rgb},${a})`);grad.addColorStop(1,`rgba(${rgb},0)`);
  ctx.fillStyle=grad;ctx.fillRect(x-b,y-b,2*b,2*b);
 }
 ctx.globalCompositeOperation='lighter';
 cloud(1020,745,1100,'17,31,61',.41);
 // A static, seeded dust lane. Animation is confined to the selected path and core.
 const dust=document.createElement('canvas');dust.width=w/2;dust.height=h/2;
 const dc=dust.getContext('2d'),image=dc.createImageData(w/2,h/2);
 const field=Float32Array.from({length:65536},r);
 const mix=(a,b,t)=>a+(b-a)*t*t*(3-2*t);
 function noise(x,y){
  const i=Math.floor(x),j=Math.floor(y),u=x-i,v=y-j;
  const k=(i+256*j)&65535;
  return mix(mix(field[k],field[(k+1)&65535],u),mix(field[(k+256)&65535],field[(k+257)&65535],u),v);
 }
 for(let y=0;y<dust.height;y++)for(let x=0;x<dust.width;x++){
  let n=0;
  for(let s=128;s>=2;s/=2)n+=(noise(x/s,y/s)-.5)*Math.pow(s/128,.55);
  const t=(y-765+.74*x-52*Math.sin(x/92)+n*80)/160;
  const v=Math.max(0,1+n*1.75)*Math.exp(-t*t);
  const f=Math.max(0,Math.min(1,(x-385)/340)),k=(y*dust.width+x)*4;
  image.data.set([(10+22*f)*v,(31-13*f)*v,60*v,195],k);
 }
 dc.putImageData(image,0,0);ctx.drawImage(dust,0,0,w,h);
 for(let i=0;i<4700;i++){
  const x=r()*w,y=r()*h,b=.28+1.48*r()**7,a=.1+.67*r()**2;
  const rgb=r()<.3?'255,220,179':'167,205,255';
  ctx.fillStyle=`rgba(${rgb},${a})`;ctx.beginPath();ctx.arc(x,y,b,0,Math.PI*2);ctx.fill();
  if(b>1.35&&a>.54){cloud(x,y,12,rgb,.31);ctx.fillStyle=`rgba(${rgb},.28)`;ctx.fillRect(x-6,y-.4,12,.8);ctx.fillRect(x-.4,y-6,.8,12)}
 }
}
sky();
function dial(){
 let out='';
 for(let i=0;i<3;i++){
  const [x,y]=pos('gcs'[i]+'4'),a=color('gcs'[i]);
  if(mode==='line'){
   out+=`<path d="M26 ${y-68}v136" stroke="${a}" stroke-width="2" opacity=".34"/>`;
   continue;
  }
  const theta=[0,240,120][i];
  out+=`<g transform="translate(480,414) scale(1.2 1) rotate(${theta})" stroke="${a}" fill="none">
   <path d="M-272 -198 A336 336 0 0 1 272 -198" stroke-width="1.15" opacity=".39"/>
   <path d="M-277 -201 A342 342 0 0 1 277 -201" stroke-width=".8" opacity=".2"/>
   <path d="M-142 -103 A176 176 0 0 1 142 -103" stroke-width="1.1" opacity=".29" stroke-dasharray="2 5"/>
   <path d="M-188 -137 A233 233 0 0 1 188 -137" opacity=".13"/>`;
  for(let k=-18;k<=18;k++){
   out+=`<path transform="rotate(${k*3})" d="M0 -348v-${k%3===0?10:4}" stroke-width="${k%3===0?1.6:1}" opacity="${k%3===0?.57:.28}"/>`;
  }
  out+='</g>';
 }
 if(mode==='star')out+=`<g transform="translate(480,420)" fill="none" stroke="#bcbfff"><circle r="111" opacity=".19"/><circle r="117" opacity=".29" stroke-width="4" stroke-dasharray="1 8.19"/><ellipse rx="164" ry="48" transform="rotate(-19)" opacity=".32"/><ellipse rx="158" ry="44" transform="rotate(-19)" opacity=".16"/></g>`;
 return out;
}
function graph(){
 const path=new Set();
 function visit(id){if(!path.has(id)){path.add(id);parents(id).forEach(visit)}}
 if(showPath)visit(selected);
 let drawing=dial();
 for(const id of ids)for(const from of parents(id)){
  const [x,y]=pos(from),[u,v]=pos(id),d=Math.hypot(u-x,v-y),nx=(u-x)/d,ny=(v-y)/d;
  const hot=path.has(id),on=seen.has(from),a=hot&&on?'#78f6d6':hot?'#ffd086':color(from);
  const opacity=!active(from)?.14:hot?1:on?.86:.49;
  const ax=x+nx*39,ay=y+ny*39,bx=u-nx*(id==='x'?74:40),by=v-ny*(id==='x'?74:40);
  const curve=mode==='line'?`M${x} ${y} C${(x+u)/2} ${y} ${(x+u)/2} ${v} ${u} ${v}`:`M${ax} ${ay}L${bx} ${by}`;
  let angle=Math.atan2(v-y,(u-x)*(mode==='line'?.5:1))*180/Math.PI;
  const mx=mode==='line'?(x+u)/2:(ax+bx)/2,my=mode==='line'?(y+v)/2:from==='g4'?y+99:(ay+by)/2;
  drawing+=`<g stroke="${a}" fill="none" opacity="${opacity}" stroke-linecap="round">
   ${hot?`<path d="${curve}" stroke-width="11" opacity=".19" style="filter:blur(5px)"/>`:''}
   <path d="${curve}" stroke-width="${hot?3:on?2.3:1.8}" stroke-dasharray="${on?'none':'5 8'}"/>
   ${hot&&on?`<path class="wave" d="${curve}" stroke="white" stroke-width="4" pathLength="185"/>`:''}
   <path transform="translate(${mx} ${my}) rotate(${angle})" d="M-4 -6L3 0 -4 6" stroke-width="2.6" stroke-linejoin="round"/></g>`;
 }
 const masks=ids.map(id=>{
  const [x,y]=pos(id);
  return `<rect x="${x-(id==='s4'?60:52)}" y="${y+(id==='x'?80:49)}" width="${id==='s4'?120:104}" height="31" rx="6" fill="black"/>`;
 }).join('');
 $('chart').innerHTML=`<defs><mask id="cut"><rect width="960" height="810" fill="white"/>${masks}<circle cx="${pos('x')[0]}" cy="${pos('x')[1]}" r="69" fill="black"/></mask></defs><g mask="url(#cut)">${drawing}</g>`;
 for(const id of ids){
  const [x,y]=pos(id),s=state(id),sel=id===selected;
  let el=$('n'+id);
  if(!el){el=document.createElement('button');el.id='n'+id;el.dataset.node=id;$('nodes').append(el)}
  el.className=`node ${s} ${id==='x'?'core':''} ${sel?'sel':''} ${active(id)?'':'muted'}`;
  el.style.cssText=`--a:${color(id)};left:${x}px;top:${y}px`;
  el.disabled=!active(id);el.setAttribute('aria-pressed',sel);
  el.setAttribute('aria-label',title(id)+'，'+label[s]);
  el.innerHTML=`<div class="glyph">${renderIcon(id,sel)}<div class="badge">${icon(marks[s])}</div></div><div class="label">${title(id)}</div>`;
 }
}
function rail(){
 $('branches').innerHTML=['all','g','c','s'].map((key,i)=>{
  const list=ids.filter(id=>key==='all'||key===id[0]),n=list.filter(id=>seen.has(id)).length;
  const reading=['','氧 · 13,824 mB','发电 · 1,024 CWU/t','氘 · 100 刻'][i];
  return `<button class="lane ${key===filter?'chosen':''}" style="--accent:${i?color(key):'var(--gold)'}" data-lane="${key}" aria-pressed="${key===filter}">
    <div class="cap">${icon(i?key+'1':'orbit')}${names[key]}<small>${n} / ${list.length}</small></div>
    <div class="steps">${list.map(id=>`<span class="${seen.has(id)?'lit':''} ${id===selected&&i?'here':''}" style="--t:${color(id)}"></span>`).join('')}</div>
    ${reading?`<div class="read">${reading}</div>`:''}</button>`;
 }).join('');
}
function effect(id){
 if(id==='x')return '<div class="special"><span style="color:var(--g)">节料</span><span style="color:var(--c)">增算</span><span style="color:var(--s)">提速</span></div>';
 const index=ids.indexOf(id),[a,b]=values[index],c=id.startsWith('c'),unit=c?'CWU/t':id.startsWith('s')&&id!=='s4'?'刻':'mB';
 const delta=c?'× '+b/a:'−'+num(a-b)+' '+unit;
 return `<div class="flex">${titles[index]} <b>${delta}</b></div>
 <div class="num"><span class="old">${num(a)}</span><span class="arrow">⟶</span>${num(b)} <small>${unit}</small></div>
 ${c?`<div class="bar">${'<i class="base"></i>'+'<i></i>'.repeat(b/a-1)}</div>
 <small class="hint">按每份 64 CWU 计，理论可供 ${num(a/64)} → ${num(b/64)} 份</small>`:'<small class="hint">按每批配方计算</small>'}`;
}
function details(){
 const id=selected,s=state(id),p=parents(id),dep=p.find(k=>!seen.has(k)),cost=price(id);
 const c=$('details');c.style.setProperty('--a',color(id));
 const [key,have,n]=req[id]||[];
 const done=s==='done',go=dep?'node':done?'compare':s==='short'?'rules':'recipe';
 const button=dep?'先查看「'+title(dep)+'」':done?'整机对照':s==='short'?'查看观测数据获取方法':'查看作业条件';
 c.innerHTML=`<div class="flex"><span class="category">${names[id[0]]}</span><div class="status ${s}">${icon(marks[s])}${label[s]}</div></div>
 <h2>${icon(id)}${title(id)}</h2>
 <p>${words['effect.'+id]}</p>
 <div class="summary">${effect(id)}</div>
 <div class="require"><h3>研究条件</h3>
 ${p.map(k=>`<button class="row" data-node="${k}"><i class="${seen.has(k)?'ok':'warn'}">${icon(marks[state(k)])}</i>${title(k)}<span>${label[state(k)]}${icon('chevron')}</span></button>`).join('')}
 ${key?`<div class="row"><i class="${have>=n?'ok':'warn'}">${icon(have>=n?'yes':'locked')}</i>${words['gate.'+key]}<span>${Math.min(n,have)} / ${n} 批</span></div>`:''}
 </div>
 <div class="funding">
 ${done?`<div class="flex"><span>研究费用</span><span>${cost} 点</span></div>`:`<div class="flex"><span>观测数据</span><span><strong class="warn">3</strong> / ${cost} 点</span></div>
 <div class="track"><u style="width:${300/cost}%"></u></div>
 <p>还差 <b>${cost-3} 点</b>，需推进 <b>${num((cost-3)*200-21)}</b> 个工作刻</p>`}
 <button class="cta" ${dep?`data-node="${dep}"`:`data-act="${go}"`}>${button}${icon('chevron')}</button></div>`;
}
$('legend').innerHTML=Object.keys(label).map((s,i)=>`<span style="--ink:${['var(--mint)','var(--gold)','var(--dim)','var(--gold)'][i]}">${icon(marks[s])}${label[s]}</span>`).join('');
function paint(){
 $('star').classList.toggle('picked',mode==='star');$('line').classList.toggle('picked',mode==='line');
 graph();rail();details();
}
function project(){
 fit=Math.min(view.clientWidth/960,view.clientHeight/810);
 dx=Math.max(-410*(zoom-1),Math.min(410*(zoom-1),dx));
 dy=Math.max(-352*(zoom-1),Math.min(352*(zoom-1),dy));
 plate.style.transform=`translate(${view.clientWidth/2+(dx-480*zoom)*fit}px,${view.clientHeight/2+(dy-405*zoom)*fit}px) scale(${fit*zoom})`;
 $('ratio').textContent=Math.round(zoom*100)+'%';
}
function resize(){
 const height=Math.max(900,Math.min(1030,1600*innerHeight/innerWidth));
 scale=Math.min(innerWidth/1600,innerHeight/height);
 popup.style.transform='scale('+scale+')';
 app.style.height=height+'px';app.style.left=(innerWidth-1600*scale)/2+'px';app.style.top=(innerHeight-height*scale)/2+'px';
 app.style.transform='scale('+scale+')';app.classList.toggle('shorter',height<970);project();
}
function reset(){zoom=1;dx=dy=0;project()}
function pick(id,center=false){
 selected=id;if(!active(id)||id==='x')filter='all';
 if(center&&zoom>1){const [x,y]=pos(id);dx=(480-x)*zoom;dy=(405-y)*zoom;project()}
 paint();
}
function switchMode(next){
 if(mode!==next&&!app.classList.contains('still')){
  plate.classList.add('changing');
  $('chart').onanimationend=e=>{if(e.animationName==='retrace')plate.classList.remove('changing')};
 }
 mode=next;reset();paint()
}
$('star').onclick=()=>switchMode('star');$('line').onclick=()=>switchMode('line');
window.addEventListener('resize',resize);resize();paint();
function openPanel(action){
 const row=(k,v)=>`<div class="row">${k}<span>${v}</span></div>`;
 const pages={
  search:['搜索科技','<input type="search" aria-label="搜索科技" placeholder="输入科技名称或支路"><div id="matches"></div>'],
  rules:['观测数据积累规则',`<p>千载星辰每推进 <b class="warn">200 个有效工作刻</b>，本机积累 1 点观测数据。余数跨批次、跨模式保留。</p>
    <p>氦、氧发电，合成氘、氚和制作科研接收舱均可积累。停机、缺料、输出堵塞和区块未就绪时暂停积累。</p>
    ${row('当前余额','3 点')}${row('下一点还需','179 个工作刻')}
    ${seen.has(selected)?'':row(title(selected)+'还差',(price(selected)-3)+' 点')}
    <button class="cta" data-act="dismiss">返回${title(selected)}</button>`],
  stage:['结构升级',`<div class="sun"><img src="${stars[3]}" alt=""><strong>Ⅲ　第三壳层<small>绛色旋流</small></strong></div>
    <p>下一项研究将触发第三壳层建造。完成建造后启用这项研究。</p>
    ${row('已研究','3 / 4 项')}${row('当前结构','Ⅱ　金色潮汐')}${row('下一阶段','Ⅲ　绛色旋流')}
    <button class="cta" data-act="dismiss">返回科技树</button>`],
  compare:['整机对照',`<p>当前研究方案的额定值</p>${row('氦发电','15,360 mB / 批')}${row('氧发电','13,824 mB / 批')}${row('发电算力','1,024 CWU/t')}${row('合成算力','1,024 CWU/t')}${row('氘、氚合成用时','100 刻 / 批')}${row('合成等离子体用量','4,096 mB / 批')}<button class="cta" data-act="dismiss">返回科技树</button>`],
  recipe:[title(selected),`<p>完成以下作业后，再核对本机的观测数据。</p>${req[selected]?row(words['gate.'+req[selected][0]],req[selected][1]+' / '+req[selected][2]+' 批'):''}<button class="cta" data-act="dismiss">返回科技树</button>`],
  return:['离开科研工作台',`<p>当前为交互设计稿。所有数据均来自示例，未连接游戏存档。</p><button class="cta" data-act="restart">回到初始画面</button><button class="row" data-act="dismiss">继续预览</button>`]
 };
 const [name,body]=pages[action];
 popup.innerHTML=`<button class="quit" data-act="dismiss" aria-label="关闭">${icon('close')}</button><h2>${name}</h2>${body}`;
 popup.showModal();
 if(action==='search'){
  const input=popup.querySelector('input');
  input.oninput=()=>{
   const results=ids.filter(id=>(title(id)+names[id[0]]).includes(input.value.trim()));
   $('matches').innerHTML=results.map(id=>`<button class="row" data-node="${id}" style="color:${color(id)}">${icon(id)}${title(id)}<span>${label[state(id)]}</span></button>`).join('')||'<p>未找到匹配的科技</p>';
  };
  input.onkeydown=e=>{if(e.key==='Enter'&&!e.isComposing)$('matches').querySelector('button')?.click()};
  input.oninput();input.focus();
 }
}
function scaleMap(z,x=0,y=0){
 const k=Math.min(2.2,Math.max(1,z));
 dx=x-(x-dx)*k/zoom;dy=y-(y-dy)*k/zoom;zoom=k;project();
}
function immersive(){
 const full=app.classList.toggle('immersive');
 const button=document.querySelector('[data-act="focus"]');
 button.innerHTML=icon(full?'exit_fullscreen':'fullscreen');button.setAttribute('aria-pressed',full);
 project();
}
$('points').onclick=()=>openPanel('rules');
app.addEventListener('click',e=>{
 const b=e.target.closest('button');if(!b)return;
 const {node,lane,act}=b.dataset;
 if(node){const elsewhere=!b.classList.contains('node');popup.close();pick(node,elsewhere);if(elsewhere)$('n'+node).focus({preventScroll:true});return}
 if(lane){
  filter=filter===lane?'all':lane;reset();
  pick(active(selected)&&selected!=='x'||filter==='all'?selected:({g:'g2',c:'c2',s:'s1'})[lane]);
  if(e.detail===0)document.querySelector('[data-lane="'+lane+'"]').focus();
  return;
 }
 switch(act){
  case 'dismiss':popup.close();break;
  case 'restart':location.reload();break;
  case 'motion':b.setAttribute('aria-pressed',app.classList.toggle('still'));b.title=app.classList.contains('still')?'恢复动态效果':'减少动态效果';break;
  case 'path':showPath=!showPath;b.setAttribute('aria-pressed',showPath);graph();break;
  case 'focus':immersive();break;
  case 'in':scaleMap(zoom+.2);break;
  case 'out':scaleMap(zoom-.2);break;
  case 'reset':reset();break;
  default:if(act)openPanel(act);
 }
});
popup.onclick=e=>{
 const rect=popup.getBoundingClientRect();
 if(e.target===popup&&(e.clientX<rect.left||e.clientY<rect.top||e.clientX>rect.right||e.clientY>rect.bottom))popup.close();
};
document.addEventListener('keydown',e=>{
 if(popup.open||e.ctrlKey||e.metaKey||e.altKey)return;
 if(e.key==='/'){e.preventDefault();openPanel('search')}
 if(e.key==='Escape'){
  if(app.classList.contains('immersive'))immersive();
  else if(zoom!==1)reset();
  else if(filter!=='all'){filter='all';paint()}
  else openPanel('return');
 }
 const dir={ArrowLeft:[-1,0],ArrowRight:[1,0],ArrowUp:[0,-1],ArrowDown:[0,1]}[e.key];
 if(!dir)return;
 e.preventDefault();
 const [x,y]=pos(selected),cost=id=>{
  const [u,v]=pos(id),along=(u-x)*dir[0]+(v-y)*dir[1],aside=Math.abs((u-x)*dir[1]-(v-y)*dir[0]);
  return along>0?along+aside*2.4:Infinity;
 };
 const next=ids.filter(active).sort((a,b)=>cost(a)-cost(b))[0];
 if(next&&isFinite(cost(next))){pick(next,true);$('n'+next).focus({preventScroll:true})}
});
view.addEventListener('wheel',e=>{
 e.preventDefault();const b=view.getBoundingClientRect();
 scaleMap(zoom+(e.deltaY<0?.15:-.15),(e.clientX-b.left-b.width/2)/scale/fit,(e.clientY-b.top-b.height/2)/scale/fit);
},{passive:false});
let drag=null;
view.onpointerdown=e=>{
 if(e.button||e.target.closest('button'))return;
 view.setPointerCapture(e.pointerId);drag=[e.clientX,e.clientY,dx,dy];view.classList.add('drag');
};
view.onpointermove=e=>{
 if(!drag)return;
 dx=drag[2]+(e.clientX-drag[0])/scale/fit;dy=drag[3]+(e.clientY-drag[1])/scale/fit;project();
};
view.onlostpointercapture=()=>{drag=null;view.classList.remove('drag')};
view.onpointercancel=()=>{if(drag){dx=drag[2];dy=drag[3];project()}};
view.ondblclick=e=>{
 const n=e.target.closest('[data-node]');
 if(!n||zoom>1){reset();return}
 zoom=1.55;pick(n.dataset.node,true);
};
