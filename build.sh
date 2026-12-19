#!/usr/bin/env bash
# ============================================================================
#  KKOP v5.2.0  独立构建脚本（不依赖 Gradle / gradlew）
#  适用：Bukkit / Arclight 1.20.1，Java 17
#
#  用法：
#      Linux/Mac :  chmod +x build.sh && ./build.sh
#      Windows   :  见 build.bat / build.ps1
#
#  产物：build/libs/kkop-plugin.jar
#
#  说明：gradlew.bat 之所以跑不起来，是因为项目里缺少
#        gradle/wrapper/gradle-wrapper.jar（只有 .properties）。
#        本脚本直接用 javac + jar 构建，绕开 Gradle Wrapper。
# ============================================================================
set -e

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$PROJECT_DIR"

LIBS_DIR="libs"
BUILD_DIR="build"
CLASSES_DIR="$BUILD_DIR/classes"
OUT_DIR="$BUILD_DIR/libs"
OUT_JAR="$OUT_DIR/kkop-plugin.jar"
SRC_DIR="src/main/java"
RES_DIR="src/main/resources"

GSON_VER="2.10.1"
GSON_JAR="$LIBS_DIR/gson-$GSON_VER.jar"
PAPER_JAR="$LIBS_DIR/paper-api-1.20.1.jar"
ADV_VER="4.14.0"
ADV_JAR="$LIBS_DIR/adventure-api-$ADV_VER.jar"
ADVKEY_JAR="$LIBS_DIR/adventure-key-$ADV_VER.jar"
BUNGEE_JAR="$LIBS_DIR/bungeecord-chat-1.20-R0.1.jar"

GSON_URL="https://repo1.maven.org/maven2/com/google/code/gson/gson/$GSON_VER/gson-$GSON_VER.jar"
ADV_URL="https://repo1.maven.org/maven2/net/kyori/adventure-api/$ADV_VER/adventure-api-$ADV_VER.jar"
ADVKEY_URL="https://repo1.maven.org/maven2/net/kyori/adventure-key/$ADV_VER/adventure-key-$ADV_VER.jar"
BUNGEE_URL="https://repo1.maven.org/maven2/net/md-5/bungeecord-chat/1.20-R0.1/bungeecord-chat-1.20-R0.1.jar"
# paper-api 为 SNAPSHOT，官方仓库文件名带时间戳，这里给出多个候选依次尝试
PAPER_URLS=(
  "https://repo.papermc.io/repository/maven-public/io/papermc/paper/paper-api/1.20.1-R0.1-SNAPSHOT/paper-api-1.20.1-R0.1-SNAPSHOT.jar"
  "https://maven.aliyun.com/repository/public/io/papermc/paper/paper-api/1.20.1-R0.1-SNAPSHOT/paper-api-1.20.1-R0.1-SNAPSHOT.jar"
)

log() { printf '\033[36m[build]\033[0m %s\n' "$1"; }
err() { printf '\033[31m[错误]\033[0m %s\n' "$1" >&2; }
ok()  { printf '\033[32m[完成]\033[0m %s\n' "$1"; }

# ---------------------------------------------------------------- 1. 找 JDK 17
find_javac() {
  if [ -n "$JAVA_HOME" ] && [ -x "$JAVA_HOME/bin/javac" ]; then
    echo "$JAVA_HOME/bin/javac"; return 0
  fi
  if command -v javac >/dev/null 2>&1; then
    command -v javac; return 0
  fi
  # 常见安装路径兜底
  for d in /usr/lib/jvm/java-17-openjdk-* /usr/lib/jvm/jdk-17* \
           /opt/java/jdk-17* "/c/Program Files/Java/jdk-17"* \
           "/c/Program Files/Eclipse Adoptium/jdk-17"*; do
    if [ -x "$d/bin/javac" ]; then echo "$d/bin/javac"; return 0; fi
  done
  return 1
}

log "检查 JDK..."
if ! JAVAC="$(find_javac)"; then
  err "未找到 javac。请安装 JDK 17 并设置 JAVA_HOME。"
  exit 1
fi
JAVA_MAJOR="$("$JAVAC" -version 2>&1 | sed -E 's/^javac ([0-9]+).*/\1/')"
log "使用编译器: $JAVAC (Java $JAVA_MAJOR)"
if [ "$JAVA_MAJOR" -lt 17 ] 2>/dev/null; then
  err "需要 Java 17 或更高版本，当前为 $JAVA_MAJOR。"
  exit 1
fi

mkdir -p "$LIBS_DIR"

# ------------------------------------------------------------------ 2. 拉依赖
download() {
  local url="$1" dest="$2"
  if command -v curl >/dev/null 2>&1; then
    curl -fsSL --connect-timeout 20 -o "$dest" "$url" && return 0
  fi
  if command -v wget >/dev/null 2>&1; then
    wget -q -T 20 -O "$dest" "$url" && return 0
  fi
  return 1
}

if [ -f "$GSON_JAR" ]; then
  log "已存在 Gson: $GSON_JAR"
else
  log "下载 Gson $GSON_VER ..."
  if download "$GSON_URL" "$GSON_JAR" && [ -s "$GSON_JAR" ]; then
    ok "Gson 下载完成"
  else
    rm -f "$GSON_JAR"
    err "Gson 下载失败。请手动下载后放到: $PWD/$GSON_JAR"
    err "  $GSON_URL"
    exit 1
  fi
fi

# paper-api 1.20.1 的编译期传递依赖：adventure-api 与 bungeecord-chat
if [ -f "$ADV_JAR" ]; then
  log "已存在 adventure-api: $ADV_JAR"
else
  log "下载 adventure-api $ADV_VER ..."
  if download "$ADV_URL" "$ADV_JAR" && [ -s "$ADV_JAR" ]; then
    ok "adventure-api 下载完成"
  else
    rm -f "$ADV_JAR"
    err "adventure-api 下载失败。请手动下载后放到: $PWD/$ADV_JAR"
    err "  $ADV_URL"
    exit 1
  fi
fi

if [ -f "$ADVKEY_JAR" ]; then
  log "已存在 adventure-key: $ADVKEY_JAR"
else
  log "下载 adventure-key $ADV_VER ..."
  if download "$ADVKEY_URL" "$ADVKEY_JAR" && [ -s "$ADVKEY_JAR" ]; then
    ok "adventure-key 下载完成"
  else
    rm -f "$ADVKEY_JAR"
    err "adventure-key 下载失败。请手动下载后放到: $PWD/$ADVKEY_JAR"
    err "  $ADVKEY_URL"
    exit 1
  fi
fi

if [ -f "$BUNGEE_JAR" ]; then
  log "已存在 bungeecord-chat: $BUNGEE_JAR"
else
  log "下载 bungeecord-chat 1.20-R0.1 ..."
  if download "$BUNGEE_URL" "$BUNGEE_JAR" && [ -s "$BUNGEE_JAR" ]; then
    ok "bungeecord-chat 下载完成"
  else
    rm -f "$BUNGEE_JAR"
    err "bungeecord-chat 下载失败。请手动下载后放到: $PWD/$BUNGEE_JAR"
    err "  $BUNGEE_URL"
    exit 1
  fi
fi

if [ -f "$PAPER_JAR" ]; then
  log "已存在 paper-api: $PAPER_JAR"
else
  log "下载 paper-api 1.20.1 ..."
  got=0
  for u in "${PAPER_URLS[@]}"; do
    if download "$u" "$PAPER_JAR" && [ -s "$PAPER_JAR" ]; then got=1; break; fi
    rm -f "$PAPER_JAR"
  done
  if [ "$got" = "1" ]; then
    ok "paper-api 下载完成"
  else
    err ""
    err "paper-api 自动下载失败（SNAPSHOT 文件名不稳定是常见原因）。"
    err "请手动下载 paper-api 1.20.1 并保存为: $PWD/$PAPER_JAR"
    err "  推荐地址: https://repo.papermc.io/#browse/browse:maven-public:io%2Fpapermc%2Fpaper%2Fpaper-api"
    err "  或用已启动过的服务端里的 paper-api / spigot-api jar 代替。"
    exit 1
  fi
fi

# 校验下载到的确实是 zip/jar
for j in "$GSON_JAR" "$PAPER_JAR"; do
  if ! head -c 2 "$j" 2>/dev/null | grep -q "PK"; then
    err "$j 不是有效的 jar（可能是 HTML 错误页）。请删除后重新下载。"
    exit 1
  fi
done

# -------------------------------------------------------------------- 3. 编译
log "清理并编译..."
if [ -d "$CLASSES_DIR" ]; then
  # 某些文件系统上 rm -rf 对深目录会失败，这里逐层删除兜底
  find "$CLASSES_DIR" -mindepth 1 -delete >/dev/null 2>&1 || rm -rf "$CLASSES_DIR" || true
fi
mkdir -p "$CLASSES_DIR"

find "$SRC_DIR" -name '*.java' > "$BUILD_DIR/sources.txt"
# --release 17: 无论用哪个 JDK 版本编译，产物字节码都锁定为 Java 17，
# 避免用 JDK 21 编译出 version 65 字节码导致 Java 17 服务端加载失败。
"$JAVAC" -encoding UTF-8 --release 17 -nowarn \
  -cp "$PAPER_JAR:$GSON_JAR:$ADV_JAR:$ADVKEY_JAR:$BUNGEE_JAR" \
  -d "$CLASSES_DIR" \
  @"$BUILD_DIR/sources.txt"
ok "编译通过（0 error）"

# -------------------------------------------------------------- 4. 资源与依赖
log "复制资源文件..."
if [ -d "$RES_DIR" ]; then cp -r "$RES_DIR"/. "$CLASSES_DIR"/; fi

log "合并 Gson 到产物（避免运行时依赖服务器 classpath）..."
TMP_GSON="$BUILD_DIR/_gson"
rm -rf "$TMP_GSON"; mkdir -p "$TMP_GSON"
(cd "$TMP_GSON" && unzip -qo "$PROJECT_DIR/$GSON_JAR")
# 只保留 class，剔除签名等元信息
rm -rf "$TMP_GSON/META-INF"
cp -r "$TMP_GSON"/. "$CLASSES_DIR"/

# ------------------------------------------------------------------- 5. 打包
mkdir -p "$OUT_DIR"
rm -f "$OUT_JAR"
JAR_TOOL="$JAVAC"
JAR_BIN="$(dirname "$JAVAC")/jar"
[ -x "$JAR_BIN" ] || JAR_BIN="$(command -v jar || true)"
if [ -z "$JAR_BIN" ]; then err "未找到 jar 工具"; exit 1; fi

(cd "$CLASSES_DIR" && "$JAR_BIN" cf "$PROJECT_DIR/$OUT_JAR" .)
ok "已生成: $PWD/$OUT_JAR"

echo
log "部署：把 $OUT_JAR 复制到服务器的 plugins/ 目录并重启服务端。"
log "首次启动后在服务端窗口执行: kklctpop <你的游戏名>"
