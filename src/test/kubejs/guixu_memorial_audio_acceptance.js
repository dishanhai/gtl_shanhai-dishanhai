// Author: dishanhai
// Load with guixu_memorial_acceptance.js in the disposable Forge client.
// The caller opens the first visit through the actual UKN history control.
function createGuixuMemorialAudioAcceptance(openAgain, click, verify) {
    var score = Java.loadClass('com.dishanhai.gt_shanhai.client.guide.GuixuMemorialScore')
    var clock = Java.loadClass('net.minecraft.Util')
    var identities = Java.loadClass('java.util.IdentityHashMap')
    var sounds = Java.loadClass('net.minecraft.sounds.SoundEvents')
    var soundInstance = Java.loadClass('net.minecraft.client.resources.sounds.SimpleSoundInstance')
    var first, visit, previous, deadline, fullscreen, nextStep, fadeAt, firstGain, faded
    var stage = 0

    function read(value, name) {
        var field = value.getClass().getDeclaredField(name)
        field.setAccessible(true)
        return field.get(value)
    }

    function same(a, b) {
        var identity = new identities()
        identity.put(a, true)
        return identity.containsKey(b)
    }

    function track() {
        return read(score.INSTANCE, 'track')
    }

    function active(game, cue) {
        return cue != null && game.getSoundManager().isActive(cue)
    }

    function attached(game, cue) {
        return active(game, cue) && read(cue, 'readyAt') != null && Number(cue.getVolume()) >= 0.15
    }

    function startNext(now) {
        visit = openAgain()
        deadline = now + 6500
    }

    function finishOpening(screen) {
        if (String(read(screen, 'opening')) === 'true') click(screen, 'skip')
    }

    return {
        waitForTrack: function (game, reader, deadlineMillis) {
            var cue = track()
            if ((!attached(game, cue) || String(read(reader, 'audioStatus')) !== 'PLAYING') &&
                Date.now() < deadlineMillis) return false
            verify(attached(game, cue) && String(read(reader, 'audioStatus')) === 'PLAYING' &&
                same(read(score.INSTANCE, 'owner'), reader) && !cue.isLooping(),
                'the authored 28.4-second cue attached to an active non-looping Forge source')
            var background = soundInstance.forMusic(sounds.MUSIC_GAME.value())
            game.getSoundManager().play(background)
            verify(!active(game, background), 'the active archive suppressed a vanilla music start')
            first = cue
            return true
        },

        sameSource: function (game, reader, label) {
            verify(same(track(), first) && active(game, first) && same(read(score.INSTANCE, 'owner'), reader), label)
        },

        run: function (game, reader) {
            var now = Number(clock.getMillis()), cue = track()
            var window = game.getWindow()
            if (stage === 0) {
                this.sameSource(game, reader, 'one source remained before the Minecraft fullscreen switch')
                fullscreen = window.isFullscreen()
                window.toggleFullScreen()
                nextStep = now + 300
                stage++
            } else if (stage === 1 && now >= nextStep) {
                verify(window.isFullscreen() !== fullscreen, 'the Minecraft window switched fullscreen state')
                this.sameSource(game, reader, 'fullscreen preserved the attached source and visit')
                window.toggleFullScreen()
                nextStep = now + 300
                stage++
            } else if (stage === 2 && now >= nextStep) {
                verify(window.isFullscreen() === fullscreen, 'restored the original Minecraft fullscreen state')
                this.sameSource(game, reader, 'returning from fullscreen preserved the attached source')
                stage++
            } else if (stage === 3) {
                var elapsed = now - Number(read(first, 'readyAt'))
                if ((cue != null || active(game, first)) && elapsed < 32000) return false
                verify(elapsed >= 28150 && elapsed <= 32000 && cue == null && !active(game, first) &&
                    String(read(score.INSTANCE, 'outcome')) === 'FINISHED' && score.blocksBackground(),
                    'the original score played to completion once and left the open archive silent (' + elapsed + ' ms)')
                nextStep = now + 1200
                stage++
            } else if (stage === 4 && now >= nextStep) {
                verify(cue == null && score.blocksBackground(), 'waiting after completion did not start another score')
                click(reader, 'back')
                startNext(now)
                stage++
            } else if (stage === 5) {
                if (!attached(game, cue) && now < deadline) return false
                verify(attached(game, cue) && !same(first, cue), 'a new UKN visit started a fresh audio source')
                previous = cue
                finishOpening(visit)
                click(visit, 'mute')
                verify(track() == null && String(read(previous, 'cancelled')) === 'true' && score.blocksBackground(),
                    'mute immediately cancelled the source and preserved the silent archive visit')
                click(visit, 'mute')
                nextStep = now + 1200
                stage++
            } else if (stage === 6 && now >= nextStep) {
                verify(cue == null && !active(game, previous) && score.blocksBackground(),
                    'unmuting did not restart the consumed cue')
                click(visit, 'back')
                startNext(now)
                stage++
            } else if (stage === 7) {
                if (!attached(game, cue) && now < deadline) return false
                verify(attached(game, cue), 'the fade test began with the original cue audible')
                previous = cue
                firstGain = Number(cue.getVolume())
                finishOpening(visit)
                click(visit, 'back')
                fadeAt = Number(read(previous, 'fadeAt'))
                verify(fadeAt > 0 && same(track(), previous) && score.blocksBackground(),
                    'leaving started a fade and held the background music slot')
                faded = false
                stage++
            } else if (stage === 8) {
                var fadeElapsed = now - fadeAt
                if (same(cue, previous) && fadeElapsed <= 650) {
                    var gain = Number(previous.getVolume())
                    faded = faded || gain > 0 && gain < firstGain
                    return false
                }
                verify(faded && fadeElapsed >= 450 && fadeElapsed <= 650 && cue == null && !score.blocksBackground(),
                    'exit lowered the channel gain and released its focus after ' + fadeElapsed + ' ms')
                nextStep = now + 1200
                stage++
            } else if (stage === 9 && now >= nextStep) {
                verify(!active(game, previous), 'the faded channel was removed by the sound engine')
                startNext(now)
                stage++
            } else if (stage === 10) {
                if (!attached(game, cue) && now < deadline) return false
                verify(attached(game, cue), 'the rapid reopen test began with one active source')
                previous = cue
                finishOpening(visit)
                click(visit, 'back')
                startNext(now)
                verify(String(read(previous, 'cancelled')) === 'true', 'same-tick reentry cancelled the outgoing source')
                nextStep = now + 1200
                stage++
            } else if (stage === 11 && now >= nextStep) {
                if (!attached(game, cue) && now < deadline) return false
                verify(attached(game, cue) && !same(previous, cue) && !active(game, previous),
                    'rapid reentry retained only the new active source')
                previous = cue
                finishOpening(visit)
                click(visit, 'back')
                deadline = now + 1800
                stage++
            } else if (stage === 12) {
                if ((score.blocksBackground() || active(game, previous)) && now < deadline) return false
                verify(!score.blocksBackground() && !active(game, previous), 'the final visit released all audio ownership')
                return true
            }
            return false
        }
    }
}
