package com.gallery.app.feature.search

import org.junit.Assert.*
import org.junit.Test

class SearchLogicTest {

    @Test
    fun testMonthDetection() {
        assertTrue(SearchViewModel.isMonthQuery("January"))
        assertTrue(SearchViewModel.isMonthQuery("dec"))
        assertTrue(SearchViewModel.isMonthQuery("sept"))
        assertTrue(SearchViewModel.isMonthQuery("october"))
        assertFalse(SearchViewModel.isMonthQuery("summer"))
        assertFalse(SearchViewModel.isMonthQuery("photo"))
    }

    @Test
    fun testMonthNumberMapping() {
        assertEquals(0, SearchViewModel.getMonthNumber("january"))
        assertEquals(8, SearchViewModel.getMonthNumber("sept"))
        assertEquals(9, SearchViewModel.getMonthNumber("october"))
        assertEquals(11, SearchViewModel.getMonthNumber("december"))
        assertEquals(-1, SearchViewModel.getMonthNumber("invalid"))
    }
}
