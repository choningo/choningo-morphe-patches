package app.revanced.patches.kakaotalk.send

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.revanced.patches.kakaotalk.settings.MORPHE_SETTINGS_CLASS
import app.revanced.patches.kakaotalk.settings.morpheSettingsPatch
import app.revanced.patches.kakaotalk.shared.Constants.COMPATIBILITY_KAKAOTALK
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction

internal object AllowSwipeReplyToFeedFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "I",
    custom = { method, classDef ->
        method.name == "getMovementFlags" &&
            classDef.sourceFile == "ChatLogItemTouchHelperCallback.kt"
    },
)

@Suppress("unused")
val allowReplyToFeedPatch = patch(
    name = "Allow reply to feed",
    description = "Allows swipe-replying to feed messages in chat rooms (toggleable in Morphe Settings).",
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)
    dependsOn(morpheSettingsPatch)

    execute {
        val method = AllowSwipeReplyToFeedFingerprint.method
        val insns = method.instructions

        val ifNezIdx = insns.indexOfFirst { it.opcode == Opcode.IF_NEZ }
        if (ifNezIdx <= 0) {
            throw PatchException("Could not find IF_NEZ feed check in ChatLogItemTouchHelperCallback.")
        }

        val reg = (insns[ifNezIdx] as OneRegisterInstruction).registerA
        method.addInstructions(
            ifNezIdx,
            """
                invoke-static {v$reg}, $MORPHE_SETTINGS_CLASS->filterIsFeed(Z)Z
                move-result v$reg
            """.trimIndent(),
        )
    }
}
