package app.revanced.patches.kakaotalk.misc

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.fieldAccess
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.stringOption
import app.morphe.patcher.string
import app.morphe.patcher.util.getReference
import app.revanced.patches.kakaotalk.shared.Constants.COMPATIBILITY_KAKAOTALK
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21c
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference

internal object ChangeModelFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC, AccessFlags.FINAL),
    returnType = "Ljava/lang/String;",
    parameters = listOf(),
    filters = listOf(
        fieldAccess(definingClass = "Landroid/os/Build;", name = "MODEL"),
        fieldAccess(definingClass = "Ljava/util/Locale;", name = "US"),
        string("\\s"),
        string("-"),
    ),
    custom = { _, classDef -> classDef.sourceFile == "MemorialApplyScreen.kt" },
)

@Suppress("unused")
val changeModelPatch = patch(
    name = "Change model",
    description = "Changes the reported device model string (e.g. for sub-device tablet mode).",
    default = false,
) {
    val model by stringOption(
        key = "model",
        default = "SM-P610",
        title = "Model",
        description = "Device model to report (e.g. SM-P610 or SM-X926N).",
    )

    compatibleWith(COMPATIBILITY_KAKAOTALK)

    execute {
        val method = ChangeModelFingerprint.method
        val insns = method.instructions

        val modelIdx = insns.indexOfFirst { insn ->
            insn.opcode == Opcode.SGET_OBJECT &&
                insn.getReference<FieldReference>()?.let {
                    it.definingClass == "Landroid/os/Build;" && it.name == "MODEL"
                } == true
        }
        if (modelIdx == -1) {
            throw PatchException("Could not find Build.MODEL access.")
        }

        val reg = (insns[modelIdx] as OneRegisterInstruction).registerA
        method.replaceInstruction(
            modelIdx,
            BuilderInstruction21c(
                Opcode.CONST_STRING,
                reg,
                ImmutableStringReference(model ?: "SM-P610"),
            ),
        )
    }
}
