package com.legitbydefault.relay;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Installs the bundled offline US-English Vosk model into app-private storage.
 * The model archive is packaged in the APK; this class performs no networking.
 */
final class VoskModelInstaller {
    static final String MODEL_VERSION = "vosk-model-small-en-us-0.15";
    static final String ASSET_NAME = "speech-model.zip";

    private static final long MAX_EXPANDED_BYTES = 250L * 1024L * 1024L;
    private static final String INSTALLED_DIRECTORY = "speech-model";
    private static final String STAGING_DIRECTORY = "speech-model-staging";
    private static final String BACKUP_DIRECTORY = "speech-model-backup";

    private VoskModelInstaller() { }

    static File installedModelDirectory(File filesDirectory) {
        return new File(filesDirectory, INSTALLED_DIRECTORY);
    }

    static boolean isInstalled(File filesDirectory) {
        return isValidModel(installedModelDirectory(filesDirectory));
    }

    /**
     * Installs from the APK asset. Call from a background thread. Existing
     * valid installations survive an interrupted extraction or activation.
     */
    static File installBundled(InputStream bundledArchive, File filesDirectory)
            throws IOException {
        if (bundledArchive == null) throw new IllegalArgumentException("Bundled model asset is required");
        if (filesDirectory == null) throw new IllegalArgumentException("Storage directory is required");
        if (!filesDirectory.exists() && !filesDirectory.mkdirs()) {
            throw new IOException("Unable to create private model storage");
        }

        File installed = installedModelDirectory(filesDirectory);
        File staging = new File(filesDirectory, STAGING_DIRECTORY);
        File backup = new File(filesDirectory, BACKUP_DIRECTORY);
        if (isValidModel(installed)) {
            bundledArchive.close();
            return installed;
        }

        if (isValidModel(backup)) {
            deleteRecursively(installed);
            if (backup.renameTo(installed) && isValidModel(installed)) {
                bundledArchive.close();
                return installed;
            }
        }
        deleteRecursively(staging);

        try {
            extractArchive(bundledArchive, staging);
            File modelRoot = new File(staging, MODEL_VERSION);
            if (!isValidModel(modelRoot)) {
                throw new IOException("Bundled asset does not contain a usable Vosk model");
            }

            boolean hadInstalled = installed.exists();
            if (hadInstalled && !installed.renameTo(backup)) {
                throw new IOException("Unable to preserve the previous speech model");
            }
            if (!modelRoot.renameTo(installed)) {
                if (hadInstalled) backup.renameTo(installed);
                throw new IOException("Unable to activate the bundled speech model");
            }
            deleteRecursively(backup);
            return installed;
        } finally {
            deleteRecursively(staging);
            try { bundledArchive.close(); } catch (IOException ignored) { }
        }
    }

    static void extractArchive(File archive, File stagingDirectory) throws IOException {
        if (archive == null) throw new IllegalArgumentException("Archive is required");
        extractArchive(new BufferedInputStream(new FileInputStream(archive)), stagingDirectory);
    }

    static void extractArchive(InputStream archiveInput, File stagingDirectory) throws IOException {
        if (archiveInput == null || stagingDirectory == null) {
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

        try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(archiveInput))) {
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
        if (directory == null || !directory.isDirectory()) return false;
        File acousticModel = new File(directory, "am/final.mdl");
        File modelConfig = new File(directory, "conf/model.conf");
        // Existence alone can accept a truncated/empty extraction as installed.
        // Vosk cannot load either of these required core files when empty.
        return acousticModel.isFile() && acousticModel.length() > 0L
                && modelConfig.isFile() && modelConfig.length() > 0L;
    }

    private static void deleteRecursively(File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) deleteRecursively(child);
            }
        }
        file.delete();
    }
}
