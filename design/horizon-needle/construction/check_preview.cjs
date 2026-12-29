// Run with Node and Playwright. Set CHROMIUM_PATH to use a local Chromium executable.
const assert = require('node:assert/strict');
const { resolve } = require('node:path');
const { pathToFileURL } = require('node:url');
const { chromium } = require('playwright');

const url = pathToFileURL(resolve(__dirname, '../preview.html')).href;
const desktop = { width: 960, height: 600 };

// Read immediately after drawing to avoid relying on a preserved back buffer.
// Looking straight at the stern, the inner 62% of the shadow clears the four jaws.
function checkLight() {
  const w=canvas.width, h=canvas.height, camera={...projection(w,h),w,h};
  function sample(overrides) {
    renderer.draw(camera,{...settings,...overrides});
    const out=new Uint8Array(w*h*4);
    gl.readPixels(0,0,w,h,gl.RGBA,gl.UNSIGNED_BYTE,out);
    if (gl.getError()!==gl.NO_ERROR) throw Error('Readback failed');
    return out;
  }
  const withLens=sample({lights:false}), plain=sample({lights:false,lens:false});
  const lensOnly=sample({lights:false,sky:false}), plainOnly=sample({lights:false,sky:false,lens:false});
  const lit=[0,3.2,6].map(time=>sample({lights:true,time,fx:true}));
  const unlitSky=sample({sky:false,fx:true,lights:true,time:1.2});
  const unlitPlain=sample({sky:false,lens:false,fx:true,lights:true,time:1.2});
  if(unlitSky.some((value,i)=>value!==unlitPlain[i]))
    throw Error('Lens changed an effect without the sky');
  const center=axis=>axis.reduce((s,v,i)=>s+v*(sphere[i]+.5),0);
  const cx=w/2+(center(camera.right)-camera.center[0])*camera.pixels;
  const cy=h/2+(center(camera.up)-camera.center[1])*camera.pixels;
  const radius=26.25*camera.pixels;
  let black=0, near=0, altered=0, far=0, litCoreMax=0;
  for(let y=0;y<h;y++) for(let x=0;x<w;x++){
    const i=4*(y*w+x), d=Math.hypot(x+.5-cx,y+.5-cy)/radius;
    let change=0;
    for(let j=i;j<i+3;j++){
      change=Math.max(change,Math.abs(withLens[j]-plain[j]));
      if(lensOnly[j]!==plainOnly[j]) throw Error('Lens drew a layer without the background');
      if(d<.62 && (plain[j] || withLens[j] || plainOnly[j])) throw Error('Light inside shadow');
      if(d<.62) for(const image of lit) litCoreMax=Math.max(litCoreMax,image[j]);
    }
    if(d<.62) black++;
    if(d>1.06 && d<1.7) { near++; if(change>=4) altered++ }
    if(d>4.05) { far++; if(change>1) throw Error('Lens moved the distant field') }
  }
  if(black<500 || far<500 || altered<.10*near) throw Error('Missing stern shadow or angular deflection');
  if(litCoreMax!==0) throw Error('Light or FX crossed the black core, max RGB '+litCoreMax);
  return {black,near,altered,far,litCoreMax};
}

function checkPulse(){
  const w=canvas.width,h=canvas.height,camera={...projection(w,h),w,h};
  function draw(time,fx,lights=true,ignition=1) {
    renderer.draw(camera,{...settings,lights,fx,time},ignition);
    const raw=new Uint8Array(w*h*4);
    gl.readPixels(0,0,w,h,gl.RGBA,gl.UNSIGNED_BYTE,raw);
    if(gl.getError()!==gl.NO_ERROR) throw Error('FX readback failed at '+time);
    return raw;
  }
  function identical(a,b,reason) {
    const first=a.findIndex((byte,i)=>byte!==b[i]);
    if(first!==-1) throw Error(reason+' at byte '+first);
  }
  // Subtract the same-phase hull pulse before testing motion. Static extra lights over
  // the old animated ship must not pass as independently animated effects.
  function sample(time) {
    const base=draw(time,false), fx=draw(time,true);
    const residual=new Int16Array(fx.length);
    for(let i=0;i<fx.length;i++) residual[i]=fx[i]-base[i];
    return {base,fx,residual};
  }
  function diff(a,b) {
    let pixels=0, energy=0;
    for(let i=0;i<a.length;i+=4) {
      const delta=Math.max(Math.abs(a[i]-b[i]),Math.abs(a[i+1]-b[i+1]),Math.abs(a[i+2]-b[i+2]));
      if(delta>=4) pixels++;
      energy+=delta;
    }
    return {pixels,energy};
  }
  const start=sample(0), crest=sample(3.2), mid=sample(5.5);
  for (const [t,s] of [[0,start],[5.5,mid]]) {
    identical(s.fx,draw(t+8,true),'FX lost eight-second phase');
    identical(s.base,draw(t+8,false),'Hull pulse lost eight-second phase');
  }
  const off=draw(0,false,false);
  for (const time of [0,3.2,5.5]) {
    identical(off,draw(time,true,false),'FX drew with main lights off at '+time);
    if(time) identical(off,draw(time,false,false),'Hull changed with main lights off at '+time);
  }
  const pulse=diff(start.base,crest.base).pixels;
  const lit=diff(start.fx,crest.fx).pixels;
  const visible=[start,crest,mid].map(s=>diff(s.base,s.fx).pixels);
  const changes=[crest,mid].map(s=>diff(s.residual,start.residual));
  const seam=diff(sample(7.999).residual,sample(.001).residual).energy;
  const ignition=diff(draw(3.2,true,true,.173),crest.fx).pixels;
  identical(draw(3.2,false,true,.173),crest.base,'Formation wave ignored the FX switch');
  if(ignition<200) throw Error('No visible wave on formation: '+ignition);
  const peak=Math.max(...changes.map(d=>d.energy));
  if(pulse<50 || lit<50) throw Error('Missing hull pulse: '+[pulse,lit]);
  if(visible.some(n=>n<w*h*.04)) throw Error('FX not clearly visible: '+visible);
  if(changes.some(d=>d.pixels<w*h*.02)) throw Error('Too little FX motion: '+JSON.stringify(changes));
  if(seam>peak*.25) throw Error('FX discontinuity at 8 s: '+seam+' / '+peak);
  return {pulse,lit,visible,changes,seam,peak,ignition};
}

async function check(page) {
  const click = selector => page.locator(selector).click();
  const key = name => page.keyboard.press(name);
  const pose = () => page.evaluate(() => [yaw, pitch, zoom, panX, panY, focalPoint, canvas.width, canvas.height]);
  const fx = page.locator('#fx');
  async function expectFx(enabled) {
    assert(await fx.isEnabled());
    assert.equal(await page.evaluate(() => settings.fx), enabled);
    assert.equal(await fx.getAttribute('aria-pressed'), String(enabled));
  }

  // Wait for the queued draw. A silent switch back to blocks must fail the Shader test.
  async function frameReady(formed) {
    await page.evaluate(() => new Promise(done => requestAnimationFrame(() => requestAnimationFrame(done))));
    const result = await page.evaluate(() => {
      if (!available || !notice.hidden || !$('#fallback').hidden) {
        throw Error(notice.textContent || $('#fallback').textContent);
      }
      for (const b of document.querySelectorAll('button, input')) {
        if (!b.offsetWidth || b.closest('dialog')) continue;
        const r = b.getBoundingClientRect();
        if (b.scrollWidth > b.clientWidth+1 || b.scrollHeight > b.clientHeight+1 ||
            !b.contains(document.elementFromPoint(r.left+r.width/2, r.top+r.height/2))) {
          throw Error('Clipped or covered control: ' + (b.id || b.textContent));
        }
      }
      const root = document.documentElement;
      return [isFormed, $('#formed').getAttribute('aria-pressed'), !!renderer || !isFormed,
        root.scrollWidth-innerWidth, root.scrollHeight-innerHeight, gl.getError()];
    });
    assert.deepEqual(result, [formed, String(formed), true, 0, 0, 0]);
  }

  await page.goto(url);
  await frameReady(true);
  assert.deepEqual(await page.evaluate(() => [playing, settings.time, settings.lights, settings.sky, settings.exposure]),
    [false, 0, true, true, 1]);
  await expectFx(true);
  console.log('Pulse and FX pixel checks',await page.evaluate(checkPulse));
  await click('#views button:nth-child(4)');
  await frameReady(true);
  console.log('Aft optical check',await page.evaluate(checkLight));
  await fx.press('Enter');
  await frameReady(true);
  await expectFx(false);
  assert.deepEqual(await page.evaluate(() => [settings.lights, settings.lens, playing, settings.time]),
    [true, true, false, 0]);
  await fx.press('Space');
  await expectFx(true);
  await click('#lens');
  await fx.click();
  await frameReady(true);
  await expectFx(false);
  assert.equal(await page.evaluate(()=>settings.lens),false);
  for (const id of ['#lights', '#sky', '#lowLight']) await click(id);
  await frameReady(true);
  assert(await page.locator('#motion').isDisabled());
  assert(await page.locator('#lens').isDisabled());
  assert.deepEqual(await page.evaluate(() => [settings.lights, settings.sky, settings.exposure]), [false, false, .18]);
  await click('#reset');
  await expectFx(true);
  assert(await page.evaluate(()=>settings.lens));
  await click('#motion');
  await page.waitForFunction(() => playing && settings.time > 0);
  await click('#lights');
  await frameReady(true);
  assert(await fx.isDisabled());
  assert.equal(await fx.getAttribute('aria-pressed'), 'false');
  const frozen = await page.evaluate(() => settings.time);
  await page.locator('canvas').focus();
  await key('Space');
  await frameReady(true);
  assert.deepEqual(await page.evaluate(() => [settings.lights, settings.fx, playing, settings.time, frame]),
    [false, true, true, frozen, null]);
  await click('#lights');
  await page.waitForFunction(t => playing && settings.time !== t, frozen);
  await expectFx(true);
  await fx.click();
  await expectFx(false);
  assert.deepEqual(await page.evaluate(() => [settings.lights, settings.lens, playing]), [true, true, true]);
  await page.locator('canvas').focus();
  await key('Space');
  const paused = await page.evaluate(() => settings.time);
  await frameReady(true);
  assert.deepEqual(await page.evaluate(() => [playing, settings.time]), [false, paused]);
  await fx.click();
  await expectFx(true);
  assert.equal(await page.evaluate(() => settings.time), paused);
  await fx.click();

  await key('b');
  await frameReady(false);
  await click('#views button:nth-child(5)');
  await page.locator('canvas').click();
  assert.equal(await page.locator('#coords').innerText(), '44, 49, 8');
  assert.equal(await page.locator('#delta').innerText(), '0, 0, 0');
  await key('Escape');
  assert(await page.locator('#picked').isHidden());

  // Independently tally the embedded X runs. Coalesce redraws while counting the layers.
  const totals = await page.evaluate(() => {
    if (H !== 99 || stages.length !== 4) throw Error('Unexpected stage count or ship height');
    $('#solo').click();
    const buttons = document.querySelectorAll('#steps button');
    const layers = Array.from({length:H}, () => new Uint32Array(palette.length));
    return stages.map((_, i) => {
      buttons[i].click();
      for (const [,y,,n,id,s] of runs) if (s === i+1) layers[y][id] += n;
      for (let y=0; y<H; y++) {
        slider.value = y;
        slider.dispatchEvent(new Event('input'));
        if (!single || stage !== i+1 || Number($('#level').textContent) !== y ||
            visibleCounts().some((v,id) => v !== layers[y][id])) {
          throw Error('Wrong block count for stage ' + (i+1) + ', Y=' + y);
        }
      }
      return total(counts[H]);
    });
  });
  assert.deepEqual(totals, [9943, 50412, 94716, 110711]);
  await click('#steps button:first-of-type');
  await key('f');
  await frameReady(true);
  await expectFx(false);
  assert.equal(await page.evaluate(() => settings.time), paused);
  await click('#views button:nth-child(6)');
  await frameReady(false);
  await page.locator('canvas').focus();
  await key('Enter');
  assert.equal(await page.locator('#coords').innerText(), '44, 47, 44');
  await click('#solo');
  const cabin = await pose();
  await key('f');
  await frameReady(true);
  assert.deepEqual(await pose(), cabin);
  await click('#materials');
  assert.equal(await page.locator('tfoot td:last-child').innerText(), '110,711');
  await key('Escape');
  await key('b');
  await frameReady(false);
  assert.deepEqual(await pose(), cabin);
  assert.deepEqual(await page.evaluate(() => [stage, single, slider.value]), [2, true, '51']);

  await click('#reset');
  for (const [width,height] of [[320,768], [680,320]]) {
    await page.setViewportSize({width,height});
    await frameReady(false);
    const camera = await pose();
    await click('#formed');
    await frameReady(true);
    assert.deepEqual(await pose(), camera);
    await click('#blocks');
  }
  await click('#formed');
  await frameReady(true);
  await expectFx(false);
  const loss = await page.evaluateHandle(() => gl.getExtension('WEBGL_lose_context'));
  await loss.evaluate(ext => {
    if (!ext) throw Error('WEBGL_lose_context unavailable');
    ext.loseContext();
  });
  await page.waitForFunction(() => gl.isContextLost() && !available && !renderer && !notice.hidden);
  await loss.evaluate(ext => ext.restoreContext());
  await page.waitForFunction(() => available && !gl.isContextLost() && !!renderer);
  await frameReady(true);
  await expectFx(false);
  assert.deepEqual(await page.evaluate(() => [playing,settings.time]), [false,paused]);
  await fx.press('Space');
  await frameReady(true);
  await expectFx(true);
  await click('#blocks');
  await frameReady(false);
  await page.goto('about:blank');
  await page.goto(url + '#blocks');
  await frameReady(false);
  assert.equal(await page.evaluate(() => renderer === null), true);
  // Switching in reduced motion keeps the still. With full motion, formation
  // starts once and finishes without resetting the eight-second loop.
  await key('f');
  await frameReady(true);
  assert.deepEqual(await page.evaluate(()=>[playing,ignition]),[false,1]);
  await page.emulateMedia({reducedMotion:'no-preference'});
  await page.goto('about:blank');
  await page.goto(url);
  await page.waitForFunction(()=>isFormed && playing && settings.fx && settings.time>0);
  await key('b');
  await frameReady(false);
  await key('f');
  await page.waitForFunction(()=>isFormed && ignition>0 && ignition<1);
  await page.waitForFunction(()=>ignition===1);
  assert.equal(await page.evaluate(()=>playing && settings.lights && settings.fx),true);
  await page.emulateMedia({reducedMotion:'reduce'});
  await page.waitForFunction(()=>!playing && frame===null);
  await frameReady(true);
  console.log('Autoplay, formation wave and reduced motion passed');
}

async function main() {
  const hardware=process.argv.includes('--hardware');
  const browser = await chromium.launch({
    executablePath: process.env.CHROMIUM_PATH || undefined, headless: true,
    args: ['--disable-background-networking',...(hardware ?
        ['--enable-gpu','--use-angle=d3d11'] : ['--use-angle=swiftshader', '--enable-unsafe-swiftshader'])]
  });
  const errors = [];
  try {
    const page = await browser.newPage({ offline:true, viewport:desktop, reducedMotion:'reduce', locale:'zh-CN' });
    page.on('pageerror', e => errors.push(e.message));
    page.on('console', m => { if (m.type() === 'error') errors.push(m.text()); });
    page.on('request', r => { if (r.url().split('#')[0] !== url) errors.push('Unexpected request: '+r.url()); });
    if(process.argv.includes('--rgba8')){
      // Simulate a WebGL 2 device without floating-point render targets.
      await page.addInitScript(()=>{
        const p=WebGL2RenderingContext.prototype, get=p.getExtension;
        p.getExtension=function(name) {
          return /^EXT_color_buffer_(half_)?float$/i.test(name) ? null : get.call(this,name);
        };
      });
    }
    await check(page);
    const backend=await page.evaluate(()=>{
      const ext=gl.getExtension('WEBGL_debug_renderer_info');
      return ext ? gl.getParameter(ext.UNMASKED_RENDERER_WEBGL) : gl.getParameter(gl.RENDERER);
    });
    if(hardware && (/SwiftShader|WARP|software/i.test(backend)||!backend.includes('Direct3D11'))) {
      throw Error('D3D11 hardware path unavailable: '+backend);
    }
    console.log('Backend',backend);
    if (errors.length) throw Error('Unexpected browser errors or requests');
    console.log('PASS Chromium', browser.version(), 'offline WebGL 2, 4 × 99 layers, picks, lights, FX, motion, layout, context restore');
  } finally {
    if (errors.length) console.error(errors);
    await browser.close();
  }
}

main().catch(error => { console.error(error); process.exitCode = 1; });
