# Third-Party Open-Source Notices

REshizuku is distributed under the GNU General Public License v3.0; see [`LICENSE`](LICENSE).

This file records the principal direct dependencies used by the Android manager. It is a navigation index, not a replacement for each upstream license. The complete transitive dependency set can vary by Gradle variant; use the generated dependency report for the exact build being distributed.

| Component | License / notice |
|---|---|
| Shizuku upstream code and API | GPL-3.0; see the source headers and upstream project notices |
| KernelSU Style UI Kit (visual reference only; no source files copied) | GPL-3.0: <https://github.com/chenaizhang/KernelSU-Style-UI-Kit/blob/main/LICENSE> |
| AndroidX libraries | Apache-2.0: <https://www.apache.org/licenses/LICENSE-2.0> |
| Kotlin and kotlinx.coroutines | Apache-2.0: <https://www.apache.org/licenses/LICENSE-2.0> |
| Google Material Components for Android | Apache-2.0: <https://www.apache.org/licenses/LICENSE-2.0> |
| Rikka X / hidden API tools | Check the license file included by each artifact and its source repository |
| libsu | Apache-2.0: <https://github.com/topjohnwu/libsu/blob/master/LICENSE> |
| Bouncy Castle | MIT-style license: <https://www.bouncycastle.org/licence.html> |
| BoringSSL | ISC-style license: <https://boringssl.googlesource.com/boringssl/+/HEAD/LICENSE> |
| LSPosed libc++ / hidden API bypass | Check the license shipped with the selected artifact and its source repository |
| App icon loader | Check the license shipped with the selected artifact and its source repository |

## Complete dependency inventory

For a release candidate, generate and review the resolved dependency inventory for the exact variant (including transitive artifacts), and ship any required upstream notices alongside the APK. Do not infer a dependency's license solely from its group or repository URL.

The UI changes inspired by KernelSU Style UI Kit are original adaptations of visual patterns (Miuix surfaces, cards, and spacing); no code or image assets from that repository were copied into REshizuku.
