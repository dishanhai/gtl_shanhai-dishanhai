package com.dishanhai.gt_shanhai.client.gui.editorial;

import com.dishanhai.sh_common_lib.api.ulk.markdown.MarkdownDocument.*;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Associate an invisible, native anchor with exactly the next paragraph in the same disclosure. */
public record FigureCaption(String id, FigurePlate.Placement placement, Line text) {
    private static final String PREFIX = "gtsh-figure-";

    public static Map<Block, FigureCaption> index(List<Block> blocks) {
        // Identical prose elsewhere must not acquire the same illustration.
        var captions = new IdentityHashMap<Block, FigureCaption>();
        collect(blocks, captions);
        return captions;
    }

    private static void collect(List<Block> blocks, Map<Block, FigureCaption> captions) {
        Block previous = null;
        for (Block block : blocks) {
            if (block instanceof Details details) collect(details.children(), captions);
            if (block instanceof Line line && !line.content().spans().isEmpty()) {
                var first = line.content().spans().getFirst();
                if (!first.formats().contains(Format.CODE) && first.text().stripLeading().startsWith("{{figure:")) {
                    var source = line.content().plainText();
                    var marker = FigurePlate.marker(source.stripLeading());
                    if (marker != null) {
                        int start = source.indexOf(marker.caption(), source.indexOf("}}") + 2);
                        captions.put(line, new FigureCaption(marker.id(), marker.override(), skip(line, start)));
                    }
                } else if (previous instanceof Anchor anchor && anchor.id().startsWith(PREFIX)) {
                    String id = anchor.id().substring(PREFIX.length());
                    if (FigurePlate.validId(id) && !line.content().plainText().isBlank()) {
                        captions.put(line, new FigureCaption(id, null, line));
                    }
                }
            }
            previous = block;
        }
    }

    // Old instance files carry the marker in the first text span. Keep native link and style data.
    private static Line skip(Line line, int count) {
        var spans = new ArrayList<Span>();
        for (var span : line.content().spans()) {
            int length = span.text().length();
            if (count == 0) spans.add(span);
            else if (count < length) spans.add(new Span(span.text().substring(count), span.formats(), span.link()));
            count = Math.max(0, count - length);
        }
        return new Line(new Inline(spans));
    }
}
