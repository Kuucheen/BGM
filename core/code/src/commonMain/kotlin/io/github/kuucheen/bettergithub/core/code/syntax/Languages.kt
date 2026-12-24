package io.github.kuucheen.bettergithub.core.code.syntax

internal class Language(val title: String, val grammar: Grammar)

/** All languages that can be highlighted. */
internal object Languages {
    private val names = HashMap<String, Language>()
    private val extensions = HashMap<String, Language>()
    private val fileNames = HashMap<String, Language>()
    private val interpreters = HashMap<String, Language>()

    /** Every language once. */
    val all: Collection<Language> get() = names.values.toSet()

    init {
        add("Kotlin", KotlinGrammar, "kt kts ktm", interpreters = "kotlin")
        add("Java", JavaGrammar, "java jav jsh")
        add("Groovy", GroovyGrammar, "groovy gradle grt gvy gsh", files = "jenkinsfile", interpreters = "groovy")
        add("Scala", ScalaGrammar, "scala sc sbt", interpreters = "scala")
        add("Swift", SwiftGrammar, "swift", interpreters = "swift")
        add("Objective-C", ObjectiveCGrammar, "m mm", names = "objc obj-c objectivec objective-c++")
        add("C", CGrammar, "c h idc cats")
        add("C++", CppGrammar, "cpp cc cxx c++ hpp hh hxx h++ ino ipp tpp inl cu cuh metal glsl vert frag hlsl", names = "cpp arduino")
        add("C#", CSharpGrammar, "cs csx cake", names = "csharp")
        add("Go", GoGrammar, "go", names = "golang", files = "go.mod go.work")
        add("Rust", RustGrammar, "rs", interpreters = "rust-script")
        add("Zig", ZigGrammar, "zig zon")
        add("JavaScript", JavaScriptGrammar, "js mjs cjs jsx es6 jsm", names = "node", files = "jakefile", interpreters = "node nodejs bun")
        add("TypeScript", TypeScriptGrammar, "ts mts cts", interpreters = "deno ts-node tsx")
        add("TSX", TsxGrammar, "tsx")
        add("Vue", VueGrammar, "vue")
        add("Svelte", SvelteGrammar, "svelte astro")
        add("HTML", HtmlGrammar, HTML_EXTENSIONS, names = "html+erb")
        add("XML", XmlGrammar, XML_EXTENSIONS, files = "pom.xml .classpath .project web.config nuget.config")
        add("CSS", CssGrammar, "css")
        add("SCSS", ScssGrammar, "scss sass")
        add("Less", LessGrammar, "less")
        add("JSON", JsonGrammar, JSON_EXTENSIONS, names = "json with comments", files = JSON_FILES)
        add("YAML", YamlGrammar, "yml yaml mir reek clangd cff", files = ".clang-format .clang-tidy .gemrc glide.lock pixi.lock")
        add("TOML", TomlGrammar, "toml", files = "cargo.lock poetry.lock pdm.lock uv.lock pipfile gopkg.lock")
        add("INI", IniGrammar, "ini cfg conf cnf desktop service timer socket prefs", files = INI_FILES)
        add("Java Properties", JavaPropertiesGrammar, "properties", names = "properties")
        add("Ignore List", PatternListGrammar, "gitignore", names = "ignore", files = PATTERN_FILES)
        add("GraphQL", GraphQlGrammar, "graphql gql graphqls")
        add("Protocol Buffer", ProtobufGrammar, "proto textproto", names = "protobuf")
        add("HCL", HclGrammar, "hcl tf tfvars nomad tofu", names = "terraform")
        add("SQL", SqlGrammar, "sql ddl dml pgsql mysql psql plsql sq prc tab udf viw", names = "sqlite postgresql")
        add("Markdown", MarkdownGrammar, "md markdown mdown mdwn mkd mkdn mdx qmd rmd livemd", files = "contents.lr")
        add("TeX", LatexGrammar, "tex sty cls ltx bib dtx ins", names = "latex")
        add("Diff", DiffGrammar, "diff patch", names = "udiff")
        add("Python", PythonGrammar, PYTHON_EXTENSIONS, names = "python3 starlark", files = PYTHON_FILES, interpreters = "python")
        add(
            "Ruby", RubyGrammar,
            "rb rbi rake gemspec podspec jbuilder ru builder rabl thor", files = RUBY_FILES, interpreters = "ruby jruby rake",
        )
        add("PHP", PhpGrammar, "php php3 php4 php5 phps phpt phtml", interpreters = "php")
        add("Perl", PerlGrammar, "pl pm perl t psgi", files = "cpanfile", interpreters = "perl")
        add("Lua", LuaGrammar, "lua luau rockspec nse", files = ".luacheckrc", interpreters = "lua luajit")
        add("R", RGrammar, "r rsx", names = "rscript", files = ".rprofile", interpreters = "rscript")
        add("Julia", JuliaGrammar, "jl", interpreters = "julia")
        add("Dart", DartGrammar, "dart", interpreters = "dart")
        add("Clojure", LispGrammar, "clj cljs cljc cljx edn bb", interpreters = "bb")
        add("Lisp", LispGrammar, "lisp lsp el scm ss rkt fnl", names = "scheme racket elisp emacs-lisp common-lisp")
        add("Elixir", ElixirGrammar, "ex exs", files = "mix.lock", interpreters = "elixir")
        add("Erlang", ErlangGrammar, "erl hrl escript", files = "rebar.config", interpreters = "escript")
        add("Haskell", HaskellGrammar, "hs hs-boot hsc lhs purs elm", interpreters = "runhaskell stack")
        add("OCaml", OCamlGrammar, "ml mli mll mly eliom", interpreters = "ocaml ocamlrun")
        add("F#", FSharpGrammar, "fs fsi fsx", names = "fsharp")
        add("Nix", NixGrammar, "nix")
        add("Shell", ShellGrammar, SHELL_EXTENSIONS, names = SHELL_NAMES, files = SHELL_FILES, interpreters = "sh bash zsh dash ksh ash")
        add("PowerShell", PowerShellGrammar, "ps1 psm1 psd1", names = "pwsh", interpreters = "pwsh")
        add("Dockerfile", DockerfileGrammar, "dockerfile containerfile", names = "docker", files = "dockerfile containerfile")
        add(
            "Makefile", MakefileGrammar,
            "mk mak make", files = "makefile gnumakefile makefile.am makefile.in kbuild", interpreters = "make",
        )
        add("CMake", CMakeGrammar, "cmake", files = "cmakelists.txt")
        add("Vim Script", VimGrammar, "vim vmb", names = "viml vim", files = ".vimrc _vimrc vimrc .gvimrc")
    }

    private fun add(
        title: String,
        grammar: Grammar,
        extensions: String,
        names: String = "",
        files: String = "",
        interpreters: String = "",
    ) {
        val language = Language(title, grammar)
        this.names[title.lowercase()] = language
        extensions.split(' ').forEach {
            this.extensions[it] = language
            if (it !in this.names) this.names[it] = language
        }
        names.split(' ').forEach { this.names[it] = language }
        files.split(' ').forEach { fileNames[it] = language }
        interpreters.split(' ').forEach { this.interpreters[it] = language }
    }

    /** Finds a language as it is written behind the three backticks of Markdown, such as `kotlin`, `kt` or `C++`. */
    fun byName(name: String): Language? = names[name.trim().lowercase().ifEmpty { return null }]

    /** Finds the language of a file by its name, or else by the interpreter in its [firstLine]. */
    fun ofFile(path: String, firstLine: String = ""): Language? {
        val name = path.substringAfterLast('/').lowercase()
        return byFileName(name) ?: byInterpreter(firstLine)
    }

    private fun byFileName(name: String): Language? {
        fileNames[name.ifEmpty { return null }]?.let { return it }
        if (name.startsWith("dockerfile.")) return fileNames["dockerfile"]
        if (name.startsWith(".env")) return names["shell"]
        // `foo.html.erb`, `config.json.example`: the last extension that is known wins.
        val parts = name.split('.')
        return parts.drop(1).asReversed().firstNotNullOfOrNull(extensions::get)
    }

    /** `#!/usr/bin/env python3` */
    private fun byInterpreter(firstLine: String): Language? {
        if (!firstLine.startsWith("#!")) return if (firstLine.startsWith("<?xml")) names["xml"] else null
        val command = firstLine.drop(2).trim().split(' ').map { it.substringAfterLast('/') }.filter { it.isNotEmpty() }
        val interpreter = if (command.firstOrNull() == "env") command.drop(1).firstOrNull { !it.startsWith('-') } else command.firstOrNull()
        return interpreter?.lowercase()?.let { interpreters[it] ?: interpreters[it.trimEnd { char -> char.isDigit() || char == '.' }] }
    }
}

private const val HTML_EXTENSIONS = "html htm xhtml hta ejs hbs handlebars mustache jinja jinja2 j2 njk liquid twig cshtml razor"

private const val XML_EXTENSIONS =
    "xml svg xsd xsl xslt plist csproj fsproj vbproj vcxproj props targets nuspec resx xaml axml storyboard xib iml rss atom wsdl kml " +
    "gpx pom ui qrc tmlanguage launch entitlements xcscheme jnlp rdf"

private const val JSON_EXTENSIONS =
    "json jsonc json5 jsonl geojson topojson webmanifest har ipynb code-workspace jsonld gltf avsc tfstate lottie"

private const val JSON_FILES =
    ".babelrc .eslintrc .prettierrc .swcrc .jshintrc .jscsrc .watchmanconfig .arcconfig composer.lock flake.lock pipfile.lock " +
    "bun.lock .all-contributorsrc deno.lock package.resolved"

private const val INI_FILES = ".editorconfig .gitconfig .gitmodules .npmrc .flake8 .pylintrc .coveragerc .curlrc .buckconfig .hgrc"

private const val PATTERN_FILES =
    ".gitignore .dockerignore .npmignore .eslintignore .prettierignore .gitattributes .ignore .vscodeignore .helmignore .gcloudignore " +
    ".stylelintignore codeowners .git-blame-ignore-revs"

private const val PYTHON_EXTENSIONS = "py pyi pyw py3 pyx pxd gyp gypi bzl star"
private const val PYTHON_FILES =
    "sconstruct sconscript snakefile wscript build build.bazel workspace workspace.bazel module.bazel tiltfile buck"

private const val RUBY_FILES =
    "gemfile rakefile podfile fastfile appfile matchfile vagrantfile brewfile guardfile capfile dangerfile deliverfile berksfile " +
    ".irbrc .pryrc"

private const val SHELL_EXTENSIONS = "sh bash zsh ksh fish bats command ebuild envrc zsh-theme"
private const val SHELL_NAMES = "shell shell-script console shellsession shell-session terminal env dotenv"

private const val SHELL_FILES =
    ".bashrc .bash_profile .bash_aliases .bash_logout .profile .zshrc .zshenv .zprofile .zlogin .kshrc .envrc gradlew apkbuild " +
    "pkgbuild mvnw"
