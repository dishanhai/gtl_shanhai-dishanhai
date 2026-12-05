// Use a disposable copy of a saved, completed onboarding world.
// Injects local notification previews to measure pause, queue and HUD delivery.
;(function () {
    var MC = Java.loadClass('net.minecraft.client.Minecraft')
    var Personnel = Java.loadClass('com.dishanhai.gt_shanhai.client.personnel.PersonnelClient')
    var Culture = Java.loadClass('com.dishanhai.gt_shanhai.client.culture.CultureClient')
    var Notice = Java.loadClass('com.dishanhai.gt_shanhai.common.culture.CultureNotice')
    var ResourceId = Java.loadClass('net.minecraft.resources.ResourceLocation')
    var Lists = Java.loadClass('java.util.Collections')
    var stage = 0, due = 0, start = Date.now()
    var first, second
    var prefix = '[PERSONNEL-WORKBENCH] '
    function field(owner, name) {
        var f = owner.getClass().getDeclaredField(name)
        f.setAccessible(true)
        return f
    }
    function value(owner, name) { return field(owner, name).get(owner) }
    function exists(toast, notice) { return toast && notice && notice.equals(toast.getNotice()) }
    function check(condition, description) {
        if (!condition) throw new Error(description)
        console.info(prefix + 'PASS ' + description)
    }
    function inject(path) {
        var notice = new Notice(new ResourceId('gt_shanhai:qa_' + path), 'care', '', 'fantasy', 5,
            'terminal_notification', 'gt_shanhai.culture.ui.notification', 'gt_shanhai.personnel.care.rest',
            '', '', '', 140, true, 1, 0, 0, true)
        Culture.receive(Lists.singletonList(notice), false, Lists.emptySet(), Lists.emptySet())
        return notice
    }
    ClientEvents.tick(() => {
        if (stage === 90 || Date.now() < due) return
        var mc = MC.getInstance()
        var snapshot = Personnel.INSTANCE.getSnapshot()
        try {
            if (Date.now() - start > 330000) throw new Error('fixture timed out')
            if (!snapshot || !mc.player || mc.overlay !== null) return
            var screen = mc.screen
            var toast = value(Culture.INSTANCE, 'shown')
            var queue = value(Culture.INSTANCE, 'queue')
            switch(stage) {
                case 0:
                    if (screen !== null || mc.isPaused()) return
                    check(String(snapshot.getString('phase')) === 'ONBOARDING_COMPLETED', 'reopened the saved completion archive')
                    queue.clear()
                    field(Culture.INSTANCE, 'shown').set(Culture.INSTANCE, null)
                    field(Culture.INSTANCE, 'next').setLong(Culture.INSTANCE, 0)
                    first = inject('first')
                    break
                case 1:
                    if (!exists(toast, first) || !toast.getPainted()) return
                    check(true, 'live cultural toast painted before opening the terminal')
                    mc.getConnection().sendCommand('shpersonnel')
                    break
                case 2:
                    if (!screen || String(screen.getClass().getSimpleName()) !== 'PersonnelScreen' ||
                        !exists(toast, first) || value(toast, 'pausedAt') === null) return
                    check(!toast.getFinished(), 'active cultural toast stopped its lifetime while the terminal was open')
                    second = inject('second')
                    field(Culture.INSTANCE, 'next').setLong(Culture.INSTANCE, 0)
                    due = Date.now() + 600
                    break
                case 3:
                    check(queue.contains(second), 'pending cultural notice remained queued while the terminal owned the header')
                    screen.onClose()
                    break
                case 4:
                    if (screen !== null) return
                    if (exists(toast, first) && value(toast, 'pausedAt') === null) {
                        check(true, 'the first toast resumed its lifetime after the terminal closed')
                        break
                    }
                    if (!exists(toast, second)) return
                    check(false, 'test did not observe the first toast resuming')
                    break
                case 5:
                    if (!exists(toast, second) || !toast.getPainted()) return
                    check(true, 'the queued cultural toast painted after returning to the world')
                    console.info(prefix + 'COMPLETE')
                    stage = 90
                    mc.stop()
                    return
            }
            stage++
        } catch (error) {
            console.error(prefix + 'FAIL stage=' + stage + ' ' + String(error))
            stage = 90
            mc.stop()
        }
    })
})()
