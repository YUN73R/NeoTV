#!/bin/bash
# 在 GitHub 创建 Release 并上传正式版 APK（需要能访问 api.github.com）
# 用法：./release-github.sh
# token 从 git 凭据管理器读取，无需手动填

set -e
cd "$(dirname "$0")"

REPO="YUN73R/NeoTV"
TAG="v0.2.0"
APK="app-release.apk"

if [ ! -f "$APK" ]; then
  echo "错误：找不到 $APK，请先打包正式版并复制到项目根目录"
  exit 1
fi

TOKEN=$(printf "protocol=https\nhost=github.com\n\n" | git credential fill 2>/dev/null | grep '^password=' | sed 's/^password=//')
if [ -z "$TOKEN" ]; then
  echo "错误：未找到 GitHub 凭据，请先 git credential-manager github login"
  exit 1
fi

API="https://api.github.com/repos/$REPO/releases"
HDR_AUTH="Authorization: Bearer $TOKEN"
HDR_ACCEPT="Accept: application/vnd.github+json"

echo "== 检查是否已有同名 Release =="
EXIST=$(curl -s -H "$HDR_AUTH" -H "$HDR_ACCEPT" "$API/tags/$TAG" | grep -o '"id": [0-9]*' | head -1 | grep -o '[0-9]*' || true)
if [ -n "$EXIST" ]; then
  echo "Release $TAG 已存在（id=$EXIST），跳过创建，仅上传/更新 APK"
  RELEASE_ID="$EXIST"
else
  echo "== 创建 Release $TAG =="
  CHANGELOG=$(python3 -c 'import json; print(json.load(open("version.json")).get("changelog",""))')
  BODY=$(python3 -c 'import json,sys; print(json.dumps({"tag_name":sys.argv[1],"name":"NeoTV "+sys.argv[1],"body":sys.argv[2],"draft":False,"prerelease":False}))' "$TAG" "$CHANGELOG")
  CREATED=$(curl -s -H "$HDR_AUTH" -H "$HDR_ACCEPT" -X POST "$API" -d "$BODY")
  RELEASE_ID=$(echo "$CREATED" | grep -o '"id": [0-9]*' | head -1 | grep -o '[0-9]*' || true)
  if [ -z "$RELEASE_ID" ]; then
    echo "创建失败：$CREATED"
    exit 1
  fi
  echo "Release 创建成功，id=$RELEASE_ID"
fi

echo "== 上传 APK 到 Release =="
UPLOAD_URL="https://uploads.github.com/repos/$REPO/releases/$RELEASE_ID/assets?name=$APK"
RESULT=$(curl -s -H "$HDR_AUTH" -H "$HDR_ACCEPT" -H "Content-Type: application/octet-stream" \
  -X POST --data-binary "@$APK" "$UPLOAD_URL")
DOWNLOAD_URL=$(echo "$RESULT" | grep -o '"browser_download_url": "[^"]*"' | head -1 | sed 's/.*: "//; s/"//')
if [ -n "$DOWNLOAD_URL" ]; then
  echo "上传成功："
  echo "  $DOWNLOAD_URL"
  echo ""
  echo "如需让 App 从 Release 下载，请把 version.json 的 apkUrl 改为上面的直链，重新提交推送。"
else
  echo "上传失败：$RESULT"
  exit 1
fi
