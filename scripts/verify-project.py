#!/usr/bin/env python3
"""静态校验：版本号一致、关键文件存在、插件元数据与清单一致。"""
import re, sys, pathlib

root = pathlib.Path(__file__).resolve().parent.parent
errors = []

def read(p):
    return (root / p).read_text(encoding="utf-8")

# 1. 版本号在 build.gradle.kts 与 CHANGELOG.md 中一致
build = read("build.gradle.kts")
m = re.search(r'PluginVersion\s*=\s*"([^"]+)"', build)
version = m.group(1) if m else None
if not version:
    errors.append("build.gradle.kts 缺少 PluginVersion")
changelog = read("CHANGELOG.md")
if version and f"## [{version}]" not in changelog:
    errors.append(f"CHANGELOG.md 缺少 [{version}] 条目")
for p in ["README.md", "docs/BUILD.md", "docs/ARCHITECTURE.md"]:
    if p == "README.md" and version and f"**{version}**" not in read(p):
        errors.append(f"README.md 未标注当前版本 {version}")

# 2. 插件元数据
for key in ["PluginClass", "PluginId", "PluginName", "PluginProvider", "PluginDescription"]:
    if key not in build:
        errors.append(f"build.gradle.kts 缺少 {key}")
for perm in ["CLASS_TRANSFORM", "LIBRARY_READ"]:
    if perm not in build:
        errors.append(f"build.gradle.kts 缺少权限 {perm}")

# 3. 入口类存在
if "io.saltpv.PvPlugin" not in build:
    errors.append("PluginClass 应为 io.saltpv.PvPlugin")
if not (root / "src/main/kotlin/io/saltpv/Screens.kt").is_file():
    errors.append("缺少 Screens.kt")
if not (root / "src/main/resources/preference_config.json").is_file():
    errors.append("缺少 preference_config.json")

# 4. 源码文件存在
kt = list((root / "src/main/kotlin/io/saltpv").glob("*.kt"))
java = list((root / "src/main/java/io/saltpv").glob("*.java"))
if len(kt) < 10 or len(java) < 5:
    errors.append(f"源码数量异常：{len(kt)} kt / {len(java)} java")

# 5. 不应提交构建产物
if list(root.glob("*.spmod")):
    errors.append("仓库根目录存在 *.spmod，应通过 Releases 分发")
if (root / "build").exists():
    errors.append("存在 build/ 目录，应被 .gitignore 排除")

# 6. 文档图片存在
for img in ["docs/images/banner.png", "docs/images/social-preview.png", "docs/images/pv-playing.png", "docs/images/pv-manager.png"]:
    if not (root / img).is_file():
        errors.append(f"缺少 {img}")

if errors:
    print("FAIL")
    for e in errors:
        print(" -", e)
    sys.exit(1)
print(f"OK  version={version}  kotlin={len(kt)}  java={len(java)}")
