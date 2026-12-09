"""Capture the real controller interaction in a new test-world copy. Never target an existing gameDir."""
import argparse
import os
from pathlib import Path
import shutil
import subprocess
import hashlib
import json
from orbital_engineering_forge import launch_args, set_options, validate_shaderpack, stage_oculus_config

def capture(args):
    src, dest = args.fixture.resolve(strict=True), args.output.resolve()
    if dest.exists() or src in dest.parents or not (src/'saves/OrbitalAccess/level.dat').is_file():
        raise ValueError("A new path outside a verified OrbitalAccess fixture is required")
    dest.mkdir(parents=True)
    for name in ('config','defaultconfigs','kubejs','resourcepacks','ldlib','packmenu','patchouli_books'):
        if (src/name).exists():
            shutil.copytree(src/name,dest/name,ignore=shutil.ignore_patterns('muonium','*.bak','zz_orbital_*.js','zz_chaos_*.js','session.lock'))
    shutil.copytree(src/'saves/OrbitalAccess',dest/'saves/OrbitalAccess',ignore=shutil.ignore_patterns('session.lock'))
    (dest/'mods').mkdir()
    for mod in (src/'mods').glob('*.jar'):
        if args.without_modern_ui and mod.name.lower().startswith('modernui-forge-'): continue
        if mod.name.startswith(('gt_shanhai-','sh_better_ui','sh-common-lib')): continue
        try: os.link(mod,dest/'mods'/mod.name)
        except OSError: shutil.copy2(mod,dest/'mods'/mod.name)
    for mod in [args.jar,args.ui,args.lib]: shutil.copy2(mod,dest/'mods'/mod.name)
    shutil.copy2(src/'options.txt',dest/'options.txt')
    set_options(dest/'options.txt',{'lang':'zh_cn','guiScale':str(args.scale),'pauseOnLostFocus':'false','fullscreen':'false','renderDistance':'8','hideGui':'false'})
    if args.spatial and not args.interactive: raise ValueError('--spatial requires --interactive')
    if args.shaderpack: validate_shaderpack(args.shaderpack)
    shader=stage_oculus_config(dest,args.shaderpack)
    (dest/'runtime-tmp').mkdir()
    probe=Path(__file__).parent/'terminal_fixture'
    (dest/'kubejs/server_scripts/zz_terminal_observation.js').write_text((probe/'server.js').read_text(encoding='utf8').replace('/*OBS_UNFORMED*/false',str(args.unformed).lower()).replace('/*SPATIAL_STATES*/false',str(args.operating_states).lower()),encoding='utf8')
    script=probe/('scale.js' if args.scale_matrix else 'before.js' if args.baseline else 'interactive.js' if args.interactive else 'after.js')
    (dest/'kubejs/client_scripts/zz_terminal_observation.js').write_text(script.read_text(encoding='utf8').replace('/*SPATIAL*/false',str(args.spatial).lower()).replace('/*WORKSPACE*/false',str(args.workspace).lower()).replace('/*SPATIAL_STATES*/false',str(args.operating_states).lower()).replace('/*OBS_HOST_Y*/166','230' if args.unformed else '166'),encoding='utf8')
    af=dest/'launch.args'
    native_properties=('jna.tmpdir','org.lwjgl.system.SharedLibraryExtractPath')
    native_dir=(dest/'runtime-tmp').as_posix()
    prefixes=tuple(f'-D{name}=' for name in native_properties)
    launch=launch_args(src/'forge.args',dest,6500,(args.width,args.height))
    properties=['"-Dgt_shanhai.terminal.trace=true"',*(json.dumps(f'-D{name}={native_dir}') for name in native_properties)]
    af.write_text('\n'.join(properties+[line for line in launch.splitlines() if not line.lstrip('"').startswith(prefixes)])+'\n',encoding='utf-8')
    (dest/'terminal-inputs.json').write_text(json.dumps({'candidate_sha256':hashlib.file_digest(args.jar.open('rb'),'sha256').hexdigest(),'size':[args.width,args.height],'gui_scale':args.scale,'shaderpack':shader['name'] if shader else None,'language':'zh_cn','fixture':src.name,'mode':'before' if args.baseline else 'after','site':'unformed' if args.unformed else 'reference machine'},indent=2))
    # NVML on Windows exposes device-wide VRAM, not the allocation of this screen.
    smi=shutil.which('nvidia-smi'); sensors=None
    no_console=getattr(subprocess,'CREATE_NO_WINDOW',0)
    try:
        if smi:
            sensors=subprocess.Popen([smi,'--query-gpu=timestamp,name,memory.used,utilization.gpu','--format=csv,nounits','-l','1','-f',str(dest/'gpu-device.csv')],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,creationflags=no_console)
        with (dest/'terminal-console.log').open('wb') as log:
            proc=subprocess.Popen([str(args.java),'@'+str(af)],cwd=dest,stdout=log,stderr=subprocess.STDOUT,creationflags=no_console)
            print(f'Forge fixture PID {proc.pid}: {dest}',flush=True)
            try:
                code=proc.wait(timeout=660)
            finally:
                if proc.poll() is None:
                    proc.terminate();proc.wait()
    finally:
        if sensors and sensors.poll() is None:
            sensors.terminate();sensors.wait()
    if args.scale_matrix:
        events = []
        for line in (dest/'terminal-console.log').read_text(encoding='utf8', errors='replace').splitlines():
            if '[TERMINAL-SCALE] ' in line:
                events.append(json.loads(line.split('[TERMINAL-SCALE] ', 1)[1]))
        (dest/'scale-evidence.json').write_text(json.dumps(events, ensure_ascii=False, indent=2), encoding='utf8')
        menus = {e['name']: e for e in events if e['type'] == 'menu'}
        cases = {e['name']: e for e in events if e['type'] == 'case'}
        failures = [e for e in events if e['type'] in ('checkFailed', 'error')]
        for name, menu in menus.items():
            if any(not (dest/'screenshots'/f'chaos-scale-{name}-{state}.png').is_file()
                   for state in ('menu', 'universe', 'full', 'drawer', 'overview')):
                failures.append(name + ': missing captured game frame')
            pack_floor = not args.without_modern_ui and any(p.name.lower().startswith('modernui-forge-') for p in (dest/'mods').glob('*.jar')) and menu['requested'][2] == 1 and menu['scale'] == 2
            if (menu['scale'] != menu['requested'][2] and not pack_floor) or menu['pixel'] != menu['requested'][:2]:
                failures.append(name + ': unexpected native dimensions or GUI scale')
        if code or set(menus) != set(cases) or len(cases) != 11 or failures or not events or events[-1]['type'] != 'complete':
            raise RuntimeError(f'Incomplete native scale matrix ({len(cases)} cases): {failures}')
        return
    names=('before',) if args.baseline else ('overview','universe','cluster','orbit','resources','schedule','diagnostics','archive')
    missing=[name for name in names if not (dest/'screenshots'/('chaos-terminal-'+name+'.png')).is_file()]
    if args.interactive:
        import re
        log=(dest/'terminal-console.log').read_text(encoding='utf8',errors='replace')
        server={(session,request,result) for session,request,result in re.findall(r'\[TERMINAL-CONTROL\] server session=(-?\d+) request=(\d+) expectedRevision=-?\d+ target=\w+ result=(\w+)',log)}
        client=set(re.findall(r'\[TERMINAL-CONTROL\] client session=(-?\d+) request=(\d+) result=(\w+)',log))
        receipts=sorted(server & client)
        (dest/'terminal-control-receipts.json').write_text(json.dumps(receipts,indent=2))
        if sum(v[2]=='APPLIED' for v in receipts)<2 or not any(v[2]=='DENIED' for v in receipts):missing.append('matched server/client receipts: stop + start + held-item rejection')
        if log.count('[CHAOS-TERMINAL] GL-PROBE PASS')<2 or '[CHAOS-TERMINAL] GL-PROBE FAIL' in log:missing.append('native non-default depth and texture binding guard at allocation and resize')
        if '[CHAOS-TERMINAL] world-only final close' not in log:missing.append('World-only close/reopen cycles')
        errors=[line for line in log.splitlines() if 'OpenGL debug message' in line and ('severity=HIGH' in line or 'GL_INVALID' in line)]
        (dest/'terminal-gl-errors.log').write_text(chr(10).join(errors),encoding='utf8')
        if errors:missing.append(f'{len(errors)} high-severity OpenGL errors')
        for case in ('fullscreen-target' ,'server-response','denied-control','orbit-selected','orbit-returned','unformed-diagnostics','unformed-schedule'):
            if not (dest/'screenshots'/('chaos-terminal-'+case+'.png')).is_file():missing.append(case)
    if args.workspace:
        outcomes=[line.split('[CHAOS-TERMINAL] SPATIAL-CHECK ',1)[1] for line in log.splitlines() if '[CHAOS-TERMINAL] SPATIAL-CHECK ' in line]
        for witness in ('workspace-opposite-receipt','workspace-restored-receipt','workspace-auth-denial',
                        'workspace-observation-closed-default','studio-drawer-consumes-wheel-drag','workspace-observation-details-focus',
                        'workspace-escape-only-parameters','workspace-escape-returns-focus','workspace-temporary-module-picker','workspace-overview-direct-controls',
                        'workspace-keyboard-visible-arm','workspace-confirm-reachable-by-tab','workspace-explicit-cancel',
                        'workspace-cancel-did-not-send-or-change-revision','workspace-menu-opens-normal-observation',
                        'workspace-observation-direct-click','workspace-actual-fullscreen','workspace-fullscreen-return-focus','workspace-escape-only-module-picker',
                        'workspace-five-native-toasts-honor-input','workspace-modules-native-draw','workspace-phase-visible-with-menu','workspace-sampled-material',
                        'workspace-glass-dark-pan','workspace-glass-dark-open','workspace-glass-bright-model','workspace-glass-bright-open'):
            if not any(result.startswith('PASS '+witness) for result in outcomes):missing.append(witness)
        for shot in ('workspace-details','workspace-primary-confirmation','workspace-native-toast','workspace-module-picker',
                     'workspace-overview-menu','workspace-diagnostic-evidence','workspace-glass-dark-scene',
                     'workspace-glass-dark','workspace-glass-bright-scene','workspace-glass-bright'):
            if not (dest/'screenshots'/('chaos-terminal-'+shot+'.png')).is_file():missing.append(shot)
        from terminal_glass_coverage import measure_glass
        try:
            pixels=measure_glass(dest/'screenshots',log)
            (dest/'glass-pixel-witness.json').write_text(json.dumps(pixels,indent=2))
            if not pixels['passed']:missing.append('visible scene transmission between menu rows')
        except (OSError,ValueError) as ex:missing.append('native glass capture: '+str(ex))
    if args.spatial:
        # A screenshot or successful JVM exit is not a passing interaction.
        records=[line.split('[CHAOS-TERMINAL] ',1)[1] for line in log.splitlines() if '[CHAOS-TERMINAL] ' in line]
        missing.extend(result for result in records if result.startswith(('SPATIAL-CHECK FAIL','FBO ERROR')))
        for witness in ('r6-single-primary-no-duplicate-navigation', 'r6-real-utility-menu-open', 'r6-native-tool-invoked-and-focus-restored', 'r6-reset-tool-focused', 'r6-keyboard-trapped-escape-restores', 'r6-native-mouse-utility','r63-native-observation-data-open','r63-observation-actual-data-rows','r63-native-keyboard-fold-data','r631-real-svg-scope-restores','r631-params-fullscreen-keys-esc','r631-params-default-keys-esc'):
            if not any(result.startswith('SPATIAL-CHECK PASS '+witness) for result in records):
                missing.append(witness)
        if not any(result.startswith('SPATIAL-CHECK PASS r631-real-svg-scope-restores seed=true restored=true ') for result in records):
            missing.append('strict GL fixture: exact caller seeds, matching exit and caller cleanup')
        # Verify the real frame, not a rasterized SVG fixture or the return value of draw().
        from terminal_icon_coverage import measure
        overview=next((r for r in records if r.startswith('FRAME overview ')), '')
        if overview:
            try:
                result=measure(dest/'screenshots'/'chaos-terminal-offscreen-overview.png',overview)
                (dest/'terminal-icon-coverage.json').write_text(json.dumps(result,indent=2))
                if not result['passed']:missing.append('fractional edge coverage in native navigation glyph')
            except (OSError,ValueError) as ex:missing.append('native icon capture: '+str(ex))
            if args.operating_states and ' evidence=calibrating ' not in overview:missing.append('calibration source in configured operating fixture')
        else:missing.append('native overview readback')
        if not (dest/'screenshots'/'chaos-terminal-offscreen-observation-params.png').is_file():missing.append('independent render of unfolded observation data')
        if not (dest/'screenshots'/'chaos-terminal-offscreen-menu-overview.png').is_file():
            missing.append('offscreen-menu-overview')
        if args.operating_states:
            for witness in ('r632-params-focus-through-real-window-change','r631-params-resize-keys-esc','r632-four-toasts-constrain-data'):
                if not any(result.startswith('SPATIAL-CHECK PASS '+witness) for result in records):missing.append(witness)
            if not any(result.startswith('SPATIAL-CHECK PASS r631-params-compact-keys-esc') for result in records):
                missing.append('verified visible scroll focus and Escape in constrained observation data')
            if not any(result.startswith('SPATIAL-CHECK PASS r6-five-toast-popup-rail-clear') for result in records):
                missing.append('verified native tools popup avoids navigation and five native Toasts')
            if not any(result.startswith('SPATIAL-CHECK PASS native-full-five-toast-core-and-rim-clear ') for result in records):
                missing.append('verified five real toasts and fullscreen core/rim simultaneously')
            for tag in ('','offscreen-'):
                if not (dest/'screenshots'/('chaos-terminal-'+tag+'toast-5-full-universe.png')).is_file():
                    missing.append(tag+'toast-5-full-universe')
        for case in (*names,'fullscreen-target','overview-selected','unformed-diagnostics','glass-before','glass-after'):
            if not (dest/'screenshots'/('chaos-terminal-offscreen-'+case+'.png')).is_file():missing.append('offscreen-'+case)
        for case in ('startup','overview-fit','overview-selected','orbital-isolated','orbital-cut','orbital-anchor-map','field-manual','glass-before','glass-after'):
            if not (dest/'screenshots'/('chaos-terminal-'+case+'.png')).is_file():missing.append(case)
    if args.operating_states:
        for name in ('state-computing','state-power-limited','state-standby','size-1920x1080','size-1280x720','size-960x720','size-800x600'):
            if not (dest/'screenshots'/('chaos-terminal-offscreen-'+name+'.png')).is_file():missing.append(name)
    if code or missing:
        raise RuntimeError(f'Game exit {code}; missing actual capture(s) {missing}: {dest}')

if __name__=='__main__':
    p=argparse.ArgumentParser()
    for name in ('fixture','output','jar','ui','lib'): p.add_argument(name,type=Path)
    p.add_argument('--java',type=Path,default=Path('C:/Program Files/Java/jdk-21.0.11/bin/java.exe'))
    p.add_argument('--operating-states',action='store_true');p.add_argument('--spatial',action='store_true');p.add_argument('--workspace',action='store_true');p.add_argument('--baseline',action='store_true');p.add_argument('--unformed',action='store_true')
    p.add_argument('--without-modern-ui',action='store_true',help='Only in this new fixture: compare vanilla GUI 1 without the optional ModernUI minimum of 2')
    p.add_argument('--scale-matrix',action='store_true',help='Resize one real terminal through eleven framebuffer/GUI Scale combinations')
    p.add_argument('--interactive',action='store_true');p.add_argument('--shaderpack',type=Path);p.add_argument('--width',type=int,default=1440);p.add_argument('--height',type=int,default=900);p.add_argument('--scale',type=int,default=2)
    capture(p.parse_args())
