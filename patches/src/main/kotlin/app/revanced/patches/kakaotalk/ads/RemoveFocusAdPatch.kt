package app.revanced.patches.kakaotalk.ads

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.patch
import app.morphe.patcher.string
import app.revanced.patches.kakaotalk.settings.MORPHE_SETTINGS_CLASS
import app.revanced.patches.kakaotalk.settings.morpheSettingsPatch
import app.revanced.patches.kakaotalk.shared.Constants.COMPATIBILITY_KAKAOTALK
import com.android.tools.smali.dexlib2.AccessFlags

internal object LoadFocusAdFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC),
    returnType = "Z",
    parameters = listOf("Lcom/kakao/adfit/ads/focus/FocusAdLoader\$OnAdLoadListener;"),
    filters = listOf(
        string(" owner is destroyed."),
        string("Request Focus AD"),
    ),
)

@Suppress("unused")
val removeFocusAdPatch = patch(
    name = "Remove focus ad",
    description = "Removes Focus ads loaded via AdFit FocusAdLoader (toggleable in Morphe Settings).",
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)
    dependsOn(morpheSettingsPatch)

    execute {
        LoadFocusAdFingerprint.method.addInstructions(
            0,
            """
                invoke-static {}, $MORPHE_SETTINGS_CLASS->isRemoveAdsEnabled()Z
                move-result v0
                if-eqz v0, :ads_enabled_focus
                const/4 v0, 0x1
                return v0
                :ads_enabled_focus
            """.trimIndent(),
        )
    }
}
