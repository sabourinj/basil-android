package com.basil.grocyscanner

import com.basil.grocyscanner.domain.model.DueDateReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

/** Reading a package's due date out of the text the camera recognized. */
class DueDateReaderTest {
    private val today = LocalDate.of(2026, 6, 1)

    private fun read(text: String, locale: Locale = Locale.US) = DueDateReader.find(text, locale, today)
    private fun date(text: String, locale: Locale = Locale.US) = read(text, locale)?.date
    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)

    // --- Labels ---

    @Test fun bestBy() = assertEquals(d(2027, 3, 15), date("BEST BY 03/15/27"))
    @Test fun bestBefore() = assertEquals(d(2027, 3, 15), date("Best Before: 15 MAR 2027"))
    @Test fun bestBeforeEnd() = assertEquals(d(2027, 3, 31), date("BEST BEFORE END 03/2027"))
    @Test fun bestIfUsedBy() = assertEquals(d(2027, 3, 15), date("BEST IF USED BY MAR 15 2027"))
    @Test fun bb() = assertEquals(d(2027, 3, 15), date("BB 15/03/2027"))
    @Test fun bbWithColon() = assertEquals(d(2027, 3, 15), date("BB: 2027-03-15"))
    @Test fun useBy() = assertEquals(d(2026, 6, 9), date("USE BY 06/09/26"))
    @Test fun exp() = assertEquals(d(2027, 3, 15), date("EXP 03/15/2027"))
    @Test fun expWithoutSpace() = assertEquals(d(2027, 3, 15), date("EXP03/15/27"))
    @Test fun expires() = assertEquals(d(2027, 3, 15), date("Expires 15-Mar-27"))
    @Test fun sellBy() = assertEquals(d(2026, 7, 4), date("SELL BY JUL 04 2026"))
    @Test fun labelOnTheLineAbove() = assertEquals(d(2027, 3, 15), date("BEST BEFORE\n15.03.2027"))

    @Test fun labelledDatesAreMarkedSo() {
        assertTrue(read("BEST BY 03/15/27")!!.labelled)
        assertFalse(read("03/15/27")!!.labelled)
    }

    // --- Numeric forms ---

    @Test fun usSlashes() = assertEquals(d(2027, 3, 15), date("03/15/27"))
    @Test fun europeanDots() = assertEquals(d(2027, 3, 15), date("15.03.2027"))
    @Test fun iso() = assertEquals(d(2027, 3, 15), date("2027-03-15"))
    @Test fun isoWithSlashes() = assertEquals(d(2027, 3, 5), date("2027/3/5"))
    @Test fun isoWithSpaces() = assertEquals(d(2027, 3, 15), date("BB 2027 03 15"))
    @Test fun singleDigits() = assertEquals(d(2027, 3, 5), date("3/5/2027"))
    @Test fun dashes() = assertEquals(d(2027, 3, 15), date("03-15-2027"))

    // --- Day and month order ---

    @Test fun ambiguousFollowsUsRegion() = assertEquals(d(2027, 3, 4), date("03/04/27", Locale.US))
    @Test fun ambiguousFollowsUkRegion() = assertEquals(d(2027, 4, 3), date("03/04/27", Locale.UK))
    @Test fun ambiguousFollowsGermanRegion() = assertEquals(d(2027, 4, 3), date("03.04.2027", Locale.GERMANY))
    @Test fun dayOver12IsADayAnywhere() {
        assertEquals(d(2027, 3, 15), date("15/03/27", Locale.US))
        assertEquals(d(2027, 3, 15), date("03/15/27", Locale.UK))
    }
    @Test fun sameDayAndMonth() = assertEquals(d(2027, 5, 5), date("05/05/27"))

    @Test fun bothOrdersPastKeepsTheRegions() = assertEquals(d(2025, 12, 1), date("12/01/25", Locale.US))

    // 05/07/26 in the UK would be July 5 (future); as the US reads it, May 7 is past. The region still wins
    // over a mere past/future difference only when both are plausible: here the future one wins
    @Test fun futureOrderBeatsRegionsPastOrder() = assertEquals(d(2026, 7, 5), date("05/07/26", Locale.US))

    @Test fun regionOrder() {
        assertTrue(DueDateReader.monthFirst(Locale.US))
        assertFalse(DueDateReader.monthFirst(Locale.UK))
        assertFalse(DueDateReader.monthFirst(Locale.FRANCE))
    }

    // --- Month names ---

    @Test fun dayMonthYear() = assertEquals(d(2027, 3, 15), date("15 MAR 27"))
    @Test fun dayMonthYearRunTogether() = assertEquals(d(2027, 3, 15), date("15MAR2027"))
    @Test fun monthDayYear() = assertEquals(d(2027, 3, 15), date("MAR 15 2027"))
    @Test fun monthDayCommaYear() = assertEquals(d(2027, 3, 15), date("March 15, 2027"))
    @Test fun ordinalDay() = assertEquals(d(2027, 3, 1), date("Mar 1st 2027"))
    @Test fun fullMonthName() = assertEquals(d(2027, 9, 30), date("30 September 2027"))
    @Test fun sept() = assertEquals(d(2027, 9, 3), date("SEPT 03 2027"))
    @Test fun lowerCase() = assertEquals(d(2027, 3, 15), date("best by mar 15 2027"))
    @Test fun monthWithDot() = assertEquals(d(2027, 3, 15), date("15 Mar. 2027"))
    @Test fun yearMonthDay() = assertEquals(d(2027, 3, 15), date("2027 MAR 15"))
    @Test fun frenchMonth() = assertEquals(d(2027, 2, 15), date("MEILLEUR AVANT 15 FÉVR. 2027", Locale.FRANCE))
    @Test fun germanMonth() = assertEquals(d(2027, 3, 15), date("MHD 15 MÄRZ 2027", Locale.GERMANY))
    @Test fun englishMonthsOnAnyPhone() = assertEquals(d(2027, 3, 15), date("15 MAR 2027", Locale.GERMANY))

    // --- Two-letter month codes ---

    @Test fun usCode() = assertEquals(d(2027, 1, 15), date("JA15 27"))
    @Test fun usCodeRunTogether() = assertEquals(d(2027, 1, 15), date("BEST BY JA1527"))
    @Test fun usCodeWithSpaces() = assertEquals(d(2027, 10, 5), date("OC 05 2027"))
    @Test fun canadianCode() = assertEquals(d(2027, 3, 15), date("BEST BEFORE / MEILLEUR AVANT 27 MR 15"))
    @Test fun canadianCodeFullYear() = assertEquals(d(2027, 4, 15), date("MEILLEUR AVANT 2027 AL 15"))
    @Test fun codeInsideAWordIsNot() = assertNull(date("MANGO 15 27"))

    // --- Month and year only ---

    @Test fun monthYearIsTheMonthsLastDay() = assertEquals(d(2027, 3, 31), date("EXP 03/2027"))
    @Test fun monthYearTwoDigitsWithLabel() = assertEquals(d(2027, 2, 28), date("EXP 02/27"))
    @Test fun monthYearLeapYear() = assertEquals(d(2028, 2, 29), date("EXP 02/2028"))
    @Test fun monthYearUnlabelledFourDigits() = assertEquals(d(2027, 11, 30), date("11/2027"))
    @Test fun monthYearUnlabelledTwoDigitsIsTooVague() = assertNull(date("11/27"))
    @Test fun monthNameYear() = assertEquals(d(2027, 3, 31), date("BEST BEFORE MAR 2027"))
    @Test fun monthNameYearRunTogether() = assertEquals(d(2027, 3, 31), date("EXP MAR2027"))
    @Test fun monthNameTwoDigitYearWithLabel() = assertEquals(d(2027, 3, 31), date("BEST BEFORE MAR 27"))
    @Test fun monthNameTwoDigitYearUnlabelled() = assertNull(date("MAR 27"))
    @Test fun yearMonth() = assertEquals(d(2027, 3, 31), date("BBE 2027/03"))
    @Test fun fullDateBeatsMonthYear() = assertEquals(d(2027, 3, 15), date("12/2026\n03/15/2027"))

    // --- Choosing among several ---

    @Test fun labelledBeatsUnlabelled() = assertEquals(d(2026, 9, 1), date("10/20/26 BEST BY 09/01/26"))
    @Test fun packedDateLoses() = assertEquals(d(2026, 7, 20), date("PACKED ON 07/01/26 USE BY 07/20/26"))
    @Test fun packedAfterDue() = assertEquals(d(2026, 7, 20), date("USE BY 07/20/26 PACKED 07/01/26"))
    @Test fun onlyAPackedDateIsNone() = assertNull(date("PACKED ON 07/01/26"))
    @Test fun mfgDateLoses() = assertEquals(d(2028, 1, 1), date("MFG 01/01/26 EXP 01/01/28"))
    @Test fun futureBeatsPast() = assertEquals(d(2026, 8, 1), date("05/01/26 08/01/26"))
    @Test fun laterWinsBetweenTwoUnlabelledFutureDates() = assertEquals(d(2026, 12, 1), date("07/01/26 12/01/26"))
    @Test fun labelTooFarAwayDoesntCount() =
        assertFalse(read("BEST BY (SEE BELOW FOR DETAILS ON STORAGE AND HANDLING)\n03/15/27")!!.labelled)

    // --- Misreads and noise ---

    @Test fun nothing() = assertNull(date("Net Wt 12 oz (340g)"))
    @Test fun empty() = assertNull(date(""))
    @Test fun farPastIsAMisread() = assertNull(date("BEST BY 03/15/21"))
    @Test fun recentPastIsKept() = assertEquals(d(2026, 3, 15), date("BEST BY 03/15/26"))
    @Test fun farFutureIsAMisread() = assertNull(date("EXP 03/15/2045"))
    @Test fun impossibleDate() = assertNull(date("BEST BY 02/30/27"))
    @Test fun timeIsIgnored() = assertEquals(d(2027, 3, 15), date("BEST BY 03/15/27 14:32"))
    @Test fun timeAloneIsNothing() = assertNull(date("14:32"))
    @Test fun lotNumberIsIgnored() = assertEquals(d(2027, 3, 15), date("LOT 12/04/26 A\nBEST BY 03/15/27"))
    @Test fun lotCodeDigitsAreNotADate() = assertEquals(d(2027, 3, 15), date("L2345610 03:15\nEXP 03/15/27"))
    @Test fun priceIsNotADate() = assertNull(date("\$3.99"))
    @Test fun priceTwoPartIsNotADate() = assertNull(date("2.25"))
    @Test fun barcodeDigitsAreNotADate() = assertNull(date("0 12345 67890 5"))
    @Test fun longNumberIsNotADate() = assertNull(date("20270315123"))
    @Test fun letterOForZero() = assertEquals(d(2027, 3, 15), date("BEST BY O3/15/2O27"))
    @Test fun letterIForOne() = assertEquals(d(2027, 11, 15), date("EXP l1/15/27"))
    @Test fun realisticLabel() = assertEquals(
        d(2026, 11, 14),
        date("NUTRITION FACTS\nServing size 1 cup (240mL)\nKEEP REFRIGERATED\nBEST BY NOV 14 2026\nL6245 AZ 11:42\n"),
    )
    @Test fun realisticEuropeanLabel() = assertEquals(
        d(2027, 2, 3),
        date("Mindestens haltbar bis:\n03.02.2027\nL: 2305 14:22", Locale.GERMANY),
    )
}
