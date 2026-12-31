package app.revanced.patches.kakaotalk.ads

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.opcode
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.getReference
import app.revanced.patches.kakaotalk.settings.AppOnCreateFingerprint
import app.revanced.patches.kakaotalk.settings.MORPHE_SETTINGS_CLASS
import app.revanced.patches.kakaotalk.settings.morpheSettingsPatch
import app.revanced.patches.kakaotalk.shared.Constants.COMPATIBILITY_KAKAOTALK
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.reference.FieldReference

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

internal object CommonChatRoomListSubmitFingerprint : Fingerprint(
    returnType = "V",
    parameters = listOf("Ljava/util/List;", "Lkotlin/jvm/functions/Function0;"),
    custom = { _, classDef ->
        classDef.sourceFile == "CommonChatRoomListAdapter.kt"
    },
)

internal object AdChatItemFingerprint : Fingerprint(
    returnType = "I",
    parameters = listOf(),
    custom = { method, classDef ->
        method.name == "getBindingType" && classDef.sourceFile == "AdChatItem.kt"
    },
)

internal object ChatListAdChatItemFingerprint : Fingerprint(
    returnType = "I",
    parameters = listOf(),
    custom = { method, classDef ->
        method.name == "getBindingType" && classDef.sourceFile == "ChatListAdChatItem.kt"
    },
)

internal object OpenChatAdChatItemFingerprint : Fingerprint(
    returnType = "I",
    parameters = listOf(),
    custom = { method, classDef ->
        method.name == "getBindingType" && classDef.sourceFile == "OpenChatAdChatItem.kt"
    },
)

internal object ChatRoomListAdChatBindingFingerprint : Fingerprint(
    parameters = listOf("Landroid/view/View;"),
    custom = { method, classDef ->
        method.name == "a" && classDef.sourceFile == "ChatRoomListAdChatBinding.java"
    },
)

internal object ListAdapterSubmitListFingerprint : Fingerprint(
    returnType = "V",
    parameters = listOf("Ljava/util/List;"),
    custom = { method, classDef ->
        method.name == "submitList" && classDef.sourceFile == "ListAdapter.java"
    },
)

internal object ListAdapterSubmitListWithCallbackFingerprint : Fingerprint(
    returnType = "V",
    parameters = listOf("Ljava/util/List;", "Ljava/lang/Runnable;"),
    custom = { method, classDef ->
        method.name == "submitList" && classDef.sourceFile == "ListAdapter.java"
    },
)

private val COLLAPSE_VIEW_SMALI = """
    invoke-static {}, $MORPHE_SETTINGS_CLASS->isRemoveAdsEnabled()Z
    move-result v0
    if-eqz v0, :ads_enabled_collapse
    const/4 v0, 0x0
    invoke-virtual {p0, v0, v0}, Landroid/view/View;->setMeasuredDimension(II)V
    const/16 v0, 0x8
    invoke-virtual {p0, v0}, Landroid/view/View;->setVisibility(I)V
    return-void
    :ads_enabled_collapse
""".trimIndent()

private fun guardZeroLocalLoadAd(method: app.morphe.patcher.util.proxy.mutableTypes.MutableMethod) {
    val firstInsn = method.instructions.firstOrNull()
        ?: throw PatchException("Empty loadAd() method in ${method.definingClass}.")
    if (firstInsn.opcode != Opcode.IGET_OBJECT) {
        throw PatchException("Expected IGET_OBJECT at index 0 in ${method.definingClass}->loadAd().")
    }
    val delegateType = firstInsn.getReference<FieldReference>()?.type
        ?: throw PatchException("Missing FieldReference in ${method.definingClass}->loadAd().")

    // Zero-local-register safe guard: p0 is v0, overwritten by IGET_OBJECT at index 0.
    // After index 0, v0 holds the delegate object; guardAdTarget returns null when ads are blocked.
    method.addInstructions(
        1,
        """
            invoke-static {v0}, $MORPHE_SETTINGS_CLASS->guardAdTarget(Ljava/lang/Object;)Ljava/lang/Object;
            move-result-object v0
            if-nez v0, :guard_allow_load
            return-void
            :guard_allow_load
            check-cast v0, $delegateType
        """.trimIndent(),
    )
}

@Suppress("unused")
val removeBizBoardPatch = patch(
    name = "Remove BizBoard ads",
    description = "Removes BizBoard and TalkBanner ads across tabs (toggleable in Morphe Settings).",
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)
    dependsOn(morpheSettingsPatch)

    execute {
        MeasuringBizBoardFingerprint.method.addInstructions(0, COLLAPSE_VIEW_SMALI)
        guardZeroLocalLoadAd(BizBoardAdViewLoadAdFingerprint.method)
        BizBoardAdViewOnMeasureFingerprint.method.addInstructions(0, COLLAPSE_VIEW_SMALI)
        guardZeroLocalLoadAd(TalkBannerAdViewLoadAdFingerprint.method)
        TalkBannerAdViewOnMeasureFingerprint.method.addInstructions(0, COLLAPSE_VIEW_SMALI)

        // Filter out ad RecyclerView items completely from Chat / OpenChat / SilentChat / Channel adapters
        // so zero blank space remains where BizBoard / inline native ads used to sit.
        val adChatItemClass = AdChatItemFingerprint.originalClassDef.type
        val chatListAdItemClass = ChatListAdChatItemFingerprint.originalClassDef.type
        val openChatAdItemClass = OpenChatAdChatItemFingerprint.originalClassDef.type
        AppOnCreateFingerprint.method.addInstructions(
            0,
            """
                const-class v0, $adChatItemClass
                invoke-static {v0}, $MORPHE_SETTINGS_CLASS->registerAdItemClass(Ljava/lang/Class;)V
                const-class v0, $chatListAdItemClass
                invoke-static {v0}, $MORPHE_SETTINGS_CLASS->registerAdItemClass(Ljava/lang/Class;)V
                const-class v0, $openChatAdItemClass
                invoke-static {v0}, $MORPHE_SETTINGS_CLASS->registerAdItemClass(Ljava/lang/Class;)V
            """.trimIndent(),
        )
        val filterChatListSmali = """
            invoke-static {p1}, $MORPHE_SETTINGS_CLASS->filterChatListAds(Ljava/util/List;)Ljava/util/List;
            move-result-object p1
        """.trimIndent()
        CommonChatRoomListSubmitFingerprint.method.addInstructions(0, filterChatListSmali)
        ListAdapterSubmitListFingerprint.method.addInstructions(0, filterChatListSmali)
        ListAdapterSubmitListWithCallbackFingerprint.method.addInstructions(0, filterChatListSmali)
        ChatRoomListAdChatBindingFingerprint.method.addInstructions(
            0,
            """
                invoke-static {p0}, $MORPHE_SETTINGS_CLASS->collapseAdView(Landroid/view/View;)V
            """.trimIndent(),
        )
    }
}
