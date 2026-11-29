package io.github.sheikah45.fx2j.parser.property;

import io.github.sheikah45.fx2j.parser.internal.antlr.BindExpressionLexer;
import io.github.sheikah45.fx2j.parser.internal.antlr.BindExpressionParser;
import io.github.sheikah45.fx2j.parser.internal.antlr.BindExpressionVisitorImpl;
import io.github.sheikah45.fx2j.parser.internal.utils.StringUtils;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CodePointCharStream;
import org.antlr.v4.runtime.CommonTokenStream;

import java.util.List;
import java.util.Objects;

/**
 * An expression that a property is bound to, written as {@code ${expression}}. The property is updated whenever a
 * value read by the expression changes.
 */
sealed public interface BindExpression extends Value {
    /**
     * Parses a bind expression.
     *
     * @param expression the expression, without the surrounding <code>${</code> and <code>}</code>
     * @return the parsed expression
     */
    static BindExpression parse(java.lang.String expression) {
        CodePointCharStream charStream = CharStreams.fromString(expression);
        BindExpressionLexer expressionLexer = new BindExpressionLexer(charStream);
        CommonTokenStream commonTokenStream = new CommonTokenStream(expressionLexer);
        BindExpressionParser expressionParser = new BindExpressionParser(commonTokenStream);
        return expressionParser.expression().accept(new BindExpressionVisitorImpl());
    }

    /**
     * Reads a property, written as {@code base.property}.
     *
     * @param bindExpression the expression whose property is read
     * @param property       the name of the property
     */
    record PropertyRead(BindExpression bindExpression, java.lang.String property) implements BindExpression {
        /**
         * Creates the expression.
         *
         * @throws NullPointerException     if {@code bindExpression} is null
         * @throws IllegalArgumentException if {@code property} is null or blank
         */
        public PropertyRead {
            Objects.requireNonNull(bindExpression, "expression cannot be null");
            if (StringUtils.isNullOrBlank(property)) {
                throw new IllegalArgumentException("property cannot be blank or null");
            }
        }
    }
    /**
     * Calls a method, written as {@code base.method(arguments)}.
     *
     * @param bindExpression the expression whose method is called
     * @param methodName     the name of the method
     * @param args           the arguments
     */
    record MethodCall(BindExpression bindExpression, java.lang.String methodName, List<BindExpression> args) implements
            BindExpression {
        /**
         * Creates the expression.
         *
         * @throws NullPointerException     if {@code bindExpression} or {@code args} is null
         * @throws IllegalArgumentException if {@code methodName} is null or blank
         */
        public MethodCall {
            Objects.requireNonNull(bindExpression, "expression cannot be null");
            Objects.requireNonNull(args, "args cannot be null");
            if (StringUtils.isNullOrBlank(methodName)) {
                throw new IllegalArgumentException("methodName cannot be blank or null");
            }
        }
    }
    /**
     * Reads an element of a list or map, written as {@code base[key]}.
     *
     * @param bindExpression the list or map
     * @param key            the index or key
     */
    record CollectionAccess(BindExpression bindExpression, BindExpression key) implements BindExpression {
        /**
         * Creates the expression.
         *
         * @throws NullPointerException if {@code bindExpression} or {@code key} is null
         */
        public CollectionAccess {
            Objects.requireNonNull(bindExpression, "expression cannot be null");
            Objects.requireNonNull(key, "key cannot be null");
        }
    }
    /**
     * Negates a number, written as {@code -expression}.
     *
     * @param bindExpression the negated number
     */
    record Negate(BindExpression bindExpression) implements BindExpression {
        /**
         * Creates the expression.
         *
         * @throws NullPointerException if {@code bindExpression} is null
         */
        public Negate {
            Objects.requireNonNull(bindExpression, "expression cannot be null");
        }
    }
    /**
     * Inverts a boolean, written as {@code !expression}.
     *
     * @param bindExpression the inverted boolean
     */
    record Invert(BindExpression bindExpression) implements BindExpression {
        /**
         * Creates the expression.
         *
         * @throws NullPointerException if {@code bindExpression} is null
         */
        public Invert {
            Objects.requireNonNull(bindExpression, "expression cannot be null");
        }
    }
    /**
     * Multiplies two numbers, written as {@code left * right}.
     *
     * @param left  the left operand
     * @param right the right operand
     */
    record Multiply(BindExpression left, BindExpression right) implements BindExpression {
        /**
         * Creates the expression.
         *
         * @throws NullPointerException if {@code left} or {@code right} is null
         */
        public Multiply {
            Objects.requireNonNull(left, "left cannot be null");
            Objects.requireNonNull(right, "right cannot be null");
        }
    }
    /**
     * Divides two numbers, written as {@code left / right}.
     *
     * @param left  the left operand
     * @param right the right operand
     */
    record Divide(BindExpression left, BindExpression right) implements BindExpression {
        /**
         * Creates the expression.
         *
         * @throws NullPointerException if {@code left} or {@code right} is null
         */
        public Divide {
            Objects.requireNonNull(left, "left cannot be null");
            Objects.requireNonNull(right, "right cannot be null");
        }
    }
    /**
     * The remainder of dividing two numbers, written as {@code left % right}.
     *
     * @param left  the left operand
     * @param right the right operand
     */
    record Modulo(BindExpression left, BindExpression right) implements BindExpression {
        /**
         * Creates the expression.
         *
         * @throws NullPointerException if {@code left} or {@code right} is null
         */
        public Modulo {
            Objects.requireNonNull(left, "left cannot be null");
            Objects.requireNonNull(right, "right cannot be null");
        }
    }
    /**
     * Adds two numbers, written as {@code left + right}.
     *
     * @param left  the left operand
     * @param right the right operand
     */
    record Add(BindExpression left, BindExpression right) implements BindExpression {
        /**
         * Creates the expression.
         *
         * @throws NullPointerException if {@code left} or {@code right} is null
         */
        public Add {
            Objects.requireNonNull(left, "left cannot be null");
            Objects.requireNonNull(right, "right cannot be null");
        }
    }
    /**
     * Subtracts two numbers, written as {@code left - right}.
     *
     * @param left  the left operand
     * @param right the right operand
     */
    record Subtract(BindExpression left, BindExpression right) implements BindExpression {
        /**
         * Creates the expression.
         *
         * @throws NullPointerException if {@code left} or {@code right} is null
         */
        public Subtract {
            Objects.requireNonNull(left, "left cannot be null");
            Objects.requireNonNull(right, "right cannot be null");
        }
    }
    /**
     * Whether the left operand is greater, written as {@code left > right}.
     *
     * @param left  the left operand
     * @param right the right operand
     */
    record GreaterThan(BindExpression left, BindExpression right) implements BindExpression {
        /**
         * Creates the expression.
         *
         * @throws NullPointerException if {@code left} or {@code right} is null
         */
        public GreaterThan {
            Objects.requireNonNull(left, "left cannot be null");
            Objects.requireNonNull(right, "right cannot be null");
        }
    }
    /**
     * Whether the left operand is greater or equal, written as {@code left >= right}.
     *
     * @param left  the left operand
     * @param right the right operand
     */
    record GreaterThanEqual(BindExpression left, BindExpression right) implements BindExpression {
        /**
         * Creates the expression.
         *
         * @throws NullPointerException if {@code left} or {@code right} is null
         */
        public GreaterThanEqual {
            Objects.requireNonNull(left, "left cannot be null");
            Objects.requireNonNull(right, "right cannot be null");
        }
    }
    /**
     * Whether the left operand is less, written as {@code left < right}.
     *
     * @param left  the left operand
     * @param right the right operand
     */
    record LessThan(BindExpression left, BindExpression right) implements BindExpression {
        /**
         * Creates the expression.
         *
         * @throws NullPointerException if {@code left} or {@code right} is null
         */
        public LessThan {
            Objects.requireNonNull(left, "left cannot be null");
            Objects.requireNonNull(right, "right cannot be null");
        }
    }
    /**
     * Whether the left operand is less or equal, written as {@code left <= right}.
     *
     * @param left  the left operand
     * @param right the right operand
     */
    record LessThanEqual(BindExpression left, BindExpression right) implements BindExpression {
        /**
         * Creates the expression.
         *
         * @throws NullPointerException if {@code left} or {@code right} is null
         */
        public LessThanEqual {
            Objects.requireNonNull(left, "left cannot be null");
            Objects.requireNonNull(right, "right cannot be null");
        }
    }
    /**
     * Whether the operands are equal, written as {@code left == right}.
     *
     * @param left  the left operand
     * @param right the right operand
     */
    record Equal(BindExpression left, BindExpression right) implements BindExpression {
        /**
         * Creates the expression.
         *
         * @throws NullPointerException if {@code left} or {@code right} is null
         */
        public Equal {
            Objects.requireNonNull(left, "left cannot be null");
            Objects.requireNonNull(right, "right cannot be null");
        }
    }
    /**
     * Whether the operands are not equal, written as {@code left != right}.
     *
     * @param left  the left operand
     * @param right the right operand
     */
    record NotEqual(BindExpression left, BindExpression right) implements BindExpression {
        /**
         * Creates the expression.
         *
         * @throws NullPointerException if {@code left} or {@code right} is null
         */
        public NotEqual {
            Objects.requireNonNull(left, "left cannot be null");
            Objects.requireNonNull(right, "right cannot be null");
        }
    }
    /**
     * Whether both booleans are true, written as {@code left && right}.
     *
     * @param left  the left operand
     * @param right the right operand
     */
    record And(BindExpression left, BindExpression right) implements BindExpression {
        /**
         * Creates the expression.
         *
         * @throws NullPointerException if {@code left} or {@code right} is null
         */
        public And {
            Objects.requireNonNull(left, "left cannot be null");
            Objects.requireNonNull(right, "right cannot be null");
        }
    }
    /**
     * Whether either boolean is true, written as {@code left || right}.
     *
     * @param left  the left operand
     * @param right the right operand
     */
    record Or(BindExpression left, BindExpression right) implements BindExpression {
        /**
         * Creates the expression.
         *
         * @throws NullPointerException if {@code left} or {@code right} is null
         */
        public Or {
            Objects.requireNonNull(left, "left cannot be null");
            Objects.requireNonNull(right, "right cannot be null");
        }
    }
    /**
     * A variable of the document, such as an object with an {@code fx:id} or the {@code controller}.
     *
     * @param value the name of the variable
     */
    record Variable(java.lang.String value) implements BindExpression {
        /**
         * Creates the expression.
         *
         * @throws IllegalArgumentException if {@code value} is null or blank
         */
        public Variable {
            if (StringUtils.isNullOrBlank(value)) {
                throw new IllegalArgumentException("value cannot be null or blank");
            }
        }
    }
    /**
     * A string literal, in single or double quotes.
     *
     * @param value the text, without the quotes
     */
    record String(java.lang.String value) implements BindExpression {
        /**
         * Creates the expression.
         *
         * @throws NullPointerException if {@code value} is null
         */
        public String {
            Objects.requireNonNull(value, "value cannot be null");
        }
    }
    /**
     * A whole number literal.
     *
     * @param value the number
     */
    record Whole(long value) implements BindExpression {}
    /**
     * A decimal number literal, with a fractional part or an exponent.
     *
     * @param value the number
     */
    record Fraction(double value) implements BindExpression {}
    /**
     * A boolean literal, {@code true} or {@code false}.
     *
     * @param value the boolean
     */
    record Boolean(boolean value) implements BindExpression {}
    /**
     * The {@code null} literal.
     */
    record Null() implements BindExpression {}
}
