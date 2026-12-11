import assert from 'node:assert/strict'
import { Buffer } from 'node:buffer'
import { readFile } from 'node:fs/promises'
import { test, after } from 'node:test'
import ts from 'typescript'
const source = await readFile(new URL('./auth.ts', import.meta.url), 'utf8')
const { outputText } = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.ESNext } })
const { authenticate, getCurrentUser, SessionExpiredError, createCalendarEvent, getCalendarEvents, cacheCreatedEvent, deleteCalendarEvent, updateCalendarEvent, addCalendarFeed, getSavedCalendarFeeds, syncCalendarFeed } = await import(`data:text/javascript;base64,${Buffer.from(outputText).toString('base64')}`)
const originalFetch = globalThis.fetch
after(() => { globalThis.fetch = originalFetch })
const user = { id: 'user-123', firstName: 'Test', lastName: 'User', email: 'test@example.com' }
test('login and registration accept text responses and include cookies', async () => {
  for (const mode of ['login', 'register']) {
    const payload = { email: user.email, password: 'example' }
    globalThis.fetch = async (url, options) => {
      assert.equal(url, `/auth/${mode}`)
      assert.equal(options.method, 'POST')
      assert.equal(options.credentials, 'include')
      assert.deepEqual(JSON.parse(options.body), payload)
      return new Response('Successful')
    }
    assert.equal(await authenticate(mode, payload), undefined)
  }
})
test('user profile is fetched from /users/me with the session cookie', async () => {
  globalThis.fetch = async (url, options) => {
    assert.equal(url, '/users/me')
    assert.equal(options.credentials, 'include')
    return Response.json(user)
  }
  assert.deepEqual(await getCurrentUser(), user)
})
test('backend authentication errors retain their messages', async () => {
  for (const [status, message] of [[401, 'Incorrect password!'], [404, 'This email is not registered!'], [409, 'An account with this email already exists!']]) {
    globalThis.fetch = async () => Response.json({ message }, { status })
    await assert.rejects(authenticate('login', {}), { message })
  }
})
test('expired sessions and invalid profiles are handled separately', async () => {
  for (const status of [401, 403]) {
    globalThis.fetch = async () => new Response(null, { status })
    await assert.rejects(getCurrentUser(), SessionExpiredError)
  }
  for (const profile of [null, {}, { ...user, id: undefined }]) {
    globalThis.fetch = async () => Response.json(profile)
    await assert.rejects(getCurrentUser(), /unexpected user profile/)
  }
})
test('network failures and server errors produce useful feedback', async () => {
  globalThis.fetch = async () => { throw new TypeError('Failed to fetch') }
  await assert.rejects(authenticate('login', {}), /Unable to reach the server/)
  globalThis.fetch = async () => new Response('Error', { status: 500 })
  await assert.rejects(authenticate('login', {}), { message: 'Error' })
})

test('plain-text and JSON string backend errors are displayed verbatim', async () => {
  for (const response of [new Response('The account is locked.', { status: 403 }), Response.json('Please try again later.', { status: 429 })]) {
    const expected = response.clone()
    const message = expected.headers.get('content-type')?.includes('json') ? await expected.json() : await expected.text()
    globalThis.fetch = async () => response
    await assert.rejects(authenticate('login', {}), { message })
  }
})
test('profile authorization errors preserve the backend message', async () => {
  for (const status of [401, 403]) {
    const message = `Session rejected by backend (${status}).`
    globalThis.fetch = async () => Response.json({ message }, { status })
    await assert.rejects(getCurrentUser(), error => error instanceof SessionExpiredError && error.message === message)
  }
})

test('profile cache avoids repeat requests and excludes extra server fields', async () => {
  const values = new Map()
  globalThis.sessionStorage = { getItem: key => values.get(key) ?? null, setItem: (key, value) => values.set(key, value), removeItem: key => values.delete(key) }
  try {
    let requests = 0
    globalThis.fetch = async () => { requests++; return Response.json({ ...user, token: 'must-not-be-cached' }) }
    assert.deepEqual(await getCurrentUser(), user)
    assert.deepEqual(await getCurrentUser(), user)
    assert.equal(requests, 1)
    assert.equal(values.get('khalendara-user').includes('must-not-be-cached'), false)
    await getCurrentUser(true)
    assert.equal(requests, 2)
    for (const value of ['invalid JSON', JSON.stringify({ user, savedAt: Date.now() - 6 * 60 * 1000 }), JSON.stringify({ user: { id: user.id }, savedAt: Date.now() })]) {
      values.set('khalendara-user', value)
      await getCurrentUser()
    }
    assert.equal(requests, 5)
    globalThis.fetch = async () => Response.json({ message: 'Expired' }, { status: 401 })
    await assert.rejects(getCurrentUser(true), SessionExpiredError)
    assert.equal(values.has('khalendara-user'), false)
  } finally { delete globalThis.sessionStorage }
})

test('event creation sends the backend contract with authentication cookies', async () => {
  const payload = { title: 'Lunch', description: 'With friends', location: 'Cafe', date: '2026-10-09',
    startTime: '12:33', endTime: '13:30', eventCategory: 'SOCIAL' }
  const saved = { id: 'event-123', ...payload, startTime: '12:33:00', endTime: '13:30:00' }
  globalThis.fetch = async (url, options) => {
    assert.equal(url, '/events')
    assert.equal(options.method, 'POST')
    assert.equal(options.credentials, 'include')
    assert.equal(options.headers['Content-Type'], 'application/json')
    assert.deepEqual(JSON.parse(options.body), payload)
    return Response.json(saved)
  }
  assert.deepEqual(await createCalendarEvent(payload), saved)
  globalThis.fetch = async () => Response.json({ message: 'End time must be after start time.' }, { status: 400 })
  await assert.rejects(createCalendarEvent(payload), { message: 'End time must be after start time.' })
  for (const invalid of [{}, { ...saved, description: undefined }, { ...saved, startTime: 'invalid' }]) {
    globalThis.fetch = async () => Response.json(invalid)
    await assert.rejects(createCalendarEvent(payload), /unexpected event response/)
  }
})

test('event list uses GET on cache miss, caches empty lists, and isolates users', async () => {
  const values = new Map()
  globalThis.sessionStorage = { getItem: key => values.get(key) ?? null, setItem: (key, value) => values.set(key, value) }
  const event = { id: 'event-1', title: 'Lunch', description: '', location: '', date: '2026-10-09',
    startTime: '12:33', endTime: '13:30', eventCategory: 'SOCIAL' }
  let requests = 0
  globalThis.fetch = async (url, options) => {
    requests++
    assert.equal(url, '/events'); assert.equal(options.method, 'GET')
    assert.equal(options.credentials, 'include')
    return Response.json([])
  }
  try {
    assert.deepEqual(await getCalendarEvents('one'), [])
    assert.deepEqual(await getCalendarEvents('one'), [])
    assert.equal(requests, 1)
    cacheCreatedEvent('one', event)
    assert.deepEqual(await getCalendarEvents('one'), [event])
    await getCalendarEvents('two'); assert.equal(requests, 2)
    values.set('khalendara-api-events-v3-one', 'invalid')
    await getCalendarEvents('one'); assert.equal(requests, 3)
    values.set('khalendara-api-events-v3-one', JSON.stringify({ events: [], savedAt: Date.now() - 360000 }))
    await getCalendarEvents('one'); assert.equal(requests, 4)
    globalThis.fetch = async () => Response.json([{ ...event, user: { password: 'private' } }])
    assert.deepEqual(await getCalendarEvents('one', true), [event])
    assert.equal(values.get('khalendara-api-events-v3-one').includes('private'), false)
    globalThis.fetch = async () => Response.json({}, { status: 405 })
    await assert.rejects(getCalendarEvents('one', true))
    globalThis.fetch = async () => Response.json([{ ...event, startTime: 'invalid' }])
    await assert.rejects(getCalendarEvents('one', true), /unexpected event list/)
  } finally { delete globalThis.sessionStorage }
})

test('deletion sends DELETE and updates the cache only on success', async () => {
  const values = new Map()
  globalThis.sessionStorage = { getItem: key => values.get(key) ?? null, setItem: (key, value) => values.set(key, value) }
  const event = { id: 'event/1', title: 'Lunch', description: '', location: '', date: '2026-10-09',
    startTime: '12:33', endTime: '13:30', eventCategory: 'SOCIAL' }
  try {
    globalThis.fetch = async () => Response.json([event])
    await getCalendarEvents('delete-user')
    globalThis.fetch = async () => Response.json({ message: 'Event not found' }, { status: 404 })
    await assert.rejects(deleteCalendarEvent('delete-user', event.id), { message: 'Event not found' })
    assert.deepEqual(await getCalendarEvents('delete-user'), [event])
    for (const response of [Response.json(event), new Response(null, { status: 204 })]) {
      cacheCreatedEvent('delete-user', event)
      globalThis.fetch = async (url, options) => {
        assert.equal(url, '/events/event%2F1')
        assert.equal(options.method, 'DELETE')
        assert.equal(options.credentials, 'include')
        return response
      }
      await deleteCalendarEvent('delete-user', event.id)
      assert.deepEqual(await getCalendarEvents('delete-user'), [])
    }
  } finally { delete globalThis.sessionStorage }
})

test('configured backend URL applies to authentication, profiles and events', async () => {
  const configuredSource = source.replace('import.meta.env?.VITE_BACKEND_URL', JSON.stringify(' https://api.example.com/api/ '))
  const { outputText: configuredOutput } = ts.transpileModule(configuredSource, { compilerOptions: { module: ts.ModuleKind.ESNext } })
  const api = await import(`data:text/javascript;base64,${Buffer.from(configuredOutput).toString('base64')}`)
  const payload = { title: 'Lunch', description: '', location: '', date: '2026-10-09', startTime: '12:00', endTime: '13:00', eventCategory: 'SOCIAL' }
  const saved = { id: 'event-1', ...payload }
  const requests = []
  globalThis.fetch = async (url, options) => {
    requests.push(url)
    assert.equal(options.credentials, 'include')
    if (url.endsWith('/users/me')) return Response.json(user)
    if (url.endsWith('/events') && options.method === 'GET') return Response.json([saved])
    if (url.endsWith('/events') && options.method === 'POST') return Response.json(saved)
    return new Response(null, { status: 204 })
  }
  await api.authenticate('login', {})
  await api.getCurrentUser(true)
  await api.createCalendarEvent(payload)
  await api.getCalendarEvents(user.id, true)
  await api.deleteCalendarEvent(user.id, saved.id)
  assert.deepEqual(requests, ['/auth/login', '/users/me', '/events', '/events', '/events/event-1'].map(path => `https://api.example.com/api${path}`))
})

test('updating an event posts all fields and replaces its cached entry only on success', async () => {
  const values = new Map()
  globalThis.sessionStorage = { getItem: key => values.get(key) ?? null, setItem: (key, value) => values.set(key, value) }
  const original = { id: 'event-1', title: 'Lunch', description: '', location: '', date: '2026-10-13', startTime: '12:00', endTime: '13:00', eventCategory: 'SOCIAL' }
  const { id, ...payload } = { ...original, title: 'Updated lunch', startTime: '12:33' }
  try {
    globalThis.fetch = async () => Response.json([original])
    await getCalendarEvents('update-user')
    globalThis.fetch = async () => Response.json({ message: 'Event not found' }, { status: 404 })
    await assert.rejects(updateCalendarEvent('update-user', id, payload), { message: 'Event not found' })
    assert.deepEqual(await getCalendarEvents('update-user'), [original])
    globalThis.fetch = async (url, options) => {
      assert.equal(url, '/events/event-1'); assert.equal(options.method, 'POST')
      assert.equal(options.credentials, 'include')
      assert.deepEqual(JSON.parse(options.body), payload)
      return Response.json({ id, ...payload })
    }
    assert.deepEqual(await updateCalendarEvent('update-user', id, payload), { id, ...payload })
    assert.deepEqual(await getCalendarEvents('update-user'), [{ id, ...payload }])
    globalThis.fetch = async () => Response.json({ ...original, id: 'wrong-id' })
    await assert.rejects(updateCalendarEvent('update-user', id, payload), /unexpected event response/)
  } finally { delete globalThis.sessionStorage }
})

test('all-day events accept null times and preserve their flag on save', async () => {
  const payload = { title: 'Holiday', description: '', location: '', date: '2026-10-14', startTime: null, endTime: null, allDay: true, eventCategory: 'PERSONAL' }
  globalThis.fetch = async (_url, options) => {
    assert.deepEqual(JSON.parse(options.body), payload)
    return Response.json({ id: 'all-day-1', ...payload })
  }
  const saved = await createCalendarEvent(payload)
  assert.equal(saved.allDay, true)
  assert.equal(saved.startTime, null)
  assert.equal(saved.endTime, null)
})

test('adding a feed sends its metadata and saves only its ID and title for the current account', async () => {
  const values = new Map()
  globalThis.sessionStorage = {
    getItem: key => values.get(key) ?? null,
    setItem: (key, value) => values.set(key, value),
    removeItem: key => values.delete(key),
  }
  globalThis.localStorage = globalThis.sessionStorage
  const feed = { id: 'import-1', title: 'Lectures' }
  const url = 'https://example.com/calendar.ics'
  try {
    globalThis.fetch = async () => Response.json([])
    await getCalendarEvents('import-user')
    globalThis.fetch = async (path, options) => {
      assert.equal(path, '/imports/ics')
      assert.equal(options.method, 'POST')
      assert.equal(options.headers['Content-Type'], 'application/json')
      assert.deepEqual(JSON.parse(options.body), { url, title: feed.title, eventCategory: 'WORK' })
      assert.equal(options.credentials, 'include')
      assert.ok(options.signal instanceof AbortSignal)
      return Response.json({ ...feed, url, eventCategory: 'WORK' })
    }
    assert.deepEqual(await addCalendarFeed('import-user', ` ${url} `, ' Lectures ', 'WORK'), feed)
    assert.deepEqual(JSON.parse(values.get('khalendara-calendar-feeds-import-user')), [feed])
    assert.deepEqual(getSavedCalendarFeeds('import-user'), [feed])
    assert.deepEqual(getSavedCalendarFeeds('different-user'), [])
    assert.equal(values.has('khalendara-api-events-v3-import-user'), false)
  } finally {
    delete globalThis.sessionStorage
    delete globalThis.localStorage
  }
})

test('adding a feed validates the backend URL format and normalizes webcal links', async () => {
  let requests = 0
  globalThis.fetch = async () => { requests++; return Response.json(null) }
  for (const url of ['invalid', 'file:///calendar.ics', 'https://user:password@example.com/calendar.ics',
    'https://example.com/calendar.ics?token=abc', 'https://example.com/calendar.ics#fragment',
    'https://example.com:8443/calendar.ics', 'https://example.com/calendar']) {
    await assert.rejects(addCalendarFeed('import-user', url, 'Lectures', 'WORK'))
  }
  await assert.rejects(addCalendarFeed('import-user', 'https://example.com/calendar.ics', 'Lectures', 'UNKNOWN'), /valid category/)
  await assert.rejects(addCalendarFeed('import-user', 'https://example.com/calendar.ics', ' ', 'WORK'), /calendar name/)
  assert.equal(requests, 0)
  globalThis.fetch = async (path, options) => {
    assert.equal(path, '/imports/ics')
    assert.deepEqual(JSON.parse(options.body), { url: 'https://example.com/calendar.ics', title: 'Lectures', eventCategory: 'PERSONAL' })
    return Response.json({ id: 'feed-id', title: 'Lectures' })
  }
  assert.deepEqual(await addCalendarFeed('import-user', 'webcal://example.com/calendar.ics', 'Lectures', 'PERSONAL'), { id: 'feed-id', title: 'Lectures' })
})

test('sync posts to the saved feed and reloads the full calendar after an empty replacement', async () => {
  const values = new Map()
  globalThis.sessionStorage = {
    getItem: key => values.get(key) ?? null,
    setItem: (key, value) => values.set(key, value),
    removeItem: key => values.delete(key),
  }
  const old = { id: 'old-event', title: 'Lecture', description: '', location: 'Campus', date: '2026-10-15', startTime: '12:00', endTime: '13:00', eventCategory: 'WORK' }
  try {
    globalThis.fetch = async () => Response.json([old])
    assert.deepEqual(await getCalendarEvents('import-user'), [old])
    globalThis.fetch = async (path, options) => {
      assert.equal(path, '/imports/ics/events/feed%2Fid')
      assert.equal(options.method, 'POST')
      assert.equal(options.body, undefined)
      assert.equal(options.credentials, 'include')
      assert.ok(options.signal instanceof AbortSignal)
      return Response.json([])
    }
    assert.deepEqual(await syncCalendarFeed('import-user', 'feed/id'), [])
    globalThis.fetch = async path => {
      assert.equal(path, '/events')
      return Response.json([])
    }
    assert.deepEqual(await getCalendarEvents('import-user'), [])
  } finally { delete globalThis.sessionStorage }
})

test('calendar feed requests report backend failures and reject malformed responses', async () => {
  globalThis.fetch = async () => Response.json({ message: 'Import failed' }, { status: 400 })
  await assert.rejects(addCalendarFeed('import-user', 'https://example.com/calendar.ics', 'Lectures', 'WORK'), { message: 'Import failed' })
  await assert.rejects(syncCalendarFeed('import-user', 'feed-id'), { message: 'Import failed' })
  globalThis.fetch = async () => Response.json({ id: 'feed-id' })
  await assert.rejects(addCalendarFeed('import-user', 'https://example.com/calendar.ics', 'Lectures', 'WORK'), /unexpected calendar response/)
  for (const response of [{}, [{ id: 'incomplete' }]]) {
    globalThis.fetch = async () => Response.json(response)
    await assert.rejects(syncCalendarFeed('import-user', 'feed-id'), /unexpected sync response/)
  }
})

test('calendar import preserves backend size and validation error messages', async () => {
  const message = 'File must be 1 MB or less';
  for (const body of [
    { status: 'CONTENT_TOO_LARGE', message },
    { detail: message, error: 'Payload Too Large' },
    { message: '', error: message },
    message,
  ]) {
    globalThis.fetch = async () => Response.json(body, { status: 413 })
    await assert.rejects(addCalendarFeed('import-user', 'https://example.com/calendar.ics', 'Lectures', 'WORK'), { message })
  }
})
