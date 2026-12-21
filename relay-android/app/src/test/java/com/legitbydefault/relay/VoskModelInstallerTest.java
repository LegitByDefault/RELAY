package com.legitbydefault.relay;

import static org.junit.Assert.*;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class VoskModelInstallerTest {
    @Rule public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void extractsExpectedModelTree() throws Exception {
        File archive = new File(temporaryFolder.getRoot(), "model.zip");
        writeZip(archive,
                VoskModelInstaller.MODEL_VERSION + "/am/final.mdl",
                new byte[] {1, 2, 3},
                VoskModelInstaller.MODEL_VERSION + "/conf/model.conf",
                new byte[] {4, 5});
        File staging = new File(temporaryFolder.getRoot(), "stage");
        VoskModelInstaller.extractArchive(archive, staging);
        assertTrue(new File(staging, VoskModelInstaller.MODEL_VERSION + "/am/final.mdl").isFile());
        assertTrue(new File(staging, VoskModelInstaller.MODEL_VERSION + "/conf/model.conf").isFile());
    }

    @Test
    public void rejectsZipSlipEntry() throws Exception {
        File archive = new File(temporaryFolder.getRoot(), "unsafe.zip");
        writeZip(archive, VoskModelInstaller.MODEL_VERSION + "/../../escape.txt",
                new byte[] {1});
        try {
            VoskModelInstaller.extractArchive(archive,
                    new File(temporaryFolder.getRoot(), "stage"));
            fail("Unsafe archive path must be rejected");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("traversal")
                    || expected.getMessage().contains("escape"));
        }
    }

    @Test
    public void rejectsUnexpectedTopLevelDirectory() throws Exception {
        File archive = new File(temporaryFolder.getRoot(), "unexpected.zip");
        writeZip(archive, "other-model/am/final.mdl", new byte[] {1});
        try {
            VoskModelInstaller.extractArchive(archive,
                    new File(temporaryFolder.getRoot(), "stage"));
            fail("Unexpected archive root must be rejected");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("Unexpected directory"));
        }
    }

    @Test
    public void installedModelRequiresCoreAcousticAndConfigFiles() throws Exception {
        File model = VoskModelInstaller.installedModelDirectory(temporaryFolder.getRoot());
        File acoustic = new File(model, "am/final.mdl");
        File config = new File(model, "conf/model.conf");
        assertTrue(acoustic.getParentFile().mkdirs());
        assertTrue(config.getParentFile().mkdirs());
        try (FileOutputStream output = new FileOutputStream(acoustic)) {
            output.write(1);
        }
        assertFalse(VoskModelInstaller.isInstalled(temporaryFolder.getRoot()));
        try (FileOutputStream output = new FileOutputStream(config)) {
            output.write(1);
        }
        assertTrue(VoskModelInstaller.isInstalled(temporaryFolder.getRoot()));
    }

    private static void writeZip(File destination, String entry, byte[] bytes) throws Exception {
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(destination))) {
            zip.putNextEntry(new ZipEntry(entry));
            zip.write(bytes);
            zip.closeEntry();
        }
    }

    private static void writeZip(File destination, String entry1, byte[] bytes1,
            String entry2, byte[] bytes2) throws Exception {
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(destination))) {
            zip.putNextEntry(new ZipEntry(entry1));
            zip.write(bytes1);
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry(entry2));
            zip.write(bytes2);
            zip.closeEntry();
        }
    }
}
