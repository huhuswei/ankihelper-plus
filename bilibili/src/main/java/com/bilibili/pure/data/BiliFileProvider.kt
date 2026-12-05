package com.bilibili.pure.data

import androidx.core.content.FileProvider

/**
 * bilibili 模块专用 FileProvider（宿主 ankihelper 已有自己的 FileProvider，
 * 这里用子类区分 authority，避免 Manifest 合并冲突）。
 */
class BiliFileProvider : FileProvider()
