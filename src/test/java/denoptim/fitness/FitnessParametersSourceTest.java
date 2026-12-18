/*
 *   DENOPTIM
 *   Copyright (C) 2026 Marco Foscato <marco.foscato@uib.no>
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
 *   along with this program. If not, see <http://www.gnu.org/licenses/>.
 */

package denoptim.fitness;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import denoptim.exception.DENOPTIMException;

/**
 * The fitness-provider pathname selects the interpreter from its extension.
 */

public class FitnessParametersSourceTest
{
    @Test
    public void testSourceExtensionSelectsInterpreter() throws DENOPTIMException
    {
        FitnessParameters settings = new FitnessParameters();
        settings.interpretKeyword("SOURCE=",
                "C:\\work\\fitness_provider.PY");
        assertEquals("C:\\work\\fitness_provider.PY",
                settings.getExternalFitnessProvider());
        assertEquals("python",
                settings.getExternalFitnessProviderInterpreter());

        settings.interpretKeyword("SOURCE=", "/tmp/score.sh");
        assertEquals("bash",
                settings.getExternalFitnessProviderInterpreter());

        settings.interpretKeyword("INTERPRETER=", "python3");
        assertEquals("python3",
                settings.getExternalFitnessProviderInterpreter());

        settings.interpretKeyword("SOURCE=", "tool");
        assertEquals("python3",
                settings.getExternalFitnessProviderInterpreter(),
                "An unrecognized extension keeps the current interpreter");
    }
}
