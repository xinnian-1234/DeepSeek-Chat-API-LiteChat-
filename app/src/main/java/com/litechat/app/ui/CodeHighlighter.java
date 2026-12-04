package com.litechat.app.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;

import com.litechat.app.util.Ui;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Lightweight syntax colouring for fenced code blocks. */
public final class CodeHighlighter {
    private static final Set<String> KEYWORDS = new HashSet<>(Arrays.asList(
            // Java / Kotlin / C / C++ / C# / JS / TS / Go / Rust
            "abstract", "assert", "async", "await", "boolean", "break", "byte", "case", "catch",
            "char", "class", "const", "constexpr", "continue", "data", "def", "default", "defer",
            "delete", "do", "double", "dynamic", "else", "enum", "export", "extends", "extern",
            "false", "final", "finally", "float", "fn", "for", "foreach", "from", "fun", "function",
            "go", "goto", "if", "implements", "import", "in", "init", "instanceof", "int",
            "interface", "internal", "is", "lambda", "let", "long", "loop", "match", "module",
            "mut", "namespace", "new", "nil", "none", "not", "null", "object", "operator", "or",
            "override", "package", "pass", "private", "protected", "protocol", "pub", "public",
            "raise", "readonly", "record", "ref", "return", "sealed", "self", "short", "sizeof",
            "static", "strictfp", "struct", "super", "switch", "synchronized", "this", "throw",
            "throws", "trait", "transient", "true", "try", "type", "typeof", "union", "unsigned",
            "use", "using", "val", "var", "virtual", "void", "volatile", "when", "where", "while",
            "with", "yield", "and", "as", "breakpoint", "continue",
            // Python / shell / SQL
            "print", "elif", "except", "global", "nonlocal", "lambda", "None", "True", "False",
            "echo", "then", "fi", "done", "esac", "select", "insert", "update", "where", "join",
            "group", "order", "limit", "create", "table", "alter", "drop", "into", "values",
            "primary", "key", "foreign", "references", "index", "on", "having", "distinct"));

    private static final Set<String> TYPES = new HashSet<>(Arrays.asList(
            "String", "Object", "List", "Map", "Set", "Optional", "Integer", "Long", "Double",
            "Float", "Boolean", "Byte", "Character", "Void", "Any", "Array", "Promise", "Future",
            "CompletableFuture", "Throwable", "Exception", "Error", "View", "Context", "Activity",
            "Fragment", "Runnable", "Thread", "HashMap", "ArrayList", "JSONObject", "JSONArray"));

    private CodeHighlighter() {}

    public static CharSequence highlight(Context c, String code, String language) {
        String lang = language == null ? "" : language.toLowerCase(Locale.ROOT).trim();
        SpannableStringBuilder out = new SpannableStringBuilder(code == null ? "" : code);
        if (out.length() == 0 || out.length() > 60_000) {
            return out;
        }
        Palette p = Palette.forContext(c);
        if (lang.isEmpty() || !isKnownLanguage(lang)) {
            return out;
        }
        int n = out.length();
        int i = 0;
        while (i < n) {
            char ch = out.charAt(i);
            if (ch == '/' && i + 1 < n && out.charAt(i + 1) == '/') {
                int end = lineEnd(out, i + 2);
                out.setSpan(new ForegroundColorSpan(p.comment), i, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                i = end;
                continue;
            }
            if (ch == '#' && isHashCommentLanguage(lang)) {
                int end = lineEnd(out, i + 1);
                out.setSpan(new ForegroundColorSpan(p.comment), i, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                i = end;
                continue;
            }
            if (ch == '-' && i + 1 < n && out.charAt(i + 1) == '-'
                    && ("sql".equals(lang) || "lua".equals(lang))) {
                int end = lineEnd(out, i + 2);
                out.setSpan(new ForegroundColorSpan(p.comment), i, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                i = end;
                continue;
            }
            if (ch == '/' && i + 1 < n && out.charAt(i + 1) == '*') {
                int close = out.toString().indexOf("*/", i + 2);
                int end = close < 0 ? n : close + 2;
                out.setSpan(new ForegroundColorSpan(p.comment), i, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                i = end;
                continue;
            }
            if (ch == '"' || ch == '\'' || ch == '`') {
                int j = i + 1;
                while (j < n) {
                    char cj = out.charAt(j);
                    if (cj == '\\' && j + 1 < n) {
                        j += 2;
                        continue;
                    }
                    if (cj == ch) {
                        j++;
                        break;
                    }
                    if (cj == '\n' && ch != '`') {
                        break;
                    }
                    j++;
                }
                out.setSpan(new ForegroundColorSpan(p.string), i, j, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                i = j;
                continue;
            }
            if (Character.isDigit(ch) && (i == 0 || !Character.isLetterOrDigit(out.charAt(i - 1)))) {
                int j = i + 1;
                while (j < n && (Character.isDigit(out.charAt(j))
                        || out.charAt(j) == '.' || out.charAt(j) == 'x'
                        || out.charAt(j) == 'X' || (out.charAt(j) >= 'a' && out.charAt(j) <= 'f')
                        || (out.charAt(j) >= 'A' && out.charAt(j) <= 'F')
                        || out.charAt(j) == '_')) {
                    j++;
                }
                out.setSpan(new ForegroundColorSpan(p.number), i, j, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                i = j;
                continue;
            }
            if (Character.isLetter(ch) || ch == '_') {
                int j = i + 1;
                while (j < n && (Character.isLetterOrDigit(out.charAt(j)) || out.charAt(j) == '_')) {
                    j++;
                }
                String word = out.subSequence(i, j).toString();
                if (KEYWORDS.contains(word)) {
                    out.setSpan(new ForegroundColorSpan(p.keyword), i, j, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    out.setSpan(new StyleSpan(Typeface.BOLD), i, j, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                } else if (TYPES.contains(word) || Character.isUpperCase(word.charAt(0))) {
                    out.setSpan(new ForegroundColorSpan(p.type), i, j, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                } else {
                    int k = j;
                    while (k < n && Character.isWhitespace(out.charAt(k))) {
                        k++;
                    }
                    if (k < n && out.charAt(k) == '(') {
                        out.setSpan(new ForegroundColorSpan(p.function), i, j,
                                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                }
                i = j;
                continue;
            }
            i++;
        }
        return out;
    }

    private static int lineEnd(CharSequence s, int from) {
        int i = from;
        while (i < s.length() && s.charAt(i) != '\n') {
            i++;
        }
        return i;
    }

    private static boolean isKnownLanguage(String lang) {
        switch (lang) {
            case "java": case "kotlin": case "kt": case "python": case "py": case "javascript":
            case "js": case "typescript": case "ts": case "c": case "cpp": case "c++":
            case "csharp": case "cs": case "go": case "golang": case "rust": case "rs":
            case "json": case "sql": case "bash": case "sh": case "shell": case "zsh":
            case "html": case "css": case "xml": case "yaml": case "yml": case "php":
            case "swift": case "dart": case "ruby": case "rb": case "lua":
                return true;
            default:
                return false;
        }
    }

    private static boolean isHashCommentLanguage(String lang) {
        switch (lang) {
            case "python": case "py": case "bash": case "sh": case "shell": case "zsh":
            case "yaml": case "yml": case "ruby": case "rb": case "php":
                return true;
            default:
                return false;
        }
    }

    private static final class Palette {
        final int keyword;
        final int string;
        final int number;
        final int comment;
        final int type;
        final int function;

        private Palette(int keyword, int string, int number, int comment, int type, int function) {
            this.keyword = keyword;
            this.string = string;
            this.number = number;
            this.comment = comment;
            this.type = type;
            this.function = function;
        }

        static Palette forContext(Context c) {
            if (Ui.isDark(c)) {
                return new Palette(0xFFC4A7FF, 0xFF86EFAC, 0xFFFDB022,
                        0xFF7A8494, 0xFF7DD3FC, 0xFFFFD48A);
            }
            return new Palette(0xFF7C3AED, 0xFF067647, 0xFFB54708,
                    0xFF98A2B3, 0xFF0E7090, 0xFF175CD3);
        }
    }
}
