const invalid = 'La connexion a expiré ou le retour MyGES est invalide. Recommencez.'

export function tokenValue(input) {
    const token = input.replace(/^Bearer /i, '')
    if (!/^[a-zA-Z0-9._~+/-]{1,8192}=*$/.test(token) || token.length > 8192) {
        throw new Error('Jeton invalide.')
    }
    return token
}

export function startLogin(home, state) {
    const callback = new URL(home)
    if (callback.protocol !== 'https:' || callback.search || callback.hash || !state) throw new Error(invalid)
    const url = new URL('https://authentication.kordis.fr/oauth/authorize')
    url.search = new URLSearchParams({
        client_id: 'skolae-app', response_type: 'token', redirect_uri: callback.href, state
    })
    return url
}

export function finishLogin(href, pending, now) {
    const url = new URL(href)
    const params = new URLSearchParams(url.hash.slice(1))
    url.hash = ''
    if (!pending || pending.redirect !== url.href || !Number.isFinite(pending.time) ||
        now < pending.time || now - pending.time > 600000 || !pending.state ||
        params.getAll('state').length !== 1 || params.get('state') !== pending.state ||
        params.has('error') || params.getAll('access_token').length !== 1) {
        throw new Error(invalid)
    }
    return tokenValue(params.get('access_token'))
}

const key = 'studly.oauth.pending'

export function signIn() {
    const state = Array.from(crypto.getRandomValues(new Uint8Array(32)),
        byte => byte.toString(16).padStart(2, '0')).join('')
    const redirect = new URL('./', location.href).href
    const url = startLogin(redirect, state)
    sessionStorage.setItem(key, JSON.stringify({ state, redirect, time: Date.now() }))
    location.assign(url)
}

export function consumeLogin() {
    if (!location.hash) return null
    const href = location.href
    history.replaceState(null, '', location.pathname)
    const raw = sessionStorage.getItem(key)
    sessionStorage.removeItem(key)
    return finishLogin(href, JSON.parse(raw), Date.now())
}
