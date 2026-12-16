package com.dishanhai.gt_shanhai.client.renderer.chaos;

/** Clips only the final placed texture, never the private archive depth/color render. */
public final class TerminalArchiveBlit {
    private TerminalArchiveBlit() {}

    public record Placement(float x,float y,float width,float height,
                            float clipLeft,float clipTop,float clipRight,float clipBottom,float opacity) {
        public Placement(float x,float y,float width,float height,
                         float clipLeft,float clipTop,float clipRight,float clipBottom) {
            this(x,y,width,height,clipLeft,clipTop,clipRight,clipBottom,1f);
        }

        Quad visible() {
            if (!(width>0 && height>0)) return null;
            float left=Math.max(x,clipLeft), right=Math.min(x+width,clipRight);
            float top=Math.max(y,clipTop), bottom=Math.min(y+height,clipBottom);
            if (!(left<right && top<bottom)) return null;
            // GUI Y increases downward, framebuffer V increases upward.
            return new Quad(left,top,right,bottom,
                    (left-x)/width,1f-(top-y)/height,(right-x)/width,1f-(bottom-y)/height);
        }
    }

    record Quad(float left,float top,float right,float bottom,
                float uLeft,float vTop,float uRight,float vBottom) {}
}
