---
name: release
description: "zero2 的发布流程（定版）：versionCode / versionName 默认 patch +1、只提交 app/build.gradle.kts、打 annotated tag vX.Y.Z，默认不推送。触发场景：发布 / 发版 / 出个版本 / release / 升版本号 / 定版 / 打个版本 tag。"
---

# zero2 · 发布（定版）

> **这是 AI 技能，不是用户文档。** 它回答「发版时敲什么、按什么顺序」。
> 用户要看的是构建、安装、上真机，那些在 `README.md`「构建」一节。

发布 = 定版（版本号 + 提交 + tag），**不是**打包、不是上传、默认也不是推送。

## 四条硬规则（不得自行放宽）

1. **版本号默认 patch +1**（`0.1.2 → 0.1.3`）。用户明确说了 minor / major / 具体版本才改口径；
   只说「发布」「打 tag」就是 patch。
2. **一定打 tag**：annotated，名字 `vX.Y.Z`，message 用「`vX.Y.Z` · 一句话标题」，
   且必须指向本次版本提交。
3. **默认只提交，不推送**。用户没说「推送 / push / 推到远端 / 发到 GitHub」就到此为止，
   把推送命令写进报告让用户自己按。说了才推，且**分支和 tag 都要推**。
4. **暂存区有未提交的东西就停下来提醒**，列明细让用户选（一起发 / 先单独提交 / 先撤掉 / 取消发布）。
   绝不因为「反正要发版」就把工作区其它改动扫进版本提交。

## 版本号只有一个出处在哪

`app/build.gradle.kts`，两行，**必须同时改**：

```kotlin
versionCode = 3            // 整数，每次发版 +1；只增不减，绝不复用
versionName = "0.1.2"      // 必须与 tag 去掉前导 v 之后完全一致
```

Android 没有 `package.json` + lockfile 那种多份版本号，**全仓库就这一处**。
改完自查一遍，别只改了一半：

```bash
grep -n "versionCode\|versionName" app/build.gradle.kts
```

`versionCode` 与 `versionName` 的关系不用精确匹配（0.1.10 的 code 也不必是 110），
但 **`versionCode` 必须严格大于上一版**，否则覆盖安装会被系统拒掉。

## 步骤

**0 · 预检**

```bash
git status --porcelain                  # XY 里 X=暂存、_X=工作区、??=未跟踪
git diff --cached --name-only           # 暂存区明细（硬规则 4 的判据）
git tag --list "v*" --sort=-v:refname | head -5
```

- **暂存区非空 → 停下**，按硬规则 4 提问。
- 工作区有改动 / 未跟踪文件 → 不阻断，但报告里要点明「它们没进这个 tag」，别让用户误会。
- 不在 `main` → 提一句，不阻断。
- 上一版 tag 与 `versionName` 对不上 → 让用户定基准，别猜。

**1 · 改版本号**

`app/build.gradle.kts` 的 `versionCode` +1、`versionName` 改成新版本。

**2 · 只提交这一个文件**

```bash
git add app/build.gradle.kts
git commit -m "chore(release): vX.Y.Z"
```

提交信息固定 `chore(release): vX.Y.Z`（格式见 `AGENTS.md`「提交信息」）。
版本号本身就是标题，别再往里塞一段改动描述——真正的说明在 tag message 里。

**3 · 打 annotated tag**

```bash
git tag -a vX.Y.Z -m "vX.Y.Z · 一句话标题"
```

一句话标题写**用户能看懂的那件事**，不是文件清单。例：
`v0.1.2 · 图标换成「桌面快照」方案 D，设计稿目录不入库`

**4 · 自查**

```bash
git cat-file -t vX.Y.Z          # 必须是 tag，不能是 commit（轻量 tag）
git rev-list -n1 vX.Y.Z         # 必须等于 HEAD
grep -n "versionName" app/build.gradle.kts
git status --short              # 工作区应当干净
```

**5 · 报告**

汇报里必须包含：新版本号与 `versionCode`、tag 名与指向的 commit、**未推送**这个事实，
以及要推送时的命令（分支 + tag 两条）：

```bash
git push -u origin main
git push origin vX.Y.Z
```

## 发布不做什么

- **不构建、不打包、不上传**。`./gradlew :app:assembleDebug` / `assembleRelease`、签名、
  投递都是流水线下一段，跟定版分开做。**特别地：不要为了让 APK 里的版本号对上而顺手 build**，
  tag 打的是源码状态，不是产物。
- **不推送**（硬规则 3）。
- **不批量 add**。
- **不重写已推送的 tag**。要改就发下一个 patch，别 `push --force` 一个 tag。

## 为什么文件必须在这个路径

全局的 release 触发器按 `<仓库根>/ai/skills/<名字>.md` 找仓库技能。
放进子目录（`ai/skills/release/SKILL.md`）它就找不到，会退回通用兜底，
读不到本仓库的四条硬规则和版本号出处。**别再挪回子目录。**

## 发布记录

| 版本 | 日期 | 内容 |
| --- | --- | --- |
| v0.1.1 | 2026-12-10 | 首版：V1「带」、frecency 排序、色标签名缓存、`<queries>` 包可见性 |
| v0.1.2 | 2026-12-10 | 图标换成「桌面快照」方案 D（自适应三层 + 23~25 回落 + 320×180 横幅）；`prototype/` 不入库；README 隐私清理后压平历史 |
| v0.1.3 | 2026-12-10 | 无功能改动：release 签名 + GitHub Actions 流水线（打 tag 自动出签名包并挂 Release） |
