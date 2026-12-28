package io.github.z1d0v.kawahari.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class UnitsAndLocalizationTest {

    @Test
    fun `unit formatter formats metric, imperial US, and imperial UK accurately`() {
        assertEquals("350 m", UnitFormatter.formatDistanceMeters(350, DisplayUnits.METRIC))
        assertEquals("2.4 km", UnitFormatter.formatDistanceMeters(2_400, DisplayUnits.METRIC))
        assertEquals("14 km", UnitFormatter.formatDistanceMeters(14_200, DisplayUnits.METRIC, precise = false))

        assertEquals("500 ft", UnitFormatter.formatDistanceMeters(152, DisplayUnits.IMPERIAL_US))
        assertEquals("1.5 mi", UnitFormatter.formatDistanceMeters(2_414, DisplayUnits.IMPERIAL_US))
        assertEquals("75 mph", UnitFormatter.formatSpeed(121, DisplayUnits.IMPERIAL_US))
        assertEquals("183 °F", UnitFormatter.formatTemperatureC(84, DisplayUnits.IMPERIAL_US))
        assertEquals("39.2 mpg", UnitFormatter.formatFuelConsumption(6.0f, DisplayUnits.IMPERIAL_US))

        assertEquals("175 yd", UnitFormatter.formatDistanceMeters(160, DisplayUnits.IMPERIAL_UK))
        assertEquals("1.5 mi", UnitFormatter.formatDistanceMeters(2_414, DisplayUnits.IMPERIAL_UK))
        assertEquals("84 °C", UnitFormatter.formatTemperatureC(84, DisplayUnits.IMPERIAL_UK))
        assertEquals("47.1 mpg", UnitFormatter.formatFuelConsumption(6.0f, DisplayUnits.IMPERIAL_UK))
    }

    @Test
    fun `auto unit resolution prefers bike cluster settings over phone locale`() {
        val usBike = BikeUnitSettings(
            distance = DistanceUnit.MILES,
            fuelEconomy = FuelEconomyUnit.MPG_US,
            temperature = TemperatureUnit.FAHRENHEIT,
        )
        val resolvedFromBike = UnitFormatter.resolve(
            preference = UnitSystemPreference.AUTO_FROM_BIKE,
            bikeUnits = usBike,
            hasBikeUnits = true,
            locale = Locale.GERMANY,
        )
        assertEquals(DistanceUnit.MILES, resolvedFromBike.distance)
        assertEquals(ShortDistanceUnit.FEET, resolvedFromBike.shortDistance)
        assertEquals(TemperatureUnit.FAHRENHEIT, resolvedFromBike.temperature)

        val ukBike = BikeUnitSettings(
            distance = DistanceUnit.MILES,
            fuelEconomy = FuelEconomyUnit.MPG_UK,
            temperature = TemperatureUnit.CELSIUS,
        )
        val resolvedUk = UnitFormatter.resolve(
            preference = UnitSystemPreference.AUTO_FROM_BIKE,
            bikeUnits = ukBike,
            hasBikeUnits = true,
            locale = Locale.FRANCE,
        )
        assertEquals(ShortDistanceUnit.YARDS, resolvedUk.shortDistance)
        assertEquals(FuelEconomyUnit.MPG_UK, resolvedUk.fuelEconomy)

        val fallbackUs = UnitFormatter.resolve(
            preference = UnitSystemPreference.AUTO_FROM_BIKE,
            bikeUnits = null,
            hasBikeUnits = false,
            locale = Locale.US,
        )
        assertEquals(DisplayUnits.IMPERIAL_US, fallbackUs)
    }

    @Test
    fun `language resolver distinguishes pt-PT and pt-BR and covers all 8 languages`() {
        assertEquals(AppLanguage.PT_PT, AppLanguage.SYSTEM.resolve(Locale("pt", "PT")))
        assertEquals(AppLanguage.PT_BR, AppLanguage.SYSTEM.resolve(Locale("pt", "BR")))
        assertEquals(AppLanguage.JA, AppLanguage.SYSTEM.resolve(Locale.JAPAN))
        assertEquals(AppLanguage.DE, AppLanguage.SYSTEM.resolve(Locale.GERMANY))
        assertEquals(AppLanguage.ES, AppLanguage.SYSTEM.resolve(Locale("es", "ES")))
        assertEquals(AppLanguage.FR, AppLanguage.SYSTEM.resolve(Locale.FRANCE))
        assertEquals(AppLanguage.IT, AppLanguage.SYSTEM.resolve(Locale.ITALY))
        assertEquals(AppLanguage.EN, AppLanguage.SYSTEM.resolve(Locale.US))
    }

    @Test
    fun `all 8 languages provide non-empty TFT dash and voice phrases with pt-PT vs pt-BR nuance`() {
        val explicit = listOf(
            AppLanguage.EN, AppLanguage.ES, AppLanguage.FR, AppLanguage.IT,
            AppLanguage.JA, AppLanguage.PT_PT, AppLanguage.PT_BR, AppLanguage.DE,
        )
        for (lang in explicit) {
            val copy = DashStrings.forLanguage(lang)
            assertTrue(copy.quickMenuTitle.isNotBlank())
            assertTrue(copy.readyTitle.isNotBlank())
            assertTrue(copy.recalculating.isNotBlank())
            for (item in QuickActionItem.entries) {
                assertTrue(copy.quickActionLabel(item, DisplayUnits.METRIC).isNotBlank())
                assertTrue(copy.quickActionLabel(item, DisplayUnits.IMPERIAL_US).isNotBlank())
            }
            val turnMetric = GuidanceVoiceStrings.turnPhrase(ManeuverType.ROUNDABOUT, 2, 300, lang, DisplayUnits.METRIC)
            val turnImperial = GuidanceVoiceStrings.turnPhrase(ManeuverType.RIGHT, null, 200, lang, DisplayUnits.IMPERIAL_US)
            val hazard = GuidanceVoiceStrings.hazardPhrase(HazardType.FIXED_SPEED_CAMERA, 400, 80, lang, DisplayUnits.METRIC)
            assertTrue(turnMetric.isNotBlank())
            assertTrue(turnImperial.isNotBlank())
            assertTrue(hazard.isNotBlank())
            assertTrue(GuidanceVoiceStrings.testPrompt(lang, DisplayUnits.IMPERIAL_US).isNotBlank())
        }

        // Verify authentic pt-PT vs pt-BR terminology distinction
        val ptPtRoundabout = GuidanceVoiceStrings.turnPhrase(ManeuverType.ROUNDABOUT, 2, 200, AppLanguage.PT_PT, DisplayUnits.METRIC)
        val ptBrRoundabout = GuidanceVoiceStrings.turnPhrase(ManeuverType.ROUNDABOUT, 2, 200, AppLanguage.PT_BR, DisplayUnits.METRIC)
        assertTrue(ptPtRoundabout.contains("rotunda"))
        assertTrue(ptBrRoundabout.contains("rotatória"))
        assertNotEquals(ptPtRoundabout, ptBrRoundabout)

        // Verify imperial detour menu label adapts
        assertTrue(DashStrings.forLanguage(AppLanguage.EN).quickActionLabel(QuickActionItem.DETOUR_2KM, DisplayUnits.IMPERIAL_US).contains("mi"))
        assertFalse(DashStrings.forLanguage(AppLanguage.EN).quickActionLabel(QuickActionItem.DETOUR_2KM, DisplayUnits.METRIC).contains("mi"))
    }
}
