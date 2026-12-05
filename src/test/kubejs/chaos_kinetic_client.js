// Install alongside chaos_effects_client.js in an isolated copy of Chaos-Verification.
// Fixed isometric camera. Screenshot the real world framebuffer after each configuration settles.
;(() => {
    const Minecraft = Java.loadClass('net.minecraft.client.Minecraft')
    const Screenshot = Java.loadClass('net.minecraft.client.Screenshot')
    const Pos = Java.loadClass('net.minecraft.core.BlockPos')
    const Config = Java.loadClass('com.dishanhai.gt_shanhai.config.OrbitalClientConfig')
    const Controller = Java.loadClass('com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalControllerBlockEntity')
    const Profile = Java.loadClass('com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile')
    const Tags = Java.loadClass('java.util.ArrayList')
    const Key = Java.loadClass('net.minecraft.resources.ResourceLocation')
    const dimension = new Key('minecraft', 'overworld')
    const control = new Pos(4608, 166, 4096)
    let trackFrames = 0, trackSettings = null
    let frames = 0, saved = null, sawStartup = false, readTime = null
    ClientEvents.tick(() => {
        const game = Minecraft.getInstance()
        if (!game.level || !game.player) return
        if (Math.floor(game.player.getX()) === 4675 && Math.floor(game.player.getZ()) === 4132
                && Math.floor(game.player.getY()) === 163 && trackFrames < 62) {
            var config = Config.SPEC.getValues().valueMap()
            var fieldSetting = config.get('energyFields'), mechanicalSetting = config.get('kineticAssemblies')
            switch (++trackFrames) {
                case 1:
                    trackSettings = [fieldSetting.get(), mechanicalSetting.get()]
                    fieldSetting.set(false); mechanicalSetting.set(false)
                    break
                case 10:
                case 22:
                case 37:
                case 52:
                    Screenshot.grab(game.gameDirectory, 'kinetic-track-' + trackFrames + '.png', game.getMainRenderTarget(), () => {})
                    console.info('[KINETIC] captured track ' + trackFrames + ' mechanics=' + mechanicalSetting.get())
                    if (trackFrames === 10) mechanicalSetting.set(true)
                    break
                case 62:
                    fieldSetting.set(trackSettings[0]); mechanicalSetting.set(trackSettings[1])
                    break
            }
            return
        }
        if (frames >= 145) return
        if (Math.floor(game.player.getX()) !== 4760 || Math.floor(game.player.getZ()) !== 4248) return
        const entity = game.level.getBlockEntity(control)
        const tag = entity == null ? null : entity.getUpdateTag()
        if (!tag || !tag.contains('drives')) return
        if (tag.getLong('startupSince') >= 0) sawStartup = true
        if (!sawStartup || !tag.getBoolean('computing')) return
        if (!readTime) readTime = game.level.getClass().getMethod('m_46467_')
        const values = Config.SPEC.getValues().valueMap()
        const fields = values.get('energyFields'), kinetic = values.get('kineticAssemblies')
        const bloom = values.get('bloom'), hdr = values.get('hdr')
        const shot = label => {
            Screenshot.grab(game.gameDirectory, 'kinetic-' + label + '.png', game.getMainRenderTarget(), () => {})
            const epoch = tag.getCompound('drives').getCompound('7').getLong('epoch')
            console.info('[KINETIC] capture ' + label + ' tick=' + readTime.invoke(game.level) + ' epoch=' + epoch
                + ' load=' + tag.getInt('load') + ' kinetic=' + kinetic.get() + ' fields=' + fields.get())
        }
        frames++
        // Repeat the same site receipt at a local offset purely as renderer load, with neither
        // construction nor simulation of a second machine. Restore the server receipt after profiling.
        if (frames >= 114 && frames < 142) {
            var second = tag.copy(), pair = new Tags()
            second.putLong('origin', new Pos(4560, 128, 4144).asLong())
            pair.add(tag); pair.add(second)
            Controller.acceptVisuals(dimension, pair)
        }
        switch (frames) {
            case 1:
                saved = [fields.get(), kinetic.get(), hdr.get(), bloom.get()]
                fields.set(false); kinetic.set(false); hdr.set(false); bloom.set(false)
                break
            case 11: shot('architecture'); kinetic.set(true); break
            case 22: shot('opaque-0'); break
            case 42: shot('opaque-1'); break
            case 62: shot('opaque-2'); fields.set(true); break
            case 74: shot('fields'); break
            case 85: fields.set(false); break
            case 88: Profile.mark('Chaos.Kinetic.QA.One.Start'); break
            case 110: Profile.mark('Chaos.Kinetic.QA.One.End'); break
            case 118: Profile.mark('Chaos.Kinetic.QA.Two.Start'); break
            case 140: Profile.mark('Chaos.Kinetic.QA.Two.End'); break
            case 142: {
                var actual = new Tags()
                actual.add(tag)
                Controller.acceptVisuals(dimension, actual)
                break
            }
            case 145:
                fields.set(saved[0]); kinetic.set(saved[1]); hdr.set(saved[2]); bloom.set(saved[3])
                console.info('[KINETIC] COMPLETE fixed-camera comparison')
                break
        }
    })
})()
