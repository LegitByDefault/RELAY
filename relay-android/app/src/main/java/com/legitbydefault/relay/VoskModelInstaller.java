package com.legitbydefault.relay;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Downloads the small US-English Vosk model into app-private storage.
 * Call from a background thread. The model remains available offline after
 * installation and is not bundled into the APK.
 */
final class VoskModelInstaller {
    static final String MODEL_VERSION = "vosk-model-small-en-us-0.15";
    static final String MODEL_URL =
            "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip";

    private static final int CONNECT_TIMEOUT_MS = 15000;
    private static final int READ_TIMEOUT_MS = 30000;
    private static final long MAX_ARCHIVE_BYTES = 100L * 1024L * 1024L;
    private static final long MAX_EXPANDED_BYTES = 250L * 1024L * 1024L;
    private static final String INSTALLED_DIRECTORY = "speech-model";
    private static final String STAGING_DIRECTORY = "speech-model-staging";
    private static final String BACKUP_DIRECTORY = "speech-model-backup";
    private static final String ARCHIVE_NAME = "speech-model-download.zip";

    interface ProgressListener {
        /** totalBytes is -1 when the server does not provide a content length. */
        void onProgress(long downloadedBytes, long totalBytes);
    }

    private VoskModelInstaller() { }

    static File installedModelDirectory(File filesDirectory) {
        return new File(filesDirectory, INSTALLED_DIRECTORY);
    }

    static boolean isInstalled(File filesDirectory) {
        return isValidModel(installedModelDirectory(filesDirectory));
    }

    /**
     * Downloads and atomically installs the model. Existing valid installations
     * are retained if download or extraction fails.
     */
    static File downloadAndInstall(File filesDirectory, ProgressListener listener)
            throws IOException {
        if (filesDirectory == null) throw new IllegalArgumentException("Storage directory is required");
        if (!filesDirectory.exists() && !filesDirectory.mkdirs()) {
            throw new IOException("Unable to create private model storage");
        }

        File installed = installedModelDirectory(filesDirectory);
        File archive = new File(filesDirectory, ARCHIVE_NAME);
        File staging = new File(filesDirectory, STAGING_DIRECTORY);
        File backup = new File(filesDirectory, BACKUP_DIRECTORY);
        if (isValidModel(installed)) return installed;

        // Recover a valid previous model if the process was interrupted between
        // the backup rename and activation of a newly downloaded model.
        if (isValidModel(backup)) {
            deleteRecursively(installed);
            if (backup.renameTo(installed) && isValidModel(installed)) return installed;
        }
        deleteRecursively(staging);
        deleteRecursively(backup);
        if (archive.exists() && !archive.delete()) {
            throw new IOException("Unable to remove an incomplete model download");
        }

        try {
            downloadArchive(archive, listener);
            extractArchive(archive, staging);
            File modelRoot = new File(staging, MODEL_VERSION);
            if (!isValidModel(modelRoot)) {
                throw new IOException("Downloaded archive does not contain a usable Vosk model");
            }

            boolean hadInstalled = installed.exists();
            if (hadInstalled && !installed.renameTo(backup)) {
                throw new IOException("Unable to preserve the previous speech model");
            }
            if (!modelRoot.renameTo(installed)) {
                if (hadInstalled) backup.renameTo(installed);
                throw new IOException("Unable to activate the downloaded speech model");
            }
            deleteRecursively(backup);
            return installed;
        } finally {
            deleteRecursively(archive);
            deleteRecursively(staging);
        }
    }

    private static void downloadArchive(File destination, ProgressListener listener)
            throws IOException {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(MODEL_URL).openConnection();
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("User-Agent", "RELAY-Android");
            int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) {
                throw new IOException("Speech model server returned HTTP " + status);
            }
            long total = connection.getContentLength();
            if (total > MAX_ARCHIVE_BYTES) {
                throw new IOException("Speech model archive exceeds the permitted download size");
            }

            byte[] buffer = new byte[16 * 1024];
            long downloaded = 0L;
            try (InputStream input = new BufferedInputStream(connection.getInputStream());
                 BufferedOutputStream output = new BufferedOutputStream(new FileOutputStream(destination))) {
                int count;
                while ((count = input.read(buffer)) != -1) {
                    downloaded += count;
                    if (downloaded > MAX_ARCHIVE_BYTES) {
                        throw new IOException("Speech model archive exceeded the permitted download size");
                    }
                    output.write(buffer, 0, count);
                    if (listener != null) listener.onProgress(downloaded, total);
                }
            }
            if (downloaded == 0L || (total >= 0L && downloaded != total)) {
                throw new IOException("Speech model download was incomplete");
            }
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    static void extractArchive(File archive, File stagingDirectory) throws IOException {
        if (archive == null || stagingDirectory == null) {
            throw new IllegalArgumentException("Archive and destination are required");
        }
        deleteRecursively(stagingDirectory);
        if (!stagingDirectory.mkdirs()) {
            throw new IOException("Unable to create model extraction directory");
        }

        String destinationRoot = stagingDirectory.getCanonicalPath() + File.separator;
        long expandedBytes = 0L;
        boolean foundExpectedRoot = false;
        int entryCount = 0;
        byte[] buffer = new byte[16 * 1024];

        try (ZipInputStream zip = new ZipInputStream(
                new BufferedInputStream(new FileInputStream(archive)))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                String name = entry.getName();
                if (++entryCount > 20000 || name == null || name.length() > 1024
                        || name.isEmpty() || name.startsWith("/")
                        || name.indexOf('\\') >= 0) {
                    throw new IOException("Model archive contains an unsafe path");
                }
                for (String segment : name.split("/")) {
                    if (segment.isEmpty() || segment.equals(".") || segment.equals("..")) {
                        throw new IOException("Model archive contains a path traversal segment");
                    }
                }
                File output = new File(stagingDirectory, name);
                String canonical = output.getCanonicalPath();
                if (!canonical.startsWith(destinationRoot)) {
                    throw new IOException("Model archive attempted to escape its destination");
                }
                if (!(name.equals(MODEL_VERSION + "/")
                        || name.startsWith(MODEL_VERSION + "/"))) {
                    throw new IOException("Unexpected directory in speech model archive");
                }
                foundExpectedRoot = true;

                if (entry.isDirectory()) {
                    if (!output.isDirectory() && !output.mkdirs()) {
                        throw new IOException("Unable to create model directory");
                    }
                } else {
                    File parent = output.getParentFile();
                    if (parent == null || (!parent.isDirectory() && !parent.mkdirs())) {
                        throw new IOException("Unable to create model file directory");
                    }
                    try (BufferedOutputStream stream = new BufferedOutputStream(new FileOutputStream(output))) {
                        int count;
                        while ((count = zip.read(buffer)) != -1) {
                            expandedBytes += count;
                            if (expandedBytes > MAX_EXPANDED_BYTES) {
                                throw new IOException("Expanded speech model exceeds the permitted size");
                            }
                            stream.write(buffer, 0, count);
                        }
                    }
                }
                zip.closeEntry();
            }
        }
        if (!foundExpectedRoot) {
            throw new IOException("Speech model archive has an unexpected directory layout");
        }
    }

    private static boolean isValidModel(File directory) {
        return directory != null && directory.isDirectory()
                && new File(directory, "am/final.mdl").isFile()
                && new File(directory, "conf/model.conf").isFile();
    }

    private static void deleteRecursively(File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) deleteRecursively(child);
            }
        }
        // Best effort cleanup; the caller reports failures on operations that
        // are required for a safe installation.
        file.delete();
    }
}
