package com.dailymasterpiece.app.ui.common

import androidx.compose.ui.layout.ContentScale
import com.dailymasterpiece.app.domain.ImageFitPolicy

/**
 * 图版统一入口：能裁切的才裁切，不能裁切的（CC BY-NC-ND）一律等比缩放。
 * 所有挂画墙、卡片、特展拼版都必须走这里，而不是直接写 ContentScale.Crop。
 */
fun artworkContentScale(url: String?): ContentScale =
    if (ImageFitPolicy.allowsCropForUrl(url)) ContentScale.Crop else ContentScale.Fit
