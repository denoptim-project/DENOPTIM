/*
 *   DENOPTIM
 *   Copyright (C) 2019 Marco Foscato <marco.foscato@uib.no>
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

package denoptim.programs;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import denoptim.exception.DENOPTIMException;
import denoptim.programs.RunTimeParameters.ParametersType;


/**
 * Identity of one stored runtime setting. Keys are declared on the parameter
 * group that owns them and carry the keyword, the default, and the parser.
 * 
 * @param <T> the Java type of the stored value
 */

public final class ParameterKey<T>
{
    /**
     * Turns the text that follows a keyword into a stored value.
     * @param <T> the Java type of the stored value
     */
    @FunctionalInterface
    public interface Parser<T>
    {
        /**
         * @param owner the parameter group being configured
         * @param current the value already stored, or the default
         * @param value the text after the keyword, possibly empty
         * @return the value to store
         * @throws DENOPTIMException when the text cannot be interpreted
         */
        T parse(RunTimeParameters owner, T current, String value)
                throws DENOPTIMException;
    }

    /**
     * Writes a stored value back onto a field that existing callers still read.
     * @param <T> the Java type of the stored value
     */
    @FunctionalInterface
    public interface FieldMirror<T>
    {
        /**
         * @param owner the parameter group that owns the field
         * @param value the value just stored
         */
        void apply(RunTimeParameters owner, T value);
    }

    private static final Map<ParametersType, Map<String, ParameterKey<?>>> 
            BY_KEYWORD = new LinkedHashMap<ParametersType, Map<String, ParameterKey<?>>>();

    private static final Map<ParametersType, List<ParameterKey<?>>> BY_GROUP =
            new LinkedHashMap<ParametersType, List<ParameterKey<?>>>();

    private final ParametersType group;
    private final String keyword;
    private final T defaultValue;
    private final Parser<T> parser;
    private FieldMirror<T> mirror;

//------------------------------------------------------------------------------

    private ParameterKey(ParametersType group, String keyword, T defaultValue,
            Parser<T> parser)
    {
        this.group = group;
        this.keyword = keyword.toUpperCase();
        this.defaultValue = defaultValue;
        this.parser = parser;
        BY_KEYWORD.computeIfAbsent(group, g -> new LinkedHashMap<String, ParameterKey<?>>())
                .put(this.keyword, this);
        BY_GROUP.computeIfAbsent(group, g -> new ArrayList<ParameterKey<?>>())
                .add(this);
    }

//------------------------------------------------------------------------------

    /**
     * A setting that replaces its previous value when the keyword is seen.
     * An empty value leaves the current value in place.
     */
    public static <T> ParameterKey<T> replace(ParametersType group, String keyword,
            T defaultValue, Parser<T> parser)
    {
        return new ParameterKey<T>(group, keyword, defaultValue, parser);
    }

//------------------------------------------------------------------------------

    /**
     * A keyword with no value. Seeing it stores {@code true}.
     */
    public static ParameterKey<Boolean> flag(ParametersType group, String keyword)
    {
        return new ParameterKey<Boolean>(group, keyword, Boolean.FALSE,
                (owner, current, value) -> Boolean.TRUE);
    }

//------------------------------------------------------------------------------

    /**
     * A keyword that may be repeated. The parser receives the collection
     * stored so far and returns the collection to keep.
     */
    public static <T> ParameterKey<T> accumulate(ParametersType group,
            String keyword, T emptyDefault, Parser<T> parser)
    {
        return new ParameterKey<T>(group, keyword, emptyDefault, parser);
    }

//------------------------------------------------------------------------------

    /**
     * Remembers a field update so existing direct field reads stay aligned
     * with the value stored under this key.
     * @param mirror the update to run after each store
     * @return this key
     */
    public ParameterKey<T> mirroredBy(FieldMirror<T> mirror)
    {
        this.mirror = mirror;
        return this;
    }

//------------------------------------------------------------------------------

    /**
     * @return the parameter group this key belongs to
     */
    public ParametersType group()
    {
        return group;
    }

//------------------------------------------------------------------------------

    /**
     * @return the keyword text, including a trailing {@code =} when the
     * keyword takes a value
     */
    public String keyword()
    {
        return keyword;
    }

//------------------------------------------------------------------------------

    /**
     * @return the value used when nothing has been stored yet
     */
    public T defaultValue()
    {
        return defaultValue;
    }

//------------------------------------------------------------------------------

    /**
     * @param group the parameter group that should own the keyword
     * @param keyword the keyword text as extracted from an input line
     * @return the key, or {@code null} when this group does not define it
     */
    public static ParameterKey<?> find(ParametersType group, String keyword)
    {
        Map<String, ParameterKey<?>> keys = BY_KEYWORD.get(group);
        if (keys == null || keyword == null)
        {
            return null;
        }
        return keys.get(keyword.trim().toUpperCase());
    }

//------------------------------------------------------------------------------

    /**
     * @param group the parameter group
     * @return the keys declared for that group, in declaration order
     */
    public static List<ParameterKey<?>> keysFor(ParametersType group)
    {
        List<ParameterKey<?>> keys = BY_GROUP.get(group);
        if (keys == null)
        {
            return Collections.emptyList();
        }
        return Collections.unmodifiableList(keys);
    }

//------------------------------------------------------------------------------

    /**
     * Parses {@code raw} and stores the result on {@code owner}.
     * @param owner the parameter group being configured
     * @param raw the text after the keyword
     * @throws DENOPTIMException when the text cannot be interpreted
     */
    public void apply(RunTimeParameters owner, String raw) throws DENOPTIMException
    {
        T current = owner.get(this);
        T parsed = parser.parse(owner, current, raw == null ? "" : raw);
        owner.set(this, parsed);
    }

//------------------------------------------------------------------------------

    /**
     * Pushes a stored value onto the mirrored field, when one was declared.
     */
    void mirror(RunTimeParameters owner, T value)
    {
        if (mirror != null)
        {
            mirror.apply(owner, value);
        }
    }

//------------------------------------------------------------------------------

    /**
     * Parses an integer, keeping {@code current} when the text is empty.
     */
    public static Parser<Integer> integerOrKeep()
    {
        return (owner, current, value) -> {
            if (value == null || value.trim().isEmpty())
            {
                return current;
            }
            try
            {
                return Integer.valueOf(value.trim());
            }
            catch (NumberFormatException e)
            {
                throw new DENOPTIMException(
                        "Unable to understand value '" + value + "'");
            }
        };
    }

//------------------------------------------------------------------------------

    /**
     * Parses a double, keeping {@code current} when the text is empty.
     */
    public static Parser<Double> doubleOrKeep()
    {
        return (owner, current, value) -> {
            if (value == null || value.trim().isEmpty())
            {
                return current;
            }
            try
            {
                return Double.valueOf(value.trim());
            }
            catch (NumberFormatException e)
            {
                throw new DENOPTIMException(
                        "Unable to understand value '" + value + "'");
            }
        };
    }

//------------------------------------------------------------------------------

    /**
     * Parses a long, keeping {@code current} when the text is empty.
     */
    public static Parser<Long> longOrKeep()
    {
        return (owner, current, value) -> {
            if (value == null || value.trim().isEmpty())
            {
                return current;
            }
            try
            {
                return Long.valueOf(value.trim());
            }
            catch (NumberFormatException e)
            {
                throw new DENOPTIMException(
                        "Unable to understand value '" + value + "'");
            }
        };
    }

//------------------------------------------------------------------------------

    /**
     * Stores the text as-is, keeping {@code current} when the text is empty.
     */
    public static Parser<String> stringOrKeep()
    {
        return (owner, current, value) -> {
            if (value == null || value.trim().isEmpty())
            {
                return current;
            }
            return value.trim();
        };
    }

//------------------------------------------------------------------------------

    /**
     * Stores the text even when it is empty.
     */
    public static Parser<String> stringAlways()
    {
        return (owner, current, value) -> value == null ? "" : value.trim();
    }

//------------------------------------------------------------------------------

    /**
     * Interprets yes/true/y/t and no/false/n/f. An empty value keeps
     * {@code current}. Any other text stores {@code false}.
     */
    public static Parser<Boolean> yesNoOrKeep()
    {
        return (owner, current, value) -> {
            if (value == null || value.trim().isEmpty())
            {
                return current;
            }
            return Boolean.valueOf(RunTimeParameters.readYesNoTrueFalse(value));
        };
    }

//------------------------------------------------------------------------------

    /**
     * @param group the parameter group
     * @param keyword the keyword, including the trailing {@code =}
     * @param defaultValue the initial value
     * @return a yes/no setting
     */
    public static ParameterKey<Boolean> yesNo(ParametersType group, String keyword,
            boolean defaultValue)
    {
        return replace(group, keyword, Boolean.valueOf(defaultValue), yesNoOrKeep());
    }

//------------------------------------------------------------------------------

    /**
     * Verbosity is stored both as a key and on the shared verbosity field.
     */
    public static ParameterKey<Integer> verbosity(ParametersType group)
    {
        return replace(group, "VERBOSITY=", Integer.valueOf(0),
                (owner, current, value) -> {
                    if (value == null || value.trim().isEmpty())
                    {
                        return current;
                    }
                    try
                    {
                        int parsed = Integer.parseInt(value.trim());
                        owner.setVerbosity(parsed);
                        return Integer.valueOf(parsed);
                    }
                    catch (NumberFormatException e)
                    {
                        throw new DENOPTIMException(
                                "Unable to understand value '" + value + "'");
                    }
                });
    }

//------------------------------------------------------------------------------

}
