package app.revanced.patches.kakaotalk.ads

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.methodCall
import app.morphe.patcher.patch.patch
import app.morphe.patcher.string
import app.morphe.patcher.util.getReference
import app.morphe.patcher.util.returnEarly
import app.revanced.patches.kakaotalk.shared.Constants.COMPATIBILITY_KAKAOTALK
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference

internal object FriendFeedChipBizBoardLoadAFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "V",
    parameters = listOf(),
    filters = listOf(
        methodCall(definingClass = "Lcom/kakao/adfit/ads/talk/TalkNativeAdBinder;", name = "unbind"),
    ),
    custom = { method, classDef ->
        classDef.sourceFile == "FriendFeedChipBizBoardAdViewModel.kt" && method.name == "a"
    },
)

internal object FriendFeedChipBizBoardLoadBFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "V",
    parameters = listOf(),
    filters = listOf(
        methodCall(definingClass = "Lcom/kakao/adfit/ads/talk/TalkNativeAdBinder;", name = "unbind"),
    ),
    custom = { method, classDef ->
        classDef.sourceFile == "FriendFeedChipBizBoardAdViewModel.kt" && method.name == "b"
    },
)

internal object FriendFeedChipFeedAdLoadFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC, AccessFlags.FINAL),
    returnType = "Ljava/lang/Object;",
    filters = listOf(
        string("call to 'resume' before 'invoke' with coroutine"),
    ),
    custom = { _, classDef ->
        classDef.sourceFile == "FriendFeedChipFeedAdViewModel.kt"
    },
)

internal object FriendFeedChipItemFactoryFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "Ljava/lang/Object;",
    filters = listOf(
        string("SLOT_ELIMINATED"),
        string("my_timeline_content"),
    ),
    custom = { _, classDef ->
        classDef.sourceFile == "FriendFeedChipItemFactory.kt"
    },
)

@Suppress("unused")
val disableFriendFeedAdsPatch = patch(
    name = "Disable Friend Feed ads",
    description = "Stops the KakaoTalk 26.x Friends tab feed from loading sponsored Feed/BizBoard ads " +
        "and drops empty BizBoard placeholder slots while keeping Updated Profiles intact.",
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)

    execute {
        FriendFeedChipBizBoardLoadAFingerprint.method.returnEarly()
        FriendFeedChipBizBoardLoadBFingerprint.method.returnEarly()

        FriendFeedChipFeedAdLoadFingerprint.method.addInstructions(
            0,
            """
                sget-object v0, Lkotlin/Unit;->a:Lkotlin/Unit;
                return-object v0
            """.trimIndent(),
        )

        // In FriendFeedChipItemFactory.a, skip Collection.add() for the BizBoard ad card item
        // created right after checking TalkNativeAdBinder (a$b$b).
        val factoryMethod = FriendFeedChipItemFactoryFingerprint.method
        val insns = factoryMethod.instructions
        val binderCheckIdx = insns.indexOfFirst { insn ->
            insn.opcode == Opcode.INSTANCE_OF &&
                insn.getReference<TypeReference>()?.type?.contains("friendv2/screen/maintab/chip/feed/a\$b\$b;") == true
        }
        if (binderCheckIdx >= 0) {
            val addIdx = (binderCheckIdx until minOf(binderCheckIdx + 20, insns.size)).firstOrNull { i ->
                insns[i].opcode == Opcode.INVOKE_INTERFACE &&
                    insns[i].getReference<MethodReference>()?.let {
                        it.definingClass == "Ljava/util/Collection;" && it.name == "add"
                    } == true
            }
            if (addIdx != null) {
                factoryMethod.replaceInstruction(addIdx, "nop")
            }
        }
    }
}
