'use strict'
let chart,pan
const fitChart=()=>{chart.x=0;chart.y=0;chart.zoom=1}
function resetChart(){chart={map:'star',path:true,left:true,query:''};fitChart()}
function researchHead(){
 const heading=`<div class="titleBlock">${emblem()}<div><h1 class="gold">千载星辰 · 科研工作台</h1><small>${offline()?'等待同步':`结构 ${steps[S.grade]}　/　${forms[S.grade]}　·　已研究 ${S.have.size} / 13${readOnly()?'　·　仅可查看':''}`}</small></div></div>`
 const search=`<div class="searchBox"><label>${ico('search')}<input type="search" aria-label="搜索科技" autocomplete="off" placeholder="搜索科技" maxlength="24"></label><div id="matches" hidden></div></div>`
 return heading+(offline()?'':counters()+search)+`<div class="tools">${cell('immersion',ui.focus?'退出沉浸':'沉浸','immerse')}${btn(ico('back')+'返回','back','ghost')}</div>`
}
function researchDock(){
 if(offline())return btn('返回','back')
 return cell('navigation','分支','bough',chart.left?'lit':'')+
  cell('workbench_panels','详情','pane',ui.inspect?'lit':'')+cell('fit','全局','fit')+cell('locate','下一项','nextTech')+
  cell('link','路径','links',chart.path?'lit':'')+cell('render','特效','motion',S.motion?'lit':'')+
  tool('minus','缩小','chartZoom:-1')+`<span class="ratio">100%</span>`+tool('plus','放大','chartZoom:1')
}
function researchRail(){
 const stats=totals()
 const side=['全部支路','恒星发电','共享算力','恒星合成']
 const info=['三路汇合 · 星核调谐','氦　'+fmt(stats[0])+' mB','发电　'+stats[2]+' CWU/t','氘　'+stats[4]+' 刻']
 const groups=['all','g','c','s'].map((b,i)=>{
  const a=rows.filter(n=>!i||n.branch===b),done=a.filter(n=>S.have.has(n.id)).length
  return `<button data-cmd="branch:${b}" class="route ${S.branch===b?'lit':''}" style="--tone:var(--route-${b})">
   <span class="bar"><span>${ico(['sl-chart','g1','c1','s1'][i])} ${side[i]}</span><small>${done}/${a.length}</small></span>
   ${meter(100*done/a.length)}<small>${info[i]}</small></button>`
 }).join('')
 const left=`<div class="mapRail"><div class="panel branches"><h3>${sl('navigation')} 研究支路</h3>${groups}</div>`
 const stage=target(),label=stage>S.grade?'下一阶段':'当前结构'
 const upcoming=Math.min(6,S.grade+1)
 const need=countAt[upcoming]-S.have.size
 return left+`<div class="panel nextPhase">
 <div class="bar"><h3>${S.job?'升级工单':need>0?'下一阶段':label}</h3><small>${S.job?jobName():need>0?'还需 '+need+' 项':'已完成'}</small></div>
 <button class="stellar" data-cmd="go:upgrade">${sun(upcoming)}<span><strong>${steps[upcoming]} ${layers[upcoming]}</strong><small>${forms[upcoming]}</small></span></button>
 ${btn('结构升级'+ico('next'),'go:upgrade','ghost wide')}</div></div>`
}
// The angular and engineering views share the same prerequisites, selection and cost ledger.
function points(){
 const map={x:chart.map==='star'?[50,51]:[90,47]}
 for(const [i,b] of ['g','c','s'].entries()){
  const row=15.5+i*31.5
  const points=chart.map==='star'?[
   [[50,7.6],[30,19],[70,19],[50,31.5]],
   [[8,76],[13,50],[32.5,86],[31,60]],
   [[92,76],[67.5,86],[87,50],[69,60]]
  ][i]:[[9,row],[35,row-8],[35,row+8],[60,row]]
  points.forEach((v,i)=>map[b+(i+1)]=v)
 }
 return map
}
function chartGrid(){
 if(chart.map==='line')return `<g class="axes"><path d="M3 32H97M3 65H97"/></g>`
 const angles=Array.from({length:120},(_,i)=>`<path transform="rotate(${3*i})" d="M0 -44v${i%10===0?1.65:i%5===0?1.1:.45}"/>`).join('')
 return `<g class="axes" transform="translate(50,51)">
 <ellipse rx="47" ry="44" stroke-dasharray=".4 .6"/>
 <ellipse rx="45" ry="42"/>
 <ellipse rx="37" ry="35" stroke-dasharray=".6 1.3"/>
 <ellipse rx="21" ry="19.5"/>
 <ellipse rx="11" ry="10.2" stroke-dasharray=".33 .8"/>
 <path d="M-48 -26L48 26M48 -26L-48 26M0 -47V46"/>
 <g transform="scale(1.067 1)">${angles}</g></g>`
}
function graph(){
 const xy=points(),chain=new Set(),star=chart.map==='star'
 function parents(id){chain.add(id);get(id).pre.forEach(parents)}
 parents(S.sel)
 let wires='',nodes=''
 for(const n of rows){
  const [x,y]=xy[n.id],branch=n.branch,st=state(n),dim=S.branch!=='all'&&branch!=='x'&&S.branch!==branch
  const selected=n.id===S.sel
  for(const dep of n.pre){
   const [sx,sy]=xy[dep],met=S.have.has(dep),key=dep[0]
   const hot=chart.path&&chain.has(n.id)
   const stroke=hot?met?'#9ce7fa':'#edb888':met?'var(--route-'+key+')':'#738ca8'
   const mid=(sx+x)/2
   const d=star?`M${sx} ${sy}L${x} ${y}`:`M${sx} ${sy}C${mid} ${sy} ${mid} ${y} ${x} ${y}`
   const dx=star?x-sx:(x-sx)*.75,dy=star?y-sy:(y-sy)*1.5
   const angle=Math.atan2(dy,dx)*180/Math.PI
   const arrowY=star&&dep==='g4'?sy+.65*dy:(sy+y)/2
   const op=S.branch!=='all'&&S.branch!==key?.19:hot?1:met?.82:.56
   wires+=`<g style="color:${stroke};opacity:${op}"><path d="${d}" class="${hot?'litWire':''}" ${met?'':'stroke-dasharray="4 5"'}/>
   <polyline points="-.52,-.44 .18,0 -.52,.44" transform="translate(${mid},${arrowY}) rotate(${angle})" /></g>`
  }
  const shape=n.id==='x'?'core':n.id.endsWith('4')?'oct':'hex'
  const path=shape==='core'?'<circle cx="16" cy="16" r="15.3"/>':shape==='oct'?'<path d="M10 1.8H22L30.2 10V22L22 30.2H10L1.8 22V10Z"/>':'<path d="M31.4 16 23.7 29.34H8.3L.6 16 8.3 2.66h15.4Z"/>'
  nodes+=`<button class="node ${shape} ${st} ${selected?'selected':''} ${dim?'dim':''}" style="--x:${x}%;--y:${y}%;--route:var(--route-${branch})" aria-label="${n.name}，${statuses[st]}" aria-pressed="${selected}" data-id="${n.id}" data-cmd="node:${n.id}">
   <span class="glyph" style="--plate:url(${atlas.plates[shape]})">
   <svg class="stroke" viewBox="0 0 32 32" aria-hidden="true">${path}
   ${selected?'<g class="halo"><path d="M8 -2.6H24L34.6 8V24L24 34.6H8L-2.6 24V8Z"/><circle cx="16" cy="16" r="19.7" stroke-dasharray="12 4 1 14"/></g>':''}</svg>
   ${n.id==='x'?sun(6):ico(n.id)}<span class="tag">${ico(mark[st])}</span></span><span class="label">${n.name}</span></button>`
 }
 return `<div class="mapView"><div class="graph ${chart.map}"><svg class="orbits" viewBox="0 0 100 100" preserveAspectRatio="none" aria-hidden="true">${chartGrid()}</svg>
 <svg class="wires" viewBox="0 0 100 100" preserveAspectRatio="none" aria-hidden="true">${wires}</svg>${nodes}</div></div>`
}
function detail(){
 const n=get(S.sel),st=state(n),built=st==='done',up=!built&&target()>S.grade
 const intro=n.branch==='g'?'减少每批等离子体用量，功率和时长不变。':n.branch==='c'?'所有发射仓共用，配方推进后的下一刻可用。':n.id==='x'?'完成三条支路后，可调整星核工作方式。':n.id==='s4'?'节省合成用等离子体，其他投入和产量不变。':'缩短合成时长，投入和产量不变。'
 const requestedJob=S.job?.id===n.id
 const stateText=requestedJob?jobName():statuses[st]
 const work=!built&&!S.job&&st!=='locked'?(up?`<button class="highlight bar" data-cmd="go:upgrade"><span>${sl('layers')}</span><span><strong>同步建造 · ${layers[target()]}</strong><small>${period()/20} 秒　${target()===4?'完工启用星核防护':target()<4?'需补充壳层材料':'无需新增方块'}</small></span>${ico('next')}</button>`:'<small>普通研究 · 1.5 秒，结构等级不变</small>'):''
 return `<aside class="panel details" style="--tone:var(--route-${n.branch})">
 <div class="bar"><span class="tone">${n.id==='x'?'三路汇合':branches[n.branch]}</span><span class="flag ${st}">${ico(mark[st])} ${stateText}</span></div>
 <div><div class="idRow">${ico(n.id)}<h2>${n.name}</h2></div><p>${intro}</p></div>
 ${built&&n.id==='x'?tuning():gain(n)+`<div><h3>研究条件</h3>${reason(n)}</div>`}
 ${work}
 <div class="actions">${built?'':pair('所需观测数据',`<strong class="gold">${n.cost} 点</strong>`)}${cta(n)}</div></aside>`
}
function tech(){
 if(offline())return workspace('科技树',[],'<h2>等待读取本机记录</h2>',btn('GT 原始读数','readings'))
 return `<div class="researchTabs tabs">${cell('chart','星域科技图','map:star',chart.map==='star'?'on':'')}${cell('network','工程架构图','map:line',chart.map==='line'?'on':'')}
 ${cell('layers','结构升级','go:upgrade')+cell('archive','整机对照','compare')+btn(ico('help')+'研究规则','rules','')}
 ${cell('locate','定位可研究项','nextTech','end')}</div>
 <div class="board ${chart.left?'':'noRail'}">${researchRail()}<section class="canvasWrap">
 ${graph()}<div class="legend">${Object.entries(statuses).map(([st,t])=>`<span class="flag ${st}">${ico(mark[st])} ${t}</span>`).join('')}</div></section>${detail()}</div>`
}
function placeChart(){
 const el=$('.graph');if(!el)return
 el.style.transform=`translate(${chart.x}px,${chart.y}px) scale(${chart.zoom})`
 $('.ratio').textContent=Math.round(100*chart.zoom)+'%'
}
function zoomChart(sign,e){
 const box=$('.mapView').getBoundingClientRect()
 const scale=Math.max(.7,Math.min(2.6,chart.zoom*(sign>0?1.16:1/1.16)))
 const ax=e?e.clientX-box.left-box.width/2:0,ay=e?e.clientY-box.top-box.height/2:0
 chart.x=ax-(ax-chart.x)*scale/chart.zoom;chart.y=ay-(ay-chart.y)*scale/chart.zoom
 chart.zoom=scale;placeChart()
}
function centerNode(){
 const el=$('.graph'),[x,y]=points()[S.sel]
 if(!el||innerWidth<640)return
 chart.zoom=1.42;chart.x=(.5-x/100)*el.offsetWidth*chart.zoom;chart.y=(.5-y/100)*el.offsetHeight*chart.zoom
 placeChart()
}
function attachChart(){
 pan=null
 const viewport=$('.mapView')
 if(!viewport)return
 placeChart()
 viewport.onwheel=e=>{if(innerWidth>=640){e.preventDefault();zoomChart(-e.deltaY,e)}}
 viewport.onpointerdown=e=>{
  if(e.button>1||innerWidth<640)return
  pan={pointer:e.pointerId,mx:e.clientX,my:e.clientY,x:chart.x,y:chart.y}
 }
 viewport.onpointermove=e=>{
  if(!pan||e.pointerId!==pan.pointer)return
  const dx=e.clientX-pan.mx,dy=e.clientY-pan.my
  if(Math.abs(dx)+Math.abs(dy)<5&&!pan.active)return
  if(!pan.active){viewport.setPointerCapture(e.pointerId);pan.active=true}
  chart.x=pan.x+dx;chart.y=pan.y+dy;placeChart()
 }
 viewport.onpointerup=viewport.onpointerleave=()=>{pan=null}
 viewport.onlostpointercapture=viewport.onpointercancel=abortPan
 const input=$('.searchBox input')
 input.value=chart.query
 input.onfocus=input.oninput=()=>{
  const q=chart.query=input.value.trim()
  const found=rows.filter(n=>(n.name+branches[n.branch]+n.benefit).includes(q))
  const results=$('#matches')
  results.hidden=!q
  results.innerHTML=found.map(n=>{
   const st=state(n),pre=n.pre.find(id=>!S.have.has(id))
   const reason=st==='locked'?(pre?'先研究'+get(pre).name:n.gate+' '+quantity(n)+' / '+n.req+' 批'):st==='short'?'还缺 '+(n.cost-S.points)+' 点':st==='ready'?n.cost+' 点':''
   return `<button data-cmd="lookup:${n.id}">${ico(n.id)}<span>${n.name}${reason?'<small>'+reason+'</small>':''}</span><small class="end flag ${st}">${statuses[st]}</small></button>`
  }).join('')||'<p>未找到匹配的科技</p>'
 }
}
function abortPan(){
 if(pan){chart.x=pan.x;chart.y=pan.y;pan=null;placeChart()}
}
function selectResult(id){
 S.branch='all';chart.query='';ui.focus=false;ui.inspect=true
 dispatch('node:'+id)
 if(chart.zoom>1.01||chart.x||chart.y)centerNode()
 $('.node.selected')?.focus({preventScroll:true})
}
function chartAction(act,arg){
 if(S.page!=='tree'||offline())return false
 switch(act){
 case 'bough':
  if(ui.focus){ui.focus=false;chart.left=true}
  else chart.left=!chart.left
  break
 case 'map':chart.map=arg;fitChart();break
 case 'links':chart.path=!chart.path;break
 case 'fit':fitChart();placeChart();return true
 case 'chartZoom':zoomChart(+arg);return true
 case 'lookup':selectResult(arg);return true
 case 'nextTech':{
  const a=rows.filter(n=>state(n)==='ready'),next=a[(a.findIndex(n=>n.id===S.sel)+1)%a.length]
  if(S.job){go('upgrade');return true}
  if(!next){toast(S.have.size===13?'研究已全部完成':'暂无可研究项，请核对条件与观测数据。');return true}
  selectResult(next.id);return true
 }
 default:return false
 }
 render()
 return true
}
function chartKey(e){
 if(S.page!=='tree'||offline())return false
 const input=$('.searchBox input')
 if(e.key==='Escape'&&pan){abortPan();return true}
 if(e.target===input){
  if(e.key==='F6'){e.preventDefault();nativePanel();return true}
  if(e.key==='Escape'){e.preventDefault();input.value='';chart.query='';input.blur();$('#matches').hidden=true}
  if(e.key==='Enter'&&!e.isComposing&&input.value.trim())$('#matches button')?.click()
  if(e.key==='ArrowDown'&&input.value.trim()){e.preventDefault();$('#matches button')?.focus()}
  return true
 }
 if(e.target.closest('#matches')){
  const node=e.target.closest('button')
  if(e.key==='Escape'){input.focus();$('#matches').hidden=true}
  if(e.key==='ArrowDown'||e.key==='ArrowUp'){
   e.preventDefault()
   const dest=e.key==='ArrowDown'?node.nextElementSibling:node.previousElementSibling||input
   dest?.focus()
  }
  return !['Tab','F6'].includes(e.key)
 }
 if(e.key==='/'&&!ui.focus){e.preventDefault();input.focus();return true}
 return false
}
document.addEventListener('pointerdown',e=>{if($('#matches')&&!e.target.closest('.searchBox'))$('#matches').hidden=true})
document.addEventListener('focusin',e=>{if($('#matches')&&!e.target.closest('.searchBox'))$('#matches').hidden=true})
let lastPick
function chartPick(id){
 const now=performance.now()
 if(lastPick?.id===id&&now-lastPick.time<320){centerNode();lastPick=null}
 else lastPick={id,time:now}
}
