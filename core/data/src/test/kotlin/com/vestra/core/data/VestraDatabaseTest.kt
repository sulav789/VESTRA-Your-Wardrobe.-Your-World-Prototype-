package com.vestra.core.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.vestra.core.data.local.VestraDatabase
import com.vestra.core.data.repository.OutfitRepository
import com.vestra.core.data.repository.PreferencesRepository
import com.vestra.core.data.repository.ProfileRepository
import com.vestra.core.data.repository.WardrobeRepository
import com.vestra.core.model.BodyLandmarks
import com.vestra.core.model.BodyMeasurements
import com.vestra.core.model.BodyModel
import com.vestra.core.model.ClothingItem
import com.vestra.core.model.GarmentCategory
import com.vestra.core.model.GarmentMetadata
import com.vestra.core.model.GarmentTransform
import com.vestra.core.model.GenderPresentation
import com.vestra.core.model.NormalizedPoint
import com.vestra.core.model.OutfitGarment
import com.vestra.core.model.SavedOutfit
import com.vestra.core.model.UnitSystem
import com.vestra.core.model.UserProfile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class VestraDatabaseTest {

    private lateinit var db: VestraDatabase
    private lateinit var profileRepo: ProfileRepository
    private lateinit var wardrobeRepo: WardrobeRepository
    private lateinit var outfitRepo: OutfitRepository
    private lateinit var prefsRepo: PreferencesRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, VestraDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        profileRepo = ProfileRepository(db.userProfileDao(), db.bodyModelDao())
        wardrobeRepo = WardrobeRepository(db.clothingItemDao())
        outfitRepo = OutfitRepository(db.savedOutfitDao())
        prefsRepo = PreferencesRepository(db.userPreferencesDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `profile and body model persist and clear cleanly`() = runTest {
        val profile = UserProfile(
            displayName = "Aarav",
            heightCm = 176.0,
            weightKg = 70.0,
            age = 28,
            genderPresentation = GenderPresentation.MASCULINE,
            measurements = BodyMeasurements(shoulderWidthCm = 44.0, chestCm = 96.0),
            preferredUnits = UnitSystem.METRIC,
            createdAtEpochMs = 1000L,
            updatedAtEpochMs = 1000L
        )
        profileRepo.saveProfile(profile)

        val body = BodyModel(
            id = "body-1",
            imageUri = "file:///data/user/0/com.vestra.app/files/vestra/body/model.png",
            imageWidth = 1024,
            imageHeight = 1792,
            hasTransparentBackground = true,
            landmarks = BodyLandmarks(),
            createdAtEpochMs = 1000L,
            updatedAtEpochMs = 1000L
        )
        profileRepo.saveBodyModel(body)

        assertEquals("Aarav", profileRepo.getProfile()?.displayName)
        assertEquals("body-1", profileRepo.getActiveBodyModel()?.id)

        profileRepo.clearProfileAndBody()
        assertNull(profileRepo.getProfile())
        assertNull(profileRepo.getActiveBodyModel())
    }

    @Test
    fun `clothing item and outfit garments restore transforms accurately`() = runTest {
        val shirt = ClothingItem(
            id = "item-shirt",
            name = "Linen Oxford",
            category = GarmentCategory.SHIRTS,
            imageUri = "file:///shirt.png",
            imageWidth = 800,
            imageHeight = 1000,
            primaryColorName = "Ivory",
            metadata = GarmentMetadata.defaultForCategory(GarmentCategory.SHIRTS),
            createdAtEpochMs = 100L,
            updatedAtEpochMs = 100L
        )
        wardrobeRepo.saveItem(shirt)

        val loadedShirt = wardrobeRepo.getById("item-shirt")
        assertNotNull(loadedShirt)
        assertEquals(GarmentCategory.SHIRTS, loadedShirt?.category)
        assertTrue(loadedShirt?.metadata?.anchors?.isNotEmpty() == true)

        val outfit = SavedOutfit(
            id = "outfit-1",
            name = "Gallery Morning",
            bodyModelId = null,
            previewImageUri = null,
            garments = listOf(
                OutfitGarment(
                    outfitId = "outfit-1",
                    clothingItemId = "item-shirt",
                    transform = GarmentTransform(
                        offsetX = 0.02f,
                        offsetY = -0.01f,
                        scaleX = 1.05f,
                        scaleY = 1.02f,
                        rotationDegrees = 1.5f,
                        zOrder = 22,
                        isTuckedIn = true,
                        isManuallyAdjusted = true
                    )
                )
            ),
            createdAtEpochMs = 200L,
            updatedAtEpochMs = 200L
        )
        outfitRepo.saveOutfit(outfit)

        val restored = outfitRepo.getOutfitById("outfit-1")
        assertNotNull(restored)
        assertEquals("Gallery Morning", restored?.name)
        assertEquals(1, restored?.garments?.size)
        assertTrue(restored?.garments?.first()?.transform?.isTuckedIn == true)

        val duplicate = outfitRepo.duplicateOutfit("outfit-1", 300L)
        assertNotNull(duplicate)
        assertEquals(2, outfitRepo.observeCount().first())

        // Deleting a clothing item cascades out of outfit_garments cleanly
        wardrobeRepo.deleteItem("item-shirt")
        assertEquals(0, outfitRepo.getOutfitById("outfit-1")?.garments?.size)
    }

    @Test
    fun `preferences persist onboarding and unit choices`() = runTest {
        prefsRepo.updatePreferences {
            it.copy(hasCompletedOnboarding = true, preferredUnits = UnitSystem.IMPERIAL)
        }
        val prefs = prefsRepo.getPreferences()
        assertTrue(prefs.hasCompletedOnboarding)
        assertEquals(UnitSystem.IMPERIAL, prefs.preferredUnits)
    }

    @Test
    fun `database migration 1 to 2 adds anatomyProfile and partLayout cleanly`() {
        val dbFile = ApplicationProvider.getApplicationContext<Context>()
            .getDatabasePath("migration_test.db")
        dbFile.delete()
        val raw = android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        raw.execSQL(
            "CREATE TABLE IF NOT EXISTS `user_profiles` (`id` INTEGER NOT NULL, `displayName` TEXT NOT NULL, `heightCm` REAL NOT NULL, `weightKg` REAL NOT NULL, `age` INTEGER, `genderPresentation` TEXT NOT NULL, `measurements` TEXT NOT NULL, `preferredUnits` TEXT NOT NULL, `isLocalGuest` INTEGER NOT NULL, `createdAtEpochMs` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))"
        )
        raw.execSQL(
            "CREATE TABLE IF NOT EXISTS `body_models` (`id` TEXT NOT NULL, `profileId` INTEGER NOT NULL, `imageUri` TEXT NOT NULL, `referencePhotoUri` TEXT, `imageWidth` INTEGER NOT NULL, `imageHeight` INTEGER NOT NULL, `hasTransparentBackground` INTEGER NOT NULL, `landmarks` TEXT NOT NULL, `notes` TEXT NOT NULL, `createdAtEpochMs` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))"
        )
        raw.execSQL(
            "CREATE TABLE IF NOT EXISTS `garment_metadata` (`clothingItemId` TEXT NOT NULL, `schemaVersion` INTEGER NOT NULL, `anchors` TEXT NOT NULL, `layerClassification` TEXT NOT NULL, `defaultZOrder` INTEGER NOT NULL, `isTuckable` INTEGER NOT NULL, `frontOpening` TEXT NOT NULL, `measurements` TEXT NOT NULL, `sizeLabel` TEXT, `hasTransparentBackground` INTEGER NOT NULL, `alphaCoverageRatio` REAL NOT NULL, `contentBoundsLeft` REAL NOT NULL, `contentBoundsTop` REAL NOT NULL, `contentBoundsRight` REAL NOT NULL, `contentBoundsBottom` REAL NOT NULL, PRIMARY KEY(`clothingItemId`))"
        )
        raw.version = 1
        raw.close()

        val supportDb = androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory()
            .create(
                androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(
                    ApplicationProvider.getApplicationContext()
                ).name("migration_test.db").callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(2) {
                    override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {}
                    override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                }).build()
            ).writableDatabase

        VestraDatabase.MIGRATION_1_2.migrate(supportDb)
        val cursorBody = supportDb.query("PRAGMA table_info(`body_models`)")
        val bodyCols = buildList {
            while (cursorBody.moveToNext()) add(cursorBody.getString(1))
        }
        cursorBody.close()
        val cursorMeta = supportDb.query("PRAGMA table_info(`garment_metadata`)")
        val metaCols = buildList {
            while (cursorMeta.moveToNext()) add(cursorMeta.getString(1))
        }
        cursorMeta.close()
        supportDb.close()
        dbFile.delete()

        assertTrue("anatomyProfile" in bodyCols)
        assertTrue("partLayout" in metaCols)
    }
}
