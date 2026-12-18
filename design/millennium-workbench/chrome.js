'use strict'
const ui={inspect:true,mini:false,focus:false,windowed:false,frozen:false,grid:false,folds:new Set()}
const pageNames={home:'工程总览',observe:'整机观测',job:'作业',power:'算力与资源',io:'输入输出',structure:'结构',diagnosis:'诊断',control:'控制',tree:'科技树',upgrade:'结构升级'}
const pageIcons=['overview','star','extraction','network','distinct_io','machine_parts','diagnostic','power','chart','layers']
const titles=['工程总览','整机观测','作业管理','算力与资源','输入输出','结构图录','运行诊断','运行控制','科技树','结构升级']
const pageIds=Object.keys(pageNames)
const sl=id=>ico('sl-'+id)
const cell=(name,label,cmd,cls='',tip=label)=>`<button class="${cls}" data-cmd="${cmd}" aria-label="${label}" title="${tip}">${sl(name)}<span>${label}</span></button>`
const working=()=>S.batch&&S.enabled&&!offline()
const running=()=>offline()?'等待同步':!S.enabled?'已停机':S.batch?'运行中':'等待配方'
const shield=()=>S.grade>=4
const condition=()=>offline()?'状态未知':shield()?'星核防护已启用':'星核未防护'
const badge=()=>`<span class="line ${shield()?'mint':'amber'}">${ico(shield()?'safe':'warning')}${condition()}</span>`
const counters=()=>`<span class="line">${ico('data')} 观测数据 <b class="gold">${fmt(S.points)}</b></span>`
const emblem=()=>`<div class="emblem">${ico('system')}</div>`
function setClasses(){
 document.body.className=Object.entries({still:!S.motion,opaque:S.opaque,research:S.page==='tree',collapsed:ui.mini,
  closed:!ui.inspect,immersive:ui.focus,windowed:ui.windowed,gridded:ui.grid}).filter(([,on])=>on).map(([id])=>id).join(' ')
}
function chrome(){
 const tree=S.page==='tree'
 const context=`<div class="titleBlock">${emblem()}<div><div class="line"><h1>${pageNames[S.page]}</h1><span>千载星辰控制终端</span></div>
 <small>${offline()?'等待主机响应':'千载星辰　/　2690, 165, 2560'}${readOnly()?'　·　仅可查看':''}</small></div></div>`
 const summary=`<button class="statusBar" data-cmd="go:diagnosis" title="查看运行条件">
 <span class="line ${working()?'mint':'amber'}">${sl('status_orbit')}${running()}${offline()?'':`<span class="muted">·　${S.batch?'氦等离子体发电':S.mode+'模式'}</span>`}</span>
 ${offline()?'':`<span class="line end">${badge()}<span class="muted">结构 ${steps[S.grade]}</span></span>`}</button>`
 const toolbar=`<div class="tools">${tool('sl-render','终端偏好','go:control:1')}
 ${tool('sl-'+(ui.windowed?'fullscreen':'restore'),(ui.windowed?'全屏显示':'还原窗口')+' · Ctrl+Enter','size')}${tool('sl-close','返回原面板 · F6','native')}</div>`
 $('header').innerHTML=tree?researchHead():context+summary+toolbar
 $('nav').innerHTML=tree?'':`<button class="railHead" data-cmd="mini" aria-label="切换导航宽度" title="切换导航宽度">${sl('navigation')}<span>页面导航</span></button>`+
 pageIds.map((id,i)=>`${i===8?'<hr>':''}<button class="entry" data-cmd="go:${id}" title="${titles[i]}${i<8?' · Alt+'+(i+1):''}" aria-label="${titles[i]}" ${id===S.page?'aria-current="page"':''}>${sl(pageIcons[i])}<span>${titles[i]}</span></button>`).join('')+
 cell('render','终端偏好','go:control:1','entry pref')
 const mock=`<div class="mock"><label><span>交互稿</span><select aria-label="切换模拟场景">${Object.entries(scenes).map(([k,v])=>`<option value="${k}" ${S.scenario===k?'selected':''}>${v}</option>`).join('')}</select></label>${tool('sl-reset','重置预演','reset')}</div>`
 const actions=cell(S.enabled?'pause':'play',S.enabled?'暂停作业':'恢复作业','powerToggle','mainAct')+
 cell('recipe','查看配方','w:catalog')+cell('archive','GT 读数','readings','','GT 原始读数 · G')+cell('workbench_panels','检查器','pane',ui.inspect?'lit':'')+cell('inventory','原面板','native','','原面板 · F6')
 $('footer').innerHTML=mock+`<div class="dock">${tree?researchDock():actions}</div><div class="tools">
 ${tool(S.sound?'sound':'mute',S.sound?'静音':'开启音效','sound')}${tool('sky','切换背景 · '+['远潮','梵高的星空','暗底','永恒之星辰'][skyId()],'sky')}
 ${tree?'':btn(ico('back')+'返回','back','')}</div>`
}
function workspace(title,names,left,right){
 return `<div class="workspace" data-part="${S.page}-${S.tab}"><section class="content">${tabs(names)}<div class="surface panel">${left}</div></section><aside class="panel">${right}</aside></div>`
}
function book(id,title,icon,html,sub=''){
 const open=!ui.folds.has(id)
 return `<section class="module panel"><button class="cap" aria-expanded="${open}" data-cmd="fold:${id}">${sl(icon)}${title}<span class="end">${sub}</span>${ico('next')}</button>${open?`<div class="entryBody">${html}</div>`:''}</section>`
}
function blank(){
 return workspace('连接中断',[],'<h2>等待读取主机</h2><p>工况、结构与观测数据暂不可用。</p>',`<div class="stack"><h2>连接中断</h2>${btn('查看诊断','go:diagnosis')}${btn('终端偏好','go:control:1')}</div>`)
}
function camera(up=false){
 const current=S.view==='star'?5:S.view==='polar'?6:S.part
 const targets=[0,5,...[1,2,3,4].filter(i=>i<=S.grade),...(S.grade===6?[6]:[])]
 const partToolbar=targets.map(i=>`<button data-cmd="${i===6?'polar':'focus:'+i}" title="${['整机','第一壳层','第二壳层','第三壳层','第四壳层','星核与场线','极区平台'][i]}" aria-label="${['整机','第一壳层','第二壳层','第三壳层','第四壳层','星核与场线','极区平台'][i]}" class="${i===current?'lit':''}">${i===0?sl('overview'):i===5?sl('star'):i===6?sl('cabin'):steps[i]}</button>`).join('')
 return `<div class="camera"><div class="tools floating">
 ${tool('sl-fit','复位 · R','restore')}${tool(!S.motion||ui.frozen?'sl-play':'sl-pause',!S.motion||ui.frozen?'播放模型动效':'暂停模型动效','freeze')}
 ${tool('sl-guide','切换网格','grid')}${up?'':'<i></i>'+partToolbar}</div>
 <div class="tools floating">${tool('minus','缩小','zoom:-1')}<span id="zoom">112%</span>${tool('plus','放大','zoom:1')}
 ${tool('sl-immersion',ui.focus?'退出沉浸 · Esc':'沉浸观测','immerse')}</div></div>`
}
function kpi(name,value,cmd,cl=''){
 return `<button data-cmd="${cmd}"><small>${name}</small><span class="${cl}">${value}</span></button>`
}
function scene(bottom,up=false){
 return `<div class="sceneArea">${camera(up)}<div class="stage">${canvasTag()}</div>${bottom}</div>`
}
function home(){
 if(offline())return blank()
 const g=S.grade,ready=shield(),next=rows.find(n=>state(n)==='ready')
 const stats=`<div class="kpi floating">${kpi('配方额定输出',S.batch?'8,388,608 EU/t':'—','go:power:1','gold')}
 ${kpi('可用算力',(working()?S.batch[2]-64:0)+' CWU/t','go:power','ice')}${kpi('本机观测数据',fmt(S.points)+' 点','go:tree')}</div>`
 const safety=`<div class="notice ${ready?'secured':''}">${badge()}<p>${ready?'星核与耀斑已受控。':'创造模式距星心不足 16 格会立即死亡。请避开耀斑，第四壳层完工后解除危险。'}</p></div>`
 const batch=book('batch','当前作业','batch',S.batch?`<div class="bar"><strong>氦等离子体发电</strong><span class="ice">96 / 160 刻</span></div>${meter(60)}
 <div class="bar"><small>本批已扣燃料</small><span>${fmt(S.batch[0])} mB</span></div>`:`<p>尚未匹配配方，请核对库存。</p>${btn('核对库存','go:io:3','ghost wide')}`,`<span class="${working()?'mint':'amber'}">${running()}</span>`)
 const phase=book('phase','恒星与结构','layers',`<button class="stellar" data-cmd="focus:5">${sun(g)}<span><b style="color:${colors[g]}">${forms[g]}</b><small>${steps[g]}　${layers[g]}</small></span>${ico('next')}</button>${safety}${cell('layers','查看结构升级','go:upgrade','link wide')}`)
 const research=book('tech','科技研究','chart',`<div class="bar"><span>${S.job?jobName():next?'下一项可研究':g===6?'调谐方案':'已研究'}</span><strong class="gold">${S.job?get(S.job.id).name:next?.name??(g===6?profiles[S.profile][0]:S.have.size+' 项')}</strong></div>
 ${btn((S.job?'查看升级进度':'进入科技树')+nextArrow,S.job?'go:upgrade':'go:tree','primary wide')}`,S.have.size+' / 13')
 return `<div class="split">${scene(stats)}<aside class="inspector">${phase}${batch}${research}</aside></div>`
}
function observe(){
 if(offline())return blank()
 const g=S.grade
 const name=S.view==='polar'?'北极平台':S.view==='star'?'星核与场线':S.part?layers[S.part]:'整机'
 const list=`<div class="stack">${btn('整机','focus:0')}${[1,2,3,4].map(k=>btn(layers[k]+(g<k?' · 未建':''),'focus:'+k,'ghost',g<k)).join('')}${btn('星核与场线','focus:5')}${g===6?btn('极区平台','polar'):''}</div>`
 const params=`<div>${[1,2,3,4].map(k=>pair(layers[k],k<=g?[120,84,60,42][k-1]+' 格 / '+[60,45,36,24][k-1]+' 秒':'未建立')).join('')}${pair('光笼半径','24 格')}${pair('星核半径','12 格')}</div><p>表中为壳层半径和旋转周期。第二、第四层反向旋转。</p>`
 const tools=`<div class="stack">${btn(S.motion?'关闭自动动效':'开启动效','motion')}${btn('切换星空','sky')}<p>使用 ← → 切换已建部件，Page Up 和 Page Down 缩放模型。按 I 切换参数。</p></div>`
 return `<div class="split">${scene('<small class="help">拖动旋转　·　滚轮缩放　·　R 复位　·　I 参数</small>')}
 <aside class="panel details">${tabs(['对象','参数','视图'])}<h2>${name}</h2>${[list,params,tools][S.tab]}
 <div class="actions">${btn('查看结构升级','go:upgrade','primary')}</div></aside></div>`
}
function levels(g){
 return `<div class="levels floating">${steps.slice(1).map((lv,i)=>{
 const a=i+1
 return `<button data-cmd="grade:${a}" aria-pressed="${g===a}" class="${a===S.grade?'actual':''}" style="--tint:${colors[a]}">${sun(a)}<span><b>${lv} ${layers[a]}</b><small>${a===S.grade?'当前':a<S.grade?'已建成':countAt[a]+' 项研究'}</small></span></button>`
 }).join('')}</div>`
}
function upgrade(){
 if(offline())return blank()
 const g=S.preview,j=S.job,active=j&&j.target===g,n=get(S.sel)
 const plan=g===target()&&g>S.grade&&!['done','locked'].includes(state(n))
 const stage=`<div class="stageLabel">${tag(active?'施工预演':g===S.grade?'当前结构':'阶段预览')}<h2>${steps[g]}　${layers[g]} <span>${forms[g]}</span></h2></div>`
 const label=g<=4?'半径 '+[0,120,84,60,42][g]+' 格　·　126 块面板':g===5?'赤道主环与南北纬环':'双斜环与两极平台'
 const info=`<div class="bar"><strong>${label}</strong><small>${g===1?'初始结构':[0,0,3,3,3,4,5][g]+' 秒'}</small></div>
 <p>${changes[g]}</p>`
 const bill=active&&g===S.grade?'<p>普通研究，不建造新结构，也不消耗方块。</p>':bills[g]?`<div class="materials">
 <div class="bar"><h3>本层用料上限</h3>${btn('供料顺序 '+ico('help'),'supplyInfo','link')}</div>
 ${materialNames.map((name,i)=>pair(`<i class="blockArt" style="background-image:url(${atlas.items[i]})"></i>${name}`,`<span class="number">${fmt(bills[g][i])}</span>`)).join('')}
 </div>${active?'':'<small>主机输入仓优先，已授权的 AE 网络依次补料。已放置的方块不重复扣除。</small>'}`:
 `<p>${g===1?'从第一壳层开始，额外壳层和星环尚未建立。':'由已有结构展开，无需另交方块。'}</p>`
 const poles=g===6?`<div class="stack highlight"><h3>两极设备</h3><p>引力场控制装置、计算装置、约束装置、引力增强设备。</p>${g===S.grade?btn('观察极区','polar'):''}</div>`:''
 const send=active?'':j?btn('返回施工进度','grade:'+j.target):plan?cta(n):btn(g<=S.grade?'查看研究成果':'选择研究项目','go:tree','primary')
 return `<div class="split"><section class="sceneArea">
 <div class="viewHead">${stage}<div class="tabs">${['整机装配','恒星演变'].map((t,i)=>btn(t,'view:'+i,S.tab===i?'on':'')).join('')}</div></div>
 ${camera(true)}<div class="stage">${canvasTag()}</div>${levels(g)}</section>
 <aside class="inspector"><section class="panel details" style="--tone:${colors[g]}">
 <div class="bar">${badge()}${btn('返回科技树','go:tree','link')}</div>${active?progressPanel():''}
 ${info}${bill}${poles}<div class="actions">${send}</div></section></aside></div>`
}
function chromeAction(act,arg){
 switch(act){
 case 'mini':ui.mini=!ui.mini;break
 case 'fold':ui.folds.has(arg)?ui.folds.delete(arg):ui.folds.add(arg);break
 case 'grid':ui.grid=!ui.grid;break
 case 'size':ui.windowed=!ui.windowed;break
 case 'pane':
  if(ui.focus){ui.focus=false;ui.inspect=true}
  else ui.inspect=!ui.inspect
  break
 case 'freeze':
  if(!S.motion){S.motion=true;ui.frozen=false}else ui.frozen=!ui.frozen
  break
 case 'immerse':ui.focus=!ui.focus;break
 case 'powerToggle':
  if(readOnly()){toast('仅可查看，无法更改工作许可。');return true}
  if(S.work?.pending){toast('正在等待上一次设置的回读。');return true}
  if(!S.enabled){go('control');dispatch('w:ask:enable');return true}
  modal('暂停作业',`<p>关闭工作许可会暂停已支付的批次和在建升级。恢复后从原进度继续。</p>`,btn('取消','close')+btn('确认暂停','confirmPower','primary'));return true
 case 'confirmPower':
  dialog.close()
  if(!S.enabled||S.work?.pending){toast('状态已变化，请重新核对。');return true}
  go('control');dispatch('w:ask:enable');dispatch('w:commit');return true
 default:return false
 }
 render()
 if(act==='pane'&&ui.inspect&&innerWidth<840)$('main aside')?.scrollIntoView()
 return true
}
function chromeKey(e){
 if(e.ctrlKey&&e.key==='Enter'){e.preventDefault();dispatch('size');return true}
 if(e.altKey&&/^[1-8]$/.test(e.key)){e.preventDefault();dispatch('go:'+pageIds[+e.key-1]);return true}
 return false
}
