package app.revanced.patches.kakaotalk.shared

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility

object Constants {
    val COMPATIBILITY_KAKAOTALK = Compatibility(
        name = "KakaoTalk",
        packageName = "com.kakao.talk",
        apkFileType = ApkFileType.APKM,
        appIconColor = 0xFEE500,
        targets = listOf(
            AppTarget(
                version = "26.11.1",
            ),
        ),
    )
}
