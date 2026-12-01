# Privacy Policy for Connect

**Effective Date:** December 1, 2026  
**Application:** Connect (`com.connect.messenger`)

Connect is built around a **device-only storage architecture**. This Privacy Policy explains what information Connect accesses, how it is processed in real time, what stays strictly on your device, and how you can delete your data or account at any time.

---

## 1. Core Privacy Principle: Zero Cloud Message Retention

- **Stored on Your Device Only:** Your chat history, conversations, saved contacts, and call history are stored locally on your device in an SQLite database (`connect_device_vault.db`). Connect does **not** back up or archive your chat messages or call logs on cloud servers.
- **Ephemeral Firebase Relay:** When you send a message, it is placed temporarily in Firebase Realtime Database (`/transit/{recipientId}/{messageId}`) strictly for real-time delivery. Once the recipient's device saves the message to its local SQLite storage, the Firebase transit record is immediately deleted.
- **Optional Live Send Mode:** When **Live Send** is enabled, typed text is streamed ephemerally via `/live/{recipientId}/{senderId}` with automatic `onDisconnect` cleanup and is cleared as soon as the message is committed, cleared, or you leave the chat.

---

## 2. Information Used & Processed

### A. Account & Searchable User IDs (Firebase Authentication & User Directory)
When you sign in using **Phone OTP** or **Google Sign-In**, Connect processes:
- Your Firebase User ID (`uid`)
- Your display name
- Your **Email ID** and/or **Mobile Number** (including optional secondary Email/Mobile IDs you link in Settings)

This profile metadata is published to `/users/{uid}` in Firebase Realtime Database so other Connect users can search for you by Email ID or Mobile Number and save your Connect ID to initiate chats or calls.

### B. Real-Time Presence & WebRTC Call Signaling
- **Presence (`/presence/{uid}`):** Tracks online/offline status and last-seen timestamp while authenticated.
- **Audio & Video Calls (`/calls/{callId}`):** Used strictly to exchange WebRTC session descriptions (SDP offer/answer) and ICE network candidates to establish peer-to-peer audio/video streams between callers. Audio and video media streams are transmitted directly between peers via WebRTC and are **not** recorded or stored by Connect. Call logs (contact, type, direction, duration, timestamp) are saved only on your device.

### C. Local Device Preferences & App/Chat Lock
- App Lock and per-chat lock settings, including your 4–6 digit lock PIN (stored locally as a SHA-256 hash in `SharedPreferences`), remain exclusively on your device.
- Live Send preferences remain exclusively on your device.

---

## 3. Device Permissions

Connect requests runtime permissions only when needed for the corresponding feature:
- **Microphone (`RECORD_AUDIO`):** Voice notes, audio calls, and video calls.
- **Camera (`CAMERA`):** Real-time video calls.
- **Photos, Videos & Files (`READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`, `READ_MEDIA_AUDIO`, `READ_MEDIA_VISUAL_USER_SELECTED`, `READ_EXTERNAL_STORAGE` on older Android versions, and system document picker):** Selecting local media or files to attach in chats.
- **Notifications (`POST_NOTIFICATIONS`):** Displaying call/message alerts on supported Android versions.

You can manage or revoke any permission at any time in your Android device's **App Settings**.

---

## 4. Third-Party Services

Connect uses **Google Firebase** (`Firebase Authentication` and `Firebase Realtime Database`) and **Google Play Services / Android Credential Manager** for authentication, user discovery, ephemeral message transit, presence, and WebRTC signaling (including public Google STUN servers `stun.l.google.com` for NAT traversal). Their processing is governed by Google's Privacy Policy.

---

## 5. Data Retention & Your Deletion Controls

You have full control over both your local device data and your Firebase Connect User ID directly inside the app:
- **Delete Individual Chat:** Deletes the conversation and all its messages from your device's local SQLite vault.
- **Delete Saved Contact ID:** Removes the saved contact ID and associated local chat history from your device.
- **Shred & Purge Local Data (Vault Tab):** Permanently wipes all local messages, conversations, contacts, and call records from your device.
- **Delete My Connect User ID (Settings Tab):** Permanently deletes your `/users/{uid}`, `/presence/{uid}`, `/transit/{uid}`, and `/live/{uid}` nodes from Firebase Realtime Database, deletes your Firebase Authentication account, and wipes all local vault data, lock settings, and chat preferences on your device.

---

## 6. Children's Privacy

Connect is not directed to children under the age of 13 (or the minimum age required in your jurisdiction). If you believe a child has created an account, please use **Delete My Connect User ID** or contact the repository maintainer to request removal.

---

## 7. Contact & Updates

- **Developer:** Babu Lal Mandal
- **Email:** [madhukarbabulal5@gmail.com](mailto:madhukarbabulal5@gmail.com)
- **Repository:** [https://github.com/babulal85k/Connect](https://github.com/babulal85k/Connect)

We may update this Privacy Policy as features evolve. Any updates will be published in this repository.
