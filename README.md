# Connect

**Device-Only Private Messaging & Real-Time WebRTC Calling for Android**

Connect is a WhatsApp-style Android chat, voice, and video calling app engineered around **zero cloud retention**: every chat message, contact, and call log lives strictly inside an on-device SQLite vault (`connect_device_vault.db`), while Firebase is used exclusively for authentication, searchable user IDs (Email & Mobile Number), ephemeral message transit, live typing streams, presence, and WebRTC signaling.

---

## Key Features

- **100% On-Device Storage (Zero Cloud Retention)**
  - Messages, conversations, contacts, and call history are stored locally in SQLite (`ConnectDatabase`).
  - Incoming messages dispatched via Firebase `/transit/{recipientId}/{messageId}` are saved to local SQLite and immediately deleted from Firebase.
  - Built-in **Vault** tab displays real-time device storage metrics (messages, conversations, call records, local DB size, and `0 Bytes` cloud retention) with one-tap local purge.

- **Email & Mobile Number as Searchable Connect User IDs**
  - Sign in with **Phone OTP** or **Google Sign-In** (Credential Manager + Firebase Auth).
  - Link both your **Email ID** and **Mobile Number** in **Settings** so others can find you via either ID.
  - Mutual ID saving: users save each other's Connect ID before replying or starting audio/video calls.

- **Real-Time Chat & Live Send Mode**
  - Standard instant messaging plus an optional **Live Send (`⚡`)** mode (per-chat toggle or global default in Settings).
  - Streams typed text character-by-character via `/live/{recipientId}/{senderId}` and automatically commits and delivers the message on pause, Enter, or exit—no Send tap required.

- **Real-Time WebRTC Audio & Video Calls**
  - 1-on-1 peer-to-peer audio and video calling powered by `stream-webrtc-android` (`UNIFIED_PLAN`, hardware acoustic echo cancellation & noise suppression, Google STUN, front/back camera switching, mute, speaker toggle).
  - Firebase Realtime Database (`/calls/{callId}`) handles offer/answer SDP and ICE candidate exchange, with global incoming call ringing across all screens.

- **Chat Management, Lock & Privacy Controls**
  - **Pin**, **Archive / Unarchive** (collapsible `Archived` section), and **Delete Chat**.
  - **Delete Saved Contact ID** (wipes contact ID + local chat history) and **Delete My Connect User ID** (removes Firebase directory/presence/transit/live nodes, deletes Firebase Auth user, and clears the local vault).
  - **App Lock & Individual Chat Lock**: protect the entire app or individual chats with a 4–6 digit PIN (SHA-256) or system device credentials (`KeyguardManager`).

- **Runtime Permissions**
  - Cross-API-level permission handling for Microphone, Camera, Photos/Videos (`PickVisualMedia` & Android 14+ Selected Photos Access), local Files (`OpenDocument`), and Notifications.

---

## Architecture & Tech Stack

| Layer | Technology |
| --- | --- |
| **Language & UI** | Kotlin 2.3, Jetpack Compose (Material 3), Navigation 3 |
| **Local Vault** | Android `SQLiteOpenHelper` (`connect_device_vault.db`, v3) + `StateFlow` |
| **Auth** | Firebase Auth (Phone OTP, Google Sign-In via Android Credential Manager) |
| **Realtime Relay & Signaling** | Firebase Realtime Database (`/users`, `/transit`, `/live`, `/presence`, `/calls`) |
| **Audio & Video Calling** | WebRTC (`io.getstream:stream-webrtc-android:1.3.10`) |
| **Min / Target / Compile SDK** | `minSdk 26` / `targetSdk 36` / `compileSdk 36` |

---

## Project Structure

```text
app/src/main/kotlin/com/connect/chat/
├── ConnectApp.kt                  # Application initialization (DB, Auth, Relay, WebRTC, Lock, Prefs)
├── MainActivity.kt                # Single-activity Compose host
├── Navigation.kt                  # Auth gate, App Lock gate, global IncomingCallDialog & Nav3 stack
├── NavigationKeys.kt              # Type-safe Nav3 routes (Main, ChatDetail, AudioCall, VideoCall)
├── data/
│   ├── DataRepository.kt          # Repository contract
│   ├── firebase/
│   │   ├── AuthManager.kt         # Phone OTP, Google Sign-In, account deletion
│   │   ├── FirebaseConfig.kt      # Connection status & RTDB defaults
│   │   └── FirebaseRelayManager.kt# Directory search, ephemeral /transit, /live, /presence, /calls
│   ├── local/
│   │   ├── AppLockManager.kt      # PIN hash & App Lock state
│   │   ├── ChatPreferences.kt     # Live Send default & per-chat preferences
│   │   ├── ConnectDatabase.kt     # SQLite schema v3 & queries
│   │   ├── LocalChatRepository.kt # Local vault repository + sample seeding
│   │   └── models/Models.kt       # User, Contact, Conversation, Message, CallRecord, StorageStats
│   └── webrtc/
│       └── WebRtcCallManager.kt   # PeerConnection lifecycle, SDP/ICE queuing, camera/audio routing
└── ui/
    ├── auth/AuthScreen.kt         # Phone OTP & Google Sign-In UI
    ├── call/
    │   ├── AudioCallScreen.kt     # Voice call UI & controls
    │   └── VideoCallScreen.kt     # Video call UI, PiP preview & SurfaceViewRenderer
    ├── chat/ChatDetailScreen.kt   # Chat timeline, Live Send, media/file pickers, chat options
    ├── common/                    # AvatarView, IncomingCallDialog, LockDialogs, NewChatDialog, PermissionUtils
    ├── main/MainScreen.kt         # Chats (with Archived), Calls, Vault, and Settings tabs
    └── theme/                     # Material 3 Connect color palette & typography
```

---

## Setup & Build

### Prerequisites
- Android Studio (with JDK 17+)
- Android SDK 36
- A Firebase project with:
  - **Authentication** enabled for **Phone** and **Google** providers (and your debug/release SHA-1 registered)
  - **Realtime Database** enabled

### Steps
1. **Clone the repository**
   ```bash
   git clone https://github.com/babulal85k/Connect.git
   cd Connect
   ```
2. **Configure Firebase**
   - Ensure `app/google-services.json` matches your Firebase Android app (`com.connect.messenger`).
   - Deploy `database.rules.json` in **Firebase Console → Realtime Database → Rules**.
3. **Build & Run**
   ```bash
   ./gradlew testDebugUnitTest assembleDebug
   ```
   Or install directly onto a connected Android device/emulator:
   ```bash
   ./gradlew installDebug
   ```

---

## Firebase Realtime Database Rules

Security rules are tracked in [`database.rules.json`](database.rules.json):
- `/users`: Indexed on `email`, `phoneNumber`, `phoneDigits`, `connectId`; users can only write their own profile node.
- `/transit/{recipientId}/{messageId}`: Writeable by sender, readable/deletable by recipient (immediately pruned after local SQLite save).
- `/live/{recipientId}/{senderId}`: Ephemeral live typing stream readable/writeable only by sender and recipient, with `onDisconnect().removeValue()`.
- `/calls/{callId}`: Indexed on `calleeId`; readable and writeable only by `callerId` and `calleeId`.

---

## Privacy Policy

See [`PRIVACY_POLICY.md`](PRIVACY_POLICY.md) for details on device-only storage, ephemeral Firebase transit, runtime permissions, and account/data deletion controls.

---

## About & Developer

- **App Name:** Connect
- **Application ID:** `com.connect.messenger`
- **Version:** `1.1`
- **Developer:** Babu Lal Mandal
- **Email:** [madhukarbabulal5@gmail.com](mailto:madhukarbabulal5@gmail.com)
- **GitHub:** [https://github.com/babulal85k/Connect](https://github.com/babulal85k/Connect)
