package com.dishanhai.gt_shanhai.client.loading;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Flow;

import static org.junit.jupiter.api.Assertions.*;

class SponsorFeedTest {
    private static final class Upstream implements Flow.Subscription {
        boolean cancelled;
        boolean requested;
        @Override public void request(long count) { requested = count > 0; }
        @Override public void cancel() { cancelled = true; }
    }

    @Test void rejectsUnsafeAddressesBeforeSending() {
        for (String url : List.of("http://example.invalid", "file:///local", "https:///missing",
                "https://name:password@example.invalid", "https://example.invalid/#part",
                "https://example.invalid:65536", "/relative")) {
            assertThrows(IOException.class, () -> SponsorFeed.download(URI.create(url)), url);
        }
    }

    @Test void cancelsRedirectsAndUnsuccessfulResponsesBeforeRequestingBody() {
        for (int status : List.of(204, 206, 301, 302, 307, 403, 404, 500)) {
            var source = new Upstream();
            var body = new SponsorFeed.Body(status);
            body.onSubscribe(source);
            assertTrue(source.cancelled);
            assertFalse(source.requested);
            assertFailed(body);
        }
    }

    @Test void acceptsExactly512KiBAcrossHeapAndDirectBuffers() {
        var source = new Upstream();
        var body = new SponsorFeed.Body(200);
        body.onSubscribe(source);
        assertTrue(source.requested);
        body.onNext(List.of(ByteBuffer.wrap(new byte[]{1, 2}, 1, 1), ByteBuffer.allocateDirect(512 * 1024 - 2)));
        body.onNext(List.of(ByteBuffer.wrap(new byte[]{3})));
        body.onComplete();
        var received = body.getBody().toCompletableFuture().join();
        assertEquals(512 * 1024, received.length);
        assertEquals(2, received[0]);
        assertEquals(3, received[received.length - 1]);
        assertFalse(source.cancelled);
    }

    @Test void rejectsOversizedChunkedResponsesWithoutReturningPartialData() {
        var source = new Upstream();
        var body = new SponsorFeed.Body(200);
        body.onSubscribe(source);
        body.onNext(List.of(ByteBuffer.allocate(512 * 1024 - 1)));
        body.onNext(List.of(ByteBuffer.allocate(1), ByteBuffer.allocate(1)));
        assertTrue(source.cancelled);
        assertFailed(body);
    }

    @Test void stalledResponseIsCancelledAtDeadline() {
        var stalled = new CompletableFuture<HttpResponse<byte[]>>();
        assertThrows(IOException.class, () -> SponsorFeed.await(stalled, Duration.ofMillis(1)));
        assertTrue(stalled.isCancelled());
    }

    private static void assertFailed(SponsorFeed.Body body) {
        var failure = assertThrows(CompletionException.class, () -> body.getBody().toCompletableFuture().join());
        assertInstanceOf(IOException.class, failure.getCause());
    }
}
