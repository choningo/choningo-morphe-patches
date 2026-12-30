package app.revanced.patches.kakaotalk.ads

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.opcode
import app.morphe.patcher.patch.patch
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

@Suppress("unused")
val removeBizBoardPatch = patch(
    name = "Remove BizBoard ads",
    description = "Removes the BizBoard ad by forcing its dimensions to 0x0 and visibility to GONE in onMeasure.",
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)

    execute {
        MeasuringBizBoardFingerprint.method.addInstructions(
            0,
            """
                const/4 v0, 0x0
                invoke-virtual {p0, v0, v0}, Landroid/view/View;->setMeasuredDimension(II)V
                const/16 v0, 0x8
                invoke-virtual {p0, v0}, Landroid/view/View;->setVisibility(I)V
                return-void
            """.trimIndent(),
        )
    }
}
