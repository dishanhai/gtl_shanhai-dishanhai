// A static sky behind the transparent orbital viewport. The dust and stars use independent seeds.
(() => {
    'use strict';
    function random(seed) {
        return () => {
            seed ^= seed << 13;
            seed ^= seed >>> 17;
            seed ^= seed << 5;
            return (seed >>> 0) / 4294967296;
        };
    }

    const dust = random(0x41535452);
    const lattice = Float32Array.from({length: 128 * 128}, () => dust() * 2 - 1);
    const fade = x => x * x * (3 - 2 * x);
    const bell = x => Math.exp(-x * x);
    function noise(x, y) {
        const i = Math.floor(x), j = Math.floor(y);
        const u = fade(x - i), v = fade(y - j);
        const a = i & 127, b = (i + 1) & 127;
        const c = (j & 127) << 7, d = ((j + 1) & 127) << 7;
        const top = lattice[c + a] * (1 - u) + lattice[c + b] * u;
        const bottom = lattice[d + a] * (1 - u) + lattice[d + b] * u;
        return top + (bottom - top) * v;
    }

    function cloud(x, y) {
        return .55 * noise(x, y) + .27 * noise(x * 2.08 + 17, y * 2.1) +
            .13 * noise(x * 4.2, y * 4.3 + 29) + .05 * noise(x * 8.5, y * 8.6);
    }

    // Render only the diffuse light at low resolution. Forks follow the same warped dust lane.
    function nebula(width, height) {
        const field = document.createElement('canvas');
        const scale = Math.min(.5, 432 / width, 320 / height);
        const w = field.width = Math.max(1, Math.round(width * scale));
        const h = field.height = Math.max(1, Math.round(height * scale));
        const ctx = field.getContext('2d'), image = ctx.createImageData(w, h);
        const p = image.data;
        for (let j = 0, k = 0; j < h; j++) {
            const y = (j + .5) / h - .5;
            for (let i = 0; i < w; i++) {
                const x = (i + .5) / w - .5;
                const along = x - .38 * y;
                const cross = y + 1.38 * x - .045;
                const bend = cloud(5 * along + 61, 3 * cross + 53);
                const d = cross + .085 * bend + .015 * noise(22 * along, 11 * cross);
                const spray = cloud(8 * along + 22, 32 * d + 4);
                const split = .09 + .055 * noise(4 * along + 19, 33);
                const lanes = bell((d + split) * 12) + .76 * bell((d - split * 1.5) * 10);
                const veil = .34 * bell(d * 3.3) + lanes * Math.max(0, .75 + spray);
                const gap = 1 - .95 * bell(6.5 * (x + .045)) * bell(5.6 * y);
                const plume = bell(3.55 * (x - .032)) * gap * Math.max(0, 1 + .78 * bend + spray);
                const radiance = plume * veil * (.5 + .55 * bell((y + .23) * 3.5));
                const light = radiance / (1 + .42 * radiance);
                const violet = .5 + .5 * noise(8 * along + 7, 12 * d);
                const shade = .8 * noise(x * 4 + 19, y * 4) - 3 * (x * x + y * y);
                p[k++] = 8 + shade + light * (14 + 9 * violet);
                p[k++] = 11 + shade + light * (24 - 5 * violet);
                p[k++] = 22 + 2 * shade + light * (54 + 9 * violet);
                p[k++] = 255;
            }
        }
        ctx.putImageData(image, 0, 0);
        return field;
    }

    function star(color) {
        const sprite = document.createElement('canvas');
        sprite.width = sprite.height = 48;
        const ctx = sprite.getContext('2d');
        const glow = ctx.createRadialGradient(24, 24, 0, 24, 24, 24);
        glow.addColorStop(0, '#ffffff');
        glow.addColorStop(.09, color + 'dd');
        glow.addColorStop(.26, color + '39');
        glow.addColorStop(.55, color + '0f');
        glow.addColorStop(1, color + '00');
        ctx.fillStyle = glow;
        ctx.fillRect(0, 0, 48, 48);
        return sprite;
    }

    function stars(ctx, width, height) {
        const rand = random(0x534b5931);
        const points = ['#abbdff', '#eeeaff', '#c5adff', '#ffe4cf'].map(star);
        const count = Math.min(3200, Math.round(width * height / 1450));
        for (let i = 0; i < count; i++) {
            const u = rand(), v = rand(), strength = rand() ** 4;
            const size = 4 + rand() * 4 + 6 * strength;
            const index = Math.floor(rand() * 10);
            ctx.globalAlpha = (.12 + strength * .5) * (.54 + .46 * bell((u - .5) * 3));
            ctx.drawImage(points[index < 5 ? 0 : index < 8 ? 1 : index - 6],
                width * u - size / 2, height * v - size / 2, size, size);
        }
        for (const [u, v, r] of [[.185, .42, 7], [.31, .765, 6], [.586, .165, 5],
                [.718, .348, 8], [.677, .738, 5], [.86, .55, 5]]) {
            const x = u * width, y = v * height;
            ctx.globalAlpha = .46;
            ctx.drawImage(points[0], x - r * 2, y - r * 2, r * 4, r * 4);
            ctx.globalAlpha = .72;
            ctx.drawImage(points[1], x - r, y - r, r * 2, r * 2);
            ctx.globalAlpha = .32;
            ctx.drawImage(points[0], x - r * 1.6, y - 1.5, r * 3.2, 3);
            ctx.drawImage(points[0], x - 1.5, y - r * 2.3, 3, r * 4.6);
        }
        ctx.globalAlpha = 1;
    }

    window.paintSky = canvas => {
        const ctx = canvas.getContext('2d', {alpha: false});
        function paint() {
            const w = Math.max(1, window.innerWidth), h = Math.max(1, window.innerHeight);
            const ratio = Math.min(window.devicePixelRatio || 1, 2, 3840 / Math.max(w, h));
            canvas.width = Math.round(w * ratio);
            canvas.height = Math.round(h * ratio);
            ctx.setTransform(canvas.width / w, 0, 0, canvas.height / h, 0, 0);
            ctx.drawImage(nebula(w, h), 0, 0, w, h);
            stars(ctx, w, h);
        }
        let timer;
        function resize() {
            clearTimeout(timer);
            timer = setTimeout(paint, 130);
        }
        paint();
        window.addEventListener('resize', resize);
        return () => {
            clearTimeout(timer);
            window.removeEventListener('resize', resize);
        };
    };
})();
