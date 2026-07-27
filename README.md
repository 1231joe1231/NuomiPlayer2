<p align="right">
  <a href="./README.zh-CN.md">中文</a> | <b>English</b>
</p>

# NuomiPlayer2

🚗🎶 An enhanced Android Auto & Mobile music companion app providing reliable playback mirroring, **auto-rebind connection recovery**, and **time-synced lyrics**.

> 📌 **Acknowledgment**: This project is based on the original project [charlottejas/NuomiPlayer](https://github.com/charlottejas/NuomiPlayer). Since the original repository code was out of date, this version combines the original open source code with reverse engineering and refactoring of the original 2.0 APK. Special thanks to the original author!

---

## 💡 Motivation & Goals

1. **Fixing Known Issues**:
   - The original app suffered from a persistent bug across multiple previous versions: **after a phone reboot or extended idle sleep, the app lost connection to the selected music player and required clearing app data/cache to work again**.
   - This project successfully resolves this auto-rebind bug, eliminating the need to repeatedly clear cache.

2. **Learning Android Development**:
   - Serving as a hands-on project to practice and learn Android development as well as Android Auto app development.

---

## ✨ Key Fixes & Enhancements

- 🔄 **Auto-Rebind & Health Check**: Completely resolves the "clear cache on reboot/idle" bug. Automatically rebinds listener channels on app startup or resume.
- 🔍 **Active Session Fallback**: `MyMusicService` automatically queries active `MediaController`s upon creation if memory broadcasts are delayed.
- ⚡ **LRU Lyric Cache**: Implements an in-memory LRU cache in `LyricFetcher` to eliminate redundant HTTP requests for previously played songs.
- 📱 **Package Refactoring & Crash Fix**: Refactored clean package namespace to `com.nuomi`, resolving custom view layout inflation crashes.

---

## 📄 Disclaimer

This project is strictly for **personal learning, research, and non-commercial educational purposes**:
- It contains **no music resources** and provides no music streaming API.
- All media metadata (titles, artists, progress) is obtained via standard Android system `MediaSession` signals.

---

## 📸 Screenshots

### 🚘 Android Auto Playback & Lyrics

<div style="display:flex; gap:10px;">
  <img src="screenshot/auto.jpg" width="400"/>
  <img src="screenshot/lyrics.jpg" width="400"/>
</div>

### 📱 Mobile UI

<div style="display:flex; gap:10px;">
  <img src="screenshot/mobile.jpg" width="360"/>
  <img src="screenshot/mobile_1.jpg" width="360"/>
</div>

---

## 🚀 How to Run

1. **Enable Android Auto Developer Mode**:  
   Tap the Android Auto version string in settings repeatedly to enable Developer Mode ([Official Guide](https://developer.android.com/training/cars/testing)).

2. **Enable "Unknown Sources"**:  
   In Android Auto developer settings, check **"Unknown sources"**.

3. **Grant Notification Listener Access**:  
   Install the APK, open the app, and follow prompts to grant **Notification Listener Permission**.

4. **Play & Mirror**:  
   Play music in any app (QQ Music, NetEase Cloud, etc.) on your phone. NuomiPlayer will automatically mirror playback controls and lyrics to Android Auto.

---

## 🙏 Credits

- Original Project: [charlottejas/NuomiPlayer](https://github.com/charlottejas/NuomiPlayer)
- UI Reference: [Booming Music](https://github.com/...)
