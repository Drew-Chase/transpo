// Releases Transpo. `just publish <version>` runs `start` here, which only pushes a tag. The rest runs in
// .github/workflows/release.yml, where the tokens are.
import { execFileSync } from 'node:child_process'
import { appendFileSync, openAsBlob, readFileSync, writeFileSync } from 'node:fs'
import { basename } from 'node:path'

const MODRINTH = { api: 'https://api.modrinth.com/v2', project: 'Q7dQPSi8', fabricApi: 'P7dR8mSH' }
const CURSEFORGE = { api: 'https://minecraft.curseforge.com/api', project: '1898944', fabricApi: 'fabric-api' }
const LOADERS = { fabric: 'Fabric', forge: 'Forge', neoforge: 'NeoForge' }
const JAVA = ['Java 17', 'Java 21', 'Java 25']
const BRANCH = 'master'
const REPOSITORY = 'Drew-Chase/transpo'

const fail = message => { throw new Error(message) }
const read = file => readFileSync(new URL(`../${file}`, import.meta.url), 'utf8').replaceAll('\r\n', '\n')
const write = (file, text) => writeFileSync(new URL(`../${file}`, import.meta.url), text)
const run = (program, ...args) => execFileSync(program, args, { encoding: 'utf8', stdio: ['ignore', 'pipe', 'pipe'] }).trimEnd()

// ---- What is released ----

const currentVersion = () => read('gradle.properties').match(/^version=(.+)$/m)?.[1].trim() ?? fail('gradle.properties has no version')

/** Versions below 1.0 are betas, and so is everything with -beta in it. */
const channel = version => version.includes('-alpha') ? 'alpha' : version.includes('-') || version.startsWith('0.') ? 'beta' : 'release'

/** The Minecraft versions and loaders of the targets in settings.gradle.kts. */
function targets() {
	const versions = new Set(), loaders = new Set()
	for (const [, loader, list] of read('settings.gradle.kts').matchAll(/^\s*targets\("(\w+)", "\w+", (.+)\)$/gm)) {
		loaders.add(loader)
		for (const [, version] of list.matchAll(/"([^"]+)"/g)) versions.add(version)
	}
	if (!versions.size) fail('Found no targets in settings.gradle.kts')
	return { versions: [...versions], loaders: [...loaders] }
}

/** The text below a heading of the changelog, or null if there is no such heading. */
function section(changelog, name) {
	const lines = changelog.split('\n')
	const start = lines.indexOf(`## ${name}`)
	if (start < 0) return null
	const end = lines.findIndex((line, i) => i > start && line.startsWith('## '))
	return lines.slice(start + 1, end < 0 ? undefined : end).join('\n').trim()
}

const notes = version => section(read('CHANGELOG.md'), version) || fail(`CHANGELOG.md has no text under "## ${version}"`)

// ---- On the developer's computer ----

function start(version, dry) {
	if (!/^\d+\.\d+\.\d+(-(alpha|beta|rc)(\.\d+)?)?$/.test(version ?? '')) fail('Give a version such as 0.2.0 or 1.0.0-beta.1')
	const tag = `v${version}`
	const problems = []

	if (run('git', 'branch', '--show-current') !== BRANCH) problems.push(`Switch to ${BRANCH} first`)
	const changed = run('git', 'status', '--porcelain').split('\n').filter(Boolean).map(line => line.slice(3))
	const others = changed.filter(file => file !== 'CHANGELOG.md')
	if (others.length) problems.push(`Commit or undo these changes first (only CHANGELOG.md may differ): ${others.join(', ')}`)
	run('git', 'fetch', '--quiet', 'origin', BRANCH)
	if (run('git', 'rev-list', '--count', `HEAD..origin/${BRANCH}`) !== '0') problems.push(`GitHub has commits that you do not have. Run git pull first`)
	if (run('git', 'tag', '--list', tag) || run('git', 'ls-remote', '--tags', 'origin', `refs/tags/${tag}`))
		problems.push(`${tag} exists already. If its release failed, see "Releases" in the README`)

	let changelog = read('CHANGELOG.md')
	if (section(changelog, version) === null && section(changelog, 'Unreleased')) changelog = changelog.replace(/^## Unreleased$/m, `## ${version}`)
	const text = section(changelog, version)
	if (!text) problems.push(`Write the changes into CHANGELOG.md, under "## Unreleased" or "## ${version}"`)

	// The workflow checks the same, but only after the tag is public.
	try {
		const secrets = JSON.parse(run('gh', 'secret', 'list', '--repo', REPOSITORY, '--json', 'name')).map(it => it.name)
		for (const name of ['CURSEFORGE_TOKEN', 'MODRINTH_TOKEN']) if (!secrets.includes(name)) problems.push(`The secret ${name} is missing on GitHub`)
		const variables = JSON.parse(run('gh', 'variable', 'list', '--repo', REPOSITORY, '--json', 'name,value'))
		if (variables.find(it => it.name === 'MINECRAFT_EULA')?.value !== 'true')
			problems.push('The server tests need your agreement to https://aka.ms/MinecraftEULA. If you agree, set the repository variable MINECRAFT_EULA to true')
	} catch (error) {
		console.log(`Could not ask GitHub about its settings (${error.message.split('\n')[0]}). The release checks them again.`)
	}

	const { versions, loaders } = targets()
	console.log(`Transpo ${version} (${channel(version)}) for ${loaders.map(it => LOADERS[it]).join(', ')} on ${versions.length} Minecraft versions, ${versions[0]} to ${versions.at(-1)}\n`)
	if (text) console.log(`${text}\n`)
	const unpushed = run('git', 'log', '--oneline', `origin/${BRANCH}..HEAD`)
	if (unpushed) console.log(`These commits are pushed too:\n${unpushed}\n`)
	if (problems.length) fail(`Not ready to release:\n${problems.map(it => `- ${it}`).join('\n')}`)
	if (dry) return console.log('Everything is ready. Nothing was changed.')

	write('CHANGELOG.md', changelog)
	write('gradle.properties', read('gradle.properties').replace(/^version=.+$/m, `version=${version}`))
	if (run('git', 'status', '--porcelain')) run('git', 'commit', '--quiet', '-m', `Release Transpo ${version}`, '--', 'CHANGELOG.md', 'gradle.properties')
	run('git', 'tag', '--annotate', tag, '-m', `Transpo ${version}`)
	try {
		run('git', 'push', '--quiet', '--atomic', 'origin', BRANCH, tag)
	} catch (error) {
		run('git', 'tag', '--delete', tag)
		fail(`Nothing was released, because the push failed. Run this again once it is fixed.\n${error.stderr}`)
	}
	console.log(`Pushed ${tag}. GitHub now builds and tests it, and publishes it if everything passes:\nhttps://github.com/${REPOSITORY}/actions/workflows/release.yml`)
}

// ---- On GitHub ----

const token = name => process.env[name] || fail(`The secret ${name} is empty`)

async function request(site, url, options = {}) {
	const response = await fetch(url, { signal: AbortSignal.timeout(300_000), ...options })
	const body = await response.text()
	if (!response.ok) throw Object.assign(new Error(`${site} answered ${response.status}: ${body.slice(0, 500)}`), { status: response.status })
	return JSON.parse(body)
}

const modrinth = (path, options = {}) => request('Modrinth', MODRINTH.api + path,
	{ ...options, headers: { 'Authorization': token('MODRINTH_TOKEN'), 'User-Agent': `${REPOSITORY}/${currentVersion()}` } })
const curseforge = (path, options = {}) => request('CurseForge', CURSEFORGE.api + path,
	{ ...options, headers: { 'X-Api-Token': token('CURSEFORGE_TOKEN') } })

/** CurseForge has a number for everything a file supports. The same name can exist in several groups, such as for Bukkit plugins. */
async function curseforgeIds() {
	const [types, all] = await Promise.all([curseforge('/game/version-types'), curseforge('/game/versions')])
	const { versions, loaders } = targets()
	const ids = [], missing = []
	const find = (group, names, required = true) => {
		const inGroup = new Set(types.filter(it => group.test(it.slug)).map(it => it.id))
		for (const name of names) {
			const found = all.find(it => it.name === name && inGroup.has(it.gameVersionTypeID))
			if (found) ids.push(found.id)
			else if (required) missing.push(name)
			else console.log(`CurseForge does not know ${name}, so it is left out`)
		}
	}
	find(/^minecraft-\d/, versions)
	find(/^modloader/, loaders.map(it => LOADERS[it]))
	find(/^environment/, ['Client', 'Server'])
	find(/^java/, JAVA, false)
	if (missing.length) fail(`CurseForge does not know: ${missing.join(', ')}. Its groups: ${types.map(it => it.slug).join(', ')}`)
	return ids
}

/** Finds what would stop a release before the long build starts. */
async function check() {
	const version = currentVersion()
	if (process.env.GITHUB_REF_TYPE === 'tag') {
		if (process.env.GITHUB_REF_NAME !== `v${version}`) fail(`The tag is ${process.env.GITHUB_REF_NAME}, but gradle.properties says ${version}`)
		if (process.env.MINECRAFT_EULA !== 'true') fail('The server tests need the repository variable MINECRAFT_EULA')
	}
	const text = notes(version)
	if (text.length > 60_000) fail('The changelog is too long for Modrinth')

	const problems = []
	const attempt = async (name, action) => {
		try { console.log(`${name}: ${await action()}`) } catch (error) { problems.push(`${name}: ${error.message}`) }
	}
	await attempt('CurseForge', async () => `${(await curseforgeIds()).length} versions, loaders and environments found`)
	await attempt('Modrinth', async () => {
		const known = new Set((await modrinth('/tag/game_version')).map(it => it.version))
		const missing = targets().versions.filter(it => !known.has(it))
		if (missing.length) fail(`does not know ${missing.join(', ')}`)
		const project = await modrinth(`/project/${MODRINTH.project}`).catch(error => {
			if (error.status !== 404) throw error
			fail('the token cannot see the project. It needs the permissions to read projects and to create versions')
		})
		return `found the project ${project.title} (${project.status})`
	})
	if (problems.length) fail(problems.join('\n'))
	console.log(`Transpo ${version} (${channel(version)}) can be released`)
}

const jarName = version => `transpo-${version}.jar`
const checkJar = jar => basename(jar ?? '') === jarName(currentVersion()) ? jar : fail(`Expected ${jarName(currentVersion())}, not ${jar}`)

async function publishModrinth(jar) {
	const version = currentVersion()
	// So a job can run again after an answer got lost.
	const versions = await modrinth(`/project/${MODRINTH.project}/version`)
	if (versions.some(it => it.version_number === version)) return console.log(`Modrinth has ${version} already`)
	const { versions: game_versions, loaders } = targets()
	const form = new FormData()
	form.set('data', JSON.stringify({
		project_id: MODRINTH.project,
		name: `Transpo ${version}`,
		version_number: version,
		version_type: channel(version),
		changelog: notes(version),
		game_versions,
		loaders,
		environment: 'client_and_server',
		// Not "required", because that would also count on Forge and NeoForge. Fabric asks for it by name if it is missing.
		dependencies: [{ project_id: MODRINTH.fabricApi, dependency_type: 'optional' }],
		featured: false,
		status: 'listed',
		file_parts: ['jar'],
		primary_file: 'jar'
	}))
	form.set('jar', await openAsBlob(checkJar(jar), { type: 'application/java-archive' }), jarName(version))
	const { id } = await modrinth('/version', { method: 'POST', body: form })
	summary(`Modrinth: https://modrinth.com/mod/transpo/version/${id}`)
}

async function publishCurseforge(jar) {
	const version = currentVersion()
	const form = new FormData()
	form.set('metadata', JSON.stringify({
		displayName: `Transpo ${version}`,
		changelog: notes(version),
		changelogType: 'markdown',
		releaseType: channel(version),
		gameVersions: await curseforgeIds(),
		relations: { projects: [{ slug: CURSEFORGE.fabricApi, type: 'optionalDependency' }] }
	}))
	form.set('file', await openAsBlob(checkJar(jar), { type: 'application/java-archive' }), jarName(version))
	const { id } = await curseforge(`/projects/${CURSEFORGE.project}/upload-file`, { method: 'POST', body: form })
	summary(`CurseForge: https://www.curseforge.com/minecraft/mc-mods/transpo/files/${id}`)
}

function summary(line) {
	console.log(line)
	if (process.env.GITHUB_STEP_SUMMARY) appendFileSync(process.env.GITHUB_STEP_SUMMARY, `${line}\n`)
}

const [command, argument] = process.argv.slice(2)
const commands = {
	start: () => start(argument, false),
	ready: () => start(argument, true),
	check,
	notes: () => console.log(notes(currentVersion())),
	modrinth: () => publishModrinth(argument),
	curseforge: () => publishCurseforge(argument)
}
try {
	await (commands[command] ?? (() => fail(`Commands: ${Object.keys(commands).join(', ')}`)))()
} catch (error) {
	console.error(error.message)
	process.exitCode = 1
}
