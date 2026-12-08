// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalCosmicScene.Filament;
import com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalCosmicScene.Galaxy;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.SplittableRandom;

import static com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalCosmicScene.LAYERS;
import static com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalCosmicScene.RADIUS;
import static com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalCosmicScene.atlasIndex;
import static com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalCosmicScene.grid;
import static com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalCosmicScene.noise;

/** Resolved gas and dust environments in the same material coordinates as the cosmic web. */
final class OrbitalNebulae {
    private static final long SALT = 0xc7ae5b0e5f8e25d3L;
    private static final float TAU = (float) (2 * Math.PI);
    private static final float GOLDEN_ANGLE = 2.399963f;

    enum Kind {
        EMISSION(4.8f, 2.7f, 3.8f, 0xd72252, 0xffa477, 1.08f, .24f),
        REFLECTION(4.6f, 2.4f, 3.8f, 0x315cbd, 0x79c9ff, .95f, .23f),
        DARK(5.1f, 2.45f, 3.8f, 0x221722, 0x69503b, .45f, 1.02f),
        NURSERY(5.0f, 3.4f, 4.2f, 0xb33e68, 0xffba75, 1.13f, .64f),
        PLANETARY(3.0f, 3.7f, 2.9f, 0x158caa, 0x96f1a4, 1.12f, .24f),
        SUPERNOVA(4.1f, 3.75f, 3.85f, 0xe4485a, 0xffbb8d, 1.16f, .34f),
        MOLECULAR(5.3f, 3.5f, 4.25f, 0x584563, 0xcc9871, .85f, .79f),
        DIFFUSE(5.6f, 3.4f, 4.8f, 0x595494, 0xa39ccd, 1.0f, .22f),
        INTERGALACTIC(6.1f, 2.75f, 4.6f, 0x2d697d, 0x7cb5b6, .98f, .22f);

        private final float x, y, z;
        private final float[] shadow, highlight;
        private final float emission, extinction;

        Kind(float x, float y, float z, int shadow, int highlight, float emission, float extinction) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.shadow = linearColor(shadow);
            this.highlight = linearColor(highlight);
            this.emission = emission;
            this.extinction = extinction;
        }

        private Vector3f radii(float scale) { return new Vector3f(x * scale, y * scale, z * scale); }
    }

    record Nebula(Kind kind, Vector3f center, Quaternionf orientation, Vector3f radii, int host)
            implements OrbitalCelestialBody {
        @Override public Family family() { return Family.VOLUME; }
        @Override public float radius() { return Math.max(radii.x, Math.max(radii.y, radii.z)); }

        Nebula {
            center = new Vector3f(center);
            orientation = new Quaternionf(orientation);
            radii = new Vector3f(radii);
        }

        @Override
        public Vector3f center() { return new Vector3f(center); }

        @Override
        public Quaternionf orientation() { return new Quaternionf(orientation); }

        @Override
        public Vector3f radii() { return new Vector3f(radii); }

        private float extent() { return Math.max(radii.x, Math.max(radii.y, radii.z)); }
    }

    /** RGB stores linear emission per unit density, A stores density. */
    record Field(List<Nebula> bodies, byte[] atlas, byte[] primaryMatterAtlas, byte[] primaryNebulaAtlas,
                 int primaryNebulaCount) {}

    private record Junction(Vector3f center, List<Vector3f> directions) {
        Junction(Vector3f center) { this(center, new ArrayList<>()); }
    }

    private record Spectrum(float[] shadow, float[] highlight) {}

    private OrbitalNebulae() {}

    static Field generate(long seed, List<Galaxy> galaxies, int primaryCount, List<Filament> links, byte[] macroAtlas,
                          OrbitalMacroField macro, OrbitalUniverseProfile profile) {
        var population = new SplittableRandom(seed ^ SALT);
        var bodies = new ArrayList<Nebula>(18);
        var junctions = junctions(links);
        float formation = profile.nebulaFormation();
        int distinct = profile.tendency() == OrbitalUniverseProfile.Tendency.INTERWOVEN ? Kind.values().length
                : Math.clamp(Math.round(7 * formation), 4, Kind.values().length);
        int count = Math.clamp(Math.round(population.nextInt(13, 17) * formation), distinct, 18);
        var remaining = new ArrayList<>(List.of(Kind.values()));
        int primaryNebulaCount = 0;
        for (int i = 0; i < count; i++) {
            if (i == distinct || remaining.isEmpty()) {
                remaining.clear();
                remaining.addAll(List.of(Kind.values()));
            }
            var kind = chooseKind(population, remaining, profile);
            var random = population.split();
            float scale = i < distinct ? random.nextFloat(.98f, 1.11f) : random.nextFloat(.77f, .94f);
            scale *= (.77f + .23f * formation) * Math.clamp(.85f + .15f * profile.nebulaFavor(kind), .90f, 1.17f);
            place(random, kind, scale, galaxies, primaryCount, junctions, bodies, macro);
            if (i + 1 == distinct) primaryNebulaCount = bodies.size();
        }

        byte[] atlas = new byte[LAYERS * LAYERS * LAYERS * 4];
        byte[] primaryMatterAtlas = macroAtlas;
        byte[] primaryNebulaAtlas = atlas;
        var texture = new SplittableRandom(seed ^ 0x28b18b40c9f9d9abL);
        for (int i = 0; i < bodies.size(); i++) {
            // Keep the primary optical data before the first companion changes either atlas.
            if (i == primaryNebulaCount) {
                primaryMatterAtlas = macroAtlas.clone();
                primaryNebulaAtlas = atlas.clone();
            }
            rasterize(texture.nextLong(), OrbitalNebulaDetail.from(seed,bodies.get(i)), atlas, macroAtlas, macro, profile);
        }
        return new Field(List.copyOf(bodies), atlas, primaryMatterAtlas, primaryNebulaAtlas, primaryNebulaCount);
    }

    private static Kind chooseKind(SplittableRandom random, List<Kind> remaining, OrbitalUniverseProfile profile) {
        float total = 0;
        for (var kind : remaining) total += profile.nebulaFavor(kind);
        float draw = random.nextFloat(total);
        int selected = 0;
        for (; selected < remaining.size() - 1; selected++) {
            draw -= profile.nebulaFavor(remaining.get(selected));
            if (draw < 0) break;
        }
        return remaining.remove(selected);
    }

    private static void place(SplittableRandom random, Kind kind, float scale, List<Galaxy> galaxies, int primaryCount,
                              List<Junction> junctions, ArrayList<Nebula> bodies, OrbitalMacroField macro) {
        Nebula body = kind == Kind.INTERGALACTIC ? nearJunction(random, scale, junctions, bodies, macro)
                : nearGalaxy(random, kind, scale, galaxies, primaryCount, bodies, macro);
        if (body != null) bodies.add(body);
    }

    private static Nebula nearGalaxy(SplittableRandom random, Kind kind, float scale, List<Galaxy> galaxies,
                                     int primaryCount, List<Nebula> bodies, OrbitalMacroField macro) {
        Nebula best = null;
        float bestScore = 0;
        for (int id = 0; id < primaryCount; id++) {
            Galaxy host = galaxies.get(id);
            if (host.radius() < .56f) continue;
            float suitability = suitability(kind, host);
            for (int attempt = 0; attempt < 4; attempt++) {
                float radius = random.nextFloat(.46f, .91f);
                float theta = azimuth(random, host, id, radius);
                float height = random.nextFloat(-.32f, .32f) * host.thickness();
                var center = new Vector3f(radius * cos(theta), height, radius * sin(theta)).mul(host.radius());
                host.orientation().transform(center).add(host.center());
                float fit = fit(kind, scale, center);
                if (fit < .78f) continue;

                float score = placementScore(center, kind.radii(scale * fit), id, bodies, macro) * suitability
                        * (.70f + .30f * host.luminosity()) * fit * random.nextFloat(.74f, 1.26f);
                if (score <= bestScore) continue;
                // The long axis follows the local arm, while compact envelopes may tilt away from the disk.
                float tilt = kind == Kind.PLANETARY || kind == Kind.SUPERNOVA ? 1.35f : .66f;
                var orientation = new Quaternionf(host.orientation()).rotateY(-theta + .7f)
                        .rotateX(random.nextFloat(-tilt, tilt)).rotateZ(random.nextFloat(-.23f, .23f));
                best = new Nebula(kind, center, orientation, kind.radii(scale * fit), id);
                bestScore = score;
            }
        }
        return best;
    }

    private static float azimuth(SplittableRandom random, Galaxy host, int id, float radius) {
        return switch (host.type()) {
            case SPIRAL, BARRED, INTERACTING, MULTI_ARM, FLOCCULENT -> random.nextInt(host.arms()) * TAU / host.arms()
                    + host.winding() * (float) Math.log1p(3 * radius) - id * GOLDEN_ANGLE + random.nextFloat(-.15f, .15f);
            default -> random.nextFloat(TAU);
        };
    }

    private static float suitability(Kind kind, Galaxy host) {
        return switch (host.type()) {
            case ELLIPTICAL, LENTICULAR -> switch (kind) {
                case PLANETARY, DIFFUSE -> 1.18f;
                default -> .44f;
            };
            case INTERACTING, IRREGULAR -> switch (kind) {
                case NURSERY, SUPERNOVA, EMISSION -> 1.25f + .35f * host.density();
                default -> 1.07f;
            };
            default -> switch (kind) {
                case REFLECTION, DARK, MOLECULAR -> .91f + .52f * host.dust();
                default -> 1;
            };
        };
    }

    private static List<Junction> junctions(List<Filament> links) {
        var nodes = new LinkedHashMap<Vector3f, Junction>();
        for (Filament link : links) {
            nodes.computeIfAbsent(link.start(), Junction::new).directions.add(link.at(.08f).sub(link.start()).normalize());
            nodes.computeIfAbsent(link.end(), Junction::new).directions.add(link.at(.92f).sub(link.end()).normalize());
        }
        return nodes.values().stream().filter(node -> node.directions.size() > 1).toList();
    }

    private static Nebula nearJunction(SplittableRandom random, float scale, List<Junction> junctions,
                                       List<Nebula> bodies, OrbitalMacroField macro) {
        Kind kind = Kind.INTERGALACTIC;
        Nebula best = null;
        float bestScore = 0;
        for (Junction junction : junctions) {
            var tangent = junction.directions.get(random.nextInt(junction.directions.size()));
            var center = new Vector3f(junction.center).fma(random.nextFloat(.65f, 1.8f), tangent);
            float fit = fit(kind, scale, center);
            if (fit < .78f) continue;

            var radii = kind.radii(scale * fit);
            float score = placementScore(center, radii, -1, bodies, macro) * fit
                    * (1 + .08f * junction.directions.size()) * random.nextFloat(.84f, 1.16f);
            if (score <= bestScore) continue;
            var orientation = new Quaternionf().rotationTo(1, 0, 0, tangent.x, tangent.y, tangent.z)
                    .rotateX(random.nextFloat(-.78f, .78f));
            best = new Nebula(kind, center, orientation, radii, -1);
            bestScore = score;
        }
        return best;
    }

    private static float fit(Kind kind, float scale, Vector3f center) {
        float largest = Math.max(kind.x, Math.max(kind.y, kind.z));
        return Math.min(1, (RADIUS - .48f - center.length()) / (scale * largest));
    }

    private static float placementScore(Vector3f center, Vector3f radii, int host, List<Nebula> bodies,
                                        OrbitalMacroField macro) {
        float extent = Math.max(radii.x, Math.max(radii.y, radii.z));
        float score = (.67f + .33f * smooth(2, 9, center.length())) * macro.voidWeight(center.x, center.y, center.z)
                * (.65f + .35f * macro.richness(center.x, center.y, center.z));
        for (Nebula other : bodies) {
            float separation = center.distance(other.center) / (extent + other.extent());
            score *= .075f + .925f * smooth(.26f, .9f, separation);
            if (host >= 0 && host == other.host) score *= .30f;
        }
        return score;
    }

    private static void rasterize(long seed, OrbitalNebulaDetail cloud, byte[] atlas, byte[] macroAtlas, OrbitalMacroField macro,
                                  OrbitalUniverseProfile profile) {
        var body=cloud.body();
        var axisX = body.orientation.transform(new Vector3f(1, 0, 0));
        var axisY = body.orientation.transform(new Vector3f(0, 1, 0));
        var axisZ = body.orientation.transform(new Vector3f(0, 0, 1));
        Vector3f radii = body.radii;
        Vector3f center = body.center;
        // The projection of an oriented ellipsoid onto each atlas axis bounds its voxel work.
        float ex = length(axisX.x * radii.x, axisY.x * radii.y, axisZ.x * radii.z);
        float ey = length(axisX.y * radii.x, axisY.y * radii.y, axisZ.y * radii.z);
        float ez = length(axisX.z * radii.x, axisY.z * radii.y, axisZ.z * radii.z);
        int minX = voxel(center.x - ex), maxX = voxel(center.x + ex);
        int minY = voxel(center.y - ey), maxY = voxel(center.y + ey);
        int minZ = voxel(center.z - ez), maxZ = voxel(center.z + ez);
        axisX.div(radii.x);
        axisY.div(radii.y);
        axisZ.div(radii.z);
        var kind = body.kind;
        float favor = profile.nebulaFavor(kind);
        float emission = Math.clamp(.73f + .22f * favor + .05f * profile.activity(), .74f, 1.24f);
        float extinction = kind.extinction * profile.dustDensity();
        var spectrum = spectrum(kind, profile);

        for (int iz = minZ; iz <= maxZ; iz++) {
            float pz = grid(iz), dz = pz - center.z;
            for (int iy = minY; iy <= maxY; iy++) {
                float py = grid(iy), dy = py - center.y;
                for (int ix = minX; ix <= maxX; ix++) {
                    float px = grid(ix), dx = px - center.x;
                    if (px * px + py * py + pz * pz >= RADIUS * RADIUS) continue;
                    float x = axisX.dot(dx, dy, dz), y = axisY.dot(dx, dy, dz), z = axisZ.dot(dx, dy, dz);
                    float radiusSquared = x * x + y * y + z * z;
                    if (radiusSquared >= 1) continue;
                    float edge = 1 - smooth(.59f, 1, radiusSquared);
                    // Both octaves are resolved by the atlas grid, including in the smallest shells.
                    float broad = noise(seed, dx * .38f, dy * .38f, dz * .38f);
                    float detail = noise(seed ^ SALT, dx * .80f, dy * .80f, dz * .80f);
                    float warp = broad - .5f;
                    float structure = structure(kind, cloud.shape(), x + .16f * warp, y - .19f * warp, z + .12f * warp, broad, detail);
                    float density = Math.min(.94f, structure * edge * (.68f + .32f * detail))
                            * macro.voidWeight(px, py, pz);
                    if (density < .010f) continue;

                    var offset = atlasIndex(ix, iy, iz);
                    float hue = hue(kind, x, y, broad, detail, density);
                    float light = light(kind, x, y, z, density, hue) * emission;
                    deposit(atlas, offset, spectrum, density, hue, light);
                    // Fold the material into the shared occupancy and extinction channels.
                    maximize(macroAtlas, offset + 1, density * .46f);
                    maximize(macroAtlas, offset + 2, density * extinction);
                }
            }
        }
    }

    private static float structure(Kind kind, OrbitalNebulaDetail.Shape shape, float x, float y, float z, float broad, float detail) {
        return switch (kind) {
            case EMISSION -> {
                // Two partially open ionization fronts recede into opposite sides of the cavity.
                float cavity = length(x + .13f, y * .96f + .03f, z * .76f);
                float sector = y - .40f * x + .11f * sin(4 * x + 1.6f * z);
                float inner = ridge(cavity - .51f - .058f * sin(4.3f * x + 3 * z), .19f)
                        * smooth(-.26f, .13f, sector) * (1 - smooth(.18f, .64f, Math.abs(z - .19f * x)));
                float outer = ridge(cavity - .82f + .050f * sin(4.5f * y - 2 * z), .18f)
                        * smooth(-.41f, .02f, -sector + .24f * x)
                        * (1 - smooth(.20f, .70f, Math.abs(z + .12f + .16f * y)));
                yield (1.08f * inner + .93f * outer) * (.78f + .22f * smooth(.24f, .75f, broad));
            }
            case REFLECTION -> {
                // A nearby illuminator lights one face of two folded dust sheets.
                float fold = y - .28f * sin(3.8f * x + 1.8f * z) + .10f * z;
                float sheets = .90f * ridge(fold + .17f, .31f) + .42f * ridge(fold - .30f, .23f);
                float lamp = length(x + .29f, y - .18f, z + .14f);
                yield sheets * (1 - .64f * smooth(.17f, 1.11f, lamp)) + .070f * smooth(.32f, .77f, broad);
            }
            case DARK -> {
                float neck=length(x+.19f+.20f*y, (y+.17f)*.43f, z-.09f);
                float head=length((x+.03f)*.61f, y-.20f+.26f*x,z-.09f);
                float ear=length(x+.30f,(y-.40f)*.45f,z-.10f);
                float base=(1-smooth(-.55f,-.39f,y-.09f*sin(4.1f*x)))*ridge(z-.04f,.40f);
                yield Math.max(base,Math.max(ridge(neck,.34f),Math.max(ridge(head,.22f),ridge(ear,.14f))));
            }
            case NURSERY -> {
                // Three differently inclined columns rise above two corrugated layers of a molecular cliff.
                float cliff = y + .39f + .12f * sin(4.3f * x) + .083f * sin(4.6f * z - 1.6f * x);
                float bedding = (1 - smooth(.44f, .94f, Math.abs(x + .16f * z)))
                        * (1 - smooth(.26f, .82f, Math.abs(z + .18f * x)));
                float wall = (.75f * ridge(cliff, .19f) + .46f * ridge(cliff + .29f + .07f * z, .17f)
                        + .14f * smooth(.20f, .44f, -cliff)) * bedding;
                float left = pillar(x + .46f + .14f * y, y, z - .09f, .29f, .34f);
                float middle = pillar(x - .025f - .11f * y, y, z + .16f, .31f, .59f);
                float right = pillar(x - .47f + .22f * y, y, z - .13f, .26f, .23f);
                yield Math.max(wall, Math.max(left, Math.max(middle, right)))
                        + .070f * smooth(.38f, .76f, broad) * ridge(cliff - .06f, .54f) * bedding;
            }
            case PLANETARY -> {
                if(shape==OrbitalNebulaDetail.Shape.RING) {
                    float oval=length(.91f*x,1.14f*y,0);
                    float torus=length(oval-.59f,1.48f*z,0);
                    yield .89f*ridge(torus-.13f,.15f)+.23f*ridge(torus,.16f);
                }
                // Hollow opposing lobes surround a denser equatorial torus.
                float radial = length(x, 0, z);
                float lobe = length(x * 1.26f, (Math.abs(y) - .43f) * 1.72f, z * 1.24f);
                float lobes = ridge(lobe - .55f, .22f) * smooth(.03f, .31f, Math.abs(y));
                float waist = ridge(length(radial - .37f, y * 1.36f, 0), .21f);
                yield .83f * lobes + .86f * waist + .16f * ridge(lobe - .73f, .20f);
            }
            case SUPERNOVA -> {
                if(shape==OrbitalNebulaDetail.Shape.SHELL) {
                    float rad=length(x+.14f,(y+.06f)*.91f,(z-.03f)*1.14f)+.04f*sin(6.3f*y+3.5f*z);
                    float sector=smooth(-.43f,.39f,.81f*y-.45f*x+.16f*(2*broad-1));
                    yield sector*(ridge(rad-.60f,.16f)+.72f*ridge(rad-.77f,.14f));
                }
                // The blast wave and the reverse shock break along different sectors and have their own corrugation.
                float blast = length(x, y, z) - .76f - .075f * sin(5.4f * x - 3.6f * y + 3.1f * z)
                        - .11f * (broad - .50f);
                float breakout = .77f * y + .43f * x + .23f * z + .14f * sin(4.1f * x - 2.9f * z);
                float shock = ridge(blast, .19f) * smooth(-.47f, -.10f, breakout)
                        * (1 - smooth(.36f, .82f, Math.abs(z - .24f * x + .08f * y)));
                float reverse = length(x - .09f, y + .06f, z * .89f) - .47f + .070f * sin(4.6f * y + 3.3f * z);
                float inner = ridge(reverse, .17f) * smooth(-.35f, .04f, -.67f * y + .46f * x - .29f * z)
                        * (1 - smooth(.29f, .69f, Math.abs(z + .19f * y)));
                yield (1.11f * shock + .81f * inner) * (.63f + .37f * smooth(.23f, .76f, .75f * broad + .25f * detail));
            }
            case MOLECULAR -> {
                // Three turbulent clumps connected by a dark, meandering ridge.
                float cloud = Math.max(ridge(length(x + .40f, y - .14f, z + .12f), .57f),
                        ridge(length(x - .33f, y + .22f, z - .06f), .61f));
                float knot = ridge(length(x - .02f, y - .41f, z - .21f), .51f);
                float bridge = ridge(length(x * .29f, y + .22f * sin(4.8f * x), z - .16f * cos(3.8f * x)), .49f);
                yield (.68f * Math.max(cloud, knot) + .55f * bridge) * (.52f + .48f * smooth(.26f, .74f, broad));
            }
            case DIFFUSE -> {
                float vx=x+.21f, vy=y-.08f, vz=z+.04f;
                float bow=vx+.17f-1.38f*(vy*vy+vz*vz)+.05f*(2*broad-1);
                float opening=smooth(-.74f,.04f,vx)*(1-smooth(.59f,.91f,length(vy,vz,0)));
                yield opening*(.80f*ridge(bow,.17f)+.49f*ridge(bow-.18f,.14f))
                        +.24f*ridge(length(vx,1.12f*vy,.94f*vz)-.46f,.16f);
            }
            case INTERGALACTIC -> {
                float trunkY=.16f*sin(4.6f*x+.6f)+.18f*x, trunkZ=-.16f*sin(3.3f*x+.2f);
                float fork=smooth(-.47f,.54f,x);
                float first=length(y-trunkY,z-trunkZ,0);
                float next=length(y-trunkY-fork*.43f*sin(3.7f*x+2.17f),z-trunkZ-fork*.35f*cos(2.9f*x+1.54f),0);
                yield .58f*ridge(first,.24f)+.49f*fork*ridge(next,.22f)+.16f*ridge(first,.45f)*broad;
            }
        };
    }

    private static float pillar(float x, float y, float z, float width, float height) {
        float column = length(x - .09f * y * y, 0, z + .15f * y);
        float taper = width * (1 - .29f * smooth(-.34f, height, y));
        float core = (1 - smooth(.40f * taper, taper, column)) * (1 - smooth(height - .14f, height + .04f, y));
        float side = ridge(column - .79f * taper, .65f * taper) * (1 - smooth(height - .04f, height + .12f, y));
        float cap = ridge(length(column, y + .045f - height, 0) - .74f * taper, .59f * taper)
                * smooth(height - .23f, height - .05f, y);
        return Math.max(.98f * core, Math.max(.69f * side, .76f * cap)) * smooth(-.59f, -.34f, y);
    }

    private static float hue(Kind kind, float x, float y, float broad, float detail, float density) {
        return switch (kind) {
            case EMISSION -> smooth(.17f, .77f, .56f * broad + .19f * detail + .26f * y - .13f * x + .23f * density);
            case DARK -> smooth(.04f, .52f, .61f - density + .23f * y);
            case NURSERY -> smooth(-.38f, .52f, y + .36f * (broad - .5f) - .42f * (density - .4f));
            case SUPERNOVA -> smooth(.16f, .81f, .53f * broad + .22f * detail + .29f * x + .24f * density);
            default -> smooth(.22f, .82f, .65f * broad + .21f * detail + .12f * y + .13f * density);
        };
    }

    private static float light(Kind kind, float x, float y, float z, float density, float hue) {
        float shape = switch (kind) {
            case EMISSION, SUPERNOVA -> .68f + .54f * smooth(.27f, .75f, .69f * density + .31f * hue);
            case REFLECTION -> 1 - .64f * smooth(.16f, 1.06f, length(x + .29f, y - .18f, z + .14f));
            case DARK -> .075f + .85f * (1 - smooth(.25f, .55f, density));
            case NURSERY -> (.72f + .58f * smooth(-.47f, .40f, y)) * (1 - .86f * smooth(.33f, .76f, density));
            case MOLECULAR -> 1 - .73f * smooth(.22f, .78f, density);
            default -> .69f + .31f * smooth(.21f, .80f, density + .15f * hue);
        };
        return kind.emission * shape;
    }

    private static Spectrum spectrum(Kind kind, OrbitalUniverseProfile profile) {
        return switch (profile.tendency()) {
            case BLUE -> switch (kind) {
                case NURSERY -> spectrum(kind, 0x294da5, 0x93d9ff, -.92f * profile.temperature());
                case EMISSION -> spectrum(kind, 0x4352b8, 0x87cbff, -.83f * profile.temperature());
                case MOLECULAR -> spectrum(kind, 0x363b62, 0x949bdc, -.65f * profile.temperature());
                default -> new Spectrum(kind.shadow, kind.highlight);
            };
            case GOLDEN -> switch (kind) {
                case NURSERY, MOLECULAR -> spectrum(kind, 0x90604a, 0xf6bf6a, .89f * profile.temperature());
                case EMISSION -> spectrum(kind, 0xc05232, 0xffc77b, .70f * profile.temperature());
                default -> new Spectrum(kind.shadow, kind.highlight);
            };
            case VIOLET -> switch (kind) {
                case NURSERY, EMISSION -> spectrum(kind, 0x8e308a, 0xf892cd, profile.nebulaFormation() - .40f);
                case REFLECTION, MOLECULAR -> spectrum(kind, 0x4b3184, 0xa791ea, profile.nebulaFormation() - .36f);
                case INTERGALACTIC -> spectrum(kind, 0x304c91, 0x9a9ee3, profile.nebulaFormation() - .64f);
                default -> new Spectrum(kind.shadow, kind.highlight);
            };
            default -> new Spectrum(kind.shadow, kind.highlight);
        };
    }

    private static Spectrum spectrum(Kind kind, int shadow, int highlight, float blend) {
        float[] low = linearColor(shadow), high = linearColor(highlight);
        for (int channel = 0; channel < 3; channel++) {
            low[channel] = kind.shadow[channel] + blend * (low[channel] - kind.shadow[channel]);
            high[channel] = kind.highlight[channel] + blend * (high[channel] - kind.highlight[channel]);
        }
        return new Spectrum(low, high);
    }

    private static void deposit(byte[] atlas, int offset, Spectrum spectrum, float density, float hue, float light) {
        float oldDensity = Byte.toUnsignedInt(atlas[offset + 3]) / 255f;
        float added = density * (1 - oldDensity);
        float total = oldDensity + added;
        for (int channel = 0; channel < 3; channel++) {
            float low = spectrum.shadow[channel];
            float high = spectrum.highlight[channel];
            float old = Byte.toUnsignedInt(atlas[offset + channel]) / 255f;
            atlas[offset + channel] = quantize((old * oldDensity + (low + (high - low) * hue) * light * added) / total);
        }
        atlas[offset + 3] = quantize(total);
    }

    private static float[] linearColor(int srgb) {
        return new float[] {linearComponent(srgb >>> 16), linearComponent(srgb >>> 8), linearComponent(srgb)};
    }

    private static float linearComponent(int component) {
        float srgb = (component & 255) / 255f;
        return srgb <= .04045f ? srgb / 12.92f : (float) Math.pow((srgb + .055f) / 1.055f, 2.4);
    }

    private static void maximize(byte[] atlas, int index, float value) {
        byte sample = quantize(value);
        if (Byte.toUnsignedInt(sample) > Byte.toUnsignedInt(atlas[index])) atlas[index] = sample;
    }

    private static int voxel(float position) {
        return Math.clamp((int) ((position / RADIUS * .5f + .5f) * (LAYERS - 1)), 0, LAYERS - 1);
    }

    private static byte quantize(float value) { return (byte) Math.round(Math.clamp(value, 0, 1) * 255); }

    private static float smooth(float low, float high, float value) {
        float t = Math.clamp((value - low) / (high - low), 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static float ridge(float distance, float width) { return 1 - smooth(0, width, Math.abs(distance)); }

    private static float length(float x, float y, float z) { return (float) Math.sqrt(x * x + y * y + z * z); }

    private static float sin(float angle) { return (float) Math.sin(angle); }

    private static float cos(float angle) { return (float) Math.cos(angle); }
}
