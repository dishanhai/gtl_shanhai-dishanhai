(() => {
'use strict';
const $ = id => document.getElementById(id);
const fmt = n => n.toLocaleString('en-US');
const icon = name => `<svg class="ico" aria-hidden="true"><use href="#i-${name}"/></svg>`;
const button = (act, glyph, text, title, extra='') =>
    `<button data-act="${act}" title="${title || text}" aria-label="${title || text}" class="${text ? '' : 'square'} ${extra}">${glyph ? icon(glyph) : ''}${text}</button>`;
const small = (act, glyph, title) => button(act, glyph, '', title);
const link = (act, text) => `<button class="link" data-act="${act}">${text}${icon('up')}</button>`;
const pageList = {
    home:['overview','工程总览'], observe:['observe','整机观测'], job:['pick','采矿管理'],
    io:['io','输入输出'], structure:['structure','结构图录'], diagnostics:['diagnostics','运行诊断'],
    control:['control','运行控制'], log:['log','采矿记录']
};
const parts = {
    all:['ring','双星环全景','333,934 格  ·  257 × 303 × 301','赤道主环与采掘环同心，固定指挥桥保留操作和接线空间。'],
    equator:['main','赤道工业主环','213,766 格  ·  正向旋转','两个接收口约束银紫色物质流，透明输送腔将其送往分离车间。'],
    oblique:['tilt','倾斜采掘环','115,830 格  ·  倾角 60°','八个采掘节点跟踪剩余矿体，低位光束自动避让主环。'],
    ore:['mine','小行星矿体','初始 83,536 个体素','矿脉随剥离逐渐显露。到达本批进度的 85.5% 时，矿体完全解离。'],
    bridge:['bridge','固定指挥桥','4,338 格  ·  四个接线口','指挥桥与双环独立。成型后平台常亮，玩家踏上时出现接触波纹。']
};
const modes=['星核解构','行星采束'];
const samples=[
    {name:'含金小行星', mode:0, level:'UHV', duration:320, at:184, eu:2097152,
     items:[['粗金',48],['粗银',32]], material:'钛钻头 × 1', fluid:'润滑油 1,000 mB',
     id:'gt_shanhai:asteria_mining/auriferous_asteroid', source:'Alpha.7', receipt:1230463},
    {name:'铂金星核', mode:0, level:'UEV', duration:480, at:276, eu:8388608,
     items:[['粗铂',48],['粗金',64],['粗银',64],['紫水晶碎片',32]], material:'铿铀钻头 × 1', fluid:'润滑油 4,000 mB',
     id:'gt_shanhai:asteria_mining/platinum_core', source:'Alpha.6', receipt:1230306},
    {name:'太空矿床 7-11', mode:1, level:'GTL', duration:120, at:60, eu:491520,
     items:[['黝铜矿',280],['铜矿',140],['膨润土',60],['磁铁矿',40],['橄榄石',40],['海绿石砂',20]],
     material:'Mk1 无人机 × 16、1 号电路（保留）', fluid:'样本配置未消耗流体',
     id:'gtceu:miner_module/space_ore_7_11', source:'Alpha.7', receipt:1229905}
];
const reduced = matchMedia('(prefers-reduced-motion: reduce)').matches;
const s={page:'home',tab:0,focus:'all',zoom:1,spin:!reduced,reduced,contrast:false,
         sample:0, next:0, tick:184, playing:false, stopped:false, wide:false, inspector:true};
const batch=()=>samples[s.sample], fraction=()=>s.tick/batch().duration, end=()=>s.tick===batch().duration;
const active=()=>!end() && !s.stopped;
const total=b=>b.items.reduce((n,p)=>n+p[1],0);
const image=name=>'data:image/png;base64,'+window.ASSET[name+'.png'];
const timeWindows=[['光束切割',2.2,85.5,5],['矿体解离',8,85.5,42],['聚焦捕获',6,100,67],['双股输送',18.01,96,90],['聚焦环收拢',93,100,97]];
const closed = new Set();
let renderer, timer, hintTimer, draft, modeSource, flat=false;
function notify(message){
    $('hint').textContent=message;
    $('hint').classList.add('show');
    clearTimeout(hintTimer);
    hintTimer=setTimeout(()=>$('hint').classList.remove('show'),2600);
}
function desc(){
    const p=fraction();
    if (p>=1) return '本批回放结束';
    if (s.stopped) return '暂停 · 进度保留';
    if (p<.022) return '扫描定位';
    if (p<.08) return '光束切割';
    if (p<.115) return '矿体解离';
    if (p<.855) return '解离与捕获';
    if (p<.93) return '余料输送';
    return '聚焦环收拢';
}
function line(key,value,glyph=''){
    return `<div class="lineitem"><span class="row">${glyph ? icon(glyph) : ''}${key}</span><b>${value}</b></div>`;
}
function card(id,title,glyph,content){
    const open=!closed.has(id);
    return `<section class="glass"><button class="title" data-act="fold-${id}" aria-expanded="${open}">${icon(glyph)}<b>${title}</b><span class="fold">${open?'−':'+'}</span></button><div ${open?'':'hidden'}>${content}</div></section>`;
}
function outputs(b,limit=Infinity){
    return '<div class="outputs">'+b.items.slice(0,limit).map(([name,count])=>
        `<div class="output">${mineral(name)}<div><b>${name}</b><strong>× ${count}</strong></div></div>`).join('')+'</div>';
}
function choice(act,glyph,label,sub,right='',current=false){
    return `<button class="choice ${current?'on':''}" data-act="${act}"><span class="row">${icon(glyph)}<span><b>${label}</b><small>${sub}</small></span></span><span class="lilac">${right || icon('up')}</span></button>`;
}
const tickValue = (id) => `<span data-read="${id}"></span>`;
function scope(){
    const b=batch();
    const item=`<button class="orecard" data-act="focus-ore" title="单独观察矿体">
        <img src="${image('ore')}" alt=""><span><b>${b.name}</b><small>${modes[b.mode]}　·　${b.level} 配方</small></span>${icon('up')}</button>`;
    const progress=`<div class="spread"><span id="phase"></span><strong id="percent"></strong></div>
        <div class="track"><button id="play" class="square" data-act="play"></button>
        <input id="seek" type="range" aria-label="回放进度，单位为刻" min="0" max="${b.duration}" step="1" value="${s.tick}"></div>
        <div class="spread small muted"><span id="tally"></span><span id="remain"></span></div>
        <div id="delivery" class="spread under" hidden>${link('log','核对实测交付')}${link('next','预览下批')}</div>`;
    let pane=card('batch','当前作业','target',item+progress);
    if (s.page==='structure'){
        pane=card('parts','结构分区','structure',`<div class="list">${Object.entries(parts)
            .filter(([k])=>k!=='ore').map(([k,[g,t,meta]])=>choice('focus-'+k,g,t,meta,'',s.focus===k)).join('')}</div>`);
    }
    if (s.page==='observe'||s.page==='structure'){
        const [glyph,title,meta,text]=parts[s.focus];
        pane+=card('detail',title,glyph,`<div class="list">${s.page==='structure'?'':'<b class="num">'+meta+'</b>'}<p class="muted small">${text}</p></div>`);
    } else {
        pane+=card('out','预计产出','box',outputs(b,2)+`<div class="spread under small muted"><span>${b.items.length} 种　·　${total(b)} 件</span>${link('io','查看明细')}</div>`);
    }
    if(s.page==='structure'){
        pane+=card('ports','指挥桥接线','bridge',line('西面 / 东面','物品输入 / 输出')+line('上方 / 下方','能源 / 流体输入'));
    }else if(s.page==='control'){
        pane+=card('next','下批设置','parameters',line('本批模式',modes[b.mode])+line('下批模式',modes[s.next])+
            `<div class="note under">${s.next===b.mode?'沿用本批模式。':'本批继续执行。下批按新模式匹配配方。'}</div>`);
    }else{
        pane+=card('rings','双环状态','ring',
            line('赤道主环',tickValue('main'),'main')+line('采掘环',tickValue('outer'),'tilt')+line('聚焦环',tickValue('gate'),'target')+
            `<div class="spread under small muted"><span>倾角 60°</span>${link('structure','查看结构')}</div>`);
    }
    $('side').innerHTML=pane;
    if(flat)$('side').querySelectorAll('[data-act^="focus-"]').forEach(el=>el.disabled=true);
}
function meters(){
    const data=[['bolt','当前功率','eu','EU/t','gold'],['clock','剩余工作刻','left','t','lilac'],['data','本批已耗电','cost','EU','']];
    $('meters').innerHTML=data.map(([glyph,label,id,unit,cls])=>`<div class="meter ${cls}">
        <span class="row">${icon(glyph)}${label}</span><strong class="num">${tickValue(id)} <span class="unit">${unit}</span></strong></div>`).join('');
}
function tools(){
    $('tools').innerHTML=`<div class="tool glass">${small('reset','reset_view','复位当前视角 · Home')}
    ${small('spin','orbit','切换双环自转')}<span class="line"></span>
    ${Object.entries(parts).map(([key,[glyph,label]])=>small('focus-'+key,glyph,label)).join('')}</div>
    <div class="tool glass">${small('out','zoom_out','缩小')}<button id="zoom" data-act="normal" title="恢复至 100%"></button>
    ${small('in','zoom_in','放大')}<span class="line"></span>${small('wide',s.wide?'exit_fullscreen':'observe',s.wide?'返回终端 · Esc':'沉浸观测 · F')}</div>`;
    $('zoom').textContent=Math.round(s.zoom*100)+'%';
    const spin=$('tools').querySelector('[data-act=spin]');
    spin.disabled=s.reduced || !!renderer?.software;
    spin.setAttribute('aria-pressed',String(s.spin&&!spin.disabled));
    if(spin.disabled) spin.title=s.reduced?'减弱动效已开启':'软件渲染下仅支持手动旋转';
    $('tools').querySelector('[data-act=focus-'+s.focus+']').setAttribute('aria-pressed','true');
    const [,title,meta]=parts[s.focus];
    $('model').classList.toggle('closeup',s.focus==='ore');
    $('focusCaption').innerHTML=!s.wide && s.inspector || s.focus==='all'?'':`<b>${title}</b><small>${meta}</small>`;
    if(flat) $('tools').querySelectorAll('button:not([data-act=wide])').forEach(b=>b.disabled=true);
}
function dock(){
    $('dock').innerHTML=`<button data-act="pause" class="primary" id="pause"></button>
      ${button('recipes','recipe','查看配方')}${button('log','log','采矿记录')}
      <span class="dockline"></span>${button('mode','io','切换模式','设置下一批的采矿模式')}`;
}
function model(){
    renderer?.set({phase:fraction(),power:active()?1:0,spin:s.spin && !$('popup').open,reduced:s.reduced,
                   zoom:s.zoom,focus:s.focus});
}
function update(){
    const b=batch(), p=fraction(), percent=(100*p).toFixed(1)+'%', power=active();
    const values={eu:fmt(power?b.eu:0),left:b.duration-s.tick,cost:fmt(s.tick*b.eu), t:s.tick,
        main:power?'正向 · 3,600 t/圈':'静止', outer:power?'反向 · 1,440 t/圈':'静止',
        gate:!power||p<.06?'已收拢':p<.155?'展开中':p<.93?'已展开':'收拢中',
        status:desc(), running:end()?'回放结束':s.stopped?'已暂停':'采矿中'};
    document.body.dataset.idle=String(!power);
    document.querySelectorAll('[data-read]').forEach(e=>e.textContent=values[e.dataset.read]);
    $('condition').textContent=values.running+'　·　'+modes[b.mode];
    $('stateDetail').textContent='结构已成型　·　'+(s.next!==b.mode?'下批 '+modes[s.next]:'离线样本');
    if($('seek')) updateSeek(b,percent,values.left);
    const pause=end()?'重新回放':s.stopped?'继续采矿':'暂停采矿';
    document.querySelectorAll('[data-act="pause"]').forEach(el=>{
        if(el.textContent!==pause)el.innerHTML=icon(end()||s.stopped?'resume':'pause')+pause;
    });
    document.querySelectorAll('.range').forEach((el,i)=>{
        const [,a,z]=timeWindows[i];
        el.style.setProperty('--p',percent);
        el.classList.toggle('live',power&&p*100>=a&&p*100<z);
    });
    $('emptyOre').hidden=s.focus!=='ore'||p<.855||flat;
    model();
}
function updateSeek(b,percent,left){
    $('percent').textContent=percent;
    $('phase').textContent=desc();
    $('tally').textContent=`${s.tick} / ${b.duration} 刻`;
    $('remain').textContent=`剩余 ${left} 刻`;
    $('seek').value=s.tick;
    $('seek').style.setProperty('--pct',percent);
    $('seek').setAttribute('aria-valuetext', $('tally').textContent+'，'+desc());
    $('delivery').hidden=!end();
    const title=s.playing?'定格进度':end()?'从头回放':'播放采矿过程';
    if($('play').title!==title){
        $('play').title=title;
        $('play').setAttribute('aria-label',title);
        $('play').innerHTML=icon(s.playing?'pause':'resume');
    }
}

function tabs(names){
    return `<div class="tabs">${names.map((n,i)=>button('tab-'+i,'',n,'',i===s.tab?'on':'')).join('')}</div>`;
}
const block=(heading,html)=>`<div class="block">${heading?'<h3>'+heading+'</h3>':''}${html}</div>`;
const note=t=>`<div class="note">${t}</div>`;
function job(){
    const b=batch(), duration=b.duration;
    let html=tabs(['本批','投入','产出','配方']);
    const id=`<code>${b.id}</code>`;
    if(s.tab===0){
        const bars=timeWindows.map(([name,a,z,jump])=>`<button class="timebar" title="跳到 ${jump}% 并查看模型" data-act="step-${jump}">
            <span>${name}</span><span class="range" style="--a:${a}%;--b:${100-z}%"></span><small>${a} – ${z}%</small></button>`).join('');
        html+=`<div class="list">${block('',`<div class="spread"><h2>${b.name}</h2><b class="lilac">${tickValue('status')}</b></div>
            ${line('工作进度',tickValue('t')+' / '+duration+' 刻')+line('单批总耗电',fmt(duration*b.eu)+' EU')}${id}`)}
            ${block('采矿过程',bars)}${note('选择工序可跳到对应时刻。工序可以并行，进度达到 100% 后仍需核对交付回执。')}</div>`;
    }else if(s.tab===1||s.tab===2){
        html+=inout(s.tab===1);
    }else{
        html+=`<div class="list">${samples.map((obj,i)=>choice('recipe-'+i,'recipe',obj.name+'　·　'+obj.level,
            modes[obj.mode]+'　 /　'+fmt(obj.eu)+' EU/t　 /　'+obj.duration+' 刻',s.sample===i?'当前样本':'详情',i===s.sample)).join('')}
            ${note('这里收录三组实测样本。切换样本会重置回放进度，游戏内配方和存档保持不变。')}</div>`;
    }
    return html;
}
function inout(input){
    const b=batch();
    return `<div class="list">${input?block('本批投入',line('物品',b.material)+line('流体',b.fluid)+line('工作功率',fmt(b.eu)+' EU/t')+line('工作时长',b.duration+' 刻')):
       block('本批预计产出',outputs(b)+line('合计',total(b)+' 件'))}
       ${block('朝南接线',line(input?'物品输入总线':'物品输出总线',input?'主控西面':'主控东面')+
       (input?line('能源仓','主控上方')+line('流体输入仓','主控下方'):'')+link('focus-bridge','查看指挥桥'))}
       ${note(input?'已投入的材料保留在本批。切换模式只影响下一次配方匹配。':'产出数量取自配方。回放结束后，请在采矿记录中核对原始样本的交付结果。')}</div>`;
}
function control(){
    const b=batch();
    const toggle=(key,glyph,title,sub)=>choice(key,glyph,title,sub,s[key]?'已开启':'已关闭',s[key]);
    if(s.tab===1) return tabs(['机器设置','终端偏好'])+`<div class="list">
        ${toggle('reduced','orbit','减弱动效','固定双环角度，保留手动旋转和进度跳转。')}
        ${toggle('contrast','observe','高对比度','加深面板底色，提亮文字和边框。')}
        ${choice('keys','key','操作指南','查看键盘操作与回放说明。')}
        ${button('restore','reset_view','恢复默认视图','','boxed')}</div>`;
    return tabs(['机器设置','终端偏好'])+`<div class="list">
        <div class="half">${block('本批作业',line(b.name,tickValue('running'))+line('当前模式',modes[b.mode]))}
        ${block('下批配方',line('匹配模式',modes[s.next])+link('mode','切换模式'))}</div>
        ${block('暂停与恢复',`<p>暂停后停止切割与耗电，保留本批材料和工作进度。结构成型时，指挥桥平台始终保留。</p>
            <div class="under">${button('pause','control','暂停采矿','','boxed')}</div>`)}
        ${choice('samples','log','切换回放样本','查看 UHV、UEV 与行星采束的实测批次。')}
        ${note('当前为离线交互稿。所有设置只影响本页，不会向服务器发送指令。')}</div>`;
}
function diagnostics(){
    return `<div class="list under">
        ${block('结构与接口',line('样本结构','已成型 · 333,934 格')+line('区块覆盖','210 列')+line('接口面板','5 × 3 格')+line('环心坐标','256, 152, 256'))}
        ${block('当前回放',line('工序',tickValue('status'))+line('工作功率',tickValue('eu')+' EU/t')+line('本批已耗电',tickValue('cost')+' EU'))}
        ${block('结构失效时',`<p>检查环体是否缺件、相关区块是否全部加载。结构失效后平台会消失，请先离开平台再拆除方块。</p>`)}
        ${note('读数来自隔离测试样本与本地回放。实际供电、仓室余量和区块加载情况需在游戏中核对。')}</div>`;
}
function log(){
    const entries=[
        ['行星采束　·　工作第 90 / 120 刻','下批改为星核解构，本批继续执行。'],
        ['行星采束　·　已交付 580 件','工作 120 刻，消耗 58,982,400 EU。'],
        ['含金小行星　·　工作第 130 / 320 刻','暂停 113 刻，已耗电保持在 272,629,760 EU。'],
        ['含金小行星　·　工作第 184 / 320 刻','已恢复开采，本批已耗电 385,875,968 EU。'],
        ['星核解构　·　已交付 80 件','粗金 48 件、粗银 32 件，完成回执 1,230,463。']
    ];
    return tabs(['双批次记录','UEV 记录'])+`<div class="list">
        ${note(s.tab?'Alpha.6　·　UEV 独立样本，已交付 208 件。':'Alpha.7　·　两个实测批次共工作 440 刻，消耗 730,071,040 EU。')}
        <div class="under">${(s.tab?[
            ['铂金星核　·　工作第 195 / 480 刻','暂停 110 刻，已耗电保持在 1,635,778,560 EU。'],
            ['铂金星核　·　工作第 276 / 480 刻','恢复后继续解构，本批已耗电 2,315,255,808 EU。'],
            ['星核解构　·　已交付 208 件','消耗 4,026,531,840 EU，完成回执 1,230,306。']
        ]:entries).map(([title,detail])=>`<div class="logitem"><b>${title}</b><small>${detail}</small></div>`).join('')}</div>
        ${button('samples','resume','回放实测样本','','boxed')}</div>`;
}
const view=()=>['home','observe','structure'].includes(s.page);
function draw(){
    const [glyph,label]=pageList[s.page];
    document.body.classList.toggle('reduced',s.reduced);
    document.body.classList.toggle('contrast',s.contrast);
    document.body.classList.toggle('wide',s.wide);
    $('app').classList.toggle('inspectless',!s.inspector);
    document.querySelector('h1').textContent=label;
    $('window').innerHTML=small('settings','settings','终端偏好')+small('wide','fullscreen','沉浸观测 · F')+small('close','close','关闭终端');
    $('nav').innerHTML=`<div class="navtitle row">${icon('menu')}页面导航</div>`+
        Object.entries(pageList).map(([key,[g,t]],i)=>`${i===7?'<hr>':''}<button data-page="${key}" title="${t} · Alt + ${i+1}" ${s.page===key?'aria-current="page"':''}>${icon(g)}${t}</button>`).join('');
    $('help').innerHTML=small('keys','key','操作指南 · ?')+small('inspect',s.inspector?'inspector_hide':'inspector_show',s.inspector?'隐藏读数':'显示读数')+small('back','back','返回 · Esc');
    $('viewer').hidden=!view();
    $('page').hidden=view();
    if(!view()){
        const content={job,io:()=>tabs(['投入','产出'])+inout(!s.tab),diagnostics,control,log}[s.page]();
        $('page').innerHTML=`<div class="spread"><h2>${icon(glyph)}${label}</h2>${link('home','返回总览')}</div>`+content;
    }
    tools();scope();meters();dock();update();
}
function navigate(page,tab=(page==='log'&&s.sample===1)?1:0){
    s.page=page;
    s.tab=tab;
    s.wide=false;
    if(page==='home'){s.focus='all';s.zoom=1;}
    if(page==='structure'||page==='observe'){
        s.inspector=true;
        if(page==='structure'&&!flat) s.focus='equator';
        else s.focus='all';
        s.zoom=1;
    }
    draw();
    $('page').scrollTop=0;
    $('side').scrollTop=0;
    if(matchMedia('(max-width:900px)').matches) $('nav').querySelector('[aria-current]')?.scrollIntoView({block:'nearest',inline:'nearest'});
}
function focusPart(key){
    if(flat){notify('当前设备仅提供静态预览');return;}
    if(!view()&&!s.wide) s.page='observe';
    s.focus=key;s.zoom=1;
    if(s.page==='home' && key!=='all' && !s.wide) s.page='observe';
    if(s.wide){tools();update();}else draw();
    if(matchMedia('(max-width:900px)').matches) $('viewer').scrollIntoView({block:'center'});
}
function freeze(){
    clearInterval(timer);
    s.playing=false;
}
function play(){
    if(s.playing){freeze();update();return;}
    if(end())s.tick=0;
    s.stopped=false;s.playing=true;
    const start=performance.now(), base=s.tick;
    timer=setInterval(()=>{
        s.tick=Math.min(batch().duration,base+Math.floor((performance.now()-start)/50));
        if(end()){freeze();notify('回放已到达终点，可在采矿记录中核对实际交付。');}
        update();
    },50);
    update();
}
function useSample(i){
    freeze();
    s.sample=i;s.tick=batch().at;s.stopped=false;s.next=batch().mode;
    s.inspector=true;closed.delete('batch');
    navigate('home');renderer?.reset();
    notify(batch().source+' 样本 · '+batch().name);
}

function dialog(title,body,controls='',close=true){
    const pop=$('popup');
    pop.innerHTML=`<div class="spread"><h2 id="dialogTitle">${title}</h2>${close?small('dismiss','close','关闭'):''}</div>
        <div class="list">${body}</div>${controls?'<div class="actions">'+controls+'</div>':''}`;
    pop.setAttribute('aria-labelledby','dialogTitle');
    if(!pop.open)pop.showModal();
    pop.querySelector('button')?.focus();
    model();
}
function mode(){
    dialog('下批采矿模式',modes.map((name,i)=>choice('choose-'+i,i?'main':'mine',name,
        i?'沿用 GTL 太空采矿配方和原有条件。':'使用裂陨专用的星核解构配方。',i===draft?'已选':'选择',i===draft)).join('')+
        note('保留本批材料和进度。回放结束后，选择「预览下批」可载入对应模式的样本。'),
        button('dismiss','','取消')+button('apply','confirm','确认设置','','primary'));
}
function recipe(i){
    const b=samples[i];
    dialog(b.name,block('',line('模式',modes[b.mode])+line('物品',b.material)+line('流体',b.fluid)+line('耗电',fmt(b.eu)+' EU/t × '+b.duration+' 刻'))+
        outputs(b)+`<code>${b.id}</code>`+note('载入离线样本将重置本页进度和下批设置。'),
        button('dismiss','','返回')+button('sample-'+i,'resume','载入样本','','primary'));
}
function modalClose(){ $('popup').close();model(); }
function wide(){
    if(!view()&&!s.wide){s.wide=true;$('page').hidden=true;$('viewer').hidden=false;}
    else s.wide=!s.wide;
    document.body.classList.toggle('wide',s.wide);
    if(!s.wide)draw();
    else {tools();model();$('model').focus({preventScroll:true});}
}
function back(){
    if($('popup').open) modalClose();
    else if(s.wide) wide();
    else if(s.page!=='home')navigate('home');
    else if(!s.inspector){s.inspector=true;draw();}
    else act('close');
}
function act(code){
    const [key,param]=code.split('-');
    switch(key){
        case 'fold':{
            const pos=$('side').scrollTop;
            if(closed.has(param))closed.delete(param);else closed.add(param);
            scope();update();$('side').scrollTop=pos;break;
        }
        case 'play':play();break;
        case 'pause':
            if(end()||s.stopped){play();notify('正在回放采矿过程');}
            else{freeze();s.stopped=true;update();notify('已模拟停机 · 本批进度保留');}
            break;
        case 'spin':s.spin=!s.spin;tools();model();notify(s.spin?'模型自转已开启':'模型自转已关闭，采矿读数保留');break;
        case 'normal':case 'in':case 'out':
            s.zoom=key==='normal'?1:Math.min(2,Math.max(.6,s.zoom+(key==='in' ? .1 : -.1)));
            $('zoom').textContent=Math.round(s.zoom*100)+'%';model();break;
        case 'focus':focusPart(param);break;
        case 'reset':renderer?.reset();break;
        case 'tab':navigate(s.page,+param);break;
        case 'step':freeze();s.stopped=false;s.tick=Math.round(+param*batch().duration/100);s.inspector=true;closed.delete('batch');navigate('home');break;
        case 'mode':draft=s.next;mode();break;
        case 'choose':draft=+param;mode();$('popup').querySelector('.on').focus();break;
        case 'apply':
            s.next=draft;modalClose();draw();
            document.querySelector(modeSource+' [data-act="mode"]')?.focus({preventScroll:true});
            notify('下批模式预览 · '+modes[s.next]);break;
        case 'next':dialog('预览下批 · '+modes[s.next],samples.map((b,i)=>b.mode===s.next?
            choice('start-'+i,'resume',b.name,b.level+'　·　'+b.duration+' 刻，从头回放'):'').join('')+
            note('下一批使用离线样本，演示配方切换。实际开采仍需匹配投入并满足供电条件。'));break;
        case 'start':modalClose();useSample(+param);s.tick=0;play();break;
        case 'recipe':recipe(+param);break;
        case 'samples':dialog('实测批次回放',samples.map((b,i)=>choice('recipe-'+i,'mine',b.name,b.source+'　·　'+b.level+'　·　'+modes[b.mode])).join(''));break;
        case 'sample':modalClose();useSample(+param);break;
        case 'recipes':navigate('job',3);break;
        case 'io':navigate('io',1);break;
        case 'settings':navigate('control',1);break;
        case 'contrast':case 'reduced':s[key]=!s[key];draw();break;
        case 'restore':Object.assign(s,{contrast:false,reduced,spin:!reduced,zoom:1,focus:'all',inspector:true});closed.clear();draw();renderer?.reset();notify('已恢复默认视图');break;
        case 'inspect':s.inspector=!s.inspector;draw();break;
        case 'wide':wide();break;
        case 'keys':
            dialog('操作指南',block('整机观测','<p>拖动或按方向键旋转，滚轮或加减键缩放。Home 复位视角，F 切换沉浸观测。工具栏可单独查看环体、指挥桥与矿体。</p>')+
                block('采矿回放','<p>拖动右侧进度条逐刻查看，播放键按每秒 20 刻演示。定格保留工作画面，暂停采矿会停束并保留本批进度。</p>')+
                block('终端导航','<p>Alt + 1 至 8 切换页面，Tab 选择控件，Enter 确认，Esc 返回。终端偏好中可开启高对比度或减弱动效。</p>')+
                note('本稿在本地重演测试数据。界面数字随回放推算，采矿记录保留实测结果。'));
            break;
        case 'close':freeze();update();dialog('裂陨 · 双星环采矿阵列','<p>终端预览已关闭。本页保留当前样本与设置。</p>',button('dismiss','back','返回终端','','primary'),false);break;
        case 'dismiss':modalClose();break;
        case 'back':back();break;
        default:if(pageList[key]) navigate(key);
    }
}
document.addEventListener('click',e=>{
    const b=e.target.closest('button');
    if(!b||b.disabled)return;
    const keyboard=e.detail===0;
    if(b.dataset.act==='mode')modeSource=b.closest('#page')?'#page':'#dock';
    if(b.dataset.page) navigate(b.dataset.page);
    else if(b.dataset.act)act(b.dataset.act);
    if(keyboard&&!b.isConnected && !$('popup').open && document.activeElement===document.body){
        const key=b.dataset.act?'data-act':'data-page';
        (document.querySelector(`button[${key}="${b.getAttribute(key)}"]`)||$('nav').querySelector('[aria-current]'))?.focus({preventScroll:true});
    }
});
document.addEventListener('input',e=>{
    if(e.target.id==='seek'){freeze();s.tick=+e.target.value;update();}
});
document.addEventListener('keydown',e=>{
    if($('popup').open||e.defaultPrevented||e.ctrlKey||e.metaKey)return;
    if(e.altKey && /^[1-8]$/.test(e.key)){e.preventDefault();navigate(Object.keys(pageList)[+e.key-1]);return;}
    if(e.key==='Escape')back();
    else if(e.key==='?'||e.key==='？'||(e.shiftKey&&(e.code==='Slash'||e.key==='/')))act('keys');
    else if(e.key.toLowerCase()==='f')wide();
});
$('popup').addEventListener('close',model);
document.addEventListener('visibilitychange',()=>{if(document.hidden){freeze();update();}});
paintSky($('sky'));
draw();
function fallback(error){
    flat=true;
    renderer?.dispose();renderer=null;
    $('still').src=image('still');$('still').hidden=false;
    $('model').hidden=true;$('working').hidden=true;$('flat').hidden=false;
    s.focus='all';draw();
    document.body.dataset.ready='flat';
    console.warn('静态参考图',String(error));
}
$('model').addEventListener('webglcontextlost',()=>fallback('WebGL context lost'));
mountOrbit($('model'),zoom=>{
    s.zoom=zoom;$('zoom').textContent=Math.round(zoom*100)+'%';
}).then(api=>{
    renderer=api;
    tools();model();
    $('working').hidden=true;
    document.body.dataset.ready='3d';
}).catch(fallback);
})();
