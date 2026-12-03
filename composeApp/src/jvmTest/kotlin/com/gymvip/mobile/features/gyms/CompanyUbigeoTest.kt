package com.gymvip.mobile.features.gyms

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CompanyUbigeoTest {
    @Test fun bundledCatalogContainsTheVerifiedIneiHierarchy() = runTest {
        val catalog = loadCompanyUbigeo()
        val provinces = catalog.flatMap { it.provinces }
        val districts = provinces.flatMap { it.districts }
        assertEquals(25, catalog.size)
        assertEquals(196, provinces.size)
        assertEquals(1890, districts.map { it.code }.toSet().size)
        assertTrue(catalog.all { department -> department.provinces.all { it.code.startsWith(department.code) } })
        assertTrue(provinces.all { province -> province.districts.all { it.code.startsWith(province.code) } })
    }

    @Test fun choosingAnotherParentClearsThePreviouslySelectedDistrict() = runTest {
        val catalog = loadCompanyUbigeo()
        val selection = UbigeoSelection()
            .selectDepartment("15")
            .selectProvince("1501")
            .selectDistrict("150140")
        assertEquals("SANTIAGO DE SURCO", selection.district(catalog)?.name?.uppercase())

        val switched = selection.selectDepartment("16")
        assertNull(switched.province(catalog))
        assertNull(switched.district(catalog))
        assertFalse(switched.department(catalog)?.provinces.orEmpty().any { it.code == "1501" })
    }
}
