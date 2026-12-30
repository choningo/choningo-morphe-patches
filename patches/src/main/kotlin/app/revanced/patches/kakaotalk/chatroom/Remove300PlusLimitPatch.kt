package app.revanced.patches.kakaotalk.chatroom

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.morphe.patcher.string
import app.morphe.patcher.util.getReference
import app.revanced.patches.kakaotalk.shared.Constants.COMPATIBILITY_KAKAOTALK
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10t
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction22t
import com.android.tools.smali.dexlib2.iface.reference.StringReference

internal object Limit300PlusBaseChatRoomFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC),
    returnType = "V",
    filters = listOf(
        string("300+"),
    ),
    custom = { _, classDef -> classDef.sourceFile == "BaseChatRoomItemViewHolder.kt" },
)

internal object Limit300PlusOpenChatRoomFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "V",
    parameters = listOf(),
    filters = listOf(
        string("300+"),
    ),
    custom = { _, classDef -> classDef.sourceFile == "OpenLinkChatsItem.kt" },
)

internal object Limit300PlusSilentChatRoomFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "V",
    parameters = listOf(),
    filters = listOf(
        string("300+"),
    ),
    custom = { _, classDef -> classDef.sourceFile == "SilentChatRoomItem.kt" },
)

private fun Fingerprint.patch300PlusClamp() {
    val insns = method.instructions
    val strIdx = insns.indexOfFirst { insn ->
        insn.opcode == Opcode.CONST_STRING &&
            insn.getReference<StringReference>()?.string == "300+"
    }
    if (strIdx <= 0) {
        throw PatchException("Could not find '300+' string in ${method.name}.")
    }

    val ifLt = insns.getOrNull(strIdx - 1) as? BuilderInstruction22t
    if (ifLt == null || ifLt.opcode != Opcode.IF_LT) {
        throw PatchException("Expected IF_LT right before '300+' in ${method.name}.")
    }

    method.replaceInstruction(strIdx - 1, BuilderInstruction10t(Opcode.GOTO, ifLt.target))
}

@Suppress("unused")
val remove300PlusLimitBaseChatRoomPatch = patch(
    name = "Disable 300+ unread limit (BaseChatRoom)",
    description = "Always show the real unread count instead of '300+' in base and silent chatroom lists.",
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)

    execute {
        Limit300PlusBaseChatRoomFingerprint.patch300PlusClamp()
        runCatching { Limit300PlusSilentChatRoomFingerprint.patch300PlusClamp() }
    }
}

@Suppress("unused")
val remove300PlusLimitOpenChatRoomPatch = patch(
    name = "Disable 300+ unread limit (OpenChatRoom)",
    description = "Always show the real unread count instead of '300+' in open chatroom lists.",
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)

    execute {
        Limit300PlusOpenChatRoomFingerprint.patch300PlusClamp()
    }
}
