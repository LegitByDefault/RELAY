/*
RELAY

Copyright 2022 Ahmet Inan <inan@aicodix.de>
*/

package com.legitbydefault.relay;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.view.menu.MenuBuilder;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.IntentFilter;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioDeviceCallback;
import android.media.AudioManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.MediaRecorder;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Looper;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.ProgressDialog;
import android.media.RingtoneManager;
import android.net.Uri;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.RadioButton;
import android.widget.LinearLayout;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.NumberPicker;
import android.widget.TextView;
import android.widget.ScrollView;
import android.widget.HorizontalScrollView;

import com.legitbydefault.relay.databinding.ActivityMainBinding;
import java.io.IOException;

import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Date;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public class MainActivity extends AppCompatActivity {

	// Used to load the 'relay' library on application startup.
	static {
		System.loadLibrary("relay");
	}


	private static final long ACK_TURNAROUND_DELAY_MS = 2000L;
	private static final int MESSAGE_HISTORY_LIMIT = 500;
	private final int permissionID = 1;
	private final int notificationPermissionID = 2;
	private final int locationPermissionID = 3;
	private EditText activeComposerEdit;
	private EditText pendingLocationComposer;
	private LocationListener locationListener;
	private Runnable locationTimeout;
	private final int audioFormat = AudioFormat.ENCODING_PCM_16BIT;
	private final int sampleSize = 2;
	private final int spectrumWidth = 360, spectrumHeight = 128;
	private final int spectrogramWidth = 360, spectrogramHeight = 128;
	private Bitmap spectrumBitmap, spectrogramBitmap;
	private int[] spectrumPixels, spectrogramPixels;
	private ImageView spectrumView, spectrogramView;
	private TextView status;
	private TextView operatorSummary;
	private Button stopTxButton;
	private LinearLayout settingsCategoryButtons;
	private static volatile boolean crashHandlerInstalled;
	private static Thread.UncaughtExceptionHandler previousCrashHandler;
	private static final String CRASH_LOG_FILENAME = "relay-crash.log";
	private AudioRecord audioRecord;
	private volatile AudioTrack audioTrack;
	private AudioTrack cwAudioTrack;
	private int cwMarkerFrames;
	private TextView cwCountdown;
	private TextView cwDecoded;
	private CwDecoder cwDecoder;
	private CwContactBook cwContacts;
	private volatile SpokenCallsignRuntime spokenRuntime;
	// Includes a just-created runtime until its worker has fully closed. This
	// prevents rapid mode changes from loading a second Vosk model while the
	// previous worker is still draining and releasing native resources.
	private volatile SpokenCallsignRuntime spokenRuntimeAwaitingShutdown;
	// Serializes publication of a newly started worker against Activity teardown.
	private final Object spokenRuntimeLifecycleLock = new Object();
	private boolean spokenActivityDestroyed;
	private volatile SpeechAudioBridge speechAudioBridge;
	private volatile boolean spokenCallsignEnabled;
	private volatile boolean radioTranscriptionEnabled;
	private boolean radioTranscriptAutoExport;
	private TextView radioTranscriptionText;
	private TextView radioTranscriptionTitle;
	private View radioTranscriptionPanel;
	private final StringBuilder radioTranscriptBuffer = new StringBuilder();
	private final ArrayList<String> radioTranscriptHistory = new ArrayList<>();
	private static final int RADIO_TRANSCRIPT_HISTORY_LIMIT = 2000;
	private volatile boolean spokenCallsignStarting;
	private volatile long spokenRuntimeGeneration;
	private volatile CallsignRecognizer.Mode spokenCallsignMode = CallsignRecognizer.Mode.UNKNOWN;
	private ProgressDialog spokenCallsignProgress;
	private final ExecutorService speechExecutor = Executors.newSingleThreadExecutor();
	private final ExecutorService callsignLookupExecutor = Executors.newSingleThreadExecutor();
	private RelayDeliveryTracker deliveryTracker;
	private RelayReceiveDedupCache receiveDedupCache = new RelayReceiveDedupCache();
	private RelayControlPacketQueue pendingControlPackets = new RelayControlPacketQueue();
	private long controlPacketsReadyAt;
	private final ArrayDeque<RelayDeliveryTracker.Retry> pendingRetries = new ArrayDeque<>();
	private Runnable deliveryRetryTimer;
	private long deliveryRetryScheduledAtUptime;
	private String pendingTxRetryId;
	private byte[] pendingTxPacket;
	private String pendingTxDestination;
	private String pendingTxMessageId;
	private boolean pendingTxRequestAck;
	private boolean pendingTxControl;
	private boolean userCanceledTransmission;
	private volatile String lastCwDecodedText = "";
	private String lastCwContactScanText = "";
	private boolean cwAutoRetainContacts;
	private volatile boolean cwDecoderEnabled;
	private volatile boolean cwDecoderPaused;
	// Fresh launches require an explicit operator action before receive starts.
	private volatile boolean listeningPaused = true;
	private volatile boolean modemTxBusy, txDrainPending, txMarkerReached, activityResumed, repeaterMode, showSpectrum, repeaterTransmissionActive;
	private boolean cwAutoEnabled, cwManualPending, cwActiveManual;
	private long txFramesWritten;
	private volatile boolean decoderBusy;
	private int cwSpeed = 20, cwTone = 700, cwIntervalMinutes = 10;
	private long nextCwIdAt;
	private Runnable cwTimer;
	private boolean fancyHeader;
	private boolean ultrasonicEnabled;
	private int spectrumTint;
	private int noiseSymbols;
	private int repeaterDelay;
	private int repeaterDebounce;
	private final RepeaterDuplicateCache repeaterDuplicateCache = new RepeaterDuplicateCache();
	private int recordRate;
	private int outputRate;
	private int recordChannel;
	private int outputChannel;
	private int audioSource;
	private int inputAudioRoute = AudioRoutePolicy.SYSTEM_DEFAULT;
	private int outputAudioRoute = AudioRoutePolicy.SYSTEM_DEFAULT;
	private boolean outputAudioRouteApplied;
	private volatile boolean inputAudioRouteReady = true;
	private AudioManager audioManager;
	private AudioDeviceCallback audioDeviceCallback;
	private boolean audioDeviceCallbackRegistered;
	private static final String ACTION_USB_PTT_PERMISSION = "com.legitbydefault.relay.USB_PTT_PERMISSION";
	private static final int PTT_MODE_OFF = PttControlPolicy.OFF;
	private static final int PTT_MODE_RTS = PttControlPolicy.USB_RTS;
	private static final int PTT_MODE_DTR = PttControlPolicy.USB_DTR;
	private int pttMode = PTT_MODE_OFF;
	private boolean pttActiveHigh = true;
	private int usbPttVendorId = -1;
	private int usbPttProductId = -1;
	private UsbSerialPttController usbPttController;
	private boolean usbPttReceiverRegistered;
	private int pendingUsbPttDeviceId = -1;
	private final BroadcastReceiver usbPttReceiver = new BroadcastReceiver() {
		@Override public void onReceive(Context context, Intent intent) {
			if (intent == null) return;
			String action = intent.getAction();
			UsbDevice device;
			if (Build.VERSION.SDK_INT >= 33)
				device = intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice.class);
			else {
				@SuppressWarnings("deprecation") UsbDevice legacy = intent.getParcelableExtra(UsbManager.EXTRA_DEVICE);
				device = legacy;
			}
			if (UsbManager.ACTION_USB_DEVICE_DETACHED.equals(action)) {
				if (device != null && usbPttController != null && usbPttController.getConnectedDevice() != null
						&& device.getDeviceId() == usbPttController.getConnectedDevice().getDeviceId()) {
					usbPttController.close(pttMode, pttActiveHigh);
					if (modemTxBusy && audioTrack != null) abortModemTransmissionOnMainThread(audioTrack);
					if (cwAudioTrack != null) {
						stopCwForInterruption();
						if (activityResumed) resumeListeningOrControl();
					}
					setStatus(getString(R.string.ptt_usb_disconnected), true);
				}
			} else if (UsbManager.ACTION_USB_DEVICE_ATTACHED.equals(action)) {
				if (device != null && device.getVendorId() == usbPttVendorId && device.getProductId() == usbPttProductId
						&& PttControlPolicy.requiresUsbSerial(pttMode)) {
					if (usbPttController.hasPermission(device)) connectUsbPttDevice(device);
					else requestUsbPttPermission(device);
				}
			} else if (ACTION_USB_PTT_PERMISSION.equals(action)) {
				boolean granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false);
				if (granted && device != null && device.getDeviceId() == pendingUsbPttDeviceId)
					connectUsbPttDevice(device);
				else setStatus(getString(R.string.ptt_usb_permission_denied), true);
				pendingUsbPttDeviceId = -1;
			}
		}
	};
	private int carrierFrequency;
	private int recordCount;
	private short[] recordBuffer;
	private short[] outputBuffer;
	private Menu menu;
	private Handler handler;
	// Keep the 20 ms AudioRecord decoder callback off the UI thread. It performs
	// native modem decoding and optional CW/speech processing for every block.
	private HandlerThread audioCallbackThread;
	private Handler audioCallbackHandler;
	private Runnable statusTimer;
	private Runnable repeaterStart;
	private Runnable repeaterHandoff;
	private String prevStatus;
	private String pendingTxText;
	private byte[] payload;
	private ArrayAdapter<String> messages;
	private float[] stagedCFO;
	private int[] stagedMode;
	private byte[] stagedCall;
	private String callSign;
	private boolean callSignOpenMode;
	private String cwCallSign;
	private String draftText;
	private ActivityResultLauncher<String> exportDocumentLauncher;
	private String pendingExportText;

	private native boolean createEncoder(int sampleRate);

	private native void configureEncoder(byte[] payload, byte[] callSign, int carrierFrequency, int noiseSymbols, boolean fancyHeader);

	private native boolean produceEncoder(short[] audioBuffer, int channelSelect);

	private native void destroyEncoder();

	private final AudioTrack.OnPlaybackPositionUpdateListener outputListener = new AudioTrack.OnPlaybackPositionUpdateListener() {
		@Override
		public void onMarkerReached(AudioTrack track) {
			if (txDrainPending && modemTxBusy && track == MainActivity.this.audioTrack) {
				track.setNotificationMarkerPosition(0);
				txMarkerReached = true;
				// Playback callbacks are not guaranteed to run on the UI thread.
				// Marshal lifecycle and message-log changes onto the main handler.
				handler.post(() -> {
					if (!txDrainPending || !modemTxBusy || track != MainActivity.this.audioTrack)
						return;
					try { if (track.getPlayState() == AudioTrack.PLAYSTATE_PLAYING) track.stop(); }
					catch (IllegalStateException ignored) { }
					finishModemTransmission();
				});
			}
		}

		@Override
		public void onPeriodicNotification(AudioTrack audioTrack) {
			// A final queued callback can arrive as the Activity is pausing.
			// Never advance the encoder or write audio after TX was canceled.
			// onPause() clears activityResumed before it tears down playback.
			// Do not generate another modem period once the app is leaving the foreground.
			if (!activityResumed || !modemTxBusy || audioTrack != MainActivity.this.audioTrack)
				return;
			if (txDrainPending)
				return;
			if (produceEncoder(outputBuffer, outputChannel)) {
				int written = audioTrack.write(outputBuffer, 0, outputBuffer.length);
				if (written == outputBuffer.length)
					txFramesWritten += written / (outputChannel == 0 ? 1 : 2);
				else
					abortModemTransmission(audioTrack);
			} else {
				// Wait for the playback head to reach the absolute end of all
				// queued frames. A periodic callback is too early when several
				// output periods are buffered ahead of the speaker.
				txDrainPending = true;
				if (audioTrack.setNotificationMarkerPosition((int) txFramesWritten) != AudioTrack.SUCCESS) {
					// abortModemTransmission() uses this flag to suppress duplicate
					// abort requests, so clear the drain state before entering it.
					txDrainPending = false;
					abortModemTransmission(audioTrack);
				}
			}
		}
	};

	private void abortModemTransmission(AudioTrack track) {
		if (txDrainPending) return;
		txDrainPending = true;
		handler.post(() -> abortModemTransmissionOnMainThread(track));
	}

	private void abortModemTransmissionOnMainThread(AudioTrack track) {
		if (!modemTxBusy || track != audioTrack) return;
		track.setNotificationMarkerPosition(0);
		releaseExternalPtt();
		try {
			if (track.getPlayState() == AudioTrack.PLAYSTATE_PLAYING) track.stop();
			// A failed prebuffer write can abort before play() starts. Stop alone
			// does not guarantee queued stream data is discarded on every path.
			track.flush();
		} catch (IllegalStateException ignored) { }
		if (repeaterTransmissionActive) {
			repeaterDuplicateCache.forget(stagedCall, payload);
			addLine(new String(stagedCall).trim(), getString(R.string.repeater_transmission_interrupted));
		} else if (pendingTxRetryId != null) {
			if (userCanceledTransmission) {
				deliveryTracker.forget(pendingTxRetryId);
				addLine(pendingTxDestination == null ? "" : pendingTxDestination, getString(R.string.transmission_cancelled));
			} else deliveryTracker.retryTransmissionFailed(pendingTxRetryId, System.currentTimeMillis());
			persistDeliveryTracker();
		} else if (pendingTxControl && pendingTxPacket != null) {
			pendingControlPackets.offerFirst(pendingTxPacket);
			persistControlPacketQueue();
		} else if (pendingTxRequestAck && pendingTxMessageId != null) {
			if (userCanceledTransmission) {
				deliveryTracker.forget(pendingTxMessageId);
				addLine(callSign == null ? "" : callSign.trim(), getString(R.string.transmission_cancelled));
			} else {
				deliveryTracker.initialTransmissionFailed(pendingTxMessageId, System.currentTimeMillis());
				if (pendingTxText != null && !pendingTxText.isEmpty()) draftText = pendingTxText;
				addLine(callSign == null ? "" : callSign.trim(), getString(R.string.transmission_interrupted));
			}
			persistDeliveryTracker();
		} else {
			if (pendingTxText != null && !pendingTxText.isEmpty()) draftText = pendingTxText;
			addLine(callSign == null ? "" : callSign.trim(), getString(R.string.transmission_interrupted));
		}
		txDrainPending = false;
		txMarkerReached = false;
		modemTxBusy = false;
		updateStopTransmissionButton();
		applyAudioOutputRoute(false);
		repeaterTransmissionActive = false;
		pendingTxText = null;
		pendingTxPacket = null;
		pendingTxDestination = null;
		pendingTxMessageId = null;
		pendingTxRequestAck = false;
		pendingTxControl = false;
		pendingTxRetryId = null;
		setStatus(getString(listeningPaused ? R.string.listening_paused : R.string.listening));
		if (activityResumed) handler.postDelayed(() -> {
			resumeListeningOrControl();
			scheduleDeliveryRetryCheck(1000L);
		}, 1000L);
	}

	private void finishModemTransmission() {
		releaseExternalPtt();
		txDrainPending = false;
		txMarkerReached = false;
		// Log only after the final queued audio period has played.
		if (repeaterTransmissionActive) {
			addMessage(new String(stagedCall).trim(), getString(R.string.repeated), new String(payload).trim());
		} else if (pendingTxText != null) {
			if (pendingTxText.isEmpty())
				addLine(callSign.trim(), getString(R.string.sent_ping));
			else {
				String sentInfo = pendingTxDestination == null
						? getString(R.string.transmitted)
						: getString(R.string.transmitted_to, pendingTxDestination);
				addMessage(callSign.trim(), sentInfo, pendingTxText);
			}
		}
		if (pendingTxControl) {
			// Keep the ACK at the queue head until its complete audio frame has
			// played. A crash or interruption before this point must not lose it.
			byte[] queuedAck = pendingControlPackets.peekFirst();
			if (queuedAck != null && pendingTxPacket != null
					&& Arrays.equals(queuedAck, pendingTxPacket)) {
				pendingControlPackets.pollFirst();
				if (pendingControlPackets.isEmpty()) controlPacketsReadyAt = 0L;
				persistControlPacketQueue();
			}
		}
		if (pendingTxRequestAck && pendingTxPacket != null) {
			deliveryTracker.initialTransmissionCompleted(pendingTxMessageId, System.currentTimeMillis());
			persistDeliveryTracker();
			if (deliveryTracker.isPending(pendingTxMessageId))
				addLine(callSign.trim(), getString(R.string.delivery_waiting, pendingTxDestination));
		}
		if (pendingTxRetryId != null) {
			// A retry counts only after the complete modem frame reaches the
			// AudioTrack playback marker. A crash before this point restores it.
			deliveryTracker.retryTransmissionCompleted(pendingTxRetryId, System.currentTimeMillis());
			persistDeliveryTracker();
		}
		modemTxBusy = false;
		updateStopTransmissionButton();
		repeaterTransmissionActive = false;
		pendingTxText = null;
		pendingTxPacket = null;
		pendingTxDestination = null;
		pendingTxMessageId = null;
		pendingTxRequestAck = false;
		pendingTxControl = false;
		pendingTxRetryId = null;
		setStatus(getString(listeningPaused ? R.string.listening_paused : R.string.listening));
		handler.postDelayed(() -> {
			if (!activityResumed) return;
			// Schedule the normal retry scan first. If CW arbitration discovers
			// a retry that became due between timer ticks, its shorter 250 ms
			// wake-up must not be overwritten by this normal scan.
			scheduleDeliveryRetryCheck(1000L);
			// Addressed ACKs and already-due retries take precedence over a
			// scheduled CW ID; neither should be held behind an ID transmission.
			if (!pendingControlPackets.isEmpty() || !pendingRetries.isEmpty()) {
				resumeListeningOrControl();
			} else if (cwManualPending || (cwAutoEnabled && nextCwIdAt > 0
					&& System.currentTimeMillis() >= nextCwIdAt)) {
				startCwIdNow();
			} else {
				resumeListeningOrControl();
			}
		}, 1000);
	}

	private void initAudioTrack() {
		if (audioTrack != null) {
			boolean rateChanged = audioTrack.getSampleRate() != outputRate;
			boolean channelChanged = audioTrack.getChannelCount() != (outputChannel == 0 ? 1 : 2);
			if (!rateChanged && !channelChanged)
				return;
			if (audioTrack.getPlayState() == AudioTrack.PLAYSTATE_PLAYING)
				audioTrack.stop();
			audioTrack.release();
		}
		int channelConfig = AudioFormat.CHANNEL_OUT_MONO;
		int channelCount = 1;
		if (outputChannel != 0) {
			channelCount = 2;
			channelConfig = AudioFormat.CHANNEL_OUT_STEREO;
		}
		int symbolLength = (1280 * outputRate) / 8000;
		int guardLength = symbolLength / 8;
		int extendedLength = symbolLength + guardLength;
		int bufferSize = 8 * extendedLength * sampleSize * channelCount;
		AudioAttributes audioAttributes = new AudioAttributes.Builder()
			.setUsage(AudioAttributes.USAGE_MEDIA)
			.setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
			.build();
		AudioFormat outputFormat = new AudioFormat.Builder()
			.setEncoding(audioFormat)
			.setSampleRate(outputRate)
			.setChannelMask(channelConfig)
			.build();
		audioTrack = new AudioTrack.Builder()
			.setAudioAttributes(audioAttributes)
			.setAudioFormat(outputFormat)
			.setBufferSizeInBytes(bufferSize)
			.setTransferMode(AudioTrack.MODE_STREAM)
			.build();
		applyAudioOutputRoute(false);
		outputBuffer = new short[extendedLength * channelCount];
		audioTrack.setPlaybackPositionUpdateListener(outputListener);
		audioTrack.setPositionNotificationPeriod(extendedLength);
		if (!createEncoder(outputRate))
			setStatus(getString(R.string.heap_error));
	}

	private native boolean feedDecoder(short[] audioBuffer, int sampleCount, int channelSelect);

	private native int processDecoder();

	private native void spectrumDecoder(int[] spectrumPixels, int[] spectrogramPixels, int spectrumTint);

	private native void stagedDecoder(float[] carrierFrequencyOffset, int[] operationMode, byte[] callSign);

	private native int fetchDecoder(byte[] payload);

	private native void ultrasonicDecoder(boolean enabled);

	private native boolean createDecoder(int sampleRate);

	private native void destroyDecoder();

	private final AudioRecord.OnRecordPositionUpdateListener recordListener = new AudioRecord.OnRecordPositionUpdateListener() {
		@Override
		public void onMarkerReached(AudioRecord ignore) {

		}

		@Override
		public synchronized void onPeriodicNotification(AudioRecord audioRecord) {
			// Ignore a final callback from a recorder that was replaced during
			// an input-rate, channel, or source change.
			if (audioRecord != MainActivity.this.audioRecord)
				return;
			int samplesRead = audioRecord.read(recordBuffer, 0, recordBuffer.length);
			if (samplesRead <= 0 || !inputAudioRouteReady)
				return;
			// AudioRecord reports shorts, while the modem decoder consumes
			// frames. Stereo therefore contributes two shorts per frame.
 			int framesRead = recordChannel == 0 ? samplesRead : samplesRead / 2;
			if (framesRead <= 0)
				return;
			// Feed spoken recognition from this same AudioRecord stream. Conversion is
			// bounded to the current 20 ms block; Vosk itself runs on its worker.
			SpokenCallsignRuntime speech = spokenRuntime;
			SpeechAudioBridge speechBridge = speechAudioBridge;
			if ((spokenCallsignEnabled || radioTranscriptionEnabled) && !listeningPaused && speech != null && speechBridge != null && recordChannel != 4) {
				try {
					byte[] speechPcm = speechBridge.process(recordBuffer, samplesRead);
					if (speechPcm.length > 0) speech.offerPcm16(speechPcm);
				} catch (RuntimeException invalidAudioBlock) {
					speechBridge.reset();
					speech.markDiscontinuity();
				}
			}
			if (cwDecoderEnabled && !cwDecoderPaused && cwDecoder != null && recordChannel != 4) {
				cwDecoder.process(recordBuffer, framesRead, recordChannel, recordRate);
				String decoded = cwDecoder.getText();
				if (!decoded.equals(lastCwDecodedText)) {
					lastCwDecodedText = decoded;
					handler.post(() -> {
						if (cwDecoded != null) cwDecoded.setText(decoded);
						retainNewCwContacts(decoded);
					});
				}
			}
			if (!feedDecoder(recordBuffer, framesRead, recordChannel))
				return;
			int status = processDecoder();
			if (showSpectrum) {
				spectrumDecoder(spectrumPixels, spectrogramPixels, spectrumTint);
				// Snapshot native output before handing rendering to the UI thread;
				// the next audio callback may reuse the shared pixel arrays.
				int[] spectrumFrame = Arrays.copyOf(spectrumPixels, spectrumPixels.length);
				int[] spectrogramFrame = Arrays.copyOf(spectrogramPixels, spectrogramPixels.length);
				handler.post(() -> {
					if (spectrumBitmap == null || spectrogramBitmap == null
							|| spectrumView == null || spectrogramView == null)
						return;
					spectrumBitmap.setPixels(spectrumFrame, 0, spectrumWidth, 0, 0, spectrumWidth, spectrumHeight);
					spectrogramBitmap.setPixels(spectrogramFrame, 0, spectrogramWidth, 0, 0, spectrogramWidth, spectrogramHeight);
					spectrumView.invalidate();
					spectrogramView.invalidate();
				});
			}
			final int STATUS_OKAY = 0;
			final int STATUS_FAIL = 1;
			final int STATUS_SYNC = 2;
			final int STATUS_DONE = 3;
			final int STATUS_HEAP = 4;
			final int STATUS_NOPE = 5;
			final int STATUS_PING = 6;
			switch (status) {
				case STATUS_OKAY:
					break;
				case STATUS_FAIL:
					decoderBusy = false;
					handler.post(() -> setStatus(getString(R.string.preamble_fail), true));
					break;
				case STATUS_NOPE:
					decoderBusy = false;
					stagedDecoder(stagedCFO, stagedMode, stagedCall);
					final String nopeCall = new String(stagedCall).trim();
					final int nopeMode = stagedMode[0];
					handler.post(() -> {
						fromStatus();
						addLine(nopeCall, getString(R.string.preamble_nope, nopeMode));
					});
					break;
				case STATUS_PING:
					decoderBusy = false;
					stagedDecoder(stagedCFO, stagedMode, stagedCall);
					final String pingCall = new String(stagedCall).trim();
					handler.post(() -> {
						fromStatus();
						addLine(pingCall, getString(R.string.preamble_ping));
					});
					break;
				case STATUS_HEAP:
					decoderBusy = false;
					handler.post(() -> {
						setStatus(getString(R.string.heap_error));
						if (audioRecord == MainActivity.this.audioRecord
								&& audioRecord.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING)
							audioRecord.stop();
					});
					break;
				case STATUS_SYNC:
					decoderBusy = true;
					stagedDecoder(stagedCFO, stagedMode, stagedCall);
					final String syncCall = new String(stagedCall).trim();
					final int syncMode = stagedMode[0];
					final float syncCfo = stagedCFO[0];
					handler.post(() -> setStatus(getString(R.string.from_status, syncCall, syncMode, syncCfo), true));
					break;
				case STATUS_DONE:
					// Keep the decoder reservation until Parrot TX is dispatched on the
					// main thread. Without this handoff, a queued ACK/retry or a manual
					// send can win the race between decoder completion and repeatMessage().
					if (!repeaterMode) decoderBusy = false;
					int result = fetchDecoder(payload);
					if (result < 0) {
						decoderBusy = false;
						final String failedCall = new String(stagedCall).trim();
						handler.post(() -> addLine(failedCall, getString(R.string.decoding_failed)));
					} else {
						final int correctedBits = result;
						handler.post(() -> setStatus(getResources().getQuantityString(R.plurals.bits_flipped, correctedBits, correctedBits), true));
						if (repeaterMode) {
							// This callback owns the recordListener monitor. Stop input here,
							// retain decoderBusy as the TX reservation, then hand off to UI.
							stopListening();
							repeaterHandoff = () -> {
								repeaterHandoff = null;
								decoderBusy = false;
								// A queued decoder handoff must not revive Parrot TX after
								// the Activity has left the foreground.
								if (!activityResumed || isFinishing() || isDestroyed()) return;
								repeatMessage();
								if (!modemTxBusy) resumeListeningOrControl();
							};
							handler.post(repeaterHandoff);
						} else {
							final String sender = new String(stagedCall).trim();
							if (RelayPacketCodec.hasMagicPrefix(payload)) {
								// Never expose malformed v1 control data as ordinary chat text.
								RelayPacketCodec.Packet packet = RelayPacketCodec.decode(payload);
								if (packet != null && packet.acknowledgement) {
									if (deliveryTracker.acknowledge(sender, callSign, packet)) {
										persistDeliveryTracker();
										handler.post(() -> {
											addLine(sender, getString(R.string.delivery_confirmed));
											pumpControlPackets();
											scheduleDeliveryRetryCheck(1000L);
										});
									}
								} else if (packet != null && packet.destination.equals(callSign.trim().toUpperCase(Locale.US))) {
									final String receivedText = packet.message;
									final String receivedId = packet.messageId;
									final boolean acknowledgementRequested = packet.acknowledgementRequested;
									handler.post(() -> {
										// Keep deduplication and the conversation update in one main-thread
										// turn, and synchronously flush both before acknowledging delivery.
										final boolean[] persisted = {false};
										boolean accepted = RelayReceiveCommitPolicy.acceptAndPersist(receiveDedupCache,
											 sender, receivedId, System.currentTimeMillis(), () -> {
											persisted[0] = addMessageDurably(sender,
													getString(R.string.received), receivedText);
											if (persisted[0]) notifyIncomingMessage(sender, receivedText);
											});
										// A duplicate may be a retry after a prior disk-write failure.
										// Flush again before returning its ACK; never ACK a failed commit.
										if (!accepted) persisted[0] = storeSettings(true);
										if (acknowledgementRequested && persisted[0])
											enqueueAcknowledgement(sender, receivedId);
									});
								}
							} else {
								final String receivedText = new String(payload).trim();
								handler.post(() -> {
									addMessage(sender, getString(R.string.received), receivedText);
									notifyIncomingMessage(sender, receivedText);
								});
							}
						}
					}
					break;
			}
		}
	};

	private String readHelpGuide() {
		try (java.io.InputStream input = getResources().openRawResource(R.raw.relay_help_content);
				java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream()) {
			byte[] buffer = new byte[2048];
			int count;
			while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
			return output.toString("UTF-8");
		} catch (java.io.IOException failure) {
			return getString(R.string.help_content_unavailable);
		}
	}

	private void setStatus(String str, boolean tmp) {
		if (statusTimer != null) handler.removeCallbacks(statusTimer);
		if (tmp) {
			final String restore = prevStatus == null ? getString(R.string.listening_paused) : prevStatus;
			statusTimer = () -> status.setText(restore);
			handler.postDelayed(statusTimer, 10000);
		} else {
			prevStatus = str;
		}
		status.setText(str);
		updateOperatorSummary();
	}

	private void setStatus(String str) {
		setStatus(str, false);
	}

	private void fromStatus() {
		setStatus(getString(R.string.from_status, new String(stagedCall).trim(), stagedMode[0], stagedCFO[0]), true);
	}

	private byte[] callTerm() {
		return Arrays.copyOf(callSign.getBytes(StandardCharsets.US_ASCII), callSign.length() + 1);
	}

	private String currentTime() {
		return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
	}

	private void addLine(String call, String info) {
		addString(getString(R.string.title_line, currentTime(), call, info));
	}

	private void addMessage(String call, String info, String mesg) {
		addString(getString(R.string.title_message, currentTime(), call, info, mesg));
	}

	private boolean addMessageDurably(String call, String info, String mesg) {
		return addString(getString(R.string.title_message, currentTime(), call, info, mesg), true);
	}

	private void addString(String str) {
		addString(str, false);
	}

	private boolean addString(String str, boolean synchronous) {
		int count = MESSAGE_HISTORY_LIMIT;
		if (messages.getCount() >= count) {
			ArrayList<String> current = new ArrayList<>(messages.getCount());
			for (int i = 0; i < messages.getCount(); ++i)
				current.add(messages.getItem(i));
			ArrayList<String> retained = RelayMessageHistory.retainNewest(current, count - 1);
			messages.clear();
			messages.addAll(retained);
		}
		messages.insert(str, 0);
		return storeSettings(synchronous);
	}

	private volatile long inputRouteCheckGeneration;

	private void startListening() {
		if (listeningPaused || audioRecord == null) return;
		// Invalidate any pending confirmation for a previous start/route.
		final long generation;
		synchronized (recordListener) {
			generation = ++inputRouteCheckGeneration;
		}
		inputAudioRouteReady = inputAudioRoute == AudioRoutePolicy.SYSTEM_DEFAULT;
		if (!createDecoder(recordRate)) {
			setStatus(getString(R.string.heap_error));
			return;
		}
		ultrasonicDecoder(ultrasonicEnabled);
		audioRecord.startRecording();
		if (audioRecord.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
			setStatus(getString(R.string.audio_recording_error));
			return;
		}
		if (inputAudioRoute == AudioRoutePolicy.SYSTEM_DEFAULT) {
			// The record callback uses this same monitor. Serialize the initial
			// settling read so it cannot race a periodic callback on recordBuffer.
			synchronized (recordListener) {
				audioRecord.read(recordBuffer, 0, recordBuffer.length);
			}
			setStatus(getString(R.string.listening));
			return;
		}
		// AudioRecord.getRoutedDevice() may not be populated immediately after
		// startRecording(). Confirm asynchronously so route negotiation never
		// blocks the UI thread or holds the record-listener lock for 500 ms.
		confirmSelectedAudioInput(audioRecord, generation,
				SystemClock.elapsedRealtime() + 500L);
	}

	private void confirmSelectedAudioInput(AudioRecord record, long generation, long deadline) {
		if (record == null || record != audioRecord || generation != inputRouteCheckGeneration)
			return;
		AudioDeviceInfo selected = findAudioDevice(true, inputAudioRoute);
		AudioDeviceInfo routed = record.getRoutedDevice();
		if (selected != null && routed != null && isAudioDeviceForInputRoute(routed)
				&& AudioRoutePolicy.matchesSelectedDevice(routed.getId(), selected.getId())) {
			inputAudioRouteReady = true;
			// The periodic AudioRecord callback owns reads once recording starts.
			// Do not issue a competing read from this Handler callback.
			setStatus(getString(R.string.listening));
			return;
		}
		if (SystemClock.elapsedRealtime() >= deadline) {
			inputAudioRouteReady = false;
			try {
				if (record.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING)
					record.stop();
			} catch (IllegalStateException ignored) { }
			setStatus(getString(R.string.audio_route_unavailable), true);
			return;
		}
		handler.postDelayed(() -> confirmSelectedAudioInput(record, generation, deadline), 20L);
	}

	private void stopListening() {
		synchronized (recordListener) {
			++inputRouteCheckGeneration;
			inputAudioRouteReady = false;
			if (audioRecord != null
					&& audioRecord.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) {
				audioRecord.stop();
			}
		}
	}

	private void initAudioRecord(boolean restart) {
 synchronized (recordListener) {

		if (audioRecord != null) {
			boolean rateChanged = audioRecord.getSampleRate() != recordRate;
			boolean channelChanged = audioRecord.getChannelCount() != (recordChannel == 0 ? 1 : 2);
			boolean sourceChanged = audioRecord.getAudioSource() != audioSource;
			if (!rateChanged && !channelChanged && !sourceChanged)
				return;
			stopListening();
			// An input-rate/channel/source change interrupts any partial modem
			// frame. Discard that decoder state before the new input is opened.
			// A completed Parrot frame already has a queued handoff and is kept.
			if (decoderBusy && repeaterHandoff == null) {
				destroyDecoder();
				decoderBusy = false;
			}
			audioRecord.release();
			audioRecord = null;
		}
		int channelConfig = AudioFormat.CHANNEL_IN_MONO;
		int channelCount = 1;
		if (recordChannel != 0) {
			channelCount = 2;
			channelConfig = AudioFormat.CHANNEL_IN_STEREO;
		}
		int frameSize = sampleSize * channelCount;
		int bufferSize = 2 * Integer.highestOneBit(3 * recordRate) * frameSize;
		try {
			AudioRecord testAudioRecord = new AudioRecord(audioSource, recordRate, channelConfig, audioFormat, bufferSize);
			if (testAudioRecord.getState() == AudioRecord.STATE_INITIALIZED) {
				applyAudioInputRoute(testAudioRecord, false);
				if (createDecoder(recordRate)) {
					ultrasonicDecoder(ultrasonicEnabled);
					audioRecord = testAudioRecord;
					recordCount = recordRate / 50;
					recordBuffer = new short[recordCount * channelCount];
					updateSpeechAudioBridge();
					audioRecord.setRecordPositionUpdateListener(recordListener, audioCallbackHandler);
					audioRecord.setPositionNotificationPeriod(recordCount);
					if (restart)
						startListening();
				} else {
					testAudioRecord.release();
					setStatus(getString(R.string.heap_error));
				}
			} else {
				testAudioRecord.release();
				setStatus(getString(R.string.audio_init_failed));
			}
		} catch (IllegalArgumentException e) {
			setStatus(getString(R.string.audio_setup_failed));
		} catch (SecurityException e) {
			setStatus(getString(R.string.audio_permission_denied));
		}
	
 }
}

	private void setRecordRate(int newSampleRate) {
		synchronized (recordListener) {
			if (recordRate == newSampleRate)
				return;
			recordRate = newSampleRate;
			updateRecordRateMenu();
			initAudioRecord(true);
		}
	}

	private void setRecordChannel(int newChannelSelect) {
		synchronized (recordListener) {
			if (recordChannel == newChannelSelect)
				return;
			recordChannel = newChannelSelect;
			updateRecordChannelMenu();
			initAudioRecord(true);
			// The analytic/spectrum-only input has no PCM stream for speech
			// recognition. Tear down an existing runtime when entering it, and
			// allow a fresh runtime to start when returning to an audio channel.
			if (newChannelSelect == 4) {
				++spokenRuntimeGeneration;
				spokenCallsignStarting = false;
				if (spokenCallsignProgress != null) {
					if (spokenCallsignProgress.isShowing()) spokenCallsignProgress.dismiss();
					spokenCallsignProgress = null;
				}
				speechAudioBridge = null;
				SpokenCallsignRuntime previous = spokenRuntime;
				spokenRuntime = null;
				if (previous != null) previous.stop();
			} else if ((spokenCallsignEnabled || radioTranscriptionEnabled) && !listeningPaused && spokenRuntime == null) {
				startSpokenCallsignRuntime();
			}
		}
	}

	private AudioDeviceInfo findAudioDevice(boolean input, int route) {
		if (audioManager == null || route == AudioRoutePolicy.SYSTEM_DEFAULT) return null;
		AudioDeviceInfo[] devices = audioManager.getDevices(input ? AudioManager.GET_DEVICES_INPUTS : AudioManager.GET_DEVICES_OUTPUTS);
		int[] types = new int[devices.length];
		for (int i = 0; i < devices.length; i++) types[i] = devices[i].getType();
		int index = input
				? AudioRoutePolicy.findDeviceIndex(types, route, AudioDeviceInfo.TYPE_WIRED_HEADSET, -1,
					AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_ACCESSORY, AudioDeviceInfo.TYPE_BUILTIN_MIC)
				: AudioRoutePolicy.findDeviceIndex(types, route, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET,
					AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_ACCESSORY, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER);
		return index >= 0 ? devices[index] : null;
	}

	private boolean applyAudioInputRoute(AudioRecord record, boolean reportMissing) {
		if (record == null || audioManager == null) return false;
		AudioDeviceInfo selected = findAudioDevice(true, inputAudioRoute);
		boolean applied = record.setPreferredDevice(selected);
		if (reportMissing && inputAudioRoute != AudioRoutePolicy.SYSTEM_DEFAULT && (selected == null || !applied))
			setStatus(getString(R.string.audio_route_unavailable), true);
		return applied;
	}

	/**
	 * Waits for Android to report the exact selected source after recording
	 * starts. setPreferredDevice() alone only confirms the request was accepted.
	 */
	private boolean isAudioDeviceForInputRoute(AudioDeviceInfo device) {
		return device != null && AudioRoutePolicy.isInputDeviceType(device.getType(), inputAudioRoute,
				AudioDeviceInfo.TYPE_WIRED_HEADSET,
				AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET,
				AudioDeviceInfo.TYPE_USB_ACCESSORY, AudioDeviceInfo.TYPE_BUILTIN_MIC);
	}

	private boolean applyAudioOutputRoute(boolean reportMissing) {
		if (audioTrack == null || audioManager == null) {
			outputAudioRouteApplied = outputAudioRoute == AudioRoutePolicy.SYSTEM_DEFAULT;
			return outputAudioRouteApplied;
		}
		AudioDeviceInfo selected = findAudioDevice(false, outputAudioRoute);
		boolean applied = audioTrack.setPreferredDevice(selected);
		outputAudioRouteApplied = outputAudioRoute == AudioRoutePolicy.SYSTEM_DEFAULT
				|| (selected != null && applied);
		if (reportMissing && !outputAudioRouteApplied)
			setStatus(getString(R.string.audio_output_route_unavailable), true);
		return outputAudioRouteApplied;
	}

	private boolean audioOutputRouteReady() {
		return outputAudioRoute == AudioRoutePolicy.SYSTEM_DEFAULT
				|| (outputAudioRouteApplied && findAudioDevice(false, outputAudioRoute) != null);
	}

	/**
	 * Waits for Android to report the exact preferred sink after playback starts.
	 * Callers must queue a silent lead-in first, so route negotiation cannot put
	 * modem/CW audio on the wrong output or ahead of external PTT key-up.
	 */
	private boolean awaitSelectedAudioOutput(AudioTrack track, long timeoutMs) {
		if (outputAudioRoute == AudioRoutePolicy.SYSTEM_DEFAULT) return true;
		AudioDeviceInfo selected = findAudioDevice(false, outputAudioRoute);
		if (track == null || selected == null) return false;
		long deadline = SystemClock.elapsedRealtime() + timeoutMs;
		do {
			AudioDeviceInfo routed = track.getRoutedDevice();
			if (routed != null && isAudioDeviceForOutputRoute(routed)
					&& AudioRoutePolicy.matchesSelectedDevice(routed.getId(), selected.getId()))
				return true;
			SystemClock.sleep(10L);
		} while (SystemClock.elapsedRealtime() < deadline);
		return false;
	}

	private boolean transmissionRoutesReady() {
		return externalPttReady() && audioOutputRouteReady();
	}

	private boolean isAudioDeviceForOutputRoute(AudioDeviceInfo device) {
		return device != null && AudioRoutePolicy.isOutputDeviceType(device.getType(), outputAudioRoute,
				AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET,
				AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET,
				AudioDeviceInfo.TYPE_USB_ACCESSORY, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER);
	}

	private boolean activeAudioTrackMatchesSelectedOutput(AudioDeviceInfo[] removedDevices) {
		if (outputAudioRoute == AudioRoutePolicy.SYSTEM_DEFAULT) return true;
		AudioTrack active = cwAudioTrack != null ? cwAudioTrack : audioTrack;
		if (active == null || active.getPlayState() != AudioTrack.PLAYSTATE_PLAYING) return false;
		AudioDeviceInfo routed = active.getRoutedDevice();
		AudioDeviceInfo selected = findAudioDevice(false, outputAudioRoute);
		if (!isAudioDeviceForOutputRoute(routed) || selected == null
				|| !AudioRoutePolicy.matchesSelectedDevice(routed.getId(), selected.getId())) return false;
		if (removedDevices != null) {
			for (AudioDeviceInfo removed : removedDevices)
				if (removed != null && removed.getId() == routed.getId()) return false;
		}
		return true;
	}

	private boolean hasReachedCwPlaybackMarker() {
		AudioTrack track = cwAudioTrack;
		int target = cwMarkerFrames;
		if (track == null || target <= 0) return false;
		try { return AudioFrameMarker.hasReached(track.getPlaybackHeadPosition(), target); }
		catch (IllegalStateException ignored) { return false; }
	}

	/** Stop CW safely while preserving only transmissions that did not finish playing. */
	private void stopCwForInterruption() {
		AudioTrack track = cwAudioTrack;
		if (track == null) return;
		boolean completed = hasReachedCwPlaybackMarker();
		if (CwPlaybackLifecyclePolicy.shouldRequeueManual(cwActiveManual, completed))
			cwManualPending = true;
		if (completed) setStatus(getString(R.string.cw_id_sent), true);
		if (CwPlaybackLifecyclePolicy.shouldAdvanceAutomaticSchedule(cwAutoEnabled, completed)) {
			nextCwIdAt = System.currentTimeMillis() + cwIntervalMinutes * 60000L;
			getPreferences(Context.MODE_PRIVATE).edit().putLong("nextCwIdAt", nextCwIdAt).apply();
		}
		cwActiveManual = false;
		cwMarkerFrames = 0;
		releaseExternalPtt();
		try { track.setPlaybackPositionUpdateListener(null); } catch (Exception ignored) { }
		try { if (track.getPlayState() == AudioTrack.PLAYSTATE_PLAYING) track.stop(); } catch (Exception ignored) { }
		try { track.release(); } catch (Exception ignored) { }
		if (cwAudioTrack == track) cwAudioTrack = null;
		updateStopTransmissionButton();
	}

	private void abortCwForAudioOutputLoss() {
		if (cwAudioTrack == null) return;
		stopCwForInterruption();
	}

	private void applyAudioDeviceRoutes(boolean reportMissing) {
		applyAudioInputRoute(audioRecord, reportMissing);
		if (!modemTxBusy && cwAudioTrack == null) applyAudioOutputRoute(reportMissing);
	}

	private void handleAudioDevicesChanged(AudioDeviceInfo[] changedDevices, boolean removed) {
		boolean inputChanged = false;
		boolean outputChanged = false;
		if (changedDevices != null) {
			for (AudioDeviceInfo device : changedDevices) {
				if (device == null) continue;
				if (device.isSource()) inputChanged = true;
				if (device.isSink()) outputChanged = true;
			}
		}
		boolean abortModem = false;
		boolean finishModem = false;
		boolean abortCw = false;
		synchronized (recordListener) {
			boolean inputWasRecording = audioRecord != null
					&& audioRecord.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING;
			// A previous explicit-route failure leaves AudioRecord initialized
			// but stopped. Any source-device change while resumed must retry it.
			boolean restartInput = inputChanged && audioRecord != null && activityResumed;
			if (inputWasRecording && restartInput) stopListening();
			if (inputChanged) {
				inputAudioRouteReady = false;
				markSpeechAudioDiscontinuity();
			}
			if (removed && outputChanged && outputAudioRoute != AudioRoutePolicy.SYSTEM_DEFAULT
					&& (modemTxBusy || cwAudioTrack != null) && !activeAudioTrackMatchesSelectedOutput(changedDevices)) {
				// Prevent a re-entrant queue pump from starting another transmission
				// before the removed output route has been reconciled.
				outputAudioRouteApplied = false;
				abortModem = modemTxBusy && audioTrack != null;
				finishModem = abortModem && (txMarkerReached || hasReachedPlaybackMarker(audioTrack));
				abortCw = cwAudioTrack != null;
			}
			applyAudioDeviceRoutes(true);
			if (restartInput) startListening();
		}
		if (abortModem) {
			final boolean shouldFinishModem = finishModem;
			handler.post(() -> {
				if (!modemTxBusy || audioTrack == null) return;
				if (shouldFinishModem) finishModemTransmission();
				else abortModemTransmissionOnMainThread(audioTrack);
			});
		}
		if (abortCw) {
			abortCwForAudioOutputLoss();
			applyAudioOutputRoute(true);
			if (activityResumed) resumeListeningOrControl();
		}
		if (outputChanged) scheduleQueuedTransmissionsAfterRouteChange();
	}

	private void registerAudioDeviceCallback() {
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && audioManager != null && !audioDeviceCallbackRegistered) {
			audioManager.registerAudioDeviceCallback(audioDeviceCallback, handler);
			audioDeviceCallbackRegistered = true;
		}
	}

	private void unregisterAudioDeviceCallback() {
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && audioManager != null && audioDeviceCallbackRegistered) {
			audioManager.unregisterAudioDeviceCallback(audioDeviceCallback);
			audioDeviceCallbackRegistered = false;
		}
	}

	private void setInputAudioRoute(int route) {
		inputAudioRoute = route;
		getPreferences(Context.MODE_PRIVATE).edit().putInt("inputAudioRoute", route).apply();
		updateAudioRouteMenus();
		synchronized (recordListener) {
			boolean inputWasRecording = audioRecord != null
					&& audioRecord.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING;
			boolean restartInput = audioRecord != null && activityResumed;
			if (inputWasRecording) stopListening();
			inputAudioRouteReady = false;
			markSpeechAudioDiscontinuity();
			if (audioRecord != null) {
				applyAudioInputRoute(audioRecord, true);
				if (restartInput) startListening();
			}
		}
	}

	private void setOutputAudioRoute(int route) {
		if (modemTxBusy || cwAudioTrack != null || (audioTrack != null && audioTrack.getPlayState() == AudioTrack.PLAYSTATE_PLAYING)) {
			setStatus(getString(R.string.audio_route_busy), true);
			return;
		}
		outputAudioRoute = route;
		getPreferences(Context.MODE_PRIVATE).edit().putInt("outputAudioRoute", route).apply();
		updateAudioRouteMenus();
		applyAudioOutputRoute(true);
		scheduleQueuedTransmissionsAfterRouteChange();
	}

	private void setAudioSource(int newAudioSource) {
		synchronized (recordListener) {
			if (audioSource == newAudioSource)
				return;
			audioSource = newAudioSource;
			updateAudioSourceMenu();
			initAudioRecord(true);
		}
	}

	@Override
	public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
		super.onRequestPermissionsResult(requestCode, permissions, grantResults);
		if (requestCode == locationPermissionID) {
			boolean granted = false;
			for (int i = 0; i < permissions.length; ++i)
				if ((permissions[i].equals(Manifest.permission.ACCESS_FINE_LOCATION) || permissions[i].equals(Manifest.permission.ACCESS_COARSE_LOCATION)) && grantResults[i] == PackageManager.PERMISSION_GRANTED)
					granted = true;
			EditText requestedComposer = pendingLocationComposer;
			pendingLocationComposer = null;
			if (!granted) {
				setStatus(getString(R.string.location_permission_denied), true);
			} else if (requestedComposer != null && requestedComposer == activeComposerEdit) {
				getCurrentLocationForComposer(requestedComposer);
			}
			return;
		}
		if (requestCode == permissionID) {
			boolean microphoneGranted = false;
			for (int i = 0; i < permissions.length; ++i) {
				if (permissions[i].equals(Manifest.permission.RECORD_AUDIO)
						&& grantResults[i] == PackageManager.PERMISSION_GRANTED) {
					microphoneGranted = true;
					// Permission results arrive after the initial onResume path; start
					// the newly created recorder immediately instead of leaving it idle.
					initAudioRecord(true);
				}
			}
			// Spoken recognition may have been enabled and persisted before Android
			// granted microphone access. Resume its offline runtime now rather than
			// leaving the menu checked while recognition remains inactive.
			if (microphoneGranted && (spokenCallsignEnabled || radioTranscriptionEnabled) && !listeningPaused && recordChannel != 4)
				startSpokenCallsignRuntime();
			if (!microphoneGranted)
				setStatus(getString(R.string.audio_permission_denied), true);
			requestNotificationPermissionIfNeeded();
		}
	}

	private void requestNotificationPermissionIfNeeded() {
		if (Build.VERSION.SDK_INT >= 33
				&& ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
				!= PackageManager.PERMISSION_GRANTED) {
			ActivityCompat.requestPermissions(this,
					new String[]{Manifest.permission.POST_NOTIFICATIONS}, notificationPermissionID);
		}
	}

	@Override
	protected void onSaveInstanceState(@NonNull Bundle state) {
		state.putInt("nightMode", AppCompatDelegate.getDefaultNightMode());
		state.putInt("outputRate", outputRate);
		state.putInt("outputChannel", outputChannel);
		state.putInt("recordRate", recordRate);
		state.putInt("recordChannel", recordChannel);
		state.putInt("audioSource", audioSource);
		state.putInt("inputAudioRoute", inputAudioRoute);
		state.putInt("outputAudioRoute", outputAudioRoute);
		state.putInt("pttMode", pttMode);
		state.putBoolean("pttActiveHigh", pttActiveHigh);
		state.putInt("usbPttVendorId", usbPttVendorId);
		state.putInt("usbPttProductId", usbPttProductId);
		state.putInt("carrierFrequency", carrierFrequency);
		state.putInt("noiseSymbols", noiseSymbols);
		state.putInt("repeaterDelay", repeaterDelay);
		state.putInt("repeaterDebounce", repeaterDebounce);
		state.putString("callSign", callSign);
		state.putBoolean("callSignOpenMode", callSignOpenMode);
		state.putString("cwCallSign", cwCallSign);
		state.putString("draftText", draftText);
		state.putString("pendingExportText", pendingExportText);
		state.putBoolean("fancyHeader", fancyHeader);
		state.putBoolean("repeaterMode", repeaterMode);
		state.putBoolean("cwManualPending", cwManualPending);
		super.onSaveInstanceState(state);
	}

	private void persistDeliveryTracker() {
		if (deliveryTracker != null)
			getPreferences(Context.MODE_PRIVATE).edit()
				.putString("pendingDeliveries", deliveryTracker.serialize()).apply();
	}

	/** A first-send record must reach disk before any modem audio is started. */
	private boolean persistDeliveryTrackerSynchronously() {
		return deliveryTracker != null && getPreferences(Context.MODE_PRIVATE).edit()
				.putString("pendingDeliveries", deliveryTracker.serialize()).commit();
	}

	/** Best-effort cleanup when a first-send record cannot be made durable. */
	private void rollbackUnstartedDelivery(String messageId) {
		if (deliveryTracker == null) return;
		deliveryTracker.forget(messageId);
		try {
			persistDeliveryTrackerSynchronously();
		} catch (RuntimeException rollbackFailure) {
			// Transmission remains blocked; a failed rollback must not crash the UI.
		}
	}

	private void persistControlPacketQueue() {
		if (pendingControlPackets != null)
			getPreferences(Context.MODE_PRIVATE).edit()
				.putString("pendingControlPackets", pendingControlPackets.serialize()).apply();
	}

	private void storeSettings() {
		storeSettings(false);
	}

	private boolean storeSettings(boolean synchronous) {
		SharedPreferences pref = getPreferences(Context.MODE_PRIVATE);
		SharedPreferences.Editor edit = pref.edit();
		edit.putInt("nightMode", AppCompatDelegate.getDefaultNightMode());
		edit.putInt("outputRate", outputRate);
		edit.putInt("outputChannel", outputChannel);
		edit.putInt("recordRate", recordRate);
		edit.putInt("recordChannel", recordChannel);
		edit.putInt("audioSource", audioSource);
		edit.putInt("pttMode", pttMode);
		edit.putBoolean("pttActiveHigh", pttActiveHigh);
		edit.putInt("usbPttVendorId", usbPttVendorId);
		edit.putInt("usbPttProductId", usbPttProductId);
		edit.putInt("inputAudioRoute", inputAudioRoute);
		edit.putInt("outputAudioRoute", outputAudioRoute);
		edit.putInt("carrierFrequency", carrierFrequency);
		edit.putInt("noiseSymbols", noiseSymbols);
		edit.putInt("repeaterDelay", repeaterDelay);
		edit.putInt("repeaterDebounce", repeaterDebounce);
		edit.putString("callSign", callSign);
		edit.putBoolean("callSignOpenMode", callSignOpenMode);
		edit.putString("draftText", draftText);
		edit.putBoolean("fancyHeader", fancyHeader);
		edit.putBoolean("repeaterMode", repeaterMode);
		edit.putBoolean("cwManualPending", cwManualPending);
		if (deliveryTracker != null) edit.putString("pendingDeliveries", deliveryTracker.serialize());
		if (pendingControlPackets != null) edit.putString("pendingControlPackets", pendingControlPackets.serialize());
		if (receiveDedupCache != null) edit.putString("receivedPacketIds", receiveDedupCache.serialize());
		for (int i = 0; i < messages.getCount(); ++i)
			edit.putString("m" + i, messages.getItem(i));
		if (synchronous) return edit.commit();
		edit.apply();
		return true;
	}

	@SuppressLint("RestrictedApi") // Explicitly instantiate AppCompat's hidden action registry under NoActionBar.
	@Override
	protected void onCreate(Bundle state) {
		messages = new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1) {
			@Override public View getView(int position, View convertView, ViewGroup parent) {
				TextView row = (TextView) super.getView(position, convertView, parent);
				String entry = getItem(position);
				if (entry == null) return row;
				int dotColor = 0;
				if (entry.contains(getString(R.string.delivery_confirmed)))
					dotColor = Color.rgb(76, 175, 80);
				else if (entry.contains(getString(R.string.delivery_expired).split("%")[0].trim()))
					dotColor = ContextCompat.getColor(MainActivity.this, R.color.red);
				else if (entry.contains(getString(R.string.received)))
					dotColor = ContextCompat.getColor(MainActivity.this, R.color.white);
				else if (entry.contains(getString(R.string.transmitted))
						|| entry.contains(getString(R.string.transmitted_to, "")))
					dotColor = ContextCompat.getColor(MainActivity.this, R.color.relay_blue);
				if (dotColor == 0) {
					row.setText(entry);
					row.setTextColor(ContextCompat.getColor(MainActivity.this, R.color.white));
					return row;
				}
				android.text.SpannableString marked = new android.text.SpannableString("● " + entry);
				marked.setSpan(new android.text.style.ForegroundColorSpan(dotColor), 0, 1,
						android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
				row.setText(marked);
				row.setTextColor(ContextCompat.getColor(MainActivity.this, R.color.white));
				return row;
			}
		};
		final int defaultSampleRate = 8000;
		final int defaultChannelSelect = 0;
		final int defaultAudioSource = MediaRecorder.AudioSource.DEFAULT;
		final int defaultCarrierFrequency = 1500;
		final int defaultNoiseSymbols = 6;
		final int defaultRepeaterDelay = 1;
		final int defaultRepeaterDebounce = 60;
		final String defaultCallSign = "ANONYMOUS";
		final String defaultDraftText = "";
		final boolean defaultFancyHeader = false;
		final boolean defaultRepeaterMode = false;
		if (state == null) {
			SharedPreferences pref = getPreferences(Context.MODE_PRIVATE);
			AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
			outputRate = pref.getInt("outputRate", defaultSampleRate);
			outputChannel = pref.getInt("outputChannel", defaultChannelSelect);
			recordRate = pref.getInt("recordRate", defaultSampleRate);
			recordChannel = pref.getInt("recordChannel", defaultChannelSelect);
			audioSource = pref.getInt("audioSource", defaultAudioSource);
			pttMode = PttControlPolicy.normalizeMode(pref.getInt("pttMode", PTT_MODE_OFF));
			pttActiveHigh = pref.getBoolean("pttActiveHigh", true);
			usbPttVendorId = pref.getInt("usbPttVendorId", -1);
			usbPttProductId = pref.getInt("usbPttProductId", -1);
			inputAudioRoute = pref.getInt("inputAudioRoute", AudioRoutePolicy.SYSTEM_DEFAULT);
			outputAudioRoute = pref.getInt("outputAudioRoute", AudioRoutePolicy.SYSTEM_DEFAULT);
			carrierFrequency = pref.getInt("carrierFrequency", defaultCarrierFrequency);
			noiseSymbols = pref.getInt("noiseSymbols", defaultNoiseSymbols);
			repeaterDelay = pref.getInt("repeaterDelay", defaultRepeaterDelay);
			repeaterDebounce = pref.getInt("repeaterDebounce", defaultRepeaterDebounce);
			callSign = pref.getString("callSign", defaultCallSign);
			callSignOpenMode = pref.getBoolean("callSignOpenMode", true);
			cwManualPending = pref.getBoolean("cwManualPending", false);
			draftText = pref.getString("draftText", defaultDraftText);
			fancyHeader = pref.getBoolean("fancyHeader", defaultFancyHeader);
			repeaterMode = pref.getBoolean("repeaterMode", defaultRepeaterMode);
		} else {
			AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
			outputRate = state.getInt("outputRate", defaultSampleRate);
			outputChannel = state.getInt("outputChannel", defaultChannelSelect);
			recordRate = state.getInt("recordRate", defaultSampleRate);
			recordChannel = state.getInt("recordChannel", defaultChannelSelect);
			audioSource = state.getInt("audioSource", defaultAudioSource);
			pttMode = PttControlPolicy.normalizeMode(state.getInt("pttMode", PTT_MODE_OFF));
			pttActiveHigh = state.getBoolean("pttActiveHigh", true);
			usbPttVendorId = state.getInt("usbPttVendorId", -1);
			usbPttProductId = state.getInt("usbPttProductId", -1);
			inputAudioRoute = state.getInt("inputAudioRoute", AudioRoutePolicy.SYSTEM_DEFAULT);
			outputAudioRoute = state.getInt("outputAudioRoute", AudioRoutePolicy.SYSTEM_DEFAULT);
			carrierFrequency = state.getInt("carrierFrequency", defaultCarrierFrequency);
			noiseSymbols = state.getInt("noiseSymbols", defaultNoiseSymbols);
			repeaterDelay = state.getInt("repeaterDelay", defaultRepeaterDelay);
			repeaterDebounce = state.getInt("repeaterDebounce", defaultRepeaterDebounce);
			callSign = state.getString("callSign", defaultCallSign);
			callSignOpenMode = state.getBoolean("callSignOpenMode", true);
			cwManualPending = state.getBoolean("cwManualPending", false);
			draftText = state.getString("draftText", defaultDraftText);
			pendingExportText = state.getString("pendingExportText");
			fancyHeader = state.getBoolean("fancyHeader", defaultFancyHeader);
			repeaterMode = state.getBoolean("repeaterMode", defaultRepeaterMode);
		}
		// The message log has one durable source of truth: SharedPreferences.
		// Activity state can be older than the latest received message and should
		// not carry hundreds of log strings through Android's saved-state Bundle.
		SharedPreferences historyPreferences = getPreferences(Context.MODE_PRIVATE);
		for (int i = 0; i < MESSAGE_HISTORY_LIMIT; ++i) {
			String mesg = historyPreferences.getString("m" + i, null);
			if (mesg != null)
				messages.add(mesg);
		}
		ultrasonicEnabled = Math.abs(carrierFrequency) > 3000;
		super.onCreate(state);
		installCrashLogHandler();
		EdgeToEdge.enable(this);
		ActivityMainBinding binding = ActivityMainBinding.inflate(getLayoutInflater());
		status = binding.status;
		TextView relayWordmark = binding.getRoot().findViewById(R.id.relayWordmark);
		if (relayWordmark != null) {
			android.text.SpannableString wordmark = new android.text.SpannableString("RELAY");
			wordmark.setSpan(new android.text.style.ForegroundColorSpan(Color.WHITE), 0, 2, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
			wordmark.setSpan(new android.text.style.CharacterStyle() {
				@Override public void updateDrawState(android.text.TextPaint paint) {
					paint.setShader(new android.graphics.LinearGradient(0f, -paint.getTextSize() * 0.72f,
							0f, paint.getTextSize() * 0.28f,
							new int[] { Color.rgb(255, 125, 125), Color.rgb(239, 55, 55),
								Color.rgb(198, 40, 40), Color.rgb(130, 18, 18) },
							new float[] { 0f, 0.28f, 0.72f, 1f }, android.graphics.Shader.TileMode.CLAMP));
					paint.setAntiAlias(true);
				}
			}, 2, 5, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
			wordmark.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), 0, 5, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
			relayWordmark.setText(wordmark);
			relayWordmark.setTypeface(android.graphics.Typeface.create("sans-serif-rounded", android.graphics.Typeface.BOLD));
			relayWordmark.setGravity(android.view.Gravity.START);
			relayWordmark.setTextSize(70);
			relayWordmark.setLetterSpacing(0.025f);
		}
		operatorSummary = binding.operatorSummary;
		handler = new Handler(getMainLooper());
		audioCallbackThread = new HandlerThread("RELAY-audio-decoder");
		audioCallbackThread.start();
		audioCallbackHandler = new Handler(audioCallbackThread.getLooper());
		audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
		usbPttController = new UsbSerialPttController(this);
		audioDeviceCallback = new AudioDeviceCallback() {
			@Override public void onAudioDevicesAdded(AudioDeviceInfo[] addedDevices) {
				if (handler != null) handler.post(() -> handleAudioDevicesChanged(addedDevices, false));
			}
			@Override public void onAudioDevicesRemoved(AudioDeviceInfo[] removedDevices) {
				if (handler != null) handler.post(() -> handleAudioDevicesChanged(removedDevices, true));
			}
		};
		exportDocumentLauncher = registerForActivityResult(new ActivityResultContracts.CreateDocument("text/plain"), uri -> {
			if (uri == null) { pendingExportText = null; return; }
			try (java.io.OutputStream output = getContentResolver().openOutputStream(uri)) {
				if (output == null) throw new java.io.IOException("Unable to open destination");
				output.write((pendingExportText == null ? "" : pendingExportText).getBytes(StandardCharsets.UTF_8));
				setStatus(getString(R.string.export_saved), true);
			} catch (java.io.IOException e) {
				setStatus(getString(R.string.export_failed), true);
			} finally {
				pendingExportText = null;
			}
		});
		SharedPreferences cwPrefs = getPreferences(Context.MODE_PRIVATE);
		deliveryTracker = RelayDeliveryTracker.restore(cwPrefs.getString("pendingDeliveries", ""));
		pendingControlPackets = RelayControlPacketQueue.restore(cwPrefs.getString("pendingControlPackets", ""));
		controlPacketsReadyAt = pendingControlPackets.isEmpty() ? 0L : System.currentTimeMillis() + ACK_TURNAROUND_DELAY_MS;
		receiveDedupCache = RelayReceiveDedupCache.restore(cwPrefs.getString("receivedPacketIds", ""), System.currentTimeMillis());
		cwCallSign = cwPrefs.getString("cwCallSign", state == null ? callSign : state.getString("cwCallSign", callSign));
		cwSpeed = cwPrefs.getInt("cwSpeed", 20);
		cwTone = cwPrefs.getInt("cwTone", 700);
		cwIntervalMinutes = cwPrefs.getInt("cwIntervalMinutes", 10);
		cwAutoEnabled = cwPrefs.getBoolean("cwAutoEnabled", false);
		nextCwIdAt = cwPrefs.getLong("nextCwIdAt", 0L);
		cwCountdown = binding.cwCountdown;
		cwDecoded = binding.cwDecoded;
		cwDecoder = new CwDecoder();
		cwDecoderEnabled = cwPrefs.getBoolean("cwDecoderEnabled", false);
		cwDecoderPaused = cwPrefs.getBoolean("cwDecoderPaused", false);
		radioTranscriptionEnabled = cwPrefs.getBoolean("radioTranscriptionEnabled", false);
		radioTranscriptAutoExport = cwPrefs.getBoolean("radioTranscriptAutoExport", false);
		cwAutoRetainContacts = cwPrefs.getBoolean("cwAutoRetainContacts", true);
		cwContacts = new CwContactBook(cwPrefs.getString("cwContacts", ""));
		spokenCallsignEnabled = cwPrefs.getBoolean("spokenCallsignEnabled", false);
		try {
			spokenCallsignMode = CallsignRecognizer.Mode.valueOf(
					cwPrefs.getString("spokenCallsignMode", "UNKNOWN"));
		} catch (IllegalArgumentException invalidMode) {
			spokenCallsignMode = CallsignRecognizer.Mode.UNKNOWN;
		}
		cwDecoded.setVisibility(cwDecoderEnabled ? View.VISIBLE : View.GONE);
		cwDecoded.setText(cwDecoder.getText());
		startCwCountdown();
		setContentView(binding.getRoot());
		// NoActionBar themes do not guarantee onCreateOptionsMenu() is invoked.
		// Build the hidden MenuItem registry explicitly because the category
		// buttons dispatch their actions through these MenuItems.
		onCreateOptionsMenu(new MenuBuilder(this));
		Button composeButton = findViewById(R.id.composeButton);
		if (composeButton != null) composeButton.setOnClickListener(v -> composeMessage(null));
		Button qraCwidButton = findViewById(R.id.qraCwidButton);
		if (qraCwidButton != null) qraCwidButton.setOnClickListener(v -> sendManualCwId());
		buildSettingsCategoryButtons();
		stopTxButton = findViewById(R.id.stopTxButton);
		if (stopTxButton != null) stopTxButton.setOnClickListener(v -> stopCurrentTransmission());
		updateStopTransmissionButton();
		radioTranscriptionPanel = findViewById(R.id.radioTranscriptionPanel);
		radioTranscriptionText = findViewById(R.id.radioTranscriptionText);
		radioTranscriptionTitle = findViewById(R.id.radioTranscriptionTitle);
		String savedTranscriptHistory = cwPrefs.getString("radioTranscriptHistory", "");
		if (!savedTranscriptHistory.isEmpty()) for (String entry : savedTranscriptHistory.split("\\n")) if (!entry.trim().isEmpty()) radioTranscriptHistory.add(entry);
		if (radioTranscriptionTitle != null) radioTranscriptionTitle.setOnClickListener(v -> showRecentTranscriptions());
		if (radioTranscriptionText != null) radioTranscriptionText.setOnClickListener(v -> showRecentTranscriptions());
		if (radioTranscriptionPanel != null) radioTranscriptionPanel.setOnClickListener(v -> showRecentTranscriptions());
		if (radioTranscriptionPanel != null) radioTranscriptionPanel.setVisibility(radioTranscriptionEnabled ? View.VISIBLE : View.GONE);
		if (radioTranscriptionEnabled && radioTranscriptionText != null) radioTranscriptionText.setText(R.string.radio_transcription_waiting);
		setStatus(getString(R.string.listening_paused));
		handleInsets();
		stagedCFO = new float[1];
		stagedMode = new int[1];
		stagedCall = new byte[10];
		payload = new byte[170];
		binding.messages.setAdapter(messages);
		binding.messages.setOnItemClickListener((adapterView, view, i, l) -> {
			String item = messages.getItem(i);
			if (item != null) {
				String[] mesg = item.split("\n", 2);
				if (mesg.length == 2)
					composeMessage(mesg[1], replyDestinationFromLog(item));
			}
		});
		binding.messages.setOnItemLongClickListener((adapterView, view, i, l) -> {
			String item = messages.getItem(i);
			if (item != null) {
				String[] mesg = item.split("\n", 2);
				if (mesg.length == 2) {
					String target = replyDestinationFromLog(item);
					if (target == null) transmitMessage(mesg[1]);
					else transmitDirectMessage(target, mesg[1], true);
				}
			}
			return true;
		});
		initAudioTrack();

		// Request microphone access immediately on first launch. Keep this separate
		// from notifications so Android presents the microphone permission clearly.
		if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
			ActivityCompat.requestPermissions(this,
					new String[]{Manifest.permission.RECORD_AUDIO}, permissionID);
		} else {
			initAudioRecord(false);
			requestNotificationPermissionIfNeeded();
		}
		createNotificationChannels();
		if ((spokenCallsignEnabled || radioTranscriptionEnabled) && !listeningPaused && recordChannel != 4
				&& ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
			startSpokenCallsignRuntime();
		}

		String message = extractIntent(getIntent());
		if (message != null)
			composeMessage(message);
	}

	private void handleInsets() {
		ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
			Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
			// Reclaim a small amount of the unused space above the header while
			// retaining clearance for the Android status-bar icons.
			int topClearance = Math.max(0, systemBars.top
					- (int)(8 * getResources().getDisplayMetrics().density));
			v.setPadding(systemBars.left, topClearance, systemBars.right, systemBars.bottom);
			return insets;
		});
	}

	@Override
	protected void onNewIntent(Intent intent) {
		super.onNewIntent(intent);
		String message = extractIntent(intent);
		if (message != null)
			composeMessage(message);
	}

	private String extractIntent(Intent intent) {
		String action = intent.getAction();
		if (action == null)
			return null;
		if (!action.equals(Intent.ACTION_SEND))
			return null;
		String type = intent.getType();
		if (type == null)
			return null;
		if (!type.equals("text/plain"))
			return null;
		return intent.getStringExtra(Intent.EXTRA_TEXT);
	}

	private void setNoiseSymbols(int newNoiseSymbols) {
		if (noiseSymbols == newNoiseSymbols)
			return;
		noiseSymbols = newNoiseSymbols;
		updateNoiseSymbolsMenu();
	}

	private void updateNoiseSymbolsMenu() {
		switch (noiseSymbols) {
			case 0:
				menu.findItem(R.id.action_disable_noise).setChecked(true);
				break;
			case 1:
				menu.findItem(R.id.action_set_noise_quarter_second).setChecked(true);
				break;
			case 3:
				menu.findItem(R.id.action_set_noise_half_second).setChecked(true);
				break;
			case 6:
				menu.findItem(R.id.action_set_noise_one_second).setChecked(true);
				break;
			case 11:
				menu.findItem(R.id.action_set_noise_two_seconds).setChecked(true);
				break;
			case 22:
				menu.findItem(R.id.action_set_noise_four_seconds).setChecked(true);
				break;
		}
	}

	private void setRepeaterDelay(int newRepeaterDelay) {
		if (repeaterDelay == newRepeaterDelay)
			return;
		repeaterDelay = newRepeaterDelay;
		updateRepeaterDelayMenu();
	}

	private void updateRepeaterDelayMenu() {
		switch (repeaterDelay) {
			case 0:
				menu.findItem(R.id.action_set_repeater_no_delay).setChecked(true);
				break;
			case 1:
				menu.findItem(R.id.action_set_repeater_delay_one_second).setChecked(true);
				break;
			case 2:
				menu.findItem(R.id.action_set_repeater_delay_two_seconds).setChecked(true);
				break;
			case 4:
				menu.findItem(R.id.action_set_repeater_delay_four_seconds).setChecked(true);
				break;
			case 8:
				menu.findItem(R.id.action_set_repeater_delay_eight_seconds).setChecked(true);
				break;
		}
	}


	private void setRepeaterDebounce(int newRepeaterDebounce) {
		if (repeaterDebounce == newRepeaterDebounce)
			return;
		repeaterDebounce = newRepeaterDebounce;
		updateRepeaterDebounceMenu();
	}

	private void updateRepeaterDebounceMenu() {
		switch (repeaterDebounce) {
			case 0:
				menu.findItem(R.id.action_set_repeater_allow_bouncing).setChecked(true);
				break;
			case 15:
				menu.findItem(R.id.action_set_repeater_debounce_quarter_minute).setChecked(true);
				break;
			case 30:
				menu.findItem(R.id.action_set_repeater_debounce_half_minute).setChecked(true);
				break;
			case 60:
				menu.findItem(R.id.action_set_repeater_debounce_one_minute).setChecked(true);
				break;
			case 120:
				menu.findItem(R.id.action_set_repeater_debounce_two_minutes).setChecked(true);
				break;
		}
	}

	private void setFancyHeader(boolean newFancyHeader) {
		if (fancyHeader == newFancyHeader)
			return;
		fancyHeader = newFancyHeader;
		updateFancyHeaderMenu();
	}

	private void updateFancyHeaderMenu() {
		if (fancyHeader)
			menu.findItem(R.id.action_enable_fancy_header).setChecked(true);
		else
			menu.findItem(R.id.action_disable_fancy_header).setChecked(true);
	}

	private void setRepeaterMode(boolean newRepeaterMode) {
		if (repeaterMode == newRepeaterMode)
			return;
		repeaterMode = newRepeaterMode;
		if (!newRepeaterMode && repeaterTransmissionActive) {
			if (repeaterStart != null) {
				handler.removeCallbacks(repeaterStart);
				repeaterStart = null;
			}
			// Disabling Parrot Mode cancels both a delayed start and an active repeat.
			txDrainPending = false;
			abortModemTransmission(audioTrack);
		}
		updateRepeaterModeMenu();
		updateOperatorSummary();
	}

	private void updateRepeaterModeMenu() {
		if (repeaterMode)
			menu.findItem(R.id.action_enable_repeater_mode).setChecked(true);
		else
			menu.findItem(R.id.action_disable_repeater_mode).setChecked(true);
	}

	private void setOutputRate(int newSampleRate) {
		// Do not replace the stream while a modem frame sequence or CW ID is active.
		// Parrot Mode can be busy while its prepared AudioTrack is still stopped.
		if (modemTxBusy || cwAudioTrack != null || audioTrack.getPlayState() == AudioTrack.PLAYSTATE_PLAYING)
			return;
		if (outputRate == newSampleRate)
			return;
		outputRate = newSampleRate;
		updateOutputRateMenu();
		initAudioTrack();
	}

	private void updateOutputRateMenu() {
		switch (outputRate) {
			case 8000:
				menu.findItem(R.id.action_set_output_rate_8000).setChecked(true);
				break;
			case 16000:
				menu.findItem(R.id.action_set_output_rate_16000).setChecked(true);
				break;
			case 32000:
				menu.findItem(R.id.action_set_output_rate_32000).setChecked(true);
				break;
			case 44100:
				menu.findItem(R.id.action_set_output_rate_44100).setChecked(true);
				break;
			case 48000:
				menu.findItem(R.id.action_set_output_rate_48000).setChecked(true);
				break;
		}
	}

	private void updateRecordRateMenu() {
		switch (recordRate) {
			case 8000:
				menu.findItem(R.id.action_set_record_rate_8000).setChecked(true);
				break;
			case 16000:
				menu.findItem(R.id.action_set_record_rate_16000).setChecked(true);
				break;
			case 32000:
				menu.findItem(R.id.action_set_record_rate_32000).setChecked(true);
				break;
			case 44100:
				menu.findItem(R.id.action_set_record_rate_44100).setChecked(true);
				break;
			case 48000:
				menu.findItem(R.id.action_set_record_rate_48000).setChecked(true);
				break;
		}
	}

	private void updateRecordChannelMenu() {
		switch (recordChannel) {
			case 0:
				menu.findItem(R.id.action_set_record_channel_default).setChecked(true);
				break;
			case 1:
				menu.findItem(R.id.action_set_record_channel_first).setChecked(true);
				break;
			case 2:
				menu.findItem(R.id.action_set_record_channel_second).setChecked(true);
				break;
			case 3:
				menu.findItem(R.id.action_set_record_channel_summation).setChecked(true);
				break;
			case 4:
				menu.findItem(R.id.action_set_record_channel_analytic).setChecked(true);
				break;
		}
	}


	private void registerUsbPttReceiver() {
		if (usbPttReceiverRegistered) return;
		IntentFilter filter = new IntentFilter(ACTION_USB_PTT_PERMISSION);
		filter.addAction(UsbManager.ACTION_USB_DEVICE_DETACHED);
		filter.addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED);
		ContextCompat.registerReceiver(this, usbPttReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED);
		usbPttReceiverRegistered = true;
	}

	private void unregisterUsbPttReceiver() {
		if (!usbPttReceiverRegistered) return;
		try { unregisterReceiver(usbPttReceiver); } catch (IllegalArgumentException ignored) { }
		usbPttReceiverRegistered = false;
	}

	private void requestUsbPttPermission(UsbDevice device) {
		if (device == null || usbPttController == null) return;
		pendingUsbPttDeviceId = device.getDeviceId();
		Intent intent = new Intent(ACTION_USB_PTT_PERMISSION).setPackage(getPackageName());
		int flags = PendingIntent.FLAG_UPDATE_CURRENT;
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) flags |= PendingIntent.FLAG_MUTABLE;
		PendingIntent permissionIntent = PendingIntent.getBroadcast(this, device.getDeviceId(), intent, flags);
		usbPttController.requestPermission(device, permissionIntent);
		setStatus(getString(R.string.ptt_usb_permission_request), true);
	}

	private void connectUsbPttDevice(UsbDevice device) {
		if (usbPttController == null || device == null || !PttControlPolicy.requiresUsbSerial(pttMode)) return;
		try {
			usbPttController.connect(device, pttMode, pttActiveHigh);
			usbPttVendorId = device.getVendorId();
			usbPttProductId = device.getProductId();
			getPreferences(Context.MODE_PRIVATE).edit()
				.putInt("usbPttVendorId", usbPttVendorId)
				.putInt("usbPttProductId", usbPttProductId).apply();
			setStatus(getString(R.string.ptt_usb_connected), true);
			scheduleQueuedTransmissionsAfterRouteChange();
		} catch (IOException | RuntimeException failure) {
			usbPttController.close(pttMode, pttActiveHigh);
			setStatus(getString(R.string.ptt_usb_connect_failed, failure.getMessage()), true);
		}
	}

	private void showUsbPttDevicePicker() {
		if (usbPttController == null) return;
		List<UsbSerialPttController.DeviceChoice> devices = usbPttController.discover();
		if (devices.isEmpty()) {
			setStatus(getString(R.string.ptt_usb_no_devices), true);
			return;
		}
		String[] labels = new String[devices.size()];
		for (int i = 0; i < devices.size(); i++) labels[i] = devices.get(i).label;
		new AlertDialog.Builder(this, R.style.Theme_AlertDialog)
			.setTitle(R.string.ptt_usb_select_title)
			.setItems(labels, (dialog, which) -> {
				UsbDevice device = devices.get(which).device;
				usbPttVendorId = device.getVendorId();
				usbPttProductId = device.getProductId();
				getPreferences(Context.MODE_PRIVATE).edit()
					.putInt("usbPttVendorId", usbPttVendorId)
					.putInt("usbPttProductId", usbPttProductId).apply();
				if (pttMode == PTT_MODE_OFF) {
					pttMode = PTT_MODE_RTS;
					getPreferences(Context.MODE_PRIVATE).edit().putInt("pttMode", pttMode).apply();
					updatePttMenus();
				}
				if (usbPttController.hasPermission(device)) connectUsbPttDevice(device);
				else requestUsbPttPermission(device);
			})
			.setNegativeButton(R.string.cancel, null)
			.show();
	}

	private void reconnectSavedUsbPttDevice() {
		if (!PttControlPolicy.requiresUsbSerial(pttMode) || usbPttController == null || usbPttController.isConnected()) return;
		if (usbPttVendorId < 0 || usbPttProductId < 0) return;
		UsbDevice match = null;
		for (UsbSerialPttController.DeviceChoice choice : usbPttController.discover()) {
			UsbDevice device = choice.device;
			if (device.getVendorId() == usbPttVendorId && device.getProductId() == usbPttProductId) {
				if (match != null) {
					setStatus(getString(R.string.ptt_usb_multiple_matches), true);
					return;
				}
				match = device;
			}
		}
		if (match == null) {
			setStatus(getString(R.string.ptt_usb_not_connected), true);
			return;
		}
		if (usbPttController.hasPermission(match)) connectUsbPttDevice(match);
		else requestUsbPttPermission(match);
	}

	private void scheduleQueuedTransmissionsAfterRouteChange() {
		if (handler == null || !activityResumed) return;
		handler.post(() -> {
			if (!activityResumed) return;
			pumpControlPackets();
			scheduleDeliveryRetryCheck(250L);
		});
	}

	private boolean externalPttReady() {
		return PttControlPolicy.canTransmit(pttMode,
				usbPttController != null && usbPttController.isConnected());
	}

	private void setPttMode(int mode) {
		if (!PttControlPolicy.isSupportedMode(mode)) {
			setStatus(getString(R.string.ptt_mode_unsupported), true);
			return;
		}
		if (modemTxBusy || cwAudioTrack != null) {
			setStatus(getString(R.string.ptt_change_after_transmit), true);
			return;
		}
		if (pttMode != mode) {
			releaseExternalPtt();
			if (usbPttController != null) usbPttController.close(pttMode, pttActiveHigh);
		}
		pttMode = mode;
		getPreferences(Context.MODE_PRIVATE).edit().putInt("pttMode", pttMode).apply();
		updatePttMenus();
		if (mode == PTT_MODE_OFF) {
			setStatus(getString(R.string.ptt_disabled), true);
		} else if (usbPttController != null && !usbPttController.isConnected()) {
			if (usbPttVendorId >= 0 && usbPttProductId >= 0) reconnectSavedUsbPttDevice();
			else showUsbPttDevicePicker();
		}
		scheduleQueuedTransmissionsAfterRouteChange();
	}

	private void setPttPolarity(boolean activeHigh) {
		if (modemTxBusy || cwAudioTrack != null) {
			setStatus(getString(R.string.ptt_change_after_transmit), true);
			return;
		}
		pttActiveHigh = activeHigh;
		getPreferences(Context.MODE_PRIVATE).edit().putBoolean("pttActiveHigh", activeHigh).apply();
		if (usbPttController != null && usbPttController.isConnected()) {
			try { usbPttController.setTransmit(false, pttMode, pttActiveHigh); }
			catch (IOException | RuntimeException failure) { setStatus(getString(R.string.ptt_usb_line_error), true); }
		}
		updatePttMenus();
	}

	private boolean beginExternalPtt() {
		if (pttMode == PTT_MODE_OFF) return true;
		if (usbPttController == null || !usbPttController.isConnected()) {
			setStatus(getString(R.string.ptt_usb_not_connected), true);
			return false;
		}
		try {
			if (!usbPttController.setTransmit(true, pttMode, pttActiveHigh)) {
				setStatus(getString(R.string.ptt_usb_line_error), true);
				return false;
			}
			// Give the radio/interface a short key-up interval before the first modem or CW sample.
			SystemClock.sleep(120L);
			return true;
		} catch (IOException | RuntimeException failure) {
			setStatus(getString(R.string.ptt_usb_line_error), true);
			usbPttController.close(pttMode, pttActiveHigh);
			return false;
		}
	}

	private void releaseExternalPtt() {
		if (pttMode == PTT_MODE_OFF || usbPttController == null || !usbPttController.isConnected()) return;
		try {
			usbPttController.setTransmit(false, pttMode, pttActiveHigh);
		} catch (IOException | RuntimeException failure) {
			usbPttController.close(pttMode, pttActiveHigh);
			if (activityResumed) setStatus(getString(R.string.ptt_usb_line_error), true);
		}
	}

	private void updateAudioRouteMenus() {
		if (menu == null) return;
		int inputId = inputAudioRoute == AudioRoutePolicy.WIRED_HEADSET ? R.id.action_input_route_wired
				: inputAudioRoute == AudioRoutePolicy.USB_AUDIO ? R.id.action_input_route_usb
				: inputAudioRoute == AudioRoutePolicy.PHONE_BUILT_IN ? R.id.action_input_route_builtin : R.id.action_input_route_auto;
		int outputId = outputAudioRoute == AudioRoutePolicy.WIRED_HEADSET ? R.id.action_output_route_wired
				: outputAudioRoute == AudioRoutePolicy.USB_AUDIO ? R.id.action_output_route_usb
				: outputAudioRoute == AudioRoutePolicy.PHONE_BUILT_IN ? R.id.action_output_route_builtin : R.id.action_output_route_auto;
		menu.findItem(inputId).setChecked(true);
		menu.findItem(outputId).setChecked(true);
	}

	private void updatePttMenus() {
		if (menu == null) return;
		int checked = pttMode == PTT_MODE_RTS ? R.id.action_ptt_usb_rts
				: pttMode == PTT_MODE_DTR ? R.id.action_ptt_usb_dtr : R.id.action_ptt_off;
		menu.findItem(checked).setChecked(true);
		menu.findItem(R.id.action_ptt_invert).setChecked(!pttActiveHigh);
	}

	private void updateAudioSourceMenu() {
		switch (audioSource) {
			case MediaRecorder.AudioSource.DEFAULT:
				menu.findItem(R.id.action_set_source_default).setChecked(true);
				break;
			case MediaRecorder.AudioSource.MIC:
				menu.findItem(R.id.action_set_source_microphone).setChecked(true);
				break;
			case MediaRecorder.AudioSource.CAMCORDER:
				menu.findItem(R.id.action_set_source_camcorder).setChecked(true);
				break;
			case MediaRecorder.AudioSource.VOICE_RECOGNITION:
				menu.findItem(R.id.action_set_source_voice_recognition).setChecked(true);
				break;
			case MediaRecorder.AudioSource.UNPROCESSED:
				menu.findItem(R.id.action_set_source_unprocessed).setChecked(true);
				break;
		}
	}

	private void setOutputChannel(int newChannelSelect) {
		// Keep the AudioTrack instance and channel layout stable for the full TX.
		if (modemTxBusy || cwAudioTrack != null || audioTrack.getPlayState() == AudioTrack.PLAYSTATE_PLAYING)
			return;
		if (outputChannel == newChannelSelect)
			return;
		outputChannel = newChannelSelect;
		updateOutputChannelMenu();
		initAudioTrack();
	}

	private void updateOutputChannelMenu() {
		switch (outputChannel) {
			case 0:
				menu.findItem(R.id.action_set_output_channel_default).setChecked(true);
				break;
			case 1:
				menu.findItem(R.id.action_set_output_channel_first).setChecked(true);
				break;
			case 2:
				menu.findItem(R.id.action_set_output_channel_second).setChecked(true);
				break;
			case 4:
				menu.findItem(R.id.action_set_output_channel_analytic).setChecked(true);
				break;
		}
	}

	@SuppressLint("RestrictedApi") // RELAY builds this AppCompat menu as an internal action registry.
	@Override
	public boolean onCreateOptionsMenu(Menu menu) {
		getMenuInflater().inflate(R.menu.menu_main, menu);
		menu.findItem(R.id.action_set_source_unprocessed).setEnabled(Build.VERSION.SDK_INT >= Build.VERSION_CODES.N);
		this.menu = menu;
		updateOutputRateMenu();
		updateOutputChannelMenu();
		updateRecordRateMenu();
		updateRecordChannelMenu();
		updateAudioSourceMenu();
		updateAudioRouteMenus();
		updatePttMenus();
		updateNoiseSymbolsMenu();
		updateRepeaterDelayMenu();
		updateRepeaterDebounceMenu();
		updateFancyHeaderMenu();
		updateRepeaterModeMenu();
		updateNotificationMenu();
		MenuItem listeningItem = menu.findItem(R.id.action_listening_toggle);
		listeningItem.setChecked(false);
		listeningItem.setTitle(R.string.resume_listening);
		menu.findItem(R.id.action_cw_decoder_toggle).setChecked(cwDecoderEnabled);
		MenuItem cwPauseItem = menu.findItem(R.id.action_cw_decoder_pause);
		cwPauseItem.setEnabled(cwDecoderEnabled);
		cwPauseItem.setChecked(cwDecoderPaused);
		cwPauseItem.setTitle(cwDecoderPaused ? R.string.cw_decoder_resume : R.string.cw_decoder_pause);
		menu.findItem(R.id.action_cw_contacts_auto).setChecked(cwAutoRetainContacts);
		menu.findItem(R.id.action_spoken_callsign_toggle).setChecked(spokenCallsignEnabled);
		menu.findItem(R.id.action_radio_transcription_toggle).setChecked(radioTranscriptionEnabled);
		menu.findItem(R.id.action_radio_transcription_auto_export).setChecked(radioTranscriptAutoExport);
		menu.findItem(R.id.action_radio_transcription_recent).setEnabled(!radioTranscriptHistory.isEmpty());
		menu.findItem(R.id.action_radio_transcription_export).setEnabled(!radioTranscriptHistory.isEmpty());
		menu.findItem(R.id.action_radio_transcription_clear).setEnabled(!radioTranscriptHistory.isEmpty());
		SharedPreferences displayPreferences = getPreferences(Context.MODE_PRIVATE);
		boolean callsignLookupInApp = displayPreferences.getBoolean("callsignLookupInApp", true);
		menu.findItem(R.id.action_callsign_result_in_app).setChecked(callsignLookupInApp);
		menu.findItem(R.id.action_callsign_result_browser).setChecked(!callsignLookupInApp);
		updateSpokenCallsignModeMenu();
		// The legacy Android overflow menu is intentionally hidden. Its MenuItems
		// remain the action registry used by the new category popup interface.
		for (int i = 0; i < menu.size(); i++) menu.getItem(i).setVisible(false);
		return true;
	}

	private void buildSettingsCategoryButtons() {
		settingsCategoryButtons = findViewById(R.id.settingsCategoryButtons);
		if (settingsCategoryButtons == null) return;
		settingsCategoryButtons.removeAllViews();
		String[][] rows = {
			{"OPERATE", "MESSAGES", "RECEIVE", "REPEATER", "TRANSMIT"},
			{"AUDIO / PTT", "STATION", "PREFERENCES", "HELP", "ADVANCED"}
		};
		for (String[] names : rows) {
			LinearLayout row = new LinearLayout(this);
			row.setOrientation(LinearLayout.HORIZONTAL);
			row.setGravity(android.view.Gravity.CENTER);
			for (String name : names) {
				Button button = new Button(this);
				button.setText(name);
				button.setAllCaps(false);
				button.setTextSize(10);
				button.setTextColor(Color.WHITE);
				button.setMinWidth(0);
				button.setMinHeight(0);
				button.setPadding(3, 0, 3, 0);
				button.setSingleLine(true);
				button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(55, 55, 55)));
				LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0,
					(int)(38 * getResources().getDisplayMetrics().density), 1f);
				params.setMargins(2, 2, 2, 2);
				row.addView(button, params);
				button.setOnClickListener(v -> {
					try {
						showSettingsCategory(name);
					} catch (RuntimeException error) {
						android.util.Log.e("RELAY", "Could not open settings category: " + name, error);
						setStatus("Could not open " + name + ": " + error.getClass().getSimpleName(), true);
					}
				});
			}
			settingsCategoryButtons.addView(row, new LinearLayout.LayoutParams(
				ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
		}
	}

	private int[] categoryActionIds(String category) {
		switch (category) {
			case "OPERATE": return new int[]{R.id.action_listening_toggle,R.id.action_compose,R.id.action_ping,R.id.action_cw_id_now,R.id.action_enable_repeater_mode,R.id.action_disable_repeater_mode,R.id.action_radio_transcription_recent,R.id.action_cw_contacts_show};
			case "MESSAGES": return new int[]{R.id.action_compose,R.id.action_ping,R.id.action_quick_messages,R.id.action_conversations,R.id.action_export_messages,R.id.action_clear_session,R.id.action_delete_messages};
			case "RECEIVE": return new int[]{R.id.action_listening_toggle,R.id.action_cw_decoder_toggle,R.id.action_cw_decoder_pause,R.id.action_cw_decoder_clear,R.id.action_spoken_callsign_toggle,R.id.action_spoken_callsign_mode_select,R.id.action_radio_transcription_toggle,R.id.action_radio_transcription_auto_export,R.id.action_radio_transcription_recent,R.id.action_radio_transcription_export,R.id.action_radio_transcription_clear};
			case "TRANSMIT": return new int[]{R.id.action_cw_id_settings,R.id.action_cw_id_now};
			case "REPEATER": return new int[]{R.id.action_enable_repeater_mode,R.id.action_disable_repeater_mode,R.id.action_set_repeater_no_delay,R.id.action_set_repeater_delay_one_second,R.id.action_set_repeater_delay_two_seconds,R.id.action_set_repeater_delay_four_seconds,R.id.action_set_repeater_delay_eight_seconds,R.id.action_repeater_blocked_callsigns,R.id.action_set_repeater_allow_bouncing,R.id.action_set_repeater_debounce_quarter_minute,R.id.action_set_repeater_debounce_half_minute,R.id.action_set_repeater_debounce_one_minute,R.id.action_set_repeater_debounce_two_minutes};
			case "AUDIO / PTT": return new int[]{R.id.action_set_output_rate_8000,R.id.action_set_output_rate_16000,R.id.action_set_output_rate_32000,R.id.action_set_output_rate_44100,R.id.action_set_output_rate_48000,R.id.action_set_output_channel_default,R.id.action_set_output_channel_first,R.id.action_set_output_channel_second,R.id.action_set_output_channel_analytic,R.id.action_disable_noise,R.id.action_set_noise_quarter_second,R.id.action_set_noise_half_second,R.id.action_set_noise_one_second,R.id.action_set_noise_two_seconds,R.id.action_set_noise_four_seconds,R.id.action_enable_fancy_header,R.id.action_disable_fancy_header,R.id.action_set_carrier_frequency,R.id.action_output_route_auto,R.id.action_output_route_wired,R.id.action_output_route_usb,R.id.action_output_route_builtin,R.id.action_set_record_rate_8000,R.id.action_set_record_rate_16000,R.id.action_set_record_rate_32000,R.id.action_set_record_rate_44100,R.id.action_set_record_rate_48000,R.id.action_set_record_channel_default,R.id.action_set_record_channel_first,R.id.action_set_record_channel_second,R.id.action_set_record_channel_summation,R.id.action_set_record_channel_analytic,R.id.action_set_source_default,R.id.action_set_source_microphone,R.id.action_set_source_camcorder,R.id.action_set_source_voice_recognition,R.id.action_set_source_unprocessed,R.id.action_input_route_auto,R.id.action_input_route_wired,R.id.action_input_route_usb,R.id.action_input_route_builtin,R.id.action_show_spectrum,R.id.action_ptt_off,R.id.action_ptt_usb_rts,R.id.action_ptt_usb_dtr,R.id.action_ptt_select_usb,R.id.action_ptt_invert};
			case "STATION": return new int[]{R.id.action_edit_call_sign,R.id.action_callsign_lookup,R.id.action_callsign_result_in_app,R.id.action_callsign_result_browser,R.id.action_cw_contacts_auto,R.id.action_cw_contacts_show,R.id.action_cw_contacts_clear};
			case "PREFERENCES": return new int[]{R.id.action_incoming_sound,R.id.action_incoming_vibration};
			case "HELP": return new int[]{R.id.action_help,R.id.action_privacy_policy,R.id.action_about};
			default: return new int[]{R.id.action_enable_ultrasonic,R.id.action_crash_logs,R.id.action_force_quit};
		}
	}

	private String settingDescription(int id) {
		switch (id) {
			case R.id.action_compose: return "Write a message, choose a destination callsign, and transmit.";
			case R.id.action_ping: return "Send a short signal to let other stations know you are listening.";
			case R.id.action_quick_messages: return "Choose or edit saved message templates.";
			case R.id.action_conversations: return "View message history grouped by callsign.";
			case R.id.action_export_messages: return "Save the message history as a plain-text file.";
			case R.id.action_clear_session: return "Select which session records to erase.";
			case R.id.action_delete_messages: return "Permanently clear the message list and saved message history.";
			case R.id.action_listening_toggle: return "Start or pause modem reception and decoding.";
			case R.id.action_cw_decoder_toggle: return "Enable or disable Morse code decoding from the audio input.";
			case R.id.action_cw_decoder_pause: return "Temporarily pause CW decoding without disabling it.";
			case R.id.action_cw_decoder_clear: return "Clear the current decoded Morse text.";
			case R.id.action_spoken_callsign_toggle: return "Listen for spoken station callsigns using the bundled offline speech model.";
			case R.id.action_spoken_callsign_mode_select: return "Choose whether callsign validation targets GMRS, amateur radio, or either.";
			case R.id.action_radio_transcription_toggle: return "Turn rolling radio-audio transcription on or off.";
			case R.id.action_radio_transcription_auto_export: return "Automatically save transcription sessions as text files.";
			case R.id.action_radio_transcription_recent: return "Open the most recent retained transcription lines.";
			case R.id.action_radio_transcription_export: return "Export the retained transcription history to TXT.";
			case R.id.action_radio_transcription_clear: return "Erase the retained transcription history.";
			case R.id.action_cw_id_settings: return "Set the station ID, CW speed, tone, interval, and automatic ID behavior.";
			case R.id.action_cw_id_now: return "Queue an immediate Morse station identification.";
			case R.id.action_enable_repeater_mode: return "Enable digital Parrot Mode: decode and retransmit eligible packets.";
			case R.id.action_disable_repeater_mode: return "Disable digital Parrot Mode.";
			case R.id.action_repeater_blocked_callsigns: return "Maintain callsigns that Parrot Mode must not retransmit.";
			case R.id.action_set_carrier_frequency: return "Set the modem audio carrier frequency.";
			case R.id.action_show_spectrum: return "Display live spectrum and spectrogram diagnostics.";
			case R.id.action_ptt_select_usb: return "Choose the USB serial interface used for external push-to-talk.";
			case R.id.action_ptt_invert: return "Invert the active electrical level for the selected PTT line.";
			case R.id.action_edit_call_sign: return "Set the callsign RELAY places in outgoing packets.";
			case R.id.action_callsign_lookup: return "Look up a callsign in the available callbook.";
			case R.id.action_cw_contacts_auto: return "Automatically retain callsigns decoded from CW.";
			case R.id.action_cw_contacts_show: return "View callsigns retained from CW reception.";
			case R.id.action_cw_contacts_clear: return "Clear the retained CW contact list.";
			case R.id.action_incoming_sound: return "Play the Android notification sound when a message arrives.";
			case R.id.action_incoming_vibration: return "Vibrate the phone when a message arrives.";
			case R.id.action_help: return "Read the in-app operating guide and setting explanations.";
			case R.id.action_privacy_policy: return "View RELAY's privacy policy.";
			case R.id.action_about: return "View app version and developer information.";
			case R.id.action_enable_ultrasonic: return "Configure the optional ultrasonic decoder mode.";
			case R.id.action_crash_logs: return "Review retained crash reports, copy them, export them to TXT, or clear them explicitly.";
			case R.id.action_force_quit: return "Force-close RELAY. Use only if normal exit is unavailable.";
			default:
				if (id == R.id.action_set_output_rate_8000 || id == R.id.action_set_output_rate_16000 || id == R.id.action_set_output_rate_32000 || id == R.id.action_set_output_rate_44100 || id == R.id.action_set_output_rate_48000) return "Select the audio sample rate used for transmitted modem audio.";
				if (id == R.id.action_set_record_rate_8000 || id == R.id.action_set_record_rate_16000 || id == R.id.action_set_record_rate_32000 || id == R.id.action_set_record_rate_44100 || id == R.id.action_set_record_rate_48000) return "Select the sample rate used to capture incoming radio audio.";
				if (id == R.id.action_set_output_channel_default || id == R.id.action_set_output_channel_first || id == R.id.action_set_output_channel_second || id == R.id.action_set_output_channel_analytic) return "Choose which output audio channel carries the modem signal.";
				if (id == R.id.action_set_record_channel_default || id == R.id.action_set_record_channel_first || id == R.id.action_set_record_channel_second || id == R.id.action_set_record_channel_summation || id == R.id.action_set_record_channel_analytic) return "Choose how RELAY uses the captured input audio channels.";
				if (id == R.id.action_set_source_default || id == R.id.action_set_source_microphone || id == R.id.action_set_source_camcorder || id == R.id.action_set_source_voice_recognition || id == R.id.action_set_source_unprocessed) return "Choose the Android audio capture processing profile.";
				if (id == R.id.action_output_route_auto || id == R.id.action_output_route_wired || id == R.id.action_output_route_usb || id == R.id.action_output_route_builtin) return "Choose where transmitted modem and CW audio is routed.";
				if (id == R.id.action_input_route_auto || id == R.id.action_input_route_wired || id == R.id.action_input_route_usb || id == R.id.action_input_route_builtin) return "Choose which connected device supplies incoming radio audio.";
				if (id == R.id.action_ptt_off || id == R.id.action_ptt_usb_rts || id == R.id.action_ptt_usb_dtr) return "Choose the external push-to-talk control method.";
				if (id == R.id.action_set_repeater_no_delay || id == R.id.action_set_repeater_delay_one_second || id == R.id.action_set_repeater_delay_two_seconds || id == R.id.action_set_repeater_delay_four_seconds || id == R.id.action_set_repeater_delay_eight_seconds) return "Set how long Parrot Mode waits before retransmitting a decoded packet.";
				if (id == R.id.action_set_repeater_allow_bouncing || id == R.id.action_set_repeater_debounce_quarter_minute || id == R.id.action_set_repeater_debounce_half_minute || id == R.id.action_set_repeater_debounce_one_minute || id == R.id.action_set_repeater_debounce_two_minutes) return "Set the duplicate-repeat suppression interval.";
				if (id == R.id.action_disable_noise || id == R.id.action_set_noise_quarter_second || id == R.id.action_set_noise_half_second || id == R.id.action_set_noise_one_second || id == R.id.action_set_noise_two_seconds || id == R.id.action_set_noise_four_seconds) return "Set the leading quiet interval before the modem packet.";
				if (id == R.id.action_enable_fancy_header || id == R.id.action_disable_fancy_header) return "Include or omit the optional modem transmission header.";
				if (id == R.id.action_callsign_result_in_app || id == R.id.action_callsign_result_browser) return "Choose where callsign lookup results are displayed.";
				return "Select this named option. The current choice is shown with a check mark.";
		}
	}

	private String categorySectionTitle(String category, int id) {
		if ("OPERATE".equals(category)) {
			if (id == R.id.action_listening_toggle) return "RECEIVE CONTROL";
			if (id == R.id.action_compose || id == R.id.action_ping) return "QUICK TRANSMIT";
			if (id == R.id.action_cw_id_now || id == R.id.action_enable_repeater_mode || id == R.id.action_disable_repeater_mode) return "STATION / REPEATER";
			return "RECENT ACTIVITY";
		}
		if ("MESSAGES".equals(category)) {
			if (id == R.id.action_compose || id == R.id.action_ping || id == R.id.action_quick_messages) return "SEND";
			if (id == R.id.action_conversations || id == R.id.action_export_messages) return "HISTORY";
			return "SESSION MAINTENANCE";
		}
		if ("RECEIVE".equals(category)) {
			if (id == R.id.action_listening_toggle) return "RECEIVER";
			if (id == R.id.action_cw_decoder_toggle || id == R.id.action_cw_decoder_pause || id == R.id.action_cw_decoder_clear) return "MORSE / CW";
			if (id == R.id.action_spoken_callsign_toggle || id == R.id.action_spoken_callsign_mode_select) return "SPOKEN CALLSIGNS";
			return "RADIO TRANSCRIPTION";
		}
		if ("REPEATER".equals(category)) {
			if (id == R.id.action_enable_repeater_mode || id == R.id.action_disable_repeater_mode) return "PARROT MODE";
			if (id == R.id.action_repeater_blocked_callsigns) return "ACCESS CONTROL";
			if (id == R.id.action_set_repeater_no_delay || id == R.id.action_set_repeater_delay_one_second || id == R.id.action_set_repeater_delay_two_seconds || id == R.id.action_set_repeater_delay_four_seconds || id == R.id.action_set_repeater_delay_eight_seconds) return "RETRANSMIT DELAY";
			return "DUPLICATE SUPPRESSION";
		}
		if ("TRANSMIT".equals(category)) return id == R.id.action_cw_id_now ? "IDENTIFY NOW" : "CW ID CONFIGURATION";
		if ("AUDIO / PTT".equals(category)) {
			if (id == R.id.action_set_output_rate_8000 || id == R.id.action_set_output_rate_16000 || id == R.id.action_set_output_rate_32000 || id == R.id.action_set_output_rate_44100 || id == R.id.action_set_output_rate_48000 || id == R.id.action_set_output_channel_default || id == R.id.action_set_output_channel_first || id == R.id.action_set_output_channel_second || id == R.id.action_set_output_channel_analytic || id == R.id.action_disable_noise || id == R.id.action_set_noise_quarter_second || id == R.id.action_set_noise_half_second || id == R.id.action_set_noise_one_second || id == R.id.action_set_noise_two_seconds || id == R.id.action_set_noise_four_seconds || id == R.id.action_enable_fancy_header || id == R.id.action_disable_fancy_header || id == R.id.action_set_carrier_frequency || id == R.id.action_output_route_auto || id == R.id.action_output_route_wired || id == R.id.action_output_route_usb || id == R.id.action_output_route_builtin) return "TRANSMIT AUDIO";
			if (id == R.id.action_ptt_off || id == R.id.action_ptt_usb_rts || id == R.id.action_ptt_usb_dtr || id == R.id.action_ptt_select_usb || id == R.id.action_ptt_invert) return "PUSH-TO-TALK";
			if (id == R.id.action_show_spectrum) return "DIAGNOSTICS";
			return "RECEIVE AUDIO";
		}
		if ("STATION".equals(category)) {
			if (id == R.id.action_edit_call_sign) return "STATION IDENTITY";
			if (id == R.id.action_callsign_lookup || id == R.id.action_callsign_result_in_app || id == R.id.action_callsign_result_browser) return "CALLSIGN LOOKUP";
			return "CW CONTACTS";
		}
		if ("PREFERENCES".equals(category)) return "ARRIVAL NOTIFICATIONS";
		if ("HELP".equals(category)) return "DOCUMENTATION";
		return "DIAGNOSTICS / APP CONTROL";
	}

	private boolean isSingleChoiceMenuItem(MenuItem item) {
		int group = item.getGroupId();
		return group == R.id.group_spoken_mode || group == R.id.group_repeater_mode
				|| group == R.id.group_repeater_delay || group == R.id.group_repeater_debounce
				|| group == R.id.group_tx_rate || group == R.id.group_tx_channel
				|| group == R.id.group_tx_leading_noise || group == R.id.group_tx_header
				|| group == R.id.group_rx_rate || group == R.id.group_rx_channel
				|| group == R.id.group_rx_source || group == R.id.group_ptt_mode
				|| group == R.id.group_lookup_display;
	}

	private void showSettingsCategory(String category) {
		if (menu == null) {
			setStatus("Settings are still loading. Try again.", true);
			return;
		}
		int[] ids = categoryActionIds(category);
		LinearLayout content = new LinearLayout(this);
		content.setOrientation(LinearLayout.VERTICAL);
		ArrayList<CompoundButton> categoryChecks = new ArrayList<>();
		ArrayList<MenuItem> categoryCheckItems = new ArrayList<>();
		int pad = (int)(14 * getResources().getDisplayMetrics().density);
		content.setPadding(pad, pad, pad, pad);
		ScrollView scroll = new ScrollView(this);
		String lastSection = "";
		for (int id : ids) {
			MenuItem item;
			try { item = menu.findItem(id); } catch (RuntimeException missing) { continue; }
			if (item == null) continue;
			String section = categorySectionTitle(category, id);
			if (!section.equals(lastSection)) {
				TextView heading = new TextView(this);
				heading.setText(section);
				heading.setTextColor(Color.rgb(255, 75, 75));
				heading.setTextSize(11);
				heading.setTypeface(null, android.graphics.Typeface.BOLD);
				heading.setLetterSpacing(0.06f);
				heading.setPadding(0, pad / 2, 0, pad / 4);
				content.addView(heading);
				lastSection = section;
			}
			LinearLayout row = new LinearLayout(this);
			row.setOrientation(LinearLayout.VERTICAL);
			row.setPadding(0, pad / 3, 0, pad / 3);
			String title = item.getTitle() == null ? "Setting" : item.getTitle().toString();
			if (item.isCheckable()) {
				CompoundButton control = isSingleChoiceMenuItem(item) ? new RadioButton(this) : new CheckBox(this);
				control.setText(title);
				control.setTextColor(Color.WHITE);
				control.setButtonTintList(new android.content.res.ColorStateList(
					new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}},
					new int[]{Color.rgb(255, 70, 70), Color.LTGRAY}));
				control.setChecked(item.isChecked());
				control.setEnabled(item.isEnabled());
				categoryChecks.add(control);
				categoryCheckItems.add(item);
				control.setOnClickListener(v -> {
					onOptionsItemSelected(item);
					for (int checkIndex = 0; checkIndex < categoryChecks.size(); checkIndex++)
						categoryChecks.get(checkIndex).setChecked(categoryCheckItems.get(checkIndex).isChecked());
				});
				row.addView(control);
			} else {
				Button action = new Button(this);
				action.setText(title);
				action.setAllCaps(false);
				action.setTextColor(Color.WHITE);
				action.setGravity(android.view.Gravity.CENTER);
				action.setTextSize(12);
				action.setMinWidth(0);
				action.setMinHeight(0);
				action.setPadding((int)(10 * getResources().getDisplayMetrics().density), 0,
					(int)(10 * getResources().getDisplayMetrics().density), 0);
				action.setMaxWidth((int)(240 * getResources().getDisplayMetrics().density));
				action.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(48,48,48)));
				action.setEnabled(item.isEnabled());
				action.setOnClickListener(v -> {
					dialogDismissForAction(v);
					onOptionsItemSelected(item);
				});
				row.addView(action, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
					(int)(42 * getResources().getDisplayMetrics().density)));
			}
			TextView description = new TextView(this);
			description.setText(settingDescription(id));
			description.setTextColor(Color.LTGRAY);
			description.setTextSize(12);
			description.setPadding((int)(34 * getResources().getDisplayMetrics().density), 0, pad / 2, pad / 3);
			row.addView(description);
			content.addView(row);
			View separator = new View(this);
			separator.setBackgroundColor(Color.rgb(75,75,75));
			content.addView(separator, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));
		}
		scroll.addView(content);
		int screenHeight = getResources().getDisplayMetrics().heightPixels;
		scroll.setFillViewport(false);
		scroll.setVerticalScrollBarEnabled(true);
		scroll.setLayoutParams(new ViewGroup.LayoutParams(
			ViewGroup.LayoutParams.MATCH_PARENT,
			(int)(screenHeight * 0.68f)));
		AlertDialog dialog = new AlertDialog.Builder(this)
			.setTitle(categoryTitle(category))
			.setView(scroll)
			.setPositiveButton(R.string.close, null)
			.create();
		categoryDialog = dialog;
		dialog.setOnShowListener(ignored -> {
			if (dialog.getWindow() != null) {
				int screenWidth = getResources().getDisplayMetrics().widthPixels;
				dialog.getWindow().setLayout(Math.min((int)(screenWidth * 0.88f),
					(int)(440 * getResources().getDisplayMetrics().density)),
					(int)(screenHeight * 0.78f));
			}
		});
		dialog.show();
	}

	private AlertDialog categoryDialog;
	private void dialogDismissForAction(View ignored) {
		if (categoryDialog != null && categoryDialog.isShowing()) categoryDialog.dismiss();
	}

	private String categoryTitle(String category) {
		if ("OPERATE".equals(category)) return "Operating Controls";
		if ("MESSAGES".equals(category)) return "Messaging";
		if ("RECEIVE".equals(category)) return "Receive & Recognition";
		if ("TRANSMIT".equals(category)) return "Transmit & CW ID";
		if ("REPEATER".equals(category)) return "Digital Parrot Mode";
		if ("AUDIO / PTT".equals(category)) return "Audio Routing & PTT";
		if ("STATION".equals(category)) return "Station & Contacts";
		if ("PREFERENCES".equals(category)) return "Notifications & Preferences";
		if ("HELP".equals(category)) return "Help & Information";
		return "Advanced & Diagnostics";
	}

	private java.io.File crashLogFile() { return new java.io.File(getFilesDir(), CRASH_LOG_FILENAME); }

	private void installCrashLogHandler() {
		synchronized (MainActivity.class) {
			if (crashHandlerInstalled) return;
			previousCrashHandler = Thread.getDefaultUncaughtExceptionHandler();
			Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
				try (java.io.FileOutputStream stream = new java.io.FileOutputStream(crashLogFile(), true);
						java.io.OutputStreamWriter writer = new java.io.OutputStreamWriter(stream, StandardCharsets.UTF_8)) {
					writer.write("\n===== RELAY CRASH " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(new Date()) + " =====\n");
					writer.write("Thread: " + thread.getName() + "\n");
					java.io.StringWriter trace = new java.io.StringWriter();
					error.printStackTrace(new java.io.PrintWriter(trace));
					writer.write(trace.toString());
					writer.flush();
					stream.getFD().sync();
				} catch (Throwable ignored) { }
				if (previousCrashHandler != null) previousCrashHandler.uncaughtException(thread, error);
			});
			crashHandlerInstalled = true;
		}
	}

	private String readCrashLog() {
		java.io.File file = crashLogFile();
		if (!file.isFile()) return "";
		try {
			try (java.io.FileInputStream input = new java.io.FileInputStream(file);
					java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream()) {
				byte[] buffer = new byte[4096];
				int count;
				while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
				return new String(output.toByteArray(), StandardCharsets.UTF_8);
			}
		} catch (IOException failure) { return "Unable to read the retained crash log: " + failure.getMessage(); }
	}

	private void showCrashLogs() {
		String log = readCrashLog();
		if (log.trim().isEmpty()) log = "No crash records have been saved.";
		TextView text = new TextView(this);
		text.setText(log);
		text.setTextColor(Color.WHITE);
		text.setTextSize(12);
		text.setTextIsSelectable(true);
		text.setPadding(18, 18, 18, 18);
		ScrollView scroll = new ScrollView(this);
		scroll.setMinimumHeight((int)(260 * getResources().getDisplayMetrics().density));
		scroll.addView(text);
		new AlertDialog.Builder(this, R.style.Theme_AlertDialog)
			.setTitle("Crash log history")
			.setView(scroll)
			.setPositiveButton("Copy all", (d, w) -> {
				String content = readCrashLog();
				if (!content.isEmpty()) {
					android.content.ClipboardManager clipboard = (android.content.ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
					clipboard.setPrimaryClip(android.content.ClipData.newPlainText("RELAY crash logs", content));
					setStatus("Crash logs copied to clipboard.", true);
				}
			})
			.setNeutralButton("Export TXT", (d, w) -> {
				String content = readCrashLog();
				if (!content.isEmpty()) saveTextDocument("RELAY-crash-logs.txt", content);
			})
			.setNegativeButton("Clear logs", (d, w) -> new AlertDialog.Builder(this, R.style.Theme_AlertDialog)
				.setTitle("Clear crash logs?")
				.setMessage("This permanently deletes all retained crash records.")
				.setPositiveButton(R.string.delete, (confirm, which) -> {
					if (crashLogFile().exists() && !crashLogFile().delete()) setStatus("Could not clear crash logs.", true);
					else setStatus("Crash logs cleared.", true);
				})
				.setNegativeButton(R.string.cancel, null).show())
			.show();
	}

	@Override
	public boolean onOptionsItemSelected(MenuItem item) {
		int id = item.getItemId();
		if (id == R.id.action_listening_toggle) {
			setListeningPaused(!listeningPaused);
			return true;
		}
		if (id == R.id.action_cw_decoder_toggle) {
			cwDecoderEnabled = !cwDecoderEnabled;
			getPreferences(Context.MODE_PRIVATE).edit().putBoolean("cwDecoderEnabled", cwDecoderEnabled).apply();
			item.setChecked(cwDecoderEnabled);
			cwDecoded.setVisibility(cwDecoderEnabled ? View.VISIBLE : View.GONE);
			if (!cwDecoderEnabled) { cwDecoder.reset(); lastCwDecodedText = ""; lastCwContactScanText = ""; cwDecoded.setText(""); }
			return true;
		}
		if (id == R.id.action_cw_decoder_pause) {
			cwDecoderPaused = !cwDecoderPaused;
			if (cwDecoder != null) cwDecoder.resetListeningState();
			getPreferences(Context.MODE_PRIVATE).edit().putBoolean("cwDecoderPaused", cwDecoderPaused).apply();
			item.setChecked(cwDecoderPaused);
			item.setTitle(cwDecoderPaused ? R.string.cw_decoder_resume : R.string.cw_decoder_pause);
			setStatus(getString(cwDecoderPaused ? R.string.cw_decoder_paused : R.string.cw_decoder_resumed), true);
			return true;
		}
		if (id == R.id.action_cw_decoder_clear) { cwDecoder.reset(); lastCwDecodedText = ""; lastCwContactScanText = ""; cwDecoded.setText(""); return true; }
		if (id == R.id.action_radio_transcription_toggle) {
			setRadioTranscriptionEnabled(!radioTranscriptionEnabled);
			return true;
		}
		if (id == R.id.action_radio_transcription_recent) { showRecentTranscriptions(); return true; }
		if (id == R.id.action_radio_transcription_auto_export) { setRadioTranscriptAutoExport(!radioTranscriptAutoExport); return true; }
		if (id == R.id.action_radio_transcription_export) { exportRadioTranscriptionHistory(); return true; }
		if (id == R.id.action_radio_transcription_clear) { confirmClearRadioTranscriptionHistory(); return true; }
		if (id == R.id.action_spoken_callsign_toggle) {
			if (spokenCallsignEnabled) setSpokenCallsignEnabled(false);
			else requestSpokenCallsignEnable();
			return true;
		}
		if (id == R.id.action_spoken_callsign_mode_select) { showSpokenCallsignModeDialog(); return true; }
		if (id == R.id.action_spoken_callsign_mode_ham) {
			setSpokenCallsignMode(CallsignRecognizer.Mode.HAM);
			return true;
		}
		if (id == R.id.action_spoken_callsign_mode_gmrs) {
			setSpokenCallsignMode(CallsignRecognizer.Mode.GMRS);
			return true;
		}
		if (id == R.id.action_spoken_callsign_mode_unknown) {
			setSpokenCallsignMode(CallsignRecognizer.Mode.UNKNOWN);
			return true;
		}
		if (id == R.id.action_cw_contacts_auto) {
			cwAutoRetainContacts = !cwAutoRetainContacts;
			// Start from the current decoder text when toggled so re-enabling does not
			// backfill stations heard while automatic retention was disabled.
			lastCwContactScanText = lastCwDecodedText;
			getPreferences(Context.MODE_PRIVATE).edit().putBoolean("cwAutoRetainContacts", cwAutoRetainContacts).apply();
			item.setChecked(cwAutoRetainContacts);
			setStatus(getString(cwAutoRetainContacts ? R.string.cw_contacts_auto_on : R.string.cw_contacts_auto_off), true);
			return true;
		}
		if (id == R.id.action_cw_contacts_show) { showCwContacts(); return true; }
		if (id == R.id.action_crash_logs) { showCrashLogs(); return true; }
		if (id == R.id.action_cw_contacts_clear) { confirmClearCwContacts(); return true; }
		if (id == R.id.action_callsign_lookup) { showCallsignLookup(); return true; }
		if (id == R.id.action_callsign_result_in_app || id == R.id.action_callsign_result_browser) {
			boolean inApp = id == R.id.action_callsign_result_in_app;
			getPreferences(Context.MODE_PRIVATE).edit().putBoolean("callsignLookupInApp", inApp).apply();
			if (menu != null) {
				menu.findItem(R.id.action_callsign_result_in_app).setChecked(inApp);
				menu.findItem(R.id.action_callsign_result_browser).setChecked(!inApp);
			}
			setStatus(getString(inApp ? R.string.callsign_result_in_app_selected : R.string.callsign_result_browser_selected), true);
			return true;
		}
		if (id == R.id.action_help) {
			showTextPage(getString(R.string.help), readHelpGuide());
			return true;
		}
		if (id == R.id.action_cw_id_settings) { showCwIdSettings(); return true; }
		if (id == R.id.action_cw_id_now) { sendManualCwId(); return true; }
		if (id == R.id.action_ping) {
			transmitMessage("");
			return true;
		}
		if (id == R.id.action_clear_session) { showClearSessionDialog(); return true; }
		if (id == R.id.action_delete_messages) {
			if (messages.getCount() > 0)
				deleteMessages();
			return true;
		}
		if (id == R.id.action_incoming_sound) {
			boolean enabled = !item.isChecked();
			getPreferences(Context.MODE_PRIVATE).edit().putBoolean("incomingSound", enabled).apply();
			item.setChecked(enabled);
			return true;
		}
		if (id == R.id.action_incoming_vibration) {
			boolean enabled = !item.isChecked();
			getPreferences(Context.MODE_PRIVATE).edit().putBoolean("incomingVibration", enabled).apply();
			item.setChecked(enabled);
			return true;
		}
		if (id == R.id.action_conversations) {
			showConversations();
			return true;
		}
		if (id == R.id.action_quick_messages) {
			showQuickMessages();
			return true;
		}
		if (id == R.id.action_export_messages) {
			exportMessages();
			return true;
		}
		if (id == R.id.action_enable_ultrasonic) {
			enableUltrasonic();
			return true;
		}
		if (id == R.id.action_compose) {
			composeMessage(null);
			return true;
		}
		if (id == R.id.action_set_output_rate_8000) {
			setOutputRate(8000);
			return true;
		}
		if (id == R.id.action_set_output_rate_16000) {
			setOutputRate(16000);
			return true;
		}
		if (id == R.id.action_set_output_rate_32000) {
			setOutputRate(32000);
			return true;
		}
		if (id == R.id.action_set_output_rate_44100) {
			setOutputRate(44100);
			return true;
		}
		if (id == R.id.action_set_output_rate_48000) {
			setOutputRate(48000);
			return true;
		}
		if (id == R.id.action_set_output_channel_default) {
			setOutputChannel(0);
			return true;
		}
		if (id == R.id.action_set_output_channel_first) {
			setOutputChannel(1);
			return true;
		}
		if (id == R.id.action_set_output_channel_second) {
			setOutputChannel(2);
			return true;
		}
		if (id == R.id.action_set_output_channel_analytic) {
			setOutputChannel(4);
			return true;
		}
		if (id == R.id.action_set_record_rate_8000) {
			setRecordRate(8000);
			return true;
		}
		if (id == R.id.action_set_record_rate_16000) {
			setRecordRate(16000);
			return true;
		}
		if (id == R.id.action_set_record_rate_32000) {
			setRecordRate(32000);
			return true;
		}
		if (id == R.id.action_set_record_rate_44100) {
			setRecordRate(44100);
			return true;
		}
		if (id == R.id.action_set_record_rate_48000) {
			setRecordRate(48000);
			return true;
		}
		if (id == R.id.action_set_record_channel_default) {
			setRecordChannel(0);
			return true;
		}
		if (id == R.id.action_set_record_channel_first) {
			setRecordChannel(1);
			return true;
		}
		if (id == R.id.action_set_record_channel_second) {
			setRecordChannel(2);
			return true;
		}
		if (id == R.id.action_set_record_channel_summation) {
			setRecordChannel(3);
			return true;
		}
		if (id == R.id.action_set_record_channel_analytic) {
			setRecordChannel(4);
			return true;
		}
		if (id == R.id.action_set_source_default) {
			setAudioSource(MediaRecorder.AudioSource.DEFAULT);
			return true;
		}
		if (id == R.id.action_set_source_microphone) {
			setAudioSource(MediaRecorder.AudioSource.MIC);
			return true;
		}
		if (id == R.id.action_set_source_camcorder) {
			setAudioSource(MediaRecorder.AudioSource.CAMCORDER);
			return true;
		}
		if (id == R.id.action_set_source_voice_recognition) {
			setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION);
			return true;
		}
		if (id == R.id.action_ptt_off) { setPttMode(PTT_MODE_OFF); return true; }
		if (id == R.id.action_ptt_usb_rts) { setPttMode(PTT_MODE_RTS); return true; }
		if (id == R.id.action_ptt_usb_dtr) { setPttMode(PTT_MODE_DTR); return true; }
		if (id == R.id.action_ptt_select_usb) { showUsbPttDevicePicker(); return true; }
		if (id == R.id.action_ptt_invert) { setPttPolarity(!pttActiveHigh); return true; }
		if (id == R.id.action_input_route_auto) { setInputAudioRoute(AudioRoutePolicy.SYSTEM_DEFAULT); return true; }
		if (id == R.id.action_input_route_wired) { setInputAudioRoute(AudioRoutePolicy.WIRED_HEADSET); return true; }
		if (id == R.id.action_input_route_usb) { setInputAudioRoute(AudioRoutePolicy.USB_AUDIO); return true; }
		if (id == R.id.action_input_route_builtin) { setInputAudioRoute(AudioRoutePolicy.PHONE_BUILT_IN); return true; }
		if (id == R.id.action_output_route_auto) { setOutputAudioRoute(AudioRoutePolicy.SYSTEM_DEFAULT); return true; }
		if (id == R.id.action_output_route_wired) { setOutputAudioRoute(AudioRoutePolicy.WIRED_HEADSET); return true; }
		if (id == R.id.action_output_route_usb) { setOutputAudioRoute(AudioRoutePolicy.USB_AUDIO); return true; }
		if (id == R.id.action_output_route_builtin) { setOutputAudioRoute(AudioRoutePolicy.PHONE_BUILT_IN); return true; }
		if (id == R.id.action_set_source_unprocessed) {
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
				setAudioSource(MediaRecorder.AudioSource.UNPROCESSED);
				return true;
			}
			return false;
		}
		if (id == R.id.action_show_spectrum) {
			spectrumAnalyzer();
			return true;
		}
		if (id == R.id.action_edit_call_sign) {
			editCallSign();
			return true;
		}
		if (id == R.id.action_set_carrier_frequency) {
			setCarrierFrequency();
			return true;
		}
		if (id == R.id.action_disable_noise) {
			setNoiseSymbols(0);
			return true;
		}
		if (id == R.id.action_set_noise_quarter_second) {
			setNoiseSymbols(1);
			return true;
		}
		if (id == R.id.action_set_noise_half_second) {
			setNoiseSymbols(3);
			return true;
		}
		if (id == R.id.action_set_noise_one_second) {
			setNoiseSymbols(6);
			return true;
		}
		if (id == R.id.action_set_noise_two_seconds) {
			setNoiseSymbols(11);
			return true;
		}
		if (id == R.id.action_set_noise_four_seconds) {
			setNoiseSymbols(22);
			return true;
		}
		if (id == R.id.action_repeater_blocked_callsigns) {
			editRepeaterFilters();
			return true;
		}
		if (id == R.id.action_set_repeater_no_delay) {
			setRepeaterDelay(0);
			return true;
		}
		if (id == R.id.action_set_repeater_delay_one_second) {
			setRepeaterDelay(1);
			return true;
		}
		if (id == R.id.action_set_repeater_delay_two_seconds) {
			setRepeaterDelay(2);
			return true;
		}
		if (id == R.id.action_set_repeater_delay_four_seconds) {
			setRepeaterDelay(4);
			return true;
		}
		if (id == R.id.action_set_repeater_delay_eight_seconds) {
			setRepeaterDelay(8);
			return true;
		}
		if (id == R.id.action_set_repeater_allow_bouncing) {
			setRepeaterDebounce(0);
			return true;
		}
		if (id == R.id.action_set_repeater_debounce_quarter_minute) {
			setRepeaterDebounce(15);
			return true;
		}
		if (id == R.id.action_set_repeater_debounce_half_minute) {
			setRepeaterDebounce(30);
			return true;
		}
		if (id == R.id.action_set_repeater_debounce_one_minute) {
			setRepeaterDebounce(60);
			return true;
		}
		if (id == R.id.action_set_repeater_debounce_two_minutes) {
			setRepeaterDebounce(120);
			return true;
		}
		if (id == R.id.action_enable_fancy_header) {
			setFancyHeader(true);
			return true;
		}
		if (id == R.id.action_disable_fancy_header) {
			setFancyHeader(false);
			return true;
		}
		if (id == R.id.action_enable_repeater_mode) {
			setRepeaterMode(true);
			return true;
		}
		if (id == R.id.action_disable_repeater_mode) {
			setRepeaterMode(false);
			return true;
		}
		if (id == R.id.action_force_quit) {
			forcedQuit();
			return true;
		}
		if (id == R.id.action_privacy_policy) {
			showTextPage(getString(R.string.privacy_policy), getString(R.string.privacy_policy_text));
			return true;
		}
		if (id == R.id.action_about) {
			showTextPage(getString(R.string.about), getString(R.string.about_text, BuildConfig.VERSION_NAME));
			return true;
		}
		return super.onOptionsItemSelected(item);
	}



	private void showCallsignLookup() {
		EditText callsignInput = new EditText(this);
		callsignInput.setSingleLine(true);
		callsignInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
		callsignInput.setHint(R.string.callsign_lookup_hint);
		int padding = (int) (20 * getResources().getDisplayMetrics().density);
		callsignInput.setPadding(padding, padding, padding, padding);
		AlertDialog dialog = new AlertDialog.Builder(this, R.style.Theme_AlertDialog)
			.setTitle(R.string.callsign_lookup)
			.setMessage(R.string.callsign_lookup_description)
			.setView(callsignInput)
			.setPositiveButton(R.string.callsign_lookup_search, null)
			.setNeutralButton(R.string.callsign_lookup_fcc, null)
			.setNegativeButton(R.string.cancel, null)
			.create();
		dialog.setOnShowListener(ignored -> {
			dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
				String callsign = callsignInput.getText().toString().trim().toUpperCase(Locale.US);
				if (callsign.isEmpty()) {
					callsignInput.setError(getString(R.string.callsign_lookup_required));
					return;
				}
				if (!callsign.matches("[A-Z0-9]{3,10}")) {
					callsignInput.setError(getString(R.string.callsign_lookup_invalid));
					return;
				}
				dialog.dismiss();
				lookupCallsign(callsign);
			});
			dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(view -> {
				try {
					startActivity(new Intent(Intent.ACTION_VIEW,
						Uri.parse("https://wireless2.fcc.gov/UlsApp/UlsSearch/searchLicense.jsp")));
					dialog.dismiss();
				} catch (android.content.ActivityNotFoundException e) {
					callsignInput.setError(getString(R.string.callsign_lookup_no_browser));
				}
			});
		});
		dialog.show();
	}

	private void lookupCallsign(String callsign) {
		ProgressDialog progress = new ProgressDialog(this);
		progress.setMessage(getString(R.string.callsign_lookup_loading));
		progress.setCancelable(false);
		progress.show();
		callsignLookupExecutor.execute(() -> {
			OpenCallbookLookup.Result result = null;
			String error = null;
			try {
				result = OpenCallbookLookup.lookup(callsign);
			} catch (Exception e) {
				error = e.getMessage();
				if (error == null || error.trim().isEmpty()) {
					error = getString(R.string.callsign_lookup_unavailable);
				}
			}
			final OpenCallbookLookup.Result lookupResult = result;
			final String lookupError = error;
			handler.post(() -> {
				if (isFinishing() || isDestroyed()) return;
				if (progress.isShowing()) progress.dismiss();
				if (lookupResult == null) {
					new AlertDialog.Builder(this, R.style.Theme_AlertDialog)
						.setTitle(R.string.callsign_lookup)
						.setMessage(lookupError)
						.setPositiveButton(R.string.callsign_lookup_ok, null)
						.show();
					return;
				}
				boolean showInApp = getPreferences(Context.MODE_PRIVATE).getBoolean("callsignLookupInApp", true);
				if (!showInApp) {
					openCallsignRecordInBrowser(lookupResult);
				} else {
					showCallsignIdCard(lookupResult);
				}
			});
		});
	}

	private void exportMessages() {
		if (messages.getCount() == 0) {
			setStatus(getString(R.string.no_messages_to_export), true);
			return;
		}
		StringBuilder log = new StringBuilder("RELAY message log\n");
		for (int i = messages.getCount() - 1; i >= 0; --i)
			log.append(messages.getItem(i)).append("\n\n");
		saveTextDocument("RELAY-message-log.txt", log.toString());
	}

	private void saveTextDocument(String filename, String content) {
		pendingExportText = content;
		exportDocumentLauncher.launch(filename);
	}

	private void deleteMessages() {
		AlertDialog.Builder builder = new AlertDialog.Builder(this, R.style.Theme_AlertDialog);
		builder.setTitle(R.string.delete_messages)
			.setMessage(R.string.delete_messages_prompt)
			.setPositiveButton(R.string.delete, (dialog, which) -> {
				messages.clear();
				SharedPreferences pref = getPreferences(Context.MODE_PRIVATE);
				SharedPreferences.Editor editor = pref.edit();
				for (int i = 0; i < MESSAGE_HISTORY_LIMIT; ++i)
					editor.remove("m" + i);
				editor.apply();
			})
			.setNegativeButton(R.string.cancel, null)
			.show();
	}

	private void showClearSessionDialog() {
		String[] labels = {
				getString(R.string.clear_session_messages),
				getString(R.string.clear_session_transcriptions),
				getString(R.string.clear_session_cw_display),
				getString(R.string.clear_session_callsigns)
		};
		boolean[] selected = {true, true, false, false};
		new AlertDialog.Builder(this, R.style.Theme_AlertDialog)
			.setTitle(R.string.clear_session)
			.setMultiChoiceItems(labels, selected, (dialog, which, checked) -> selected[which] = checked)
			.setNegativeButton(R.string.cancel, null)
			.setPositiveButton(R.string.delete, (dialog, which) -> {
				if (selected[0]) {
					if (modemTxBusy || cwAudioTrack != null) {
						setStatus(getString(R.string.clear_session_wait_for_tx), true);
						return;
					}
					messages.clear();
					pendingRetries.clear();
					pendingControlPackets = new RelayControlPacketQueue();
					deliveryTracker = new RelayDeliveryTracker();
					if (deliveryRetryTimer != null) handler.removeCallbacks(deliveryRetryTimer);
					deliveryRetryTimer = null;
					deliveryRetryScheduledAtUptime = 0L;
					SharedPreferences.Editor edit = getPreferences(Context.MODE_PRIVATE).edit()
							.remove("pendingDeliveries").remove("pendingControlPackets");
					for (int i = 0; i < MESSAGE_HISTORY_LIMIT; i++) edit.remove("m" + i);
					edit.apply();
				}
				if (selected[1]) {
					radioTranscriptHistory.clear(); radioTranscriptBuffer.setLength(0);
					getPreferences(Context.MODE_PRIVATE).edit().remove("radioTranscriptHistory").apply();
					deleteAutomaticTranscriptionExport();
					if (radioTranscriptionText != null) radioTranscriptionText.setText(R.string.radio_transcription_waiting);
					if (menu != null) {
						menu.findItem(R.id.action_radio_transcription_recent).setEnabled(false);
						menu.findItem(R.id.action_radio_transcription_export).setEnabled(false);
						menu.findItem(R.id.action_radio_transcription_clear).setEnabled(false);
					}
				}
				if (selected[2] && cwDecoder != null) {
					cwDecoder.reset(); lastCwDecodedText = ""; lastCwContactScanText = "";
					if (cwDecoded != null) cwDecoded.setText("");
				}
				if (selected[3]) {
					cwContacts = new CwContactBook("");
					getPreferences(Context.MODE_PRIVATE).edit().remove("cwContacts").apply();
				}
				setStatus(getString(R.string.clear_session_complete), true);
			})
			.show();
	}

	private void forcedQuit() {
		AlertDialog.Builder builder = new AlertDialog.Builder(this, R.style.Theme_AlertDialog);
		builder.setTitle(R.string.force_quit)
			.setMessage(R.string.force_quit_prompt)
			.setPositiveButton(R.string.quit, (dialog, which) -> {
				storeSettings();
				System.exit(0);
			})
			.setNegativeButton(R.string.cancel, null)
			.show();
	}

	private void enableUltrasonic() {
		AlertDialog.Builder builder = new AlertDialog.Builder(this, R.style.Theme_AlertDialog);
		builder.setTitle(R.string.enable_ultrasonic)
			.setMessage(R.string.enable_ultrasonic_prompt)
			.setPositiveButton(R.string.enable, (dialogInterface, i) -> ultrasonicDecoder(ultrasonicEnabled = true))
			.setNegativeButton(R.string.disable, (dialogInterface, i) -> ultrasonicDecoder(ultrasonicEnabled = false))
			.show();
	}

	private void spectrumAnalyzer() {
		View view = getLayoutInflater().inflate(R.layout.spectrum_analyzer, null);
		spectrogramView = view.findViewById(R.id.spectrogram);
		spectrumView = view.findViewById(R.id.spectrum);
		spectrumBitmap = Bitmap.createBitmap(spectrumWidth, spectrumHeight, Bitmap.Config.ARGB_8888);
		spectrogramBitmap = Bitmap.createBitmap(spectrogramWidth, spectrogramHeight, Bitmap.Config.ARGB_8888);
		spectrumView.setImageBitmap(spectrumBitmap);
		spectrogramView.setImageBitmap(spectrogramBitmap);
		spectrumPixels = new int[spectrumWidth * spectrumHeight];
		spectrogramPixels = new int[spectrogramWidth * spectrogramHeight];
		spectrumTint = ContextCompat.getColor(this, R.color.tint);
		AlertDialog.Builder builder = new AlertDialog.Builder(this, R.style.Theme_AlertDialog);
		builder.setTitle(R.string.spectrum_analyzer);
		builder.setView(view);
		builder.setNeutralButton(R.string.close, (dialogInterface, i) -> showSpectrum = false);
		builder.setOnCancelListener(dialogInterface -> showSpectrum = false);
		builder.show();
		showSpectrum = true;
	}




	private boolean incomingSoundEnabled() {
		return getPreferences(Context.MODE_PRIVATE).getBoolean("incomingSound", true);
	}

	private boolean incomingVibrationEnabled() {
		return getPreferences(Context.MODE_PRIVATE).getBoolean("incomingVibration", true);
	}

	private void createNotificationChannels() {
		if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O)
			return;
		NotificationManager manager = getSystemService(NotificationManager.class);
		Uri sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
		for (int mode = 0; mode < 4; ++mode) {
			boolean withSound = (mode & 1) != 0;
			boolean withVibration = (mode & 2) != 0;
			NotificationChannel channel = new NotificationChannel(notificationChannelId(withSound, withVibration),
				getString(R.string.incoming_notification_channel), NotificationManager.IMPORTANCE_DEFAULT);
			channel.setSound(withSound ? sound : null, null);
			channel.enableVibration(withVibration);
			if (withVibration)
				channel.setVibrationPattern(new long[]{0, 250, 150, 250});
			manager.createNotificationChannel(channel);
		}
	}

	private String notificationChannelId(boolean sound, boolean vibration) {
		return "incoming_" + (sound ? "sound" : "silent") + "_" + (vibration ? "vibrate" : "still");
	}

	private void notifyIncomingMessage(String sender, String message) {
		if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
			return;
		boolean sound = incomingSoundEnabled();
		boolean vibration = incomingVibrationEnabled();
		Intent intent = new Intent(this, MainActivity.class);
		intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
		PendingIntent pending = PendingIntent.getActivity(this, 0, intent,
			PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));
		NotificationCompat.Builder builder = new NotificationCompat.Builder(this,
			Build.VERSION.SDK_INT >= 26 ? notificationChannelId(sound, vibration) : "incoming")
			.setSmallIcon(R.drawable.ic_baseline_notifications_none_24)
			.setContentTitle(getString(R.string.incoming_message_from, sender))
			.setContentText(message)
			.setStyle(new NotificationCompat.BigTextStyle().bigText(message))
			.setContentIntent(pending)
			.setAutoCancel(true)
			.setPriority(NotificationCompat.PRIORITY_DEFAULT);
		if (Build.VERSION.SDK_INT < 26) {
			if (sound)
				builder.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION));
			if (vibration)
				builder.setVibrate(new long[]{0, 250, 150, 250});
		}
		NotificationManagerCompat.from(this).notify((int)(System.currentTimeMillis() & 0x7fffffff), builder.build());
	}

	private void updateNotificationMenu() {
		menu.findItem(R.id.action_incoming_sound).setChecked(incomingSoundEnabled());
		menu.findItem(R.id.action_incoming_vibration).setChecked(incomingVibrationEnabled());
	}

	private String callFromLog(String entry) {
		return RelayConversationKey.fromLog(entry,
				getString(R.string.transmitted_to, ""),
				getString(R.string.delivery_waiting, ""));
	}

	private String replyDestinationFromLog(String entry) {
		String peer = callFromLog(entry);
		if (peer.isEmpty() || callSign == null || peer.equalsIgnoreCase(callSign.trim())) return null;
		return peer;
	}

	private void showConversations() {
		java.util.LinkedHashMap<String, ArrayList<String>> threads = new java.util.LinkedHashMap<>();
		for (int i = 0; i < messages.getCount(); ++i) {
			String entry = messages.getItem(i);
			String call = callFromLog(entry);
			if (call.isEmpty())
				continue;
			if (!threads.containsKey(call))
				threads.put(call, new ArrayList<>());
			threads.get(call).add(entry);
		}
		if (threads.isEmpty()) {
			new AlertDialog.Builder(this, R.style.Theme_AlertDialog)
				.setTitle(R.string.conversations)
				.setMessage(R.string.no_conversations)
				.setPositiveButton(R.string.close, null).show();
			return;
		}
		String[] calls = threads.keySet().toArray(new String[0]);
		String[] labels = new String[calls.length];
		for (int i = 0; i < calls.length; ++i)
			labels[i] = calls[i] + " (" + threads.get(calls[i]).size() + ")";
		new AlertDialog.Builder(this, R.style.Theme_AlertDialog)
			.setTitle(R.string.conversations)
			.setItems(labels, (dialog, which) -> showConversation(calls[which], threads.get(calls[which])))
			.setNegativeButton(R.string.close, null).show();
	}

	private void showConversation(String call, ArrayList<String> entries) {
		ArrayList<String> chronological = new ArrayList<>(entries);
		java.util.Collections.reverse(chronological);
		ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, chronological);
		new AlertDialog.Builder(this, R.style.Theme_AlertDialog)
			.setTitle(call)
			.setAdapter(adapter, (dialog, which) -> {
				String entry = chronological.get(which);
				String[] parts = entry.split("\\n", 2);
				String directPrefix = getString(R.string.transmitted_to, "");
				if (parts.length == 2 && (parts[0].contains(getString(R.string.received))
						|| parts[0].contains(getString(R.string.transmitted)) || parts[0].contains(directPrefix)))
					composeMessage(parts[1], replyDestinationFromLog(entry));
			})
			.setPositiveButton(R.string.export_messages, (dialog, which) -> exportConversation(call, chronological))
			.setNegativeButton(R.string.close, null).show();
	}

	private void exportConversation(String call, ArrayList<String> chronological) {
		StringBuilder log = new StringBuilder("RELAY conversation - ").append(call).append("\n\n");
		for (String entry : chronological)
			log.append(entry).append("\n\n");
		String safeCall = call.replaceAll("[^A-Za-z0-9_-]", "_");
		saveTextDocument("RELAY-" + safeCall + ".txt", log.toString());
	}

	private String[] getQuickMessages() {
		String saved = getPreferences(Context.MODE_PRIVATE).getString("quickMessages", "");
		if (saved.trim().isEmpty())
			return new String[0];
		return saved.split("\n");
	}

	private void showQuickMessages() {
		String[] choices = getQuickMessages();
		if (choices.length == 0) {
			new AlertDialog.Builder(this, R.style.Theme_AlertDialog)
				.setTitle(R.string.quick_messages).setMessage(R.string.quick_messages_empty)
				.setPositiveButton(R.string.edit, (d, w) -> editQuickMessages())
				.setNegativeButton(R.string.close, null).show();
			return;
		}
		final int[] selected = {-1};
		new AlertDialog.Builder(this, R.style.Theme_AlertDialog)
			.setTitle(R.string.quick_messages)
			.setSingleChoiceItems(choices, -1, (dialog, which) -> selected[0] = which)
			.setPositiveButton(R.string.use_quick_message, (dialog, which) -> {
				if (selected[0] >= 0 && selected[0] < choices.length) composeMessage(choices[selected[0]]);
			})
			.setNeutralButton(R.string.edit, (dialog, which) -> editQuickMessages())
			.setNegativeButton(R.string.close, null).show();
	}

	private void styleRedCursor(EditText edit) {
		if (Build.VERSION.SDK_INT >= 29) edit.setTextCursorDrawable(R.drawable.relay_text_cursor);
	}

	private void addQuickMessageEditorRow(LinearLayout rows, ArrayList<EditText> fields, String value) {
		LinearLayout row = new LinearLayout(this);
		row.setOrientation(LinearLayout.HORIZONTAL);
		EditText phrase = new EditText(this);
		phrase.setSingleLine(true);
		phrase.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
		phrase.setHint(R.string.quick_message_hint_single);
		phrase.setText(value);
		phrase.setFocusable(true);
		phrase.setFocusableInTouchMode(true);
		phrase.setOnClickListener(v -> {
			phrase.requestFocus();
			phrase.post(() -> {
				android.view.inputmethod.InputMethodManager imm =
					(android.view.inputmethod.InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
				if (imm != null) imm.showSoftInput(phrase, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
			});
		});
		phrase.setOnFocusChangeListener((v, hasFocus) -> {
			if (hasFocus) phrase.post(() -> {
				android.view.inputmethod.InputMethodManager imm =
					(android.view.inputmethod.InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
				if (imm != null) imm.showSoftInput(phrase, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
			});
		});
		styleRedCursor(phrase);
		row.addView(phrase, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
		Button remove = new Button(this);
		remove.setText(R.string.remove);
		remove.setOnClickListener(v -> { fields.remove(phrase); rows.removeView(row); });
		row.addView(remove, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
		rows.addView(row);
		fields.add(phrase);
	}

	private void editQuickMessages() {
		LinearLayout panel = new LinearLayout(this);
		panel.setOrientation(LinearLayout.VERTICAL);
		int pad = (int) (16 * getResources().getDisplayMetrics().density);
		panel.setPadding(pad, pad, pad, 0);
		LinearLayout rows = new LinearLayout(this);
		rows.setOrientation(LinearLayout.VERTICAL);
		ArrayList<EditText> fields = new ArrayList<>();
		for (String phrase : getQuickMessages()) addQuickMessageEditorRow(rows, fields, phrase);
		ScrollView scroll = new ScrollView(this);
		scroll.addView(rows);
		scroll.setMinimumHeight((int) (220 * getResources().getDisplayMetrics().density));
		panel.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (320 * getResources().getDisplayMetrics().density)));
		Button add = new Button(this);
		add.setText(R.string.add_quick_message);
		add.setOnClickListener(v -> {
			addQuickMessageEditorRow(rows, fields, "");
			scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
		});
		panel.addView(add);
		AlertDialog dialog = new AlertDialog.Builder(this, R.style.Theme_AlertDialog)
			.setTitle(R.string.edit_quick_messages).setView(panel)
			.setNegativeButton(R.string.cancel, null).setPositiveButton(R.string.save, null).create();
		dialog.setOnShowListener(ignored -> {
			// AlertDialog windows can inherit flags that prevent the IME from attaching
			// to dynamically-created EditTexts. Explicitly make this window IME-focusable.
			if (dialog.getWindow() != null) {
				dialog.getWindow().clearFlags(
					android.view.WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM
						| android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
				dialog.getWindow().setSoftInputMode(
					android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
						| android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
			}
			dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
			StringBuilder saved = new StringBuilder();
			for (EditText field : fields) {
				String phrase = field.getText().toString().trim();
				if (phrase.isEmpty()) continue;
				if (phrase.getBytes(StandardCharsets.UTF_8).length > 170) {
					field.setError(getString(R.string.quick_message_too_long)); return;
				}
				if (saved.length() > 0) saved.append('\n');
				saved.append(phrase.replace('\n', ' '));
			}
			getPreferences(Context.MODE_PRIVATE).edit().putString("quickMessages", saved.toString()).apply();
			dialog.dismiss();
			});
		});
		dialog.show();
	}

	private void insertGpsLocation(EditText edit) {
		if (edit == null || edit != activeComposerEdit)
			return;
		pendingLocationComposer = edit;
		if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
				ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
			ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, locationPermissionID);
			return;
		}
		pendingLocationComposer = null;
		getCurrentLocationForComposer(edit);
	}

	private void getCurrentLocationForComposer(EditText edit) {
		if (edit == null || edit != activeComposerEdit)
			return;
		LocationManager manager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
		boolean locationEnabled = false;
		try {
			locationEnabled = manager.isProviderEnabled(LocationManager.GPS_PROVIDER)
					|| manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
		} catch (RuntimeException ignored) { }
		if (!locationEnabled) {
			new AlertDialog.Builder(this, R.style.Theme_AlertDialog)
				.setTitle(R.string.location_services_disabled)
				.setMessage(R.string.location_services_enable_prompt)
				.setPositiveButton(R.string.open_location_settings, (dialog, which) -> {
					try { startActivity(new Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)); }
					catch (android.content.ActivityNotFoundException unavailable) {
						setStatus(getString(R.string.location_unavailable), true);
					}
				})
				.setNegativeButton(R.string.cancel, (dialog, which) -> pendingLocationComposer = null)
				.show();
			return;
		}
		// A second tap supersedes any outstanding fix even when a fresh cached
		// location is available; otherwise the first listener could append later.
		stopLocationRequest(manager);
		Location best = null;
		long now = System.currentTimeMillis();
		try {
			boolean finePermission = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
			for (String provider : manager.getProviders(true)) {
				if (!finePermission && !LocationManager.NETWORK_PROVIDER.equals(provider) && !LocationManager.PASSIVE_PROVIDER.equals(provider))
					continue;
				Location candidate = manager.getLastKnownLocation(provider);
				if (candidate == null || !candidate.hasAccuracy()
						|| !LocationFixPolicy.isUsable(candidate.getTime(), candidate.getAccuracy(), now))
					continue;
				if (best == null || LocationFixPolicy.isBetter(candidate.getAccuracy(), candidate.getTime(),
						best.getAccuracy(), best.getTime()))
					best = candidate;
			}
		} catch (SecurityException e) {
			setStatus(getString(R.string.location_permission_denied), true);
			return;
		}
		if (best != null) {
			appendLocationToComposer(edit, best);
			return;
		}
		if (locationListener != null)
			manager.removeUpdates(locationListener);
		if (locationTimeout != null)
			handler.removeCallbacks(locationTimeout);
		final Location[] bestLiveFix = new Location[1];
		locationListener = new LocationListener() {
			@Override public void onLocationChanged(@NonNull Location location) {
				// Ignore queued callbacks from superseded requests or composers.
				if (locationListener != this || activeComposerEdit != edit)
					return;
				long fixNow = System.currentTimeMillis();
				if (!location.hasAccuracy()
						|| !LocationFixPolicy.isUsable(location.getTime(), location.getAccuracy(), fixNow))
					return;
				Location previous = bestLiveFix[0];
				if (previous == null || LocationFixPolicy.isBetter(location.getAccuracy(), location.getTime(),
						previous.getAccuracy(), previous.getTime()))
					bestLiveFix[0] = new Location(location);
				// A sufficiently accurate fix can be used immediately; otherwise
				// keep listening for a better one until the request timeout.
				if (location.getAccuracy() <= 30.0f) {
					Location selected = bestLiveFix[0];
					stopLocationRequest(manager);
					appendLocationToComposer(edit, selected);
				}
			}
		};
		try {
			boolean requested = false;
			boolean finePermission = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
			for (String provider : manager.getProviders(true)) {
				if (!finePermission && !LocationManager.NETWORK_PROVIDER.equals(provider) && !LocationManager.PASSIVE_PROVIDER.equals(provider))
					continue;
				manager.requestLocationUpdates(provider, 0L, 0.0f, locationListener, Looper.getMainLooper());
				requested = true;
			}
			if (!requested) {
				setStatus(getString(R.string.location_unavailable), true);
				stopLocationRequest(manager);
				return;
			}
			locationTimeout = new Runnable() {
				@Override public void run() {
					// Ignore a timeout already queued for a superseded GPS request.
					if (locationTimeout != this || locationListener == null)
						return;
					Location selected = bestLiveFix[0];
					stopLocationRequest(manager);
					if (selected != null)
						appendLocationToComposer(edit, selected);
					else
						setStatus(getString(R.string.location_unavailable), true);
				}
			};
			handler.postDelayed(locationTimeout, 15000L);
		} catch (SecurityException e) {
			setStatus(getString(R.string.location_permission_denied), true);
			stopLocationRequest(manager);
		}
	}

	private void stopLocationRequest(LocationManager manager) {
		if (locationListener != null) {
			try { manager.removeUpdates(locationListener); } catch (SecurityException ignored) { }
			locationListener = null;
		}
		if (locationTimeout != null) {
			handler.removeCallbacks(locationTimeout);
			locationTimeout = null;
		}
	}

	private void appendLocationToComposer(EditText edit, Location location) {
		if (edit == null || edit != activeComposerEdit)
			return;
		String coordinates = String.format(Locale.US, "GPS: %.6f, %.6f (±%.0f m)",
				location.getLatitude(), location.getLongitude(), location.getAccuracy());
		String current = edit.getText().toString();
		String updated = current.isEmpty() ? coordinates : current + (current.endsWith("\n") ? "" : "\n") + coordinates;
		edit.setText(updated);
		edit.setSelection(edit.getText().length());
	}

	private void composeMessage(String temp) {
		composeMessage(temp, null);
	}

	private void composeMessage(String temp, String initialDestination) {
		View view = getLayoutInflater().inflate(R.layout.compose_message, null);
		EditText edit = view.findViewById(R.id.message);
		EditText destination = view.findViewById(R.id.destination);
		CheckBox requestAck = view.findViewById(R.id.request_ack);
		activeComposerEdit = edit;
		styleRedCursor(edit);
		styleRedCursor(destination);
		Button gps = view.findViewById(R.id.insert_gps);
		gps.setOnClickListener(v -> insertGpsLocation(edit));
		AlertDialog.Builder builder = new AlertDialog.Builder(this, R.style.Theme_AlertDialog);
		builder.setTitle(R.string.compose_message);
		builder.setView(view);
		builder.setNeutralButton(R.string.draft, (dialogInterface, i) -> draftText = edit.getText().toString());
		builder.setNegativeButton(R.string.discard, (dialogInterface, i) -> {
			if (temp == null) draftText = "";
		});
		builder.setPositiveButton(R.string.transmit, null);
		builder.setOnCancelListener(dialogInterface -> {
			String text = edit.getText().toString();
			if (temp == null || !temp.equals(text)) draftText = text;
		});
		AlertDialog dialog = builder.show();
		requestAck.setChecked(true);
		requestAck.setEnabled(false);
		dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
			String text = edit.getText().toString();
			String target = destination.getText().toString().trim().toUpperCase(Locale.US);
			if (!target.isEmpty()) {
				if (!CallsignPolicy.isValid(target, callSignOpenMode)) {
					destination.setError(getString(callSignOpenMode ? R.string.callsign_policy_invalid_open : R.string.callsign_policy_invalid_fcc));
					return;
				}
				if (text.getBytes(StandardCharsets.UTF_8).length > RelayPacketCodec.MAX_MESSAGE_BYTES) {
					edit.setError(getString(R.string.direct_message_too_long));
					return;
				}
			}
			if (temp == null) draftText = "";
			if (target.isEmpty()) transmitMessage(text);
			else transmitDirectMessage(target, text, requestAck.isChecked());
			dialog.dismiss();
		});
		dialog.setOnDismissListener(d -> {
			if (activeComposerEdit == edit) {
				activeComposerEdit = null;
				if (pendingLocationComposer == edit) pendingLocationComposer = null;
				LocationManager manager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
				stopLocationRequest(manager);
			}
		});
		TextView left = view.findViewById(R.id.capacity);
		Runnable refreshCapacity = () -> {
			int bytes = edit.getText().toString().getBytes(StandardCharsets.UTF_8).length;
			boolean direct = !destination.getText().toString().trim().isEmpty();
			Button transmit = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
			requestAck.setEnabled(direct);
			if (direct) {
				int remaining = RelayPacketCodec.MAX_MESSAGE_BYTES - bytes;
				left.setText(getString(R.string.direct_bytes_left, Math.max(0, remaining)));
				left.setTextColor(bytes <= RelayPacketCodec.MAX_MESSAGE_BYTES
						? ContextCompat.getColor(this, R.color.tint) : Color.RED);
				transmit.setEnabled(bytes > 0 && bytes <= RelayPacketCodec.MAX_MESSAGE_BYTES);
			} else if (bytes <= 85) {
				int num = 85 - bytes;
				left.setText(getResources().getQuantityString(R.plurals.strong_bytes_left, num, num));
				left.setTextColor(ContextCompat.getColor(this, R.color.tint));
				transmit.setEnabled(bytes > 0);
			} else if (bytes <= 128) {
				int num = 128 - bytes;
				left.setText(getResources().getQuantityString(R.plurals.medium_bytes_left, num, num));
				left.setTextColor(ContextCompat.getColor(this, R.color.tint));
				transmit.setEnabled(true);
			} else if (bytes <= 170) {
				int num = 170 - bytes;
				left.setText(getResources().getQuantityString(R.plurals.normal_bytes_left, num, num));
				left.setTextColor(ContextCompat.getColor(this, R.color.tint));
				transmit.setEnabled(true);
			} else {
				int num = bytes - 170;
				left.setText(getResources().getQuantityString(R.plurals.over_capacity, num, num));
				left.setTextColor(Color.RED);
				transmit.setEnabled(false);
			}
		};
		edit.addTextChangedListener(new TextWatcher() {
			@Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
			@Override public void onTextChanged(CharSequence s, int start, int before, int count) { refreshCapacity.run(); }
			@Override public void afterTextChanged(Editable editable) { }
		});
		destination.addTextChangedListener(new TextWatcher() {
			@Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
			@Override public void onTextChanged(CharSequence s, int start, int before, int count) { refreshCapacity.run(); }
			@Override public void afterTextChanged(Editable editable) { }
		});
		String replyTo = initialDestination;
		if (replyTo != null && callSign != null && replyTo.equalsIgnoreCase(callSign.trim())) replyTo = null;
		destination.setText(replyTo == null ? "" : replyTo);
		edit.setText(temp == null ? draftText : temp);
		refreshCapacity.run();
	}

	private void transmitDirectMessage(String destination, String message, boolean requestAck) {
		String target = destination == null ? "" : destination.trim().toUpperCase(Locale.US);
		if (!CallsignPolicy.isValid(target, callSignOpenMode)) {
			setStatus(getString(callSignOpenMode ? R.string.callsign_policy_invalid_open : R.string.callsign_policy_invalid_fcc), true);
			return;
		}
		try {
			String id = RelayMessageId.generate();
			byte[] packet = RelayPacketCodec.encodeData(target, id, requestAck, message);
			startModemTransmission(packet, message, target, id, requestAck, false, null);
		} catch (IllegalArgumentException invalid) {
			setStatus(getString(R.string.direct_message_invalid), true);
		}
	}

	private void transmitMessage(String message) {
		byte[] mesg = Arrays.copyOf(message.getBytes(StandardCharsets.UTF_8), payload.length);
		startModemTransmission(mesg, message, null, null, false, false, null);
	}

	private boolean startModemTransmission(byte[] modemPayload, String message, String destination,
			String messageId, boolean requestAck, boolean control, String retryMessageId) {
		if (cwAudioTrack != null) {
			if (!control && message != null && !message.isEmpty()) draftText = message;
			setStatus(getString(R.string.cw_id_busy), true);
			return false;
		}
		if (modemTxBusy || decoderBusy) {
			if (!control && message != null && !message.isEmpty()) draftText = message;
			setStatus(getString(R.string.radio_busy), true);
			return false;
		}
		if (!transmissionRoutesReady()) {
			if (!control && message != null && !message.isEmpty()) draftText = message;
			setStatus(getString(!audioOutputRouteReady()
					? R.string.audio_output_route_unavailable : R.string.ptt_usb_not_connected), true);
			return false;
		}
		if (requestAck) {
			try {
				deliveryTracker.trackBeforeTransmission(destination, messageId, modemPayload,
						System.currentTimeMillis());
				if (!persistDeliveryTrackerSynchronously()) {
					rollbackUnstartedDelivery(messageId);
					setStatus(getString(R.string.delivery_tracking_unavailable), true);
					return false;
				}
			} catch (RuntimeException trackingFailure) {
				// Never leave a half-registered record eligible for an automatic retry
				// when setup or serialization failed before the first transmission.
				rollbackUnstartedDelivery(messageId);
				setStatus(getString(R.string.delivery_tracking_unavailable), true);
				return false;
			}
		}
		modemTxBusy = true;
		updateStopTransmissionButton();
		txDrainPending = false;
		txMarkerReached = false;
		txFramesWritten = (audioTrack.getPlaybackHeadPosition() & 0xFFFFFFFFL);
		pendingTxText = control ? null : message;
		pendingTxPacket = (control || requestAck || retryMessageId != null) ? Arrays.copyOf(modemPayload, payload.length) : null;
		pendingTxDestination = destination;
		pendingTxMessageId = messageId;
		pendingTxRequestAck = requestAck;
		pendingTxControl = control;
		pendingTxRetryId = retryMessageId;
		stopListening();
		configureEncoder(Arrays.copyOf(modemPayload, payload.length), callTerm(), carrierFrequency, noiseSymbols, fancyHeader);
		// Start playback with silence so Android can establish the requested
		// physical sink before any modem waveform reaches the interface.
		short[] routeLeadIn = new short[outputBuffer.length * 3];
		int leadInWritten = audioTrack.write(routeLeadIn, 0, routeLeadIn.length);
		if (leadInWritten != routeLeadIn.length) { abortModemTransmission(audioTrack); return false; }
		txFramesWritten += leadInWritten / (outputChannel == 0 ? 1 : 2);
		for (int i = 0; i < 5; ++i) {
			produceEncoder(outputBuffer, outputChannel);
			int written = audioTrack.write(outputBuffer, 0, outputBuffer.length);
			if (written != outputBuffer.length) { abortModemTransmission(audioTrack); return false; }
			txFramesWritten += written / (outputChannel == 0 ? 1 : 2);
		}
		try {
			audioTrack.play();
			if (!awaitSelectedAudioOutput(audioTrack, 200L)) {
				abortModemTransmissionOnMainThread(audioTrack);
				setStatus(getString(R.string.audio_output_route_unavailable), true);
				return false;
			}
		} catch (RuntimeException playbackFailure) {
			releaseExternalPtt();
			abortModemTransmissionOnMainThread(audioTrack);
			setStatus(getString(R.string.ptt_audio_start_failed), true);
			return false;
		}
		if (!beginExternalPtt()) {
			abortModemTransmissionOnMainThread(audioTrack);
			return false;
		}
		// Recheck after the USB key-up interval: a detach or Android reroute
		// during that delay must not put modem audio onto an unintended sink.
		if (!awaitSelectedAudioOutput(audioTrack, 50L)) {
			releaseExternalPtt();
			abortModemTransmissionOnMainThread(audioTrack);
			setStatus(getString(R.string.audio_output_route_unavailable), true);
			return false;
		}
		setStatus(getString(R.string.transmitting));
		return true;
	}

	private void enqueueAcknowledgement(String destination, String messageId) {
		try {
			byte[] ack = RelayPacketCodec.encodeAcknowledgement(destination.trim().toUpperCase(Locale.US), messageId);
			boolean wasEmpty = pendingControlPackets.isEmpty();
			if (!pendingControlPackets.offerLast(ack)) {
				setStatus(getString(R.string.delivery_queue_full), true);
				return;
			}
			if (wasEmpty)
				controlPacketsReadyAt = System.currentTimeMillis() + ACK_TURNAROUND_DELAY_MS;
			persistControlPacketQueue();
			// The queue's readiness deadline is also enforced by pumpControlPackets(),
			// so another completion/retry callback cannot bypass the turnaround delay.
			handler.postDelayed(() -> pumpControlPackets(), ACK_TURNAROUND_DELAY_MS);
		} catch (IllegalArgumentException invalid) {
			setStatus(getString(R.string.delivery_ack_failed), true);
		}
	}

	private boolean pumpControlPackets() {
		if (!activityResumed || modemTxBusy || decoderBusy || cwAudioTrack != null || !transmissionRoutesReady()) return false;
		if (!pendingControlPackets.isEmpty()) {
			long wait = controlPacketsReadyAt - System.currentTimeMillis();
			if (wait > 0) {
				handler.postDelayed(() -> pumpControlPackets(), wait);
				return true;
			}
			// Peek rather than dequeue: the durable ACK remains queued until the
			// playback marker confirms that the entire transmission completed.
			byte[] packet = pendingControlPackets.peekFirst();
			boolean started = startModemTransmission(packet, null, null, null, false, true, null);
			if (!started && !modemTxBusy)
				scheduleDeliveryRetryCheck(1000L);
			return true;
		}
		while (!pendingRetries.isEmpty()) {
			RelayDeliveryTracker.Retry retry = pendingRetries.removeFirst();
			if (!deliveryTracker.isPending(retry.messageId)) continue;
			boolean started = startModemTransmission(retry.payload, null, retry.destination, retry.messageId,
					false, false, retry.messageId);
			if (!started && !modemTxBusy && deliveryTracker.isPending(retry.messageId)) {
				pendingRetries.addFirst(retry);
				scheduleDeliveryRetryCheck(1000L);
			}
			return true;
		}
		return false;
	}

	private void setListeningPaused(boolean paused) {
		if (listeningPaused == paused) return;
		listeningPaused = paused;
		if (menu != null) {
			MenuItem item = menu.findItem(R.id.action_listening_toggle);
			item.setChecked(!paused);
			item.setTitle(paused ? R.string.resume_listening : R.string.pause_listening);
		}
		updateOperatorSummary();
		if (paused) {
			stopListening();
			markSpeechAudioDiscontinuity();
			setStatus(getString(R.string.listening_paused), true);
		} else {
			if (spokenCallsignEnabled || radioTranscriptionEnabled) startSpokenCallsignRuntime();
			resumeListeningOrControl();
		}
	}

	private void resumeListeningOrControl() {
		if (listeningPaused || !activityResumed || modemTxBusy || decoderBusy || cwAudioTrack != null) return;
		if (pumpControlPackets()) return;
		startListening();
	}

	private void scheduleDeliveryRetryCheck(long delayMillis) {
		if (handler == null || !activityResumed) return;
		long requestedAt = SystemClock.uptimeMillis() + Math.max(250L, delayMillis);
		// Multiple lifecycle, route, ACK, and CW callbacks can request a scan.
		// Keep the earliest pending wake-up; a later routine scan must never
		// postpone a more urgent retry already scheduled by another callback.
		if (!DeliveryRetrySchedulePolicy.shouldReplace(
				deliveryRetryScheduledAtUptime, requestedAt)) return;
		if (deliveryRetryTimer == null) deliveryRetryTimer = () -> {
			deliveryRetryTimer = null;
			deliveryRetryScheduledAtUptime = 0L;
			runDeliveryRetryCheck();
		};
		handler.removeCallbacks(deliveryRetryTimer);
		deliveryRetryScheduledAtUptime = requestedAt;
		handler.postAtTime(deliveryRetryTimer, requestedAt);
	}

	private void runDeliveryRetryCheck() {
		if (!activityResumed) return;
		if (modemTxBusy || decoderBusy || cwAudioTrack != null) {
			scheduleDeliveryRetryCheck(1000L);
			return;
		}
		if (pumpControlPackets()) return;
		// Do not repeatedly claim/requeue due retries while the selected USB PTT
		// interface is absent. Reconnection explicitly wakes this scheduler.
		if (!transmissionRoutesReady()) return;
		long now = System.currentTimeMillis();
		List<RelayDeliveryTracker.Expired> expired = deliveryTracker.takeExpired(now);
		List<RelayDeliveryTracker.Retry> due = deliveryTracker.takeDueRetries(now);
		if (!expired.isEmpty()) {
			persistDeliveryTracker();
			for (RelayDeliveryTracker.Expired item : expired)
				addLine(item.destination, getString(R.string.delivery_expired, item.messageId));
		}
		if (!due.isEmpty()) {
			pendingRetries.addAll(due);
			persistDeliveryTracker();
			pumpControlPackets();
			return;
		}
		long next = deliveryTracker.nextAttemptAt();
		if (next != Long.MAX_VALUE)
			scheduleDeliveryRetryCheck(Math.max(1000L, Math.min(60_000L, next - now)));
	}
	private Set<String> getBlockedRepeaterCallsigns() {
		String saved = getPreferences(Context.MODE_PRIVATE).getString("repeaterBlockedCallsigns", "");
		Set<String> blocked = new HashSet<>();
		for (String line : saved.split("\\r?\\n")) {
			String call = line.trim().toUpperCase(Locale.US);
			if (!call.isEmpty())
				blocked.add(call);
		}
		return blocked;
	}

	private void editRepeaterFilters() {
		EditText edit = new EditText(this);
		edit.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
		edit.setMinLines(5);
		edit.setMaxLines(10);
		edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
		edit.setHint(R.string.repeater_blocked_callsigns_hint);
		edit.setText(getPreferences(Context.MODE_PRIVATE).getString("repeaterBlockedCallsigns", ""));
		new AlertDialog.Builder(this, R.style.Theme_AlertDialog)
			.setTitle(R.string.repeater_blocked_callsigns)
			.setMessage(R.string.repeater_blocked_callsigns_description)
			.setView(edit)
			.setNegativeButton(R.string.cancel, null)
			.setPositiveButton(R.string.save, (dialog, which) -> {
				StringBuilder normalized = new StringBuilder();
				for (String line : edit.getText().toString().split("\\r?\\n")) {
					String call = line.trim().toUpperCase(Locale.US);
					if (call.isEmpty()) continue;
					if (normalized.length() > 0) normalized.append('\n');
					normalized.append(call);
				}
				getPreferences(Context.MODE_PRIVATE).edit().putString("repeaterBlockedCallsigns", normalized.toString()).apply();
			})
			.show();
	}

	private void setAudioCallbackStatus(String message) {
		// repeatMessage() is entered from AudioRecord's periodic callback.
		// Keep all TextView and status-timer work on the main thread.
		handler.post(() -> setStatus(message, true));
	}

	private void repeatMessage() {
		if (!activityResumed || !repeaterMode) return;
		if (modemTxBusy || decoderBusy) {
			setAudioCallbackStatus(getString(R.string.radio_busy));
			return;
		}
		String sender = new String(stagedCall).trim().toUpperCase(Locale.US);
		if (RelayPacketCodec.hasMagicPrefix(payload) && RelayPacketCodec.decode(payload) == null) {
			setAudioCallbackStatus(getString(R.string.ignoring));
			return;
		}
		if (getBlockedRepeaterCallsigns().contains(sender)) {
			setAudioCallbackStatus(getString(R.string.repeater_filtered, sender));
			return;
		}
		if (!repeaterDuplicateCache.shouldForward(stagedCall, payload,
				SystemClock.elapsedRealtime() / 1000, repeaterDebounce)) {
			setAudioCallbackStatus(getString(R.string.ignoring));
			return;
		}
		modemTxBusy = true;
		updateStopTransmissionButton();
		txDrainPending = false;
		txFramesWritten = (audioTrack.getPlaybackHeadPosition() & 0xFFFFFFFFL);
		repeaterTransmissionActive = true;
		stopListening();
		configureEncoder(payload, stagedCall, carrierFrequency, noiseSymbols, fancyHeader);
		// Keep the repeater path subject to the same route-confirmation and
		// external-PTT sequence as ordinary modem transmissions.
		short[] routeLeadIn = new short[outputBuffer.length * 3];
		int leadInWritten = audioTrack.write(routeLeadIn, 0, routeLeadIn.length);
		if (leadInWritten != routeLeadIn.length) { abortModemTransmission(audioTrack); return; }
		txFramesWritten += leadInWritten / (outputChannel == 0 ? 1 : 2);
		for (int i = 0; i < 5; ++i) {
			produceEncoder(outputBuffer, outputChannel);
			int written = audioTrack.write(outputBuffer, 0, outputBuffer.length);
			if (written != outputBuffer.length) { abortModemTransmission(audioTrack); return; }
			txFramesWritten += written / (outputChannel == 0 ? 1 : 2);
		}
		AudioTrack preparedTrack = audioTrack;
		if (repeaterStart != null)
			handler.removeCallbacks(repeaterStart);
		repeaterStart = () -> {
			repeaterStart = null;
			if (!activityResumed || isFinishing() || isDestroyed() || audioTrack != preparedTrack || !repeaterMode) {
				if (repeaterTransmissionActive) {
					repeaterDuplicateCache.forget(stagedCall, payload);
					addLine(new String(stagedCall).trim(), getString(R.string.repeater_transmission_interrupted));
				}
				// The delayed packet was prebuffered but never started. Discard
				// that audio and reset every TX state flag before receive resumes.
				try {
					preparedTrack.setNotificationMarkerPosition(0);
					if (preparedTrack.getPlayState() == AudioTrack.PLAYSTATE_PLAYING)
						preparedTrack.stop();
					preparedTrack.flush();
				} catch (IllegalStateException ignored) { }
				txDrainPending = false;
				pendingTxText = null;
				repeaterTransmissionActive = false;
				modemTxBusy = false;
				updateStopTransmissionButton();
				setStatus(getString(listeningPaused ? R.string.listening_paused : R.string.listening));
				if (activityResumed && !isFinishing() && !isDestroyed())
					resumeListeningOrControl();
				return;
			}
			try {
				preparedTrack.play();
				if (!awaitSelectedAudioOutput(preparedTrack, 200L)) {
					setStatus(getString(R.string.audio_output_route_unavailable), true);
					abortModemTransmissionOnMainThread(preparedTrack);
					return;
				}
				if (!beginExternalPtt()) {
					abortModemTransmissionOnMainThread(preparedTrack);
					return;
				}
				if (!awaitSelectedAudioOutput(preparedTrack, 50L)) {
					releaseExternalPtt();
					abortModemTransmissionOnMainThread(preparedTrack);
					setStatus(getString(R.string.audio_output_route_unavailable), true);
					return;
				}
				setStatus(getString(R.string.transmitting));
			} catch (RuntimeException playbackFailure) {
				releaseExternalPtt();
				abortModemTransmissionOnMainThread(preparedTrack);
				setStatus(getString(R.string.ptt_audio_start_failed), true);
			}
		};
		handler.postDelayed(repeaterStart, 1000L * repeaterDelay);
	}


	private static final String[] CW_CODES = {
		".-", "-...", "-.-.", "-..", ".", "..-.", "--.", "....", "..", ".---",
		"-.-", ".-..", "--", "-.", "---", ".--.", "--.-", ".-.", "...", "-",
		"..-", "...-", ".--", "-..-", "-.--", "--..",
		"-----", ".----", "..---", "...--", "....-", ".....", "-....", "--...", "---..", "----.",
		"-..-."
	};

	private String cwCode(char c) {
		if (c >= 'A' && c <= 'Z') return CW_CODES[c - 'A'];
		if (c >= '0' && c <= '9') return CW_CODES[26 + c - '0'];
		if (c == '/') return CW_CODES[36];
		return "";
	}

	private short[] makeCwSamples(String text) {
		int unit = Math.max(1, (int)(1.2 * outputRate / cwSpeed));
		ArrayList<Short> data = new ArrayList<>();
		double phase = 0.0;
		for (int i = 0; i < text.length(); ++i) {
			char c = Character.toUpperCase(text.charAt(i));
			if (c == ' ') { for (int n = 0; n < unit * 4; ++n) data.add((short)0); continue; }
			String code = cwCode(c);
			for (int j = 0; j < code.length(); ++j) {
				int length = unit * (code.charAt(j) == '-' ? 3 : 1);
				for (int n = 0; n < length; ++n) {
					data.add((short)(Math.sin(phase) * 9000.0));
					phase += 2.0 * Math.PI * cwTone / outputRate;
					if (phase >= 2.0 * Math.PI) phase -= 2.0 * Math.PI;
				}
				for (int n = 0; n < unit; ++n) data.add((short)0);
			}
			for (int n = 0; n < unit * 2; ++n) data.add((short)0);
		}
		short[] samples = new short[data.size()];
		for (int i = 0; i < samples.length; ++i) samples[i] = data.get(i);
		return samples;
	}

	private void startCwIdNow() {
		if (!activityResumed || modemTxBusy || decoderBusy || cwAudioTrack != null
				|| !pendingControlPackets.isEmpty() || !pendingRetries.isEmpty()) {
			// Leave manual requests pending and automatic IDs due while control
			// traffic owns the transmitter.
			return;
		}
		if (!transmissionRoutesReady()) {
			cwManualPending = cwManualPending || cwActiveManual;
			setStatus(getString(!audioOutputRouteReady()
					? R.string.audio_output_route_unavailable : R.string.ptt_usb_not_connected), true);
			return;
		}
		// A retry may have reached its deadline before the scheduler callback runs.
		// Do not let a CW timer win that race and postpone delivery traffic.
		if (deliveryTracker != null && deliveryTracker.hasDueRetry(System.currentTimeMillis())) {
			scheduleDeliveryRetryCheck(250L);
			return;
		}
		cwActiveManual = cwManualPending;
		cwManualPending = false;
		String configuredId = cwCallSign == null ? "" : cwCallSign.trim();
		// A blank legacy CW-specific preference must not mask the station callsign.
		if (configuredId.isEmpty() && callSign != null && !callSign.trim().isEmpty()) {
			configuredId = callSign.trim();
			cwCallSign = configuredId;
			getPreferences(Context.MODE_PRIVATE).edit().putString("cwCallSign", configuredId).apply();
		}
		String id = configuredId.toUpperCase(Locale.US);
		if (id.isEmpty() || id.length() > 9 || !id.matches("[A-Z0-9/]+")) {
			cwActiveManual = false;
			setStatus(getString(R.string.cw_id_invalid_callsign), true);
			resumeListeningOrControl();
			return;
		}
		stopListening();
		try {
			short[] cwToneSamples = makeCwSamples(id);
			int cwLeadInFrames = 3 * ((1280 * outputRate) / 8000 + ((1280 * outputRate) / 8000) / 8);
			short[] samples = new short[cwLeadInFrames + cwToneSamples.length];
			System.arraycopy(cwToneSamples, 0, samples, cwLeadInFrames, cwToneSamples.length);
			AudioAttributes cwAttributes = new AudioAttributes.Builder()
					.setUsage(AudioAttributes.USAGE_MEDIA)
					.setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
					.build();
			AudioFormat cwFormat = new AudioFormat.Builder()
					.setEncoding(AudioFormat.ENCODING_PCM_16BIT)
					.setSampleRate(outputRate)
					.setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
					.build();
			cwAudioTrack = new AudioTrack.Builder()
					.setAudioAttributes(cwAttributes)
					.setAudioFormat(cwFormat)
					.setBufferSizeInBytes(samples.length * 2)
					.setTransferMode(AudioTrack.MODE_STATIC)
					.build();
			AudioDeviceInfo cwOutput = findAudioDevice(false, outputAudioRoute);
			boolean cwOutputApplied = cwAudioTrack.setPreferredDevice(cwOutput);
			if (outputAudioRoute != AudioRoutePolicy.SYSTEM_DEFAULT && (cwOutput == null || !cwOutputApplied)) {
				try { cwAudioTrack.release(); } catch (RuntimeException ignored) { }
				cwAudioTrack = null;
				cwManualPending = cwManualPending || cwActiveManual;
				cwActiveManual = false;
				setStatus(getString(R.string.audio_output_route_unavailable), true);
				return;
			}
			if (cwAudioTrack.getState() != AudioTrack.STATE_INITIALIZED) throw new IllegalStateException("CW AudioTrack init failed");
			int written = cwAudioTrack.write(samples, 0, samples.length);
			if (written != samples.length)
				throw new IllegalStateException("CW audio buffer write incomplete: " + written + "/" + samples.length);
			if (cwAudioTrack.setNotificationMarkerPosition(samples.length) != AudioTrack.SUCCESS)
				throw new IllegalStateException("CW playback completion marker unavailable");
			cwMarkerFrames = samples.length;
			cwAudioTrack.setPlaybackPositionUpdateListener(new AudioTrack.OnPlaybackPositionUpdateListener() {
				@Override public void onMarkerReached(AudioTrack track) {
					handler.post(() -> {
						// A marker callback can be queued just before onPause() releases
						// this track. Never let that stale callback release a newer CW ID.
						if (cwAudioTrack != track) return;
						releaseExternalPtt();
						try { track.stop(); } catch (IllegalStateException ignored) { }
						try { track.release(); } catch (IllegalStateException ignored) { }
						cwAudioTrack = null;
						updateStopTransmissionButton();
						cwMarkerFrames = 0;
						applyAudioOutputRoute(false);
						cwActiveManual = false;
						if (cwAutoEnabled) {
							nextCwIdAt = System.currentTimeMillis() + cwIntervalMinutes * 60000L;
							getPreferences(Context.MODE_PRIVATE).edit().putLong("nextCwIdAt", nextCwIdAt).apply();
						}
						setStatus(getString(R.string.cw_id_sent), true);
						handler.postDelayed(() -> {
							if (!activityResumed || modemTxBusy || decoderBusy || cwAudioTrack != null) return;
							boolean autoIdDue = cwAutoEnabled && System.currentTimeMillis() >= nextCwIdAt;
							if (!CwControlPriorityPolicy.shouldStartCwId(
									!pendingControlPackets.isEmpty(), !pendingRetries.isEmpty(),
									cwManualPending, autoIdDue, deliveryTracker.hasDueRetry(System.currentTimeMillis()))) {
								resumeListeningOrControl();
							} else {
								startCwIdNow();
							}
						}, 500);
					});
				}
				@Override public void onPeriodicNotification(AudioTrack track) { }
			});
			cwAudioTrack.play();
			updateStopTransmissionButton();
			if (!awaitSelectedAudioOutput(cwAudioTrack, 200L))
				throw new IllegalStateException("Selected audio output was not confirmed");
			if (!beginExternalPtt()) throw new IllegalStateException("External PTT is unavailable");
			if (!awaitSelectedAudioOutput(cwAudioTrack, 50L)) {
				releaseExternalPtt();
				throw new IllegalStateException("Selected audio output changed during PTT key-up");
			}
			setStatus(getString(R.string.cw_id_transmitting), true);
		} catch (Exception e) {
			releaseExternalPtt();
			if (cwAudioTrack != null) { try { cwAudioTrack.release(); } catch (Exception ignored) { } cwAudioTrack = null; }
			cwManualPending = cwManualPending || cwActiveManual;
			cwActiveManual = false;
			cwMarkerFrames = 0;
			updateStopTransmissionButton();
			setStatus(getString(R.string.cw_id_audio_error), true);
			resumeListeningOrControl();
		}
	}

	private void updateOperatorSummary() {
		if (operatorSummary == null) return;
		String rx = listeningPaused ? "RX PAUSED" : "RX LISTENING";
		String parrot = repeaterMode ? "PARROT ON" : "PARROT OFF";
		String tx = (modemTxBusy || cwAudioTrack != null) ? "TX ACTIVE" : "TX IDLE";
		operatorSummary.setText(rx + "  |  " + parrot + "  |  " + tx);
	}

	private void updateStopTransmissionButton() {
		if (stopTxButton != null) stopTxButton.setVisibility(modemTxBusy || cwAudioTrack != null ? View.VISIBLE : View.GONE);
		updateOperatorSummary();
	}

	private void stopCurrentTransmission() {
		if (modemTxBusy && audioTrack != null) {
			userCanceledTransmission = true;
			try { abortModemTransmissionOnMainThread(audioTrack); }
			finally { userCanceledTransmission = false; }
			return;
		}
		if (cwAudioTrack != null) {
			boolean manual = cwActiveManual;
			boolean automaticDue = cwAutoEnabled && nextCwIdAt > 0 && System.currentTimeMillis() >= nextCwIdAt;
			stopCwForInterruption();
			if (manual) cwManualPending = false;
			if (automaticDue) {
				nextCwIdAt = System.currentTimeMillis() + cwIntervalMinutes * 60000L;
				getPreferences(Context.MODE_PRIVATE).edit().putLong("nextCwIdAt", nextCwIdAt).apply();
			}
			updateStopTransmissionButton();
			setStatus(getString(R.string.transmission_stopped_by_operator), true);
			if (activityResumed) resumeListeningOrControl();
		}
	}

	private void sendManualCwId() {
		String configuredId = cwCallSign == null ? "" : cwCallSign.trim();
		if (configuredId.isEmpty() && callSign != null && !callSign.trim().isEmpty()) {
			configuredId = callSign.trim();
			cwCallSign = configuredId;
			getPreferences(Context.MODE_PRIVATE).edit().putString("cwCallSign", configuredId).apply();
		}
		if (configuredId.isEmpty()) {
			setStatus(getString(R.string.cw_id_invalid_callsign), true);
			showCwIdSettings();
			return;
		}
		cwManualPending = true;
		if (!modemTxBusy && !decoderBusy && cwAudioTrack == null && pendingControlPackets.isEmpty() && pendingRetries.isEmpty()) startCwIdNow();
		else setStatus(getString(R.string.cw_id_queued), true);
	}

	private void startCwCountdown() {
		cwTimer = new Runnable() {
			@Override public void run() {
				if (cwCountdown != null) {
					if (cwManualPending && activityResumed && !modemTxBusy && !decoderBusy && cwAudioTrack == null) {
						startCwIdNow();
					}
					if (!cwAutoEnabled || nextCwIdAt <= 0) cwCountdown.setText(getString(R.string.cw_id_auto_off));
					else {
						long remaining = Math.max(0, (nextCwIdAt - System.currentTimeMillis() + 999) / 1000);
						cwCountdown.setText(getString(R.string.cw_id_countdown, remaining / 60, remaining % 60));
						if (remaining == 0 && activityResumed && !modemTxBusy && !decoderBusy && cwAudioTrack == null) startCwIdNow();
					}
				}
				handler.postDelayed(this, 1000);
			}
		};
		handler.post(cwTimer);
	}


	private void requestSpokenCallsignEnable() {
		if (recordChannel == 4) {
			setStatus(getString(R.string.spoken_callsign_analytic_unavailable), true);
			return;
		}
		new AlertDialog.Builder(this, R.style.Theme_AlertDialog)
			.setTitle(R.string.spoken_callsign_title)
			.setMessage(R.string.spoken_callsign_enable_description)
			.setNegativeButton(R.string.cancel, null)
			.setPositiveButton(R.string.enable,
				(dialog, which) -> setSpokenCallsignEnabled(true))
			.show();
	}

	private void showSpokenCallsignModeDialog() {
		String[] modes = {
				getString(R.string.spoken_callsign_mode_gmrs),
				getString(R.string.spoken_callsign_mode_ham),
				getString(R.string.spoken_callsign_mode_unknown)
		};
		int selected = spokenCallsignMode == CallsignRecognizer.Mode.GMRS ? 0
				: spokenCallsignMode == CallsignRecognizer.Mode.HAM ? 1 : 2;
		new AlertDialog.Builder(this, R.style.Theme_AlertDialog)
			.setTitle(R.string.spoken_callsign_mode)
			.setSingleChoiceItems(modes, selected, (dialog, which) -> {
				setSpokenCallsignMode(which == 0 ? CallsignRecognizer.Mode.GMRS
						: which == 1 ? CallsignRecognizer.Mode.HAM : CallsignRecognizer.Mode.UNKNOWN);
				dialog.dismiss();
			})
			.setNegativeButton(R.string.close, null).show();
	}

	private void updateSpokenCallsignModeMenu() {
		if (menu == null) return;
		menu.findItem(R.id.action_spoken_callsign_mode_ham)
				.setChecked(spokenCallsignMode == CallsignRecognizer.Mode.HAM);
		menu.findItem(R.id.action_spoken_callsign_mode_gmrs)
				.setChecked(spokenCallsignMode == CallsignRecognizer.Mode.GMRS);
		menu.findItem(R.id.action_spoken_callsign_mode_unknown)
				.setChecked(spokenCallsignMode == CallsignRecognizer.Mode.UNKNOWN);
	}

	private void setSpokenCallsignMode(CallsignRecognizer.Mode mode) {
		if (mode == null || mode == spokenCallsignMode) return;
		spokenCallsignMode = mode;
		getPreferences(Context.MODE_PRIVATE).edit()
				.putString("spokenCallsignMode", mode.name()).apply();
		updateSpokenCallsignModeMenu();
		// A running recognizer owns an immutable service filter. Restart it so
		// the selected mode takes effect immediately without changing capture.
		SpokenCallsignRuntime previous = spokenRuntime;
		if (previous != null || spokenCallsignStarting) {
			++spokenRuntimeGeneration;
			spokenCallsignStarting = false;
			if (spokenCallsignProgress != null) {
				if (spokenCallsignProgress.isShowing()) spokenCallsignProgress.dismiss();
				spokenCallsignProgress = null;
			}
			spokenRuntime = null;
			speechAudioBridge = null;
			if (previous != null) previous.stop();
			startSpokenCallsignRuntime();
		}
		setStatus(getString(R.string.spoken_callsign_mode_selected,
				getString(mode == CallsignRecognizer.Mode.HAM ? R.string.spoken_callsign_mode_ham
						: mode == CallsignRecognizer.Mode.GMRS ? R.string.spoken_callsign_mode_gmrs
						: R.string.spoken_callsign_mode_unknown)), true);
	}

	private void setSpokenCallsignEnabled(boolean enabled) {
		spokenCallsignEnabled = enabled;
		getPreferences(Context.MODE_PRIVATE).edit()
			.putBoolean("spokenCallsignEnabled", enabled).apply();
		if (menu != null) menu.findItem(R.id.action_spoken_callsign_toggle).setChecked(enabled);
		if (!enabled) {
			if (!radioTranscriptionEnabled) {
			++spokenRuntimeGeneration;
			spokenCallsignStarting = false;
			if (spokenCallsignProgress != null) {
				if (spokenCallsignProgress.isShowing()) spokenCallsignProgress.dismiss();
				spokenCallsignProgress = null;
			}
			speechAudioBridge = null;
			SpokenCallsignRuntime previous = spokenRuntime;
			spokenRuntime = null;
			if (previous != null) previous.stop();
			}
			setStatus(getString(R.string.spoken_callsign_disabled), true);
			return;
		}
		if (recordChannel == 4) {
			++spokenRuntimeGeneration;
			spokenCallsignEnabled = false;
			getPreferences(Context.MODE_PRIVATE).edit().putBoolean("spokenCallsignEnabled", false).apply();
			if (menu != null) menu.findItem(R.id.action_spoken_callsign_toggle).setChecked(false);
			setStatus(getString(R.string.spoken_callsign_analytic_unavailable), true);
			return;
		}
		if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
				!= PackageManager.PERMISSION_GRANTED) {
				spokenCallsignEnabled = false;
				getPreferences(Context.MODE_PRIVATE).edit().putBoolean("spokenCallsignEnabled", false).apply();
				if (menu != null) menu.findItem(R.id.action_spoken_callsign_toggle).setChecked(false);
				setStatus(getString(R.string.audio_permission_denied), true);
				return;
		}
		startSpokenCallsignRuntime();
	}

	private void startSpokenCallsignRuntime() {
		if ((!spokenCallsignEnabled && !radioTranscriptionEnabled) || listeningPaused || spokenRuntime != null || spokenCallsignStarting || recordChannel == 4) return;
		if (speechExecutor.isShutdown()) return;
		final long startupGeneration = ++spokenRuntimeGeneration;
		spokenCallsignStarting = true;
		ProgressDialog progress = new ProgressDialog(this);
		spokenCallsignProgress = progress;
		progress.setTitle(spokenCallsignEnabled ? R.string.spoken_callsign_title : R.string.radio_transcription_title);
		progress.setMessage(getString(spokenCallsignEnabled ? R.string.spoken_callsign_preparing : R.string.radio_transcription_preparing));
		progress.setIndeterminate(true);
		progress.setCancelable(false);
		progress.show();
		speechExecutor.execute(() -> {
			try {
				// Runtime workers have their own thread, so serializing model
				// construction on speechExecutor alone is not enough. Wait for
				// the previous worker to drain and close its native Vosk objects.
				SpokenCallsignRuntime retiring = spokenRuntimeAwaitingShutdown;
				if (retiring != null) {
					if (!retiring.awaitStopped(30, TimeUnit.SECONDS))
						throw new IllegalStateException("Previous offline speech recognizer did not stop.");
					if (spokenRuntimeAwaitingShutdown == retiring)
						spokenRuntimeAwaitingShutdown = null;
				}
				java.io.File modelDirectory;
				if (VoskModelInstaller.isInstalled(getFilesDir())) {
					modelDirectory = VoskModelInstaller.installedModelDirectory(getFilesDir());
				} else {
					try (java.io.InputStream bundledModel = getAssets().open(VoskModelInstaller.ASSET_NAME)) {
						modelDirectory = VoskModelInstaller.installBundled(bundledModel, getFilesDir());
					}
				}
				// A canceled startup may have been superseded while the model was
				// being installed. Do not create a worker that cannot be adopted.
				if (startupGeneration != spokenRuntimeGeneration || (!spokenCallsignEnabled && !radioTranscriptionEnabled))
					return;
				// Capture the filter used by this engine so a selection change during
				// asynchronous startup cannot leave the UI attached to a stale mode.
				final CallsignRecognizer.Mode requestedMode = spokenCallsignMode;
				SpokenCallsignRuntime created = new SpokenCallsignRuntime(modelDirectory, requestedMode,
						new SpokenCallsignRuntime.Listener() {
							@Override public void onTranscript(String transcript, Set<String> confirmed) {
								handler.post(() -> {
									if (startupGeneration != spokenRuntimeGeneration
										|| (!spokenCallsignEnabled && !radioTranscriptionEnabled) || isFinishing() || isDestroyed()) return;
									if (radioTranscriptionEnabled) appendRadioTranscript(transcript);
									if (!spokenCallsignEnabled) return;
									boolean changed = false;
									if (cwAutoRetainContacts && cwContacts != null) {
										for (String call : confirmed)
											changed |= cwContacts.retain(call, System.currentTimeMillis());
									}
									if (changed) getPreferences(Context.MODE_PRIVATE).edit()
										.putString("cwContacts", cwContacts.serialize()).apply();
									if (confirmed.isEmpty()) {
										// Show finalized speech even when it is not a valid callsign,
										// so the operator can tell whether the selected audio route works.
										setStatus(getString(R.string.spoken_callsign_heard, transcript), true);
									} else {
										setStatus(getString(R.string.spoken_callsign_confirmed,
											android.text.TextUtils.join(", ", confirmed)), true);
										// A spoken callsign is only promoted after independent
										// transcript confirmation. Reuse the existing FCC
										// callbook flow so the operator can inspect the record.
										for (String call : confirmed) lookupCallsign(call);
									}
								});
							}
							@Override public void onFailure(Exception failure) {
								handler.post(() -> {
									if (startupGeneration != spokenRuntimeGeneration || (!spokenCallsignEnabled && !radioTranscriptionEnabled)) return;
									spokenRuntime = null;
									speechAudioBridge = null;
									spokenCallsignEnabled = false;
									radioTranscriptionEnabled = false;
									getPreferences(Context.MODE_PRIVATE).edit().putBoolean("spokenCallsignEnabled", false).putBoolean("radioTranscriptionEnabled", false).apply();
									if (menu != null) { menu.findItem(R.id.action_spoken_callsign_toggle).setChecked(false); menu.findItem(R.id.action_radio_transcription_toggle).setChecked(false); }
								if (radioTranscriptionPanel != null) radioTranscriptionPanel.setVisibility(View.GONE);
									setStatus(getString(R.string.spoken_callsign_failed,
										failure.getMessage() == null ? failure.getClass().getSimpleName() : failure.getMessage()), true);
								});
							}
						});
				// Publish under the same lock used by onDestroy(). Without this
				// handoff, teardown can run after the worker starts but just before
				// its reference is stored, leaving a native recognizer orphaned.
				synchronized (spokenRuntimeLifecycleLock) {
					if (spokenActivityDestroyed || startupGeneration != spokenRuntimeGeneration
							|| (!spokenCallsignEnabled && !radioTranscriptionEnabled)) {
						created.stop();
						return;
					}
					spokenRuntimeAwaitingShutdown = created;
				}
				handler.post(() -> {
						if (startupGeneration != spokenRuntimeGeneration) { created.stop(); return; }
						spokenCallsignStarting = false;
						if (!progress.isShowing() || isFinishing() || isDestroyed()) { created.stop(); return; }
						progress.dismiss();
						if (spokenCallsignProgress == progress) spokenCallsignProgress = null;
						if ((!spokenCallsignEnabled && !radioTranscriptionEnabled) || isFinishing() || isDestroyed()
								|| recordChannel == 4 || listeningPaused) {
							created.stop();
							return;
						}
						if (requestedMode != spokenCallsignMode) {
							created.stop();
							startSpokenCallsignRuntime();
							return;
						}
					spokenRuntime = created;
					updateSpeechAudioBridge();
					setStatus(getString(spokenCallsignEnabled ? R.string.spoken_callsign_ready : R.string.radio_transcription_ready), true);
				});
			} catch (Exception failure) {
				handler.post(() -> {
					if (startupGeneration != spokenRuntimeGeneration) return;
					spokenCallsignStarting = false;
					if (!progress.isShowing() || isFinishing() || isDestroyed()) return;
					progress.dismiss();
					if (spokenCallsignProgress == progress) spokenCallsignProgress = null;
					spokenCallsignEnabled = false;
					radioTranscriptionEnabled = false;
					getPreferences(Context.MODE_PRIVATE).edit().putBoolean("spokenCallsignEnabled", false)
						.putBoolean("radioTranscriptionEnabled", false).apply();
					if (menu != null) {
						menu.findItem(R.id.action_spoken_callsign_toggle).setChecked(false);
						menu.findItem(R.id.action_radio_transcription_toggle).setChecked(false);
					}
					if (radioTranscriptionPanel != null) radioTranscriptionPanel.setVisibility(View.GONE);
					setStatus(getString(R.string.spoken_callsign_failed,
						failure.getMessage() == null ? failure.getClass().getSimpleName() : failure.getMessage()), true);
				});
			} catch (OutOfMemoryError exhausted) {
				handler.post(() -> {
					if (startupGeneration != spokenRuntimeGeneration) return;
					spokenCallsignStarting = false;
					if (!progress.isShowing() || isFinishing() || isDestroyed()) return;
					progress.dismiss();
					if (spokenCallsignProgress == progress) spokenCallsignProgress = null;
					spokenCallsignEnabled = false;
					radioTranscriptionEnabled = false;
					getPreferences(Context.MODE_PRIVATE).edit().putBoolean("spokenCallsignEnabled", false)
						.putBoolean("radioTranscriptionEnabled", false).apply();
					if (menu != null) {
						menu.findItem(R.id.action_spoken_callsign_toggle).setChecked(false);
						menu.findItem(R.id.action_radio_transcription_toggle).setChecked(false);
					}
					if (radioTranscriptionPanel != null) radioTranscriptionPanel.setVisibility(View.GONE);
					setStatus(getString(R.string.spoken_callsign_memory_error), true);
				});
			}
		});
	}

	private void markSpeechAudioDiscontinuity() {
		SpeechAudioBridge bridge = speechAudioBridge;
		if (bridge != null) bridge.reset();
		SpokenCallsignRuntime runtime = spokenRuntime;
		if (runtime != null) runtime.markDiscontinuity();
	}

	private void setRadioTranscriptAutoExport(boolean enabled) {
		radioTranscriptAutoExport = enabled;
		getPreferences(Context.MODE_PRIVATE).edit().putBoolean("radioTranscriptAutoExport", enabled).apply();
		if (menu != null) menu.findItem(R.id.action_radio_transcription_auto_export).setChecked(enabled);
		if (enabled) writeAutomaticTranscriptionExport();
		setStatus(getString(enabled ? R.string.radio_transcription_auto_export_on : R.string.radio_transcription_auto_export_off), true);
	}

	private void writeAutomaticTranscriptionExport() {
		if (!radioTranscriptAutoExport) return;
		java.io.File base = getExternalFilesDir(android.os.Environment.DIRECTORY_DOCUMENTS);
		if (base == null) base = getFilesDir();
		java.io.File directory = new java.io.File(base, "RELAY");
		if (!directory.exists() && !directory.mkdirs()) {
			setStatus(getString(R.string.radio_transcription_auto_export_failed), true);
			return;
		}
		java.io.File file = new java.io.File(directory, "RELAY-Transcription-Session.txt");
		try (java.io.FileOutputStream output = new java.io.FileOutputStream(file, false)) {
			StringBuilder log = new StringBuilder("RELAY radio transcription session log\n\n");
			for (String entry : radioTranscriptHistory) log.append(entry).append('\n');
			output.write(log.toString().getBytes(StandardCharsets.UTF_8));
		} catch (java.io.IOException failure) {
			setStatus(getString(R.string.radio_transcription_auto_export_failed), true);
		}
	}

	private void appendRadioTranscript(String transcript) {
		if (!radioTranscriptionEnabled || transcript == null || transcript.trim().isEmpty()
				|| radioTranscriptionText == null) return;
		String finalized = transcript.trim().replace('\n', ' ');
		String timestamped = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date()) + " - " + finalized;
		radioTranscriptHistory.add(timestamped);
		while (radioTranscriptHistory.size() > RADIO_TRANSCRIPT_HISTORY_LIMIT) radioTranscriptHistory.remove(0);
		StringBuilder saved = new StringBuilder();
		for (String entry : radioTranscriptHistory) { if (saved.length() > 0) saved.append('\n'); saved.append(entry); }
		getPreferences(Context.MODE_PRIVATE).edit().putString("radioTranscriptHistory", saved.toString()).apply();
		writeAutomaticTranscriptionExport();
		if (menu != null) {
			menu.findItem(R.id.action_radio_transcription_recent).setEnabled(true);
			menu.findItem(R.id.action_radio_transcription_export).setEnabled(true);
			menu.findItem(R.id.action_radio_transcription_clear).setEnabled(true);
		}
		if (radioTranscriptBuffer.length() > 0) radioTranscriptBuffer.append('\n');
		radioTranscriptBuffer.append(finalized);
		// Keep the most recent five finalized utterances visible; older text
		// is intentionally discarded because this panel is a live scratch area.
		int lineBreaks = 0;
		for (int i = 0; i < radioTranscriptBuffer.length(); i++)
			if (radioTranscriptBuffer.charAt(i) == '\n') lineBreaks++;
		while (lineBreaks > 4) {
			int firstBreak = radioTranscriptBuffer.indexOf("\n");
			if (firstBreak < 0) break;
			radioTranscriptBuffer.delete(0, firstBreak + 1);
			lineBreaks--;
		}
		if (radioTranscriptBuffer.length() > 1200)
			radioTranscriptBuffer.delete(0, radioTranscriptBuffer.length() - 1200);
		radioTranscriptionText.setText(radioTranscriptBuffer.toString());
	}

	private String recentTranscriptionText(int limit) {
		StringBuilder text = new StringBuilder();
		int start = Math.max(0, radioTranscriptHistory.size() - limit);
		for (int i = start; i < radioTranscriptHistory.size(); i++) { if (text.length() > 0) text.append('\n'); text.append(radioTranscriptHistory.get(i)); }
		return text.toString();
	}

	private void showRecentTranscriptions() {
		if (radioTranscriptHistory.isEmpty()) { showTextPage(getString(R.string.radio_transcription_recent), getString(R.string.radio_transcription_empty)); return; }
		TextView content = new TextView(this);
		int pad = (int) (16 * getResources().getDisplayMetrics().density);
		content.setPadding(pad, pad, pad, pad);
		content.setTextColor(ContextCompat.getColor(this, R.color.white));
		content.setTextSize(14);
		content.setTextIsSelectable(true);
		content.setText(recentTranscriptionText(25));
		ScrollView scroll = new ScrollView(this); scroll.setFillViewport(true); scroll.addView(content);
		new AlertDialog.Builder(this, R.style.Theme_AlertDialog).setTitle(R.string.radio_transcription_recent)
			.setView(scroll).setPositiveButton(R.string.close, null)
			.setNeutralButton(R.string.export_messages, (d, w) -> exportRadioTranscriptionHistory()).show();
	}

	private void exportRadioTranscriptionHistory() {
		if (radioTranscriptHistory.isEmpty()) { setStatus(getString(R.string.radio_transcription_empty), true); return; }
		StringBuilder log = new StringBuilder("RELAY radio transcription session log\n\n");
		for (String entry : radioTranscriptHistory) log.append(entry).append('\n');
		saveTextDocument("RELAY-Transcription-Session.txt", log.toString());
	}

	private void deleteAutomaticTranscriptionExport() {
		java.io.File base = getExternalFilesDir(android.os.Environment.DIRECTORY_DOCUMENTS);
		if (base == null) base = getFilesDir();
		java.io.File file = new java.io.File(new java.io.File(base, "RELAY"), "RELAY-Transcription-Session.txt");
		if (file.exists()) file.delete();
	}

	private void confirmClearRadioTranscriptionHistory() {
		new AlertDialog.Builder(this, R.style.Theme_AlertDialog).setTitle(R.string.radio_transcription_clear)
			.setMessage(R.string.radio_transcription_clear_prompt).setNegativeButton(R.string.cancel, null)
			.setPositiveButton(R.string.delete, (d, w) -> {
				radioTranscriptHistory.clear(); radioTranscriptBuffer.setLength(0);
				getPreferences(Context.MODE_PRIVATE).edit().remove("radioTranscriptHistory").apply();
				deleteAutomaticTranscriptionExport();
				if (radioTranscriptionText != null) radioTranscriptionText.setText(R.string.radio_transcription_waiting);
				if (menu != null) { menu.findItem(R.id.action_radio_transcription_recent).setEnabled(false); menu.findItem(R.id.action_radio_transcription_export).setEnabled(false); menu.findItem(R.id.action_radio_transcription_clear).setEnabled(false); }
				setStatus(getString(R.string.radio_transcription_cleared), true);
			}).show();
	}

	private void setRadioTranscriptionEnabled(boolean enabled) {
		if (enabled && recordChannel == 4) {
			setStatus(getString(R.string.spoken_callsign_analytic_unavailable), true);
			return;
		}
		if (enabled && ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
				!= PackageManager.PERMISSION_GRANTED) {
			setStatus(getString(R.string.audio_permission_denied), true);
			return;
		}
		radioTranscriptionEnabled = enabled;
		getPreferences(Context.MODE_PRIVATE).edit().putBoolean("radioTranscriptionEnabled", enabled).apply();
		if (menu != null) menu.findItem(R.id.action_radio_transcription_toggle).setChecked(enabled);
		if (radioTranscriptionPanel != null) radioTranscriptionPanel.setVisibility(enabled ? View.VISIBLE : View.GONE);
		if (enabled) {
			if (radioTranscriptionText != null) radioTranscriptionText.setText(listeningPaused ? R.string.radio_transcription_paused : R.string.radio_transcription_waiting);
			if (listeningPaused) setStatus(getString(R.string.listening_paused), true);
			else startSpokenCallsignRuntime();
		} else {
			radioTranscriptBuffer.setLength(0);
			if (radioTranscriptionText != null) radioTranscriptionText.setText("");
			if (!spokenCallsignEnabled) {
				++spokenRuntimeGeneration;
				spokenCallsignStarting = false;
				if (spokenCallsignProgress != null) {
					if (spokenCallsignProgress.isShowing()) spokenCallsignProgress.dismiss();
					spokenCallsignProgress = null;
				}
				speechAudioBridge = null;
				SpokenCallsignRuntime previous = spokenRuntime;
				spokenRuntime = null;
				if (previous != null) previous.stop();
			}
		}
	}

	private void updateSpeechAudioBridge() {
		if ((!spokenCallsignEnabled && !radioTranscriptionEnabled) || spokenRuntime == null || recordChannel == 4 || listeningPaused) {
			speechAudioBridge = null;
			return;
		}
		try {
			speechAudioBridge = new SpeechAudioBridge(recordRate,
				recordChannel == 0 ? 1 : 2, 16000, recordChannel);
			spokenRuntime.markDiscontinuity();
		} catch (IllegalArgumentException unsupportedInput) {
			speechAudioBridge = null;
			setStatus(getString(R.string.spoken_callsign_input_error), true);
		}
	}

	private void retainNewCwContacts(String decoded) {
		if (!cwAutoRetainContacts || cwContacts == null || decoded == null) return;
		String addition = CwContactBook.newlyAppendedText(lastCwContactScanText, decoded);
		lastCwContactScanText = decoded;
		boolean changed = false;
		for (String token : addition.trim().split("\\s+")) {
			if (CwContactBook.isCandidate(token))
				changed |= cwContacts.retain(token, System.currentTimeMillis());
		}
		if (changed)
			getPreferences(Context.MODE_PRIVATE).edit().putString("cwContacts", cwContacts.serialize()).apply();
	}

	private void confirmClearCwContacts() {
		if (cwContacts == null || cwContacts.size() == 0) {
			setStatus(getString(R.string.cw_contacts_empty), true);
			return;
		}
		new AlertDialog.Builder(this, R.style.Theme_AlertDialog)
			.setTitle(R.string.cw_contacts_clear)
			.setMessage(R.string.cw_contacts_clear_prompt)
			.setNegativeButton(R.string.cancel, null)
			.setPositiveButton(R.string.delete, (dialog, which) -> {
				cwContacts = new CwContactBook("");
				getPreferences(Context.MODE_PRIVATE).edit().remove("cwContacts").apply();
				setStatus(getString(R.string.cw_contacts_cleared), true);
			})
			.show();
	}

	private void showCwContacts() {
		if (cwContacts == null || cwContacts.size() == 0) {
			showTextPage(getString(R.string.cw_contacts), getString(R.string.cw_contacts_empty));
			return;
		}
		List<String> calls = cwContacts.getCallsigns();
		String[] labels = new String[calls.size()];
		SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
		for (int i = 0; i < calls.size(); i++)
			labels[i] = calls.get(i) + "  —  " + format.format(new Date(cwContacts.getLastHeard(calls.get(i))));
		new AlertDialog.Builder(this, R.style.Theme_AlertDialog)
			.setTitle(R.string.cw_contacts)
			.setItems(labels, (dialog, which) -> {
				String call = calls.get(which);
				showTextPage(call, getString(R.string.cw_contact_last_heard,
						format.format(new Date(cwContacts.getLastHeard(call)))));
			})
			.setPositiveButton(R.string.close, null)
			.show();
	}

	private void addCwSettingLabel(LinearLayout panel, int labelResource) {
		TextView label = new TextView(this);
		label.setText(labelResource);
		label.setTextSize(13);
		label.setPadding(0, (int) (8 * getResources().getDisplayMetrics().density), 0, 0);
		panel.addView(label);
	}

	private void showCwIdSettings() {
		LinearLayout panel = new LinearLayout(this);
		panel.setOrientation(LinearLayout.VERTICAL);
		int pad = (int)(16 * getResources().getDisplayMetrics().density);
		panel.setPadding(pad, pad, pad, 0);
		EditText stationId = new EditText(this); stationId.setSingleLine(true); stationId.setHint(R.string.call_sign); stationId.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS); stationId.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(9)}); stationId.setText(cwCallSign == null ? "" : cwCallSign);
		EditText speed = new EditText(this); speed.setSingleLine(true); speed.setInputType(InputType.TYPE_CLASS_NUMBER); speed.setHint(R.string.cw_id_speed); speed.setText(String.valueOf(cwSpeed));
		EditText tone = new EditText(this); tone.setSingleLine(true); tone.setInputType(InputType.TYPE_CLASS_NUMBER); tone.setHint(R.string.cw_id_tone); tone.setText(String.valueOf(cwTone));
		EditText interval = new EditText(this); interval.setSingleLine(true); interval.setInputType(InputType.TYPE_CLASS_NUMBER); interval.setHint(R.string.cw_id_interval); interval.setText(String.valueOf(cwIntervalMinutes));
		CheckBox automatic = new CheckBox(this); automatic.setText(R.string.cw_id_automatic); automatic.setChecked(cwAutoEnabled);
		addCwSettingLabel(panel, R.string.cw_id_station_id);
		panel.addView(stationId);
		addCwSettingLabel(panel, R.string.cw_id_speed_label);
		panel.addView(speed);
		addCwSettingLabel(panel, R.string.cw_id_tone_label);
		panel.addView(tone);
		addCwSettingLabel(panel, R.string.cw_id_interval_label);
		panel.addView(interval);
		panel.addView(automatic);
		new AlertDialog.Builder(this, R.style.Theme_AlertDialog).setTitle(R.string.cw_id_settings).setView(panel)
			.setNegativeButton(R.string.cancel, null)
			.setPositiveButton(R.string.save, (dialog, which) -> {
				int newSpeed, newTone, newInterval;
				String newStationId = stationId.getText().toString().trim().toUpperCase(Locale.US);
				if (newStationId.isEmpty() || newStationId.length() > 9 || !newStationId.matches("[A-Z0-9/]+")) { setStatus(getString(R.string.cw_id_invalid_callsign), true); return; }
				try { newSpeed = Integer.parseInt(speed.getText().toString()); newTone = Integer.parseInt(tone.getText().toString()); newInterval = Integer.parseInt(interval.getText().toString()); }
				catch (NumberFormatException e) { setStatus(getString(R.string.cw_id_invalid_settings), true); return; }
				if (newSpeed < 5 || newSpeed > 40 || newTone < 300 || newTone > 1200 || newInterval < 1 || newInterval > 60) { setStatus(getString(R.string.cw_id_invalid_settings), true); return; }
				cwCallSign = newStationId; cwSpeed = newSpeed; cwTone = newTone; cwIntervalMinutes = newInterval; cwAutoEnabled = automatic.isChecked();
				nextCwIdAt = cwAutoEnabled ? System.currentTimeMillis() + cwIntervalMinutes * 60000L : 0L;
				getPreferences(Context.MODE_PRIVATE).edit().putString("cwCallSign", cwCallSign).putInt("cwSpeed", cwSpeed).putInt("cwTone", cwTone).putInt("cwIntervalMinutes", cwIntervalMinutes).putBoolean("cwAutoEnabled", cwAutoEnabled).putLong("nextCwIdAt", nextCwIdAt).apply();
			}).show();
	}

	private void setInputType(ViewGroup np, int it) {
		int count = np.getChildCount();
		for (int i = 0; i < count; i++) {
			final View child = np.getChildAt(i);
			if (child instanceof ViewGroup) {
				setInputType((ViewGroup) child, it);
			} else if (child instanceof EditText) {
				EditText et = (EditText) child;
				et.setInputType(it);
				break;
			}
		}
	}

	private String[] carrierValues(int minCarrierFrequency, int maxCarrierFrequency) {
		int count = (maxCarrierFrequency - minCarrierFrequency) / 50 + 1;
		String[] values = new String[count];
		for (int i = 0; i < count; ++i)
			values[i] = String.format(Locale.US, "%d", i * 50 + minCarrierFrequency);
		return values;
	}

	private void setCarrierFrequency() {
		View view = getLayoutInflater().inflate(R.layout.carrier_frequency, null);
		NumberPicker picker = view.findViewById(R.id.carrier);
		int bandWidth = 1600;
		int maxCarrierFrequency = ultrasonicEnabled ? (outputRate - bandWidth) / 2 : 3000;
		int minCarrierFrequency = outputChannel == 4 ? -maxCarrierFrequency : 1000;
		if (carrierFrequency < minCarrierFrequency || carrierFrequency > maxCarrierFrequency)
			carrierFrequency = 1500;
		picker.setMinValue(0);
		picker.setDisplayedValues(null);
		picker.setMaxValue((maxCarrierFrequency - minCarrierFrequency) / 50);
		picker.setValue((carrierFrequency - minCarrierFrequency) / 50);
		picker.setDisplayedValues(carrierValues(minCarrierFrequency, maxCarrierFrequency));
		setInputType(picker, InputType.TYPE_CLASS_NUMBER);
		AlertDialog.Builder builder = new AlertDialog.Builder(this, R.style.Theme_AlertDialog);
		builder.setTitle(R.string.carrier_frequency);
		builder.setView(view);
		builder.setNegativeButton(R.string.cancel, null);
		builder.setPositiveButton(R.string.okay, (dialogInterface, i) -> carrierFrequency = picker.getValue() * 50 + minCarrierFrequency);
		builder.show();
	}

	private void editCallSign() {
		View view = getLayoutInflater().inflate(R.layout.call_sign, null);
		EditText edit = view.findViewById(R.id.call);
		CheckBox openMode = view.findViewById(R.id.call_open_mode);
		edit.setText(callSign);
		openMode.setChecked(callSignOpenMode);
		AlertDialog dialog = new AlertDialog.Builder(this, R.style.Theme_AlertDialog)
			.setTitle(R.string.call_sign)
			.setView(view)
			.setNegativeButton(R.string.cancel, null)
			.setPositiveButton(R.string.okay, null)
			.create();
		dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
			String candidate = edit.getText().toString().trim().toUpperCase(Locale.US);
			boolean allowOpen = openMode.isChecked();
			if (!CallsignPolicy.isValid(candidate, allowOpen)) {
				edit.setError(getString(allowOpen ? R.string.callsign_policy_invalid_open : R.string.callsign_policy_invalid_fcc));
				return;
			}
			callSign = candidate;
			callSignOpenMode = allowOpen;
			storeSettings();
			dialog.dismiss();
		}));
		dialog.show();
	}

	private void showTextPage(String title, String message) {
		android.widget.TextView content = new android.widget.TextView(this);
		int padding = (int) (20 * getResources().getDisplayMetrics().density);
		content.setPadding(padding, padding, padding, padding);
		content.setText(message);
		content.setTextSize(14);
		content.setAutoLinkMask(android.text.util.Linkify.WEB_URLS);
		content.setMovementMethod(android.text.method.LinkMovementMethod.getInstance());
		content.setTextIsSelectable(true);
		android.widget.ScrollView scroll = new android.widget.ScrollView(this);
		scroll.addView(content);
		new AlertDialog.Builder(this, R.style.Theme_AlertDialog)
			.setNeutralButton(R.string.close, null)
			.setTitle(title)
			.setView(scroll)
			.show();
	}

	private void openCallsignRecordInBrowser(OpenCallbookLookup.Result result) {
		try {
			startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(result.fccUrl)));
		} catch (android.content.ActivityNotFoundException e) {
			showCallsignIdCard(result);
		}
	}

	private void showCallsignIdCard(OpenCallbookLookup.Result result) {
		android.widget.LinearLayout card = new android.widget.LinearLayout(this);
		card.setOrientation(android.widget.LinearLayout.VERTICAL);
		int pad = (int) (20 * getResources().getDisplayMetrics().density);
		card.setPadding(pad, pad, pad, pad);
		android.graphics.drawable.GradientDrawable background = new android.graphics.drawable.GradientDrawable();
		background.setColor(Color.rgb(29, 39, 51));
		background.setCornerRadius(18 * getResources().getDisplayMetrics().density);
		background.setStroke((int) (1 * getResources().getDisplayMetrics().density), Color.rgb(93, 117, 139));
		card.setBackground(background);

		android.widget.TextView brand = new android.widget.TextView(this);
		brand.setText("RELAY  /  CALLSIGN RECORD");
		brand.setTextColor(Color.rgb(145, 190, 220));
		brand.setTextSize(12);
		brand.setLetterSpacing(0.08f);
		card.addView(brand);

		android.widget.TextView call = new android.widget.TextView(this);
		call.setText(result.callsign);
		call.setTextColor(Color.WHITE);
		call.setTextSize(30);
		call.setTypeface(null, android.graphics.Typeface.BOLD);
		call.setPadding(0, pad / 2, 0, pad / 2);
		card.addView(call);
		addCallsignCardField(card, getString(R.string.callsign_lookup_name), result.licenseeName);
		addCallsignCardField(card, getString(R.string.callsign_lookup_status), result.status);
		addCallsignCardField(card, getString(R.string.callsign_lookup_service), result.service);
		addCallsignCardField(card, getString(R.string.callsign_lookup_expiration), result.expirationDate);

		android.widget.TextView note = new android.widget.TextView(this);
		note.setText(getString(R.string.callsign_lookup_not_verified));
		note.setTextColor(Color.LTGRAY);
		note.setTextSize(12);
		note.setPadding(0, pad, 0, 0);
		card.addView(note);

		new AlertDialog.Builder(this, R.style.Theme_AlertDialog)
			.setTitle(R.string.callsign_lookup_result_title)
			.setView(card)
			.setPositiveButton(R.string.callsign_lookup_fcc_verify, (d, which) -> openCallsignRecordInBrowser(result))
			.setNegativeButton(R.string.callsign_lookup_close, null)
			.show();
	}

	private void addCallsignCardField(android.widget.LinearLayout card, String label, String rawValue) {
		android.widget.TextView field = new android.widget.TextView(this);
		String value = rawValue == null || rawValue.trim().isEmpty()
				? getString(R.string.callsign_lookup_unknown) : rawValue.trim();
		field.setText(label.toUpperCase(Locale.US) + "\n" + value);
		field.setTextColor(Color.WHITE);
		field.setTextSize(15);
		field.setPadding(0, 0, 0, 12);
		card.addView(field);
	}

	@Override
	protected void onResume() {
		activityResumed = true;
		updateStopTransmissionButton();
		registerAudioDeviceCallback();
		registerUsbPttReceiver();
		reconnectSavedUsbPttDevice();
		applyAudioDeviceRoutes(false);
		if (cwTimer != null) {
			handler.removeCallbacks(cwTimer);
			handler.post(cwTimer);
		}
		markSpeechAudioDiscontinuity();
		// The user can grant microphone access from Android Settings while RELAY
		// is backgrounded. In that case no permission callback is delivered;
		// recreate the recorder here before the normal receive/control resume.
		boolean microphoneGranted = ContextCompat.checkSelfPermission(this,
				Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
		if (microphoneGranted && audioRecord == null)
			initAudioRecord(false);
		// A permission grant made in Android Settings does not invoke
		// onRequestPermissionsResult(). Restore the saved speech feature here
		// as well, once the receive recorder is available.
		if (microphoneGranted && audioRecord != null
				&& (spokenCallsignEnabled || radioTranscriptionEnabled) && !listeningPaused && recordChannel != 4)
			startSpokenCallsignRuntime();
		if (!modemTxBusy && cwAudioTrack == null) resumeListeningOrControl();
		scheduleDeliveryRetryCheck(1000L);
		super.onResume();
	}

	private boolean hasReachedPlaybackMarker(AudioTrack track) {
		if (txMarkerReached) return true;
		if (!txDrainPending || track == null) return false;
		return AudioFrameMarker.hasReached(track.getPlaybackHeadPosition(), (int) txFramesWritten);
	}

	@Override
	protected void onPause() {
		activityResumed = false;
		releaseExternalPtt();
		if (usbPttController != null) usbPttController.close(pttMode, pttActiveHigh);
		unregisterUsbPttReceiver();
		unregisterAudioDeviceCallback();
		// Drain any in-flight AudioRecord callback before inspecting TX state.
		// Otherwise a callback can start a Parrot repeat after the interruption
		// checks below have already run.
		stopListening();
		markSpeechAudioDiscontinuity();
		// Read decoder state only after stopListening() drains the callback lock;
		// the final callback may have entered STATUS_SYNC while pause was waiting.
		boolean interruptedDecode = decoderBusy;
		// The decoder callback may have completed and queued its main-thread
		// handoff immediately before stopListening() acquired the callback lock.
		// Cancel that handoff as well as the later delayed-repeat stage.
		if (repeaterHandoff != null) {
			handler.removeCallbacks(repeaterHandoff);
			repeaterHandoff = null;
		}
		// A backgrounded decoder cannot finish its frame. Recreate its native
		// state if a frame was in progress so stale symbols cannot leak into the
		// next receive session.
		if (interruptedDecode) {
			destroyDecoder();
			if (createDecoder(recordRate)) ultrasonicDecoder(ultrasonicEnabled);
			else setStatus(getString(R.string.heap_error));
		}
		decoderBusy = false;
		if (deliveryRetryTimer != null) handler.removeCallbacks(deliveryRetryTimer);
		deliveryRetryScheduledAtUptime = 0L;
		if (cwTimer != null) handler.removeCallbacks(cwTimer);
		// Location is only needed while the composer is active; don't retain an
		// outstanding request when the app is backgrounded.
		if (locationListener != null) {
			LocationManager manager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
			stopLocationRequest(manager);
		}
		// A delayed parrot transmission must never begin after the app leaves
		// the foreground. Discard its prepared audio and resume listening later.
		if (repeaterStart != null) {
			handler.removeCallbacks(repeaterStart);
			repeaterStart = null;
		}
		// The marker callback may already be queued behind this lifecycle event.
		// Inspect the playback head so a fully played packet is not mislabeled
		// as interrupted merely because its callback has not run yet.
		if (modemTxBusy && hasReachedPlaybackMarker(audioTrack)) {
			try {
				if (audioTrack.getPlayState() == AudioTrack.PLAYSTATE_PLAYING) audioTrack.stop();
			} catch (IllegalStateException ignored) { }
			finishModemTransmission();
		}
		// Stop any modem transmission when leaving the foreground, not just a
		// delayed Parrot start. A partially sent repeat must be eligible again.
		if (modemTxBusy) {
			releaseExternalPtt();
			if (repeaterTransmissionActive) {
				repeaterDuplicateCache.forget(stagedCall, payload);
				addLine(new String(stagedCall).trim(), getString(R.string.repeater_transmission_interrupted));
			} else if (pendingTxControl && pendingTxPacket != null) {
				pendingControlPackets.offerFirst(pendingTxPacket);
				persistControlPacketQueue();
			} else if (pendingTxRequestAck && pendingTxMessageId != null) {
				deliveryTracker.initialTransmissionFailed(pendingTxMessageId, System.currentTimeMillis());
				persistDeliveryTracker();
				if (pendingTxText != null && !pendingTxText.isEmpty())
					draftText = pendingTxText;
				addLine(callSign == null ? "" : callSign.trim(), getString(R.string.transmission_interrupted));
			} else {
				if (pendingTxText != null && !pendingTxText.isEmpty())
					draftText = pendingTxText;
				addLine(callSign == null ? "" : callSign.trim(), getString(R.string.transmission_interrupted));
			}
			pendingTxText = null;
			if (pendingTxRetryId != null) {
				deliveryTracker.retryTransmissionFailed(pendingTxRetryId, System.currentTimeMillis());
				persistDeliveryTracker();
			}
			pendingTxPacket = null;
			pendingTxDestination = null;
			pendingTxMessageId = null;
			pendingTxRequestAck = false;
			pendingTxControl = false;
			pendingTxRetryId = null;
			txDrainPending = false;
			repeaterTransmissionActive = false;
			modemTxBusy = false;
			if (audioTrack != null) {
				try {
					if (audioTrack.getPlayState() == AudioTrack.PLAYSTATE_PLAYING)
						audioTrack.stop();
					audioTrack.flush();
				} catch (IllegalStateException ignored) { }
			}
		}
		// Retry records that were due but not yet transmitted must not consume an attempt.
		while (!pendingRetries.isEmpty()) {
			RelayDeliveryTracker.Retry retry = pendingRetries.removeFirst();
			deliveryTracker.retryTransmissionFailed(retry.messageId, System.currentTimeMillis());
		}
		if (!pendingControlPackets.isEmpty())
			controlPacketsReadyAt = System.currentTimeMillis() + ACK_TURNAROUND_DELAY_MS;
		persistControlPacketQueue();
		persistDeliveryTracker();
		// A CW ID is a transmission too: stop it when leaving the foreground.
		// Preserve a manual request for the next resume. An automatic ID remains
		// due because its next-run time is advanced only after a completed ID.
		if (cwAudioTrack != null) {
			// The playback marker may have been reached while its callback waits
			// behind this lifecycle event. Do not requeue a completed manual ID.
			stopCwForInterruption();
		}
		storeSettings();
		super.onPause();
	}

	@Override
	protected void onDestroy() {
		releaseExternalPtt();
		if (usbPttController != null) usbPttController.close(pttMode, pttActiveHigh);
		unregisterUsbPttReceiver();
 synchronized (recordListener) {

		if (handler != null) {
			if (statusTimer != null) handler.removeCallbacks(statusTimer);
			if (cwTimer != null) handler.removeCallbacks(cwTimer);
			if (deliveryRetryTimer != null) handler.removeCallbacks(deliveryRetryTimer);
			deliveryRetryScheduledAtUptime = 0L;
			if (repeaterStart != null) handler.removeCallbacks(repeaterStart);
		}
		repeaterStart = null;
		++spokenRuntimeGeneration;
		spokenCallsignEnabled = false;
		spokenCallsignStarting = false;
		if (spokenCallsignProgress != null) {
			if (spokenCallsignProgress.isShowing()) spokenCallsignProgress.dismiss();
			spokenCallsignProgress = null;
		}
		speechAudioBridge = null;
		SpokenCallsignRuntime speechAtDestroy = spokenRuntime;
		SpokenCallsignRuntime speechAwaitingDestroy;
		// Mark teardown and take ownership of any pending worker atomically
		// with the background thread's runtime-publication step.
		synchronized (spokenRuntimeLifecycleLock) {
			spokenActivityDestroyed = true;
			speechAwaitingDestroy = spokenRuntimeAwaitingShutdown;
			spokenRuntimeAwaitingShutdown = null;
		}
		spokenRuntime = null;
		if (speechAtDestroy != null) speechAtDestroy.stop();
		// A runtime can have started its worker but still be waiting for the
		// main-thread adoption callback. Destroying the Activity must stop that
		// worker too; the callback may never run after the Activity is gone.
		if (speechAwaitingDestroy != null && speechAwaitingDestroy != speechAtDestroy)
			speechAwaitingDestroy.stop();
		speechExecutor.shutdownNow();
		callsignLookupExecutor.shutdownNow();
		if (repeaterHandoff != null) {
			handler.removeCallbacks(repeaterHandoff);
			repeaterHandoff = null;
		}
		if (cwAudioTrack != null) {
			try { if (cwAudioTrack.getPlayState() == AudioTrack.PLAYSTATE_PLAYING) cwAudioTrack.stop(); } catch (Exception ignored) { }
			cwAudioTrack.release();
			cwAudioTrack = null;
		}
		if (audioRecord != null) {
			try { if (audioRecord.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) audioRecord.stop(); } catch (Exception ignored) { }
			audioRecord.release();
			audioRecord = null;
		}
		if (audioTrack != null) {
			try { if (audioTrack.getPlayState() == AudioTrack.PLAYSTATE_PLAYING) audioTrack.stop(); } catch (Exception ignored) { }
			audioTrack.release();
			audioTrack = null;
		}
		destroyEncoder();
		destroyDecoder();
		if (audioCallbackThread != null) {
			audioCallbackThread.quitSafely();
			audioCallbackThread = null;
			audioCallbackHandler = null;
		}
		super.onDestroy();
	
 }
}
}
