package org.chromium.net;

public final class UploadDataProviders {
    private UploadDataProviders() {}

    public static UploadDataProvider create(byte[] data) {
        throw new UnsupportedOperationException("Cronet unavailable in this build");
    }
}
