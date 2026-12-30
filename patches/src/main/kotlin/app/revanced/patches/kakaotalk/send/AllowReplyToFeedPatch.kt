package app.revanced.patches.kakaotalk.send

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.revanced.patches.kakaotalk.shared.Constants.COMPATIBILITY_KAKAOTALK
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11n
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
    description = "Allows swipe-replying to feed messages in chat rooms.",
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)

    execute {
        val method = AllowSwipeReplyToFeedFingerprint.method
        val insns = method.instructions

        // In 26.11.1 getMovementFlags:
        //   invoke-static {v2}, Lgpc;->b(Lepc;)Z  (isFeed)
        //   move-result v2
        //   if-nez v2, ...
        val ifNezIdx = insns.indexOfFirst { it.opcode == Opcode.IF_NEZ }
        if (ifNezIdx <= 0) {
            throw PatchException("Could not find IF_NEZ feed check in ChatLogItemTouchHelperCallback.")
        }

        val reg = (insns[ifNezIdx] as OneRegisterInstruction).registerA
        method.addInstruction(
            ifNezIdx,
            BuilderInstruction11n(Opcode.CONST_4, reg, 0x0),
        )
    }
}
