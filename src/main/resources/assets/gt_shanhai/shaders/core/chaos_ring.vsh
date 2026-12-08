#version 150

in vec3 Position;
in vec2 UV0;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform int Mode;
uniform int PanelMask;
uniform int TransferMask;
uniform vec4 Rail;
out vec2 track;
out vec3 sitePosition;
flat out int panelTransfer;

void main() {
    track = UV0;
    sitePosition = Position;
    panelTransfer = 0;
    if (Mode == 3) {
        int flags = int(UV0.y + .5);
        int panel = (flags & 2047) / 64;
        int bit = 1 << panel;
        if ((PanelMask & bit) == 0) {
            gl_Position = vec4(2.0, 0.0, 0.0, 1.0);
            return;
        }
        panelTransfer = (TransferMask & bit) != 0 ? 1 : 0;
        if ((flags & 2048) != 0 && panelTransfer != 0) {
            int axis = (flags / 16) & 3;
            float side = (flags & 8192) != 0 ? -1.0 : 1.0;
            float height = max(0.0, fract(side * Position[axis] - .5) - .002);
            // Contract only the raised portion. Both feet stay fixed to their actual faces.
            float breathing = .20 + .18 * cos(6.2831853 * (fract(Rail.x * .08) + float(panel) * .173 + UV0.x * .032));
            sitePosition[axis] -= side * height * breathing;
        }
    }
    gl_Position = ProjMat * ModelViewMat * vec4(sitePosition, 1.0);
}
