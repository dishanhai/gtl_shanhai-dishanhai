// 本页面只读预演数据。开工快照 S.batch 与下一批参数 totals() 分开。
;(() => {
  const pages = {
    job: ['作业', ['本批', '投入', '产出', '配方']],
    power: ['算力与资源', ['算力', '发电', '接口']],
    io: ['输入输出', ['接口', '物品', '储罐', '核对']],
    structure: ['结构', ['主机', '图录', '接口', '待核对', '示例']],
    diagnosis: ['诊断', ['条件矩阵', '待核对']],
    control: ['控制', ['机器设置', '终端偏好']]
  }
  const ranks = ['','Ⅰ','Ⅱ','Ⅲ','Ⅳ','Ⅴ','Ⅵ']
  const skies = ['远潮','梵高的星空','背景已关闭','永恒之星辰']
  const ports = ['物品输入','UEV 动力输出','物品输出','UV 燃料输入','主机','IV 流体输出','算力发射器','IV 原料输入','算力发射器']
  const coords = i => '2690, ' + (166 - Math.floor(i / 3)) + ', ' + (2561 - i % 3)
  const at = (name, tab = 0) => 'go:' + name + ':' + tab
  const rank = () => ranks[S.grade] + ' 级'
  const offline = () => S.scenario === 'offline'
  const readonly = () => S.scenario === 'read' || offline()
  const waiting = () => S.scenario === 'supply'
  const active = () => !waiting() && !offline() && !!S.batch
  const held = () => active() ? S.batch : totals()
  const state = () => !S.enabled ? '工作许可已关闭' : active() ? '氦发电 · 运行中' : '当前无批次'
  const local = () => {
    if (S.work?.scenario !== S.scenario) S.work = {scenario:S.scenario, port:3, recipe:null, source:6, part:0}
    return S.work
  }
  const sl = name => ico('sl-'+name)
  const rows = (...items) => '<div class="wk-readings">'+items.map(([label,value]) => pair(label,value)).join('')+'</div>'
  const heading = (text,icon='status_orbit',extra='') =>
    '<div class="wk-heading"><h2>'+sl(icon)+text+'</h2>'+extra+'</div>'
  const title = (text,icon) => '<h3>'+(icon?sl(icon):'')+text+'</h3>'
  const note = text => '<p class="muted">' + text + '</p>'
  const ink = (text, cls = 'mint') => '<strong class="' + cls + '">' + text + '</strong>'
  const block = (...parts) => '<div class="wk-block">' + parts.filter(Boolean).join('') + '</div>'
  const wide = (text, cmd, main = true, disabled = false) => btn(text,cmd,(main?'primary':'ghost') + ' wide',disabled)
  const marker = (label,cls='') => '<span class="wk-marker '+cls+'">'+label+'</span>'
  const titleLine = (icon,name,hint) => '<span class="wk-symbol">'+sl(icon)+'</span>'+
    '<span class="wk-info"><strong>'+name+'</strong><small>'+hint+'</small></span>'
  const choice = (cmd,icon,name,detail,selected,end='') =>
    '<button class="wk-choice" data-cmd="'+cmd+'"'+(selected==null?'':' aria-pressed="'+selected+'"')+'>'+
      titleLine(icon,name,detail)+'<span class="wk-tail">'+end+'</span></button>'
  const section = (name,contents,icon) => '<div class="wk-section">'+title(name,icon)+contents+'</div>'
  const metric = (label,value,icon,tint='') => '<div class="wk-metric '+tint+'">'+
    '<span>'+sl(icon)+label+'</span><strong>'+value+'</strong></div>'
  const split = (...items) => '<div class="wk-split">'+items.join('')+'</div>'
  const portIcons = ['inventory','power','distinct_io','extraction','cabin','shared_io','network','extraction','network']
  const recipeIcons = ['power','power','extraction','extraction','machine_parts']
  const unit = (n,u) => fmt(n) + ' ' + u
  const cwu = n => unit(n,'CWU/t')
  const mb = n => unit(n,'mB')
  const eu = '8,388,608 EU/t'
  const limit = '16,777,216 EU/t'
  const tanks = () => ({
    3:['氦等离子体',waiting()?1024:118784,2048000],
    5:['氘',4000,256000],
    7:['氢',32000,256000]
  })
  const recipes = a => [
    ['氦发电',160,[['氦等离子体',a[0],3]],['额定电力',eu]],
    ['氧发电',192,[['氧等离子体',a[1],3]],['额定电力',eu]],
    ['氘合成',a[4],[['氦等离子体',a[6],3],['氢',16000,7]],['氘',mb(4000)]],
    ['氚合成',a[5],[['氧等离子体',a[6],3],['氘',8000,7]],['氚',mb(2000)]],
    ['科研接收舱',200,[['氦等离子体',8192,3],['算力数据靶仓',1,0],['五边形枢纽',1,0]],['科研接收舱','1 件']]
  ]
  const mode = id => id < 2 ? '发电' : '合成'
  const preferred = () => S.mode === '发电' ? 0 : 2
  const selected = () => local().recipe ?? preferred()
  const stock = ([name,,port]) => {
    const tank = tanks()[port]
    return tank && name === tank[0] ? tank[1] : 0
  }
  const quantity = (input,n=input[1]) => input[2] === 0 ? unit(n,'件') : mb(n)
  const deficit = input => Math.max(0,input[1] - stock(input))
  const next = () => recipes(totals())[selected()]
  const backToBatch = () => wide('返回本批','w:batch',false)

  function job(tab) {
    const id = selected(), [name,time,inputs,output] = next(), other = mode(id) !== S.mode
    const chosen = local().recipe !== null
    const origin = chosen ? wide('返回配方',at('job',3),false) : backToBatch()
    const summary = rows(['作业模式',mode(id)],['单批用时',time+' 刻'],['额定共享',cwu(totals()[id<2?2:3])])
    if (tab === 0) {
      if (!active()) return [block(heading('当前无批次','batch',marker(S.mode+'模式','amber')),
        note('先核对本模式下的配方与输入仓库存。'),
        btn(sl('recipe')+'查看本模式配方','w:catalog','ghost')),block(title('工作状态','status_orbit'),pair('工作许可',S.enabled?'已开启':'已关闭'),
        note('核对差额不会扣除原料，也不会自动开工。'),wide('核对投入',at('io',3)))]
      return [block(heading('氦发电','batch',marker(S.enabled?'运行中':'工作许可已关闭',S.enabled?'mint':'amber')),
        '<div class="wk-progress"><div><span>本批进度</span><strong>96 / 160 刻</strong><b>60%</b></div>'+meter(60)+'</div>',
        split(section('投入 · 已扣料',metric('氦等离子体',mb(S.batch[0]),'extraction','wk-fuel')+
            rows(['输入仓现量',mb(tanks()[3][1])]),'inventory'),
          section('产出 · 额定值',metric('电力',eu,'power','wk-electric')+
            rows(['推进时共享',cwu(S.batch[2])]),'shared_io')),
        '<div class="wk-caption">'+sl('locked')+note('本批沿用开工时的参数。研究和调谐只影响后续批次。')+'</div>'),
        block(heading('下一批 · '+S.mode,'recipe'),rows(['当前设置',S.mode],['本批模式','发电']),
        S.mode==='发电'?rows(['氦发电每批需用',mb(totals()[0])],['燃料','氦等离子体']):note('本批完成后，按合成模式查找配方。'),
        wide('查看下一批投入','w:inputs'),wide('查看本模式配方','w:catalog',false),wide('切换模式',at('control'),false))]
    }
    if (tab === 3) {
      const list = recipes(totals())
      const group = m => section(m + (m===S.mode?' · 当前模式':' · 仅供预览'),
        list.map(([label,d,,out],i) => mode(i)!==m?'':choice('w:recipe:'+i,recipeIcons[i],label,out.join(' '),i===id,d+' 刻')).join(''))
      return [block(group(S.mode),group(S.mode==='发电'?'合成':'发电')),
        block(heading(name,'recipe'),summary,note('选择配方只供核对，不会锁定配方或切换机器模式。'),
          wide(other?'预览投入':'核对投入','w:view:1'),wide('查看产出','w:view:2',false),backToBatch())]
    }
    const left = tab===1 ? inputs.map(input => {
      const gap = deficit(input)
      return section(input[0],'<div class="wk-amounts"><span>每批需求<strong>'+quantity(input)+'</strong></span>'+
        (other?'':'<span>输入仓现量<strong>'+quantity(input,stock(input))+'</strong></span>'+
          '<span>尚缺'+ink(quantity(input,gap),gap?'amber':'mint')+'</span>'+
          btn(sl('locate')+'定位候选仓','w:locate:'+input[2]))+'</div>',portIcons[input[2]])
    }).join('') : metric(output[0],output[1],recipeIcons[id],'wk-electric')+
      rows(['用时',time+' 刻'],['推进时共享',cwu(totals()[id<2?2:3])])
    return [block(heading(name,recipeIcons[id],marker(other?'跨模式预览':chosen?'候选配方':'下一批')),left),
      block(title(tab===1?'投入说明':'产出说明','recipe'),note(other?'只展示配方，不对照其他模式的库存。':
        tab===1?'差额仅对应此配方的下一批。'+(active()?'当前批次已在开工时扣料。':''):
        id<2?'额定产出按配方列出，不能据此判断当前发电量。':'核对输出空间与接口方向后再安排生产。'),
        wide(tab===1?'查看产出':'查看投入',at('job',tab===1?2:1)),origin)]
  }

  function power(tab) {
    const budget = active() && S.enabled ? held()[2] : 0
    const available = Math.max(0,budget-64)
    if (tab===0) return [block(heading('共享算力池','network'),metric('可用 / 容量',cwu(available)+' / '+cwu(budget),'chart'),
      meter(budget?available*100/budget:0),rows(['已占用',cwu(budget-available)],['发射器','2 个'],['本批推进时共享',active()?cwu(held()[2]):'无批次'])),
      block(title('下一批额定共享','recipe'),rows(['发电',cwu(totals()[2])],['合成',cwu(totals()[3])]),
        note('两台发射器共用同一份预算。停机或没有作业推进时，不能按额定值持续供给。'),wide('查看接口',at('power',2)))]
    if (tab===1) return [block(heading('发电额定值','power'),split(metric('本批额定产出',active()?eu:'无批次','batch','wk-electric'),
      metric('主机功率上限',limit,'power')),rows(
      ['最高电压','8,388,608 V'],['额定电流','2 A'],['动力输出','UEV · 1 个'],['储能容量','1,073,741,824 EU'])),
      block(title('功率上限'),note('电压乘以额定电流得到接口上限，实际每刻产出取决于作业进度。'),wide('查看本批','w:batch'),wide('核对原始读数','readings',false))]
    const n = local().source
    return [block(heading('算力与动力接口','network'),[6,8,1].map(i=>choice('w:source:'+i,portIcons[i],ports[i],coords(i),i===n,i===1?'2 A':'共享池')).join('')),
      block(title(ports[n],portIcons[n]),note(coords(n)),n===1?pair('额定上限',limit):pair('共享池可用',cwu(available)),
        wide('在接口中定位','w:port:'+n))]
  }

  function face(plan) {
    const fluids=tanks()
    const labels=['空槽','2 A','空槽',fluids[3][0],rank(),fluids[5][0],'共享池',fluids[7][0],'共享池']
    const styles=['in','out','out','in','host','out','link','in','link']
    return '<div class="wk-face">'+ports.map((name,i)=>{
      const command=(plan?'w:plan:':'w:port:')+i
      const selected=plan?'':' aria-pressed="'+(local().port===i)+'"'
      const info=plan?coords(i):labels[i]
      return '<button class="wk-port wk-'+styles[i]+'" data-cmd="'+command+'"'+selected+' title="'+coords(i)+'">'+
        sl(portIcons[i])+'<strong>'+name+'</strong><small>'+info+'</small></button>'
    }).join('')+'</div>'
  }
  function io(tab) {
    const w=local(), pools=tanks()
    if(tab===3){
      const id=selected(), gap=next()[2].filter(i=>deficit(i)>0)
      const list=mode(id)!==S.mode?note('其他模式的配方只供预览。') : gap.length ?
        gap.map(i=>section(i[0],'<div class="wk-shortage">'+ink('尚缺 '+quantity(i,deficit(i)),'amber')+
          '<span>库存 '+quantity(i,stock(i))+'</span>'+btn(sl('locate')+'定位候选仓','w:locate:'+i[2],'primary')+'</div>',
          portIcons[i[2]])).join('') : note('当前投入可满足一批。仍需核对输出空间与机器状态。')
      return [block(heading(next()[0]+' · 库存核对','diagnostic'),list),block(title('核对范围','distinct_io'),
        note('只比较所选配方与同方向输入仓的库存。此处不统计施工材料。'),wide('查看投入',at('job',1)),wide('改选配方',at('job',3),false))]
    }
    const list=tab===1?[0,2]:tab===2?[3,7,5]:[0,1,2,3,5,6,7,8]
    const n=list.includes(w.port)?w.port:list[0], tank=pools[n]
    const left=tab===0?block(heading('主机正面 · 朝东','machine_parts',marker('8 个接口')),face(false),
      '<div class="wk-legend">'+marker('输入','wk-in')+marker('输出','wk-out')+marker('算力','wk-link')+
      '<span>面向主机，中心为控制器</span></div>'):
      block(heading(tab===1?'物品仓':'流体储罐',tab===1?'inventory':'extraction'),list.map(i=>
        choice('w:select:'+i,portIcons[i],ports[i],pools[i]?pools[i][0]:'空槽',i===n,
          pools[i]?mb(pools[i][1])+meter(100*pools[i][1]/pools[i][2]):coords(i))).join(''))
    const right=block(heading(ports[n],portIcons[n]),note(coords(n)),
      tank?block(metric(tank[0]+' · 现量',mb(tank[1]),'extraction'),meter(100*tank[1]/tank[2]),pair('容量',mb(tank[2]))):
        n===1?pair('动力上限',limit):n>5?pair('共享池','本机算力'):pair('物品槽','空'),
      w.locate===n&&note('此处仅定位候选仓，请在原面板核实介质和方向。'),
      wide(readonly()?'只读 · 无法操作仓室':'打开原面板','native',true,readonly()),
      w.locate===n?wide('返回投入',at('job',1),false):wide('核对库存',at('io',3),false))
    return [left,right]
  }

  function structure(tab) {
    const w=local()
    if(tab===1){
      const parts=[...[120,84,60,42].map((r,i)=>['第'+['一','二','三','四'][i]+'壳层',i+1,'半径 '+r+' 格 · 126 块面板 · 周期 '+[1200,900,720,480][i]+' 刻']),
        ['光笼',1,'设计半径 24 格'],['星核',1,'直径 24 格'],['赤道环',5,'赤道主环与双纬环'],['双斜环',6,'双斜环与两极设备']]
      const [name,grade,summary]=parts[w.part]
      const icon=i=>i<4?'layers':i===4?'orthographic':i===5?'star':'ring'
      return ['<div class="wk-atlas">'+parts.map(([n,g,description],i)=>choice('w:part:'+i,icon(i),n,
          S.grade>=g?'已安装':ranks[g]+' 级建成',w.part===i,i<4?description.split(' · ')[0]:'')).join('')+'</div>',
        block(heading(name,icon(w.part)),note(summary),rows(['所需等级',ranks[grade]],['本机',rank()]),
          wide(S.grade>=grade?'进入整机观测':'尚未建成','go:observe',true,S.grade<grade),wide('查看结构升级','go:upgrade',false))]
    }
    if(tab===2||tab===4)return [block(heading(tab===2?'实装接口':'正面布置示例','machine_parts',marker(tab===2?'朝东':'示例')),face(tab===4)),
      block(title('正面 · 3 × 3','inventory'),note(tab===2?'选择接口查看仓位和读数。':'示例说明各位置的用途。实装情况请到接口页核对。'),
        wide(tab===2?'查看输入输出':'核对实装',tab===2?at('io'):at('structure',2)))]
    if(tab===3)return [block(heading('结构核对','diagnostic',marker('已成型','mint')),note('未报告结构缺失。后续等级尚未建造的部件不算缺件。')),
      block(title('继续检查'),wide('查看条件矩阵',at('diagnosis')),wide('查看示例',at('structure',4),false))]
    return [block(heading('千载星辰','cabin',marker('已成型','mint')),
      split(metric('已建结构',rank(),'layers'),metric('星核防护',S.grade>=4?'已启用':'未启用','star',S.grade>=4?'wk-electric':'wk-fuel')),
      rows(['主机坐标',coords(4)],['正面朝向','东'],['正面接口','8 个'])),
      block(title('已建结构','overview'),note(S.grade<4?'避开星核和耀斑。第四壳层完工前，创造模式距星心不足 16 格会立即死亡。':'第四壳层已建成，星核防护生效。'),
        wide('查看图录',at('structure',1)),wide('查看结构升级','go:upgrade',false),wide('进入观测','go:observe',false))]
  }

  function diagnosis(tab){
    const facts=[
      ['主机结构','已成型',at('structure')],['工作许可',S.enabled?'已开启':'已关闭',at('control'),!S.enabled],
      ['当前工况',state(), 'w:batch',!active()],['配方查找',waiting()?'待核对投入':'查看本模式配方','w:catalog',waiting()],
      ['配方锁定','请查原面板','native'],['接口','8 个',at('io')],['功率上限',limit,at('power',1)],
      ['算力共享',active()?cwu(held()[2])+' · 推进时':'无批次',at('power')]]
    const symbols=['layers','power','status_orbit','recipe','locked','machine_parts','chart','network']
    const lines=facts.map(([name,value,target,warn],i)=>tab&&!warn?'':choice(target,symbols[i],name,
      warn?ink(value,'amber'):value,null,sl('locate')+'查看')).join('')
    return [block(heading(tab?'待核对':'条件矩阵','diagnostic',
      marker('待核对 '+facts.filter(f=>f[3]).length+' 项',(!S.enabled||waiting())?'amber':'mint')),
      lines||note('当前没有待核对的运行条件。')),block(title('下一步','locate'),
      note(!S.enabled?'请核对工作许可。':waiting()?'当前没有批次。请先核对本模式的配方和库存。':'查看原始读数，核对工况和 GT 提示。'),
      wide(!S.enabled?'查看控制':waiting()?'核对库存':'原始读数',!S.enabled?at('control'):waiting()?at('io',3):'readings'))]
  }

  function control(tab){
    const w=local()
    if(tab===1){
      const toggle=(name,key,icon,detail)=>'<button class="wk-pref" data-cmd="w:toggle:'+key+
        '" role="switch" aria-checked="'+S[key]+'">'+titleLine(icon,name,detail)+
        '<span class="wk-switch">'+(S[key]?'已开启':'已关闭')+'</span></button>'
      return [block(heading('终端偏好','render',marker('本地')),
        choice('w:sky','horizon_model','终端背景',skies[S.sky],null,sl('reset')+'切换背景'),
        toggle('动态效果','motion','stellar_observation_ripple','控制三维预览的自动动效')+
        toggle('降低透明度','opaque','transparency','加深面板底色，便于阅读')+
        toggle('操作音效','sound','status_orbit','控制预演操作的声音反馈')),
        block(title('本地显示','render'),note('偏好只影响本次预演，不改变机器状态。'),wide('进入观测','go:observe'))]
    }
    const frozen=readonly()||!!w.pending
    const card=(icon,name,detail,action,cmd,review=false)=>{
      const armed=review&&cmd==='w:ask:'+w.review
      const pending=review&&w.pending&&cmd==='w:ask:'+w.field
      return btn(titleLine(icon,name,detail)+'<span class="wk-control-action">'+
        (pending?'等待回读':armed?'待确认':action)+'</span>',cmd,'wk-control'+(armed?' wk-armed':''),review&&frozen)
    }
    const left='<div class="wk-controls">'+
      card(S.enabled?'pause':'play','工作许可',S.enabled?'已开启':'已关闭',S.enabled?'停机':'允许工作','w:ask:enable',true)+
      card('mode','机器模式',S.mode,'切换模式','w:ask:mode',true)+
      card('chart','科技树',rank()+' · 已研究 '+S.have.size+' / 13','查看科技树','go:tree')+
      card('layers','结构升级',S.job?'已有升级工单':'查看结构与材料','查看升级','go:upgrade')+
      card('batch','当前批次',active()?'氦发电 · 96 / 160 刻':'无批次','查看本批','w:batch')+
      card('machine_parts','正面朝向','东','原面板','native')+'</div>'
    const right=w.review?block(heading(w.review==='mode'?'切换至'+w.target+'模式':'关闭工作许可','mode'),
      note(w.review==='mode'?'已扣料的批次会继续。下批按新模式查找，清空原配方锁定目标。':'已支付的批次和在建升级会暂停，恢复工作后继续。'),
      wide('确认变更','w:commit',true,frozen),wide('取消','w:cancel',false)):
      block(heading('机器状态','status_orbit'),rows(['工况',state()],['工作许可',S.enabled?'已开启':'已关闭'],['模式',S.mode]),
        '<div role="status">'+note(readonly()?'当前仅可查看，不能更改机器设置。':
        w.pending?'等待模拟回读…':w.receipt||'工作许可与实际工况分别显示。开启许可后，机器仍需满足运行条件。')+'</div>',
        wide('查看诊断',at('diagnosis'),false))
    return [left,right]
  }

  window.workPage=()=>{
    const [name,tabs]=pages[S.page], w=local()
    if(S.page!=='control'||S.tab!==0)w.review=null
    const content=offline() && !(S.page==='control'&&S.tab===1)?
      [heading('暂无主机读数')+note('连接中断，无法确认机器状态和库存。'),block(title('连接不可用'),note('恢复连接后再查看。'),wide('终端偏好',at('control',1),false))]:
      ({job,power,io,structure,diagnosis,control})[S.page](S.tab)
    return workspace(name,tabs,'<div class="wk-main">'+content[0]+'</div>',
      '<div class="wk-inspect">'+content[1]+'</div>')
  }

  function request(w,key,target){
    const previous=S[key]
    w.pending=true
    w.field=key==='enabled'?'enable':key
    w.review=null
    setTimeout(()=>{
      if(S.work!==w)return
      w.pending=false
      if(readonly()||S[key]!==previous||S.scenario!==w.scenario)w.receipt='状态已变化，请重新核对。'
      else{
        S[key]=target
        if(key==='mode')w.recipe=null
        w.receipt='模拟回读 · '+(key==='mode'?'已切换至'+target+'模式':target?'工作许可已开启':'工作许可已关闭')
      }
      // 回读期间可以换页。同步当前工作区，保留观测中的拖动手势。
      if(S.page!=='observe')render()
      toast(w.receipt)
    },S.motion?520:100)
  }
  window.workAction=cmd=>{
    const [,action,arg]=cmd.split(':'), w=local(), i=Number(arg)
    const open=(page,tab)=>{S.page=page;S.tab=tab}
    switch(action){
      case 'batch':w.recipe=null;open('job',0);break
      case 'inputs':w.recipe=null;open('job',1);break
      case 'catalog':w.recipe=preferred();open('job',3);break
      case 'view':w.recipe=selected();open('job',i);break
      case 'recipe':w.recipe=i;break
      case 'source':w.source=i;break
      case 'part':w.part=i;break
      case 'select':w.port=i;break
      case 'plan':toast(ports[i]+' · 示例位置 '+coords(i));return
      case 'port':case 'locate':
        w.port=i;w.locate=action==='locate'?i:null
        if(i===4)open('structure',0)
        else open('io',action==='port'?0:i===0?1:2)
        break
      case 'sky':S.sky=(S.sky+1)%4;break
      case 'toggle':if(['motion','opaque','sound'].includes(arg))S[arg]=!S[arg];break
      case 'cancel':w.review=null;break
      case 'ask':
        if(readonly()||w.pending)return
        if(arg==='enable'&&!S.enabled)request(w,'enabled',true)
        else{
          w.review=arg;w.target=arg==='mode'?(S.mode==='发电'?'合成':'发电'):false
          w.receipt=null
        }
        break
      case 'commit':
        if(readonly()||w.pending||!w.review)return
        request(w,w.review==='mode'?'mode':'enabled',w.target)
        break
      default:return
    }
    render()
  }
})()
