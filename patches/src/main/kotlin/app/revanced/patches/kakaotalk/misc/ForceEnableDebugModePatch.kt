package app.revanced.patches.kakaotalk.misc

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.fieldAccess
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.revanced.patches.kakaotalk.shared.Constants.COMPATIBILITY_KAKAOTALK
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode

internal object ConfigConstructorFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.STATIC, AccessFlags.CONSTRUCTOR),
    returnType = "V",
    parameters = listOf(),
    filters = listOf(
        fieldAccess(definingClass = "Landroid/graphics/Bitmap\$CompressFormat;", name = "JPEG"),
    ),
    custom = { _, classDef -> classDef.sourceFile == "Config.kt" },
)

@Suppress("unused")
val forceEnableDebugModePatch = patch(
    name = "Force enable debug mode",
    description = "Enables debug mode in KakaoTalk (Config.kt).",
    default = false,
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)

    execute {
        val method = ConfigConstructorFingerprint.method
        val idxReturn = method.instructions.indexOfFirst { it.opcode == Opcode.RETURN_VOID }
        if (idxReturn == -1) {
            throw PatchException("Could not find RETURN_VOID in Config.<clinit>.")
        }

        val clazz = method.definingClass
        method.addInstructions(
            idxReturn,
            """
                const/4 v0, 0x1
                sput-boolean v0, $clazz->a:Z
            """.trimIndent(),
        )
    }
}
