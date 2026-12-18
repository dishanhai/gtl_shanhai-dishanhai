
'use strict'
const $=sel=>document.querySelector(sel), fmt=n=>n.toLocaleString('en-US')
const steps=['','Ⅰ','Ⅱ','Ⅲ','Ⅳ','Ⅴ','Ⅵ'], forms=['','赤焰初生','金色潮汐','绛色旋流','蓝色闭合场','双纬共振','双轴调谐']
const colors=['','#ff9560','#ffcb74','#ff98bf','#90daff','#c49eff','#d6ccff']
const layers=['','第一壳层','第二壳层','第三壳层','第四壳层','星环完备','星环重构']
const countAt=[0,0,1,4,7,10,13], gradeOf=n=>Math.floor((n+2)/3)+1
const branches={g:'恒星发电',c:'共享算力',s:'恒星合成',x:'星核调谐'}
const rows=[
 ['g1','内衬聚热',12,[],'氦、氧发电燃料',16384,15360,'mB','完成发电',260,1],
 ['g2','氦流回收',36,['g1'],'氦发电燃料',15360,14848,'mB','氦发电',180,4],
 ['g3','氧流回收',36,['g1'],'氧发电燃料',15360,14848,'mB','氧发电',80,4],
 ['g4','双路回热',72,['g2','g3'],'氦、氧发电燃料',14848,14336,'mB'],
 ['c1','光路扩容',12,[],'两种模式共享算力',256,320,'CWU/t','装有发射仓时完工',273,1],
 ['c2','发电增算',36,['c1'],'发电共享算力',320,384,'CWU/t','完成发电',260,4],
 ['c3','合成增算',36,['c1'],'合成共享算力',320,384,'CWU/t','完成任一合成',13,4],
 ['c4','星环联算',72,['c2','c3'],'两种模式共享算力',384,448,'CWU/t'],
 ['s1','网架约束',12,[],'氘、氚合成耗时',100,90,'刻','合成氘或氚',12,1],
 ['s2','氘分离',36,['s1'],'氘合成耗时',90,80,'刻','合成氘',10,4],
 ['s3','氚分离',36,['s1'],'氚合成耗时',90,80,'刻','合成氚',2,4],
 ['s4','等离子回用',72,['s2','s3'],'氘、氚合成等离子体',4096,3584,'mB'],
 ['x','星核调谐',144,['g4','c4','s4'],'可选调谐方案',0,3,'种']
].map(([id,name,cost,pre,benefit,from,to,unit,gate,qty,req])=>({id,name,cost,pre,benefit,from,to,unit,gate,qty,req,branch:id[0]}))
const get=id=>rows.find(n=>n.id===id)
const profiles={off:['关闭','保留三路研究成果'],g:['节料','发电燃料再减 1,024 mB / 批'],c:['增算','共享算力再加 64 CWU/t'],s:['提速','氘、氚合成再减 8 刻 / 批']}
const scenes={normal:'Ⅲ  ·  临近防护',fresh:'Ⅰ  ·  首次研究',material:'施工缺料',blocked:'放置受阻',supply:'配方核对',short:'观测数据不足',locked:'前置未完成',read:'仅可查看',offline:'等待同步',last:'Ⅴ  ·  最终研究',full:'Ⅵ  ·  调谐'}
const extra={
 arrow:'M4 12h16m-6-6 6 6-6 6',next:'m9 5 7 7-7 7',prev:'m15 5-7 7 7 7',
 sound:'M3 9h4l5-4v14l-5-4H3zM16 8q4 4 0 8m3-11q7 7 0 14',
 mute:'M3 9h4l5-4v14l-5-4H3zM16 9l6 6m0-6-6 6',
 tree:'M12 15v4m0-4-8-4V7m8 8 8-4V7M12 15V6M2 3h4v4H2zM10 2h4v4h-4zM18 3h4v4h-4zM10 19h4v4h-4z',
 safe:'M12 2 3 6v6q0 6 9 10 9-4 9-10V6zM7 12l3 3 7-7',expand:'M9 3H3v6m12-6h6v6M9 21H3v-6m12 6h6v-6',
 sky:'M9 3l2 6 6 2-6 2-2 6-2-6-6-2 6-2zM19 1v6m-3-3h6m-3 11v8m-4-4h8',
 gears:'M3 6h3m5 0h10M3 18h10m5 0h3M3 12h11m5 0h2M6 4h4v4H6zM14 10h4v4h-4zM13 16h4v4h-4z',
 help:'M12 22A10 10 0 1 1 12 2a10 10 0 1 1 0 20M9 9a3 3 0 1 1 4 3l-1 1v1m0 3v.1',
 scope:'M12 21a9 9 0 1 1 0-18 9 9 0 1 1 0 18M12 1v5m0 12v5M1 12h5m12 0h5M12 9a3 3 0 1 1 0 6 3 3 0 1 1 0-6',
 pause:'M8 5v14M16 5v14',play:'M6 4l13 8-13 8z',minus:'M4 12h16'
}
function ico(id){return '<span class="ico" aria-hidden="true">'+(atlas.icon[id]||`<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.65" stroke-linecap="round" stroke-linejoin="round"><path d="${extra[id]}"/></svg>`)+'</span>'}
const btn=(label,cmd,cls='ghost',disabled=false)=>`<button class="${cls}" data-cmd="${cmd}" ${disabled?'disabled':''}>${label}</button>`
const tool=(id,title,cmd)=>`<button aria-label="${title}" title="${title}" data-cmd="${cmd}">${ico(id)}</button>`
const pair=(label,value)=>`<div class="row"><span>${label}</span><span>${value}</span></div>`
const meter=(n,cls='')=>`<div class="track ${cls}"><i style="width:${Math.max(0,Math.min(100,n))}%"></i></div>`
const tabs=(labels)=>`<div class="tabs">${labels.map((label,i)=>btn(label,`tab:${i}`,S.tab===i?'on':'')).join('')}</div>`
const tag=(text,cls='')=>`<span class="kicker ${cls}">${text}</span>`
const sun=g=>`<span class="sun" style="--tint:${colors[g]}"><img src="${atlas.discs[g]}" alt="" draggable="false"></span>`
const unit=u=>`<span class="unit">${u}</span>`
const nextArrow=`<span class="arrow">${ico('arrow')}</span>`
let S,trail=[],skyLast=2,timer,toastTime,requested=false,frame=0
const offline=()=>S.scenario==='offline', readOnly=()=>S.scenario==='read'||offline()
function totals(){
 const h=id=>Number(S.have.has(id)),p=S.profile
 const fuel=16384-h('g1')*1024-h('g4')*512-(p==='g'?1024:0)
 const cwu=256+64*(h('c1')+h('c4')+(p==='c'))
 const time=100-h('s1')*10-(p==='s'?8:0)
 return [fuel-512*h('g2'),fuel-512*h('g3'),cwu+64*h('c2'),cwu+64*h('c3'),time-10*h('s2'),time-10*h('s3'),4096-h('s4')*512]
}
function defaultView(){return {pitch:-.6,yaw:.38,zoom:1.12}}
function reset(scenario='normal',page='home'){
 clearInterval(timer);clearTimeout(toastTime);$('#toast').textContent='';requested=false;trail=[]
 view=defaultView(); resetChart();ui.inspect=true;ui.focus=false;ui.frozen=false;ui.folds.clear()
 const last=['last','full'].includes(scenario)
 const ids=last?rows.slice(0,scenario==='full'?13:12).map(n=>n.id):scenario==='fresh'?[]:['g1','g2','g3','c1','s1','s2']
 const grade=gradeOf(ids.length)
 S={scenario,page,grade,tab:0,sky:S?.sky??3,techSky:3,motion:S?.motion??!matchMedia('(prefers-reduced-motion: reduce)').matches,sound:S?.sound??true,opaque:S?.opaque??false,
   have:new Set(ids),points:({last:228,full:84,short:8,fresh:612})[scenario]??84,profile:'off',mode:'发电',enabled:true,
   sel:last?'x':scenario==='locked'?'s3':scenario==='fresh'?'g1':'g4',branch:'all',job:null,preview:gradeOf(Math.min(13,ids.length+1)),view:'structure',part:0}
 S.batch=scenario==='supply'?null:totals()
 if(['material','blocked'].includes(scenario)){S.job={id:'g4',tick:28,max:60,state:scenario,target:4};S.page='upgrade'}
 if(['short','locked','last','full','read','fresh'].includes(scenario))S.page='tree'
 if(['supply','offline'].includes(scenario))S.page='home'
 if(S.page==='tree')randomSky()
 render()
}
function randomSky(){
 let options=[0,1,3].filter(n=>n!==skyLast)
 skyLast=S.techSky=options[Math.floor(Math.random()*options.length)]
}
function sound(id){
 if(!S.sound||!atlas.audio[id])return
 const a=new Audio(atlas.audio[id]);a.volume=.48;a.play().catch(()=>{})
}
function toast(msg){
 clearTimeout(toastTime);$('#toast').textContent=msg
 toastTime=setTimeout(()=>$('#toast').textContent='',2800)
}
function modal(title,html,footerHtml=btn('返回','close')){
 const d=$('dialog')
 d.innerHTML=`<div class="sideHead"><h2 id="modalTitle">${title}</h2>${tool('close','关闭','close')}</div>${html}<div class="options">${footerHtml}</div>`
 if(!d.open)d.showModal()
 d.scrollTop=0
}
function skyId(){return ['tree','upgrade'].includes(S.page)?S.techSky:S.sky}
const mark={done:'yes',ready:'plus',locked:'locked',short:'clock'}
const statuses={done:'已研究',ready:'可研究',short:'数据不足',locked:'待解锁'}
function quantity(n){return S.scenario==='fresh'?({g1:1,c1:1}[n.id]||0):['last','full'].includes(S.scenario)&&n.id==='s3'?6:n.qty}
function state(n){
 if(S.have.has(n.id))return 'done'
 if(!n.pre.every(id=>S.have.has(id))||n.gate&&quantity(n)<n.req)return 'locked'
 return S.points<n.cost?'short':'ready'
}
const target=()=>gradeOf(Math.min(13,S.have.size+1))
const period=()=>target()===S.grade?30:target()===6?100:target()===5?80:60
function reason(n){
 return n.pre.map(k=>`<div class="row"><span>${get(k).name}</span>${S.have.has(k)?`<span class="mint">${ico('yes')} 已研究</span>`:btn('查看前置 '+ico('next'),'node:'+k,'link')}</div>`).join('')+
 (n.gate?pair(n.gate,`<span class="${quantity(n)>=n.req?'mint':'amber'}">${quantity(n)>=n.req?ico('yes'):''} ${quantity(n)} / ${n.req} 批</span>`):'')
}
function gain(n){
 return `<div class="gain"><div class="bar"><span>${n.benefit}</span><strong class="tone">${n.to>n.from?'+':'−'}${fmt(Math.abs(n.to-n.from))} ${n.unit}</strong></div>
 <div class="bar"><span class="value">${fmt(n.from)}</span><span class="muted">${ico('arrow')}</span><span class="value tone">${fmt(n.to)}</span>${unit(n.unit)}</div></div>`
}
function cta(n){
 if(readOnly())return btn('仅可查看 · 需负责人操作','','ghost',true)
 if(S.job)return btn('查看「'+get(S.job.id).name+'」进度','go:upgrade','primary')
 if(!S.enabled)return btn('先开启工作许可','go:control','primary')
 if(state(n)==='done')return btn('对照整机参数','compare')
 if(state(n)==='short')return btn('还需 '+(n.cost-S.points)+' 点 · 获取方法','rules','primary')
 if(state(n)==='locked'){
  const k=n.pre.find(id=>!S.have.has(id))
  return k?btn('先查看「'+get(k).name+'」','node:'+k,'primary'):btn('查看所需作业','go:job:3','primary')
 }
 return btn((target()>S.grade?'研究并升级':'研究')+'「'+n.name+'」'+nextArrow,'review','primary')
}
function tuning(){
 return `<div class="stack">${Object.entries(profiles).map(([id,[label,hint]])=>`<button data-cmd="tune:${id}" class="ghost wide" style="justify-content:space-between;${S.profile===id?'border-color:var(--mint);color:var(--mint)':''}" ${readOnly()?'disabled':''}><span style="text-align:left">${label}<br><small>${hint}</small></span>${ico(S.profile===id?'yes':'next')}</button>`).join('')}<p>任选一项，可免费切换或关闭。下一批生效。</p></div>`
}
const materialNames=['外层装甲','板缘框架','反射内衬','信标灯','五边形枢纽','星核网架']
const bills={2:[19623,6287,22084,1025,1440,32],3:[9562,3063,10881,716,709,16],4:[3981,2017,5050,481,283,10]}
const changes=['','金红色长弧从光球升起，第一壳层和光笼就位。','明亮的金色纬带从赤道推向两极。','差速粒流将纬带卷入三股旋涡。','蓝白回流自两极合拢，完工后星核与耀斑受控。','两道金色纬纹向外扩散，主环和双纬环同步展开。','斜向场线依次切入，双斜环与两极平台完成装配。']
const jobName=()=>({material:'缺料停工',running:S.enabled?'施工中':'暂停 · 许可关闭',paused:'已暂停',blocked:'放置受阻'}[S.job?.state])
const supplyText='先从主机物品输入仓分段取料，再按主手、副手、快捷栏、背包的顺序，从已授权的 AE 网络补足。只取现货，不自动下单。'
function progressPanel(){
 const j=S.job
 if(!j)return ''
 const held=j.state!=='running'||!S.enabled
 return `<div class="stack highlight"><div class="bar"><h3>${get(j.id).name}</h3><strong class="${held?'amber':'mint'}">${jobName()}</strong></div>
 <div id="progress">${meter(j.tick/j.max*100)}<div class="bar"><small>${j.tick} / ${j.max} 刻</small><small>余 ${((j.max-j.tick)/20).toFixed(2)} 秒</small></div></div>
 ${held?`<p>${j.state==='material'?'本段缺少反射内衬 × 126。请补充输入仓或已绑定的 AE 网络。':j.state==='blocked'?'请检查施工位置、领地与放置权限。':'已保留进度。'}维护机已归位。</p>`:''}
 ${S.enabled?btn(ico(held?'play':'pause')+(held?(j.state==='material'?'模拟补料并继续':j.state==='blocked'?'模拟解除拦截并继续':'继续升级'):'暂停升级'),held?'resume':'pause','ghost wide'):btn('查看工作许可','go:control')}</div>`
}
const canvasTag=()=>'<canvas class="scene" tabindex="0" aria-label="可拖动旋转模型，滚轮缩放，按 R 复位"></canvas>'
let canvas,draw,view=defaultView(),clock=3.5,previousTime
function paint(){
 if(!canvas||!canvas.isConnected||!draw)return
 const w=canvas.clientWidth,h=canvas.clientHeight
 if(!w||!h)return
 const obs=S.page==='observe'||S.page==='home',j=S.job,live=!obs&&j&&j.target>S.grade&&j.target===S.preview
 const level=obs?(S.part||S.grade):S.preview
 const now=performance.now()
 if(previousTime&&S.motion&&!ui.frozen)clock+=Math.min(150,now-previousTime)/3600
 previousTime=now
 const t=clock,scale=Math.min(1.45,1120/Math.max(w,h))
 draw({mode:obs?S.view:S.tab===1?'disc':'structure',t,level,grade:live?S.grade:level,
  profile:level===6?S.profile:'off',isolate:obs&&S.part>0,progress:live?j.tick/j.max:1,working:live&&j.state==='running'&&S.enabled,
  width:Math.round(w*scale),height:Math.round(h*scale),...view})
 if($('#zoom'))$('#zoom').textContent=Math.round(view.zoom*100)+'%'
}
function attach(){
 cancelAnimationFrame(frame)
 const c=$('.scene')
 if(!c)return
 if(!draw){
  try{draw=viewer(c);canvas=c}
  catch{c.outerHTML=`<div class="fallback">${sun(S.page==='upgrade'?S.preview:S.grade)}<p>当前仅显示恒星静帧。三维观测需要 WebGL 2。</p></div>`;return}
 }else c.replaceWith(canvas)
 let start
 canvas.onpointerdown=e=>{canvas.focus({preventScroll:true});start=[e.clientX,e.clientY,view.yaw,view.pitch];canvas.setPointerCapture(e.pointerId)}
 canvas.onpointermove=e=>{if(!start)return;view.yaw=start[2]+.008*(e.clientX-start[0]);view.pitch=Math.max(-1.44,Math.min(1.44,start[3]+.008*(e.clientY-start[1])));paint()}
 canvas.onpointercancel=()=>{if(start){view.yaw=start[2];view.pitch=start[3];paint()}start=null}
 canvas.onpointerup=canvas.onlostpointercapture=()=>start=null
 canvas.onwheel=e=>{e.preventDefault();zoom(e.deltaY<0?1:-1)}
 paint()
 let prev=0
 function loop(t){if(t-prev>65){paint();prev=t}frame=requestAnimationFrame(loop)}
 if(S.motion&&!ui.frozen)frame=requestAnimationFrame(loop)
}
function zoom(n){view.zoom=Math.max(.75,Math.min(4,view.zoom*1.12**n));paint()}


const dialog=$('dialog')
function compare(){
 const labels=['氦发电燃料','氧发电燃料','发电算力','合成算力','氘合成耗时','氚合成耗时','合成等离子体']
 modal('整机对照',`<p>左侧为本批锁定值，右侧为下一适用批次。</p>${totals().map((v,i)=>pair(labels[i],`<span class="number">${S.batch?fmt(S.batch[i]):'—'}　→　<span class="${S.batch?.[i]===v?'':'mint'}">${fmt(v)}</span></span> ${['mB','mB','CWU/t','CWU/t','刻','刻','mB'][i]}`)).join('')}<p>该表汇总各配方规则。合成燃料仅指氘、氚配方。</p>`)
}
function review(){
 const n=get(S.sel)
 if(readOnly()||!S.enabled||S.job||state(n)!=='ready')return
 modal('确认研究 · '+n.name,`<div class="stack">${gain(n)}
 ${pair('观测数据',fmt(S.points)+'　→　'+fmt(S.points-n.cost))}
 <p>${target()>S.grade?layers[target()]+' · '+period()/20+' 秒。'+(bills[target()]?supplyText+'缺料时暂停，保留已建部分。':'由已有结构展开。'):'普通研究 · 1.5 秒。'}
 开工锁定费用，完工扣点，不可退还。下一适用批次生效。</p></div>`,btn('取消','close')+btn('确认研究','start','primary'))
}
function send(fn){
 if(requested)return
 requested=true
 const session=S
 modal('等待模拟回执','<p>正在核对本机状态…</p>','')
 setTimeout(()=>{
  if(S!==session)return
  requested=false;dialog.close()
  if(readOnly()){toast('仅可查看');return}
  fn();render()
 },400)
}
function run(){
 clearInterval(timer)
 timer=setInterval(()=>{
  const j=S.job
  if(!j||j.state!=='running'){clearInterval(timer);return}
  if(!S.enabled)return
  if(++j.tick>=j.max){
   clearInterval(timer)
   S.grade=j.target;S.have.add(j.id);S.points-=get(j.id).cost;S.job=null;S.preview=S.grade
   if(j.id==='x'&&S.page==='upgrade'){S.page='tree';S.sel='x';ui.inspect=true;randomSky();fitChart()}
   sound(j.id);render()
   toast('模拟完工 · '+get(j.id).name+'　'+(j.target===4?'防护已启用':'下一适用批次生效'))
   return
  }
  const p=$('#progress')
  if(p){
   p.querySelector('i').style.width=(100*j.tick/j.max)+'%'
   const [a,b]=p.querySelectorAll('small')
   a.textContent=j.tick+' / '+j.max+' 刻';b.textContent='余 '+((j.max-j.tick)/20).toFixed(2)+' 秒'
  }
  if((!S.motion||ui.frozen)&&j.tick%6===0)paint()
 },50)
}
function render(){
 const focus=document.activeElement?.dataset.cmd
 const sky=atlas.skies[skyId()]
 $('#sky').style.backgroundImage=sky?'url("'+sky+'")':'none'
 setClasses()
 chrome()
 $('main').className=S.page
 $('main').innerHTML=({home,tree:tech,upgrade,observe})[S.page]?.()??workPage()
 attach(); attachChart()
 if(focus&&!dialog.open)document.querySelector(`[data-cmd="${CSS.escape(focus)}"]`)?.focus({preventScroll:true})
}
function go(page,tab=0){
 if(page!==S.page){ui.inspect=true;ui.focus=false;ui.frozen=false}
 if(page==='home'){S.part=0;S.view='structure'}
 if(page!==S.page)trail.push({page:S.page,tab:S.tab,preview:S.preview,scroll:scrollY,focus:document.activeElement?.dataset.cmd,
  part:S.part,subject:S.view,view:{...view}})
 if(page==='tree'&&S.page!=='tree'){
  fitChart()
  randomSky()
  if(S.page==='home'){
   S.sel=S.job?.id??rows.find(n=>state(n)==='ready')?.id??(S.grade===6?'x':S.sel)
   S.branch='all'
  }
 }
 if(page==='upgrade')S.preview=S.job?.target??target()
 if(page==='observe'){S.part=0;S.view='structure'}
 S.page=page;S.tab=tab;view=defaultView()
 render();scrollTo(0,0)
}
function back(){
 if(dialog.open){dialog.close();return}
 if(ui.focus){ui.focus=false;render();return}
 ui.inspect=true
 const last=trail.pop()
 if(!last&&S.page==='home'){nativePanel();return}
 if(last?.page==='tree'&&S.page!=='tree')randomSky()
 S.page=last?.page||'home';S.tab=last?.tab||0;S.preview=last?.preview??target()
 S.part=last?.part||0;S.view=last?.subject||'structure';view=last?.view??defaultView()
 render();scrollTo(0,last?.scroll||0)
 if(last?.focus)$(`[data-cmd="${CSS.escape(last.focus)}"]`)?.focus({preventScroll:true})
}
function nativePanel(){
 modal('GT 原面板 · 入口预演','<p>正式终端会在这里返回原生槽位。此稿不访问背包或存档。按 F6 可回到上次查看的位置。</p>',btn('返回终端','close','primary'))
}
function dispatch(cmd){
 const [act,arg,num]=cmd.split(':')
 if(requested)return
 sound(({branch:'branch',review:'review',start:'submit',close:'cancel',back:'back',node:'move'})[act]||(cmd==='go:tree'?'enter':'select'))
 if(chromeAction(act,arg,num)||chartAction(act,arg))return
 if(act==='w'){
  ui.inspect=true
  const prev={page:S.page,tab:S.tab,preview:S.preview,scroll:scrollY,focus:cmd,part:S.part,subject:S.view,view:{...view}}
  workAction(cmd)
  if(innerWidth<840&&['ask','select','source','part','recipe'].includes(arg))$('main aside')?.scrollIntoView()
  if(prev.page!==S.page||prev.tab!==S.tab)trail.push(prev)
  return
 }
 if(act==='go'){
  if(dialog.open)dialog.close()
  if(S.page==='upgrade'&&arg==='tree'&&trail.at(-1)?.page==='tree'){back();return}
  if(S.page==='tree'&&arg==='job'&&num==='3'){
   S.work={scenario:S.scenario,port:3,source:6,part:0,recipe:({s1:2,s2:2,s3:3,g3:1,c3:2})[S.sel]??0}
  }
  go(arg,+num||0);return
 }
 if(act==='back'){back();return}
 if(act==='close'){dialog.close();return}
 if(act==='native'){nativePanel();return}
 if(act==='readings'){modal('GT 原始读数 · 样例',offline()?'<p>等待读数</p>':pair('主机坐标','2690, 165, 2560')+pair('正面','东')+pair('工作许可',S.enabled?'开':'关')+pair('已选模式',S.mode)+pair('开批配方',S.batch?'氦等离子体发电':'无')+pair('已用刻',S.batch?'96 / 160':'—'));return}
 if(act==='rules'){
  modal('研究规则','<div class="stack"><p>本机每推进 200 个有效工作刻积累 1 点观测数据。余数跨批保留。等待、停机或仅球壳转动时不增加。</p><p>三条支路都能完成。仅内置两种发电、三种合成配方计入批数。研究不额外消耗算力或恒星研究点。</p><p>第 1、4、7、10、13 项研究分别触发Ⅱ到Ⅵ级建设，其他研究用时 1.5 秒。工作暂停会保留进度。</p><p class="amber">Ⅳ级完工前，请避开星核与耀斑。创造模式距星心不足 16 格会立即死亡。</p></div>')
  return
 }
 if(act==='supplyInfo'){
  modal('供料与退回',`<div class="stack"><p>${supplyText}</p><p>GTLCore 与山海终极终端需开启 AE 模式。AE 无线终端需在范围内且电量充足。</p><p>若放置遭拦截，当前方块退回原槽或原网络。无法退回时先尝试放入负责人背包，再放到主机前。已消耗的无线电量不退。</p></div>`);return
 }
 if(act==='review'){review();return}
 if(act==='compare'){compare();return}
 if(act==='reset'){reset(S.scenario,S.page);return}
 if(act==='start'){
  send(()=>{
   if(!S.enabled||S.job||state(get(S.sel))!=='ready'){toast('状态变化，请重新核对');return}
   S.job={id:S.sel,tick:0,target:target(),max:period(),state:'running'}
   if(S.page!=='upgrade')go('upgrade')
   S.preview=S.job.target;run()
  });return
 }
 if(act==='pause'||act==='resume'){
  if(!S.job||readOnly())return
  S.job.state=act==='pause'?'paused':'running'
  if(act==='resume')run()
 }
 if(act==='tune'){
  if(S.profile===arg||readOnly())return
  modal('切换调谐 · '+profiles[arg][0],`<p>${profiles[arg][1]}。免费切换，下一批生效，本批保持原方案。</p>`,btn('取消','close')+btn('确认切换','accept:'+arg,'primary'));return
 }
 if(act==='accept'){
  send(()=>{if(S.have.has('x')){S.profile=arg;sound('tune_'+arg);toast('调谐 · '+profiles[arg][0]+'　下一批生效')}});return
 }
 if(act==='sky'){if(['tree','upgrade'].includes(S.page))skyLast=S.techSky=(S.techSky+1)%4;else S.sky=(S.sky+1)%4}
 if(act==='sound')S.sound=!S.sound
 if(act==='motion')S.motion=!S.motion
 if(act==='grade'){ui.inspect=true;view=defaultView();if(S.page!=='upgrade')go('upgrade');S.preview=+arg}
 if(act==='node'){
  ui.inspect=true;ui.focus=false;S.sel=arg
  if(S.branch!=='all')S.branch=arg==='x'?'all':arg[0]
 }
 if(act==='branch'){
  fitChart()
  ui.inspect=true;S.branch=arg
  if(arg!=='all')S.sel=(rows.find(n=>n.branch===arg&&state(n)==='ready')||get(arg+'1')).id
 }
 if(act==='view'||act==='tab'){S.tab=+arg;ui.inspect=true}
 if(act==='polar'){go('observe');S.view='polar';view={pitch:0,yaw:0,zoom:1.12}}
 if(act==='focus'){ui.frozen=false;S.part=+arg<5?+arg:0;S.view=+arg===5?'star':'structure';view=defaultView()}
 if(act==='zoom'){zoom(+arg);return}
 if(act==='restore'){view=S.view==='polar'?{pitch:0,yaw:0,zoom:1.12}:defaultView();paint();return}
 render()
 if(act==='node'&&innerWidth<840)$('.details')?.scrollIntoView({block:'start'})
}
document.addEventListener('click',e=>{
 const b=e.target.closest('[data-cmd]')
 if(b&&!b.disabled)dispatch(b.dataset.cmd)
 if(b?.dataset.id&&e.detail>0)chartPick(b.dataset.id)
})
document.addEventListener('change',e=>{if(e.target.matches('footer select'))reset(e.target.value,S.page)})
dialog.addEventListener('cancel',e=>{if(requested)e.preventDefault()})
document.addEventListener('keydown',e=>{
 if(e.target.matches('select')&&e.key!=='Escape')return
 if(!dialog.open&&!requested&&(chartKey(e)||chromeKey(e)))return
 if(e.ctrlKey||e.altKey||e.metaKey||e.target.matches('input'))return
 if(e.key==='F6'){e.preventDefault();if(!requested)dialog.open?dialog.close():nativePanel();return}
 if(dialog.open||requested)return
 const k=e.key.toLowerCase()
 if(k==='escape'){e.preventDefault();dispatch('back')}
 if(k==='g')dispatch('readings')
 if(['observe','home','upgrade'].includes(S.page)){
  if(k==='r')dispatch('restore')
  if(k==='i'&&S.page==='observe')dispatch('tab:'+(S.tab===1?0:1))
  if(k==='pageup'||k==='pagedown'){e.preventDefault();zoom(k==='pageup'?1:-1)}
  if(S.page!=='upgrade'&&['arrowright','arrowleft'].includes(k)){
   const ids=[0,...[1,2,3,4].filter(j=>j<=S.grade),5]
   dispatch('focus:'+ids[(ids.indexOf(S.view==='star'?5:S.part)+(k==='arrowright'?1:-1)+ids.length)%ids.length])
  }
 }
 if(S.page==='tree'&&k.startsWith('arrow')&&!offline()){
  e.preventDefault()
  const list=[...document.querySelectorAll('.node')],current=$('.node.selected')
  const pos=b=>[parseFloat(b.style.getPropertyValue('--x')),parseFloat(b.style.getPropertyValue('--y'))]
  const [x,y]=pos(current),[vx,vy]=({arrowright:[1,0],arrowleft:[-1,0],arrowup:[0,-1],arrowdown:[0,1]})[k]
  const score=b=>{const [a,d]=pos(b),delta=(a-x)*vx+(d-y)*vy;return delta<=0?Infinity:delta+2*Math.abs((a-x)*vy+(d-y)*vx)}
  const dest=list.sort((a,b)=>score(a)-score(b))[0]
  if(isFinite(score(dest))){
   dispatch(dest.dataset.cmd)
   if(chart.zoom>1.01||chart.x||chart.y)centerNode()
   $('.node.selected').focus({preventScroll:true})
  }
 }
})
addEventListener('resize',()=>paint())
reset()
