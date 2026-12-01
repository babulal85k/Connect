package com.connect.chat.data.webrtc

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.connect.chat.data.firebase.FirebaseRelayManager
import com.connect.chat.data.local.LocalChatRepository
import com.connect.chat.data.local.models.CallDirection
import com.connect.chat.data.local.models.CallType
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.ChildEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule
import java.util.UUID

enum class CallState {
    IDLE,
    DIALING,
    RINGING,
    CONNECTED,
    ENDED
}

data class CallSession(
    val callId: String,
    val contactId: String,
    val contactName: String,
    val callType: CallType,
    val isIncoming: Boolean,
    val callState: CallState = CallState.DIALING,
    val durationSeconds: Int = 0,
    val isMuted: Boolean = false,
    val isVideoEnabled: Boolean = true,
    val isFrontCamera: Boolean = true,
    val isSpeakerOn: Boolean = true
)

/**
 * WebRtcCallManager manages real-time 1-on-1 audio and video calling
 * using WebRTC and Firebase Realtime signaling for SDP/ICE exchange.
 */
class WebRtcCallManager(
    private val context: Context,
    private val repository: LocalChatRepository,
    private val relayManager: FirebaseRelayManager,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.Main)
) {
    private val TAG = "WebRtcCallManager"

    val eglBase: EglBase by lazy { EglBase.create() }

    private var peerConnectionFactory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var localAudioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var localVideoSource: VideoSource? = null
    private var localVideoTrack: VideoTrack? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var previousAudioMode: Int? = null

    private val _currentCall = MutableStateFlow<CallSession?>(null)
    val currentCall = _currentCall.asStateFlow()

    private val _localVideoTrackFlow = MutableStateFlow<VideoTrack?>(null)
    val localVideoTrackFlow = _localVideoTrackFlow.asStateFlow()

    private val _remoteVideoTrackFlow = MutableStateFlow<VideoTrack?>(null)
    val remoteVideoTrackFlow = _remoteVideoTrackFlow.asStateFlow()

    private var timerJob: Job? = null
    private var activeCallRef: DatabaseReference? = null
    private var callValueListener: ValueEventListener? = null
    private var remoteIceListener: ChildEventListener? = null
    private var remoteIceRef: DatabaseReference? = null

    @Volatile
    private var hasSetRemoteDescription = false
    private val pendingRemoteIceCandidates = mutableListOf<IceCandidate>()

    init {
        initializePeerConnectionFactory()
    }

    private fun initializePeerConnectionFactory() {
        try {
            val options = PeerConnectionFactory.InitializationOptions.builder(context)
                .setEnableInternalTracer(false)
                .createInitializationOptions()
            PeerConnectionFactory.initialize(options)

            val audioDeviceModule = JavaAudioDeviceModule.builder(context)
                .setUseHardwareAcousticEchoCanceler(true)
                .setUseHardwareNoiseSuppressor(true)
                .createAudioDeviceModule()

            val encoderFactory = DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true)
            val decoderFactory = DefaultVideoDecoderFactory(eglBase.eglBaseContext)

            peerConnectionFactory = PeerConnectionFactory.builder()
                .setAudioDeviceModule(audioDeviceModule)
                .setVideoEncoderFactory(encoderFactory)
                .setVideoDecoderFactory(decoderFactory)
                .createPeerConnectionFactory()

            audioDeviceModule.release()
        } catch (e: Throwable) {
            Log.w(TAG, "WebRTC initialization warning: ${e.message}")
        }
    }

    private fun configureAudioRouting(speakerOn: Boolean) {
        try {
            audioManager?.let { am ->
                if (previousAudioMode == null) {
                    previousAudioMode = am.mode
                }
                am.mode = AudioManager.MODE_IN_COMMUNICATION
                am.isMicrophoneMute = false
                am.isSpeakerphoneOn = speakerOn
            }
        } catch (e: Exception) {
            Log.w(TAG, "Audio routing setup warning: ${e.message}")
        }
    }

    private fun restoreAudioRouting() {
        try {
            audioManager?.let { am ->
                am.isSpeakerphoneOn = false
                am.isMicrophoneMute = false
                am.mode = previousAudioMode ?: AudioManager.MODE_NORMAL
                previousAudioMode = null
            }
        } catch (e: Exception) {
            Log.w(TAG, "Audio routing restore warning: ${e.message}")
        }
    }

    fun startCall(
        contactId: String,
        contactName: String,
        @Suppress("UNUSED_PARAMETER") contactAvatarSeed: String,
        callType: CallType
    ) {
        // Reset any previous lingering call state before starting a new one
        if (_currentCall.value != null) {
            cleanupWebRtc()
            detachSignalingListeners()
            timerJob?.cancel()
            timerJob = null
        }

        val callId = "call_" + UUID.randomUUID().toString().substring(0, 8)
        hasSetRemoteDescription = false
        synchronized(pendingRemoteIceCandidates) {
            pendingRemoteIceCandidates.clear()
        }

        val defaultSpeaker = callType == CallType.VIDEO
        val session = CallSession(
            callId = callId,
            contactId = contactId,
            contactName = contactName,
            callType = callType,
            isIncoming = false,
            callState = CallState.DIALING,
            isVideoEnabled = callType == CallType.VIDEO,
            isSpeakerOn = defaultSpeaker
        )
        _currentCall.value = session

        configureAudioRouting(defaultSpeaker)
        setupMediaTracks(callType)

        val isDemoContact = contactId in setOf("c_sarah", "c_alex", "c_connect_team")

        if (isDemoContact) {
            setupPeerConnection(callId, isCaller = true, sendSignaling = false)
            scope.launch {
                delay(2500)
                if (_currentCall.value?.callId == callId && _currentCall.value?.callState == CallState.DIALING) {
                    _currentCall.value = _currentCall.value?.copy(callState = CallState.CONNECTED)
                    startTimer()
                }
            }
            return
        }

        // CRITICAL: Create the Firebase /calls/{callId} document FIRST so security rules allow
        // reading /calls/{callId} and writing offer + callerCandidates without PERMISSION_DENIED.
        scope.launch {
            try {
                val callsRef = withContext(Dispatchers.IO) {
                    relayManager.ensureCallsReference()
                }
                if (callsRef == null) {
                    Log.w(TAG, "Calls reference unavailable")
                    endCall(remoteInitiated = true)
                    return@launch
                }

                val callerUid = FirebaseAuth.getInstance().currentUser?.uid
                    ?: relayManager.getAuthenticatedUserId().takeIf { it.isNotBlank() }
                    ?: withContext(Dispatchers.IO) { repository.getCurrentUser().id }

                val user = withContext(Dispatchers.IO) { repository.getCurrentUser() }
                val callData = mapOf(
                    "callId" to callId,
                    "callerId" to callerUid,
                    "callerName" to user.name.ifBlank { "Connect User" },
                    "callerHandle" to user.phoneOrHandle.ifBlank { callerUid },
                    "calleeId" to contactId,
                    "callType" to callType.name,
                    "status" to "RINGING",
                    "timestamp" to System.currentTimeMillis()
                )

                withContext(Dispatchers.IO) {
                    callsRef.child(callId).setValue(callData).await()
                }

                // If user cancelled while waiting for Firebase write, clean up and exit
                if (_currentCall.value?.callId != callId) {
                    withContext(Dispatchers.IO) {
                        runCatching { callsRef.child(callId).removeValue().await() }
                    }
                    return@launch
                }

                observeCallSignaling(callId, isCaller = true)
                setupPeerConnection(callId, isCaller = true, sendSignaling = true)
            } catch (e: Exception) {
                Log.w(TAG, "Firebase call signaling start error: ${e.message}")
                if (_currentCall.value?.callId == callId) {
                    endCall(remoteInitiated = true)
                }
            }
        }
    }

    fun acceptIncomingCall(
        callId: String,
        callerId: String,
        callerName: String,
        callType: CallType
    ) {
        if (_currentCall.value != null) {
            cleanupWebRtc()
            detachSignalingListeners()
            timerJob?.cancel()
            timerJob = null
        }

        hasSetRemoteDescription = false
        synchronized(pendingRemoteIceCandidates) {
            pendingRemoteIceCandidates.clear()
        }

        val defaultSpeaker = callType == CallType.VIDEO
        val session = CallSession(
            callId = callId,
            contactId = callerId,
            contactName = callerName,
            callType = callType,
            isIncoming = true,
            callState = CallState.CONNECTED,
            isVideoEnabled = callType == CallType.VIDEO,
            isSpeakerOn = defaultSpeaker
        )
        _currentCall.value = session
        relayManager.dismissIncomingCall()
        if (com.connect.chat.ConnectApp.isInitialized) {
            com.connect.chat.ConnectApp.instance.notificationManager.dismissIncomingCallAlert()
        }

        configureAudioRouting(defaultSpeaker)
        setupMediaTracks(callType)
        setupPeerConnection(callId, isCaller = false, sendSignaling = true)
        observeCallSignaling(callId, isCaller = false)
        startTimer()

        val callsRef = relayManager.ensureCallsReference()
        scope.launch(Dispatchers.IO) {
            try {
                callsRef?.child(callId)?.child("status")?.setValue("ACCEPTED")?.await()
            } catch (e: Exception) {
                Log.w(TAG, "Signal accept error: ${e.message}")
            }
        }
    }

    fun declineIncomingCall(callId: String) {
        relayManager.dismissIncomingCall()
        if (com.connect.chat.ConnectApp.isInitialized) {
            com.connect.chat.ConnectApp.instance.notificationManager.dismissIncomingCallAlert()
        }
        scope.launch(Dispatchers.IO) {
            try {
                val callsRef = relayManager.ensureCallsReference()
                callsRef?.child(callId)?.child("status")?.setValue("DECLINED")?.await()
                delay(800)
                callsRef?.child(callId)?.removeValue()
            } catch (e: Exception) {
                Log.w(TAG, "Decline call signaling error: ${e.message}")
            }
        }
    }

    private fun observeCallSignaling(callId: String, isCaller: Boolean) {
        val callRef = relayManager.ensureCallsReference()?.child(callId) ?: return
        activeCallRef = callRef

        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!snapshot.exists()) return
                val status = snapshot.child("status").getValue(String::class.java)
                if (status == "ENDED" || status == "DECLINED") {
                    if (_currentCall.value?.callId == callId) {
                        endCall(remoteInitiated = true)
                    }
                    return
                }
                if (status == "ACCEPTED" && _currentCall.value?.callState == CallState.DIALING) {
                    _currentCall.value = _currentCall.value?.copy(callState = CallState.CONNECTED)
                    startTimer()
                }

                if (isCaller) {
                    val answerSnap = snapshot.child("answer")
                    val sdp = answerSnap.child("sdp").getValue(String::class.java)
                    if (!sdp.isNullOrBlank() && !hasSetRemoteDescription) {
                        val answerSdp = SessionDescription(SessionDescription.Type.ANSWER, sdp)
                        peerConnection?.setRemoteDescription(object : SdpObserver {
                            override fun onCreateSuccess(p0: SessionDescription?) {}
                            override fun onSetSuccess() {
                                onRemoteDescriptionApplied()
                            }
                            override fun onCreateFailure(err: String?) {
                                Log.w(TAG, "Set remote answer failed: $err")
                            }
                            override fun onSetFailure(err: String?) {
                                Log.w(TAG, "Set remote answer failed: $err")
                            }
                        }, answerSdp)
                    }
                } else {
                    val offerSnap = snapshot.child("offer")
                    val sdp = offerSnap.child("sdp").getValue(String::class.java)
                    if (!sdp.isNullOrBlank() && !hasSetRemoteDescription) {
                        val offerSdp = SessionDescription(SessionDescription.Type.OFFER, sdp)
                        peerConnection?.setRemoteDescription(object : SdpObserver {
                            override fun onCreateSuccess(p0: SessionDescription?) {}
                            override fun onSetSuccess() {
                                onRemoteDescriptionApplied()
                                createAndPublishAnswer(callRef)
                            }
                            override fun onCreateFailure(err: String?) {
                                Log.w(TAG, "Set remote offer failed: $err")
                            }
                            override fun onSetFailure(err: String?) {
                                Log.w(TAG, "Set remote offer failed: $err")
                            }
                        }, offerSdp)
                    }
                }
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "Call signaling listener cancelled: ${error.message}")
            }
        }
        callValueListener = listener
        callRef.addValueEventListener(listener)

        val remoteCandidatePath = if (isCaller) "calleeCandidates" else "callerCandidates"
        val candidatesRef = callRef.child(remoteCandidatePath)
        remoteIceRef = candidatesRef
        val iceListener = object : ChildEventListener {
            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                val sdp = snapshot.child("sdp").getValue(String::class.java) ?: return
                val sdpMid = snapshot.child("sdpMid").getValue(String::class.java) ?: ""
                val mLineIndex = snapshot.child("sdpMLineIndex").getValue(Int::class.java) ?: 0
                val candidate = IceCandidate(sdpMid, mLineIndex, sdp)
                synchronized(pendingRemoteIceCandidates) {
                    if (hasSetRemoteDescription) {
                        peerConnection?.addIceCandidate(candidate)
                    } else {
                        pendingRemoteIceCandidates.add(candidate)
                    }
                }
            }
            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) {}
            override fun onChildRemoved(snapshot: DataSnapshot) {}
            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) {}
            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "Remote ICE listener cancelled: ${error.message}")
            }
        }
        remoteIceListener = iceListener
        candidatesRef.addChildEventListener(iceListener)
    }

    private fun onRemoteDescriptionApplied() {
        synchronized(pendingRemoteIceCandidates) {
            hasSetRemoteDescription = true
            pendingRemoteIceCandidates.forEach { candidate ->
                peerConnection?.addIceCandidate(candidate)
            }
            pendingRemoteIceCandidates.clear()
        }
    }

    private fun createAndPublishAnswer(callRef: DatabaseReference) {
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
        }
        peerConnection?.createAnswer(object : SdpObserver {
            override fun onCreateSuccess(desc: SessionDescription?) {
                desc?.let { sdp ->
                    peerConnection?.setLocalDescription(object : SdpObserver {
                        override fun onCreateSuccess(p0: SessionDescription?) {}
                        override fun onSetSuccess() {
                            val sdpMap = mapOf("type" to sdp.type.canonicalForm(), "sdp" to sdp.description)
                            callRef.child("answer").setValue(sdpMap)
                        }
                        override fun onCreateFailure(err: String?) {
                            Log.w(TAG, "Set local answer failed: $err")
                        }
                        override fun onSetFailure(err: String?) {
                            Log.w(TAG, "Set local answer failed: $err")
                        }
                    }, sdp)
                }
            }
            override fun onSetSuccess() {}
            override fun onCreateFailure(err: String?) {
                Log.w(TAG, "Create answer failed: $err")
            }
            override fun onSetFailure(err: String?) {}
        }, constraints)
    }

    fun endCall(remoteInitiated: Boolean = false) {
        val session = _currentCall.value
        timerJob?.cancel()
        timerJob = null
        detachSignalingListeners()

        if (session != null) {
            _currentCall.value = session.copy(callState = CallState.ENDED)

            // Save call record to local SQLite database (device-only)
            scope.launch(Dispatchers.IO) {
                repository.recordCall(
                    contactId = session.contactId,
                    contactName = session.contactName,
                    contactAvatarSeed = session.contactId,
                    callType = session.callType,
                    direction = if (session.isIncoming) CallDirection.INCOMING else CallDirection.OUTGOING,
                    durationSeconds = session.durationSeconds
                )

                if (!remoteInitiated) {
                    try {
                        val callsRef = relayManager.ensureCallsReference()
                        callsRef?.child(session.callId)?.child("status")?.setValue("ENDED")?.await()
                        delay(1000)
                        callsRef?.child(session.callId)?.removeValue()
                    } catch (e: Exception) {
                        Log.w(TAG, "Call cleanup error: ${e.message}")
                    }
                }
            }
        }

        cleanupWebRtc()
        scope.launch {
            delay(400)
            if (_currentCall.value?.callState == CallState.ENDED) {
                _currentCall.value = null
            }
        }
    }

    private fun detachSignalingListeners() {
        try {
            callValueListener?.let { activeCallRef?.removeEventListener(it) }
            remoteIceListener?.let { remoteIceRef?.removeEventListener(it) }
        } catch (_: Exception) {}
        callValueListener = null
        remoteIceListener = null
        activeCallRef = null
        remoteIceRef = null
    }

    fun retryMediaTracksIfPermitted() {
        val session = _currentCall.value ?: return
        val needsAudio = localAudioTrack == null
        val needsVideo = session.callType == CallType.VIDEO && localVideoTrack == null
        if (!needsAudio && !needsVideo) return
        setupMediaTracks(session.callType)
        if (needsAudio) {
            localAudioTrack?.let { peerConnection?.addTrack(it, listOf("ARDAMS")) }
        }
        if (needsVideo) {
            localVideoTrack?.let { peerConnection?.addTrack(it, listOf("ARDAMS")) }
        }
    }

    private fun setupMediaTracks(callType: CallType) {
        try {
            val pcf = peerConnectionFactory ?: return
            val hasMic = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            val hasCamera = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED

            // Audio Track
            if (hasMic && localAudioTrack == null) {
                val audioConstraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
                }
                val audioSource = pcf.createAudioSource(audioConstraints)
                localAudioSource = audioSource
                localAudioTrack = pcf.createAudioTrack("ARDAMSa0", audioSource)
                localAudioTrack?.setEnabled(true)
            } else if (!hasMic) {
                Log.w(TAG, "RECORD_AUDIO permission not granted yet; audio capture skipped.")
            }

            // Video Track (if VIDEO call)
            if (callType == CallType.VIDEO && hasCamera && localVideoTrack == null) {
                val (capturer, width, height, fps) = createCameraCapturerWithFormat()
                videoCapturer = capturer
                if (capturer != null) {
                    surfaceTextureHelper = SurfaceTextureHelper.create("WebRtcCaptureThread", eglBase.eglBaseContext)
                    val videoSource = pcf.createVideoSource(capturer.isScreencast)
                    localVideoSource = videoSource
                    capturer.initialize(surfaceTextureHelper, context, videoSource.capturerObserver)
                    capturer.startCapture(width, height, fps)

                    localVideoTrack = pcf.createVideoTrack("ARDAMSv0", videoSource)
                    localVideoTrack?.setEnabled(true)
                    _localVideoTrackFlow.value = localVideoTrack
                }
            } else if (callType == CallType.VIDEO && !hasCamera) {
                Log.w(TAG, "CAMERA permission not granted yet; camera capture skipped.")
            }
        } catch (e: Throwable) {
            Log.w(TAG, "Hardware media track capture warning: ${e.message}")
        }
    }

    private data class CapturerSelection(
        val capturer: CameraVideoCapturer?,
        val width: Int,
        val height: Int,
        val fps: Int
    )

    private fun createCameraCapturerWithFormat(): CapturerSelection {
        val enumerator = Camera2Enumerator(context)
        val deviceNames = enumerator.deviceNames
        val preferredOrder = deviceNames.filter { enumerator.isFrontFacing(it) } +
            deviceNames.filter { !enumerator.isFrontFacing(it) }

        for (deviceName in preferredOrder) {
            val capturer = enumerator.createCapturer(deviceName, null) ?: continue
            val formats = runCatching { enumerator.getSupportedFormats(deviceName) }.getOrNull().orEmpty()
            val chosen = formats.firstOrNull { it.width == 1280 && it.height == 720 }
                ?: formats.firstOrNull { it.width == 640 && it.height == 480 }
                ?: formats.firstOrNull()
            val width = chosen?.width ?: 640
            val height = chosen?.height ?: 480
            val maxFps = chosen?.framerate?.max?.let { maxRate ->
                if (maxRate > 1000) maxRate / 1000 else maxRate
            } ?: 30
            val fps = maxFps.coerceIn(15, 30)
            return CapturerSelection(capturer, width, height, fps)
        }
        return CapturerSelection(null, 640, 480, 30)
    }

    private fun setupPeerConnection(callId: String, isCaller: Boolean, sendSignaling: Boolean) {
        val pcf = peerConnectionFactory ?: return

        val iceServers = listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun3.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun4.l.google.com:19302").createIceServer()
        )

        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            iceCandidatePoolSize = 4
        }

        peerConnection = pcf.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onIceCandidate(candidate: IceCandidate?) {
                if (candidate != null && sendSignaling) {
                    val callsRef = relayManager.ensureCallsReference()
                    val candidateMap = mapOf(
                        "sdp" to candidate.sdp,
                        "sdpMid" to candidate.sdpMid,
                        "sdpMLineIndex" to candidate.sdpMLineIndex
                    )
                    val target = if (isCaller) "callerCandidates" else "calleeCandidates"
                    callsRef?.child(callId)?.child(target)?.push()?.setValue(candidateMap)
                }
            }

            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
            override fun onSignalingChange(state: PeerConnection.SignalingState?) {}
            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                Log.d(TAG, "ICE state: $state")
                if (state == PeerConnection.IceConnectionState.CONNECTED ||
                    state == PeerConnection.IceConnectionState.COMPLETED
                ) {
                    val cur = _currentCall.value
                    if (cur != null && cur.callState != CallState.CONNECTED) {
                        _currentCall.value = cur.copy(callState = CallState.CONNECTED)
                        scope.launch { startTimer() }
                    }
                }
            }
            override fun onIceConnectionReceivingChange(receiving: Boolean) {}
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}
            override fun onAddStream(stream: MediaStream?) {
                stream?.videoTracks?.firstOrNull()?.let { _remoteVideoTrackFlow.value = it }
            }
            override fun onRemoveStream(stream: MediaStream?) {}
            override fun onDataChannel(channel: org.webrtc.DataChannel?) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(receiver: org.webrtc.RtpReceiver?, streams: Array<out MediaStream>?) {
                val track = receiver?.track()
                if (track is VideoTrack) {
                    track.setEnabled(true)
                    _remoteVideoTrackFlow.value = track
                } else if (track is AudioTrack) {
                    track.setEnabled(true)
                }
            }
        })

        localAudioTrack?.let { peerConnection?.addTrack(it, listOf("ARDAMS")) }
        localVideoTrack?.let { peerConnection?.addTrack(it, listOf("ARDAMS")) }

        if (isCaller && sendSignaling) {
            val constraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
            }

            peerConnection?.createOffer(object : SdpObserver {
                override fun onCreateSuccess(desc: SessionDescription?) {
                    desc?.let { sdp ->
                        peerConnection?.setLocalDescription(object : SdpObserver {
                            override fun onCreateSuccess(p0: SessionDescription?) {}
                            override fun onSetSuccess() {
                                val callsRef = relayManager.ensureCallsReference()
                                val sdpMap = mapOf("type" to sdp.type.canonicalForm(), "sdp" to sdp.description)
                                callsRef?.child(callId)?.child("offer")?.setValue(sdpMap)
                            }
                            override fun onCreateFailure(err: String?) {
                                Log.w(TAG, "Set local offer failed: $err")
                            }
                            override fun onSetFailure(err: String?) {
                                Log.w(TAG, "Set local offer failed: $err")
                            }
                        }, sdp)
                    }
                }
                override fun onSetSuccess() {}
                override fun onCreateFailure(err: String?) {
                    Log.w(TAG, "Create offer failed: $err")
                }
                override fun onSetFailure(err: String?) {}
            }, constraints)
        }
    }

    private fun startTimer() {
        if (timerJob?.isActive == true) return
        timerJob?.cancel()
        timerJob = scope.launch {
            var seconds = _currentCall.value?.durationSeconds ?: 0
            while (isActive) {
                delay(1000)
                seconds++
                _currentCall.value = _currentCall.value?.copy(durationSeconds = seconds)
            }
        }
    }

    fun toggleMute() {
        val current = _currentCall.value ?: return
        val newMuted = !current.isMuted
        localAudioTrack?.setEnabled(!newMuted)
        _currentCall.value = current.copy(isMuted = newMuted)
    }

    fun toggleVideo() {
        val current = _currentCall.value ?: return
        val newVideo = !current.isVideoEnabled
        localVideoTrack?.setEnabled(newVideo)
        _currentCall.value = current.copy(isVideoEnabled = newVideo)
    }

    fun switchCamera() {
        val current = _currentCall.value ?: return
        videoCapturer?.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
            override fun onCameraSwitchDone(isFront: Boolean) {
                _currentCall.value = current.copy(isFrontCamera = isFront)
            }
            override fun onCameraSwitchError(error: String?) {
                Log.w(TAG, "Switch camera failed: $error")
            }
        })
    }

    fun toggleSpeaker() {
        val current = _currentCall.value ?: return
        val newSpeaker = !current.isSpeakerOn
        audioManager?.isSpeakerphoneOn = newSpeaker
        _currentCall.value = current.copy(isSpeakerOn = newSpeaker)
    }

    private fun cleanupWebRtc() {
        hasSetRemoteDescription = false
        synchronized(pendingRemoteIceCandidates) {
            pendingRemoteIceCandidates.clear()
        }

        try {
            videoCapturer?.stopCapture()
        } catch (_: Exception) {}
        try {
            videoCapturer?.dispose()
        } catch (_: Exception) {}
        videoCapturer = null

        try {
            surfaceTextureHelper?.dispose()
        } catch (_: Exception) {}
        surfaceTextureHelper = null

        _localVideoTrackFlow.value = null
        _remoteVideoTrackFlow.value = null

        try { localVideoTrack?.dispose() } catch (_: Exception) {}
        localVideoTrack = null
        try { localVideoSource?.dispose() } catch (_: Exception) {}
        localVideoSource = null

        try { localAudioTrack?.dispose() } catch (_: Exception) {}
        localAudioTrack = null
        try { localAudioSource?.dispose() } catch (_: Exception) {}
        localAudioSource = null

        try { peerConnection?.close() } catch (_: Exception) {}
        try { peerConnection?.dispose() } catch (_: Exception) {}
        peerConnection = null

        restoreAudioRouting()
    }
}
