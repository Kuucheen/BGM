// Looks up endpoints in GitHub's official REST API description.
//
// Usage: node tools/rest-docs.mjs <regex>            lists matching endpoints
//        node tools/rest-docs.mjs GET /repos/{owner}/{repo}/releases   shows parameters, body and response fields
import { existsSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'

const file = join(dirname(fileURLToPath(import.meta.url)), '../build/rest-api.json')
const source = 'https://raw.githubusercontent.com/github/rest-api-description/main/descriptions/api.github.com/api.github.com.json'
if (!existsSync(file)) {
  mkdirSync(dirname(file), { recursive: true })
  writeFileSync(file, Buffer.from(await (await fetch(source)).arrayBuffer()))
}
const api = JSON.parse(readFileSync(file, 'utf8'))
const resolve = (node) => (node?.$ref ? resolve(node.$ref.slice(2).split('/').reduce((at, key) => at[key], api)) : node)
const [first, path] = process.argv.slice(2)

if (!path) {
  const pattern = new RegExp(first, 'i')
  for (const [url, methods] of Object.entries(api.paths)) {
    for (const [method, operation] of Object.entries(methods)) {
      if (pattern.test(url) || pattern.test(operation.summary)) console.log(`${method.toUpperCase().padEnd(6)} ${url}  — ${operation.summary}`)
    }
  }
} else {
  const operation = api.paths[path]?.[first.toLowerCase()]
  if (!operation) {
    console.error('No such endpoint. Try the regex form.')
    process.exit(1)
  }
  const type = (node) => {
    const s = resolve(node)
    if (s?.enum) return s.enum.map((v) => JSON.stringify(v)).join('|')
    if (s?.type === 'array') return `[${type(s.items)}]`
    return Array.isArray(s?.type) ? s.type.join('|') : (s?.type ?? (s?.anyOf || s?.oneOf ? 'any of several' : 'object'))
  }
  const print = (node, indent, depth) => {
    let s = resolve(node)
    if (s?.type === 'array') s = resolve(s.items)
    const variants = s?.allOf ?? s?.oneOf ?? s?.anyOf
    if (variants) return variants.forEach((variant) => print(variant, indent, depth))
    for (const [name, property] of Object.entries(s?.properties ?? {})) {
      if (/_url$/.test(name) && !/avatar_url|html_url|download_url|upload_url/.test(name)) continue
      console.log(`${indent}${name}${s.required?.includes(name) ? '' : '?'}: ${type(property)}`)
      const inner = resolve(property)
      if (depth > 0 && (inner?.properties || inner?.type === 'array' || inner?.anyOf || inner?.allOf)) print(property, `${indent}  `, depth - 1)
    }
  }
  console.log(`${operation.summary}\n${(operation.description ?? '').slice(0, 900)}\n`)
  for (const parameter of (operation.parameters ?? []).map(resolve)) {
    console.log(`${parameter.in} ${parameter.name}${parameter.required ? '' : '?'}: ${type(parameter.schema)}`)
  }
  const body = operation.requestBody?.content?.['application/json']?.schema
  if (body) {
    console.log('\nBody:')
    print(body, '  ', 1)
  }
  for (const [status, response] of Object.entries(operation.responses ?? {})) {
    const schema = resolve(response).content?.['application/json']?.schema
    if (!status.startsWith('2')) continue
    console.log(`\nResponse ${status}: ${schema ? type(schema) : 'no content'}`)
    if (schema) print(schema, '  ', 1)
  }
}
