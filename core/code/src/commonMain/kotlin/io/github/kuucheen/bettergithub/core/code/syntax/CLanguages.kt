package io.github.kuucheen.bettergithub.core.code.syntax

import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Constant
import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Entity
import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Keyword
import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Variable

private const val C_KEYWORDS = """
    auto break case const continue default do else enum extern for goto if inline register restrict return sizeof static
    struct switch typedef union volatile while _Alignas _Alignof _Atomic _Bool _Generic _Noreturn _Static_assert _Thread_local
"""

private const val CPP_KEYWORDS = """
    alignas alignof asm catch class co_await co_return co_yield concept consteval constexpr constinit const_cast decltype delete
    dynamic_cast explicit export final friend import module mutable namespace new noexcept operator override private protected public
    reinterpret_cast requires static_assert static_cast template thread_local throw try typeid typename using virtual
    and or not xor bitand bitor compl
"""

private const val C_TYPES = "void char short int long float double signed unsigned bool"

/** `#include <foo.h>`, `#define FOO` and so on. The rest of the line is ordinary code. */
private fun CodeLexer.readDirective(): Boolean = with(scanner) {
    if (peek() != '#' || !isFirstInLine()) return false
    val nameStart = skipBlanks(pos + 1)
    var nameEnd = nameStart
    while (charAt(nameEnd).isLetter()) nameEnd++
    if (nameEnd == nameStart) return false
    val name = text.substring(nameStart, nameEnd)
    takeTo(nameEnd, Keyword)
    when (name) {
        "include", "import", "include_next" -> {
            pos = skipBlanks()
            if (peek() == '<') takeTo(indexOf('>', limit = lineEnd() - 1) + 1, TokenType.String)
        }
        "define", "undef", "ifdef", "ifndef" -> {
            pos = skipBlanks()
            val from = pos
            skipWhile(syntax::continuesName)
            tokens.add(from, pos, if (name == "define") Entity else Constant)
        }
        "error", "warning", "pragma", "region", "endregion" -> takeTo(lineEnd(), null)
    }
    true
}

internal val CGrammar = codeGrammar {
    cComments()
    strings("\"", "L\"", "u8\"")
    strings("'", type = Constant)
    keywords(C_KEYWORDS)
    constantWords("NULL true false")
    operators("+-*/%=<>!&|^~", Constant)
    calls = Entity
    members = Constant
    arrowMembers = true
    constants = Constant
    custom = { readDirective() }
}

/** `R"delimiter(…)delimiter"` */
private fun CodeLexer.readRawString(): Boolean = with(scanner) {
    if (!startsWith("R\"")) return false
    val open = indexOf('(', limit = nearLineEnd())
    val delimiter = text.substring(pos + 2, open.coerceAtLeast(pos + 2))
    if (delimiter.length > 16 || delimiter.any { it.isWhitespace() || it == '"' }) return false
    val close = ")$delimiter\""
    takeTo(indexOf(close, open) + close.length, TokenType.String)
    true
}

internal val CppGrammar = codeGrammar {
    cComments()
    strings("\"", "L\"", "u8\"", "'")
    keywords("$C_KEYWORDS $CPP_KEYWORDS $C_TYPES")
    constantWords("NULL nullptr true false this")
    declares("class struct namespace enum", Entity)
    calls = Entity
    methodCalls = Constant
    constants = Constant
    digitSeparator = '\''
    custom = { readDirective() || readRawString() }
}

/** `[foo doThis:1 withThat:2]` and `- (void)doThis:(int)a withThat:(int)b`. */
private fun CodeLexer.readSelector(): Boolean = with(scanner) {
    if (!peek().isLetter() || charAt(pos - 1).let { it.isLetterOrDigit() || it == '_' }) return false
    val index = nameEnd()
    if (charAt(index) != ':' || charAt(index + 1) == ':' || charAt(index + 1) == '\n') return false
    val inDeclaration = charAt(index + 1) == '(' && charAt(pos - 1).let { it == ')' || it == ' ' }
    takeTo(index + 1, if (inDeclaration) Entity else Constant)
    true
}

internal val ObjectiveCGrammar = codeGrammar {
    cComments()
    strings("\"", "@\"", "'", close = null)
    keywords("$C_KEYWORDS $C_TYPES id instancetype nonatomic atomic strong weak copy assign readonly readwrite retain nullable nonnull")
    keywords("@interface @implementation @protocol @property @end @class @selector @synthesize @dynamic @optional @required @public")
    keywords("@private @protected @try @catch @finally @throw @autoreleasepool @synchronized @import @available @encode")
    constantWords("nil Nil NULL YES NO TRUE FALSE true false self super _cmd NSString NSArray NSDictionary NSInteger NSUInteger NSNumber")
    constantWords("CGFloat CGRect CGSize CGPoint NSError NSObject NSLog")
    declares("@interface @implementation @protocol", Entity)
    nameChars = "@"
    calls = Entity
    constants = Constant
    custom = { readDirective() || readSelector() }
}

internal val CSharpGrammar = codeGrammar {
    val interpolation = Interpolation("{", '}')
    cComments()
    strings("\"\"\"", multiline = true, escape = null)
    strings("$\"\"\"", multiline = true, escape = null, interpolation = interpolation)
    strings("@\"", multiline = true, escape = null, doubled = true)
    strings("$@\"", "@$\"", multiline = true, escape = null, doubled = true, interpolation = interpolation)
    strings("$\"", interpolation = interpolation)
    strings("\"", "'")
    keywords(
        """abstract as async await base break case catch checked class const continue default delegate do else enum event explicit
        extern finally fixed for foreach from get global goto group if implicit in init interface internal into is join let lock
        namespace new on operator orderby out override params partial private protected public readonly record ref required return
        sealed select set sizeof stackalloc static struct switch throw try typeof unchecked unsafe using var virtual volatile when
        where while with yield and or not file scoped""",
    )
    constantWords("true false null this")
    operators("+-*/%=<>!&|^~?:", Constant)
    calls = Entity
    constants = Constant
    custom = {
        val scanner = scanner
        readDirective() || (scanner.peek() == '[' && scanner.isFirstInLine() && readAttribute())
    }
}

/** `[Serializable]` */
private fun CodeLexer.readAttribute(): Boolean = with(scanner) {
    val nameStart = pos + 1
    if (!charAt(nameStart).isLetter()) return false
    pos = nameStart
    skipWhile { it.isLetterOrDigit() || it == '.' || it == ':' || it == '_' }
    tokens.add(nameStart, pos, Constant)
    true
}

internal val GoGrammar = codeGrammar {
    cComments()
    strings("\"", "'")
    strings("`", multiline = true, escape = null)
    keywords(
        """break case chan const continue default defer else fallthrough for func go goto if import interface map package range
        return select struct switch type var""",
    )
    constantWords("true false nil iota")
    declaresFunctions("func", Entity)
    operators("+-*/%=<>!&|^:", Constant)
    members = Constant
    custom = {
        // A single colon isn't an operator, unlike `:=`.
        val isPlainColon = scanner.peek() == ':' && scanner.peek(1) != '='
        if (isPlainColon) scanner.pos++
        isPlainColon
    }
}

/** `'a` is a lifetime, but `'a'` a character. */
private fun CodeLexer.readLifetime(): Boolean = with(scanner) {
    if (peek() != '\'' || !peek(1).isLetter() || peek(2) == '\'') return false
    take(1, Constant)
    val from = pos
    skipWhile { it.isLetterOrDigit() || it == '_' }
    tokens.add(from, pos, TokenType.Tag)
    true
}

/** `r#"…"#` */
private fun CodeLexer.readRustRawString(): Boolean = with(scanner) {
    if (peek() != 'r' && !startsWith("br")) return false
    var quote = pos + if (peek() == 'b') 2 else 1
    val hashesStart = quote
    while (charAt(quote) == '#') quote++
    if (charAt(quote) != '"') return false
    val close = "\"" + "#".repeat(quote - hashesStart)
    takeTo(indexOf(close, quote + 1) + close.length, TokenType.String)
    true
}

/** `println!(…)` */
private fun CodeLexer.readMacroCall(): Boolean = with(scanner) {
    if (!peek().isLetter() && peek() != '_') return false
    val index = nameEnd()
    if (charAt(index) != '!' || charAt(index + 1) == '=') return false
    val name = text.substring(pos, index)
    takeTo(index + 1, if (name == "macro_rules") Keyword else Entity)
    true
}

internal val RustGrammar = codeGrammar {
    lineComment("//")
    blockComment("/*", "*/", nested = true)
    blockComment("#[", "]", type = Constant)
    blockComment("#![", "]", type = Constant)
    strings("\"", "b\"", "c\"", multiline = true)
    strings("'", "b'")
    keywords(
        """as async await break const continue crate dyn else enum extern fn for if impl in let loop match mod move mut pub ref
        return static struct super trait type union unsafe use where while yield""",
    )
    constantWords("true false")
    words(Variable, "Some None Ok Err")
    declaresFunctions("fn", Entity)
    operators("&", Constant)
    calls = Entity
    members = Constant
    constants = Variable
    custom = { readRustRawString() || readLifetime() || readMacroCall() }
}

internal val ZigGrammar = codeGrammar {
    lineComment("//")
    lineComment("\\\\", type = TokenType.String)
    strings("\"", "'")
    annotations("@", Keyword)
    keywords(
        """addrspace align allowzero and anyframe anytype asm async await break callconv catch comptime const continue defer else
        enum errdefer error export extern fn for if inline linksection noalias noinline nosuspend opaque or orelse packed pub
        resume return struct suspend switch test threadlocal try union unreachable usingnamespace var volatile while
        void bool type anyerror noreturn isize usize comptime_int comptime_float
        u1 u8 u16 u32 u64 u128 i8 i16 i32 i64 i128 f16 f32 f64 f80 f128 c_int c_uint c_char c_long c_ulong""",
    )
    constantWords("true false null undefined")
    declares("const", Variable)
    declaresFunctions("fn", Entity)
    operators("+-*/%=<>!&|^~?", Keyword)
    calls = Variable
    members = Variable
    capitalized = Entity
}
