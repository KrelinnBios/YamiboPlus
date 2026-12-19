# YamiboPlus

<p align="center">
  <img src="icon/icon.svg" width="128" alt="300 Plus icon">
</p>

<p align="center">
  <strong>300 Plus</strong>
</p>

<p align="center">
  <a href="https://github.com/KrelinnBios/YamiboPlus/releases"><img src="https://img.shields.io/github/v/release/KrelinnBios/YamiboPlus?style=flat-square&label=%E4%B8%8B%E8%BD%BD&color=2f6f73" alt="最新版本"></a>
  <img src="https://img.shields.io/badge/平台-Android%207.0%2B-247344?style=flat-square" alt="Android 7.0+">
  <img src="https://img.shields.io/badge/许可-AGPL--3.0-1f5f9c?style=flat-square" alt="AGPL-3.0 License">
</p>

> [!IMPORTANT]
> 本项目基于 [prprbell/YamiboReaderPro](https://github.com/prprbell/YamiboReaderPro) 继续开发，沿用 [flben233/YamiboReader](https://github.com/flben233/YamiboReader) 的代码。上游归属详见 [NOTICE](./NOTICE)。

## 项目简介

YamiboPlus 是百合会论坛的非官方 Android 客户端。

## 功能概览

- 论坛：浏览、搜索、发帖、回帖与编辑。
- 个人空间：相册、留言、日志与记录。
- 签到：每日签到、签到日历与连续签到天数。
- 帖子：阅读位置记录、楼层跳转与外部链接直达。
- 漫画：板块搜索、目录管理与原生阅读。
- 小说：排版与翻页设置、章节跳转、进度记录与缓存。
- 收藏：论坛同步、分类搜索、排序置顶与更新提醒。
- 历史：按日期或关键词检索，支持批量删除。
- 屏蔽：用户黑名单与论坛同步，单篇帖子仅在本地屏蔽。
- 外观：主题配色、深色模式与界面字号调整。
- 设置：DNS 配置、缓存清理、数据备份与恢复。

## 界面预览

<p align="center">
  <img src="screenshots/manga-purple.png" width="19%" alt="漫画浏览（暮紫主题）">
  <img src="screenshots/forum-emerald.png" width="19%" alt="论坛板块（翡翠主题）">
  <img src="screenshots/editor-amber.png" width="19%" alt="原生发帖（琥珀主题）">
  <img src="screenshots/theme-blue.png" width="19%" alt="主题选择（晴蓝主题）">
  <img src="screenshots/settings-pink.png" width="19%" alt="应用设置（樱粉主题）">
</p>

## 使用方式

- 系统要求：Android 7.0 及以上，支持 `arm64-v8a` 和 `armeabi-v7a`。
- 安装与更新：从 [Releases](https://github.com/KrelinnBios/YamiboPlus/releases) 下载并安装 `300-Plus.apk`，后续可在应用内更新。
- 使用说明：我的 → 应用设置 → 使用说明。

300 Lite 的本地数据不会自动迁移。请在卸载旧版前导出备份，在 300 Plus 的「我的 → 应用设置 → 备份管理」中导入，按提示重启应用。

## 数据与安全

- 收藏、历史、阅读进度等数据保存在本地或论坛账号中。应用与浏览器的登录状态相互独立。
- 编辑草稿按账号保存在应用私有目录。备份不包含草稿、页面缓存、图片缓存及 WebView 登录状态。
- 请从可信来源安装 APK。若覆盖安装失败，请核对来源与签名。卸载、清除数据或更换设备前，请先备份本地数据。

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
