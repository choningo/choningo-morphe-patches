package app.revanced.patches.kakaotalk.ghost

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.patch
import app.morphe.patcher.string
import app.revanced.patches.kakaotalk.settings.MORPHE_SETTINGS_CLASS
import app.revanced.patches.kakaotalk.settings.morpheSettingsPatch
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
    description = "Prevents sending your typing/action status packets to the other party (toggleable in Morphe Settings).",
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)
    dependsOn(morpheSettingsPatch)

    execute {
        ActionJobBuildBodyFingerprint.method.addInstructions(
            0,
            """
                invoke-static {}, $MORPHE_SETTINGS_CLASS->isGhostModeEnabled()Z
                move-result v0
                if-eqz v0, :ghost_disabled
                return-object p1
                :ghost_disabled
            """.trimIndent(),
        )
    }
}
