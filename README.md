# OpedRead

[English](#opedread) · [简体中文](#简体中文) · [Screenshots](https://github.com/davidart-l6/OpedRead-great/blob/main/README.md#screenshots--%E5%BA%94%E7%94%A8%E6%88%AA%E5%9B%BE)

OpedRead is a local-first Android reader for TXT and DRM-free EPUB 2/3 books. Import a book with the library's **+** button, jump between chapters, resume reading or listen to narration. Use the EN/中 button to switch the interface language.

If the TTS model is not downloaded during the first reading, the speech system will default to using the system voice model. To download it, first click the button next to 'Read Aloud' or 'Resume Reading', find 'Offline voice packs' in the pop-up menu and click it, then select the model you want to download from the pop-up menu.

EPUB illustrations appear in the reading column with their captions. Tap a picture to open it, pinch or double-tap to zoom, and drag to pan. Close the preview to return to the same page. Books imported with 0.0.1 are indexed when reopened if the original EPUB is still in the library.

OpedRead displays local JPEG, PNG, WebP and GIF images (first frame), including bitmaps referenced by SVG covers. It reflows the text and does not reproduce fixed layouts or arbitrary vector graphics. Remote images are never fetched. Missing pictures use their alternative text when available.

It hasn't been tested on all real Android devices yet, but it already works in the emulator.

If you are at China mainland, you may need proxy tools to help you fetch the model from huggingface or github. (clash)

I also want to thank AI for joining in.

- Custom fonts, paper colors and saved reading progress.
- System speech, downloadable offline voices and optional self-hosted VoiceStudio.
- Sleep timer and chapter navigation.

**Version:** 0.0.2 (build 2) · **Android:** 8.0+ (ARM64) · **Package:** `com.opedread`

## Building

Requires JDK 17, Python 3.10+, Android SDK 36 and Build Tools 36.0.0. See [BUILD.md](BUILD.md) for runtime preparation, signing. The debug application ID is `com.opedread.debug`.

[Architecture](ARCHITECTURE.md) · [Third-party licenses](THIRD_PARTY_LICENSES.md)

## Screenshots / 应用截图

<p align="center">
  <img src="./screenshots/app_screen_shot_1.jpg" width="175" alt="OpedRead bookshelf">
  <img src="./screenshots/app_screen_shot_2.jpg" width="175" alt="Reading in light mode">
  <img src="./screenshots/app_screen_shot_3.jpg" width="175" alt="Reading in dark mode">
  <img src="./screenshots/app_screen_shot_4.jpg" width="175" alt="Read-aloud settings">
  <img src="./screenshots/app_screen_shot_5.jpg" width="175" alt="EPUB reading with picture in dark mode">
  <img src="./screenshots/app_screen_shot_6.jpg" width="175" alt="EPUB reading with picture in light mode">
  <img src="./screenshots/app_screen_shot_7.jpg" width="175" alt="OpedRead Part">
  <img src="./screenshots/app_screen_shot_8.jpg" width="175" alt="OpedRead Parts">
</p>

## 简体中文

OpedRead 是一款 Android 本地阅读器，支持 TXT 和无 DRM 的 EPUB 2/3。通过书架上的「＋」导入书籍，可跳转章节、继续阅读或开始朗读。使用 EN/中 按钮切换界面语言。

支持自定义字体、纸色、阅读进度保存、定时停止、系统语音、离线语音包及可选的自建 VoiceStudio 服务。离线音色安装后可无需联网朗读。

若首次阅读未下载TTS模型，阅读时语音系统会默认调用系统语音模型，若要下载先点击「朗读」或「继续朗读」右边的按钮，在弹出的菜单里找到「端侧语音包」并点击，在弹出的菜单里选择要下载的模型即可。

EPUB 插图随正文排版，图注居中。轻点插图可查看大图，双指或双击缩放，拖动查看细节，关闭后回到原页。书架中仍保留原书的旧版 EPUB 会在首次打开时自动建立图片索引。

支持书内的 JPEG、PNG、WebP 和 GIF 首帧，也支持通过 SVG 封面引用的位图。正文会按屏幕和字号重新排版，暂不还原固定版式或完整矢量图形。应用不会下载书中的远程图片，缺图时会尽量保留替代文字。

还未经过全安卓真实机型测试，模拟器里面已经成功使用。

如果你在中国大陆，你可能会需要代理工具帮助你从huggingface或github下载模型。（clash）

我同样要感谢AI的加入。

**版本：** 0.0.2（Build 2） · **系统：** Android 8.0 及以上（ARM64） · **应用 ID：** `com.opedread`

构建需要 JDK 17、Python 3.10 或更新版本、Android SDK 36 和 Build Tools 36.0.0。运行库准备及签名说明见[构建指南](BUILD.md)。调试包 ID 为 `com.opedread.debug`。

[工程结构](ARCHITECTURE.md) · [第三方许可](THIRD_PARTY_LICENSES.md)

## License / 许可证

OpedRead source code is licensed under the [MIT License](LICENSE). Third-party components retain their own terms.

项目源码采用 [MIT 许可证](LICENSE)，第三方组件仍适用各自的许可条款。
