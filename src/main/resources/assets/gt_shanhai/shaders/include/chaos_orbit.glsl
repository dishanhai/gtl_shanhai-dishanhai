float chaosPhase(float time, float rate) {
    const float tau = 6.2831853;
    return tau * fract(time * floor(rate * 18000.0 / tau + .5) / 18000.0);
}

float chaosSpin(float time, float angularSpeed, float radius) {
    float shear = (sin(chaosPhase(time, angularSpeed * .37)) + .28 * sin(chaosPhase(time, angularSpeed * .63)))
            * .43 / (.57 + radius);
    return chaosPhase(time, angularSpeed) + shear;
}
