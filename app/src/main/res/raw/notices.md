# 开源许可与第三方声明

## 本应用声明

本应用部分代码逻辑移植自 **FufuLauncher-Standalone**（https://github.com/Liu-Nian-0L0/FufuLauncher-Standalone），依据 MIT License 使用与修改。

修改说明：Android 移植与 UI 重写（本资源包为资源迁移阶段产物；[维护方名称] 待填写）。原仓库各 `.cs` 源文件头的 `Copyright (c) FufuLauncher Dev Team` 声明在移植文件中一并保留。

```
MIT License

Copyright (c) 2025 Dev. CodeCubist

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

若移植了米游社签名/请求构造相关实现，另保留 TeyvatGuide 引用声明：
`MIT License, Copyright (C) 2023-present BTMuli <bt-muli@outlook.com>，引用修订 38d48e9117a7d6b10586dbe28089f3954ee82045`（全文见 `res/raw/teyvat_guide.txt`）。

## 字体

- **MiSans** — `Copyright (c) 2020-2021 Beijing Xiaomi Mobile Software Co.,Ltd.`。本软件使用了 MiSans 字体；随附《MiSans 字体知识产权许可协议》全文（`res/raw/misans_license.pdf`）与版权声明，未改编字体，未单独分发字体文件。
- **Fluent System Icons** — MIT License, Copyright (c) 2020 Microsoft Corporation，随附 `res/raw/fluent_system_icons_license.txt` 全文。
- **Fluent UI System Icons（Android AAR，如引入）** — MIT License, Copyright (c) 2020 Microsoft Corporation，随附 MIT 全文。
- **Noto Sans SC** — SIL Open Font License 1.1，Copyright (c) Google / Adobe 等 Noto 项目贡献者；随附 OFL 1.1 全文（`res/raw/ofl_1_1.txt`），不单独售卖字体，修改版不使用保留字体名。

## 第三方开源库（实施时按实际依赖树补齐）

| 组件 | 许可 | 版权 / 归属声明 |
| --- | --- | --- |
| Fluent UI System Icons（如引入） | MIT | Copyright (c) 2020 Microsoft Corporation |
| Coil 3 | Apache-2.0 | Copyright 2025 Coil Contributors |
| OkHttp | Apache-2.0 | Copyright (c) Square, Inc. |
| Moshi | Apache-2.0 | Copyright (c) Square, Inc. |
| ZXing Core | Apache-2.0 | Copyright (c) ZXing Authors |
| AndroidX Room / Compose / Activity | Apache-2.0 | Copyright (c) The Android Open Source Project |
| Bouncy Castle（如使用） | MIT | Copyright (c) Bouncy Castle.org |

**Apache License 2.0**：随附全文（https://www.apache.org/licenses/LICENSE-2.0），保留各库包内 `NOTICE` 归属声明；完整文本从实际 AAR/JAR 中提取汇总。

**MIT**：随附上述版权通知与 MIT 全文。
