package com.vestra.app.ui.profile

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.vestra.core.data.prompt.ExternalPromptBuilder
import com.vestra.core.data.repository.PreferencesRepository
import com.vestra.core.data.repository.ProfileRepository
import com.vestra.core.imaging.AssetFileStore
import com.vestra.core.imaging.ImageImportProcessor
import com.vestra.core.imaging.ImageImportResult
import com.vestra.core.model.BodyLandmarks
import com.vestra.core.model.BodyMeasurements
import com.vestra.core.model.BodyModel
import com.vestra.core.model.GenderPresentation
import com.vestra.core.model.UnitConverter
import com.vestra.core.model.UnitSystem
import com.vestra.core.model.UserProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.roundToInt

data class ProfileUiState(
    val displayName: String = "",
    val unitSystem: UnitSystem = UnitSystem.METRIC,
    val heightCmInput: String = "",
    val heightFeetInput: String = "",
    val heightInchesInput: String = "",
    val weightInput: String = "",
    val ageInput: String = "",
    val genderPresentation: GenderPresentation = GenderPresentation.NEUTRAL,
    val shoulderWidthInput: String = "",
    val chestInput: String = "",
    val waistInput: String = "",
    val hipInput: String = "",
    val inseamInput: String = "",
    val activeBodyModel: BodyModel? = null,
    val referencePhotoUri: String? = null,
    val isBodyAssetMissing: Boolean = false,
    val removeSolidBgOnImport: Boolean = true,
    val isImportingAsset: Boolean = false,
    val hasSavedProfile: Boolean = false,
    val validationError: String? = null,
    val statusMessage: String? = null,
    val generatedPrompt: String? = null,
    val chatGptUrl: String? = null,
    val showExternalAssetSheet: Boolean = false,
    val showLandmarkEditor: Boolean = false,
    val storageUsageMb: Double = 0.0
)

class ProfileViewModel(
    private val profileRepository: ProfileRepository,
    private val preferencesRepository: PreferencesRepository,
    private val imageImportProcessor: ImageImportProcessor,
    private val assetFileStore: AssetFileStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProfileUiState())
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    private var lastLoadedProfileId: Long? = null

    init {
        viewModelScope.launch {
            combine(
                profileRepository.observeProfile(),
                profileRepository.observeActiveBodyModel(),
                preferencesRepository.observePreferences()
            ) { profile, bodyModel, prefs ->
                Triple(profile, bodyModel, prefs)
            }.collect { (profile, bodyModel, prefs) ->
                val missing = bodyModel != null && !assetFileStore.assetExists(bodyModel.imageUri)
                val bytes = assetFileStore.calculateTotalStorageBytes()
                val mb = (bytes / (1024.0 * 1024.0) * 100.0).roundToInt() / 100.0
                if (profile != null && lastLoadedProfileId == null) {
                    lastLoadedProfileId = profile.id
                    populateFromProfile(profile, bodyModel, missing, mb)
                } else {
                    _uiState.update { state ->
                        state.copy(
                            activeBodyModel = bodyModel,
                            referencePhotoUri = bodyModel?.referencePhotoUri ?: state.referencePhotoUri,
                            isBodyAssetMissing = missing,
                            storageUsageMb = mb,
                            hasSavedProfile = profile != null,
                            unitSystem = if (profile == null && !state.hasSavedProfile) {
                                prefs.preferredUnits
                            } else {
                                state.unitSystem
                            }
                        )
                    }
                }
            }
        }
    }

    private fun populateFromProfile(
        profile: UserProfile,
        bodyModel: BodyModel?,
        isMissing: Boolean,
        storageMb: Double
    ) {
        val units = profile.preferredUnits
        val (feet, inches) = UnitConverter.cmToFeetAndInches(profile.heightCm)
        _uiState.update {
            it.copy(
                displayName = profile.displayName,
                unitSystem = units,
                heightCmInput = formatNumber(profile.heightCm),
                heightFeetInput = feet.toString(),
                heightInchesInput = formatNumber(inches),
                weightInput = formatNumber(
                    if (units == UnitSystem.METRIC) profile.weightKg else UnitConverter.kgToLbs(profile.weightKg)
                ),
                ageInput = profile.age?.toString() ?: "",
                genderPresentation = profile.genderPresentation,
                shoulderWidthInput = formatLengthOpt(profile.measurements.shoulderWidthCm, units),
                chestInput = formatLengthOpt(profile.measurements.chestCm, units),
                waistInput = formatLengthOpt(profile.measurements.waistCm, units),
                hipInput = formatLengthOpt(profile.measurements.hipCm, units),
                inseamInput = formatLengthOpt(profile.measurements.inseamCm, units),
                activeBodyModel = bodyModel,
                referencePhotoUri = bodyModel?.referencePhotoUri,
                isBodyAssetMissing = isMissing,
                storageUsageMb = storageMb,
                hasSavedProfile = true
            )
        }
    }

    fun onDisplayNameChanged(value: String) = _uiState.update {
        it.copy(displayName = value, validationError = null, statusMessage = null)
    }

    fun onHeightCmChanged(value: String) = _uiState.update {
        it.copy(heightCmInput = value, validationError = null, statusMessage = null)
    }

    fun onHeightFeetChanged(value: String) = _uiState.update {
        it.copy(heightFeetInput = value, validationError = null, statusMessage = null)
    }

    fun onHeightInchesChanged(value: String) = _uiState.update {
        it.copy(heightInchesInput = value, validationError = null, statusMessage = null)
    }

    fun onWeightChanged(value: String) = _uiState.update {
        it.copy(weightInput = value, validationError = null, statusMessage = null)
    }

    fun onAgeChanged(value: String) = _uiState.update {
        it.copy(ageInput = value.filter { ch -> ch.isDigit() }, validationError = null)
    }

    fun onGenderChanged(value: GenderPresentation) = _uiState.update {
        it.copy(genderPresentation = value, statusMessage = null)
    }

    fun onShoulderChanged(value: String) = _uiState.update { it.copy(shoulderWidthInput = value) }
    fun onChestChanged(value: String) = _uiState.update { it.copy(chestInput = value) }
    fun onWaistChanged(value: String) = _uiState.update { it.copy(waistInput = value) }
    fun onHipChanged(value: String) = _uiState.update { it.copy(hipInput = value) }
    fun onInseamChanged(value: String) = _uiState.update { it.copy(inseamInput = value) }
    fun onRemoveSolidBgToggled(enabled: Boolean) = _uiState.update { it.copy(removeSolidBgOnImport = enabled) }

    fun onUnitSystemChanged(targetUnits: UnitSystem) {
        val current = _uiState.value
        if (current.unitSystem == targetUnits) return

        val heightCm = parseHeightCm(current)
        val weightKg = parseWeightKg(current)
        val shoulderCm = parseLengthCm(current.shoulderWidthInput, current.unitSystem)
        val chestCm = parseLengthCm(current.chestInput, current.unitSystem)
        val waistCm = parseLengthCm(current.waistInput, current.unitSystem)
        val hipCm = parseLengthCm(current.hipInput, current.unitSystem)
        val inseamCm = parseLengthCm(current.inseamInput, current.unitSystem)
        val (feet, inches) = heightCm?.let { UnitConverter.cmToFeetAndInches(it) } ?: (null to null)

        _uiState.update {
            it.copy(
                unitSystem = targetUnits,
                heightCmInput = heightCm?.let(::formatNumber) ?: current.heightCmInput,
                heightFeetInput = feet?.toString() ?: current.heightFeetInput,
                heightInchesInput = inches?.let(::formatNumber) ?: current.heightInchesInput,
                weightInput = weightKg?.let { kg ->
                    formatNumber(if (targetUnits == UnitSystem.METRIC) kg else UnitConverter.kgToLbs(kg))
                } ?: current.weightInput,
                shoulderWidthInput = formatLengthOpt(shoulderCm, targetUnits),
                chestInput = formatLengthOpt(chestCm, targetUnits),
                waistInput = formatLengthOpt(waistCm, targetUnits),
                hipInput = formatLengthOpt(hipCm, targetUnits),
                inseamInput = formatLengthOpt(inseamCm, targetUnits),
                validationError = null
            )
        }
    }

    fun saveProfile(onSaved: (() -> Unit)? = null) {
        val profile = validateAndBuildProfile() ?: return
        viewModelScope.launch {
            profileRepository.saveProfile(profile)
            preferencesRepository.updatePreferences { prefs ->
                prefs.copy(preferredUnits = profile.preferredUnits)
            }
            lastLoadedProfileId = profile.id
            _uiState.update {
                it.copy(
                    hasSavedProfile = true,
                    validationError = null,
                    statusMessage = "Profile saved locally on this device."
                )
            }
            onSaved?.invoke()
        }
    }

    fun openBodyModelCreator() {
        val profile = validateAndBuildProfile() ?: return
        viewModelScope.launch {
            profileRepository.saveProfile(profile)
            val hasRef = _uiState.value.referencePhotoUri != null
            val prompt = ExternalPromptBuilder.buildBodyModelPrompt(profile, hasRef)
            val url = ExternalPromptBuilder.buildChatGptLaunchUrl(prompt)
            _uiState.update {
                it.copy(
                    hasSavedProfile = true,
                    generatedPrompt = prompt,
                    chatGptUrl = url,
                    showExternalAssetSheet = true
                )
            }
        }
    }

    fun dismissExternalAssetSheet() {
        _uiState.update { it.copy(showExternalAssetSheet = false) }
    }

    fun importReferencePhoto(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isImportingAsset = true, validationError = null) }
            when (val result = imageImportProcessor.importReferencePhoto(uri)) {
                is ImageImportResult.Error -> {
                    _uiState.update {
                        it.copy(isImportingAsset = false, validationError = result.message)
                    }
                }
                is ImageImportResult.Success -> {
                    val previousRef = _uiState.value.referencePhotoUri
                    if (previousRef != null && previousRef != result.data) {
                        assetFileStore.deleteAssetUris(previousRef)
                    }
                    val existingBody = profileRepository.getActiveBodyModel()
                    if (existingBody != null) {
                        profileRepository.saveBodyModel(
                            existingBody.copy(
                                referencePhotoUri = result.data,
                                updatedAtEpochMs = System.currentTimeMillis()
                            )
                        )
                    }
                    _uiState.update {
                        it.copy(
                            isImportingAsset = false,
                            referencePhotoUri = result.data,
                            statusMessage = "Reference photo saved privately on device."
                        )
                    }
                }
            }
        }
    }

    fun importBodyModelImage(uri: Uri) {
        viewModelScope.launch {
            ensureLocalProfileExists()
            _uiState.update { it.copy(isImportingAsset = true, validationError = null, statusMessage = null) }
            val stripBg = _uiState.value.removeSolidBgOnImport
            when (val result = imageImportProcessor.importBodyModel(uri, removeSolidBackground = stripBg)) {
                is ImageImportResult.Error -> {
                    _uiState.update {
                        it.copy(isImportingAsset = false, validationError = result.message)
                    }
                }
                is ImageImportResult.Success -> {
                    val existing = profileRepository.getActiveBodyModel()
                    if (existing != null) {
                        assetFileStore.deleteAssetUris(existing.imageUri)
                    }
                    val now = System.currentTimeMillis()
                    val bodyModel = BodyModel(
                        id = existing?.id ?: UUID.randomUUID().toString(),
                        profileId = 1L,
                        imageUri = result.data.fileUri,
                        referencePhotoUri = _uiState.value.referencePhotoUri ?: existing?.referencePhotoUri,
                        imageWidth = result.data.width,
                        imageHeight = result.data.height,
                        hasTransparentBackground = result.data.hasTransparentBackground,
                        landmarks = result.data.landmarks,
                        anatomyProfile = result.data.anatomyProfile,
                        createdAtEpochMs = existing?.createdAtEpochMs ?: now,
                        updatedAtEpochMs = now
                    )
                    profileRepository.saveBodyModel(bodyModel)
                    val detectorSource = if (result.data.anatomyProfile.detectedByMlKit) {
                        "ML Kit Pose & Segmentation"
                    } else {
                        "Silhouette contour scan"
                    }
                    _uiState.update {
                        it.copy(
                            isImportingAsset = false,
                            activeBodyModel = bodyModel,
                            isBodyAssetMissing = false,
                            statusMessage = "Body model imported ($detectorSource). Review landmarks if needed.",
                            showLandmarkEditor = true
                        )
                    }
                }
            }
        }
    }

    fun autoDetectBodyLandmarks() {
        val model = _uiState.value.activeBodyModel ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isImportingAsset = true, validationError = null) }
            val analysis = imageImportProcessor.analyzeExistingBodyBitmap(Uri.parse(model.imageUri))
            if (analysis == null) {
                _uiState.update {
                    it.copy(
                        isImportingAsset = false,
                        validationError = "Could not analyze body model image."
                    )
                }
                return@launch
            }
            val updated = model.copy(
                landmarks = analysis.landmarks,
                anatomyProfile = analysis.anatomyProfile,
                updatedAtEpochMs = System.currentTimeMillis()
            )
            profileRepository.saveBodyModel(updated)
            _uiState.update {
                it.copy(
                    isImportingAsset = false,
                    activeBodyModel = updated,
                    statusMessage = if (analysis.anatomyProfile.detectedByMlKit) {
                        "Auto-detected body landmarks & silhouette via ML Kit."
                    } else {
                        "Auto-detected body contour via silhouette scan."
                    }
                )
            }
        }
    }

    fun openLandmarkEditor() {
        if (_uiState.value.activeBodyModel != null) {
            _uiState.update { it.copy(showLandmarkEditor = true) }
        }
    }

    fun dismissLandmarkEditor() {
        _uiState.update { it.copy(showLandmarkEditor = false) }
    }

    fun saveBodyLandmarks(landmarks: BodyLandmarks) {
        val model = _uiState.value.activeBodyModel ?: return
        viewModelScope.launch {
            profileRepository.updateBodyLandmarks(model.id, landmarks, System.currentTimeMillis())
            _uiState.update {
                it.copy(
                    showLandmarkEditor = false,
                    statusMessage = "Body landmarks calibrated and saved."
                )
            }
        }
    }

    fun clearAllLocalProfileData() {
        viewModelScope.launch {
            val existing = profileRepository.getActiveBodyModel()
            if (existing != null) {
                assetFileStore.deleteAssetUris(existing.imageUri, existing.referencePhotoUri)
            }
            _uiState.value.referencePhotoUri?.let { assetFileStore.deleteAssetUris(it) }
            profileRepository.clearProfileAndBody()
            lastLoadedProfileId = null
            _uiState.value = ProfileUiState(
                statusMessage = "Local profile, reference photo, and body model deleted from this device."
            )
        }
    }

    private suspend fun ensureLocalProfileExists() {
        if (profileRepository.getProfile() != null) return
        val built = validateAndBuildProfile() ?: UserProfile(
            id = 1L,
            displayName = _uiState.value.displayName.trim().ifEmpty { "Local Guest" },
            heightCm = parseHeightCm(_uiState.value)?.coerceIn(90.0, 250.0) ?: 170.0,
            weightKg = parseWeightKg(_uiState.value)?.coerceIn(25.0, 300.0) ?: 65.0,
            preferredUnits = _uiState.value.unitSystem,
            isLocalGuest = true,
            createdAtEpochMs = System.currentTimeMillis(),
            updatedAtEpochMs = System.currentTimeMillis()
        )
        profileRepository.saveProfile(built)
    }

    private fun validateAndBuildProfile(): UserProfile? {
        val state = _uiState.value
        val name = state.displayName.trim()
        if (name.isEmpty()) {
            _uiState.update { it.copy(validationError = "Display name is required.") }
            return null
        }
        val heightCm = parseHeightCm(state)
        if (heightCm == null || heightCm < 90.0 || heightCm > 250.0) {
            _uiState.update { it.copy(validationError = "Enter a valid height (90–250 cm / 3'0\"–8'2\").") }
            return null
        }
        val weightKg = parseWeightKg(state)
        if (weightKg == null || weightKg < 25.0 || weightKg > 300.0) {
            _uiState.update { it.copy(validationError = "Enter a valid weight (25–300 kg / 55–660 lbs).") }
            return null
        }
        val age = state.ageInput.toIntOrNull()?.takeIf { it in 10..120 }
        if (state.ageInput.isNotBlank() && age == null) {
            _uiState.update { it.copy(validationError = "Age must be between 10 and 120, or left blank.") }
            return null
        }

        val measurements = BodyMeasurements(
            shoulderWidthCm = parseLengthCm(state.shoulderWidthInput, state.unitSystem),
            chestCm = parseLengthCm(state.chestInput, state.unitSystem),
            waistCm = parseLengthCm(state.waistInput, state.unitSystem),
            hipCm = parseLengthCm(state.hipInput, state.unitSystem),
            inseamCm = parseLengthCm(state.inseamInput, state.unitSystem)
        )

        val now = System.currentTimeMillis()
        return UserProfile(
            id = 1L,
            displayName = name,
            heightCm = heightCm,
            weightKg = weightKg,
            age = age,
            genderPresentation = state.genderPresentation,
            measurements = measurements,
            preferredUnits = state.unitSystem,
            isLocalGuest = true,
            createdAtEpochMs = now,
            updatedAtEpochMs = now
        )
    }

    private fun parseHeightCm(state: ProfileUiState): Double? = when (state.unitSystem) {
        UnitSystem.METRIC -> state.heightCmInput.toDoubleOrNull()
        UnitSystem.IMPERIAL -> {
            val feet = state.heightFeetInput.toIntOrNull() ?: return null
            val inches = state.heightInchesInput.ifBlank { "0" }.toDoubleOrNull() ?: return null
            UnitConverter.feetInchesToCm(feet, inches)
        }
    }

    private fun parseWeightKg(state: ProfileUiState): Double? {
        val raw = state.weightInput.toDoubleOrNull() ?: return null
        return if (state.unitSystem == UnitSystem.METRIC) raw else UnitConverter.lbsToKg(raw)
    }

    private fun parseLengthCm(raw: String, units: UnitSystem): Double? {
        val parsed = raw.trim().toDoubleOrNull() ?: return null
        if (parsed <= 0.0) return null
        return if (units == UnitSystem.METRIC) parsed else UnitConverter.inchesToCm(parsed)
    }

    private fun formatLengthOpt(cm: Double?, units: UnitSystem): String {
        if (cm == null) return ""
        val value = if (units == UnitSystem.METRIC) cm else UnitConverter.cmToInches(cm)
        return formatNumber(value)
    }

    private fun formatNumber(value: Double): String {
        val rounded = (value * 10.0).roundToInt() / 10.0
        return if (rounded % 1.0 == 0.0) rounded.toInt().toString() else rounded.toString()
    }

    class Factory(
        private val profileRepository: ProfileRepository,
        private val preferencesRepository: PreferencesRepository,
        private val imageImportProcessor: ImageImportProcessor,
        private val assetFileStore: AssetFileStore
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ProfileViewModel(
                profileRepository = profileRepository,
                preferencesRepository = preferencesRepository,
                imageImportProcessor = imageImportProcessor,
                assetFileStore = assetFileStore
            ) as T
        }
    }
}
