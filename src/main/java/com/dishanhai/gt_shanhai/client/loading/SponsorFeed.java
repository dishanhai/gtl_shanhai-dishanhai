package com.dishanhai.gt_shanhai.client.loading;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Public snapshot only. Call from a background worker, never the render thread. */
final class SponsorFeed {
    private static final int MAX_BYTES = 512 * 1024;
    private static final Duration DEADLINE = Duration.ofSeconds(8);

    private SponsorFeed() {}

    // No shared cookie handler or authenticator. Offline startup never constructs a client.
    private static final class Transport {
        static final HttpClient CLIENT = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(Duration.ofSeconds(3)).build();
    }

    static byte[] download(URI endpoint) throws IOException {
        if (endpoint == null || !"https".equalsIgnoreCase(endpoint.getScheme()) || endpoint.getHost() == null
                || endpoint.getRawUserInfo() != null || endpoint.getRawFragment() != null
                || endpoint.getPort() == 0 || endpoint.getPort() > 65535) {
            throw new IOException("Invalid sponsor feed URL");
        }
        var request = HttpRequest.newBuilder(endpoint).timeout(DEADLINE).header("Accept", "application/json").build();
        var response = Transport.CLIENT.sendAsync(request, info -> new Body(info.statusCode()));
        return await(response, DEADLINE);
    }

    // The request timeout alone may stop applying after headers arrive.
    static byte[] await(CompletableFuture<HttpResponse<byte[]>> response, Duration limit) throws IOException {
        try {
            return response.get(limit.toMillis(), TimeUnit.MILLISECONDS).body();
        } catch (InterruptedException interrupted) {
            response.cancel(true);
            Thread.currentThread().interrupt();
            throw new IOException("Sponsor download interrupted", interrupted);
        } catch (TimeoutException timeout) {
            response.cancel(true);
            throw new IOException("Sponsor download timed out", timeout);
        } catch (ExecutionException failure) {
            throw new IOException("Sponsor download failed", failure.getCause());
        }
    }

    /** Bound retained memory even when the response arrives in many small chunks. */
    static final class Body implements HttpResponse.BodySubscriber<byte[]> {
        private final CompletableFuture<byte[]> result = new CompletableFuture<>();
        private final ByteBuffer data = ByteBuffer.allocate(MAX_BYTES);
        private final int status;
        private Flow.Subscription subscription;

        Body(int status) {
            this.status = status;
        }

        @Override public CompletionStage<byte[]> getBody() { return result; }
        @Override public void onComplete() { result.complete(Arrays.copyOf(data.array(), data.position())); }
        @Override public void onError(Throwable error) { result.completeExceptionally(error); }

        @Override public void onSubscribe(Flow.Subscription upstream) {
            subscription = upstream;
            if (status != 200) {
                upstream.cancel();
                onError(new IOException("Sponsor feed HTTP " + status));
                return;
            }
            upstream.request(Long.MAX_VALUE);
        }

        @Override public void onNext(List<ByteBuffer> buffers) {
            for (ByteBuffer buffer : buffers) {
                if (buffer.remaining() > data.remaining()) {
                    subscription.cancel();
                    onError(new IOException("Sponsor feed exceeds limit"));
                    return;
                }
                data.put(buffer);
            }
        }
    }
}
