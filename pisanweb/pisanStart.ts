// Pisan: ana menü yok. Açılışta Pisan giriş ekranı (kendi adın ya da Microsoft hesabı),
// seçim kaydedilir ve sonraki açılışlarda doğrudan sunucuya bağlanılır.
import { appStorage } from './react/appStorageProvider'
import { activeModalStack, openOptionsMenu } from './globalState'

export const PISAN_SERVER = 'Pisangames.exaroton.me'
export const PISAN_VERSION = '1.21.4'
const KEY = 'pisan-login'
const NAME_RE = /^\w{3,16}$/

export type PisanLogin = { type: 'name', name: string } | { type: 'ms', username?: string }

export const pisanDirect = () => !new URLSearchParams(location.search).has('menu')
export const pisanState = { connectedOnce: false }

export const savedLogin = (): PisanLogin | null => {
  try {
    const v = JSON.parse(localStorage.getItem(KEY) || 'null')
    if (v?.type === 'name' && NAME_RE.test(v.name)) return v
    if (v?.type === 'ms') return v
  } catch {}
  return null
}

const saveLogin = (l: PisanLogin) => {
  try { localStorage.setItem(KEY, JSON.stringify(l)) } catch {}
}

/** connect() için kullanıcı adı / Microsoft hesabı */
export const loginToConnect = (l: PisanLogin) => {
  if (l.type === 'name') return { username: l.name }
  const acc = appStorage.authenticatedAccounts.find(a => a.username === l.username)
  return { username: l.username || 'you', authenticatedAccount: acc ?? true as const }
}

let open: Promise<PisanLogin> | null = null

export const showPisanStart = (error = ''): Promise<PisanLogin> => {
  if (open) return open
  open = new Promise(resolve => {
    const prev = savedLogin()
    const accounts = appStorage.authenticatedAccounts ?? []
    const box = document.createElement('div')
    box.id = 'pisan-start'
    box.style.cssText = 'position:fixed;inset:0;z-index:100000;display:flex;background:radial-gradient(circle at 50% 30%,#3a1c4d,#0d0712 75%);font-family:inherit;overflow:auto'
    const stop = (e: Event) => e.stopPropagation()
    for (const ev of ['keydown', 'keyup', 'keypress']) box.addEventListener(ev, stop)
    const finish = (l: PisanLogin) => {
      saveLogin(l)
      box.remove()
      open = null
      resolve(l)
    }
    const panel = document.createElement('div')
    panel.style.cssText = 'background:#1d1325ee;border:2px solid #b04ad0;border-radius:10px;padding:14px 20px;width:min(360px,88vw);margin:auto !important;color:#fff;text-align:center;box-shadow:0 0 40px #b04ad055;'
    const el = (tag: string, css: string, text = '') => {
      const e = document.createElement(tag)
      e.style.cssText = css
      e.textContent = text
      return e
    }
    const button = (text: string, bg: string, border: string) => el('button', `display:block;width:100%;margin-top:8px;padding:8px;font-size:16px;background:${bg};color:#fff;border:2px solid ${border};border-radius:5px;cursor:pointer`, text)

    const title = el('div', 'font-size:24px;color:#ffaa00;letter-spacing:1px', 'PISAN NETWORK')
    const sub = el('div', 'font-size:12px;color:#ccc;margin:2px 0 8px', 'Lobi • Pisan Strike • PvP • Arcade')
    const err = el('div', 'font-size:13px;color:#ff5555;min-height:15px;margin-bottom:3px', error)
    const name = document.createElement('input')
    name.placeholder = 'Oyuncu adın'
    name.maxLength = 16
    name.autocomplete = 'username'
    name.spellcheck = false
    name.value = prev?.type === 'name' ? prev.name : ''
    name.style.cssText = 'display:block;width:100%;box-sizing:border-box;padding:8px;font-size:17px;border:2px solid #888;background:#111;color:#fff;border-radius:5px;text-align:center'
    const hint = el('div', 'font-size:12px;color:#999;margin-top:5px', '3-16 karakter: harf, rakam ve _')
    const play = button('Oyna', '#3c8527', '#6c6')
    const go = () => {
      const v = name.value.trim()
      if (!NAME_RE.test(v)) {
        err.textContent = v ? 'Ad 3-16 karakter olmalı; sadece harf, rakam ve _ kullan.' : 'Önce kendine bir ad yaz.'
        name.focus()
        return
      }
      finish({ type: 'name', name: v })
    }
    play.addEventListener('click', go)
    name.addEventListener('keydown', e => { if (e.key === 'Enter') go() })

    const or = el('div', 'font-size:12px;color:#888;margin:6px 0 0', '— ya da —')
    panel.append(title, sub, err, name, hint, play, or)
    for (const a of accounts) {
      const b = button(`Microsoft: ${a.username}`, '#2f2f8f', '#77f')
      b.addEventListener('click', () => finish({ type: 'ms', username: a.username }))
      panel.append(b)
    }
    const ms = button(accounts.length ? 'Başka Microsoft hesabı' : 'Microsoft ile Giriş', '#2f2f8f', '#77f')
    ms.addEventListener('click', () => finish({ type: 'ms' }))
    const settings = el('button', 'margin-top:8px;background:none;border:none;color:#aaa;font-size:14px;text-decoration:underline;cursor:pointer', 'Ayarlar')
    settings.addEventListener('click', () => {
      box.style.display = 'none'
      openOptionsMenu('main')
      const t = setInterval(() => {
        if (!activeModalStack.some(m => m.reactType.startsWith('options'))) {
          clearInterval(t)
          box.style.display = 'flex'
        }
      }, 400)
    })
    panel.append(ms, settings)
    box.append(panel)
    document.body.append(box)
    if (!name.value) setTimeout(() => name.focus(), 80)
  })
  return open
}
