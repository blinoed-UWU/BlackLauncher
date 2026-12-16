package com.blacklauncher.app

import com.blacklauncher.app.search.UnitConverter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class UnitConverterTest {

    @Test
    fun convertsLengthMassDataAndTemperatureInRuAndEn() {
        val kmToMi = UnitConverter.evaluate("100 km to mi")
        assertNotNull(kmToMi)
        assertEquals("62.1371", kmToMi!!.rawValue)
        assertEquals("62.1371 миль", kmToMi.formattedOutput)

        val cToF = UnitConverter.evaluate("36.6 c to f")
        assertNotNull(cToF)
        assertEquals("97.88", cToF!!.rawValue)

        val mbToGb = UnitConverter.evaluate("2048 мб в гб")
        assertNotNull(mbToGb)
        assertEquals("2", mbToGb!!.rawValue)
        assertEquals("2 ГБ", mbToGb.formattedOutput)

        val kgToLb = UnitConverter.evaluate("75 кг в lb")
        assertNotNull(kgToLb)
        assertEquals("165.3467", kgToLb!!.rawValue)
    }

    @Test
    fun returnsNullForMismatchedOrNonConversionQueries() {
        assertNull(UnitConverter.evaluate("100 km to kg"))
        assertNull(UnitConverter.evaluate("100 km to km"))
        assertNull(UnitConverter.evaluate("Telegram"))
        assertNull(UnitConverter.evaluate("3500 - 15%"))
    }
}
