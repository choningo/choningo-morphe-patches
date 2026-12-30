package app.revanced.patches.kakaotalk.ghost

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.patch
import app.morphe.patcher.string
import app.revanced.patches.kakaotalk.shared.Constants.COMPATIBILITY_KAKAOTALK
import com.android.tools.smali.dexlib2.AccessFlags

internal object ActionJobBuildBodyFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    filters = listOf(
        string("chatId"),
        string("type"),
        string("linkId"),
    ),
    custom = { _, classDef -> classDef.sourceFile == "ActionJob.kt" },
)

@Suppress("unused")
val ghostModePatch = patch(
    name = "Ghost Mode",
    description = "Prevents sending your typing/action status packets to the other party.",
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)

    execute {
        // Return the empty request builder (p1) immediately without populating chatId/type/linkId.
        ActionJobBuildBodyFingerprint.method.addInstructions(
            0,
            """
                return-object p1
            """.trimIndent(),
        )
    }
}
