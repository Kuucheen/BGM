// Writes the AltStore / SideStore source JSON for all published releases with an .ipa, plus an optional draft tag.
// Usage: node tools/altstore-source.mjs [tag] > altstore-source.json
const repo = process.env.GITHUB_REPOSITORY || 'Kuucheen/BGM'
const draftTag = process.argv[2]
const bundleIdentifier = 'io.github.kuucheen.bettergithub'
const tintColor = '#3FB950' // Default icon color in tools/app-icons.mjs.
const minOSVersion = '16.0' // Matches IPHONEOS_DEPLOYMENT_TARGET in iosApp/BetterGitHub.xcodeproj/project.pbxproj.
const screenshotSize = { width: 822, height: 1668 } // Matches docs/screenshots/*.webp.
const screenshots = ['repository', 'review', 'actions', 'issues', 'code', 'widgets']
// Must match the .ipa (iosApp/AppGroup.entitlements, iosApp/BetterGitHub/Info.plist, iosApp/Widgets/Info.plist).
const appPermissions = {
  entitlements: ['com.apple.security.application-groups'],
  privacy: {},
}

function githubHeaders() {
  const token = process.env.GH_TOKEN || process.env.GITHUB_TOKEN
  return {
    Accept: 'application/vnd.github+json',
    'User-Agent': 'bgm-altstore-source',
    ...(token ? { Authorization: `Bearer ${token}` } : {}),
  }
}

async function fetchReleases() {
  const releases = []
  let url = `https://api.github.com/repos/${repo}/releases?per_page=100`
  while (url) {
    const response = await fetch(url, { headers: githubHeaders() })
    if (!response.ok) throw new Error(`GitHub API ${response.status} for ${url}`)
    releases.push(...(await response.json()))
    const link = response.headers.get('link') ?? ''
    url = link.match(/<([^>]+)>;\s*rel="next"/)?.[1] ?? null
  }
  return releases
}

function plainNotes(body) {
  return (body ?? '')
    .replaceAll('\r\n', '\n')
    .replace(/(?:^|\n)##\s+Installing\b[\s\S]*$/, '')
    .replace(/^#{1,6}\s+/gm, '')
    .replace(/\[([^\]]+)\]\([^)]+\)/g, '$1')
    .replace(/\*\*|`/g, '')
    .replace(/^[-*]\s+/gm, '• ')
    .trim()
}

function versionFromRelease(release) {
  const ipa = release.assets?.find((asset) => asset.name.endsWith('.ipa'))
  if (!ipa) {
    if (release.tag_name === draftTag) throw new Error(`Release ${draftTag} has no .ipa asset`)
    return null
  }
  const sha256 = ipa.digest?.startsWith('sha256:') ? ipa.digest.slice('sha256:'.length).toLowerCase() : undefined
  const notes = plainNotes(release.body)
  const date = release.draft ? new Date().toISOString().replace(/\.\d{3}Z$/, 'Z') : release.published_at || release.created_at
  const entry = {
    version: release.tag_name.replace(/^v/, ''),
    date,
    ...(notes ? { localizedDescription: notes } : {}),
    downloadURL: `https://github.com/${repo}/releases/download/${encodeURIComponent(release.tag_name)}/${encodeURIComponent(ipa.name)}`,
    size: ipa.size,
    ...(sha256 ? { sha256 } : {}),
    minOSVersion,
  }
  return entry
}

const releases = await fetchReleases()
if (draftTag && !releases.some((release) => release.tag_name === draftTag)) {
  throw new Error(`Release ${draftTag} not found`)
}

const versions = releases
  .filter((release) => release.tag_name === draftTag || (!release.draft && !release.prerelease))
  .map(versionFromRelease)
  .filter(Boolean)
  .sort((a, b) => Date.parse(b.date) - Date.parse(a.date))

if (versions.length === 0) throw new Error('No releases with an .ipa asset found')

const rawBase = `https://raw.githubusercontent.com/${repo}/main`
const iconURL = `${rawBase}/iosApp/BetterGitHub/Assets.xcassets/AppIcon.appiconset/icon.png`
const source = {
  name: 'BGM',
  subtitle: 'An unofficial GitHub app for iOS',
  description: "An unofficial GitHub app built to match github.com, using GitHub's own Primer design system.",
  iconURL,
  headerURL: `${rawBase}/docs/banner.png`,
  website: `https://github.com/${repo}`,
  tintColor,
  featuredApps: [bundleIdentifier],
  apps: [
    {
      name: 'BGM',
      bundleIdentifier,
      developerName: repo.split('/')[0],
      subtitle: 'An unofficial GitHub app built with Primer.',
      localizedDescription:
        "An unofficial GitHub app built to match github.com, using GitHub's own Primer design system.\n\n" +
        'Requires iOS 16 or later, and iOS 17 for widgets. Keep the app extension if your sideloading tool asks whether ' +
        'to remove it, because the widgets need it.\n\n' +
        'Includes your dashboard and activity feed, search, Inbox notifications, code browsing and editing with syntax ' +
        'highlighting and blame, pull request reviews, issues and discussions, Actions, Projects, repositories, profiles, ' +
        '15 widgets, Gists, Codespaces, multiple accounts, GitHub Enterprise, and 14 Primer themes.',
      iconURL,
      tintColor,
      category: 'developer',
      screenshots: screenshots.map((name) => ({ imageURL: `${rawBase}/docs/screenshots/${name}.webp`, ...screenshotSize })),
      versions,
      appPermissions,
    },
  ],
  news: [],
}

process.stdout.write(`${JSON.stringify(source, null, 2)}\n`)
