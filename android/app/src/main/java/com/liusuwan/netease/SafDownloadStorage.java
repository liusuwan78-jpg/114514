package com.liusuwan.netease;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

final class SafDownloadStorage implements DownloadStorage {
    private static final String[] DOCUMENT_PROJECTION = {
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE
    };

    private final ContentResolver resolver;
    private final Uri treeUri;
    private final String sourceDirectory;
    private Uri directoryUri;

    SafDownloadStorage(ContentResolver resolver, Uri treeUri, String sourceDirectory) {
        this.resolver = resolver;
        this.treeUri = treeUri;
        this.sourceDirectory = sourceDirectory;
    }

    @Override
    public void prepare() throws IOException {
        final Uri rootUri;
        try {
            rootUri = DocumentsContract.buildDocumentUriUsingTree(treeUri,
                    DocumentsContract.getTreeDocumentId(treeUri));
        } catch (IllegalArgumentException error) {
            throw unavailable(error);
        }
        requireDirectory(rootUri);
        if (directoryUri != null) {
            requireDirectory(directoryUri);
            return;
        }
        Uri category = findChild(rootUri, sourceDirectory, true);
        if (category == null) {
            category = createChild(rootUri, sourceDirectory,
                    DocumentsContract.Document.MIME_TYPE_DIR);
        }
        requireDirectory(category);
        directoryUri = category;
    }

    @Override
    public String getDisplayName() {
        return treeUri + "/" + sourceDirectory;
    }

    @Override
    public StoredFile find(String name) throws IOException {
        if (directoryUri == null) {
            throw new IOException("下载目录尚未初始化");
        }
        Uri fileUri = findChild(directoryUri, name, false);
        return fileUri == null ? null : new SafStoredFile(fileUri, name);
    }

    @Override
    public StoredFile create(String name, String mimeType) throws IOException {
        if (directoryUri == null) {
            throw new IOException("下载目录尚未初始化");
        }
        return new SafStoredFile(createChild(directoryUri, name, mimeType), name);
    }

    private void requireDirectory(Uri uri) throws IOException {
        Cursor cursor = query(uri);
        try {
            if (!cursor.moveToFirst()) {
                throw unavailable(null);
            }
            String mimeType = cursor.getString(2);
            if (!DocumentsContract.Document.MIME_TYPE_DIR.equals(mimeType)) {
                throw new IOException("所选下载位置不是文件夹，请在设置中重新选择");
            }
        } finally {
            cursor.close();
        }
    }

    private Uri findChild(Uri parentUri, String displayName, boolean directory)
            throws IOException {
        final Uri childrenUri;
        try {
            childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri,
                    DocumentsContract.getDocumentId(parentUri));
        } catch (IllegalArgumentException error) {
            throw unavailable(error);
        }
        Cursor cursor = query(childrenUri);
        try {
            while (cursor.moveToNext()) {
                String name = cursor.getString(1);
                String mimeType = cursor.getString(2);
                boolean typeMatches = directory
                        ? DocumentsContract.Document.MIME_TYPE_DIR.equals(mimeType)
                        : !DocumentsContract.Document.MIME_TYPE_DIR.equals(mimeType);
                if (displayName.equals(name) && typeMatches) {
                    return documentUri(cursor.getString(0));
                }
            }
            return null;
        } finally {
            cursor.close();
        }
    }

    private Uri createChild(Uri parentUri, String displayName, String mimeType)
            throws IOException {
        final Uri result;
        try {
            result = DocumentsContract.createDocument(resolver, parentUri, mimeType, displayName);
        } catch (FileNotFoundException error) {
            throw unavailable(error);
        } catch (SecurityException error) {
            throw unavailable(error);
        } catch (IllegalArgumentException error) {
            throw unavailable(error);
        }
        if (result == null) {
            throw new IOException("无法在所选下载位置创建文件，请检查读写授权和剩余存储空间");
        }
        return result;
    }

    private Uri documentUri(String documentId) throws IOException {
        try {
            return DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId);
        } catch (IllegalArgumentException error) {
            throw unavailable(error);
        }
    }

    private Cursor query(Uri uri) throws IOException {
        try {
            Cursor cursor = resolver.query(uri, DOCUMENT_PROJECTION, null, null, null);
            if (cursor == null) {
                throw unavailable(null);
            }
            return cursor;
        } catch (SecurityException error) {
            throw unavailable(error);
        } catch (IllegalArgumentException error) {
            throw unavailable(error);
        }
    }

    private IOException unavailable(Exception cause) {
        return new IOException("下载位置授权已失效或目录已被删除，请在设置中重新选择下载位置", cause);
    }

    private final class SafStoredFile implements StoredFile {
        private final Uri uri;
        private final String name;

        SafStoredFile(Uri uri, String name) {
            this.uri = uri;
            this.name = name;
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public long length() throws IOException {
            Cursor cursor = query(uri);
            try {
                if (!cursor.moveToFirst()) {
                    throw unavailable(null);
                }
                return cursor.isNull(3) ? 0 : cursor.getLong(3);
            } finally {
                cursor.close();
            }
        }

        @Override
        public InputStream openInput() throws IOException {
            try {
                InputStream input = resolver.openInputStream(uri);
                if (input == null) {
                    throw new IOException("无法读取所选下载位置中的文件: " + name);
                }
                return input;
            } catch (FileNotFoundException error) {
                throw unavailable(error);
            } catch (SecurityException error) {
                throw unavailable(error);
            }
        }

        @Override
        public OutputStream openOutput() throws IOException {
            try {
                OutputStream output = resolver.openOutputStream(uri, "rwt");
                if (output == null) {
                    throw new IOException("无法写入所选下载位置，请检查读写授权: " + name);
                }
                return output;
            } catch (FileNotFoundException error) {
                throw unavailable(error);
            } catch (SecurityException error) {
                throw unavailable(error);
            }
        }

        @Override
        public boolean delete() throws IOException {
            try {
                return DocumentsContract.deleteDocument(resolver, uri);
            } catch (FileNotFoundException error) {
                throw unavailable(error);
            } catch (SecurityException error) {
                throw unavailable(error);
            }
        }
    }
}
