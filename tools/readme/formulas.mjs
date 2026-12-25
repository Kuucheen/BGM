// Turns TeX into MathML, which is how github.com draws formulas too.
import { browserAdaptor } from '@mathjax/src/mjs/adaptors/browserAdaptor.js'
import { STATE } from '@mathjax/src/mjs/core/MathItem.js'
import { SerializedMmlVisitor } from '@mathjax/src/mjs/core/MmlTree/SerializedMmlVisitor.js'
import { RegisterHTMLHandler } from '@mathjax/src/mjs/handlers/html.js'
import { TeX } from '@mathjax/src/mjs/input/tex.js'
import '@mathjax/src/mjs/input/tex/ams/AmsConfiguration.js'
import '@mathjax/src/mjs/input/tex/amscd/AmsCdConfiguration.js'
import '@mathjax/src/mjs/input/tex/base/BaseConfiguration.js'
import '@mathjax/src/mjs/input/tex/bbox/BboxConfiguration.js'
import '@mathjax/src/mjs/input/tex/boldsymbol/BoldsymbolConfiguration.js'
import '@mathjax/src/mjs/input/tex/braket/BraketConfiguration.js'
import '@mathjax/src/mjs/input/tex/cancel/CancelConfiguration.js'
import '@mathjax/src/mjs/input/tex/cases/CasesConfiguration.js'
import '@mathjax/src/mjs/input/tex/colorv2/ColorV2Configuration.js'
import '@mathjax/src/mjs/input/tex/enclose/EncloseConfiguration.js'
import '@mathjax/src/mjs/input/tex/extpfeil/ExtpfeilConfiguration.js'
import '@mathjax/src/mjs/input/tex/gensymb/GensymbConfiguration.js'
import '@mathjax/src/mjs/input/tex/mathtools/MathtoolsConfiguration.js'
import '@mathjax/src/mjs/input/tex/mhchem/MhchemConfiguration.js'
import '@mathjax/src/mjs/input/tex/newcommand/NewcommandConfiguration.js'
import '@mathjax/src/mjs/input/tex/noundefined/NoUndefinedConfiguration.js'
import '@mathjax/src/mjs/input/tex/textcomp/TextcompConfiguration.js'
import '@mathjax/src/mjs/input/tex/textmacros/TextMacrosConfiguration.js'
import '@mathjax/src/mjs/input/tex/unicode/UnicodeConfiguration.js'
import '@mathjax/src/mjs/input/tex/upgreek/UpgreekConfiguration.js'
import '@mathjax/src/mjs/input/tex/verb/VerbConfiguration.js'
import { mathjax } from '@mathjax/src/mjs/mathjax.js'

RegisterHTMLHandler(browserAdaptor())
const input = new TeX({
  packages: [
    'base', 'ams', 'amscd', 'bbox', 'boldsymbol', 'braket', 'cancel', 'cases', 'colorv2', 'enclose', 'extpfeil', 'gensymb', 'mathtools',
    'mhchem', 'newcommand', 'noundefined', 'textcomp', 'textmacros', 'unicode', 'upgreek', 'verb',
  ],
})
const formulas = mathjax.document(document, { InputJax: input })
const visitor = new SerializedMmlVisitor()

window.texToMathML = (tex, display) => visitor.visitTree(formulas.convert(tex, { display, end: STATE.CONVERT }), formulas)
