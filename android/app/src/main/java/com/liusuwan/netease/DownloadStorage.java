package com.liusuwan.netease;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

public interface DownloadStorage {
    void prepare() throws IOException;

    String getDisplayName();

    StoredFile find(String name) throws IOException;

    StoredFile create(String name, String mimeType) throws IOException;

    interface StoredFile {
        String getName();

        long length() throws IOException;

        InputStream openInput() throws IOException;

        OutputStream openOutput() throws IOException;

        boolean delete() throws IOException;
    }
}
