package com.legitbydefault.relay;

import android.content.Context;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbDeviceConnection;
import android.hardware.usb.UsbManager;

import com.hoho.android.usbserial.driver.UsbSerialDriver;
import com.hoho.android.usbserial.driver.UsbSerialPort;
import com.hoho.android.usbserial.driver.UsbSerialProber;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** USB serial control-line PTT for common FTDI, CP210x, CH34x and CDC adapters. */
final class UsbSerialPttController {
    static final class DeviceChoice {
        final UsbDevice device;
        final String label;
        DeviceChoice(UsbDevice device, String label) {
            this.device = device;
            this.label = label;
        }
    }

    private final UsbManager manager;
    private UsbSerialPort port;
    private UsbDevice connectedDevice;

    UsbSerialPttController(Context context) {
        manager = (UsbManager) context.getSystemService(Context.USB_SERVICE);
    }

    List<DeviceChoice> discover() {
        List<DeviceChoice> choices = new ArrayList<>();
        if (manager == null) return choices;
        for (UsbSerialDriver driver : UsbSerialProber.getDefaultProber().findAllDrivers(manager)) {
            UsbDevice device = driver.getDevice();
            String manufacturer = device.getManufacturerName();
            String product = device.getProductName();
            String label = (manufacturer == null ? "USB" : manufacturer)
                    + " " + (product == null ? "Serial adapter" : product)
                    + " (VID " + String.format(java.util.Locale.US, "%04X", device.getVendorId())
                    + " / PID " + String.format(java.util.Locale.US, "%04X", device.getProductId()) + ")";
            choices.add(new DeviceChoice(device, label));
        }
        return choices;
    }

    boolean hasPermission(UsbDevice device) {
        return manager != null && device != null && manager.hasPermission(device);
    }

    void requestPermission(UsbDevice device, android.app.PendingIntent permissionIntent) {
        if (manager != null && device != null) manager.requestPermission(device, permissionIntent);
    }

    boolean isConnected() {
        return port != null && connectedDevice != null;
    }

    UsbDevice getConnectedDevice() {
        return connectedDevice;
    }

    void connect(UsbDevice device, int pttMode, boolean activeHigh) throws IOException {
        if (manager == null || device == null || !manager.hasPermission(device))
            throw new IOException("USB permission has not been granted");
        UsbSerialDriver driver = UsbSerialProber.getDefaultProber().probeDevice(device);
        if (driver == null || driver.getPorts().isEmpty())
            throw new IOException("No supported USB serial port was found");
        close(pttMode, activeHigh);
        UsbDeviceConnection connection = manager.openDevice(device);
        if (connection == null) throw new IOException("Android could not open the USB serial device");
        UsbSerialPort candidate = driver.getPorts().get(0);
        try {
            candidate.open(connection);
            // Explicitly disable hardware flow control: RTS is reserved for PTT.
            candidate.setParameters(9600, UsbSerialPort.DATABITS_8,
                    UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE);
            candidate.setFlowControl(UsbSerialPort.FlowControl.NONE);
            if (pttMode == PttControlPolicy.USB_RTS)
                candidate.setRTS(PttControlPolicy.lineValue(false, activeHigh));
            else if (pttMode == PttControlPolicy.USB_DTR)
                candidate.setDTR(PttControlPolicy.lineValue(false, activeHigh));
            port = candidate;
            connectedDevice = device;
        } catch (IOException | RuntimeException failure) {
            try { candidate.close(); } catch (Exception ignored) { connection.close(); }
            throw failure;
        }
    }

    boolean setTransmit(boolean transmitting, int pttMode, boolean activeHigh) throws IOException {
        if (pttMode == PttControlPolicy.OFF) return true;
        if (port == null) return false;
        boolean value = PttControlPolicy.lineValue(transmitting, activeHigh);
        if (pttMode == PttControlPolicy.USB_RTS) port.setRTS(value);
        else if (pttMode == PttControlPolicy.USB_DTR) port.setDTR(value);
        else return false;
        return true;
    }

    void close(int pttMode, boolean activeHigh) {
        UsbSerialPort oldPort = port;
        port = null;
        connectedDevice = null;
        if (oldPort == null) return;
        try {
            if (pttMode == PttControlPolicy.USB_RTS)
                oldPort.setRTS(PttControlPolicy.lineValue(false, activeHigh));
            else if (pttMode == PttControlPolicy.USB_DTR)
                oldPort.setDTR(PttControlPolicy.lineValue(false, activeHigh));
        } catch (Exception ignored) { }
        try { oldPort.close(); } catch (Exception ignored) { }
    }
}
