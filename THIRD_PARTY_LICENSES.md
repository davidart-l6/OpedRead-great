# Third-party components and terms

Gradle dependencies are listed in `app/gradle.lockfile` and `gradle/verification-metadata.xml`. The runtime lock file (`tools/runtime-lock.json`) records native files, upstream archives and SHA-256 hashes. Bundled notices are under `app/src/main/assets/licenses/`.

| Component | Version and source | License and distribution terms |
| --- | --- | --- |
| Sherpa API and JNI for Kokoro and Supertonic | [Sherpa-ONNX 1.13.3](https://github.com/k2-fsa/sherpa-onnx/tree/v1.13.3) | Apache-2.0; transitive components including eSpeak NG, piper-phonemize and Kaldi retain their respective licenses. |
| Sherpa `libonnxruntime.so` | [ONNX Runtime](https://github.com/microsoft/onnxruntime) | MIT and upstream third-party notices; distinct from the two VOICEVOX runtime builds. |
| VOICEVOX JNI and Android JAR | [VOICEVOX Core 0.17.1](https://github.com/VOICEVOX/voicevox_core/tree/0.17.1) | Core source is MIT; bundled C++ runtime and other components retain their own terms. |
| VOICEVOX standard runtime | [1.23.2](https://github.com/VOICEVOX/onnxruntime-builder/releases/tag/voicevox_onnxruntime-1.23.2) | Release TERMS permit integration and redistribution subject to usage restrictions; separate third-party notices apply. |
| VOICEVOX compatibility runtime | [1.17.3](https://github.com/VOICEVOX/onnxruntime-builder/releases/tag/voicevox_onnxruntime-1.17.3) | Version-specific TERMS and notices apply; stored as a separate asset and extracted on request. |
| Language and character sets | [ICU4J 77.1](https://github.com/unicode-org/icu/releases/tag/release-77-1), including charset | Unicode/ICU license and bundled notices. |
| EPUB parsing | [jsoup 1.24.1](https://jsoup.org/news/release-1.24.1) | MIT |
| VoiceStudio LAN HTTP framing | [Apache HttpCore 5.4.4](https://hc.apache.org/httpcomponents-core-5.4.x/5.4.4/httpcore5/apidocs/) | Apache-2.0 |
| Java compatibility and native bridge | Kotlin Stdlib 2.2.21, Gson 2.10.1, Android desugar NIO 2.1.5, Jakarta Annotation 2.1.1, Jakarta Validation 3.0.2 | Apache-2.0 for Kotlin, Gson, desugar NIO and Jakarta Validation; Jakarta Annotation follows the options in its LICENSE and NOTICE. |
| Tests | JUnit 4.13.2, AndroidX Test runner/core 1.7.0, extended JUnit 1.3.0 | Test-only dependencies; JUnit EPL-1.0, AndroidX Test Apache-2.0. |

## Models and voices

- **Kokoro:** weights, voices and dictionaries are provided by the [pinned model archive](https://huggingface.co/csukuangfj/kokoro-int8-multi-lang-v1_1/tree/155831f1b4ba23b1f5c058be6a61df90cefb2a37). Model and eSpeak NG data are subject to Apache-2.0 and GPL-3.0 terms respectively. Downloaded on demand.
- **Supertonic 3:** SDK and deployment conversion are MIT; weights are subject to [OpenRAIL-M and the pinned model archive](https://huggingface.co/csukuangfj2/sherpa-onnx-supertonic-3-tts-int8-2026-05-11/tree/cca5a0e6c96e1d2c720986bf7e75fcc81dee3ae4).
- **VOICEVOX:** on-demand VVM 0.17.0 voice packs and Open JTalk 1.11 dictionary. VVM, individual characters and synthesized audio have separate terms. See `voicevox-catalog.json`, [voice archives](https://github.com/VOICEVOX/voicevox_vvm/releases/tag/0.17.0) and [Open JTalk](https://github.com/r9y9/open_jtalk/releases/tag/v1.11.1).
- **VoiceStudio:** optional self-hosted server, licensed AGPL-3.0. Deployed models and voices have separate terms. The app connects through its OpenAI-compatible API; server code and models are not bundled. [Upstream project](https://github.com/debpalash/VoiceStudio).

The F-Droid main repository independently reviews source availability, licensing and build methods. In particular, VOICEVOX runtime and downloadable model restrictions require review. OpedRead source code is licensed under MIT; third-party terms remain applicable. [F-Droid inclusion policy](https://f-droid.org/en/docs/Inclusion_Policy/).
