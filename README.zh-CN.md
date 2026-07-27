<p align="right">
  <b>中文</b> | <a href="./README.md">English</a>
</p>

# 糯米播放器2 (NuomiPlayer2)

🚗🎶 一款支持 Android Auto 与手机端的音乐 App 投射与歌词同步工具，旨在提供更稳定的车载音乐与歌词体验。

> 📌 **项目声明**：本项目基于原版项目 [charlottejas/NuomiPlayer](https://github.com/charlottejas/NuomiPlayer)。由于原开源仓库中的代码版本较旧，当前版本结合了原公开代码以及原 2.0 版 APK 的逆向还原与重构。在此对原作者表示感谢！

---

## 💡 发起初衷与项目目的

1. **解决已知缺陷**：
   - 原版糯米播放器在多个历史版本中均存在一个严重影响体验的缺陷：**手机重启或长时间后台休眠后，App 无法再连接到已选中的音乐播放器，必须在手机设置中清空 App 缓存/数据才能恢复**。
   - 本项目成功修复了此自动重连 Bug，解决了无需反复清空缓存的问题。

2. **学习 Android 开发**：
   - 借由此项目实践和学习 Android 开发以及 Android Auto 开发。

---

## ✨ 相比原版的核心修复与增强

- 🔄 **自动重连与健康探活 (Auto-Rebind)**：修复重启/休眠后必须清除缓存的缺陷。切回 App 或服务启动时自动重新绑定监听通道。
- 🔍 **主动 Session 探活**：`MyMusicService` 在启动时自动检索后台活跃的 `MediaController`，解决内存广播丢失导致的无限等待问题。
- ⚡ **网络歌词 LRU 本地缓存**：`LyricFetcher` 增加内存缓存机制，重复播放相同歌曲时秒级载入，节省网络流量。
- 📱 **包名规范与崩溃修复**：全面重构包名为 `com.nuomi`，修复了原版布局中遗留的自定义 View 渲染崩溃问题。

---

## 📄 免责声明

本项目仅供 **个人学习、研究与交流使用**：
- **不包含任何音乐资源**，也不提供任何音乐下载或在线 API 服务。
- 所有媒体元数据（歌名、歌手、进度）均来源于 Android 系统公开的 `MediaSession` 广播信号。
- 如引用到的代码存在授权问题，请及时联系，我会立即进行整改或修改。

---

## 📸 界面预览

### 🚘 Android Auto 播放与歌词界面

<div style="display:flex; gap:10px;">
  <img src="screenshot/auto.jpg" width="400"/>
  <img src="screenshot/lyrics.jpg" width="400"/>
</div>

### 📱 手机端播放界面

<div style="display:flex; gap:10px;">
  <img src="screenshot/mobile.jpg" width="360"/>
  <img src="screenshot/mobile_1.jpg" width="360"/>
</div>

---

## 🚀 如何运行与测试

1. **开启 Android Auto 开发者模式**：
   在手机设置 -> Android Auto 版本号上连续点击开启开发者模式（官方指南：[Android Auto Testing](https://developer.android.com/training/cars/testing)）。
2. **勾选“允许未知来源”**：
   在 Android Auto 开发者设置中，勾选 **“未知来源 (Unknown sources)”**。
3. **开启“通知使用权”**：
   安装本项目 APK 后，打开 App 按照提示授予 **“通知使用权”**。
4. **播放与同步**：
   在手机中打开 QQ 音乐、网易云音乐等任意播放器播放音乐，糯米播放器即可自动抓取元数据并投射至 Android Auto。

---

## 🙏 致谢 (Credits)

- 原版项目：[charlottejas/NuomiPlayer](https://github.com/charlottejas/NuomiPlayer)
- UI 借鉴：[Booming Music](https://github.com/...)
