package app.revanced.patches.kakaotalk.ads

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.opcode
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.returnEarly
import app.revanced.patches.kakaotalk.shared.Constants.COMPATIBILITY_KAKAOTALK
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode

internal object MeasuringBizBoardFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC),
    returnType = "V",
    parameters = listOf("I", "I"),
    filters = listOf(
        opcode(Opcode.INVOKE_STATIC),
        opcode(Opcode.MOVE_RESULT),
        opcode(Opcode.INT_TO_FLOAT),
        opcode(Opcode.CONST),
        opcode(Opcode.MUL_FLOAT_2ADDR),
        opcode(Opcode.FLOAT_TO_INT),
        opcode(Opcode.IGET),
        opcode(Opcode.IF_LE),
    ),
    custom = { method, classDef ->
        method.name == "onMeasure" && classDef.type == "Lcom/kakao/talk/widget/ad/BizBoardFrameLayout;"
    },
)

internal object BizBoardAdViewLoadAdFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "V",
    parameters = listOf(),
    custom = { method, classDef ->
        method.name == "loadAd" && classDef.type == "Lcom/kakao/adfit/ads/bizboard/BizBoardAdView;"
    },
)

internal object BizBoardAdViewOnMeasureFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC),
    returnType = "V",
    parameters = listOf("I", "I"),
    custom = { method, classDef ->
        method.name == "onMeasure" && classDef.type == "Lcom/kakao/adfit/ads/bizboard/BizBoardAdView;"
    },
)

internal object TalkBannerAdViewLoadAdFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "V",
    parameters = listOf(),
    custom = { method, classDef ->
        method.name == "loadAd" && classDef.type == "Lcom/kakao/adfit/ads/talk/TalkBannerAdView;"
    },
)

internal object TalkBannerAdViewOnMeasureFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC),
    returnType = "V",
    parameters = listOf("I", "I"),
    custom = { method, classDef ->
        method.name == "onMeasure" && classDef.type == "Lcom/kakao/adfit/ads/talk/TalkBannerAdView;"
    },
)

private val COLLAPSE_VIEW_SMALI = """
    const/4 v0, 0x0
    invoke-virtual {p0, v0, v0}, Landroid/view/View;->setMeasuredDimension(II)V
    const/16 v0, 0x8
    invoke-virtual {p0, v0}, Landroid/view/View;->setVisibility(I)V
    return-void
""".trimIndent()

@Suppress("unused")
val removeBizBoardPatch = patch(
    name = "Remove BizBoard ads",
    description = "Removes BizBoard and TalkBanner ads across tabs by blocking ad loads and collapsing ad views.",
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)

    execute {
        MeasuringBizBoardFingerprint.method.addInstructions(0, COLLAPSE_VIEW_SMALI)
        BizBoardAdViewLoadAdFingerprint.method.returnEarly()
        BizBoardAdViewOnMeasureFingerprint.method.addInstructions(0, COLLAPSE_VIEW_SMALI)
        TalkBannerAdViewLoadAdFingerprint.method.returnEarly()
        TalkBannerAdViewOnMeasureFingerprint.method.addInstructions(0, COLLAPSE_VIEW_SMALI)
    }
}
