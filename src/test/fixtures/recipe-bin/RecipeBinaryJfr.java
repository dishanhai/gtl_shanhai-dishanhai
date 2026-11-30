import jdk.jfr.consumer.RecordingFile;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;

/** Compare the same wall-clock interval in matched JFR recordings. */
final class RecipeBinaryJfr {
    public static void main(String[] args) throws IOException {
        Instant from = Instant.parse(args[1]);
        Instant to = Instant.parse(args[2]);
        long allocationWeight = 0, afterGcHeapPeak = 0, gcPauseNanos = 0;
        int allocationSamples = 0, gc = 0;
        try (var recording = new RecordingFile(Path.of(args[0]))) {
            while (recording.hasMoreEvents()) {
                var event = recording.readEvent();
                if (event.getStartTime().isBefore(from) || !event.getStartTime().isBefore(to)) continue;
                switch (event.getEventType().getName()) {
                    case "jdk.ObjectAllocationSample" -> {
                        allocationSamples++;
                        allocationWeight += event.getLong("weight");
                    }
                    case "jdk.GarbageCollection" -> {
                        gc++;
                        gcPauseNanos += event.getDuration("sumOfPauses").toNanos();
                    }
                    case "jdk.GCHeapSummary" -> {
                        if (event.getString("when").equals("After GC")) afterGcHeapPeak = Math.max(afterGcHeapPeak, event.getLong("heapUsed"));
                    }
                }
            }
        }
        System.out.printf("allocationSamples=%d allocationWeightBytes=%d gcEvents=%d gcPauseNs=%d afterGcHeapPeakBytes=%d%n",
                allocationSamples, allocationWeight, gc, gcPauseNanos, afterGcHeapPeak);
    }
}
