package calc;

import java.math.*;
import java.util.regex.*;

final class Expression {
    private static final Pattern NUMBER = Pattern.compile("[+-]?(?:[0-9]+(?:[.,][0-9]*)?|[.,][0-9]+)");
    private static final MathContext MC = MathContext.DECIMAL128;

    // Сначала накапливаем произведение, затем прибавляем его к сумме.
    static double evaluate(String input) {
        String s = input.strip();
        BigDecimal sum = BigDecimal.ZERO, term = BigDecimal.ZERO;
        char op = '+';
        int i = 0;
        while (true) {
            while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
            Matcher m = NUMBER.matcher(s).region(i,s.length());
            if (!m.lookingAt()) throw new IllegalArgumentException("Expected number at " + i);
            BigDecimal value = new BigDecimal(m.group().replace(',', '.'));
            switch (op) {
                case '+', '-' -> {
                    sum = sum.add(term);
                    term = op == '+' ? value : value.negate();
                }
                case '*' -> term = term.multiply(value);
                case '/' -> {
                    if (value.signum() == 0) throw new ArithmeticException("Division by zero");
                    term = term.divide(value, MC);
                }
            }
            i = m.end();
            while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
            if (i == s.length()) break;
            op = s.charAt(i++);
            if ("+-*/".indexOf(op) < 0) throw new IllegalArgumentException("Expected operator at " + (i-1));
        }
        double result = sum.add(term).doubleValue();
        if (!Double.isFinite(result)) throw new ArithmeticException("Overflow");
        return result;
    }
}
