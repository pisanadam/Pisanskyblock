import { pisanState } from './pisanStart'
import { appStorage } from './react/appStorageProvider'
// Pisan: 1.20.5+ transfer + cookie desteği (lobi -> Strike/Arcade geçişleri için)
const COOKIES = 'pisan-cookies'
const TRANSFER = 'pisan-transfer'

const loadCookies = (): Record<string, string> => {
  try { return JSON.parse(sessionStorage.getItem(COOKIES) || '{}') } catch { return {} }
}

export const installPisanTransfer = (bot: any, connectOptions: any) => {
  pisanState.connectedOnce = true
  const client = bot._client
  if (!client) return
  if (sessionStorage.getItem(TRANSFER) === '1') {
    sessionStorage.removeItem(TRANSFER)
    const write = client.write.bind(client)
    client.write = (name: string, params: any) => {
      if (name === 'set_protocol') params = { ...params, nextState: 3 }
      return write(name, params)
    }
  }
  client.on('cookie_request', ({ cookie }: { cookie: string }) => {
    const v = loadCookies()[cookie]
    client.write('cookie_response', { key: cookie, value: v ? Buffer.from(v, 'base64') : undefined })
  })
  client.on('store_cookie', ({ key, value }: { key: string, value: Uint8Array }) => {
    const all = loadCookies()
    all[key] = Buffer.from(value).toString('base64')
    sessionStorage.setItem(COOKIES, JSON.stringify(all))
  })
  client.on('transfer', ({ host, port }: { host: string, port: number }) => {
    console.log('[pisan] transfer ->', host, port)
    sessionStorage.setItem(TRANSFER, '1')
    const acc = connectOptions.authenticatedAccount
      ? appStorage.authenticatedAccounts.find(a => a.username === bot.username) ?? connectOptions.authenticatedAccount
      : undefined
    sessionStorage.setItem('reconnectOptions', JSON.stringify({
      value: { ...connectOptions, ...acc ? { authenticatedAccount: acc } : {}, server: `${host}:${port}`, saveServerToHistory: false },
      timestamp: Date.now()
    }))
    try { client.end('transfer') } catch {}
    window.location.reload()
  })
}

// Pisan: lobi girişi (web'de 1.21.6 dialog yok) -> sohbetten /kayit, /giris için ekranda şifre kutusu
let loginBox: HTMLDivElement | null = null
let pending: boolean | null = null

const closeLogin = () => {
  loginBox?.remove()
  loginBox = null
}

const showLogin = (bot: any, register: boolean, error = '') => {
  if (loginBox) return
  const box = document.createElement('div')
  loginBox = box
  box.style.cssText = 'position:fixed;inset:0;z-index:100000;display:flex;align-items:center;justify-content:center;background:rgba(0,0,0,.55);font-family:inherit'
  const input = (ph: string) => {
    const i = document.createElement('input')
    i.type = 'password'
    i.placeholder = ph
    i.autocomplete = register ? 'new-password' : 'current-password'
    i.style.cssText = 'display:block;width:100%;box-sizing:border-box;margin:8px 0;padding:10px;font-size:18px;border:2px solid #888;background:#111;color:#fff;border-radius:4px'
    i.addEventListener('keydown', e => { e.stopPropagation(); if (e.key === 'Enter') send() })
    i.addEventListener('keyup', e => e.stopPropagation())
    return i
  }
  const panel = document.createElement('div')
  panel.style.cssText = 'background:#1d1325;border:2px solid #b04ad0;border-radius:8px;padding:20px 22px;width:min(340px,86vw);color:#fff;text-align:center'
  const title = document.createElement('div')
  title.textContent = register ? 'Pisan Games - Kayıt Ol' : 'Pisan Games - Giriş Yap'
  title.style.cssText = 'font-size:20px;color:#ffaa00;margin-bottom:6px'
  const info = document.createElement('div')
  info.textContent = register ? 'Bir şifre belirle ve tekrar yaz.' : 'Tekrar hoş geldin! Şifreni yaz.'
  info.style.cssText = 'font-size:14px;color:#ccc'
  const err = document.createElement('div')
  err.textContent = error
  err.style.cssText = 'font-size:13px;color:#ff5555;min-height:16px'
  const pw = input('Şifre')
  const pw2 = input('Şifre (tekrar)')
  const btn = document.createElement('button')
  btn.textContent = register ? 'Kayıt Ol' : 'Giriş Yap'
  btn.style.cssText = 'margin-top:8px;width:100%;padding:11px;font-size:18px;background:#3c8527;color:#fff;border:2px solid #6c6;border-radius:4px'
  function send () {
    if (!pw.value) { err.textContent = 'Şifre boş olamaz.'; return }
    if (register && pw.value !== pw2.value) { err.textContent = 'Şifreler aynı değil.'; return }
    bot.chat(register ? `/kayit ${pw.value} ${pw2.value}` : `/giris ${pw.value}`)
    pending = register
    closeLogin()
  }
  btn.addEventListener('click', send)
  panel.append(title, info, pw)
  if (register) panel.append(pw2)
  panel.append(err, btn)
  box.append(panel)
  document.body.append(box)
  setTimeout(() => pw.focus(), 50)
}

export const installPisanLogin = (bot: any) => {
  bot.on('messagestr', (m: string) => {
    if (/Giriş başarılı|Zaten giriş/i.test(m)) { pending = null; closeLogin(); return }
    if (pending !== null && m.trim()) {
      const reg = /\/giris <şifre> kullan/.test(m) ? false : /Önce kayıt ol/.test(m) ? true : pending
      pending = null
      showLogin(bot, reg, m)
      return
    }
    if (m.includes('/kayit <şifre>')) showLogin(bot, true)
    else if (m.includes('/giris <şifre>')) showLogin(bot, false)
  })
  bot.on('end', () => { pending = null; closeLogin() })
}
