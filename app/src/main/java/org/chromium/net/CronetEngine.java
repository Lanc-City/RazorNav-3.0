package org.chromium.net;

import java.util.concurrent.Executor;

public abstract class CronetEngine {
    public static class Builder {
        public static final int HTTP_CACHE_DISK = 3;
    }

    public abstract String getVersionString();

    public abstract void startNetLogToFile(String fileName, boolean logAll);

    public abstract void stopNetLog();

    public int getDownstreamThroughputKbps() {
        return -1;
    }

    public int getHttpRttMs() {
        return -1;
    }

    public abstract UrlRequest.Builder newUrlRequestBuilder(
            String url,
            UrlRequest.Callback callback,
            Executor executor
    );
}
