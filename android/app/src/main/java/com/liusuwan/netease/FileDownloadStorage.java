package com.liusuwan.netease;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

final class FileDownloadStorage implements DownloadStorage {
    private final File directory;

    FileDownloadStorage(File directory) {
        this.directory = directory;
    }

    @Override
    public void prepare() throws IOException {
        if (directory.exists() && !directory.isDirectory()) {
            throw new IOException("下载位置不是文件夹: " + directory.getAbsolutePath());
        }
        if (!directory.exists() && !directory.mkdirs() && !directory.isDirectory()) {
            throw new IOException("无法创建下载目录: " + directory.getAbsolutePath());
        }
    }

    @Override
    public String getDisplayName() {
        return directory.getAbsolutePath();
    }

    @Override
    public StoredFile find(String name) {
        File file = new File(directory, name);
        return file.isFile() ? new FileStoredFile(file) : null;
    }

    @Override
    public StoredFile create(String name, String mimeType) {
        return new FileStoredFile(new File(directory, name));
    }

    private static final class FileStoredFile implements StoredFile {
        private final File file;

        FileStoredFile(File file) {
            this.file = file;
        }

        @Override
        public String getName() {
            return file.getName();
        }

        @Override
        public long length() {
            return file.isFile() ? file.length() : 0;
        }

        @Override
        public InputStream openInput() throws IOException {
            return new FileInputStream(file);
        }

        @Override
        public OutputStream openOutput() throws IOException {
            return new FileOutputStream(file, false);
        }

        @Override
        public boolean delete() {
            return !file.exists() || file.delete();
        }
    }
}
