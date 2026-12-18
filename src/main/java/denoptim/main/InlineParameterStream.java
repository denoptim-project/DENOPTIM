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

package denoptim.main;

import java.io.Reader;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;


/**
 * Collects {@code --KEYWORD} command-line arguments into parameter-file text.
 * The text stays in memory. A run opens it as a character stream and reads it
 * with the same parser that reads a {@code *.params} file. Launcher options
 * ({@code -h}, {@code -v}, {@code -r} and their long forms) are left for the
 * ordinary command-line parser.
 */

final class InlineParameterStream
{
    private static final String[] LAUNCHER_LONG_OPTIONS = {
            "help", "version", "run"
    };

    /**
     * Arguments that still belong to the launcher, including the parameter
     * file path when one was given.
     */
    final String[] launcherArgs;

    /**
     * Parameter-file lines built from {@code --KEYWORD} arguments, separated
     * by {@code \n}. Empty when the command line set none.
     */
    final String text;

//------------------------------------------------------------------------------

    private InlineParameterStream(String[] launcherArgs, String text)
    {
        this.launcherArgs = launcherArgs;
        this.text = text;
    }

//------------------------------------------------------------------------------

    /**
     * Splits a command line into launcher arguments and parameter-file text.
     * {@code --KEYWORD VALUE} and {@code --KEYWORD=VALUE} become the line
     * {@code KEYWORD=VALUE}. The keyword is matched without regard to case,
     * so {@code --rc-closerings} is the same line as {@code --RC-CLOSERINGS}.
     * The value is kept as given. A {@code --KEYWORD} with no value becomes
     * the line {@code KEYWORD}. {@code --} stops this collection; later arguments
     * stay on the launcher side, so a parameter file can follow a flag.
     * @param args the original command-line arguments
     * @return launcher arguments and the parameter text
     */
    static InlineParameterStream from(String[] args)
    {
        List<String> launcher = new ArrayList<String>();
        StringBuilder lines = new StringBuilder();
        boolean acceptParameters = true;
        for (int i = 0; i < args.length; i++)
        {
            String arg = args[i];
            if (acceptParameters && "--".equals(arg))
            {
                acceptParameters = false;
                continue;
            }
            if ("-h".equals(arg) || "-v".equals(arg))
            {
                launcher.add(arg);
                continue;
            }
            String longOption = launcherLongOption(arg);
            if ("help".equals(longOption) || "version".equals(longOption))
            {
                launcher.add(arg);
                continue;
            }
            if ("-r".equals(arg) || "run".equals(longOption)
                    || isAttachedShortRun(arg))
            {
                launcher.add(arg);
                boolean valueAttached = arg.contains("=")
                        || isAttachedShortRun(arg);
                if (!valueAttached && i + 1 < args.length)
                {
                    launcher.add(args[++i]);
                }
                continue;
            }
            if (acceptParameters && arg.startsWith("--") && arg.length() > 2)
            {
                i = appendLine(lines, arg, args, i);
                continue;
            }
            launcher.add(arg);
        }
        return new InlineParameterStream(
                launcher.toArray(new String[launcher.size()]),
                lines.toString());
    }

//------------------------------------------------------------------------------

    /**
     * @return a reader over {@link #text}. The caller closes it.
     */
    Reader openReader()
    {
        return new StringReader(text);
    }

//------------------------------------------------------------------------------

    /**
     * @param arg one command-line token
     * @return the launcher long option abbreviated by {@code arg}, or null
     */
    private static String launcherLongOption(String arg)
    {
        if (arg == null || !arg.startsWith("--") || arg.length() < 3)
        {
            return null;
        }
        String body = arg.substring(2);
        int eq = body.indexOf('=');
        if (eq == 0)
        {
            return null;
        }
        if (eq > 0)
        {
            body = body.substring(0, eq);
        }
        String found = null;
        for (int i = 0; i < LAUNCHER_LONG_OPTIONS.length; i++)
        {
            String name = LAUNCHER_LONG_OPTIONS[i];
            if (name.startsWith(body))
            {
                if (found != null)
                {
                    return null;
                }
                found = name;
            }
        }
        return found;
    }

//------------------------------------------------------------------------------

    /**
     * @param arg a short {@code -r} option with the run type in the same token
     * @return {@code true} for tokens such as {@code -rGA}
     */
    private static boolean isAttachedShortRun(String arg)
    {
        return arg.startsWith("-r") && !arg.startsWith("--")
                && arg.length() > 2;
    }

//------------------------------------------------------------------------------

    /**
     * Appends one parameter-file line and consumes a following value token
     * when the keyword was given as {@code --KEYWORD VALUE}.
     * @return the index of the last argument consumed
     */
    private static int appendLine(StringBuilder lines, String arg,
            String[] args, int index)
    {
        String body = arg.substring(2);
        String keyword = body;
        String value = null;
        int eq = body.indexOf('=');
        if (eq >= 0)
        {
            keyword = body.substring(0, eq);
            value = body.substring(eq + 1);
        }
        else if (index + 1 < args.length && isValue(args[index + 1]))
        {
            value = args[index + 1];
            index++;
        }
        String line = keyword.toUpperCase(Locale.ROOT);
        if (value != null)
        {
            line = line + "=" + value;
        }
        if (lines.length() > 0)
        {
            lines.append('\n');
        }
        lines.append(line);
        return index;
    }

//------------------------------------------------------------------------------

    /**
     * The token after {@code --KEYWORD} is its value unless it is another
     * option. A value may contain spaces and characters such as
     * {@code 8[*@%&}, because the shell has already handed it over as one
     * argument. Values that themselves start with {@code -} are accepted;
     * {@code -h}, {@code -v}, {@code -r}, and {@code --} options are not.
     */
    private static boolean isValue(String arg)
    {
        if (arg.startsWith("--"))
        {
            return false;
        }
        if ("-h".equals(arg) || "-v".equals(arg) || "-r".equals(arg))
        {
            return false;
        }
        if (arg.startsWith("-r") && arg.length() > 2)
        {
            return false;
        }
        return true;
    }

//------------------------------------------------------------------------------

}
