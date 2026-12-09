// Pisan: 1.20.5+ transfer + cookie desteği (lobi -> Strike/Arcade geçişleri için)
const COOKIES = 'pisan-cookies'
const TRANSFER = 'pisan-transfer'

const loadCookies = (): Record<string, string> => {
  try { return JSON.parse(sessionStorage.getItem(COOKIES) || '{}') } catch { return {} }
}

export const installPisanTransfer = (bot: any, connectOptions: any) => {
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
    sessionStorage.setItem('reconnectOptions', JSON.stringify({
      value: { ...connectOptions, server: `${host}:${port}`, saveServerToHistory: false },
      timestamp: Date.now()
    }))
    try { client.end('transfer') } catch {}
    window.location.reload()
  })
}
