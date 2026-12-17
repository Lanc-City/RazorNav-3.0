package org.chromium.net;

import android.content.Context;

public abstract class ExperimentalCronetEngine extends CronetEngine {
    public static class Builder extends CronetEngine.Builder {
        public Builder(Context context) {}

        public Builder enableNetworkQualityEstimator(boolean value) {
            return this;
        }

        public Builder enableHttp2(boolean value) {
            return this;
        }

        public Builder enableQuic(boolean value) {
            return this;
        }

        public Builder enableBrotli(boolean value) {
            return this;
        }

        public Builder setStoragePath(String value) {
            return this;
        }

        public Builder enableHttpCache(int cacheMode, long maxSize) {
            return this;
        }

        public ExperimentalCronetEngine build() {
            throw new UnsupportedOperationException("Cronet unavailable in this build");
        }
    }
}
