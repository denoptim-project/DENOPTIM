package denoptim.utils;

/*
 *   DENOPTIM
 *   Copyright (C) 2019 Vishwesh Venkatraman <vishwesh.venkatraman@ntnu.no>
 *   and Marco Foscato <marco.foscato@uib.no>
 * 
 *   This program is free software: you can redistribute it and/or modify
 *   it under the terms of the GNU Affero General Public License as published
 *   by the Free Software Foundation, either version 3 of the License, or
 *   (at your option) any later version.
 *
 *   This program is distributed in the hope that it will be useful,
 *   but WITHOUT ANY WARRANTY; without even the implied warranty of
 *   MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *   GNU Affero General Public License for more details.
 *
 *   You should have received a copy of the GNU Affero General Public License
 *   along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.text.DecimalFormat;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;

/**
 * Unit test for general utilities.
 */

public class GeneralUtilsTest
{
//------------------------------------------------------------------------------

    @Test
    public void testEnglishFormattedDecimalMatchesAFreshFormatter()
    {
        assertEquals(freshFormat("###.####", 4, 1.2),
                GeneralUtils.getEnglishFormattedDecimal("###.####", 1.2));
        assertEquals(freshFormat("###.#", 4, 179.95),
                GeneralUtils.getEnglishFormattedDecimal("###.#", 179.95));
        assertEquals(freshFormat(" #.#", 1, 12.34),
                GeneralUtils.getEnglishFormattedDecimal(" #.#", 1, 12.34));
    }

//------------------------------------------------------------------------------

    @Test
    public void testEnglishFormattedDecimalKeepsPatternsApartAcrossThreads()
            throws Exception
    {
        ExecutorService pool = Executors.newFixedThreadPool(8);
        List<Future<String>> results = new ArrayList<Future<String>>();
        for (int i = 0; i < 8; i++)
        {
            final boolean fourDigits = i % 2 == 0;
            results.add(pool.submit(() -> {
                String expected = fourDigits ? "1.2000" : " 1.2";
                for (int k = 0; k < 2000; k++)
                {
                    String formatted = fourDigits
                            ? GeneralUtils.getEnglishFormattedDecimal(
                                    "###.####", 1.2)
                            : GeneralUtils.getEnglishFormattedDecimal(
                                    " #.#", 1, 1.2);
                    if (!expected.equals(formatted))
                    {
                        return formatted;
                    }
                }
                return expected;
            }));
        }
        for (int i = 0; i < results.size(); i++)
        {
            String expected = i % 2 == 0 ? "1.2000" : " 1.2";
            assertEquals(expected, results.get(i).get());
        }
        pool.shutdown();
    }

//------------------------------------------------------------------------------

    private static String freshFormat(String pattern, int decimals, double value)
    {
        DecimalFormat df = (DecimalFormat) NumberFormat.getNumberInstance(
                Locale.ENGLISH);
        df.applyPattern(pattern);
        df.setMinimumFractionDigits(decimals);
        return df.format(value);
    }
}
