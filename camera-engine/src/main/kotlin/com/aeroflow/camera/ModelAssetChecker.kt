package com.aeroflow.camera

import android.content.Context
import com.aeroflow.core.model.ModelAssetStatus
import com.aeroflow.core.util.AeroFlowConstants

/**
 * Verifies that offline MediaPipe `.task` model bundles are present and non-empty
 * inside the app's `assets/` directory.
 */
object ModelAssetChecker {

    fun check(context: Context): ModelAssetStatus {
        val assets = context.applicationContext.assets
        return ModelAssetStatus(
            handReady = isAssetPresentAndNonEmpty(assets, AeroFlowConstants.HAND_LANDMARKER_MODEL_ASSET),
            faceReady = isAssetPresentAndNonEmpty(assets, AeroFlowConstants.FACE_LANDMARKER_MODEL_ASSET),
            poseReady = isAssetPresentAndNonEmpty(assets, AeroFlowConstants.POSE_LANDMARKER_MODEL_ASSET)
        )
    }

    private fun isAssetPresentAndNonEmpty(
        assets: android.content.res.AssetManager,
        assetName: String
    ): Boolean {
        return try {
            assets.open(assetName).use { stream ->
                stream.read() != -1
            }
        } catch (_: Throwable) {
            false
        }
    }
}
