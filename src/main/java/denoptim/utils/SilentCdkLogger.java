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
 *   along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package denoptim.utils;

import org.openscience.cdk.tools.ILoggingTool;


/**
 * Drops every CDK log message. {@link org.openscience.cdk.tools.LoggingToolFactory}
 * requires a public class with a public {@code create(Class)} method.
 *
 * @author Marco Foscato
 */
public final class SilentCdkLogger implements ILoggingTool
{
    public static ILoggingTool create(Class<?> source)
    {
        return new SilentCdkLogger();
    }

//------------------------------------------------------------------------------

    @Override
    public void dumpSystemProperties()
    {
    }

//------------------------------------------------------------------------------

    @Override
    public void setStackLength(int length)
    {
    }

//------------------------------------------------------------------------------

    @Override
    public void dumpClasspath()
    {
    }

//------------------------------------------------------------------------------

    @Override
    public void debug(Object object)
    {
    }

//------------------------------------------------------------------------------

    @Override
    public void debug(Object object, Object... objects)
    {
    }

//------------------------------------------------------------------------------

    @Override
    public void error(Object object)
    {
    }

//------------------------------------------------------------------------------

    @Override
    public void error(Object object, Object... objects)
    {
    }

//------------------------------------------------------------------------------

    @Override
    public void fatal(Object object)
    {
    }

//------------------------------------------------------------------------------

    @Override
    public void info(Object object)
    {
    }

//------------------------------------------------------------------------------

    @Override
    public void info(Object object, Object... objects)
    {
    }

//------------------------------------------------------------------------------

    @Override
    public void warn(Object object)
    {
    }

//------------------------------------------------------------------------------

    @Override
    public void warn(Object object, Object... objects)
    {
    }

//------------------------------------------------------------------------------

    @Override
    public boolean isDebugEnabled()
    {
        return false;
    }

//------------------------------------------------------------------------------

    @Override
    public void setLevel(int level)
    {
    }

//------------------------------------------------------------------------------

    @Override
    public int getLevel()
    {
        return OFF;
    }

//------------------------------------------------------------------------------

}
