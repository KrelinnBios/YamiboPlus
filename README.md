# YamiboPlus

<p align="center">
  <img src="icon/icon.svg" width="128" alt="300 Plus icon">
</p>

<p align="center">
  <strong>300 Plus</strong><br>
  面向百合会论坛的非官方 Android 客户端
</p>

<p align="center">
  <a href="https://github.com/KrelinnBios/YamiboPlus/releases"><img src="https://img.shields.io/github/v/release/KrelinnBios/YamiboPlus?style=flat-square&label=%E4%B8%8B%E8%BD%BD&color=2f6f73" alt="最新版本"></a>
  <img src="https://img.shields.io/badge/平台-Android%207.0%2B-247344?style=flat-square" alt="Android 7.0+">
  <img src="https://img.shields.io/badge/许可-AGPL--3.0-1f5f9c?style=flat-square" alt="AGPL-3.0 License">
</p>

> [!IMPORTANT]
> YamiboPlus 基于 [prprbell/YamiboReaderPro](https://github.com/prprbell/YamiboReaderPro) 继续开发，沿用 [flben233/YamiboReader](https://github.com/flben233/YamiboReader) 的上游代码。完整归属见 [NOTICE](./NOTICE)。感谢原作者及上游贡献者。

## 项目简介

YamiboPlus 是面向百合会论坛的非官方 Android 客户端，在 300 Lite 的阅读功能基础上，进一步支持原生论坛浏览、发帖、回帖和个人空间管理。

## 功能概览

- 论坛浏览：浏览版块、搜索帖子，登录后可发帖、回帖和编辑内容。
- 帖内跳转：点击右下角悬浮箭头，在当前页顶部和底部之间切换。
- 帖子续读：按正序浏览全部楼层时自动记录阅读位置，再次打开可从上次阅读的楼层继续。
- 链接直达：打开剪贴板或其他应用中的帖子链接，链接带有楼层信息时可直接定位。
- 漫画阅读：在漫画版块内搜索作品，管理章节目录，并使用原生阅读器阅读漫画。
- 小说阅读：可调整正文排版、翻页方式、阅读背景和字体。自定义字体按需下载，下载后支持离线使用；阅读器会记录阅读进度，并支持页面缓存。
- 收藏管理：同步论坛收藏，按分类查找、排序或置顶帖子，并接收内容更新提醒。
- 浏览历史：按日期或关键词查找浏览过的帖子，支持批量删除历史记录。
- 个人空间：浏览相册、查看留言，发布和编辑日志，按好友筛选日志，查看记录及其回复。
- 私信与提醒：聊天页自动检查新消息。翻看历史时可点数字气泡跳到最新消息。主页和底栏用红点提示未读私信与论坛提醒。
- 每日签到：完成论坛签到后，可在签到日历中查看记录和连续天数；每日首次打开自动检查并提醒未打卡，当天复用本地缓存。
- 内容屏蔽：屏蔽或解除屏蔽用户时，应用会同步更新论坛黑名单。单独屏蔽帖子、日志或记录仅在本地生效。
- 主题与字号：可切换浅色、深色或纯黑模式，也可跟随系统。界面文字和小说正文的字号可分别调整。
- 网络与数据：可自定义论坛 DNS、清理漫画和小说缓存，以及备份和恢复本地数据。

## 界面预览

<p align="center">
  <img src="screenshots/manga-purple.png" width="19%" alt="漫画浏览（暮紫主题）">
  <img src="screenshots/forum-emerald.png" width="19%" alt="论坛板块（翡翠主题）">
  <img src="screenshots/editor-amber.png" width="19%" alt="原生发帖（琥珀主题）">
  <img src="screenshots/theme-blue.png" width="19%" alt="主题选择（晴蓝主题）">
  <img src="screenshots/settings-pink.png" width="19%" alt="应用设置（樱粉主题）">
</p>

## 使用方式

### 安装与更新

从 [Releases](https://github.com/KrelinnBios/YamiboPlus/releases) 下载并安装 `300-Plus.apk`。已安装的用户可进入「主页 → 应用设置 → 检查更新」。

若无法覆盖安装，请先核对 APK 的来源与签名。卸载前请备份本地数据。

### 系统要求

Android 7.0（API 24）及以上。APK 支持 `arm64-v8a` 和 `armeabi-v7a`。

### 使用说明

「主页 → 应用设置 → 使用说明」可离线查看各页面的入口和操作。

### 数据迁移

300 Lite 的本地数据不会自动迁移。请在卸载旧版前导出备份，再到 300 Plus 的「主页 → 应用设置 → 备份管理」导入，并按提示重启应用。

## 数据与安全

- 论坛收藏和用户黑名单与百合会账号同步；浏览历史和阅读进度等数据保存在设备本地。
- 应用与浏览器的登录状态相互独立。编辑草稿按账号保存在应用私有目录；备份不包含草稿、页面缓存、图片缓存和 WebView 登录状态。
- 请从本仓库 Releases 或可信来源安装 APK。卸载、清除应用数据或更换设备前，请先备份本地数据。

## 内容边界

- 本项目为非官方客户端，与百合会论坛运营方无隶属关系。
- 论坛内容、图片和用户发表的信息来自原站点或相应内容发布者，分别适用论坛规则及相关权利人的权利声明。

## 许可协议

本项目依据 [GNU AGPL-3.0](./LICENSE) 发布。上游代码归属及本项目修改说明见 [NOTICE](./NOTICE)。

第三方软件、内容和外部服务不因被本项目引用、访问、编译或展示而自动纳入 AGPL-3.0，具体见 [THIRD-PARTY-NOTICES.md](./THIRD-PARTY-NOTICES.md)。

相关项目：

- [KrelinnBios/YamiboReaderLite](https://github.com/KrelinnBios/YamiboReaderLite)
- [prprbell/YamiboReaderPro](https://github.com/prprbell/YamiboReaderPro)
- [flben233/YamiboReader](https://github.com/flben233/YamiboReader)
- [duck123ducker/yamibo_manga_reader](https://github.com/duck123ducker/yamibo_manga_reader)（参考）
- [belleangelina/300X](https://github.com/belleangelina/300X)（Flutter 跨平台客户端）
- [TnZzZHlp/Pocket300](https://github.com/TnZzZHlp/Pocket300)（Android 客户端）
- [QAQadws/y300](https://github.com/QAQadws/y300)（Android 客户端）
- [LittleSurvival/yamibo-app](https://github.com/LittleSurvival/yamibo-app)（Android 客户端）
- [KiloxGo/Kuri](https://github.com/KiloxGo/Kuri)（Android 客户端）
- [Arkalin/YamiboX](https://github.com/Arkalin/YamiboX)（SwiftUI iOS 客户端）

## 反馈与贡献

问题与建议请提交至 [Issues](https://github.com/KrelinnBios/YamiboPlus/issues)。
