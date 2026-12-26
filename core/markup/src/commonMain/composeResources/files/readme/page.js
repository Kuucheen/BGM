// Does for a README what the scripts of github.com do, and tells the app what the reader wants.
(() => {
  const dark = document.documentElement.dataset.colorMode === 'dark'
  const waiting = []
  // iOS has no message ports for apps. There messages go to a handler, and the app calls the functions of window.app.
  const handler = window.webkit?.messageHandlers?.app
  let app = handler
  let article

  const tell = (type, data = {}) => {
    const message = JSON.stringify({ type, ...data })
    if (app) app.postMessage(message)
    else waiting.push(message)
  }

  const icon = (...paths) => {
    const svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg')
    svg.setAttribute('viewBox', '0 0 16 16')
    svg.setAttribute('width', '16')
    svg.setAttribute('height', '16')
    for (const data of paths) {
      const path = document.createElementNS('http://www.w3.org/2000/svg', 'path')
      path.setAttribute('d', data)
      svg.append(path)
    }
    return svg
  }
  const copyIcon = () => icon(
    'M0 6.75C0 5.784.784 5 1.75 5h1.5a.75.75 0 0 1 0 1.5h-1.5a.25.25 0 0 0-.25.25v7.5c0 .138.112.25.25.25h7.5a.25.25 0 0 0 .25-.25v-1.5a.75.75 0 0 1 1.5 0v1.5A1.75 1.75 0 0 1 9.25 16h-7.5A1.75 1.75 0 0 1 0 14.25Z',
    'M5 1.75C5 .784 5.784 0 6.75 0h7.5C15.216 0 16 .784 16 1.75v7.5A1.75 1.75 0 0 1 14.25 11h-7.5A1.75 1.75 0 0 1 5 9.25Zm1.75-.25a.25.25 0 0 0-.25.25v7.5c0 .138.112.25.25.25h7.5a.25.25 0 0 0 .25-.25v-7.5a.25.25 0 0 0-.25-.25Z',
  )
  const doneIcon = () => icon(
    'M13.78 4.22a.75.75 0 0 1 0 1.06l-7.25 7.25a.75.75 0 0 1-1.06 0L2.22 9.28a.751.751 0 0 1 .018-1.042.751.751 0 0 1 1.042-.018L6 10.94l6.72-6.72a.75.75 0 0 1 1.06 0Z',
  )
  const expandIcon = () => icon(
    'M3.72 3.72a.75.75 0 011.06 1.06L2.56 7h10.88l-2.22-2.22a.75.75 0 011.06-1.06l3.5 3.5a.75.75 0 010 1.06l-3.5 3.5a.75.75 0 11-1.06-1.06l2.22-2.22H2.56l2.22 2.22a.75.75 0 11-1.06 1.06l-3.5-3.5a.75.75 0 010-1.06l3.5-3.5z',
  )

  const button = (label, picture, action) => {
    const element = document.createElement('button')
    element.type = 'button'
    element.className = 'app-copy'
    element.setAttribute('aria-label', label)
    element.append(picture)
    element.addEventListener('click', () => action(element))
    return element
  }

  const copyButton = (label, text) => button(label, copyIcon(), (element) => {
    tell('copy', { text })
    element.classList.add('is-done')
    element.replaceChildren(doneIcon())
    setTimeout(() => {
      element.classList.remove('is-done')
      element.replaceChildren(copyIcon())
    }, 2000)
  })

  const addCopyButtons = () => {
    for (const code of article.querySelectorAll('pre')) {
      if (code.closest('.js-render-needs-enrichment')) continue
      let box = code.parentElement
      if (!box.matches('.highlight, .snippet-clipboard-content')) {
        box = document.createElement('div')
        box.className = 'snippet-clipboard-content'
        code.replaceWith(box)
        box.append(code)
      }
      box.append(copyButton('Copy code to clipboard', code.textContent.replace(/\n$/, '')))
    }
  }

  const drawFormulas = () => {
    if (!window.texToMathML) return
    for (const element of article.querySelectorAll('math-renderer')) {
      const source = element.textContent.trim()
      const tex = source.replace(/^\$`([^]*)`\$$/, '$1').replace(/^\$\$([^]*)\$\$$/, '$1').replace(/^\$([^]*)\$$/, '$1')
      try {
        element.innerHTML = window.texToMathML(tex, element.classList.contains('js-display-math'))
      } catch {
        element.textContent = source
      }
    }
  }

  // Mermaid, maps and 3D models are drawn by GitHub in a frame of its own. Until it is ready their source is shown.
  const drawDiagram = (section) => {
    const target = section.querySelector('.js-render-enrichment-target')
    const source = section.querySelector('pre')
    let address
    try {
      address = new URL(section.dataset.src)
    } catch {
      return
    }
    const { identity, type } = section.dataset
    if (!target?.dataset.json || !source || !identity || address.protocol !== 'https:') return
    address.searchParams.set('color_mode', dark ? 'dark' : 'light')
    address.hash = identity

    const box = document.createElement('div')
    box.className = 'app-drawing'
    box.style.height = '0'
    const frame = document.createElement('iframe')
    frame.name = identity
    frame.title = `${type} rendered output container`
    frame.sandbox.add('allow-scripts', 'allow-same-origin', 'allow-top-navigation-by-user-activation')
    frame.src = address.href
    box.append(frame)
    section.prepend(box)

    const answer = (body) => frame.contentWindow?.postMessage(JSON.stringify({ type: 'render:cmd', body }), address.origin)
    const service = (name, data) => answer({ cmd: `code_rendering_service:${name}`, [`code_rendering_service:${name}`]: data })
    const width = () => box.getBoundingClientRect().width
    const resize = (height) => {
      if (typeof height === 'number') box.style.height = `${height}px`
    }
    addEventListener('message', (event) => {
      if (event.source !== frame.contentWindow || event.origin !== address.origin) return
      let message = event.data
      try {
        if (typeof message === 'string') message = JSON.parse(message)
      } catch {
        return
      }
      if (message?.type !== 'render') return
      switch (message.body) {
        case 'hello':
          answer({ cmd: 'ack', ack: true })
          answer({ cmd: 'branding', branding: false })
          break
        case 'code_rendering_service:container:get_size':
          service('container:size', { width: width() })
          break
        case 'code_rendering_service:markdown:get_data':
          service('data:ready', { data: JSON.parse(target.dataset.json).data, width: width() })
          break
        case 'ready': {
          resize(message.payload?.height)
          source.hidden = true
          const tools = document.createElement('div')
          tools.className = 'app-drawing-tools'
          if (document.fullscreenEnabled) tools.append(button('Open in fullscreen', expandIcon(), () => box.requestFullscreen()))
          tools.append(copyButton(`Copy ${type} code`, source.textContent))
          section.prepend(tools)
          if (message.payload?.ack) requestAnimationFrame(() => setTimeout(() => service('ready:ack', {})))
          break
        }
        case 'resize':
          resize(message.payload?.height)
          break
        case 'error':
        case 'error:fatal':
        case 'error:invalid':
          box.remove()
      }
    })
  }

  // The same rules as in LinkResolver.anchorName.
  const nameOf = (id) => {
    let name = id.replace(/^#/, '')
    try {
      name = decodeURIComponent(name)
    } catch {
      // Not every percent sign starts a code.
    }
    return name.replace(/^user-content-/, '').toLowerCase()
  }

  // Where the reader wants to be. Images that appear above it move it until everything is there.
  let target
  let lastHeight = 0
  const tellPlace = () => tell('place', { top: target.getBoundingClientRect().top + scrollY })

  const goTo = (anchor) => {
    const name = nameOf(anchor)
    const place = name && [...article.querySelectorAll('[id], [name]')].find((e) => nameOf(e.id) === name || nameOf(e.getAttribute('name') ?? '') === name)
    if (!place) return
    for (let fold = place.closest('details:not([open])'); fold; fold = fold.parentElement.closest('details:not([open])')) fold.open = true
    target = place.closest('.markdown-heading') ?? place
    setTimeout(() => { target = undefined }, 4000)
    if (lastHeight) requestAnimationFrame(tellPlace)
  }

  const onClick = (event) => {
    const link = event.target.closest('a[href]')
    if (!link) return
    event.preventDefault()
    const href = link.getAttribute('href')
    const image = link.dataset.opensImage === undefined ? null : link.querySelector('img')
    if (href.startsWith('#')) goTo(href)
    else if (!image) tell('open', { url: link.href })
    // Tapping a badge that leads nowhere shouldn't cover the screen with it.
    else if (image.clientHeight > 48) tell('image', { url: image.dataset.appFile ?? (image.currentSrc || image.src), alt: image.alt })
  }

  // Images of private repositories need the account, which only the app has.
  const onError = (event) => {
    const image = event.target
    if (!(image instanceof HTMLImageElement) || image.dataset.appFile !== undefined) return
    const address = image.currentSrc || image.src
    if (!address.startsWith('https://raw.githubusercontent.com/')) return
    image.dataset.appFile = address
    image.closest('picture')?.querySelectorAll('source').forEach((source) => source.remove())
    if (handler) tell('file', { url: address })
    else image.src = `https://repo-file.invalid/?${encodeURIComponent(address)}`
  }

  const showFile = (address, data) => {
    for (const image of article.querySelectorAll('img[data-app-file]')) if (image.dataset.appFile === address) image.src = data
  }
  if (handler) window.app = { goTo, showFile }

  addEventListener('error', onError, true)
  addEventListener('click', onClick)
  addEventListener('touchstart', () => { target = undefined }, { passive: true })
  addEventListener('message', (event) => {
    // Frames can send messages too, but only the app has no window.
    if (event.source || !event.ports[0] || app) return
    app = event.ports[0]
    app.onmessage = ({ data }) => goTo(data)
    waiting.splice(0).forEach((message) => app.postMessage(message))
  })
  addEventListener('DOMContentLoaded', () => {
    article = document.querySelector('.markdown-body')
    addCopyButtons()
    drawFormulas()
    article.querySelectorAll('section.js-render-needs-enrichment[data-src]').forEach(drawDiagram)
    new ResizeObserver(() => {
      // Before the page is on the screen it has no width, which makes it endlessly long.
      if (innerWidth === 0) return
      const height = article.getBoundingClientRect().bottom + scrollY
      if (height === lastHeight) return
      lastHeight = height
      tell('height', { height })
      if (target) tellPlace()
    }).observe(article)
  })
})()
