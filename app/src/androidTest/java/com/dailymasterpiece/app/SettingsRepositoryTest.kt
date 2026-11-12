package com.dailymasterpiece.app

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dailymasterpiece.app.data.repo.AppTheme
import com.dailymasterpiece.app.data.repo.Quality
import com.dailymasterpiece.app.data.repo.SettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsRepositoryTest {
    @Test
    fun themeRoundTrip() = runBlocking {
        val r = SettingsRepository(ApplicationProvider.getApplicationContext())
        r.setTheme(AppTheme.MINERAL)
        assertEquals(AppTheme.MINERAL, r.themeFlow.first())
        r.setTheme(AppTheme.NOCTURNE)
    }

    @Test
    fun qualityRoundTrip() = runBlocking {
        val r = SettingsRepository(ApplicationProvider.getApplicationContext())
        r.setQuality(Quality.SMALL)
        assertEquals(Quality.SMALL, r.qualityFlow.first())
        r.setQuality(Quality.ORIGINAL)
    }

    @Test
    fun pushAndTimeRoundTrip() = runBlocking {
        val r = SettingsRepository(ApplicationProvider.getApplicationContext())
        r.setPushTime("20:00")
        assertEquals("20:00", r.pushTimeFlow.first())
        r.setPushEnabled(false)
        assertEquals(false, r.pushEnabledFlow.first())
        r.setPushEnabled(true)
    }
}
